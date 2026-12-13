package com.gymapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class IndividualMuscleDto(
    val id: String,
    val slug: String,
    @SerialName("anatomical_name") val anatomicalName: String,
    val side: String,
    @SerialName("mesh_node_name") val meshNodeName: String? = null,
    @SerialName("base_recovery_hours") val baseRecoveryHours: Int,
    @SerialName("is_large_muscle") val isLargeMuscle: Boolean,
)

@Serializable
data class MuscleGroupDto(
    val id: String,
    val slug: String,
    val name: String,
    @SerialName("parent_group_id") val parentGroupId: String? = null,
    @SerialName("display_order") val displayOrder: Int,
    @SerialName("individual_muscles") val individualMuscles: List<IndividualMuscleDto> = emptyList(),
)

@Serializable
data class ExerciseMediaDto(
    val id: String,
    @SerialName("media_type") val mediaType: String,
    val url: String,
    val caption: String? = null,
    @SerialName("display_order") val displayOrder: Int,
    @SerialName("source_name") val sourceName: String,
    @SerialName("license_spdx") val licenseSpdx: String,
    @SerialName("attribution_text") val attributionText: String,
)

@Serializable
data class ExerciseMuscleTargetDto(
    @SerialName("muscle_slug") val muscleSlug: String,
    @SerialName("anatomical_name") val anatomicalName: String,
    @SerialName("muscle_group_slug") val muscleGroupSlug: String,
    @SerialName("muscle_group_name") val muscleGroupName: String,
    val role: String,
    @SerialName("contribution_weight") val contributionWeight: Double,
)

@Serializable
data class ExerciseSummaryDto(
    val id: String,
    val slug: String,
    val name: String,
    val category: String,
    val modality: String,
    val difficulty: String,
    @SerialName("location_support") val locationSupport: String,
    @SerialName("equipment_slug") val equipmentSlug: String? = null,
    @SerialName("equipment_name") val equipmentName: String? = null,
    @SerialName("primary_muscles") val primaryMuscles: List<String> = emptyList(),
    @SerialName("secondary_muscles") val secondaryMuscles: List<String> = emptyList(),
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("suggested_sets") val suggestedSets: String,
    @SerialName("suggested_reps") val suggestedReps: String,
    @SerialName("is_custom") val isCustom: Boolean = false,
)

@Serializable
data class ExerciseListResponseDto(
    val items: List<ExerciseSummaryDto>,
    val total: Int,
    val limit: Int,
    val offset: Int,
)

@Serializable
data class ExerciseDetailDto(
    val id: String,
    val slug: String,
    val name: String,
    val description: String,
    val category: String,
    val modality: String,
    val difficulty: String,
    @SerialName("location_support") val locationSupport: String,
    @SerialName("equipment_slug") val equipmentSlug: String? = null,
    @SerialName("equipment_name") val equipmentName: String? = null,
    @SerialName("starting_position") val startingPosition: String,
    @SerialName("movement_technique") val movementTechnique: String,
    @SerialName("breathing_instructions") val breathingInstructions: String,
    @SerialName("common_mistakes") val commonMistakes: List<String> = emptyList(),
    @SerialName("safety_considerations") val safetyConsiderations: String,
    @SerialName("suggested_sets") val suggestedSets: String,
    @SerialName("suggested_reps") val suggestedReps: String,
    @SerialName("source_name") val sourceName: String,
    @SerialName("license_spdx") val licenseSpdx: String,
    @SerialName("muscle_targets") val muscleTargets: List<ExerciseMuscleTargetDto> = emptyList(),
    val media: List<ExerciseMediaDto> = emptyList(),
    @SerialName("is_custom") val isCustom: Boolean = false,
)

