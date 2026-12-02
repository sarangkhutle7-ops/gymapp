"""Systemic training load and fatigue management engine."""

from __future__ import annotations

from dataclasses import dataclass

FATIGUE_DISCLAIMER = (
    "Training load metrics compare your logged workload against your own recent baseline. "
    "They are not validated medical measurements and do not predict or prevent injuries."
)


@dataclass(frozen=True)
class WeeklyLoadPoint:
    workout_count: int
    total_working_sets: int
    total_volume_kg: float
    total_duration_sec: int
    avg_rir: float | None


@dataclass(frozen=True)
class FatigueAssessmentOutput:
    spike_detected: bool
    workload_spike_pct: float | None
    acute_chronic_ratio: float | None
    consistency_pct: float
    fatigue_status: str  # low | moderate | elevated | high_recovery_recommended
    recommendation: str
    suggest_rest_day: bool
    suggest_lighter_session: bool
    disclaimer: str = FATIGUE_DISCLAIMER


def assess_systemic_training_load(
    current_week: WeeklyLoadPoint,
    prior_weeks: list[WeeklyLoadPoint],
    *,
    weekly_frequency_target: int = 3,
    avg_sleep_hours: float | None = None,
    reported_fatigue: str | None = None,
    reported_soreness: str | None = None,
) -> FatigueAssessmentOutput:
    """Evaluate weekly workload spikes, consistency, sleep, and systemic fatigue."""
    consistency = round(
        min(100.0, (current_week.workout_count / max(1, weekly_frequency_target)) * 100.0),
        1,
    )

    non_zero_prior = [w for w in prior_weeks[-4:] if w.total_volume_kg > 0 or w.total_working_sets > 0]
    spike_pct: float | None = None
    acr: float | None = None
    spike_detected = False

    if len(non_zero_prior) >= 2:
        avg_vol = sum(w.total_volume_kg for w in non_zero_prior) / len(non_zero_prior)
        if avg_vol > 0:
            acr = round(current_week.total_volume_kg / avg_vol, 2)
            spike_pct = round(((current_week.total_volume_kg - avg_vol) / avg_vol) * 100.0, 1)
            if spike_pct >= 30.0:
                spike_detected = True

    high_effort = current_week.avg_rir is not None and current_week.avg_rir <= 1.2
    poor_sleep = avg_sleep_hours is not None and avg_sleep_hours < 6.0
    very_tired = reported_fatigue == "very_tired"
    severe_soreness = reported_soreness in ("moderate", "severe")

    stress_signals = sum([spike_detected, high_effort, poor_sleep, very_tired, severe_soreness])

    if (spike_detected and (poor_sleep or very_tired)) or stress_signals >= 3:
        return FatigueAssessmentOutput(
            spike_detected=spike_detected,
            workload_spike_pct=spike_pct,
            acute_chronic_ratio=acr,
            consistency_pct=consistency,
            fatigue_status="high_recovery_recommended",
            recommendation=(
                "Systemic training stress signals are elevated (workload spike, low sleep, or high fatigue). "
                "Schedule a rest day or switch your next workout to a lighter technique/recovery session."
            ),
            suggest_rest_day=True,
            suggest_lighter_session=True,
        )

    if spike_detected or stress_signals >= 2:
        return FatigueAssessmentOutput(
            spike_detected=spike_detected,
            workload_spike_pct=spike_pct,
            acute_chronic_ratio=acr,
            consistency_pct=consistency,
            fatigue_status="elevated",
            recommendation=(
                f"Weekly workload jumped {spike_pct:+.1f}% vs your recent baseline. "
                if spike_pct is not None
                else "Multiple fatigue indicators noted. "
            ) + "Hold weekly sets steady or reduce accessory volume slightly over the next 2-3 days.",
            suggest_rest_day=False,
            suggest_lighter_session=True,
        )

    if current_week.total_working_sets >= 12 or stress_signals == 1:
        return FatigueAssessmentOutput(
            spike_detected=False,
            workload_spike_pct=spike_pct,
            acute_chronic_ratio=acr,
            consistency_pct=consistency,
            fatigue_status="moderate",
            recommendation=(
                "Training load is progressing within a manageable range relative to your recent history. "
                "Keep sleep and rest days consistent."
            ),
            suggest_rest_day=False,
            suggest_lighter_session=False,
        )

    return FatigueAssessmentOutput(
        spike_detected=False,
        workload_spike_pct=spike_pct,
        acute_chronic_ratio=acr,
        consistency_pct=consistency,
        fatigue_status="low",
        recommendation="Current weekly training load is light relative to capacity. Continue following your planned split.",
        suggest_rest_day=False,
        suggest_lighter_session=False,
    )
