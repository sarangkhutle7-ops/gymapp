"""Weekly and monthly analytics report builder grounded in persisted user records."""

from __future__ import annotations

import uuid
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta, timezone

from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.engines.recovery_engine import compute_dynamic_recovery_state
from app.models.advanced import ProgressiveOverloadHistory
from app.models.intelligence import (
    MuscleRecoveryEstimate,
    MuscleStimulusHistory,
)
from app.models.planning import IndividualMuscle, MuscleGroup
from app.models.user import BodyMeasurement, UserProfile
from app.models.workout import PersonalRecord, WorkoutSession
from app.schemas.ai_reports import (
    MonthlyReportResponse,
    MonthlyWeightPoint,
    WeeklyReportResponse,
)


def build_weekly_report(
    db: Session,
    user_id: uuid.UUID,
    start_date: date,
    end_date: date,
) -> WeeklyReportResponse:
    start_dt = datetime.combine(start_date, datetime.min.time(), tzinfo=timezone.utc)
    end_dt = datetime.combine(end_date + timedelta(days=1), datetime.min.time(), tzinfo=timezone.utc)

    profile = db.get(UserProfile, user_id)
    sessions = db.scalars(
        select(WorkoutSession).where(
            WorkoutSession.user_id == user_id,
            WorkoutSession.status == "completed",
            WorkoutSession.completed_at >= start_dt,
            WorkoutSession.completed_at < end_dt,
        )
    ).all()

    total_sets = sum(s.total_completed_sets for s in sessions)
    total_reps = sum(s.total_reps for s in sessions)
    total_vol = round(sum(s.total_volume_kg for s in sessions), 2)

    days_span = max(1, (end_date - start_date).days + 1)
    expected_sessions = max(1.0, (profile.weekly_frequency if profile else 3) * (days_span / 7.0))
    consistency = round(min(100.0, (len(sessions) / expected_sessions) * 100.0), 1)

    stim_rows = db.scalars(
        select(MuscleStimulusHistory)
        .where(
            MuscleStimulusHistory.user_id == user_id,
            MuscleStimulusHistory.recorded_at >= start_dt,
            MuscleStimulusHistory.recorded_at < end_dt,
        )
        .options(selectinload(MuscleStimulusHistory.individual_muscle).selectinload(IndividualMuscle.muscle_group))
    ).all()

    group_stim: dict[str, float] = defaultdict(float)
    group_sessions: dict[str, set[uuid.UUID]] = defaultdict(set)
    for sr in stim_rows:
        gname = sr.individual_muscle.muscle_group.name
        factor = 0.5 if sr.individual_muscle.side in ("left", "right") else 1.0
        group_stim[gname] += sr.stimulus_score * factor
        group_sessions[gname].add(sr.session_id)

    freq_map = {k: len(v) for k, v in sorted(group_sessions.items())}
    stim_map = {k: round(v, 2) for k, v in sorted(group_stim.items())}

    all_leaf_groups = [
        g.name
        for g in db.scalars(select(MuscleGroup).order_by(MuscleGroup.display_order)).all()
        if g.slug not in ("chest", "back", "shoulders")
    ]
    neglected = [name for name in all_leaf_groups if freq_map.get(name, 0) == 0]

    # Recovery trends
    now = datetime.now(timezone.utc)
    rec_rows = db.scalars(
        select(MuscleRecoveryEstimate)
        .where(MuscleRecoveryEstimate.user_id == user_id)
        .options(selectinload(MuscleRecoveryEstimate.individual_muscle))
        .order_by(MuscleRecoveryEstimate.trained_at.desc())
    ).all()
    latest_rec: dict[uuid.UUID, MuscleRecoveryEstimate] = {}
    for r in rec_rows:
        latest_rec.setdefault(r.individual_muscle_id, r)

    recovering: list[str] = []
    ready: list[str] = []
    for r in latest_rec.values():
        st, rem, _ = compute_dynamic_recovery_state(r.trained_at, r.estimated_recovery_hours, now=now)
        if st in ("recently_trained", "recovering") and rem > 0:
            recovering.append(f"{r.individual_muscle.anatomical_name} ({rem}h)")
        elif st == "recovery_window_reached":
            ready.append(r.individual_muscle.anatomical_name)

    overload_rows = db.scalars(
        select(ProgressiveOverloadHistory)
        .where(
            ProgressiveOverloadHistory.user_id == user_id,
            ProgressiveOverloadHistory.recorded_at >= start_dt,
            ProgressiveOverloadHistory.recorded_at < end_dt,
            ProgressiveOverloadHistory.trend_status == "improved",
        )
        .order_by(ProgressiveOverloadHistory.recorded_at.desc())
        .limit(8)
    ).all()
    highlights = [
        f"{r.max_weight_kg} kg × {r.best_reps} reps ({r.recommendation_code.replace('_', ' ')})"
        for r in overload_rows
    ]

    return WeeklyReportResponse(
        start_date=start_date,
        end_date=end_date,
        completed_workouts=len(sessions),
        total_sets=total_sets,
        total_repetitions=total_reps,
        total_volume_kg=total_vol,
        consistency_pct=consistency,
        muscle_group_frequency=freq_map,
        estimated_muscle_stimulus=stim_map,
        recovering_muscles=recovering[:8],
        ready_muscles=ready[:8],
        strength_highlights=highlights,
        potentially_neglected_muscles=neglected[:8],
    )


