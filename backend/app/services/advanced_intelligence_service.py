"""Services for progressive overload, logged training balance, smart replacements, and load."""

from __future__ import annotations

import uuid
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone

from fastapi import HTTPException, status
from sqlalchemy import or_, select
from sqlalchemy.orm import Session, selectinload

from app.engines.balance_engine import (
    BALANCE_DISCLAIMER,
    GroupDistributionInput,
    SideVolumeInput,
    analyze_training_distribution,
)
from app.engines.fatigue_engine import WeeklyLoadPoint, assess_systemic_training_load
from app.engines.overload_engine import ExerciseSessionPoint, evaluate_progressive_overload
from app.engines.substitution_engine import (
    SUBSTITUTION_DISCLAIMER,
    ExerciseCandidateProfile,
    rank_exercise_alternatives,
)
from app.models.advanced import (
    ExerciseSubstitution,
    FatigueAssessment,
    MuscleBalanceReport,
    ProgressiveOverloadHistory,
    TrainingLoadHistory,
)
from app.models.intelligence import MuscleReadinessAssessment, MuscleStimulusHistory
from app.models.planning import (
    Exercise,
    ExerciseMuscleMapping,
    IndividualMuscle,
    MuscleGroup,
)
from app.models.user import UserEquipment, UserGoal, UserProfile
from app.models.workout import PersonalRecord, SessionExercise, WorkoutSession
from app.schemas.advanced import (
    AntagonistRatioRead,
    ExerciseAlternativeRead,
    ExerciseAlternativesResponse,
    ExerciseProgressionResponse,
    FatigueHistoryItemRead,
    MuscleBalanceResponse,
    MuscleDistributionRead,
    ProgressionPointRead,
    TrainingLoadResponse,
    UnilateralDeltaRead,
    WeeklyTrainingLoadRead,
)


def _week_start(d: date) -> date:
    return d - timedelta(days=d.weekday())


