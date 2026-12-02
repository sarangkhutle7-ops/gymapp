package com.gymapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WorkoutSetInputDto(
    @SerialName("set_number") val setNumber: Int,
    @SerialName("set_type") val setType: String = "working",
    val side: String = "bilateral",
    @SerialName("weight_kg") val weightKg: Double = 0.0,
    val reps: Int = 0,
    @SerialName("duration_sec") val durationSec: Int? = null,
    @SerialName("distance_m") val distanceM: Double? = null,
    val rir: Double? = null,
    @SerialName("rest_sec") val restSec: Int? = null,
    @SerialName("is_completed") val isCompleted: Boolean = true,
    val notes: String? = null,
)

@Serializable
data class SessionExerciseInputDto(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("order_index") val orderIndex: Int = 0,
    val side: String = "bilateral",
    val notes: String? = null,
    val sets: List<WorkoutSetInputDto> = emptyList(),
)

@Serializable
data class WorkoutSessionCreateDto(
    @SerialName("client_session_id") val clientSessionId: String? = null,
    @SerialName("split_id") val splitId: String? = null,
    @SerialName("split_day_id") val splitDayId: String? = null,
    @SerialName("workout_day_name") val workoutDayName: String = "Custom Workout",
    @SerialName("sleep_hours_prior") val sleepHoursPrior: Double? = null,
    @SerialName("session_notes") val sessionNotes: String? = null,
    val exercises: List<SessionExerciseInputDto> = emptyList(),
)

@Serializable
data class WorkoutSessionUpdateDto(
    @SerialName("expected_revision") val expectedRevision: Int,
    @SerialName("force_overwrite") val forceOverwrite: Boolean = false,
    @SerialName("workout_day_name") val workoutDayName: String? = null,
    @SerialName("duration_sec") val durationSec: Int? = null,
    @SerialName("sleep_hours_prior") val sleepHoursPrior: Double? = null,
    @SerialName("session_notes") val sessionNotes: String? = null,
    val exercises: List<SessionExerciseInputDto>? = null,
)

@Serializable
data class WorkoutCompleteRequestDto(
    @SerialName("expected_revision") val expectedRevision: Int? = null,
    @SerialName("duration_sec") val durationSec: Int? = null,
    @SerialName("sleep_hours_prior") val sleepHoursPrior: Double? = null,
    @SerialName("session_notes") val sessionNotes: String? = null,
    val exercises: List<SessionExerciseInputDto>? = null,
)

@Serializable
data class WorkoutSetDto(
    val id: String,
    @SerialName("set_number") val setNumber: Int,
    @SerialName("set_type") val setType: String,
    val side: String,
    @SerialName("weight_kg") val weightKg: Double,
    @SerialName("system_load_kg") val systemLoadKg: Double? = null,
    val reps: Int,
    @SerialName("duration_sec") val durationSec: Int? = null,
    @SerialName("distance_m") val distanceM: Double? = null,
    val rir: Double? = null,
    @SerialName("rest_sec") val restSec: Int? = null,
    @SerialName("is_completed") val isCompleted: Boolean,
    val notes: String? = null,
)

@Serializable
data class SessionExerciseDto(
    val id: String,
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("exercise_name_snapshot") val exerciseNameSnapshot: String,
    @SerialName("modality_snapshot") val modalitySnapshot: String,
    @SerialName("order_index") val orderIndex: Int,
    val side: String,
    @SerialName("exercise_volume_kg") val exerciseVolumeKg: Double,
    @SerialName("completed_sets") val completedSets: Int,
    @SerialName("total_reps") val totalReps: Int,
    @SerialName("estimated_1rm_kg") val estimated1rmKg: Double? = null,
    val notes: String? = null,
    val sets: List<WorkoutSetDto> = emptyList(),
)

@Serializable
data class PersonalRecordDto(
    val id: String,
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("exercise_name") val exerciseName: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("record_type") val recordType: String,
    val value: Double,
    @SerialName("achieved_at") val achievedAt: String,
)

@Serializable
data class WorkoutSessionDto(
    val id: String,
    @SerialName("client_session_id") val clientSessionId: String? = null,
    @SerialName("split_id") val splitId: String? = null,
    @SerialName("split_name_snapshot") val splitNameSnapshot: String? = null,
    @SerialName("workout_day_name_snapshot") val workoutDayNameSnapshot: String,
    val status: String,
    val revision: Int,
    @SerialName("started_at") val startedAt: String,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("duration_sec") val durationSec: Int,
    @SerialName("total_volume_kg") val totalVolumeKg: Double,
    @SerialName("total_external_volume_kg") val totalExternalVolumeKg: Double,
    @SerialName("total_sets") val totalSets: Int,
    @SerialName("total_completed_sets") val totalCompletedSets: Int,
    @SerialName("total_reps") val totalReps: Int,
    @SerialName("sleep_hours_prior") val sleepHoursPrior: Double? = null,
    @SerialName("session_notes") val sessionNotes: String? = null,
    @SerialName("muscle_contributions") val muscleContributions: Map<String, Double> = emptyMap(),
    val exercises: List<SessionExerciseDto> = emptyList(),
    @SerialName("new_personal_records") val newPersonalRecords: List<PersonalRecordDto> = emptyList(),
    @SerialName("idempotent_replay") val idempotentReplay: Boolean = false,
)

@Serializable
data class WorkoutHistoryResponseDto(
    val items: List<WorkoutSessionDto>,
    val total: Int,
    val limit: Int,
    val offset: Int,
)

@Serializable
data class ConflictDetailPayload(
    val message: String,
    @SerialName("server_revision") val serverRevision: Int,
    @SerialName("client_revision") val clientRevision: Int,
    @SerialName("server_session") val serverSession: WorkoutSessionDto,
)

@Serializable
data class ConflictEnvelopeDto(
    val detail: ConflictDetailPayload,
)
