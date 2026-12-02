"""Service orchestrating stimulus, explainable recovery, historical rollups, and readiness."""

from __future__ import annotations

import uuid
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone

from fastapi import HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.orm import Session, selectinload

from app.engines.readiness_engine import ReadinessInput, assess_muscle_readiness
from app.engines.recovery_engine import (
    DEFAULT_RECOVERY_CONFIG,
    RECOVERY_ACCURACY_DISCLAIMER,
    RecoveryEstimationInput,
    compute_dynamic_recovery_state,
    estimate_muscle_recovery,
)
from app.engines.stimulus_engine import (
    DEFAULT_STIMULUS_CONFIG,
    STIMULUS_DISCLAIMER,
    CompletedSetStimulusInput,
    MuscleMappingInput,
    calculate_session_muscle_stimulus,
)
from app.models.intelligence import (
    MuscleReadinessAssessment,
    MuscleRecoveryEstimate,
    MuscleStimulusHistory,
    MuscleTrainingHistory,
    RecoveryModelVersion,
)
from app.models.planning import (
    Exercise,
    ExerciseMuscleMapping,
    IndividualMuscle,
    MuscleGroup,
)
from app.models.workout import SessionExercise, WorkoutSession
from app.schemas.intelligence import (
    MuscleHistoryEntryRead,
    MuscleHistoryResponse,
    MuscleMapNodeRead,
    MuscleMapResponse,
    MuscleReadinessCreate,
    MuscleReadinessResponse,
    MuscleRecoveryItemRead,
    MuscleRecoveryResponse,
)


def _get_active_model_version(db: Session) -> RecoveryModelVersion:
    ver = db.scalar(
        select(RecoveryModelVersion)
        .where(RecoveryModelVersion.is_active.is_(True))
        .order_by(RecoveryModelVersion.created_at.desc())
    )
    if ver is None:
        ver = RecoveryModelVersion(
            version_tag="v1.0.0",
            is_active=True,
            stimulus_config_json=DEFAULT_STIMULUS_CONFIG,
            recovery_config_json=DEFAULT_RECOVERY_CONFIG,
            notes="Auto-initialized default model version.",
        )
        db.add(ver)
        db.flush()
    return ver


def _rebuild_daily_rollups_for_date(db: Session, user_id: uuid.UUID, target_day: date) -> None:
    start_dt = datetime.combine(target_day, datetime.min.time(), tzinfo=timezone.utc)
    end_dt = start_dt + timedelta(days=1)

    existing = db.scalars(
        select(MuscleTrainingHistory).where(
            MuscleTrainingHistory.user_id == user_id,
            MuscleTrainingHistory.training_date == target_day,
        )
    ).all()
    for row in existing:
        db.delete(row)
    db.flush()

    stim_rows = db.scalars(
        select(MuscleStimulusHistory).where(
            MuscleStimulusHistory.user_id == user_id,
            MuscleStimulusHistory.recorded_at >= start_dt,
            MuscleStimulusHistory.recorded_at < end_dt,
        )
    ).all()

    by_muscle: dict[uuid.UUID, list[MuscleStimulusHistory]] = defaultdict(list)
    for row in stim_rows:
        by_muscle[row.individual_muscle_id].append(row)

    for mid, rows in by_muscle.items():
        db.add(
            MuscleTrainingHistory(
                user_id=user_id,
                individual_muscle_id=mid,
                training_date=target_day,
                total_stimulus=round(sum(r.stimulus_score for r in rows), 3),
                total_volume_kg=round(sum(r.volume_kg for r in rows), 2),
                working_sets=round(sum(r.effective_sets for r in rows), 2),
                session_count=len({r.session_id for r in rows}),
            )
        )


