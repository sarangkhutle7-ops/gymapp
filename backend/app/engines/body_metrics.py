"""Deterministic body metrics and BMI classification engine."""

from __future__ import annotations

from dataclasses import dataclass

BMI_DISCLAIMER = (
    "BMI is an adult weight-to-height screening ratio and does not directly measure "
    "body fat percentage, muscularity, or individual health."
)


@dataclass(frozen=True)
class BmiResult:
    bmi: float
    category: str
    disclaimer: str = BMI_DISCLAIMER


def calculate_bmi(weight_kg: float, height_cm: float) -> BmiResult:
    """Compute BMI = weight_kg / (height_m ** 2) and map to adult screening categories."""
    if weight_kg <= 0:
        raise ValueError("weight_kg must be positive")
    if height_cm <= 0:
        raise ValueError("height_cm must be positive")

    height_m = height_cm / 100.0
    bmi = round(weight_kg / (height_m * height_m), 2)

    if bmi < 18.5:
        category = "Underweight"
    elif bmi < 25.0:
        category = "Normal weight"
    elif bmi < 30.0:
        category = "Overweight"
    elif bmi < 35.0:
        category = "Obesity Class I"
    elif bmi < 40.0:
        category = "Obesity Class II"
    else:
        category = "Obesity Class III"

    return BmiResult(bmi=bmi, category=category)
