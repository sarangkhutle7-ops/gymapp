"""Transactional workout session service: idempotency, conflict handling, volume, and PRs."""

from __future__ import annotations

import uuid
from collections import defaultdict
from datetime import datetime, timezone

from fastapi import HTTPException, status
from sqlalchemy import func, or_, select
from sqlalchemy.orm import Session, selectinload

from app.engines.workout_metrics import SetMetricsInput, compute_set_metrics
from app.models.planning import (
    Exercise,
    ExerciseMuscleMapping,
    IndividualMuscle,
    ScheduledExercise,
    WorkoutDay,
    WorkoutSplit,
)
from app.models.user import User, UserProfile
from app.models.workout import (
    IdempotencyRecord,
    PersonalRecord,
    SessionExercise,
    WorkoutSession,
    WorkoutSet,
)
from app.schemas.workouts import (
    PersonalRecordRead,
    SessionExerciseInput,
    SessionExerciseRead,
    WorkoutCompleteRequest,
    WorkoutSessionCreate,
    WorkoutSessionRead,
    WorkoutSessionUpdate,
    WorkoutSetRead,
)
from app.services.advanced_intelligence_service import recompute_session_overload_and_load
from app.services.intelligence_service import recompute_session_intelligence


def session_load_options():
    return (
        selectinload(WorkoutSession.exercises).selectinload(SessionExercise.sets),
        selectinload(WorkoutSession.exercises)
        .selectinload(SessionExercise.exercise)
        .selectinload(Exercise.muscle_mappings)
        .selectinload(ExerciseMuscleMapping.individual_muscle)
        .selectinload(IndividualMuscle.muscle_group),
    )


def hydrate_session(db: Session, session_id: uuid.UUID) -> WorkoutSession:
    row = db.scalar(
        select(WorkoutSession)
        .where(WorkoutSession.id == session_id)
        .options(*session_load_options())
        .execution_options(populate_existing=True)
    )
    assert row is not None
    return row


def to_session_read(
    db: Session,
    session: WorkoutSession,
    *,
    idempotent_replay: bool = False,
) -> WorkoutSessionRead:
    prs = db.scalars(
        select(PersonalRecord)
        .where(PersonalRecord.session_id == session.id)
        .options(selectinload(PersonalRecord.exercise))
    ).all()

    return WorkoutSessionRead(
        id=session.id,
        client_session_id=session.client_session_id,
        split_id=session.split_id,
        split_name_snapshot=session.split_name_snapshot,
        workout_day_name_snapshot=session.workout_day_name_snapshot,
        status=session.status,
        revision=session.revision,
        started_at=session.started_at,
        completed_at=session.completed_at,
        duration_sec=session.duration_sec,
        total_volume_kg=session.total_volume_kg,
        total_external_volume_kg=session.total_external_volume_kg,
        total_sets=session.total_sets,
        total_completed_sets=session.total_completed_sets,
        total_reps=session.total_reps,
        sleep_hours_prior=session.sleep_hours_prior,
        session_notes=session.session_notes,
        muscle_contributions=session.muscle_contributions_json or {},
        exercises=[
            SessionExerciseRead(
                id=se.id,
                exercise_id=se.exercise_id,
                exercise_name_snapshot=se.exercise_name_snapshot,
                modality_snapshot=se.modality_snapshot,
                order_index=se.order_index,
                side=se.side,
                exercise_volume_kg=se.exercise_volume_kg,
                completed_sets=se.completed_sets,
                total_reps=se.total_reps,
                estimated_1rm_kg=se.estimated_1rm_kg,
                notes=se.notes,
                sets=[WorkoutSetRead.model_validate(ws) for ws in sorted(se.sets, key=lambda x: x.set_number)],
            )
            for se in sorted(session.exercises, key=lambda x: x.order_index)
        ],
        new_personal_records=[
            PersonalRecordRead(
                id=pr.id,
                exercise_id=pr.exercise_id,
                exercise_name=pr.exercise.name if pr.exercise else "",
                session_id=pr.session_id,
                record_type=pr.record_type,
                value=pr.value,
                achieved_at=pr.achieved_at,
            )
            for pr in prs
        ],
        idempotent_replay=idempotent_replay,
    )


