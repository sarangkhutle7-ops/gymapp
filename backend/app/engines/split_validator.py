"""Deterministic workout split overlap and recovery opportunity validator."""

from __future__ import annotations

from collections import Counter
from dataclasses import dataclass, field

# Parent-child expansion so training "chest" overlaps with "upper_chest", etc.
PARENT_TO_CHILDREN: dict[str, set[str]] = {
    "chest": {"upper_chest", "middle_chest", "lower_chest"},
    "back": {"latissimus_dorsi", "trapezius", "rhomboids"},
    "shoulders": {"anterior_deltoid", "lateral_deltoid", "posterior_deltoid"},
}

CHILD_TO_PARENT: dict[str, str] = {
    child: parent
    for parent, children in PARENT_TO_CHILDREN.items()
    for child in children
}

# Synergist overlap pairs where back-to-back sessions reduce recovery quality
SYNERGIST_CLUSTERS: dict[str, set[str]] = {
    "chest": {"anterior_deltoid", "triceps"},
    "upper_chest": {"anterior_deltoid", "triceps"},
    "middle_chest": {"anterior_deltoid", "triceps"},
    "lower_chest": {"anterior_deltoid", "triceps"},
    "back": {"biceps", "brachialis", "forearms", "posterior_deltoid"},
    "latissimus_dorsi": {"biceps", "brachialis", "forearms"},
    "quadriceps": {"glutes"},
    "hamstrings": {"glutes"},
}


@dataclass(frozen=True)
class SplitDayInput:
    day_order: int
    name: str
    is_rest_day: bool
    muscle_slugs: list[str] = field(default_factory=list)


@dataclass(frozen=True)
class SplitWarning:
    code: str
    severity: str  # warning | advisory
    message: str
    affected_days: list[int]
    muscle_slugs: list[str]


@dataclass(frozen=True)
class SplitValidationResult:
    has_warnings: bool
    warnings: list[SplitWarning]
    weekly_muscle_frequency: dict[str, int]


def _canonical_expand(slugs: list[str]) -> set[str]:
    expanded: set[str] = set()
    for s in slugs:
        expanded.add(s)
        if s in PARENT_TO_CHILDREN:
            expanded.update(PARENT_TO_CHILDREN[s])
        if s in CHILD_TO_PARENT:
            expanded.add(CHILD_TO_PARENT[s])
    return expanded


def validate_workout_split(days: list[SplitDayInput]) -> SplitValidationResult:
    """Inspect a weekly split for consecutive-day muscle overlap and recovery gaps."""
    if not days:
        return SplitValidationResult(
            has_warnings=True,
            warnings=[
                SplitWarning(
                    code="empty_split",
                    severity="warning",
                    message="Workout split has no scheduled days.",
                    affected_days=[],
                    muscle_slugs=[],
                )
            ],
            weekly_muscle_frequency={},
        )

    ordered = sorted(days, key=lambda d: d.day_order)
    warnings: list[SplitWarning] = []
    freq_counter: Counter[str] = Counter()

    active_days = [d for d in ordered if not d.is_rest_day]
    if len(ordered) >= 7 and len(active_days) == len(ordered):
        warnings.append(
            SplitWarning(
                code="no_rest_day_7day",
                severity="warning",
                message=(
                    "A 7-day schedule with zero rest days limits systemic recovery. "
                    "Consider marking at least one day as a rest or low-intensity recovery day."
                ),
                affected_days=[d.day_order for d in ordered],
                muscle_slugs=[],
            )
        )

    for day in active_days:
        for slug in set(day.muscle_slugs):
            freq_counter[slug] += 1

    for slug, count in sorted(freq_counter.items()):
        if count > 3:
            warnings.append(
                SplitWarning(
                    code="excessive_weekly_frequency",
                    severity="warning",
                    message=(
                        f"'{slug}' is scheduled {count} times per week, which may reduce "
                        "recovery quality unless volume per session is kept very low."
                    ),
                    affected_days=[d.day_order for d in active_days if slug in d.muscle_slugs],
                    muscle_slugs=[slug],
                )
            )

    # Check adjacent days including wrap-around when schedule covers a 7-day week
    pair_count = len(ordered) if len(ordered) == 7 else max(0, len(ordered) - 1)
    for idx in range(pair_count):
        cur = ordered[idx]
        nxt = ordered[(idx + 1) % len(ordered)]
        if cur.is_rest_day or nxt.is_rest_day:
            continue

        cur_expanded = _canonical_expand(cur.muscle_slugs)
        nxt_expanded = _canonical_expand(nxt.muscle_slugs)
        direct_overlap = sorted(
            s for s in (cur_expanded & nxt_expanded) if s not in PARENT_TO_CHILDREN
        )
        # Fallback if only parent tags were used on both days
        if not direct_overlap:
            direct_overlap = sorted(cur_expanded & nxt_expanded)

        if direct_overlap:
            warnings.append(
                SplitWarning(
                    code="consecutive_primary_overlap",
                    severity="warning",
                    message=(
                        f"Consecutive training overlap on '{cur.name}' (Day {cur.day_order}) "
                        f"and '{nxt.name}' (Day {nxt.day_order}) for: {', '.join(direct_overlap)}."
                    ),
                    affected_days=[cur.day_order, nxt.day_order],
                    muscle_slugs=direct_overlap,
                )
            )
            continue

        # Check synergist overlap (e.g., Chest followed immediately by Triceps/Anterior Delts)
        cur_synergists: set[str] = set()
        for m in cur.muscle_slugs:
            cur_synergists.update(SYNERGIST_CLUSTERS.get(m, set()))
        synergist_hits = sorted(cur_synergists & nxt_expanded)
        if synergist_hits:
            warnings.append(
                SplitWarning(
                    code="consecutive_synergist_overlap",
                    severity="advisory",
                    message=(
                        f"Secondary/synergist overlap between '{cur.name}' (Day {cur.day_order}) "
                        f"and '{nxt.name}' (Day {nxt.day_order}) involving: {', '.join(synergist_hits)}."
                    ),
                    affected_days=[cur.day_order, nxt.day_order],
                    muscle_slugs=synergist_hits,
                )
            )

    return SplitValidationResult(
        has_warnings=len(warnings) > 0,
        warnings=warnings,
        weekly_muscle_frequency=dict(freq_counter),
    )
