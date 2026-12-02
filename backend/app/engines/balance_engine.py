"""Logged training-distribution and balance analysis engine (distinct from physical asymmetry)."""

from __future__ import annotations

from dataclasses import dataclass

BALANCE_DISCLAIMER = (
    "This analysis reflects differences in your logged workout volume and exercise distribution only. "
    "It does not measure or prove physical muscle-size asymmetry or anatomical strength imbalance."
)


@dataclass(frozen=True)
class GroupDistributionInput:
    muscle_group_slug: str
    muscle_group_name: str
    total_volume_kg: float
    primary_sets: float
    secondary_sets: float
    session_frequency: int
    prev_period_volume_kg: float = 0.0


@dataclass(frozen=True)
class SideVolumeInput:
    region_name: str  # e.g., "Arms (Unilateral)", "Legs (Unilateral)"
    left_volume_kg: float
    right_volume_kg: float
    left_sets: int
    right_sets: int


@dataclass(frozen=True)
class AntagonistRatioOutput:
    pair_name: str
    group_a_name: str
    group_b_name: str
    group_a_volume_kg: float
    group_b_volume_kg: float
    logged_volume_ratio: float | None
    status: str  # balanced | review_distribution | insufficient_data
    note: str


@dataclass(frozen=True)
class UnilateralDeltaOutput:
    region_name: str
    left_volume_kg: float
    right_volume_kg: float
    left_sets: int
    right_sets: int
    logged_volume_delta_pct: float
    status: str  # balanced | review_distribution | insufficient_data
    note: str


@dataclass(frozen=True)
class BalanceReportOutput:
    period_days: int
    muscle_distributions: list[dict]
    antagonist_ratios: list[AntagonistRatioOutput]
    unilateral_deltas: list[UnilateralDeltaOutput]
    neglected_muscle_groups: list[str]
    recommendations: list[str]
    disclaimer: str = BALANCE_DISCLAIMER


ANTAGONIST_PAIRS: list[tuple[str, str, str, str, str]] = [
    ("Chest vs Back", "chest", "back", "Chest", "Back"),
    ("Quadriceps vs Hamstrings", "quadriceps", "hamstrings", "Quadriceps", "Hamstrings"),
    ("Anterior vs Posterior Shoulders", "anterior_deltoid", "posterior_deltoid", "Anterior Delts", "Posterior Delts"),
]

# Parent groups aggregate their sub-muscles for ratio comparisons
GROUP_ROLLUP_MAP: dict[str, str] = {
    "upper_chest": "chest",
    "middle_chest": "chest",
    "lower_chest": "chest",
    "latissimus_dorsi": "back",
    "trapezius": "back",
    "rhomboids": "back",
}


