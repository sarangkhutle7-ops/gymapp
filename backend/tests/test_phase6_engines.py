"""Unit tests for progressive overload, logged training balance, substitutions, and fatigue load."""

from __future__ import annotations

import uuid

from app.engines.balance_engine import (
    BALANCE_DISCLAIMER,
    GroupDistributionInput,
    SideVolumeInput,
    analyze_training_distribution,
)
from app.engines.fatigue_engine import (
    FATIGUE_DISCLAIMER,
    WeeklyLoadPoint,
    assess_systemic_training_load,
)
from app.engines.overload_engine import ExerciseSessionPoint, evaluate_progressive_overload
from app.engines.substitution_engine import ExerciseCandidateProfile, rank_exercise_alternatives


def test_overload_conservative_progression_and_decline_rules() -> None:
    s1 = ExerciseSessionPoint(50.0, 8, 3, 1200.0, 63.33, 2.0)
    s2 = ExerciseSessionPoint(50.0, 10, 3, 1500.0, 66.67, 2.0)

    ev_up = evaluate_progressive_overload(s2, [s1], experience_level="intermediate", primary_goal="muscle_gain")
    assert ev_up.trend_status == "improved"
    assert ev_up.recommendation_code == "increase_load"
    assert ev_up.suggested_next_weight_kg == 52.5

    # Two consecutive drops trigger conservative load reduction
    s3 = ExerciseSessionPoint(50.0, 7, 3, 1050.0, 61.67, 1.0)
    s4 = ExerciseSessionPoint(47.5, 6, 3, 855.0, 57.0, 1.0)
    ev_down = evaluate_progressive_overload(s4, [s1, s2, s3])
    assert ev_down.trend_status == "declined"
    assert ev_down.recommendation_code == "reduce_load"


def test_balance_engine_detects_logged_discrepancy_with_non_asymmetry_disclaimer() -> None:
    groups = [
        GroupDistributionInput("chest", "Chest", 3000.0, 9.0, 0.0, 2),
        GroupDistributionInput("back", "Back", 1000.0, 3.0, 0.0, 1),
        GroupDistributionInput("calves", "Calves", 0.0, 0.0, 0.0, 0),
    ]
    sides = [
        SideVolumeInput("Arms (Unilateral)", left_volume_kg=400.0, right_volume_kg=900.0, left_sets=4, right_sets=8),
    ]
    report = analyze_training_distribution(groups, sides, period_days=7)

    assert "does not measure or prove physical muscle-size asymmetry" in report.disclaimer
    assert report.disclaimer == BALANCE_DISCLAIMER
    assert "Calves" in report.neglected_muscle_groups

    arm_side = report.unilateral_deltas[0]
    assert arm_side.status == "review_distribution"
    assert arm_side.logged_volume_delta_pct > 50.0

    chest_back = next(r for r in report.antagonist_ratios if r.pair_name == "Chest vs Back")
    assert chest_back.status == "review_distribution"
    assert chest_back.logged_volume_ratio == 3.0


def test_substitution_filters_by_equipment_and_home_location() -> None:
    cable_fly = ExerciseCandidateProfile(
        uuid.uuid4(), "cable-crossover", "Cable Fly", "isolation", "weighted", "beginner", "gym", "cable_machine", "Cable Machine", None,
        muscle_weights={"middle_chest": 0.95, "lower_chest": 0.85},
        primary_groups={"Middle Chest", "Lower Chest"},
    )
    db_fly = ExerciseCandidateProfile(
        uuid.uuid4(), "dumbbell-chest-fly", "Dumbbell Fly", "isolation", "weighted", "beginner", "both", "dumbbell", "Dumbbells", None,
        muscle_weights={"middle_chest": 1.0, "upper_chest": 0.5},
        primary_groups={"Middle Chest"},
    )
    pec_deck = ExerciseCandidateProfile(
        uuid.uuid4(), "pec-deck-fly", "Pec Deck", "isolation", "weighted", "beginner", "gym", "pec_deck", "Pec Deck", None,
        muscle_weights={"middle_chest": 1.0},
        primary_groups={"Middle Chest"},
    )
    ranked = rank_exercise_alternatives(
        cable_fly,
        [db_fly, pec_deck],
        user_equipment_slugs={"dumbbell"},
        preferred_location="home",
    )
    assert len(ranked) == 1
    assert ranked[0].candidate.slug == "dumbbell-chest-fly"
    assert "Dumbbells" in ranked[0].biomechanical_differences


def test_fatigue_engine_detects_sudden_workload_spike() -> None:
    prior = [
        WeeklyLoadPoint(3, 24, 5000.0, 5400, 2.5),
        WeeklyLoadPoint(3, 25, 5200.0, 5500, 2.5),
    ]
    spike_week = WeeklyLoadPoint(5, 42, 8500.0, 9600, 1.0)
    res = assess_systemic_training_load(
        spike_week,
        prior,
        weekly_frequency_target=4,
        avg_sleep_hours=5.5,
        reported_fatigue="very_tired",
    )
    assert res.spike_detected is True
    assert res.workload_spike_pct is not None and res.workload_spike_pct > 30.0
    assert res.fatigue_status == "high_recovery_recommended"
    assert res.suggest_rest_day is True
    assert res.disclaimer == FATIGUE_DISCLAIMER
