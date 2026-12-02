package com.gymapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class MuscleMapNodeDto(
    @SerialName("individual_muscle_id") val individualMuscleId: String,
    @SerialName("muscle_slug") val muscleSlug: String,
    @SerialName("anatomical_name") val anatomicalName: String,
    @SerialName("muscle_group_slug") val muscleGroupSlug: String,
    @SerialName("muscle_group_name") val muscleGroupName: String,
    val side: String,
    @SerialName("mesh_node_name") val meshNodeName: String? = null,
    @SerialName("visual_state") val visualState: String,
    @SerialName("stimulus_score") val stimulusScore: Double,
    @SerialName("normalized_stimulus") val normalizedStimulus: Double,
    @SerialName("effective_sets") val effectiveSets: Double,
    @SerialName("volume_kg") val volumeKg: Double,
    @SerialName("estimated_recovery_hours") val estimatedRecoveryHours: Double? = null,
    @SerialName("remaining_recovery_hours") val remainingRecoveryHours: Double,
    @SerialName("recovery_progress_pct") val recoveryProgressPct: Double,
    @SerialName("last_trained_at") val lastTrainedAt: String? = null,
    @SerialName("estimated_ready_at") val estimatedReadyAt: String? = null,
    @SerialName("latest_readiness_status") val latestReadinessStatus: String? = null,
    @SerialName("comparison_stimulus_delta") val comparisonStimulusDelta: Double? = null,
)

@Serializable
data class MuscleMapResponseDto(
    @SerialName("period_label") val periodLabel: String,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("model_version_tag") val modelVersionTag: String,
    @SerialName("stimulus_disclaimer") val stimulusDisclaimer: String,
    @SerialName("recovery_disclaimer") val recoveryDisclaimer: String,
    val muscles: List<MuscleMapNodeDto> = emptyList(),
)

@Serializable
data class MuscleRecoveryItemDto(
    val id: String,
    @SerialName("individual_muscle_id") val individualMuscleId: String,
    @SerialName("muscle_slug") val muscleSlug: String,
    @SerialName("anatomical_name") val anatomicalName: String,
    @SerialName("muscle_group_name") val muscleGroupName: String,
    @SerialName("model_version_tag") val modelVersionTag: String,
    @SerialName("trained_at") val trainedAt: String,
    @SerialName("estimated_recovery_hours") val estimatedRecoveryHours: Double,
    @SerialName("estimated_ready_at") val estimatedReadyAt: String,
    @SerialName("remaining_hours") val remainingHours: Double,
    @SerialName("recovery_progress_pct") val recoveryProgressPct: Double,
    @SerialName("dynamic_status") val dynamicStatus: String,
    @SerialName("calculation_inputs") val calculationInputs: Map<String, JsonElement> = emptyMap(),
    @SerialName("formula_breakdown") val formulaBreakdown: Map<String, JsonElement> = emptyMap(),
    @SerialName("latest_readiness_status") val latestReadinessStatus: String? = null,
)

@Serializable
data class MuscleRecoveryResponseDto(
    @SerialName("as_of") val asOf: String,
    @SerialName("recovery_disclaimer") val recoveryDisclaimer: String,
    @SerialName("accuracy_distinction") val accuracyDistinction: Map<String, String> = emptyMap(),
    val estimates: List<MuscleRecoveryItemDto> = emptyList(),
)

@Serializable
data class MuscleReadinessCreateDto(
    @SerialName("muscle_slug") val muscleSlug: String,
    @SerialName("soreness_level") val sorenessLevel: String,
    @SerialName("unusual_pain") val unusualPain: Boolean,
    @SerialName("strength_status") val strengthStatus: String,
    @SerialName("overall_fatigue") val overallFatigue: String,
    @SerialName("warmup_assessment_passed") val warmupAssessmentPassed: Boolean? = null,
    val notes: String? = null,
)

@Serializable
data class MuscleReadinessResponseDto(
    val id: String,
    @SerialName("individual_muscle_id") val individualMuscleId: String,
    @SerialName("muscle_slug") val muscleSlug: String,
    @SerialName("anatomical_name") val anatomicalName: String,
    @SerialName("computed_status") val computedStatus: String,
    @SerialName("pain_or_weakness_override") val painOrWeaknessOverride: Boolean,
    @SerialName("suggest_warmup_check") val suggestWarmupCheck: Boolean,
    @SerialName("remaining_recovery_hours") val remainingRecoveryHours: Double,
    val rationale: String,
    val disclaimer: String,
    @SerialName("assessed_at") val assessedAt: String,
)
