package com.gymapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProgressionPointDto(
    @SerialName("session_id") val sessionId: String,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("max_weight_kg") val maxWeightKg: Double,
    @SerialName("best_reps") val bestReps: Int,
    @SerialName("completed_sets") val completedSets: Int,
    @SerialName("total_volume_kg") val totalVolumeKg: Double,
    @SerialName("estimated_1rm_kg") val estimated1rmKg: Double? = null,
    @SerialName("avg_rir") val avgRir: Double? = null,
    @SerialName("trend_status") val trendStatus: String,
    @SerialName("recommendation_code") val recommendationCode: String,
    @SerialName("recommendation_text") val recommendationText: String,
)

@Serializable
data class ExerciseProgressionResponseDto(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("exercise_name") val exerciseName: String,
    @SerialName("latest_trend") val latestTrend: String,
    @SerialName("recommendation_code") val recommendationCode: String,
    @SerialName("recommendation_text") val recommendationText: String,
    @SerialName("suggested_next_weight_kg") val suggestedNextWeightKg: Double? = null,
    @SerialName("suggested_next_reps") val suggestedNextReps: Int? = null,
    @SerialName("consistency_pct") val consistencyPct: Double,
    @SerialName("personal_records") val personalRecords: Map<String, Double> = emptyMap(),
    val history: List<ProgressionPointDto> = emptyList(),
)

@Serializable
data class MuscleDistributionDto(
    @SerialName("muscle_group_slug") val muscleGroupSlug: String,
    @SerialName("muscle_group_name") val muscleGroupName: String,
    @SerialName("total_volume_kg") val totalVolumeKg: Double,
    @SerialName("primary_sets") val primarySets: Double,
    @SerialName("secondary_sets") val secondarySets: Double,
    @SerialName("session_frequency") val sessionFrequency: Int,
    @SerialName("volume_change_pct") val volumeChangePct: Double? = null,
)

@Serializable
data class AntagonistRatioDto(
    @SerialName("pair_name") val pairName: String,
    @SerialName("group_a_name") val groupAName: String,
    @SerialName("group_b_name") val groupBName: String,
    @SerialName("group_a_volume_kg") val groupAVolumeKg: Double,
    @SerialName("group_b_volume_kg") val groupBVolumeKg: Double,
    @SerialName("logged_volume_ratio") val loggedVolumeRatio: Double? = null,
    val status: String,
    val note: String,
)

@Serializable
data class UnilateralDeltaDto(
    @SerialName("region_name") val regionName: String,
    @SerialName("left_volume_kg") val leftVolumeKg: Double,
    @SerialName("right_volume_kg") val rightVolumeKg: Double,
    @SerialName("left_sets") val leftSets: Int,
    @SerialName("right_sets") val rightSets: Int,
    @SerialName("logged_volume_delta_pct") val loggedVolumeDeltaPct: Double,
    val status: String,
    val note: String,
)

@Serializable
data class MuscleBalanceResponseDto(
    @SerialName("period_days") val periodDays: Int,
    @SerialName("generated_at") val generatedAt: String,
    @SerialName("muscle_distributions") val muscleDistributions: List<MuscleDistributionDto> = emptyList(),
    @SerialName("antagonist_ratios") val antagonistRatios: List<AntagonistRatioDto> = emptyList(),
    @SerialName("unilateral_deltas") val unilateralDeltas: List<UnilateralDeltaDto> = emptyList(),
    @SerialName("neglected_muscle_groups") val neglectedMuscleGroups: List<String> = emptyList(),
    val recommendations: List<String> = emptyList(),
    val disclaimer: String,
)

@Serializable
data class ExerciseAlternativeDto(
    @SerialName("exercise_id") val exerciseId: String,
    val slug: String,
    val name: String,
    @SerialName("equipment_slug") val equipmentSlug: String? = null,
    @SerialName("equipment_name") val equipmentName: String? = null,
    @SerialName("location_support") val locationSupport: String,
    val difficulty: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("target_muscles") val targetMuscles: List<String> = emptyList(),
    @SerialName("similarity_score") val similarityScore: Double,
    @SerialName("why_suitable") val whySuitable: String,
    @SerialName("biomechanical_differences") val biomechanicalDifferences: String,
)

@Serializable
data class ExerciseAlternativesResponseDto(
    @SerialName("original_exercise_id") val originalExerciseId: String,
    @SerialName("original_exercise_name") val originalExerciseName: String,
    val disclaimer: String,
    val alternatives: List<ExerciseAlternativeDto> = emptyList(),
)

@Serializable
data class WeeklyTrainingLoadDto(
    @SerialName("week_start_date") val weekStartDate: String,
    @SerialName("workout_count") val workoutCount: Int,
    @SerialName("total_working_sets") val totalWorkingSets: Int,
    @SerialName("total_volume_kg") val totalVolumeKg: Double,
    @SerialName("total_duration_sec") val totalDurationSec: Int,
    @SerialName("avg_rir") val avgRir: Double? = null,
    @SerialName("acute_chronic_ratio") val acuteChronicRatio: Double? = null,
    @SerialName("workload_spike_pct") val workloadSpikePct: Double? = null,
)

@Serializable
data class TrainingLoadResponseDto(
    @SerialName("current_week") val currentWeek: WeeklyTrainingLoadDto,
    val history: List<WeeklyTrainingLoadDto> = emptyList(),
    @SerialName("spike_detected") val spikeDetected: Boolean,
    @SerialName("consistency_pct") val consistencyPct: Double,
    @SerialName("fatigue_status") val fatigueStatus: String,
    val recommendation: String,
    @SerialName("suggest_rest_day") val suggestRestDay: Boolean,
    @SerialName("suggest_lighter_session") val suggestLighterSession: Boolean,
    val disclaimer: String,
)
