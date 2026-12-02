"""Unit tests for workout set volume, bodyweight system load, e1RM, and modalities."""

from __future__ import annotations

from app.engines.workout_metrics import SetMetricsInput, compute_set_metrics, estimate_1rm


def test_weighted_working_and_warmup_sets() -> None:
    working = compute_set_metrics(
        SetMetricsInput(
            modality="weighted",
            exercise_slug="barbell-bench-press",
            set_type="working",
            weight_kg=60.0,
            reps=10,
            duration_sec=None,
            distance_m=None,
            is_completed=True,
        )
    )
    assert working.effective_volume_kg == 600.0
    assert working.external_volume_kg == 600.0
    assert working.estimated_1rm_kg == 80.0
    assert working.counts_toward_working_totals is True

    warmup = compute_set_metrics(
        SetMetricsInput(
            modality="weighted",
            exercise_slug="barbell-bench-press",
            set_type="warmup",
            weight_kg=40.0,
            reps=10,
            duration_sec=None,
            distance_m=None,
            is_completed=True,
        )
    )
    assert warmup.effective_volume_kg == 0.0
    assert warmup.counts_toward_working_totals is False


def test_bodyweight_distinguishes_external_and_system_load() -> None:
    res = compute_set_metrics(
        SetMetricsInput(
            modality="bodyweight",
            exercise_slug="pull-up",
            set_type="working",
            weight_kg=10.0,  # added belt weight
            reps=8,
            duration_sec=None,
            distance_m=None,
            is_completed=True,
            user_bodyweight_kg=80.0,
        )
    )
    # 80 * 0.95 + 10 = 86.0 kg system load -> 86 * 8 = 688.0 effective volume vs 80.0 external volume
    assert res.system_load_kg == 86.0
    assert res.external_volume_kg == 80.0
    assert res.effective_volume_kg == 688.0
    assert res.estimated_1rm_kg == estimate_1rm(86.0, 8)


def test_incomplete_assisted_timed_and_distance_modalities() -> None:
    skipped = compute_set_metrics(
        SetMetricsInput("weighted", "barbell-squat", "working", 100.0, 5, None, None, is_completed=False)
    )
    assert skipped.effective_volume_kg == 0.0
    assert skipped.counts_toward_working_totals is False

    assisted = compute_set_metrics(
        SetMetricsInput("assisted", "pull-up", "working", 20.0, 10, None, None, True, user_bodyweight_kg=80.0)
    )
    assert assisted.system_load_kg == 60.0
    assert assisted.effective_volume_kg == 600.0
    assert assisted.external_volume_kg == 0.0

    timed = compute_set_metrics(
        SetMetricsInput("timed", "plank", "working", 0.0, 1, duration_sec=60, distance_m=None, is_completed=True)
    )
    assert timed.counts_toward_working_totals is True
    assert timed.effective_volume_kg == 0.0

    dist = compute_set_metrics(
        SetMetricsInput("distance", "sled-push", "working", 50.0, 1, duration_sec=None, distance_m=40.0, is_completed=True)
    )
    assert dist.counts_toward_working_totals is True
    assert dist.effective_volume_kg == 200.0
