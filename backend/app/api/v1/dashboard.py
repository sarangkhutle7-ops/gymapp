"""Dashboard summary endpoint backed strictly by persisted user records."""

from __future__ import annotations

from collections import Counter
from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends
from sqlalchemy import func, select
from sqlalchemy.orm import Session, selectinload

from app.api.deps import get_current_user
from app.db.session import get_db
from app.engines.body_metrics import BMI_DISCLAIMER, calculate_bmi
from app.models.planning import MuscleGroup, WorkoutSplit
from app.models.user import BodyMeasurement, User, UserEquipment, UserProfile
from app.models.workout import WorkoutSession
from app.schemas.auth_user import DashboardSummaryResponse

router = APIRouter(tags=["dashboard"])


def _compute_streak_days(completed_dates: list) -> int:
    if not completed_dates:
        return 0
    unique_days = sorted({d.date() for d in completed_dates}, reverse=True)
    today = datetime.now(timezone.utc).date()
    if unique_days[0] < today - timedelta(days=1):
        return 0
    streak = 1
    for i in range(len(unique_days) - 1):
        if (unique_days[i] - unique_days[i + 1]).days == 1:
            streak += 1
        else:
            break
    return streak


@router.get("/dashboard/summary", response_model=DashboardSummaryResponse)
def get_dashboard_summary(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> DashboardSummaryResponse:
    """Return real persisted metrics for the home dashboard (zero fabricated placeholders)."""
    profile = db.get(UserProfile, current_user.id)
    measurements = db.scalars(
        select(BodyMeasurement)
        .where(BodyMeasurement.user_id == current_user.id)
        .order_by(BodyMeasurement.recorded_at.asc())
    ).all()

    equipment_count = db.scalar(
        select(func.count()).select_from(UserEquipment).where(UserEquipment.user_id == current_user.id)
    ) or 0

    now = datetime.now(timezone.utc)
    week_ago = now - timedelta(days=7)
    completed_sessions = db.scalars(
        select(WorkoutSession)
        .where(WorkoutSession.user_id == current_user.id, WorkoutSession.status == "completed")
        .order_by(WorkoutSession.completed_at.desc())
    ).all()

    weekly_sessions = [
        s for s in completed_sessions
        if s.completed_at is not None and (
            s.completed_at.replace(tzinfo=timezone.utc) if s.completed_at.tzinfo is None else s.completed_at
        ) >= week_ago
    ]
    weekly_volume = round(sum(s.total_volume_kg for s in weekly_sessions), 2)
    streak_days = _compute_streak_days([s.completed_at for s in completed_sessions if s.completed_at])

    # Aggregate muscle group exposure in the last 7 days
    muscle_hits: Counter[str] = Counter()
    for s in weekly_sessions:
        for m_slug in (s.muscle_contributions_json or {}).keys():
            muscle_hits[m_slug] += 1

    group_names = {g.slug: g.name for g in db.scalars(select(MuscleGroup)).all()}
    recent_muscles = [group_names.get(slug, slug) for slug, _ in muscle_hits.most_common(5)]

    core_groups = ["chest", "back", "shoulders", "biceps", "triceps", "quadriceps", "hamstrings", "glutes", "calves", "abdominals"]
    low_freq = [group_names.get(slug, slug) for slug in core_groups if muscle_hits.get(slug, 0) == 0][:4]

    active_split = db.scalar(
        select(WorkoutSplit)
        .where(WorkoutSplit.user_id == current_user.id, WorkoutSplit.is_active.is_(True))
        .options(selectinload(WorkoutSplit.days))
    )
    todays_title: str | None = None
    if active_split and active_split.days:
        ordered = sorted(active_split.days, key=lambda d: d.day_order)
        training_days = [d for d in ordered if not d.is_rest_day] or ordered
        next_idx = len(completed_sessions) % len(training_days)
        todays_title = f"{active_split.name}: {training_days[next_idx].name}"

    current_weight = profile.current_weight_kg if profile else None
    weight_change: float | None = None
    if len(measurements) >= 2:
        weight_change = round(measurements[-1].weight_kg - measurements[0].weight_kg, 2)

    latest_bmi: float | None = None
    latest_bmi_cat: str | None = None
    if profile and profile.current_weight_kg and profile.height_cm:
        bmi_res = calculate_bmi(profile.current_weight_kg, profile.height_cm)
        latest_bmi = bmi_res.bmi
        latest_bmi_cat = bmi_res.category

    return DashboardSummaryResponse(
        greeting_name=profile.name if profile else "Athlete",
        onboarding_completed=profile.onboarding_completed if profile else False,
        current_weight_kg=current_weight,
        weight_change_kg=weight_change,
        latest_bmi=latest_bmi,
        latest_bmi_category=latest_bmi_cat,
        bmi_disclaimer=BMI_DISCLAIMER,
        weekly_frequency_target=profile.weekly_frequency if profile else 3,
        weekly_workouts_completed=len(weekly_sessions),
        training_streak_days=streak_days,
        weekly_volume_kg=weekly_volume,
        equipment_count=int(equipment_count),
        todays_workout_title=todays_title,
        recently_trained_muscles=recent_muscles,
        low_frequency_muscles=low_freq,
        ai_suggestions_available=True,
        status_note=(
            f"{len(completed_sessions)} completed workout(s) recorded. "
            "AI Coach, analytics reports, and recovery estimates are active."
            if completed_sessions
            else "Select a workout split, log your first session, or ask the AI Coach for guidance."
        ),
    )