@Serializable
data class CustomExerciseCreateDto(
    val name: String,
    val description: String = "",
    val category: String = "compound",
    val modality: String = "weighted",
    val difficulty: String = "intermediate",
    @SerialName("location_support") val locationSupport: String = "both",
    @SerialName("equipment_slug") val equipmentSlug: String? = null,
    @SerialName("suggested_sets") val suggestedSets: String = "3-4",
    @SerialName("suggested_reps") val suggestedReps: String = "8-12",
    @SerialName("primary_muscle_slugs") val primaryMuscleSlugs: List<String>,
    @SerialName("secondary_muscle_slugs") val secondaryMuscleSlugs: List<String> = emptyList(),
    @SerialName("starting_position") val startingPosition: String? = null,
    @SerialName("movement_technique") val movementTechnique: String? = null,
    @SerialName("breathing_instructions") val breathingInstructions: String? = null,
    @SerialName("safety_considerations") val safetyConsiderations: String? = null,
)

@Serializable
data class ScheduledExerciseInputDto(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("order_index") val orderIndex: Int = 0,
    @SerialName("target_sets") val targetSets: Int = 3,
    @SerialName("target_reps") val targetReps: String = "8-12",
)

@Serializable
data class WorkoutDayInputDto(
    @SerialName("day_order") val dayOrder: Int,
    val name: String,
    @SerialName("is_rest_day") val isRestDay: Boolean = false,
    @SerialName("muscle_group_slugs") val muscleGroupSlugs: List<String> = emptyList(),
    val exercises: List<ScheduledExerciseInputDto> = emptyList(),
)

@Serializable
data class WorkoutSplitCreateDto(
    val name: String,
    @SerialName("split_type") val splitType: String = "custom",
    @SerialName("days_per_week") val daysPerWeek: Int,
    val description: String? = null,
    @SerialName("base_split_id") val baseSplitId: String? = null,
    val activate: Boolean = true,
    val days: List<WorkoutDayInputDto>,
)

@Serializable
data class WorkoutSplitUpdateDto(
    val name: String? = null,
    @SerialName("split_type") val splitType: String? = null,
    @SerialName("days_per_week") val daysPerWeek: Int? = null,
    val description: String? = null,
    @SerialName("is_active") val isActive: Boolean? = null,
    val days: List<WorkoutDayInputDto>? = null,
)

@Serializable
data class ScheduledExerciseDto(
    val id: String,
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("exercise_slug") val exerciseSlug: String,
    @SerialName("exercise_name") val exerciseName: String,
    @SerialName("order_index") val orderIndex: Int,
    @SerialName("target_sets") val targetSets: Int,
    @SerialName("target_reps") val targetReps: String,
)

@Serializable
data class WorkoutDayDto(
    val id: String,
    @SerialName("day_order") val dayOrder: Int,
    val name: String,
    @SerialName("is_rest_day") val isRestDay: Boolean,
    @SerialName("muscle_group_slugs") val muscleGroupSlugs: List<String> = emptyList(),
    @SerialName("muscle_group_names") val muscleGroupNames: List<String> = emptyList(),
    val exercises: List<ScheduledExerciseDto> = emptyList(),
)

@Serializable
data class SplitWarningDto(
    val code: String,
    val severity: String,
    val message: String,
    @SerialName("affected_days") val affectedDays: List<Int> = emptyList(),
    @SerialName("muscle_slugs") val muscleSlugs: List<String> = emptyList(),
)

@Serializable
data class SplitValidationDto(
    @SerialName("has_warnings") val hasWarnings: Boolean,
    val warnings: List<SplitWarningDto> = emptyList(),
    @SerialName("weekly_muscle_frequency") val weeklyMuscleFrequency: Map<String, Int> = emptyMap(),
)

@Serializable
data class WorkoutSplitDto(
    val id: String,
    @SerialName("user_id") val userId: String? = null,
    val name: String,
    @SerialName("split_type") val splitType: String,
    @SerialName("days_per_week") val daysPerWeek: Int,
    val description: String? = null,
    @SerialName("is_template") val isTemplate: Boolean,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val days: List<WorkoutDayDto> = emptyList(),
    val validation: SplitValidationDto,
)

@Serializable
data class CurrentWorkoutPlanDto(
    @SerialName("active_split") val activeSplit: WorkoutSplitDto? = null,
    @SerialName("todays_day") val todaysDay: WorkoutDayDto? = null,
    val note: String,
)