def analyze_training_distribution(
    groups: list[GroupDistributionInput],
    side_volumes: list[SideVolumeInput],
    period_days: int = 7,
) -> BalanceReportOutput:
    """Analyze logged training distribution across groups, antagonist pairs, and L/R logs."""
    by_slug = {g.muscle_group_slug: g for g in groups}
    rollup_vol: dict[str, float] = {}
    for g in groups:
        parent = GROUP_ROLLUP_MAP.get(g.muscle_group_slug, g.muscle_group_slug)
        rollup_vol[parent] = rollup_vol.get(parent, 0.0) + g.total_volume_kg
        if parent != g.muscle_group_slug:
            rollup_vol[g.muscle_group_slug] = rollup_vol.get(g.muscle_group_slug, 0.0) + g.total_volume_kg

    distributions_out: list[dict] = []
    neglected: list[str] = []
    recommendations: list[str] = []

    for g in groups:
        vol_change_pct: float | None = None
        if g.prev_period_volume_kg > 0:
            vol_change_pct = round(
                ((g.total_volume_kg - g.prev_period_volume_kg) / g.prev_period_volume_kg) * 100.0,
                1,
            )
        distributions_out.append(
            {
                "muscle_group_slug": g.muscle_group_slug,
                "muscle_group_name": g.muscle_group_name,
                "total_volume_kg": round(g.total_volume_kg, 2),
                "primary_sets": round(g.primary_sets, 2),
                "secondary_sets": round(g.secondary_sets, 2),
                "session_frequency": g.session_frequency,
                "volume_change_pct": vol_change_pct,
            }
        )
        # Flag core leaf/major groups with zero direct primary sets
        if g.muscle_group_slug not in ("chest", "back", "shoulders") and g.primary_sets == 0 and g.secondary_sets < 1.0:
            neglected.append(g.muscle_group_name)

    ratios: list[AntagonistRatioOutput] = []
    for pair_name, slug_a, slug_b, name_a, name_b in ANTAGONIST_PAIRS:
        va = round(rollup_vol.get(slug_a, by_slug.get(slug_a, GroupDistributionInput(slug_a, name_a, 0, 0, 0, 0)).total_volume_kg), 2)
        vb = round(rollup_vol.get(slug_b, by_slug.get(slug_b, GroupDistributionInput(slug_b, name_b, 0, 0, 0, 0)).total_volume_kg), 2)
        if va == 0 and vb == 0:
            ratios.append(
                AntagonistRatioOutput(
                    pair_name=pair_name,
                    group_a_name=name_a,
                    group_b_name=name_b,
                    group_a_volume_kg=0.0,
                    group_b_volume_kg=0.0,
                    logged_volume_ratio=None,
                    status="insufficient_data",
                    note="No logged training volume in this period for either group.",
                )
            )
        elif vb == 0:
            ratios.append(
                AntagonistRatioOutput(
                    pair_name=pair_name,
                    group_a_name=name_a,
                    group_b_name=name_b,
                    group_a_volume_kg=va,
                    group_b_volume_kg=0.0,
                    logged_volume_ratio=None,
                    status="review_distribution",
                    note=f"Logged {name_a} volume ({va:.0f} kg) has no matching {name_b} work in this window.",
                )
            )
            recommendations.append(f"Consider reviewing your {pair_name} training distribution ({name_b} had 0 logged volume).")
        else:
            ratio = round(va / vb, 2)
            skewed = ratio > 1.65 or ratio < 0.60
            status = "review_distribution" if skewed else "balanced"
            note = (
                f"Logged {name_a}:{name_b} volume ratio is {ratio}:1."
                + (" Noticeable skew in logged volume." if skewed else " Logged distribution is well balanced.")
            )
            if skewed:
                recommendations.append(f"Review {pair_name} exercise selection (logged ratio {ratio}:1).")
            ratios.append(
                AntagonistRatioOutput(
                    pair_name=pair_name,
                    group_a_name=name_a,
                    group_b_name=name_b,
                    group_a_volume_kg=va,
                    group_b_volume_kg=vb,
                    logged_volume_ratio=ratio,
                    status=status,
                    note=note,
                )
            )

    unilateral_out: list[UnilateralDeltaOutput] = []
    for sv in side_volumes:
        total_side = sv.left_volume_kg + sv.right_volume_kg
        if total_side <= 0 and (sv.left_sets + sv.right_sets) == 0:
            unilateral_out.append(
                UnilateralDeltaOutput(
                    region_name=sv.region_name,
                    left_volume_kg=0.0,
                    right_volume_kg=0.0,
                    left_sets=0,
                    right_sets=0,
                    logged_volume_delta_pct=0.0,
                    status="insufficient_data",
                    note="No unilateral left/right sets logged separately in this period.",
                )
            )
            continue

        max_side = max(sv.left_volume_kg, sv.right_volume_kg, 1.0)
        delta_pct = round((abs(sv.left_volume_kg - sv.right_volume_kg) / max_side) * 100.0, 1)
        skewed = delta_pct > 15.0 or abs(sv.left_sets - sv.right_sets) >= 2
        dominant = "left" if sv.left_volume_kg > sv.right_volume_kg else "right"
        note = (
            f"Logged {dominant}-side unilateral volume is {delta_pct}% higher."
            if skewed
            else "Left and right logged unilateral workloads are closely matched."
        )
        if skewed:
            recommendations.append(
                f"Review {sv.region_name} unilateral logging distribution ({dominant} side logged {delta_pct}% more volume)."
            )
        unilateral_out.append(
            UnilateralDeltaOutput(
                region_name=sv.region_name,
                left_volume_kg=round(sv.left_volume_kg, 2),
                right_volume_kg=round(sv.right_volume_kg, 2),
                left_sets=sv.left_sets,
                right_sets=sv.right_sets,
                logged_volume_delta_pct=delta_pct,
                status="review_distribution" if skewed else "balanced",
                note=note,
            )
        )

    if neglected:
        recommendations.append(
            f"Muscles with low/zero direct sets in the last {period_days}d: {', '.join(neglected[:5])}."
        )

    return BalanceReportOutput(
        period_days=period_days,
        muscle_distributions=distributions_out,
        antagonist_ratios=ratios,
        unilateral_deltas=unilateral_out,
        neglected_muscle_groups=neglected,
        recommendations=recommendations,
    )
