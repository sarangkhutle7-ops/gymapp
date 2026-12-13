"""Strict user-scoped context packet builder for AI recommendations and AI coach."""

from __future__ import annotations

import uuid
from datetime import datetime, timedelta, timezone

from sqlalchemy import or_, select
from sqlalchemy.orm import Session, selectinload

from app.engines.recovery_engine import compute_dynamic_recovery_state
from app.models.intelligence import MuscleReadinessAssessment, MuscleRecoveryEstimate
from app.models.planning import (
    Exercise,
    ExerciseMuscleMapping,
    IndividualMuscle,
    WorkoutSplit,
)
from app.models.user import UserEquipment, UserGoal, UserProfile
from app.models.workout import PersonalRecord, SessionExercise, WorkoutSession
from app.services.advanced_intelligence_service import (
    get_muscle_balance_report,
    get_training_load,
)


def build_user_ai_context(db: Session, user_id: uuid.UUID) -> dict:
    """Build a closed, verified context packet strictly from `user_id`'s persisted records."""
    now = datetime.now(timezone.utc)
    profile = db.get(UserProfile, user_id)
    primary_goal = db.scalar(
        select(UserGoal).where(UserGoal.user_id == user_id, UserGoal.is_primary.is_(True))
    )
    eq_links = db.scalars(
        select(UserEquipment)
        .where(UserEquipment.user_id == user_id)
        .options(selectinload(UserEquipment.equipment))
    ).all()
    eq_slugs = sorted({l.equipment.slug for l in eq_links})

    active_split = db.scalar(
        select(WorkoutSplit)
        .where(WorkoutSplit.user_id == user_id, WorkoutSplit.is_active.is_(True))
        .options(selectinload(WorkoutSplit.days))
    )

    sessions = db.scalars(
        select(WorkoutSession)
        .where(WorkoutSession.user_id == user_id, WorkoutSession.status == "completed")
        .options(selectinload(WorkoutSession.exercises).selectinload(SessionExercise.sets))
        .order_by(WorkoutSession.completed_at.desc())
        .limit(10)
    ).all()

    recent_sessions_ctx: list[dict] = []
    valid_session_ids: set[str] = set()
    for s in sessions:
        sid = str(s.id)
        valid_session_ids.add(sid)
        recent_sessions_ctx.append(
            {
                "session_id": sid,
                "date": (s.completed_at or s.started_at).date().isoformat(),
                "workout_day_name": s.workout_day_name_snapshot,
                "total_volume_kg": s.total_volume_kg,
                "completed_sets": s.total_completed_sets,
                "duration_min": round(s.duration_sec / 60.0, 1),
                "muscles": list((s.muscle_contributions_json or {}).keys()),
                "exercises": [
                    {
                        "exercise_id": str(se.exercise_id),
                        "name": se.exercise_name_snapshot,
                        "volume_kg": se.exercise_volume_kg,
                        "completed_sets": se.completed_sets,
                        "estimated_1rm_kg": se.estimated_1rm_kg,
                    }
                    for se in s.exercises
                ],
            }
        )

    prs = db.scalars(
        select(PersonalRecord)
        .where(PersonalRecord.user_id == user_id)
        .options(selectinload(PersonalRecord.exercise))
        .order_by(PersonalRecord.achieved_at.desc())
        .limit(20)
    ).all()
    pr_ctx = [
        {
            "exercise_id": str(p.exercise_id),
            "exercise_name": p.exercise.name if p.exercise else "",
            "record_type": p.record_type,
            "value": p.value,
            "date": p.achieved_at.date().isoformat(),
        }
        for p in prs
    ]

    # Recovery & readiness (including strict pain/avoid override flags)
    rec_rows = db.scalars(
        select(MuscleRecoveryEstimate)
        .where(MuscleRecoveryEstimate.user_id == user_id)
        .options(selectinload(MuscleRecoveryEstimate.individual_muscle).selectinload(IndividualMuscle.muscle_group))
        .order_by(MuscleRecoveryEstimate.trained_at.desc())
    ).all()
    latest_rec: dict[uuid.UUID, MuscleRecoveryEstimate] = {}
    for rr in rec_rows:
        latest_rec.setdefault(rr.individual_muscle_id, rr)

    readiness_rows = db.scalars(
        select(MuscleReadinessAssessment)
        .where(
            MuscleReadinessAssessment.user_id == user_id,
            MuscleReadinessAssessment.assessed_at >= now - timedelta(hours=72),
        )
        .options(selectinload(MuscleReadinessAssessment.individual_muscle).selectinload(IndividualMuscle.muscle_group))
        .order_by(MuscleReadinessAssessment.assessed_at.desc())
    ).all()
    latest_ready: dict[uuid.UUID, MuscleReadinessAssessment] = {}
    for ar in readiness_rows:
        latest_ready.setdefault(ar.individual_muscle_id, ar)

    recovering_muscles: list[dict] = []
    ready_muscles: list[str] = []
    pain_or_avoid_slugs: set[str] = set()
    pain_or_avoid_names: list[str] = []

    for mid, rec in latest_rec.items():
        dyn_state, rem_h, _ = compute_dynamic_recovery_state(rec.trained_at, rec.estimated_recovery_hours, now=now)
        grp_name = rec.individual_muscle.muscle_group.name
        grp_slug = rec.individual_muscle.muscle_group.slug
        if dyn_state in ("recently_trained", "recovering") and rem_h > 0:
            recovering_muscles.append(
                {
                    "muscle": rec.individual_muscle.anatomical_name,
                    "group_slug": grp_slug,
                    "group_name": grp_name,
                    "remaining_hours": rem_h,
                }
            )
        elif dyn_state == "recovery_window_reached":
            ready_muscles.append(rec.individual_muscle.anatomical_name)

    for mid, ar in latest_ready.items():
        if ar.unusual_pain or ar.computed_status == "avoid_demanding_training":
            pain_or_avoid_slugs.add(ar.individual_muscle.muscle_group.slug)
            pain_or_avoid_slugs.add(ar.individual_muscle.slug)
            if ar.individual_muscle.muscle_group.name not in pain_or_avoid_names:
                pain_or_avoid_names.append(ar.individual_muscle.muscle_group.name)

    balance = get_muscle_balance_report(db, user_id, period_days=7, save_snapshot=False)
    load = get_training_load(db, user_id)

    # Filter exercise catalog by user's location & equipment for grounded suggestions
    all_exercises = db.scalars(
        select(Exercise)
        .where(or_(Exercise.created_by_user_id.is_(None), Exercise.created_by_user_id == user_id))
        .options(
            selectinload(Exercise.equipment),
            selectinload(Exercise.muscle_mappings)
            .selectinload(ExerciseMuscleMapping.individual_muscle)
            .selectinload(IndividualMuscle.muscle_group),
        )
    ).all()
    user_loc = profile.workout_location if profile else "both"
    allowed_eq = set(eq_slugs) | {"bodyweight"} if eq_slugs else None

    safe_exercises: list[dict] = []
    valid_exercise_ids: set[str] = set()
    for ex in all_exercises:
        valid_exercise_ids.add(str(ex.id))
        if user_loc in ("gym", "home") and ex.location_support not in (user_loc, "both"):
            continue
        if allowed_eq is not None and ex.equipment and ex.equipment.slug not in allowed_eq:
            continue
        prim_slugs = {
            m.individual_muscle.muscle_group.slug
            for m in ex.muscle_mappings
            if m.role == "primary"
        }
        prim_names = sorted({
            m.individual_muscle.muscle_group.name
            for m in ex.muscle_mappings
            if m.role == "primary"
        })
        if prim_slugs & pain_or_avoid_slugs:
            continue  # Exclude exercises primarily loading pain-flagged muscles
        safe_exercises.append(
            {
                "exercise_id": str(ex.id),
                "slug": ex.slug,
                "name": ex.name,
                "equipment": ex.equipment.name if ex.equipment else "Bodyweight",
                "primary_muscles": prim_names,
                "primary_slugs": sorted(prim_slugs),
                "suggested_sets": ex.suggested_sets,
                "suggested_reps": ex.suggested_reps,
            }
        )

    next_split_day: str | None = None
    if active_split and active_split.days:
        ordered = sorted(active_split.days, key=lambda d: d.day_order)
        training_days = [d for d in ordered if not d.is_rest_day] or ordered
        next_split_day = training_days[len(sessions) % len(training_days)].name

    return {
        "as_of": now.isoformat(),
        "profile": {
            "name": profile.name if profile else "Athlete",
            "experience_level": profile.experience_level if profile else "beginner",
            "primary_goal": primary_goal.goal_type if primary_goal else "general_fitness",
            "workout_location": user_loc,
            "weekly_frequency": profile.weekly_frequency if profile else 3,
            "preferred_duration_min": profile.preferred_duration_min if profile else 60,
            "equipment_slugs": eq_slugs,
        },
        "active_split": {
            "name": active_split.name if active_split else None,
            "days_per_week": active_split.days_per_week if active_split else None,
            "next_scheduled_day": next_split_day,
        },
        "has_workout_history": len(recent_sessions_ctx) > 0,
        "recent_sessions": recent_sessions_ctx,
        "personal_records": pr_ctx,
        "recovering_muscles": recovering_muscles,
        "ready_muscles": ready_muscles,
        "pain_or_avoid_muscles": pain_or_avoid_names,
        "pain_or_avoid_slugs": sorted(pain_or_avoid_slugs),
        "neglected_muscles": balance.neglected_muscle_groups,
        "training_load": {
            "weekly_workouts": load.current_week.workout_count,
            "weekly_volume_kg": load.current_week.total_volume_kg,
            "weekly_sets": load.current_week.total_working_sets,
            "spike_detected": load.spike_detected,
            "workload_spike_pct": load.current_week.workload_spike_pct,
            "fatigue_status": load.fatigue_status,
            "recommendation": load.recommendation,
        },
        "safe_available_exercises": safe_exercises[:30],
        "_valid_session_ids": valid_session_ids,
        "_valid_exercise_ids": valid_exercise_ids,
    }