def build_monthly_report(
    db: Session,
    user_id: uuid.UUID,
    start_date: date,
    end_date: date,
) -> MonthlyReportResponse:
    start_dt = datetime.combine(start_date, datetime.min.time(), tzinfo=timezone.utc)
    end_dt = datetime.combine(end_date + timedelta(days=1), datetime.min.time(), tzinfo=timezone.utc)
    span_days = max(1, (end_date - start_date).days + 1)
    prev_start_dt = start_dt - timedelta(days=span_days)

    profile = db.get(UserProfile, user_id)
    sessions = db.scalars(
        select(WorkoutSession).where(
            WorkoutSession.user_id == user_id,
            WorkoutSession.status == "completed",
            WorkoutSession.completed_at >= start_dt,
            WorkoutSession.completed_at < end_dt,
        )
    ).all()
    prev_sessions = db.scalars(
        select(WorkoutSession).where(
            WorkoutSession.user_id == user_id,
            WorkoutSession.status == "completed",
            WorkoutSession.completed_at >= prev_start_dt,
            WorkoutSession.completed_at < start_dt,
        )
    ).all()

    total_vol = round(sum(s.total_volume_kg for s in sessions), 2)
    prev_vol = round(sum(s.total_volume_kg for s in prev_sessions), 2)
    vol_change = round(((total_vol - prev_vol) / prev_vol) * 100.0, 1) if prev_vol > 0 else None

    expected = max(1.0, (profile.weekly_frequency if profile else 3) * (span_days / 7.0))
    consistency = round(min(100.0, (len(sessions) / expected) * 100.0), 1)

    measurements = db.scalars(
        select(BodyMeasurement)
        .where(
            BodyMeasurement.user_id == user_id,
            BodyMeasurement.recorded_at >= start_dt,
            BodyMeasurement.recorded_at < end_dt,
        )
        .order_by(BodyMeasurement.recorded_at.asc())
    ).all()
    weight_pts = [
        MonthlyWeightPoint(recorded_date=m.recorded_at.date(), weight_kg=m.weight_kg, bmi=m.bmi)
        for m in measurements
    ]

    prs = db.scalars(
        select(PersonalRecord)
        .where(
            PersonalRecord.user_id == user_id,
            PersonalRecord.achieved_at >= start_dt,
            PersonalRecord.achieved_at < end_dt,
        )
        .options(selectinload(PersonalRecord.exercise))
        .order_by(PersonalRecord.achieved_at.desc())
    ).all()
    pr_highlights = [
        f"{p.exercise.name if p.exercise else ''}: {p.record_type} = {p.value} ({p.achieved_at.date()})"
        for p in prs[:10]
    ]

    dist_counter: Counter[str] = Counter()
    for s in sessions:
        for m_slug, val in (s.muscle_contributions_json or {}).items():
            dist_counter[m_slug] += float(val)

    overload_counts: Counter[str] = Counter(
        db.scalars(
            select(ProgressiveOverloadHistory.trend_status).where(
                ProgressiveOverloadHistory.user_id == user_id,
                ProgressiveOverloadHistory.recorded_at >= start_dt,
                ProgressiveOverloadHistory.recorded_at < end_dt,
            )
        ).all()
    )
    trends = [f"{k}: {v} logged exercise session(s)" for k, v in overload_counts.items()]

    return MonthlyReportResponse(
        start_date=start_date,
        end_date=end_date,
        completed_workouts=len(sessions),
        total_volume_kg=total_vol,
        previous_period_volume_kg=prev_vol,
        volume_change_pct=vol_change,
        weekly_consistency_pct=consistency,
        weight_progression=weight_pts,
        personal_records_count=len(prs),
        personal_record_highlights=pr_highlights,
        training_distribution={k: round(v, 2) for k, v in dist_counter.most_common(12)},
        exercise_performance_trends=trends,
    )