def recompute_session_intelligence(
    db: Session,
    user_id: uuid.UUID,
    session: WorkoutSession,
) -> None:
    """Atomically compute and store stimulus & explainable recovery for a completed session."""
    # Remove any prior intelligence rows tied to this session (supports safe session edits)
    for row in db.scalars(
        select(MuscleStimulusHistory).where(MuscleStimulusHistory.session_id == session.id)
    ).all():
        db.delete(row)
    for row in db.scalars(
        select(MuscleRecoveryEstimate).where(MuscleRecoveryEstimate.last_session_id == session.id)
    ).all():
        db.delete(row)
    db.flush()

    trained_at = session.completed_at or session.started_at
    if trained_at.tzinfo is None:
        trained_at = trained_at.replace(tzinfo=timezone.utc)

    if session.status != "completed":
        _rebuild_daily_rollups_for_date(db, user_id, trained_at.date())
        return

    hydrated = db.scalar(
        select(WorkoutSession)
        .where(WorkoutSession.id == session.id)
        .options(
            selectinload(WorkoutSession.exercises).selectinload(SessionExercise.sets),
            selectinload(WorkoutSession.exercises)
            .selectinload(SessionExercise.exercise)
            .selectinload(Exercise.muscle_mappings)
            .selectinload(ExerciseMuscleMapping.individual_muscle),
        )
        .execution_options(populate_existing=True)
    )
    assert hydrated is not None

    model_ver = _get_active_model_version(db)
    set_inputs: list[CompletedSetStimulusInput] = []
    for se in hydrated.exercises:
        ex = se.exercise
        mappings = [
            MuscleMappingInput(
                individual_muscle_id=m.individual_muscle_id,
                muscle_slug=m.individual_muscle.slug,
                side=m.individual_muscle.side,
                role=m.role,
                contribution_weight=m.contribution_weight,
            )
            for m in ex.muscle_mappings
        ]
        for ws in se.sets:
            load = ws.system_load_kg if ws.system_load_kg is not None else ws.weight_kg
            eff_vol = round(load * ws.reps, 2) if ws.is_completed and ws.set_type != "warmup" else 0.0
            set_inputs.append(
                CompletedSetStimulusInput(
                    exercise_id=ex.id,
                    exercise_slug=ex.slug,
                    modality=ex.modality,
                    difficulty=ex.difficulty,
                    exercise_side=se.side,
                    set_side=ws.side,
                    set_type=ws.set_type,
                    is_completed=ws.is_completed,
                    rir=ws.rir,
                    effective_volume_kg=eff_vol,
                    mappings=mappings,
                )
            )

    breakdowns = calculate_session_muscle_stimulus(set_inputs, config=model_ver.stimulus_config_json)
    indiv_map = {m.id: m for m in db.scalars(select(IndividualMuscle)).all()}
    week_ago = trained_at - timedelta(days=7)
    recent_cutoff = trained_at - timedelta(hours=48)

    for b in breakdowns:
        db.add(
            MuscleStimulusHistory(
                user_id=user_id,
                session_id=session.id,
                individual_muscle_id=b.individual_muscle_id,
                model_version_id=model_ver.id,
                stimulus_score=b.stimulus_score,
                effective_sets=b.effective_sets,
                primary_sets=b.primary_sets,
                secondary_sets=b.secondary_sets,
                volume_kg=b.volume_kg,
                avg_rir=b.avg_rir,
                calculation_inputs_json=b.calculation_inputs,
                recorded_at=trained_at,
            )
        )

        # Prior 7d frequency & previous session gap
        prior_rows = db.scalars(
            select(MuscleStimulusHistory).where(
                MuscleStimulusHistory.user_id == user_id,
                MuscleStimulusHistory.individual_muscle_id == b.individual_muscle_id,
                MuscleStimulusHistory.session_id != session.id,
                MuscleStimulusHistory.recorded_at < trained_at,
            )
            .order_by(MuscleStimulusHistory.recorded_at.desc())
            .limit(10)
        ).all()
        prior_7d = sum(
            1 for r in prior_rows
            if (r.recorded_at.replace(tzinfo=timezone.utc) if r.recorded_at.tzinfo is None else r.recorded_at) >= week_ago
        )
        days_since_prev: int | None = None
        if prior_rows:
            prev_dt = prior_rows[0].recorded_at
            if prev_dt.tzinfo is None:
                prev_dt = prev_dt.replace(tzinfo=timezone.utc)
            days_since_prev = max(0, (trained_at - prev_dt).days)

        # Latest self-reported readiness within 48h prior
        latest_readiness = db.scalar(
            select(MuscleReadinessAssessment)
            .where(
                MuscleReadinessAssessment.user_id == user_id,
                MuscleReadinessAssessment.individual_muscle_id == b.individual_muscle_id,
                MuscleReadinessAssessment.assessed_at >= recent_cutoff,
                MuscleReadinessAssessment.assessed_at <= trained_at,
            )
            .order_by(MuscleReadinessAssessment.assessed_at.desc())
        )

        im = indiv_map[b.individual_muscle_id]
        rec_out = estimate_muscle_recovery(
            RecoveryEstimationInput(
                muscle_slug=im.slug,
                base_recovery_hours=im.base_recovery_hours,
                is_large_muscle=im.is_large_muscle,
                stimulus_score=b.stimulus_score,
                effective_sets=b.effective_sets,
                volume_kg=b.volume_kg,
                avg_rir=b.avg_rir,
                max_difficulty=b.max_difficulty,
                trained_at=trained_at,
                prior_sessions_7d=prior_7d,
                days_since_previous_session=days_since_prev,
                sleep_hours_prior=hydrated.sleep_hours_prior,
                reported_soreness=latest_readiness.soreness_level if latest_readiness else None,
                reported_fatigue=latest_readiness.overall_fatigue if latest_readiness else None,
            ),
            config=model_ver.recovery_config_json,
        )
        dyn_state, _, _ = compute_dynamic_recovery_state(trained_at, rec_out.estimated_recovery_hours)
        db.add(
            MuscleRecoveryEstimate(
                user_id=user_id,
                individual_muscle_id=im.id,
                last_session_id=session.id,
                model_version_id=model_ver.id,
                trained_at=trained_at,
                estimated_recovery_hours=rec_out.estimated_recovery_hours,
                estimated_ready_at=rec_out.estimated_ready_at,
                latest_status=dyn_state,
                calculation_inputs_json=rec_out.calculation_inputs,
                formula_breakdown_json=rec_out.formula_breakdown,
            )
        )

    db.flush()
    _rebuild_daily_rollups_for_date(db, user_id, trained_at.date())