def recompute_session_overload_and_load(
    db: Session,
    user_id: uuid.UUID,
    session: WorkoutSession,
) -> None:
    """Update progressive_overload_history and weekly training_load_history atomically."""
    # Remove any prior overload rows for this session
    for row in db.scalars(
        select(ProgressiveOverloadHistory).where(ProgressiveOverloadHistory.session_id == session.id)
    ).all():
        db.delete(row)
    db.flush()

    profile = db.get(UserProfile, user_id)
    primary_goal_row = db.scalar(
        select(UserGoal).where(UserGoal.user_id == user_id, UserGoal.is_primary.is_(True))
    )
    experience = profile.experience_level if profile else "intermediate"
    goal = primary_goal_row.goal_type if primary_goal_row else "muscle_gain"

    hydrated = db.scalar(
        select(WorkoutSession)
        .where(WorkoutSession.id == session.id)
        .options(selectinload(WorkoutSession.exercises).selectinload(SessionExercise.sets))
        .execution_options(populate_existing=True)
    )
    assert hydrated is not None

    recorded_at = hydrated.completed_at or hydrated.started_at
    if recorded_at.tzinfo is None:
        recorded_at = recorded_at.replace(tzinfo=timezone.utc)

    if hydrated.status == "completed":
        for se in hydrated.exercises:
            working_sets = [s for s in se.sets if s.is_completed and s.set_type != "warmup"]
            if not working_sets:
                continue
            max_w = max(
                (s.system_load_kg if s.system_load_kg is not None else s.weight_kg)
                for s in working_sets
            )
            best_r = max(s.reps for s in working_sets)
            rirs = [s.rir for s in working_sets if s.rir is not None]
            avg_rir = round(sum(rirs) / len(rirs), 2) if rirs else None

            prior_rows = db.scalars(
                select(ProgressiveOverloadHistory)
                .where(
                    ProgressiveOverloadHistory.user_id == user_id,
                    ProgressiveOverloadHistory.exercise_id == se.exercise_id,
                    ProgressiveOverloadHistory.recorded_at < recorded_at,
                )
                .order_by(ProgressiveOverloadHistory.recorded_at.asc())
            ).all()
            prior_points = [
                ExerciseSessionPoint(
                    max_weight_kg=r.max_weight_kg,
                    best_reps=r.best_reps,
                    completed_sets=r.completed_sets,
                    total_volume_kg=r.total_volume_kg,
                    estimated_1rm_kg=r.estimated_1rm_kg,
                    avg_rir=r.avg_rir,
                )
                for r in prior_rows
            ]
            cur_point = ExerciseSessionPoint(
                max_weight_kg=round(max_w, 2),
                best_reps=best_r,
                completed_sets=len(working_sets),
                total_volume_kg=se.exercise_volume_kg,
                estimated_1rm_kg=se.estimated_1rm_kg,
                avg_rir=avg_rir,
            )
            eval_res = evaluate_progressive_overload(
                cur_point,
                prior_points,
                experience_level=experience,
                primary_goal=goal,
            )
            db.add(
                ProgressiveOverloadHistory(
                    user_id=user_id,
                    exercise_id=se.exercise_id,
                    session_id=hydrated.id,
                    recorded_at=recorded_at,
                    max_weight_kg=cur_point.max_weight_kg,
                    best_reps=cur_point.best_reps,
                    completed_sets=cur_point.completed_sets,
                    total_volume_kg=cur_point.total_volume_kg,
                    estimated_1rm_kg=cur_point.estimated_1rm_kg,
                    avg_rir=cur_point.avg_rir,
                    trend_status=eval_res.trend_status,
                    recommendation_code=eval_res.recommendation_code,
                    recommendation_text=eval_res.recommendation_text,
                )
            )

    # Rebuild weekly training load bucket for the session's week
    target_week = _week_start(recorded_at.date())
    week_start_dt = datetime.combine(target_week, datetime.min.time(), tzinfo=timezone.utc)
    week_end_dt = week_start_dt + timedelta(days=7)

    week_sessions = db.scalars(
        select(WorkoutSession)
        .where(
            WorkoutSession.user_id == user_id,
            WorkoutSession.status == "completed",
            WorkoutSession.completed_at >= week_start_dt,
            WorkoutSession.completed_at < week_end_dt,
        )
        .options(selectinload(WorkoutSession.exercises).selectinload(SessionExercise.sets))
    ).all()

    w_sets = 0
    w_rirs: list[float] = []
    for wsess in week_sessions:
        for se in wsess.exercises:
            for st in se.sets:
                if st.is_completed and st.set_type != "warmup":
                    w_sets += 1
                    if st.rir is not None:
                        w_rirs.append(st.rir)

    avg_week_rir = round(sum(w_rirs) / len(w_rirs), 2) if w_rirs else None
    total_vol = round(sum(s.total_volume_kg for s in week_sessions), 2)
    total_dur = sum(s.duration_sec for s in week_sessions)

    prior_load_rows = db.scalars(
        select(TrainingLoadHistory)
        .where(
            TrainingLoadHistory.user_id == user_id,
            TrainingLoadHistory.week_start_date < target_week,
        )
        .order_by(TrainingLoadHistory.week_start_date.asc())
    ).all()
    prior_pts = [
        WeeklyLoadPoint(
            workout_count=r.workout_count,
            total_working_sets=r.total_working_sets,
            total_volume_kg=r.total_volume_kg,
            total_duration_sec=r.total_duration_sec,
            avg_rir=r.avg_rir,
        )
        for r in prior_load_rows
    ]
    cur_pt = WeeklyLoadPoint(
        workout_count=len(week_sessions),
        total_working_sets=w_sets,
        total_volume_kg=total_vol,
        total_duration_sec=total_dur,
        avg_rir=avg_week_rir,
    )

    sleeps = [s.sleep_hours_prior for s in week_sessions if s.sleep_hours_prior is not None]
    avg_sleep = round(sum(sleeps) / len(sleeps), 2) if sleeps else None
    latest_ready = db.scalar(
        select(MuscleReadinessAssessment)
        .where(MuscleReadinessAssessment.user_id == user_id)
        .order_by(MuscleReadinessAssessment.assessed_at.desc())
    )

    fat_eval = assess_systemic_training_load(
        cur_pt,
        prior_pts,
        weekly_frequency_target=profile.weekly_frequency if profile else 3,
        avg_sleep_hours=avg_sleep,
        reported_fatigue=latest_ready.overall_fatigue if latest_ready else None,
        reported_soreness=latest_ready.soreness_level if latest_ready else None,
    )

    existing_load = db.scalar(
        select(TrainingLoadHistory).where(
            TrainingLoadHistory.user_id == user_id,
            TrainingLoadHistory.week_start_date == target_week,
        )
    )
    if existing_load is None:
        existing_load = TrainingLoadHistory(user_id=user_id, week_start_date=target_week)
        db.add(existing_load)

    existing_load.workout_count = cur_pt.workout_count
    existing_load.total_working_sets = cur_pt.total_working_sets
    existing_load.total_volume_kg = cur_pt.total_volume_kg
    existing_load.total_duration_sec = cur_pt.total_duration_sec
    existing_load.avg_rir = cur_pt.avg_rir
    existing_load.acute_chronic_ratio = fat_eval.acute_chronic_ratio
    existing_load.workload_spike_pct = fat_eval.workload_spike_pct

    if hydrated.status == "completed":
        db.add(
            FatigueAssessment(
                user_id=user_id,
                assessed_at=recorded_at,
                weekly_volume_kg=cur_pt.total_volume_kg,
                weekly_sets=cur_pt.total_working_sets,
                avg_sleep_hours=avg_sleep,
                reported_fatigue=latest_ready.overall_fatigue if latest_ready else None,
                reported_soreness=latest_ready.soreness_level if latest_ready else None,
                spike_detected=fat_eval.spike_detected,
                fatigue_status=fat_eval.fatigue_status,
                recommendation=fat_eval.recommendation,
                disclaimer=fat_eval.disclaimer,
            )
        )


