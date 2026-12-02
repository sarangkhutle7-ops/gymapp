"""Unit tests for workout split overlap and recovery opportunity validation."""

from __future__ import annotations

from app.engines.split_validator import SplitDayInput, validate_workout_split


def test_detects_consecutive_primary_and_parent_child_overlap() -> None:
    days = [
        SplitDayInput(day_order=1, name="Chest Day", is_rest_day=False, muscle_slugs=["chest"]),
        SplitDayInput(day_order=2, name="Upper Chest & Shoulders", is_rest_day=False, muscle_slugs=["upper_chest", "shoulders"]),
    ]
    res = validate_workout_split(days)
    assert res.has_warnings is True
    assert any(w.code == "consecutive_primary_overlap" for w in res.warnings)


def test_detects_consecutive_synergist_overlap() -> None:
    days = [
        SplitDayInput(day_order=1, name="Chest Focus", is_rest_day=False, muscle_slugs=["middle_chest"]),
        SplitDayInput(day_order=2, name="Arms Focus", is_rest_day=False, muscle_slugs=["triceps", "biceps"]),
    ]
    res = validate_workout_split(days)
    assert res.has_warnings is True
    assert any(w.code == "consecutive_synergist_overlap" for w in res.warnings)


def test_detects_7_day_no_rest_and_excessive_frequency() -> None:
    days = [
        SplitDayInput(day_order=i, name=f"Day {i}", is_rest_day=False, muscle_slugs=["biceps"])
        for i in range(1, 8)
    ]
    res = validate_workout_split(days)
    codes = {w.code for w in res.warnings}
    assert "no_rest_day_7day" in codes
    assert "excessive_weekly_frequency" in codes


def test_well_spaced_upper_lower_split_passes_without_warnings() -> None:
    days = [
        SplitDayInput(day_order=1, name="Upper A", is_rest_day=False, muscle_slugs=["chest", "back", "shoulders"]),
        SplitDayInput(day_order=2, name="Lower A", is_rest_day=False, muscle_slugs=["quadriceps", "hamstrings", "calves"]),
        SplitDayInput(day_order=3, name="Rest", is_rest_day=True, muscle_slugs=[]),
        SplitDayInput(day_order=4, name="Upper B", is_rest_day=False, muscle_slugs=["chest", "back", "biceps", "triceps"]),
        SplitDayInput(day_order=5, name="Lower B", is_rest_day=False, muscle_slugs=["glutes", "hamstrings", "quadriceps"]),
        SplitDayInput(day_order=6, name="Rest", is_rest_day=True, muscle_slugs=[]),
        SplitDayInput(day_order=7, name="Rest", is_rest_day=True, muscle_slugs=[]),
    ]
    res = validate_workout_split(days)
    assert res.has_warnings is False
    assert res.warnings == []