def get_muscle_map(
    db: Session,
    user_id: uuid.UUID,
    start_date: date,
    end_date: date,
    period_label: str,
    compare_start_date: date | None = None,
    compare_end_date: date | None = None,
) -> MuscleMapResponse:
    model_ver = _get_active_model_version(db)
    muscles = db.scalars(
        select(IndividualMuscle)
        .options(selectinload(IndividualMuscle.muscle_group))
        .order_by(IndividualMuscle.slug)
    ).all()

    start_dt = datetime.combine(start_date, datetime.min.time(), tzinfo=timezone.utc)
    end_dt = datetime.combine(end_date + timedelta(days=1), datetime.min.time(), tzinfo=timezone.utc)

    stim_rows = db.scalars(
        select(MuscleStimulusHistory).where(
            MuscleStimulusHistory.user_id == user_id,
            MuscleStimulusHistory.recorded_at >= start_dt,
            MuscleStimulusHistory.recorded_at < end_dt,
        )
    ).all()

    stim_by_muscle: dict[uuid.UUID, list[MuscleStimulusHistory]] = defaultdict(list)
    for r in stim_rows:
        stim_by_muscle[r.individual_muscle_id].append(r)

    compare_by_muscle: dict[uuid.UUID, float] = defaultdict(float)
    has_compare = compare_start_date is not None and compare_end_date is not None
    if has_compare:
        c_start = datetime.combine(compare_start_date, datetime.min.time(), tzinfo=timezone.utc)
        c_end = datetime.combine(compare_end_date + timedelta(days=1), datetime.min.time(), tzinfo=timezone.utc)
        for cr in db.scalars(
            select(MuscleStimulusHistory).where(
                MuscleStimulusHistory.user_id == user_id,
                MuscleStimulusHistory.recorded_at >= c_start,
                MuscleStimulusHistory.recorded_at < c_end,
            )
        ).all():
            compare_by_muscle[cr.individual_muscle_id] += cr.stimulus_score

    # Latest recovery estimate & readiness per muscle (time-persistent across restarts)
    rec_rows = db.scalars(
        select(MuscleRecoveryEstimate)
        .where(MuscleRecoveryEstimate.user_id == user_id)
        .order_by(MuscleRecoveryEstimate.trained_at.desc())
    ).all()
    latest_rec: dict[uuid.UUID, MuscleRecoveryEstimate] = {}
    for rr in rec_rows:
        latest_rec.setdefault(rr.individual_muscle_id, rr)

    readiness_rows = db.scalars(
        select(MuscleReadinessAssessment)
        .where(MuscleReadinessAssessment.user_id == user_id)
        .order_by(MuscleReadinessAssessment.assessed_at.desc())
    ).all()
    latest_ready: dict[uuid.UUID, MuscleReadinessAssessment] = {}
    for ar in readiness_rows:
        latest_ready.setdefault(ar.individual_muscle_id, ar)

    max_stim = max(
        (sum(x.stimulus_score for x in rows) for rows in stim_by_muscle.values()),
        default=0.0,
    )
    now = datetime.now(timezone.utc)

    nodes: list[MuscleMapNodeRead] = []
    for im in muscles:
        m_stims = stim_by_muscle.get(im.id, [])
        total_stim = round(sum(x.stimulus_score for x in m_stims), 2)
        total_sets = round(sum(x.effective_sets for x in m_stims), 2)
        total_vol = round(sum(x.volume_kg for x in m_stims), 2)
        norm_stim = round(min(1.0, total_stim / max(max_stim, 6.0)), 3) if total_stim > 0 else 0.0

        rec = latest_rec.get(im.id)
        if rec is not None:
            dyn_state, rem_h, prog_pct = compute_dynamic_recovery_state(
                rec.trained_at, rec.estimated_recovery_hours, now=now
            )
            est_hours: float | None = rec.estimated_recovery_hours
            trained_at: datetime | None = rec.trained_at
            ready_at: datetime | None = rec.estimated_ready_at
        else:
            dyn_state, rem_h, prog_pct = "not_recently_trained", 0.0, 100.0
            est_hours, trained_at, ready_at = None, None, None

        ready_row = latest_ready.get(im.id)
        comp_delta = round(total_stim - compare_by_muscle.get(im.id, 0.0), 2) if has_compare else None

        nodes.append(
            MuscleMapNodeRead(
                individual_muscle_id=im.id,
                muscle_slug=im.slug,
                anatomical_name=im.anatomical_name,
                muscle_group_slug=im.muscle_group.slug,
                muscle_group_name=im.muscle_group.name,
                side=im.side,
                mesh_node_name=im.mesh_node_name,
                visual_state=dyn_state,
                stimulus_score=total_stim,
                normalized_stimulus=norm_stim,
                effective_sets=total_sets,
                volume_kg=total_vol,
                estimated_recovery_hours=est_hours,
                remaining_recovery_hours=rem_h,
                recovery_progress_pct=prog_pct,
                last_trained_at=trained_at,
                estimated_ready_at=ready_at,
                latest_readiness_status=ready_row.computed_status if ready_row else None,
                comparison_stimulus_delta=comp_delta,
            )
        )

    return MuscleMapResponse(
        period_label=period_label,
        start_date=start_date,
        end_date=end_date,
        model_version_tag=model_ver.version_tag,
        stimulus_disclaimer=STIMULUS_DISCLAIMER,
        recovery_disclaimer=RECOVERY_ACCURACY_DISCLAIMER,
        muscles=nodes,
    )