def get_exercise_progression(
    db: Session,
    user_id: uuid.UUID,
    exercise_id_or_slug: str,
) -> ExerciseProgressionResponse:
    try:
        eid = uuid.UUID(exercise_id_or_slug)
        ex = db.get(Exercise, eid)
    except ValueError:
        ex = db.scalar(select(Exercise).where(Exercise.slug == exercise_id_or_slug))
    if ex is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found")

    rows = db.scalars(
        select(ProgressiveOverloadHistory)
        .where(
            ProgressiveOverloadHistory.user_id == user_id,
            ProgressiveOverloadHistory.exercise_id == ex.id,
        )
        .order_by(ProgressiveOverloadHistory.recorded_at.asc())
    ).all()

    prs = db.scalars(
        select(PersonalRecord).where(
            PersonalRecord.user_id == user_id,
            PersonalRecord.exercise_id == ex.id,
        )
    ).all()
    best_prs: dict[str, float] = {}
    for pr in prs:
        best_prs[pr.record_type] = max(best_prs.get(pr.record_type, 0.0), pr.value)

    if not rows:
        return ExerciseProgressionResponse(
            exercise_id=ex.id,
            exercise_name=ex.name,
            latest_trend="no_history",
            recommendation_code="maintain_load",
            recommendation_text="Complete your first workout with this exercise to begin tracking strength progression.",
            suggested_next_weight_kg=None,
            suggested_next_reps=None,
            consistency_pct=0.0,
            personal_records=best_prs,
            history=[],
        )

    profile = db.get(UserProfile, user_id)
    primary_goal_row = db.scalar(
        select(UserGoal).where(UserGoal.user_id == user_id, UserGoal.is_primary.is_(True))
    )
    pts = [
        ExerciseSessionPoint(
            max_weight_kg=r.max_weight_kg,
            best_reps=r.best_reps,
            completed_sets=r.completed_sets,
            total_volume_kg=r.total_volume_kg,
            estimated_1rm_kg=r.estimated_1rm_kg,
            avg_rir=r.avg_rir,
        )
        for r in rows
    ]
    eval_res = evaluate_progressive_overload(
        pts[-1],
        pts[:-1],
        experience_level=profile.experience_level if profile else "intermediate",
        primary_goal=primary_goal_row.goal_type if primary_goal_row else "muscle_gain",
    )

    return ExerciseProgressionResponse(
        exercise_id=ex.id,
        exercise_name=ex.name,
        latest_trend=eval_res.trend_status,
        recommendation_code=eval_res.recommendation_code,
        recommendation_text=eval_res.recommendation_text,
        suggested_next_weight_kg=eval_res.suggested_next_weight_kg,
        suggested_next_reps=eval_res.suggested_next_reps,
        consistency_pct=eval_res.consistency_pct,
        personal_records=best_prs,
        history=[
            ProgressionPointRead(
                session_id=r.session_id,
                recorded_at=r.recorded_at,
                max_weight_kg=r.max_weight_kg,
                best_reps=r.best_reps,
                completed_sets=r.completed_sets,
                total_volume_kg=r.total_volume_kg,
                estimated_1rm_kg=r.estimated_1rm_kg,
                avg_rir=r.avg_rir,
                trend_status=r.trend_status,
                recommendation_code=r.recommendation_code,
                recommendation_text=r.recommendation_text,
            )
            for r in rows
        ],
    )


