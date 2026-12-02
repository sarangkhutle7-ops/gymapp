package com.gymapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequestDto(
    val name: String,
    val email: String,
    val password: String,
)

@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String,
)

@Serializable
data class RefreshRequestDto(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class LogoutRequestDto(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class TokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "bearer",
    @SerialName("expires_in") val expiresIn: Int,
)

@Serializable
data class EquipmentDto(
    val id: String,
    val slug: String,
    val name: String,
    val category: String,
    @SerialName("location_type") val locationType: String,
)

@Serializable
data class UserMeResponseDto(
    val id: String,
    val email: String,
    val name: String,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    @SerialName("age_years") val ageYears: Int? = null,
    val gender: String? = null,
    @SerialName("height_cm") val heightCm: Double? = null,
    @SerialName("current_weight_kg") val currentWeightKg: Double? = null,
    val bmi: Double? = null,
    @SerialName("bmi_category") val bmiCategory: String? = null,
    @SerialName("bmi_disclaimer") val bmiDisclaimer: String? = null,
    @SerialName("experience_level") val experienceLevel: String,
    @SerialName("primary_goal") val primaryGoal: String? = null,
    @SerialName("target_weight_kg") val targetWeightKg: Double? = null,
    @SerialName("workout_location") val workoutLocation: String,
    @SerialName("preferred_duration_min") val preferredDurationMin: Int,
    @SerialName("weekly_frequency") val weeklyFrequency: Int,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean,
    val equipment: List<EquipmentDto> = emptyList(),
)

@Serializable
data class UserProfileUpdateDto(
    val name: String? = null,
    @SerialName("age_years") val ageYears: Int? = null,
    val gender: String? = null,
    @SerialName("height_cm") val heightCm: Double? = null,
    @SerialName("current_weight_kg") val currentWeightKg: Double? = null,
    @SerialName("experience_level") val experienceLevel: String? = null,
    @SerialName("primary_goal") val primaryGoal: String? = null,
    @SerialName("target_weight_kg") val targetWeightKg: Double? = null,
    @SerialName("workout_location") val workoutLocation: String? = null,
    @SerialName("preferred_duration_min") val preferredDurationMin: Int? = null,
    @SerialName("weekly_frequency") val weeklyFrequency: Int? = null,
    @SerialName("equipment_slugs") val equipmentSlugs: List<String>? = null,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean? = null,
)

@Serializable
data class BodyMeasurementCreateDto(
    @SerialName("weight_kg") val weightKg: Double,
    @SerialName("body_fat_pct") val bodyFatPct: Double? = null,
    @SerialName("body_fat_method") val bodyFatMethod: String? = null,
    @SerialName("waist_cm") val waistCm: Double? = null,
    val notes: String? = null,
)

@Serializable
data class BodyMeasurementDto(
    val id: String,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("weight_kg") val weightKg: Double,
    @SerialName("height_cm_snapshot") val heightCmSnapshot: Double? = null,
    val bmi: Double? = null,
    @SerialName("bmi_category") val bmiCategory: String? = null,
    @SerialName("bmi_disclaimer") val bmiDisclaimer: String? = null,
    @SerialName("body_fat_pct") val bodyFatPct: Double? = null,
    @SerialName("body_fat_method") val bodyFatMethod: String? = null,
    @SerialName("waist_cm") val waistCm: Double? = null,
    val notes: String? = null,
)

@Serializable
data class DashboardSummaryDto(
    @SerialName("greeting_name") val greetingName: String,
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean,
    @SerialName("current_weight_kg") val currentWeightKg: Double? = null,
    @SerialName("weight_change_kg") val weightChangeKg: Double? = null,
    @SerialName("latest_bmi") val latestBmi: Double? = null,
    @SerialName("latest_bmi_category") val latestBmiCategory: String? = null,
    @SerialName("bmi_disclaimer") val bmiDisclaimer: String,
    @SerialName("weekly_frequency_target") val weeklyFrequencyTarget: Int,
    @SerialName("weekly_workouts_completed") val weeklyWorkoutsCompleted: Int,
    @SerialName("training_streak_days") val trainingStreakDays: Int,
    @SerialName("weekly_volume_kg") val weeklyVolumeKg: Double,
    @SerialName("equipment_count") val equipmentCount: Int,
    @SerialName("todays_workout_title") val todaysWorkoutTitle: String? = null,
    @SerialName("recently_trained_muscles") val recentlyTrainedMuscles: List<String> = emptyList(),
    @SerialName("low_frequency_muscles") val lowFrequencyMuscles: List<String> = emptyList(),
    @SerialName("ai_suggestions_available") val aiSuggestionsAvailable: Boolean = false,
    @SerialName("status_note") val statusNote: String,
)