def _apply_exercises(
    db: Session,
    session: WorkoutSession,
    ex_inputs: list[SessionExerciseInput],
    user_bw_kg: float | None,
) -> None:
    # Clear existing exercises & sets cleanly
    for existing_se in list(session.exercises):
        db.delete(existing_se)
    db.flush()

    ex_ids = {item.exercise_id for item in ex_inputs}
    ex_rows = (
        {
            ex.id: ex
            for ex in db.scalars(
                select(Exercise)
                .where(
                    Exercise.id.in_(ex_ids),
                    or_(Exercise.created_by_user_id.is_(None), Exercise.created_by_user_id == session.user_id),
                )
                .options(
                    selectinload(Exercise.muscle_mappings)
                    .selectinload(ExerciseMuscleMapping.individual_muscle)
                    .selectinload(IndividualMuscle.muscle_group)
                )
            ).all()
        }
        if ex_ids
        else {}
    )
    missing = [str(eid) for eid in ex_ids if eid not in ex_rows]
    if missing:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Unknown exercise IDs: {', '.join(missing)}",
        )

    total_vol = 0.0
    total_ext_vol = 0.0
    total_sets = 0
    total_completed_sets = 0
    total_reps = 0
    muscle_contribs: dict[str, float] = defaultdict(float)

    for idx, ex_in in enumerate(sorted(ex_inputs, key=lambda x: x.order_index)):
        ex = ex_rows[ex_in.exercise_id]
        se = SessionExercise(
            session_id=session.id,
            exercise_id=ex.id,
            exercise_name_snapshot=ex.name,
            modality_snapshot=ex.modality,
            order_index=idx,
            side=ex_in.side,
            notes=ex_in.notes,
        )
        db.add(se)
        db.flush()

        ex_vol = 0.0
        ex_completed_sets = 0
        ex_reps = 0
        best_e1rm: float | None = None

        for set_in in sorted(ex_in.sets, key=lambda s: s.set_number):
            metrics = compute_set_metrics(
                SetMetricsInput(
                    modality=ex.modality,
                    exercise_slug=ex.slug,
                    set_type=set_in.set_type,
                    weight_kg=set_in.weight_kg,
                    reps=set_in.reps,
                    duration_sec=set_in.duration_sec,
                    distance_m=set_in.distance_m,
                    is_completed=set_in.is_completed,
                    user_bodyweight_kg=user_bw_kg,
                )
            )
            db.add(
                WorkoutSet(
                    session_exercise_id=se.id,
                    set_number=set_in.set_number,
                    set_type=set_in.set_type,
                    side=set_in.side,
                    weight_kg=set_in.weight_kg,
                    system_load_kg=metrics.system_load_kg,
                    reps=set_in.reps,
                    duration_sec=set_in.duration_sec,
                    distance_m=set_in.distance_m,
                    rir=set_in.rir,
                    rest_sec=set_in.rest_sec,
                    is_completed=set_in.is_completed,
                    notes=set_in.notes,
                )
            )

            total_sets += 1
            if set_in.is_completed:
                total_completed_sets += 1
                ex_completed_sets += 1
                total_reps += set_in.reps
                ex_reps += set_in.reps

            if metrics.counts_toward_working_totals:
                ex_vol += metrics.effective_volume_kg
                total_vol += metrics.effective_volume_kg
                total_ext_vol += metrics.external_volume_kg
                if metrics.estimated_1rm_kg is not None:
                    best_e1rm = max(best_e1rm or 0.0, metrics.estimated_1rm_kg)

                # Distribute working set contribution across unique muscle_group slugs
                seen_groups: set[str] = set()
                for mapping in ex.muscle_mappings:
                    grp_slug = mapping.individual_muscle.muscle_group.slug
                    if grp_slug in seen_groups:
                        continue
                    seen_groups.add(grp_slug)
                    muscle_contribs[grp_slug] += round(mapping.contribution_weight, 3)

        se.exercise_volume_kg = round(ex_vol, 2)
        se.completed_sets = ex_completed_sets
        se.total_reps = ex_reps
        se.estimated_1rm_kg = best_e1rm

    session.total_volume_kg = round(total_vol, 2)
    session.total_external_volume_kg = round(total_ext_vol, 2)
    session.total_sets = total_sets
    session.total_completed_sets = total_completed_sets
    session.total_reps = total_reps
    session.muscle_contributions_json = {k: round(v, 2) for k, v in sorted(muscle_contribs.items())}