def get_muscle_history(
    db: Session,
    user_id: uuid.UUID,
    start_date: date,
    end_date: date,
    muscle_slug: str | None = None,
) -> MuscleHistoryResponse:
    stmt = (
        select(MuscleTrainingHistory)
        .where(
            MuscleTrainingHistory.user_id == user_id,
            MuscleTrainingHistory.training_date >= start_date,
            MuscleTrainingHistory.training_date <= end_date,
        )
        .options(selectinload(MuscleTrainingHistory.individual_muscle).selectinload(IndividualMuscle.muscle_group))
        .order_by(MuscleTrainingHistory.training_date.desc())
    )
    rows = db.scalars(stmt).all()
    if muscle_slug:
        slug_norm = muscle_slug.strip().lower()
        rows = [
            r for r in rows
            if r.individual_muscle.slug == slug_norm or r.individual_muscle.muscle_group.slug == slug_norm
        ]

    return MuscleHistoryResponse(
        start_date=start_date,
        end_date=end_date,
        entries=[
            MuscleHistoryEntryRead(
                training_date=r.training_date,
                muscle_slug=r.individual_muscle.slug,
                anatomical_name=r.individual_muscle.anatomical_name,
                muscle_group_name=r.individual_muscle.muscle_group.name,
                total_stimulus=r.total_stimulus,
                total_volume_kg=r.total_volume_kg,
                working_sets=r.working_sets,
                session_count=r.session_count,
            )
            for r in rows
        ],
    )


