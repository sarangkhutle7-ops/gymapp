"""Configurable conservative progressive overload intelligence engine."""

from __future__ import annotations

from dataclasses import dataclass


@dataclass(frozen=True)
class ExerciseSessionPoint:
    max_weight_kg: float
    best_reps: int
    completed_sets: int
    total_volume_kg: float
    estimated_1rm_kg: float | None
    avg_rir: float | None


@dataclass(frozen=True)
class OverloadEvaluation:
    trend_status: str  # baseline | improved | maintained | declined
    recommendation_code: str  # increase_reps | increase_load | maintain_load | review_technique | reduce_load
    recommendation_text: str
    suggested_next_weight_kg: float | None
    suggested_next_reps: int | None
    consistency_pct: float


def evaluate_progressive_overload(
    current: ExerciseSessionPoint,
    prior_sessions: list[ExerciseSessionPoint],
    *,
    experience_level: str = "intermediate",
    primary_goal: str | None = "muscle_gain",
) -> OverloadEvaluation:
    """Compare current exercise performance against prior sessions with conservative progression."""
    if not prior_sessions:
        return OverloadEvaluation(
            trend_status="baseline",
            recommendation_code="maintain_load",
            recommendation_text=(
                f"Baseline recorded ({current.max_weight_kg} kg × {current.best_reps} reps). "
                "Log 1-2 additional sessions with consistent form before progressing load."
            ),
            suggested_next_weight_kg=current.max_weight_kg if current.max_weight_kg > 0 else None,
            suggested_next_reps=current.best_reps + 1 if current.best_reps > 0 else None,
            consistency_pct=100.0,
        )

    prev = prior_sessions[-1]
    cur_e1rm = current.estimated_1rm_kg or (current.max_weight_kg * (1 + current.best_reps / 30.0))
    prev_e1rm = prev.estimated_1rm_kg or (prev.max_weight_kg * (1 + prev.best_reps / 30.0))

    # Consistency across recent sessions (percentage maintaining >= 92% of prior e1RM or volume)
    recent_window = [*prior_sessions[-4:], current]
    stable_or_up = 0
    for i in range(1, len(recent_window)):
        p = recent_window[i - 1]
        c = recent_window[i]
        p_ref = p.estimated_1rm_kg or p.total_volume_kg
        c_ref = c.estimated_1rm_kg or c.total_volume_kg
        if p_ref <= 0 or c_ref >= p_ref * 0.92:
            stable_or_up += 1
    consistency = round((stable_or_up / max(1, len(recent_window) - 1)) * 100.0, 1)

    weight_delta = current.max_weight_kg - prev.max_weight_kg
    rep_delta = current.best_reps - prev.best_reps
    vol_delta = current.total_volume_kg - prev.total_volume_kg

    # Determine trend status
    if weight_delta > 0 or (weight_delta == 0 and rep_delta > 0) or cur_e1rm > prev_e1rm * 1.015:
        trend = "improved"
    elif cur_e1rm < prev_e1rm * 0.93 and vol_delta < 0:
        trend = "declined"
    else:
        trend = "maintained"

    # Check multi-session decline (last 2 consecutive drops)
    two_session_drop = False
    if len(prior_sessions) >= 2:
        prev2 = prior_sessions[-2]
        p2_e1rm = prev2.estimated_1rm_kg or prev2.total_volume_kg
        if cur_e1rm < prev_e1rm * 0.95 and prev_e1rm < p2_e1rm * 0.95:
            two_session_drop = True

    if two_session_drop:
        reduced_w = round(current.max_weight_kg * 0.90, 1) if current.max_weight_kg > 0 else None
        return OverloadEvaluation(
            trend_status="declined",
            recommendation_code="reduce_load",
            recommendation_text=(
                "Performance declined across two consecutive sessions. Consider a conservative "
                "10% load reduction or extra recovery day to restore bar speed and technique."
            ),
            suggested_next_weight_kg=reduced_w,
            suggested_next_reps=current.best_reps,
            consistency_pct=consistency,
        )

    if trend == "declined":
        return OverloadEvaluation(
            trend_status="declined",
            recommendation_code="review_technique",
            recommendation_text=(
                "Single-session dip compared to your previous workout. Maintain current weight, "
                "review technique, rest intervals, and sleep before attempting progression."
            ),
            suggested_next_weight_kg=current.max_weight_kg if current.max_weight_kg > 0 else None,
            suggested_next_reps=current.best_reps,
            consistency_pct=consistency,
        )

    # Conservative progression gates: require RIR room (>= 1.5) and hit rep ceiling for load bump
    rep_ceiling = 6 if primary_goal == "strength_development" else 10
    load_step = 2.5 if current.max_weight_kg >= 20 else 1.25
    rir_ok = current.avg_rir is None or current.avg_rir >= 1.5

    # Require at least 2 recent sessions at current weight before increasing weight (never jump blindly every session)
    sessions_at_current_weight = sum(
        1 for p in prior_sessions[-2:] if abs(p.max_weight_kg - current.max_weight_kg) < 0.1
    )

    if trend == "improved" and current.best_reps >= rep_ceiling and rir_ok and sessions_at_current_weight >= 1:
        next_w = round(current.max_weight_kg + load_step, 2) if current.max_weight_kg > 0 else None
        return OverloadEvaluation(
            trend_status="improved",
            recommendation_code="increase_load",
            recommendation_text=(
                f"Performance improved to {current.max_weight_kg} kg × {current.best_reps} reps "
                f"with controlled effort. You may add +{load_step} kg next session and reset to {max(5, rep_ceiling - 2)} reps."
            ),
            suggested_next_weight_kg=next_w,
            suggested_next_reps=max(5, rep_ceiling - 2),
            consistency_pct=consistency,
        )

    if rir_ok and current.best_reps < rep_ceiling + 2:
        return OverloadEvaluation(
            trend_status=trend,
            recommendation_code="increase_reps",
            recommendation_text=(
                f"Performance {trend} ({current.max_weight_kg} kg × {current.best_reps} reps). "
                "Keep the same weight next session and aim for +1 clean repetition with solid form."
            ),
            suggested_next_weight_kg=current.max_weight_kg if current.max_weight_kg > 0 else None,
            suggested_next_reps=current.best_reps + 1,
            consistency_pct=consistency,
        )

    return OverloadEvaluation(
        trend_status=trend,
        recommendation_code="maintain_load",
        recommendation_text=(
            "Effort is near maximal (low RIR). Maintain current load and rep targets to consolidate "
            "adaptations before progressing further."
        ),
        suggested_next_weight_kg=current.max_weight_kg if current.max_weight_kg > 0 else None,
        suggested_next_reps=current.best_reps,
        consistency_pct=consistency,
    )
