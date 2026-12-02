"""Unit tests for stimulus, explainable recovery, and readiness engines."""

from __future__ import annotations

import uuid
from datetime import datetime, timedelta, timezone

from app.engines.readiness_engine import ReadinessInput, assess_muscle_readiness
from app.engines.recovery_engine import (
    RecoveryEstimationInput,
    compute_dynamic_recovery_state,
    estimate_muscle_recovery,
)
from app.engines.stimulus_engine import (
    CompletedSetStimulusInput,
    MuscleMappingInput,
    calculate_session_muscle_stimulus,
)


def test_stimulus_differentiates_roles_avoids_duplicates_and_respects_unilateral() -> None:
    bicep_l = uuid.uuid4()
    bicep_r = uuid.uuid4()
    forearm_l = uuid.uuid4()
    ex_id = uuid.uuid4()

    mappings = [
        MuscleMappingInput(bicep_l, "biceps_left", "left", "primary", 1.0),
        # Duplicate lower-priority mapping for same muscle must NOT double count
        MuscleMappingInput(bicep_l, "biceps_left", "left", "secondary", 0.5),
        MuscleMappingInput(bicep_r, "biceps_right", "right", "primary", 1.0),
        MuscleMappingInput(forearm_l, "forearms_left", "left", "secondary", 0.4),
    ]

    sets = [
        # Warmup excluded
        CompletedSetStimulusInput(ex_id, "dumbbell-bicep-curl", "unilateral", "beginner", "left", "left", "warmup", True, 5.0, 100.0, mappings),
        # Working left-only set
        CompletedSetStimulusInput(ex_id, "dumbbell-bicep-curl", "unilateral", "beginner", "left", "left", "working", True, 1.0, 150.0, mappings),
        # Skipped set excluded
        CompletedSetStimulusInput(ex_id, "dumbbell-bicep-curl", "unilateral", "beginner", "left", "left", "working", False, 1.0, 150.0, mappings),
    ]

    res = calculate_session_muscle_stimulus(sets)
    by_slug = {r.muscle_slug: r for r in res}

    assert "biceps_left" in by_slug
    assert "biceps_right" not in by_slug  # Right arm wasn't trained
    assert by_slug["biceps_left"].primary_sets == 1.0
    assert by_slug["biceps_left"].stimulus_score == 1.08  # 1 * 1.0 * 1.08 (RIR=1.0)
    assert by_slug["forearms_left"].stimulus_score == round(0.4 * 1.08, 3)


def test_recovery_varies_with_inputs_and_elapsed_timestamps() -> None:
    now = datetime.now(timezone.utc)
    light = estimate_muscle_recovery(
        RecoveryEstimationInput(
            muscle_slug="biceps_left",
            base_recovery_hours=36,
            is_large_muscle=False,
            stimulus_score=1.2,
            effective_sets=1.2,
            volume_kg=120.0,
            avg_rir=4.0,
            max_difficulty="beginner",
            trained_at=now,
            sleep_hours_prior=8.5,
        )
    )
    heavy = estimate_muscle_recovery(
        RecoveryEstimationInput(
            muscle_slug="quadriceps_left",
            base_recovery_hours=60,
            is_large_muscle=True,
            stimulus_score=7.0,
            effective_sets=6.5,
            volume_kg=4500.0,
            avg_rir=0.5,
            max_difficulty="advanced",
            trained_at=now,
            sleep_hours_prior=5.2,
        )
    )
    assert heavy.estimated_recovery_hours > light.estimated_recovery_hours
    assert heavy.calculation_inputs["sleep_hours_prior"] == 5.2
    assert heavy.formula_breakdown["sleep_factor"] == 1.15

    # Dynamic states over time
    assert compute_dynamic_recovery_state(now - timedelta(hours=3), 48.0, now=now)[0] == "recently_trained"
    assert compute_dynamic_recovery_state(now - timedelta(hours=24), 48.0, now=now)[0] == "recovering"
    assert compute_dynamic_recovery_state(now - timedelta(hours=50), 48.0, now=now)[0] == "recovery_window_reached"
    assert compute_dynamic_recovery_state(now - timedelta(days=15), 48.0, now=now)[0] == "not_recently_trained"


def test_readiness_pain_and_weakness_override_expired_timer() -> None:
    pain_override = assess_muscle_readiness(
        ReadinessInput(
            remaining_recovery_hours=0.0,
            soreness_level="none",
            unusual_pain=True,
            strength_status="normal",
            overall_fatigue="normal",
        )
    )
    assert pain_override.computed_status == "avoid_demanding_training"
    assert pain_override.pain_or_weakness_override is True

    weakness_override = assess_muscle_readiness(
        ReadinessInput(
            remaining_recovery_hours=0.0,
            soreness_level="mild",
            unusual_pain=False,
            strength_status="significantly_reduced",
            overall_fatigue="normal",
        )
    )
    assert weakness_override.computed_status == "avoid_demanding_training"
    assert weakness_override.pain_or_weakness_override is True

    uncertain = assess_muscle_readiness(
        ReadinessInput(
            remaining_recovery_hours=0.0,
            soreness_level="moderate",
            unusual_pain=False,
            strength_status="normal",
            overall_fatigue="normal",
            warmup_assessment_passed=None,
        )
    )
    assert uncertain.computed_status == "readiness_uncertain"
    assert uncertain.suggest_warmup_check is True

    cleared = assess_muscle_readiness(
        ReadinessInput(
            remaining_recovery_hours=0.0,
            soreness_level="moderate",
            unusual_pain=False,
            strength_status="normal",
            overall_fatigue="normal",
            warmup_assessment_passed=True,
        )
    )
    assert cleared.computed_status == "potentially_ready"