def get_muscle_recovery(db: Session, user_id: uuid.UUID) -> MuscleRecoveryResponse:
    now = datetime.now(timezone.utc)
    rec_rows = db.scalars(
        select(MuscleRecoveryEstimate)
        .where(MuscleRecoveryEstimate.user_id == user_id)
        .options(
            selectinload(MuscleRecoveryEstimate.individual_muscle).selectinload(IndividualMuscle.muscle_group),
            selectinload(MuscleRecoveryEstimate.model_version),
        )
        .order_by(MuscleRecoveryEstimate.trained_at.desc())
    ).all()

    latest_per_muscle: dict[uuid.UUID, MuscleRecoveryEstimate] = {}
    for r in rec_rows:
        latest_per_muscle.setdefault(r.individual_muscle_id, r)

    readiness_rows = db.scalars(
        select(MuscleReadinessAssessment)
        .where(MuscleReadinessAssessment.user_id == user_id)
        .order_by(MuscleReadinessAssessment.assessed_at.desc())
    ).all()
    latest_ready: dict[uuid.UUID, MuscleReadinessAssessment] = {}
    for ar in readiness_rows:
        latest_ready.setdefault(ar.individual_muscle_id, ar)

    items: list[MuscleRecoveryItemRead] = []
    for rec in latest_per_muscle.values():
        dyn_state, rem_h, prog_pct = compute_dynamic_recovery_state(
            rec.trained_at, rec.estimated_recovery_hours, now=now
        )
        ready_row = latest_ready.get(rec.individual_muscle_id)
        items.append(
            MuscleRecoveryItemRead(
                id=rec.id,
                individual_muscle_id=rec.individual_muscle_id,
                muscle_slug=rec.individual_muscle.slug,
                anatomical_name=rec.individual_muscle.anatomical_name,
                muscle_group_name=rec.individual_muscle.muscle_group.name,
                model_version_tag=rec.model_version.version_tag,
                trained_at=rec.trained_at,
                estimated_recovery_hours=rec.estimated_recovery_hours,
                estimated_ready_at=rec.estimated_ready_at,
                remaining_hours=rem_h,
                recovery_progress_pct=prog_pct,
                dynamic_status=dyn_state,
                calculation_inputs=rec.calculation_inputs_json,
                formula_breakdown=rec.formula_breakdown_json,
                latest_readiness_status=ready_row.computed_status if ready_row else None,
            )
        )

    return MuscleRecoveryResponse(
        as_of=now,
        recovery_disclaimer=RECOVERY_ACCURACY_DISCLAIMER,
        accuracy_distinction={
            "estimated_recovery_window": "Model projection computed from logged sets, intensity, sleep, and history.",
            "user_reported_recovery": "Subjective soreness, pain, strength, and fatigue reported via readiness check.",
            "observed_performance_recovery": "Tracked in session progression (reps/load/RIR across workouts).",
            "actual_physiological_recovery": "Cannot be directly measured by this software; timer expiry never guarantees full tissue recovery.",
        },
        estimates=sorted(items, key=lambda x: x.remaining_hours, reverse=True),
    )


