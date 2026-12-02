package com.gymapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SuggestedExerciseItemDto(
    @SerialName("exercise_id") val exerciseId: String? = null,
    @SerialName("exercise_name") val exerciseName: String,
    @SerialName("target_sets") val targetSets: String,
    @SerialName("target_reps") val targetReps: String,
    val rationale: String,
)

@Serializable
data class StructuredRecommendationDto(
    val headline: String,
    val summary: String,
    @SerialName("recommended_focus") val recommendedFocus: String,
    @SerialName("avoid_muscles") val avoidMuscles: List<String> = emptyList(),
    @SerialName("neglected_muscles") val neglectedMuscles: List<String> = emptyList(),
    @SerialName("suggested_exercises") val suggestedExercises: List<SuggestedExerciseItemDto> = emptyList(),
    @SerialName("split_or_recovery_notes") val splitOrRecoveryNotes: List<String> = emptyList(),
    @SerialName("referenced_session_ids") val referencedSessionIds: List<String> = emptyList(),
    val citations: List<String> = emptyList(),
)

@Serializable
data class AiRecommendationRequestDto(
    @SerialName("recommendation_type") val recommendationType: String = "next_session",
    @SerialName("focus_note") val focusNote: String? = null,
)

@Serializable
data class AiRecommendationReadDto(
    val id: String,
    @SerialName("recommendation_type") val recommendationType: String,
    @SerialName("provider_used") val providerUsed: String,
    @SerialName("model_name") val modelName: String? = null,
    @SerialName("summary_text") val summaryText: String,
    val recommendation: StructuredRecommendationDto,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class AiChatRequestDto(
    val message: String,
    @SerialName("conversation_id") val conversationId: String? = null,
)

@Serializable
data class AiMessageDto(
    val id: String,
    val role: String,
    val content: String,
    @SerialName("provider_used") val providerUsed: String? = null,
    @SerialName("referenced_session_ids") val referencedSessionIds: List<String> = emptyList(),
    val citations: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class AiChatResponseDto(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("assistant_message") val assistantMessage: AiMessageDto,
    @SerialName("suggested_followups") val suggestedFollowups: List<String> = emptyList(),
    @SerialName("data_as_of") val dataAsOf: String,
)

@Serializable
data class WeeklyReportDto(
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("completed_workouts") val completedWorkouts: Int,
    @SerialName("total_sets") val totalSets: Int,
    @SerialName("total_repetitions") val totalRepetitions: Int,
    @SerialName("total_volume_kg") val totalVolumeKg: Double,
    @SerialName("consistency_pct") val consistencyPct: Double,
    @SerialName("muscle_group_frequency") val muscleGroupFrequency: Map<String, Int> = emptyMap(),
    @SerialName("estimated_muscle_stimulus") val estimatedMuscleStimulus: Map<String, Double> = emptyMap(),
    @SerialName("recovering_muscles") val recoveringMuscles: List<String> = emptyList(),
    @SerialName("ready_muscles") val readyMuscles: List<String> = emptyList(),
    @SerialName("strength_highlights") val strengthHighlights: List<String> = emptyList(),
    @SerialName("potentially_neglected_muscles") val potentiallyNeglectedMuscles: List<String> = emptyList(),
)

@Serializable
data class MonthlyWeightPointDto(
    @SerialName("recorded_date") val recordedDate: String,
    @SerialName("weight_kg") val weightKg: Double,
    val bmi: Double? = null,
)

@Serializable
data class MonthlyReportDto(
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("completed_workouts") val completedWorkouts: Int,
    @SerialName("total_volume_kg") val totalVolumeKg: Double,
    @SerialName("previous_period_volume_kg") val previousPeriodVolumeKg: Double,
    @SerialName("volume_change_pct") val volumeChangePct: Double? = null,
    @SerialName("weekly_consistency_pct") val weeklyConsistencyPct: Double,
    @SerialName("weight_progression") val weightProgression: List<MonthlyWeightPointDto> = emptyList(),
    @SerialName("personal_records_count") val personalRecordsCount: Int,
    @SerialName("personal_record_highlights") val personalRecordHighlights: List<String> = emptyList(),
    @SerialName("training_distribution") val trainingDistribution: Map<String, Double> = emptyMap(),
    @SerialName("exercise_performance_trends") val exercisePerformanceTrends: List<String> = emptyList(),
)