def get_muscle_balance_report(
    db: Session,
    user_id: uuid.UUID,
    period_days: int = 7,
    save_snapshot: bool = True,
) -> MuscleBalanceResponse:
    now = datetime.now(timezone.utc)
    cur_start = now - timedelta(days=period_days)
    prev_start = cur_start - timedelta(days=period_days)

    groups = db.scalars(select(MuscleGroup).order_by(MuscleGroup.display_order)).all()
    stim_rows = db.scalars(
        select(MuscleStimulusHistory)
        .where(
            MuscleStimulusHistory.user_id == user_id,
            MuscleStimulusHistory.recorded_at >= prev_start,
        )
        .options(selectinload(MuscleStimulusHistory.individual_muscle))
    ).all()

    cur_vol: dict[uuid.UUID, float] = defaultdict(float)
    prev_vol: dict[uuid.UUID, float] = defaultdict(float)
    cur_prim: dict[uuid.UUID, float] = defaultdict(float)
    cur_sec: dict[uuid.UUID, float] = defaultdict(float)
    cur_sessions: dict[uuid.UUID, set[uuid.UUID]] = defaultdict(set)

    for sr in stim_rows:
        rec_at = sr.recorded_at.replace(tzinfo=timezone.utc) if sr.recorded_at.tzinfo is None else sr.recorded_at
        gid = sr.individual_muscle.muscle_group_id
        # Avoid summing left+right bilaterally on same group twice for set count; average bilateral volume cleanly
        factor = 0.5 if sr.individual_muscle.side in ("left", "right") else 1.0
        if rec_at >= cur_start:
            cur_vol[gid] += sr.volume_kg * factor
            cur_prim[gid] += sr.primary_sets * factor
            cur_sec[gid] += sr.secondary_sets * factor
            cur_sessions[gid].add(sr.session_id)
        else:
            prev_vol[gid] += sr.volume_kg * factor

    group_inputs = [
        GroupDistributionInput(
            muscle_group_slug=g.slug,
            muscle_group_name=g.name,
            total_volume_kg=round(cur_vol.get(g.id, 0.0), 2),
            primary_sets=round(cur_prim.get(g.id, 0.0), 2),
            secondary_sets=round(cur_sec.get(g.id, 0.0), 2),
            session_frequency=len(cur_sessions.get(g.id, set())),
            prev_period_volume_kg=round(prev_vol.get(g.id, 0.0), 2),
        )
        for g in groups
    ]

    # Collect unilateral L/R logged volume from session sets for arms and legs
    arm_left = arm_right = leg_left = leg_right = 0.0
    arm_l_sets = arm_r_sets = leg_l_sets = leg_r_sets = 0

    sessions = db.scalars(
        select(WorkoutSession)
        .where(
            WorkoutSession.user_id == user_id,
            WorkoutSession.status == "completed",
            WorkoutSession.completed_at >= cur_start,
        )
        .options(
            selectinload(WorkoutSession.exercises).selectinload(SessionExercise.sets),
            selectinload(WorkoutSession.exercises)
            .selectinload(SessionExercise.exercise)
            .selectinload(Exercise.muscle_mappings)
            .selectinload(ExerciseMuscleMapping.individual_muscle)
            .selectinload(IndividualMuscle.muscle_group),
        )
    ).all()

    arm_slugs = {"biceps", "brachialis", "triceps", "forearms"}
    leg_slugs = {"quadriceps", "hamstrings", "glutes", "adductors", "abductors", "calves"}

    for sess in sessions:
        for se in sess.exercises:
            target_groups = {m.individual_muscle.muscle_group.slug for m in se.exercise.muscle_mappings if m.role == "primary"}
            is_arm = bool(target_groups & arm_slugs)
            is_leg = bool(target_groups & leg_slugs)
            for ws in se.sets:
                if not ws.is_completed or ws.set_type == "warmup":
                    continue
                side = ws.side if ws.side != "bilateral" else se.side
                if side not in ("left", "right"):
                    continue
                load = ws.system_load_kg if ws.system_load_kg is not None else ws.weight_kg
                vol = load * ws.reps
                if is_arm:
                    if side == "left":
                        arm_left += vol
                        arm_l_sets += 1
                    else:
                        arm_right += vol
                        arm_r_sets += 1
                if is_leg:
                    if side == "left":
                        leg_left += vol
                        leg_l_sets += 1
                    else:
                        leg_right += vol
                        leg_r_sets += 1

    side_inputs = [
        SideVolumeInput("Arms (Unilateral)", arm_left, arm_right, arm_l_sets, arm_r_sets),
        SideVolumeInput("Legs (Unilateral)", leg_left, leg_right, leg_l_sets, leg_r_sets),
    ]

    report = analyze_training_distribution(group_inputs, side_inputs, period_days=period_days)

    resp = MuscleBalanceResponse(
        period_days=report.period_days,
        generated_at=now,
        muscle_distributions=[MuscleDistributionRead(**d) for d in report.muscle_distributions],
        antagonist_ratios=[
            AntagonistRatioRead(
                pair_name=r.pair_name,
                group_a_name=r.group_a_name,
                group_b_name=r.group_b_name,
                group_a_volume_kg=r.group_a_volume_kg,
                group_b_volume_kg=r.group_b_volume_kg,
                logged_volume_ratio=r.logged_volume_ratio,
                status=r.status,
                note=r.note,
            )
            for r in report.antagonist_ratios
        ],
        unilateral_deltas=[
            UnilateralDeltaRead(
                region_name=u.region_name,
                left_volume_kg=u.left_volume_kg,
                right_volume_kg=u.right_volume_kg,
                left_sets=u.left_sets,
                right_sets=u.right_sets,
                logged_volume_delta_pct=u.logged_volume_delta_pct,
                status=u.status,
                note=u.note,
            )
            for u in report.unilateral_deltas
        ],
        neglected_muscle_groups=report.neglected_muscle_groups,
        recommendations=report.recommendations,
        disclaimer=BALANCE_DISCLAIMER,
    )

    if save_snapshot:
        db.add(
            MuscleBalanceReport(
                user_id=user_id,
                period_days=period_days,
                generated_at=now,
                distribution_json=resp.model_dump(mode="json"),
            )
        )
        db.commit()

    return resp