def submit_muscle_readiness(
    db: Session,
    user_id: uuid.UUID,
    payload: MuscleReadinessCreate,
) -> MuscleReadinessResponse:
    slug = payload.muscle_slug.strip().lower()
    im = db.scalar(select(IndividualMuscle).where(IndividualMuscle.slug == slug))
    if im is None:
        # Allow passing a muscle_group slug by selecting its first individual muscle (or left side)
        grp = db.scalar(
            select(MuscleGroup)
            .where(MuscleGroup.slug == slug)
            .options(selectinload(MuscleGroup.individual_muscles))
        )
        if grp and grp.individual_muscles:
            im = grp.individual_muscles[0]
    if im is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Target muscle not found")

    now = datetime.now(timezone.utc)
    latest_rec = db.scalar(
        select(MuscleRecoveryEstimate)
        .where(
            MuscleRecoveryEstimate.user_id == user_id,
            MuscleRecoveryEstimate.individual_muscle_id == im.id,
        )
        .order_by(MuscleRecoveryEstimate.trained_at.desc())
    )
    rem_hours = 0.0
    if latest_rec is not None:
        _, rem_hours, _ = compute_dynamic_recovery_state(
            latest_rec.trained_at, latest_rec.estimated_recovery_hours, now=now
        )

    week_ago = now - timedelta(days=7)
    recent_sessions = db.scalar(
        select(func.count(func.distinct(MuscleStimulusHistory.session_id))).where(
            MuscleStimulusHistory.user_id == user_id,
            MuscleStimulusHistory.individual_muscle_id == im.id,
            MuscleStimulusHistory.recorded_at >= week_ago,
        )
    ) or 0

    assessment_res = assess_muscle_readiness(
        ReadinessInput(
            remaining_recovery_hours=rem_hours,
            soreness_level=payload.soreness_level,
            unusual_pain=payload.unusual_pain,
            strength_status=payload.strength_status,
            overall_fatigue=payload.overall_fatigue,
            warmup_assessment_passed=payload.warmup_assessment_passed,
            recent_sessions_7d=int(recent_sessions),
        )
    )

    row = MuscleReadinessAssessment(
        user_id=user_id,
        individual_muscle_id=im.id,
        recovery_estimate_id=latest_rec.id if latest_rec else None,
        soreness_level=payload.soreness_level,
        unusual_pain=payload.unusual_pain,
        strength_status=payload.strength_status,
        overall_fatigue=payload.overall_fatigue,
        warmup_assessment_passed=payload.warmup_assessment_passed,
        computed_status=assessment_res.computed_status,
        rationale=assessment_res.rationale,
        notes=payload.notes,
        assessed_at=now,
    )
    db.add(row)
    db.commit()
    db.refresh(row)

    return MuscleReadinessResponse(
        id=row.id,
        individual_muscle_id=im.id,
        muscle_slug=im.slug,
        anatomical_name=im.anatomical_name,
        computed_status=row.computed_status,
        pain_or_weakness_override=assessment_res.pain_or_weakness_override,
        suggest_warmup_check=assessment_res.suggest_warmup_check,
        remaining_recovery_hours=rem_hours,
        rationale=row.rationale,
        disclaimer=assessment_res.disclaimer,
        assessed_at=row.assessed_at,
    )
