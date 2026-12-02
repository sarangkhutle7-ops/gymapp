"""Configurable deterministic muscle stimulus calculation engine."""

from __future__ import annotations

import uuid
from collections import defaultdict
from dataclasses import dataclass, field

STIMULUS_DISCLAIMER = (
    "Estimated training stimulus is derived from logged sets, effort (RIR), and muscle "
    "contribution weights; it is not a direct physiological or EMG activation measurement."
)

DEFAULT_STIMULUS_CONFIG: dict = {
    "version": "v1.0.0",
    "role_priority": {"primary": 3, "secondary": 2, "stabilizer": 1},
    "rir_effort_tiers": [
        {"max_rir": 0.5, "multiplier": 1.15},
        {"max_rir": 1.5, "multiplier": 1.08},
        {"max_rir": 3.0, "multiplier": 1.00},
        {"max_rir": 5.0, "multiplier": 0.85},
        {"max_rir": 10.0, "multiplier": 0.70},
    ],
    "default_effort_multiplier": 1.0,
    "modality_factors": {
        "weighted": 1.0,
        "unilateral": 1.0,
        "bodyweight": 0.95,
        "assisted": 0.85,
        "timed": 0.65,
        "distance": 0.75,
    },
}


@dataclass(frozen=True)
class MuscleMappingInput:
    individual_muscle_id: uuid.UUID
    muscle_slug: str
    side: str  # left | right | bilateral
    role: str  # primary | secondary | stabilizer
    contribution_weight: float


@dataclass(frozen=True)
class CompletedSetStimulusInput:
    exercise_id: uuid.UUID
    exercise_slug: str
    modality: str
    difficulty: str
    exercise_side: str  # bilateral | left | right
    set_side: str  # bilateral | left | right
    set_type: str  # warmup | working | drop | failure
    is_completed: bool
    rir: float | None
    effective_volume_kg: float
    mappings: list[MuscleMappingInput] = field(default_factory=list)


@dataclass(frozen=True)
class MuscleStimulusBreakdown:
    individual_muscle_id: uuid.UUID
    muscle_slug: str
    stimulus_score: float
    effective_sets: float
    primary_sets: float
    secondary_sets: float
    volume_kg: float
    avg_rir: float | None
    max_difficulty: str
    calculation_inputs: dict


def _effort_multiplier(rir: float | None, config: dict) -> float:
    if rir is None:
        return float(config.get("default_effort_multiplier", 1.0))
    for tier in config.get("rir_effort_tiers", DEFAULT_STIMULUS_CONFIG["rir_effort_tiers"]):
        if rir <= float(tier["max_rir"]):
            return float(tier["multiplier"])
    return 0.70


def calculate_session_muscle_stimulus(
    sets_input: list[CompletedSetStimulusInput],
    config: dict | None = None,
) -> list[MuscleStimulusBreakdown]:
    """Compute per-individual-muscle stimulus without double-counting or warmup inflation."""
    cfg = config or DEFAULT_STIMULUS_CONFIG
    role_priority = cfg.get("role_priority", DEFAULT_STIMULUS_CONFIG["role_priority"])
    modality_factors = cfg.get("modality_factors", DEFAULT_STIMULUS_CONFIG["modality_factors"])

    # Accumulators keyed by individual_muscle_id
    acc_score: dict[uuid.UUID, float] = defaultdict(float)
    acc_eff_sets: dict[uuid.UUID, float] = defaultdict(float)
    acc_prim_sets: dict[uuid.UUID, float] = defaultdict(float)
    acc_sec_sets: dict[uuid.UUID, float] = defaultdict(float)
    acc_vol: dict[uuid.UUID, float] = defaultdict(float)
    acc_rirs: dict[uuid.UUID, list[float]] = defaultdict(list)
    acc_slug: dict[uuid.UUID, str] = {}
    acc_diff: dict[uuid.UUID, str] = {}
    acc_exercises: dict[uuid.UUID, set[str]] = defaultdict(set)

    diff_rank = {"beginner": 1, "intermediate": 2, "advanced": 3}

    for s in sets_input:
        if not s.is_completed or s.set_type == "warmup":
            continue

        # Deduplicate mappings per muscle within the same exercise (take highest role priority/weight)
        dedup_map: dict[uuid.UUID, MuscleMappingInput] = {}
        for m in s.mappings:
            prev = dedup_map.get(m.individual_muscle_id)
            if prev is None:
                dedup_map[m.individual_muscle_id] = m
            else:
                prev_rank = (role_priority.get(prev.role, 0), prev.contribution_weight)
                cur_rank = (role_priority.get(m.role, 0), m.contribution_weight)
                if cur_rank > prev_rank:
                    dedup_map[m.individual_muscle_id] = m

        active_side = s.set_side if s.set_side != "bilateral" else s.exercise_side
        effort = _effort_multiplier(s.rir, cfg)
        mod_factor = float(modality_factors.get(s.modality, 1.0))

        for m in dedup_map.values():
            # For unilateral sets (left-only or right-only), skip the non-trained limb
            if active_side in ("left", "right") and m.side in ("left", "right") and m.side != active_side:
                continue

            set_stimulus = 1.0 * m.contribution_weight * effort * mod_factor
            acc_slug[m.individual_muscle_id] = m.muscle_slug
            acc_score[m.individual_muscle_id] += set_stimulus
            acc_eff_sets[m.individual_muscle_id] += m.contribution_weight
            if m.role == "primary":
                acc_prim_sets[m.individual_muscle_id] += 1.0
            elif m.role == "secondary":
                acc_sec_sets[m.individual_muscle_id] += 1.0
            acc_vol[m.individual_muscle_id] += s.effective_volume_kg * m.contribution_weight
            if s.rir is not None:
                acc_rirs[m.individual_muscle_id].append(s.rir)
            acc_exercises[m.individual_muscle_id].add(s.exercise_slug)

            prev_d = acc_diff.get(m.individual_muscle_id, "beginner")
            if diff_rank.get(s.difficulty, 1) > diff_rank.get(prev_d, 1):
                acc_diff[m.individual_muscle_id] = s.difficulty

    results: list[MuscleStimulusBreakdown] = []
    for mid, raw_score in acc_score.items():
        rirs = acc_rirs.get(mid, [])
        avg_rir = round(sum(rirs) / len(rirs), 2) if rirs else None
        results.append(
            MuscleStimulusBreakdown(
                individual_muscle_id=mid,
                muscle_slug=acc_slug[mid],
                stimulus_score=round(raw_score, 3),
                effective_sets=round(acc_eff_sets[mid], 2),
                primary_sets=round(acc_prim_sets[mid], 2),
                secondary_sets=round(acc_sec_sets[mid], 2),
                volume_kg=round(acc_vol[mid], 2),
                avg_rir=avg_rir,
                max_difficulty=acc_diff.get(mid, "intermediate"),
                calculation_inputs={
                    "exercises": sorted(acc_exercises[mid]),
                    "avg_rir": avg_rir,
                    "effective_sets": round(acc_eff_sets[mid], 2),
                    "primary_sets": round(acc_prim_sets[mid], 2),
                    "secondary_sets": round(acc_sec_sets[mid], 2),
                    "weighted_volume_kg": round(acc_vol[mid], 2),
                },
            )
        )

    return sorted(results, key=lambda r: r.stimulus_score, reverse=True)
