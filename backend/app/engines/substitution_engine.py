"""Smart exercise replacement ranking engine."""

from __future__ import annotations

import uuid
from dataclasses import dataclass, field

SUBSTITUTION_DISCLAIMER = (
    "Suggested alternatives target overlapping muscle groups for your available equipment, "
    "but different equipment and joint angles do not produce identical biomechanical stimulus."
)

DIFFICULTY_RANK = {"beginner": 1, "intermediate": 2, "advanced": 3}


@dataclass(frozen=True)
class ExerciseCandidateProfile:
    exercise_id: uuid.UUID
    slug: str
    name: str
    category: str
    modality: str
    difficulty: str
    location_support: str
    equipment_slug: str | None
    equipment_name: str | None
    thumbnail_url: str | None
    muscle_weights: dict[str, float] = field(default_factory=dict)  # muscle_group_slug -> max weight
    primary_groups: set[str] = field(default_factory=set)
    secondary_groups: set[str] = field(default_factory=set)


@dataclass(frozen=True)
class RankedReplacement:
    candidate: ExerciseCandidateProfile
    similarity_score: float
    why_suitable: str
    biomechanical_differences: str


def _cosine_similarity(a: dict[str, float], b: dict[str, float]) -> float:
    if not a or not b:
        return 0.0
    keys = set(a.keys()) | set(b.keys())
    dot = sum(a.get(k, 0.0) * b.get(k, 0.0) for k in keys)
    norm_a = sum(v * v for v in a.values()) ** 0.5
    norm_b = sum(v * v for v in b.values()) ** 0.5
    if norm_a == 0 or norm_b == 0:
        return 0.0
    return round(dot / (norm_a * norm_b), 3)


def rank_exercise_alternatives(
    original: ExerciseCandidateProfile,
    candidates: list[ExerciseCandidateProfile],
    *,
    user_equipment_slugs: set[str] | None = None,
    preferred_location: str | None = None,
    max_difficulty: str | None = None,
    curated_notes: dict[uuid.UUID, str] | None = None,
    limit: int = 6,
) -> list[RankedReplacement]:
    """Rank exercise alternatives by target muscle overlap, equipment, location, and difficulty."""
    max_diff_rank = DIFFICULTY_RANK.get(max_difficulty, 3) if max_difficulty else 3
    ranked: list[RankedReplacement] = []

    for cand in candidates:
        if cand.exercise_id == original.exercise_id:
            continue

        if preferred_location in ("gym", "home") and cand.location_support not in (preferred_location, "both"):
            continue

        if user_equipment_slugs is not None and len(user_equipment_slugs) > 0:
            allowed_eq = set(user_equipment_slugs) | {"bodyweight"}
            if cand.equipment_slug and cand.equipment_slug not in allowed_eq:
                continue

        if DIFFICULTY_RANK.get(cand.difficulty, 2) > max_diff_rank:
            continue

        sim = _cosine_similarity(original.muscle_weights, cand.muscle_weights)
        shared_primary = sorted(original.primary_groups & cand.primary_groups)
        if not shared_primary and sim < 0.45:
            continue

        # Bonus for matching primary muscle group, matching movement category, and curated biomechanical pairs
        category_bonus = 0.03 if cand.category == original.category else 0.0
        curated_bonus = 0.08 if (curated_notes and cand.exercise_id in curated_notes) else 0.0
        score = round(min(1.0, sim + (0.12 if shared_primary else 0.0) + category_bonus + curated_bonus), 3)
        target_str = ", ".join(shared_primary) if shared_primary else "overlapping muscle fibers"
        why = (
            f"Matches {target_str} using {cand.equipment_name or 'bodyweight'} "
            f"({cand.location_support} compatible, {cand.difficulty} difficulty)."
        )

        if curated_notes and cand.exercise_id in curated_notes:
            diff_note = curated_notes[cand.exercise_id]
        else:
            diffs: list[str] = []
            if cand.equipment_name != original.equipment_name:
                diffs.append(
                    f"Uses {cand.equipment_name or 'bodyweight'} instead of {original.equipment_name or 'bodyweight'}, changing resistance profile and stabilization demand"
                )
            if cand.modality != original.modality:
                diffs.append(f"Modality shifts from {original.modality} to {cand.modality}")
            if cand.category != original.category:
                diffs.append(f"Movement shifts from {original.category} to {cand.category}")
            diff_note = "; ".join(diffs) if diffs else "Similar movement pattern with slight grip/angle variation."

        ranked.append(
            RankedReplacement(
                candidate=cand,
                similarity_score=score,
                why_suitable=why,
                biomechanical_differences=diff_note,
            )
        )

    ranked.sort(key=lambda r: r.similarity_score, reverse=True)
    return ranked[:limit]