def _recompute_personal_records(db: Session, user_id: uuid.UUID, session: WorkoutSession) -> None:
    """Replace PR rows tied to this session and detect newly broken PRs safely."""
    existing_session_prs = db.scalars(
        select(PersonalRecord).where(PersonalRecord.session_id == session.id)
    ).all()
    for row in existing_session_prs:
        db.delete(row)
    db.flush()

    if session.status != "completed":
        return

    hydrated = hydrate_session(db, session.id)
    achieved_at = hydrated.completed_at or datetime.now(timezone.utc)

    for se in hydrated.exercises:
        working_sets = [s for s in se.sets if s.is_completed and s.set_type != "warmup"]
        if not working_sets:
            continue

        candidates: dict[str, float] = {}
        max_w = max((s.system_load_kg if s.system_load_kg is not None else s.weight_kg) for s in working_sets)
        if max_w > 0:
            candidates["max_weight"] = round(max_w, 2)
        max_r = max(s.reps for s in working_sets)
        if max_r > 0:
            candidates["max_reps"] = float(max_r)
        if se.estimated_1rm_kg and se.estimated_1rm_kg > 0:
            candidates["est_1rm"] = round(se.estimated_1rm_kg, 2)
        if se.exercise_volume_kg > 0:
            candidates["max_volume"] = round(se.exercise_volume_kg, 2)

        for rec_type, val in candidates.items():
            prev_best = db.scalar(
                select(func.max(PersonalRecord.value)).where(
                    PersonalRecord.user_id == user_id,
                    PersonalRecord.exercise_id == se.exercise_id,
                    PersonalRecord.record_type == rec_type,
                    PersonalRecord.session_id != session.id,
                )
            )
            if prev_best is None or val > prev_best:
                db.add(
                    PersonalRecord(
                        user_id=user_id,
                        exercise_id=se.exercise_id,
                        session_id=session.id,
                        record_type=rec_type,
                        value=val,
                        achieved_at=achieved_at,
                    )
                )


def create_or_replay_session(
    db: Session,
    user: User,
    payload: WorkoutSessionCreate,
    idempotency_key: str | None,
) -> WorkoutSessionRead:
    if idempotency_key:
        existing_idem = db.scalar(
            select(IdempotencyRecord).where(
                IdempotencyRecord.user_id == user.id,
                IdempotencyRecord.endpoint == "create_workout",
                IdempotencyRecord.idempotency_key == idempotency_key,
            )
        )
        if existing_idem is not None:
            existing = hydrate_session(db, existing_idem.session_id)
            return to_session_read(db, existing, idempotent_replay=True)

    if payload.client_session_id:
        existing_client = db.scalar(
            select(WorkoutSession).where(
                WorkoutSession.user_id == user.id,
                WorkoutSession.client_session_id == payload.client_session_id,
            )
        )
        if existing_client is not None:
            return to_session_read(db, hydrate_session(db, existing_client.id), idempotent_replay=True)

    split_name: str | None = None
    day_name = payload.workout_day_name.strip()
    ex_inputs = list(payload.exercises)

    if payload.split_id is not None:
        split = db.get(WorkoutSplit, payload.split_id)
        if split and (split.user_id == user.id or split.is_template):
            split_name = split.name

    # Pre-populate scheduled exercises if split_day_id provided and caller passed no custom exercises
    if payload.split_day_id is not None and not ex_inputs:
        day = db.scalar(
            select(WorkoutDay)
            .where(WorkoutDay.id == payload.split_day_id)
            .options(
                selectinload(WorkoutDay.split),
                selectinload(WorkoutDay.scheduled_exercises).selectinload(ScheduledExercise.exercise),
            )
        )
        if day is not None and (day.split.user_id == user.id or day.split.is_template):
            day_name = day.name
            split_name = day.split.name
            for idx, se in enumerate(sorted(day.scheduled_exercises, key=lambda x: x.order_index)):
                ex_inputs.append(
                    SessionExerciseInput(
                        exercise_id=se.exercise_id,
                        order_index=idx,
                        sets=[],
                    )
                )

    profile = db.get(UserProfile, user.id)
    user_bw = profile.current_weight_kg if profile else None

    session = WorkoutSession(
        client_session_id=payload.client_session_id,
        user_id=user.id,
        split_id=payload.split_id,
        split_name_snapshot=split_name,
        workout_day_name_snapshot=day_name,
        status="in_progress",
        revision=1,
        started_at=payload.started_at or datetime.now(timezone.utc),
        sleep_hours_prior=payload.sleep_hours_prior,
        session_notes=payload.session_notes,
        muscle_contributions_json={},
    )
    db.add(session)
    db.flush()

    if ex_inputs:
        _apply_exercises(db, session, ex_inputs, user_bw)

    if idempotency_key:
        db.add(
            IdempotencyRecord(
                user_id=user.id,
                endpoint="create_workout",
                idempotency_key=idempotency_key,
                session_id=session.id,
            )
        )

    db.commit()
    return to_session_read(db, hydrate_session(db, session.id))


