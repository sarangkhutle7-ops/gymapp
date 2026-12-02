"""Unit tests for BMI calculation and adult screening classification."""

from __future__ import annotations

import pytest

from app.engines.body_metrics import BMI_DISCLAIMER, calculate_bmi


@pytest.mark.parametrize(
    ("weight_kg", "height_cm", "expected_bmi", "expected_cat"),
    [
        (50.0, 175.0, 16.33, "Underweight"),
        (70.0, 175.0, 22.86, "Normal weight"),
        (82.0, 175.0, 26.78, "Overweight"),
        (98.0, 175.0, 32.0, "Obesity Class I"),
        (115.0, 175.0, 37.55, "Obesity Class II"),
        (130.0, 175.0, 42.45, "Obesity Class III"),
    ],
)
def test_calculate_bmi_categories(
    weight_kg: float,
    height_cm: float,
    expected_bmi: float,
    expected_cat: str,
) -> None:
    res = calculate_bmi(weight_kg, height_cm)
    assert res.bmi == expected_bmi
    assert res.category == expected_cat
    assert "does not directly measure body fat" in res.disclaimer
    assert res.disclaimer == BMI_DISCLAIMER


def test_calculate_bmi_rejects_non_positive() -> None:
    with pytest.raises(ValueError):
        calculate_bmi(0.0, 175.0)
    with pytest.raises(ValueError):
        calculate_bmi(70.0, 0.0)
