"""Deterministic workout volume, bodyweight system-load, e1RM, and PR calculations."""

from __future__ import annotations

from dataclasses import dataclass

DEFAULT_FALLBACK_BODYWEIGHT_KG = 70.0

# Approximate fraction of body mass moved during common bodyweight exercises
BODYWEIGHT_LOAD_FACTORS: dict[str, float] = {
    "pull-up": 0.95,
    "chest-dip": 0.95,
    "hanging-leg-raise": 0.45,
    "push-up": 0.64,
    "plank": 0.60,
    "standing-calf-raise": 1.0,
}


@dataclass(frozen=True)
class SetMetricsInput:
    modality: str
    exercise_slug: str
    set_type: str  # warmup | working | drop | failure
    weight_kg: float
    reps: int
    duration_sec: int | None
    distance_m: float | None
    is_completed: bool
    user_bodyweight_kg: float | None = None


@dataclass(frozen=True)
class SetMetricsResult:
    system_load_kg: float | None
    effective_volume_kg: float
    external_volume_kg: float
    estimated_1rm_kg: float | None
    counts_toward_working_totals: bool


def estimate_1rm(load_kg: float, reps: int) -> float | None:
    """Estimate 1RM using Epley formula for working sets of 1-15 reps."""
    if load_kg <= 0 or reps <= 0 or reps > 15:
        return None
    if reps == 1:
        return round(load_kg, 2)
    return round(load_kg * (1.0 + reps / 30.0), 2)


def compute_set_metrics(item: SetMetricsInput) -> SetMetricsResult:
    """Compute effective system load, volume, external volume, and e1RM for one set."""
    if not item.is_completed:
        return SetMetricsResult(
            system_load_kg=None,
            effective_volume_kg=0.0,
            external_volume_kg=0.0,
            estimated_1rm_kg=None,
            counts_toward_working_totals=False,
        )

    is_working = item.set_type != "warmup"
    bw = item.user_bodyweight_kg if (item.user_bodyweight_kg and item.user_bodyweight_kg > 0) else DEFAULT_FALLBACK_BODYWEIGHT_KG

    system_load: float | None = None
    external_vol = 0.0
    effective_vol = 0.0
    e1rm: float | None = None

    if item.modality == "bodyweight":
        factor = BODYWEIGHT_LOAD_FACTORS.get(item.exercise_slug, 0.70)
        system_load = round((bw * factor) + max(0.0, item.weight_kg), 2)
        external_vol = max(0.0, item.weight_kg) * max(0, item.reps)
        effective_vol = system_load * max(0, item.reps)
        if is_working:
            e1rm = estimate_1rm(system_load, item.reps)
    elif item.modality == "assisted":
        # weight_kg represents assistance counterweight subtracted from bodyweight
        system_load = round(max(0.0, bw - max(0.0, item.weight_kg)), 2)
        external_vol = 0.0
        effective_vol = system_load * max(0, item.reps)
        if is_working:
            e1rm = estimate_1rm(system_load, item.reps)
    elif item.modality == "timed":
        # Timed isometric/cardio sets track duration & optional external load
        system_load = round(max(0.0, item.weight_kg), 2) if item.weight_kg > 0 else None
        external_vol = round(max(0.0, item.weight_kg) * ((item.duration_sec or 0) / 10.0), 2)
        effective_vol = external_vol
    elif item.modality == "distance":
        system_load = round(max(0.0, item.weight_kg), 2) if item.weight_kg > 0 else None
        external_vol = round(max(0.0, item.weight_kg) * ((item.distance_m or 0.0) / 10.0), 2)
        effective_vol = external_vol
    else:
        # weighted / unilateral
        load = max(0.0, item.weight_kg)
        system_load = round(load, 2)
        external_vol = round(load * max(0, item.reps), 2)
        effective_vol = external_vol
        if is_working:
            e1rm = estimate_1rm(load, item.reps)

    if not is_working:
        # Exclude warm-up sets from working-set volume totals while still storing system_load
        return SetMetricsResult(
            system_load_kg=system_load,
            effective_volume_kg=0.0,
            external_volume_kg=0.0,
            estimated_1rm_kg=None,
            counts_toward_working_totals=False,
        )

    return SetMetricsResult(
        system_load_kg=system_load,
        effective_volume_kg=round(effective_vol, 2),
        external_volume_kg=round(external_vol, 2),
        estimated_1rm_kg=e1rm,
        counts_toward_working_totals=True,
    )
