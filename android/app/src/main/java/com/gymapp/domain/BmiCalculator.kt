package com.gymapp.domain

import kotlin.math.roundToInt

data class BmiPreview(
    val bmi: Double,
    val category: String,
    val disclaimer: String,
)

object BmiCalculator {
    const val DISCLAIMER =
        "BMI is an adult weight-to-height screening ratio and does not directly measure body fat percentage, muscularity, or individual health."

    fun calculate(weightKg: Double, heightCm: Double): BmiPreview? {
        if (weightKg <= 0.0 || heightCm <= 0.0) return null
        val heightM = heightCm / 100.0
        val raw = weightKg / (heightM * heightM)
        val bmi = (raw * 100.0).roundToInt() / 100.0
        val category = when {
            bmi < 18.5 -> "Underweight"
            bmi < 25.0 -> "Normal weight"
            bmi < 30.0 -> "Overweight"
            bmi < 35.0 -> "Obesity Class I"
            bmi < 40.0 -> "Obesity Class II"
            else -> "Obesity Class III"
        }
        return BmiPreview(bmi = bmi, category = category, disclaimer = DISCLAIMER)
    }
}