def get_exercise_alternatives(
    db: Session,
    user_id: uuid.UUID,
    exercise_id_or_slug: str,
    *,
    location: str | None = None,
    use_my_equipment: bool = True,
    max_difficulty: str | None = None,
) -> ExerciseAlternativesResponse:
    all_exercises = db.scalars(
        select(Exercise)
        .where(or_(Exercise.created_by_user_id.is_(None), Exercise.created_by_user_id == user_id))
        .options(
            selectinload(Exercise.equipment),
            selectinload(Exercise.media),
            selectinload(Exercise.muscle_mappings)
            .selectinload(ExerciseMuscleMapping.individual_muscle)
            .selectinload(IndividualMuscle.muscle_group),
        )
    ).all()

    orig_ex: Exercise | None = None
    try:
        parsed = uuid.UUID(exercise_id_or_slug)
        orig_ex = next((e for e in all_exercises if e.id == parsed), None)
    except ValueError:
        orig_ex = next((e for e in all_exercises if e.slug == exercise_id_or_slug), None)

    if orig_ex is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Exercise not found")

    def _to_profile(ex: Exercise) -> ExerciseCandidateProfile:
        weights: dict[str, float] = {}
        prim: set[str] = set()
        sec: set[str] = set()
        for m in ex.muscle_mappings:
            grp_slug = m.individual_muscle.muscle_group.slug
            weights[grp_slug] = max(weights.get(grp_slug, 0.0), m.contribution_weight)
            if m.role == "primary":
                prim.add(m.individual_muscle.muscle_group.name)
            elif m.role == "secondary":
                sec.add(m.individual_muscle.muscle_group.name)
        return ExerciseCandidateProfile(
            exercise_id=ex.id,
            slug=ex.slug,
            name=ex.name,
            category=ex.category,
            modality=ex.modality,
            difficulty=ex.difficulty,
            location_support=ex.location_support,
            equipment_slug=ex.equipment.slug if ex.equipment else None,
            equipment_name=ex.equipment.name if ex.equipment else None,
            thumbnail_url=ex.media[0].url if ex.media else None,
            muscle_weights=weights,
            primary_groups=prim,
            secondary_groups=sec,
        )

    user_eq_slugs: set[str] | None = None
    if use_my_equipment:
        links = db.scalars(
            select(UserEquipment)
            .where(UserEquipment.user_id == user_id)
            .options(selectinload(UserEquipment.equipment))
        ).all()
        if links:
            user_eq_slugs = {l.equipment.slug for l in links}

    profile = db.get(UserProfile, user_id)
    eff_location = location or (profile.workout_location if profile and profile.workout_location in ("gym", "home") else None)

    curated = {
        row.substitute_exercise_id: row.biomechanical_diff_notes
        for row in db.scalars(
            select(ExerciseSubstitution).where(ExerciseSubstitution.exercise_id == orig_ex.id)
        ).all()
    }

    ranked = rank_exercise_alternatives(
        original=_to_profile(orig_ex),
        candidates=[_to_profile(e) for e in all_exercises],
        user_equipment_slugs=user_eq_slugs,
        preferred_location=eff_location,
        max_difficulty=max_difficulty,
        curated_notes=curated,
    )

    return ExerciseAlternativesResponse(
        original_exercise_id=orig_ex.id,
        original_exercise_name=orig_ex.name,
        disclaimer=SUBSTITUTION_DISCLAIMER,
        alternatives=[
            ExerciseAlternativeRead(
                exercise_id=r.candidate.exercise_id,
                slug=r.candidate.slug,
                name=r.candidate.name,
                equipment_slug=r.candidate.equipment_slug,
                equipment_name=r.candidate.equipment_name,
                location_support=r.candidate.location_support,
                difficulty=r.candidate.difficulty,
                thumbnail_url=r.candidate.thumbnail_url,
                target_muscles=sorted(r.candidate.primary_groups),
                similarity_score=r.similarity_score,
                why_suitable=r.why_suitable,
                biomechanical_differences=r.biomechanical_differences,
            )
            for r in ranked
        ],
    )


