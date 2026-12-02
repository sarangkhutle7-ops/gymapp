"""Configurable, evidence-informed, explainable muscle recovery estimation engine."""

from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timedelta, timezone

RECOVERY_ACCURACY_DISCLAIMER = (
    "Estimated recovery windows are evidence-informed projections based on logged workload "
    "and self-reported inputs. They do not directly measure physiological tissue recovery."
)

DEFAULT_RECOVERY_CONFIG: dict = {
    "version": "v1.0.0",
    "min_recovery_hours": 18.0,
    "max_recovery_hours": 96.0,
    "difficulty_multipliers": {"beginner": 0.95, "intermediate": 1.0, "advanced": 1.08},
    "soreness_multipliers": {"none": 1.0, "mild": 1.04, "moderate": 1.12, "severe": 1.25},
    "fatigue_multipliers": {"normal": 1.0, "slightly_tired": 1.05, "very_tired": 1.12},
}


@dataclass(frozen=True)
class RecoveryEstimationInput:
    muscle_slug: str
    base_recovery_hours: int
    is_large_muscle: bool
    stimulus_score: float
    effective_sets: float
    volume_kg: float
    avg_rir: float | None
    max_difficulty: str
    trained_at: datetime
    prior_sessions_7d: int = 0
    days_since_previous_session: int | None = None
    sleep_hours_prior: float | None = None
    reported_soreness: str | None = None
    reported_fatigue: str | None = None


@dataclass(frozen=True)
class RecoveryEstimationOutput:
    estimated_recovery_hours: float
    estimated_ready_at: datetime
    calculation_inputs: dict
    formula_breakdown: dict


def estimate_muscle_recovery(
    item: RecoveryEstimationInput,
    config: dict | None = None,
) -> RecoveryEstimationOutput:
    """Estimate a dynamic per-muscle recovery window and persist inputs + breakdown."""
    cfg = config or DEFAULT_RECOVERY_CONFIG
    base_hours = float(item.base_recovery_hours)

    # 1. Workload / stimulus scaling (0.80x light touch -> 1.35x high stimulus)
    if item.stimulus_score <= 1.5:
        stimulus_factor = 0.80
    elif item.stimulus_score <= 3.5:
        stimulus_factor = 0.95
    elif item.stimulus_score <= 6.0:
        stimulus_factor = 1.08
    elif item.stimulus_score <= 9.0:
        stimulus_factor = 1.22
    else:
        stimulus_factor = 1.35

    # 2. Intensity / RIR factor
    if item.avg_rir is None:
        rir_factor = 1.0
    elif item.avg_rir <= 1.0:
        rir_factor = 1.12
    elif item.avg_rir <= 2.5:
        rir_factor = 1.04
    elif item.avg_rir >= 4.0:
        rir_factor = 0.92
    else:
        rir_factor = 1.0

    # 3. Exercise difficulty factor
    diff_map = cfg.get("difficulty_multipliers", DEFAULT_RECOVERY_CONFIG["difficulty_multipliers"])
    difficulty_factor = float(diff_map.get(item.max_difficulty, 1.0))

    # 4. Prior history / repeated-bout adaptation vs detraining sensitivity
    if item.days_since_previous_session is not None and item.days_since_previous_session >= 14:
        history_factor = 1.10
    elif item.prior_sessions_7d >= 2:
        history_factor = 0.95
    else:
        history_factor = 1.0

    # 5. Sleep modifier
    if item.sleep_hours_prior is None:
        sleep_factor = 1.0
    elif item.sleep_hours_prior < 6.0:
        sleep_factor = 1.15
    elif item.sleep_hours_prior < 7.0:
        sleep_factor = 1.06
    elif item.sleep_hours_prior >= 8.0:
        sleep_factor = 0.95
    else:
        sleep_factor = 1.0

    # 6. User-reported soreness & fatigue modifiers
    sore_map = cfg.get("soreness_multipliers", DEFAULT_RECOVERY_CONFIG["soreness_multipliers"])
    fat_map = cfg.get("fatigue_multipliers", DEFAULT_RECOVERY_CONFIG["fatigue_multipliers"])
    soreness_factor = float(sore_map.get(item.reported_soreness or "none", 1.0))
    fatigue_factor = float(fat_map.get(item.reported_fatigue or "normal", 1.0))

    raw_hours = (
        base_hours
        * stimulus_factor
        * rir_factor
        * difficulty_factor
        * history_factor
        * sleep_factor
        * soreness_factor
        * fatigue_factor
    )
    min_h = float(cfg.get("min_recovery_hours", 18.0))
    max_h = float(cfg.get("max_recovery_hours", 96.0))
    clamped_hours = round(max(min_h, min(max_h, raw_hours)), 1)

    trained_utc = (
        item.trained_at.replace(tzinfo=timezone.utc)
        if item.trained_at.tzinfo is None
        else item.trained_at
    )
    ready_at = trained_utc + timedelta(hours=clamped_hours)

    inputs_snapshot = {
        "muscle_slug": item.muscle_slug,
        "base_recovery_hours": item.base_recovery_hours,
        "is_large_muscle": item.is_large_muscle,
        "stimulus_score": item.stimulus_score,
        "effective_sets": item.effective_sets,
        "volume_kg": item.volume_kg,
        "avg_rir": item.avg_rir,
        "max_difficulty": item.max_difficulty,
        "prior_sessions_7d": item.prior_sessions_7d,
        "days_since_previous_session": item.days_since_previous_session,
        "sleep_hours_prior": item.sleep_hours_prior,
        "reported_soreness": item.reported_soreness,
        "reported_fatigue": item.reported_fatigue,
    }

    breakdown = {
        "base_hours": base_hours,
        "stimulus_factor": stimulus_factor,
        "rir_factor": rir_factor,
        "difficulty_factor": difficulty_factor,
        "history_factor": history_factor,
        "sleep_factor": sleep_factor,
        "soreness_factor": soreness_factor,
        "fatigue_factor": fatigue_factor,
        "unclamped_hours": round(raw_hours, 2),
        "estimated_recovery_hours": clamped_hours,
    }

    return RecoveryEstimationOutput(
        estimated_recovery_hours=clamped_hours,
        estimated_ready_at=ready_at,
        calculation_inputs=inputs_snapshot,
        formula_breakdown=breakdown,
    )


def compute_dynamic_recovery_state(
    trained_at: datetime,
    estimated_recovery_hours: float,
    now: datetime | None = None,
) -> tuple[str, float, float]:
    """Return (visual_state, remaining_hours, recovery_progress_pct) from UTC timestamps."""
    ref = now or datetime.now(timezone.utc)
    if ref.tzinfo is None:
        ref = ref.replace(tzinfo=timezone.utc)
    t_utc = trained_at.replace(tzinfo=timezone.utc) if trained_at.tzinfo is None else trained_at

    elapsed_hours = max(0.0, (ref - t_utc).total_seconds() / 3600.0)
    remaining_hours = round(max(0.0, estimated_recovery_hours - elapsed_hours), 1)
    progress_pct = (
        100.0
        if estimated_recovery_hours <= 0
        else round(min(100.0, (elapsed_hours / estimated_recovery_hours) * 100.0), 1)
    )

    if elapsed_hours > 24 * 14:
        return "not_recently_trained", 0.0, 100.0
    if remaining_hours <= 0.0:
        return "recovery_window_reached", 0.0, 100.0
    if elapsed_hours < 12.0 or progress_pct < 35.0:
        return "recently_trained", remaining_hours, progress_pct
    return "recovering", remaining_hours, progress_pct