def update_session_with_concurrency(
    db: Session,
    user: User,
    session_id: uuid.UUID,
    payload: WorkoutSessionUpdate,
) -> WorkoutSessionRead:
    session = db.get(WorkoutSession, session_id)
    if session is None or session.user_id != user.id:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Workout session not found")

    if not payload.force_overwrite and payload.expected_revision != session.revision:
        server_snapshot = to_session_read(db, hydrate_session(db, session.id))
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail={
                "message": "Workout session was modified since your last sync.",
                "server_revision": session.revision,
                "client_revision": payload.expected_revision,
                "server_session": server_snapshot.model_dump(mode="json"),
            },
        )

    if payload.workout_day_name is not None:
        session.workout_day_name_snapshot = payload.workout_day_name.strip()
    if payload.duration_sec is not None:
        session.duration_sec = payload.duration_sec
    if payload.sleep_hours_prior is not None:
        session.sleep_hours_prior = payload.sleep_hours_prior
    if payload.session_notes is not None:
        session.session_notes = payload.session_notes

    if payload.exercises is not None:
        profile = db.get(UserProfile, user.id)
        user_bw = profile.current_weight_kg if profile else None
        _apply_exercises(db, session, payload.exercises, user_bw)

    session.revision += 1
    db.flush()
    if session.status == "completed":
        _recompute_personal_records(db, user.id, session)
        recompute_session_intelligence(db, user.id, session)
        recompute_session_overload_and_load(db, user.id, session)

    db.commit()
    return to_session_read(db, hydrate_session(db, session.id))


def complete_session(
    db: Session,
    user: User,
    session_id: uuid.UUID,
    payload: WorkoutCompleteRequest,
    idempotency_key: str | None,
) -> WorkoutSessionRead:
    if idempotency_key:
        existing_idem = db.scalar(
            select(IdempotencyRecord).where(
                IdempotencyRecord.user_id == user.id,
                IdempotencyRecord.endpoint == f"complete_workout:{session_id}",
                IdempotencyRecord.idempotency_key == idempotency_key,
            )
        )
        if existing_idem is not None:
            return to_session_read(db, hydrate_session(db, session_id), idempotent_replay=True)

    session = db.get(WorkoutSession, session_id)
    if session is None or session.user_id != user.id:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Workout session not found")

    # Idempotent replay if already completed with no revision conflict and no new exercise payload
    if session.status == "completed" and payload.exercises is None:
        return to_session_read(db, hydrate_session(db, session.id), idempotent_replay=True)

    if payload.expected_revision is not None and payload.expected_revision != session.revision:
        server_snapshot = to_session_read(db, hydrate_session(db, session.id))
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail={
                "message": "Workout session revision mismatch during completion.",
                "server_revision": session.revision,
                "client_revision": payload.expected_revision,
                "server_session": server_snapshot.model_dump(mode="json"),
            },
        )

    if payload.exercises is not None:
        profile = db.get(UserProfile, user.id)
        user_bw = profile.current_weight_kg if profile else None
        _apply_exercises(db, session, payload.exercises, user_bw)

    now = payload.completed_at or datetime.now(timezone.utc)
    if now.tzinfo is None:
        now = now.replace(tzinfo=timezone.utc)
    session.completed_at = now
    if payload.duration_sec is not None:
        session.duration_sec = payload.duration_sec
    elif session.duration_sec == 0:
        started = session.started_at
        if started.tzinfo is None:
            started = started.replace(tzinfo=timezone.utc)
        session.duration_sec = max(0, int((now - started).total_seconds()))

    if payload.sleep_hours_prior is not None:
        session.sleep_hours_prior = payload.sleep_hours_prior
    if payload.session_notes is not None:
        session.session_notes = payload.session_notes

    session.status = "completed"
    session.revision += 1
    db.flush()
    _recompute_personal_records(db, user.id, session)
    recompute_session_intelligence(db, user.id, session)
    recompute_session_overload_and_load(db, user.id, session)

    if idempotency_key:
        db.add(
            IdempotencyRecord(
                user_id=user.id,
                endpoint=f"complete_workout:{session_id}",
                idempotency_key=idempotency_key,
                session_id=session.id,
            )
        )

    db.commit()
    return to_session_read(db, hydrate_session(db, session.id))