def get_training_load(db: Session, user_id: uuid.UUID) -> TrainingLoadResponse:
    rows = db.scalars(
        select(TrainingLoadHistory)
        .where(TrainingLoadHistory.user_id == user_id)
        .order_by(TrainingLoadHistory.week_start_date.asc())
    ).all()

    today_week = _week_start(datetime.now(timezone.utc).date())
    cur_row = next((r for r in rows if r.week_start_date == today_week), None)
    if cur_row is None:
        cur_read = WeeklyTrainingLoadRead(
            week_start_date=today_week,
            workout_count=0,
            total_working_sets=0,
            total_volume_kg=0.0,
            total_duration_sec=0,
            avg_rir=None,
            acute_chronic_ratio=None,
            workload_spike_pct=None,
        )
    else:
        cur_read = WeeklyTrainingLoadRead(
            week_start_date=cur_row.week_start_date,
            workout_count=cur_row.workout_count,
            total_working_sets=cur_row.total_working_sets,
            total_volume_kg=cur_row.total_volume_kg,
            total_duration_sec=cur_row.total_duration_sec,
            avg_rir=cur_row.avg_rir,
            acute_chronic_ratio=cur_row.acute_chronic_ratio,
            workload_spike_pct=cur_row.workload_spike_pct,
        )

    prior_pts = [
        WeeklyLoadPoint(
            r.workout_count,
            r.total_working_sets,
            r.total_volume_kg,
            r.total_duration_sec,
            r.avg_rir,
        )
        for r in rows
        if r.week_start_date < today_week
    ]
    cur_pt = WeeklyLoadPoint(
        cur_read.workout_count,
        cur_read.total_working_sets,
        cur_read.total_volume_kg,
        cur_read.total_duration_sec,
        cur_read.avg_rir,
    )
    profile = db.get(UserProfile, user_id)
    latest_ready = db.scalar(
        select(MuscleReadinessAssessment)
        .where(MuscleReadinessAssessment.user_id == user_id)
        .order_by(MuscleReadinessAssessment.assessed_at.desc())
    )
    fat_eval = assess_systemic_training_load(
        cur_pt,
        prior_pts,
        weekly_frequency_target=profile.weekly_frequency if profile else 3,
        reported_fatigue=latest_ready.overall_fatigue if latest_ready else None,
        reported_soreness=latest_ready.soreness_level if latest_ready else None,
    )

    history_reads = [
        WeeklyTrainingLoadRead(
            week_start_date=r.week_start_date,
            workout_count=r.workout_count,
            total_working_sets=r.total_working_sets,
            total_volume_kg=r.total_volume_kg,
            total_duration_sec=r.total_duration_sec,
            avg_rir=r.avg_rir,
            acute_chronic_ratio=r.acute_chronic_ratio,
            workload_spike_pct=r.workload_spike_pct,
        )
        for r in rows[-12:]
    ]

    return TrainingLoadResponse(
        current_week=cur_read,
        history=history_reads,
        spike_detected=fat_eval.spike_detected,
        consistency_pct=fat_eval.consistency_pct,
        fatigue_status=fat_eval.fatigue_status,
        recommendation=fat_eval.recommendation,
        suggest_rest_day=fat_eval.suggest_rest_day,
        suggest_lighter_session=fat_eval.suggest_lighter_session,
        disclaimer=fat_eval.disclaimer,
    )


def get_fatigue_history(db: Session, user_id: uuid.UUID, limit: int = 30) -> list[FatigueHistoryItemRead]:
    rows = db.scalars(
        select(FatigueAssessment)
        .where(FatigueAssessment.user_id == user_id)
        .order_by(FatigueAssessment.assessed_at.desc())
        .limit(limit)
    ).all()
    return [
        FatigueHistoryItemRead(
            id=r.id,
            assessed_at=r.assessed_at,
            weekly_volume_kg=r.weekly_volume_kg,
            weekly_sets=r.weekly_sets,
            avg_sleep_hours=r.avg_sleep_hours,
            reported_fatigue=r.reported_fatigue,
            reported_soreness=r.reported_soreness,
            spike_detected=r.spike_detected,
            fatigue_status=r.fatigue_status,
            recommendation=r.recommendation,
            disclaimer=r.disclaimer,
        )
        for r in rows
    ]
