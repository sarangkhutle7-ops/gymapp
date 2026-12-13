package com.gymapp.feature.intelligence

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.MuscleMapNodeDto
import com.gymapp.data.remote.dto.MuscleMapResponseDto
import com.gymapp.data.remote.dto.MuscleReadinessCreateDto
import com.gymapp.data.remote.dto.MuscleReadinessResponseDto
import com.gymapp.data.remote.dto.MuscleRecoveryResponseDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AnatomyCameraView {
    FRONT,
    BACK,
}

enum class BilateralSideFilter(val label: String, val apiValue: String) {
    BOTH("Both", "both"),
    LEFT("Left", "left"),
    RIGHT("Right", "right"),
}

data class TappedMeshEvent(
    val meshName: String,
    val side: String,
    val canonicalGroups: List<String>,
    val parentGroups: List<String>,
    val backendMuscleSlugs: List<String>,
    val subMuscleLabel: String,
)

data class SelectedMuscleSummary(
    val title: String,
    val subtitle: String,
    val primaryGroupSlug: String,
    val parentGroupSlug: String?,
    val side: String,
    val meshName: String?,
    val backendSlugs: List<String>,
    val stimulusScore: Double,
    val effectiveSets: Double,
    val remainingRecoveryHours: Double,
    val visualState: String,
    val readinessSlug: String,
    val readinessDisplayName: String,
)

data class ReadinessDraft(
    val muscleSlug: String,
    val anatomicalName: String,
    val sorenessLevel: String = "none",
    val unusualPain: Boolean = false,
    val strengthStatus: String = "normal",
    val overallFatigue: String = "normal",
    val warmupPassed: Boolean? = null,
)

data class MuscleIntelligenceUiState(
    val period: String = "7d",
    val isLoading: Boolean = true,
    val cameraView: AnatomyCameraView = AnatomyCameraView.FRONT,
    val sideFilter: BilateralSideFilter = BilateralSideFilter.BOTH,
    val selectedParentSlug: String? = null,
    val selectedGroupSlug: String? = null,
    val selectedMeshName: String? = null,
    val selectedSubMuscleLabel: String? = null,
    val modelReady: Boolean = false,
    val loadedMeshCount: Int = 0,
    val viewerError: String? = null,
    val muscleGroups: List<MuscleGroupDto> = emptyList(),
    val muscleMap: MuscleMapResponseDto? = null,
    val recovery: MuscleRecoveryResponseDto? = null,
    val selectedSummary: SelectedMuscleSummary? = null,
    val relatedExercises: List<ExerciseSummaryDto> = emptyList(),
    val isLoadingExercises: Boolean = false,
    val readinessDraft: ReadinessDraft? = null,
    val latestReadinessResult: MuscleReadinessResponseDto? = null,
    val isSubmittingReadiness: Boolean = false,
    val errorMessage: String? = null,
)

object CanonicalAnatomyCatalog {
    val parentChildren: Map<String, List<String>> = mapOf(
        "chest" to listOf("upper_chest", "middle_chest", "lower_chest"),
        "back" to listOf("latissimus_dorsi", "trapezius", "rhomboids"),
        "shoulders" to listOf("anterior_deltoid", "lateral_deltoid", "posterior_deltoid"),
    )

    val childToParent: Map<String, String> = buildMap {
        parentChildren.forEach { (parent, children) ->
            children.forEach { child -> put(child, parent) }
        }
    }

    val groupDisplayNames: Map<String, String> = mapOf(
        "chest" to "Chest",
        "upper_chest" to "Upper Chest",
        "middle_chest" to "Middle Chest",
        "lower_chest" to "Lower Chest",
        "back" to "Back",
        "latissimus_dorsi" to "Latissimus Dorsi",
        "trapezius" to "Trapezius",
        "rhomboids" to "Rhomboids",
        "shoulders" to "Shoulders",
        "anterior_deltoid" to "Anterior Deltoid",
        "lateral_deltoid" to "Lateral Deltoid",
        "posterior_deltoid" to "Posterior Deltoid",
        "biceps" to "Biceps Brachii",
        "brachialis" to "Brachialis",
        "triceps" to "Triceps Brachii",
        "forearms" to "Forearms",
        "abdominals" to "Abdominals",
        "obliques" to "Obliques",
        "quadriceps" to "Quadriceps",
        "hamstrings" to "Hamstrings",
        "glutes" to "Glutes",
        "adductors" to "Adductors",
        "abductors" to "Abductors",
        "calves" to "Calves",
    )

    val frontPrimarySlugs: List<String> = listOf(
        "chest", "upper_chest", "middle_chest", "lower_chest",
        "shoulders", "anterior_deltoid", "lateral_deltoid",
        "biceps", "brachialis", "forearms",
        "abdominals", "obliques",
        "quadriceps", "adductors", "abductors",
    )

    val backPrimarySlugs: List<String> = listOf(
        "back", "latissimus_dorsi", "trapezius", "rhomboids",
        "shoulders", "posterior_deltoid", "lateral_deltoid",
        "triceps", "forearms",
        "glutes", "hamstrings", "calves", "abductors", "obliques",
    )

    fun resolveLeafSlugs(slug: String): List<String> = parentChildren[slug] ?: listOf(slug)

    fun filterNodesForSelection(
        nodes: List<MuscleMapNodeDto>,
        groupSlug: String?,
        sideFilter: BilateralSideFilter,
    ): List<MuscleMapNodeDto> {
        if (groupSlug == null) return emptyList()
        val leafSet = resolveLeafSlugs(groupSlug).toSet()
        return nodes.filter { node ->
            val inGroup = node.muscleGroupSlug in leafSet
            val matchesSide = when (sideFilter) {
                BilateralSideFilter.BOTH -> true
                BilateralSideFilter.LEFT -> node.side == "left" || node.side == "bilateral"
                BilateralSideFilter.RIGHT -> node.side == "right" || node.side == "bilateral"
            }
            inGroup && matchesSide
        }
    }
}

@HiltViewModel
class MuscleIntelligenceViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MuscleIntelligenceUiState())
    val uiState: StateFlow<MuscleIntelligenceUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun selectPeriod(period: String) {
        _uiState.update { it.copy(period = period) }
        refresh()
    }

    fun setCameraView(view: AnatomyCameraView) {
        // Switching Front/Back updates camera without clearing selection or reloading GLB
        _uiState.update { it.copy(cameraView = view) }
    }

    fun setSideFilter(sideFilter: BilateralSideFilter) {
        _uiState.update { st ->
            // If a specific opposite-side mesh was active, switch to group-level bilateral selection so L/R toggles cleanly
            val nextMeshName = if (st.selectedMeshName != null && sideFilter != BilateralSideFilter.BOTH) null else st.selectedMeshName
            val updated = st.copy(sideFilter = sideFilter, selectedMeshName = nextMeshName)
            updated.copy(selectedSummary = buildSelectedSummary(updated))
        }
    }

    fun selectParentOrGroup(slug: String?) {
        if (slug == null) {
            clearSelection()
            return
        }
        val parentSlug = if (CanonicalAnatomyCatalog.parentChildren.containsKey(slug)) {
            slug
        } else {
            CanonicalAnatomyCatalog.childToParent[slug]
        }
        _uiState.update { st ->
            val updated = st.copy(
                selectedParentSlug = parentSlug,
                selectedGroupSlug = slug,
                selectedMeshName = null,
                selectedSubMuscleLabel = null,
            )
            updated.copy(selectedSummary = buildSelectedSummary(updated))
        }
        val targetForExercises = CanonicalAnatomyCatalog.resolveLeafSlugs(slug).firstOrNull() ?: slug
        loadExercisesForMuscleGroup(targetForExercises)
    }

    fun onModelReady(meshCount: Int) {
        _uiState.update { it.copy(modelReady = true, loadedMeshCount = meshCount, viewerError = null) }
    }

    fun onViewerError(error: String) {
        _uiState.update { it.copy(viewerError = error) }
    }

    fun onMeshTapped(event: TappedMeshEvent) {
        val primaryGroup = event.canonicalGroups.firstOrNull() ?: return
        val parentGroup = event.parentGroups.firstOrNull() ?: CanonicalAnatomyCatalog.childToParent[primaryGroup]
        val tappedSide = when (event.side) {
            "left" -> BilateralSideFilter.LEFT
            "right" -> BilateralSideFilter.RIGHT
            else -> BilateralSideFilter.BOTH
        }
        _uiState.update { st ->
            val updated = st.copy(
                selectedParentSlug = parentGroup,
                selectedGroupSlug = primaryGroup,
                selectedMeshName = event.meshName,
                selectedSubMuscleLabel = event.subMuscleLabel,
                sideFilter = tappedSide,
            )
            updated.copy(selectedSummary = buildSelectedSummary(updated, event))
        }
        loadExercisesForMuscleGroup(primaryGroup)
    }

    fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedParentSlug = null,
                selectedGroupSlug = null,
                selectedMeshName = null,
                selectedSubMuscleLabel = null,
                selectedSummary = null,
                relatedExercises = emptyList(),
            )
        }
    }

    fun refresh() {
        val p = _uiState.value.period
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val map = repo.getMuscleMap(p)
                val rec = repo.getMuscleRecovery()
                val groups = runCatching { repo.listMuscles() }.getOrDefault(emptyList())
                Triple(map, rec, groups)
            }.onSuccess { (map, rec, groups) ->
                _uiState.update { st ->
                    val updated = st.copy(
                        isLoading = false,
                        muscleMap = map,
                        recovery = rec,
                        muscleGroups = groups,
                    )
                    updated.copy(selectedSummary = buildSelectedSummary(updated))
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = ApiErrorParser.toUserMessage(err, "Failed to load muscle intelligence"))
                }
            }
        }
    }

    fun refreshSilentIfLoaded() {
        val stNow = _uiState.value
        if (stNow.muscleMap == null || stNow.isLoading) return
        val p = stNow.period
        viewModelScope.launch {
            runCatching {
                val map = repo.getMuscleMap(p)
                val rec = repo.getMuscleRecovery()
                map to rec
            }.onSuccess { (map, rec) ->
                _uiState.update { st ->
                    val updated = st.copy(muscleMap = map, recovery = rec)
                    updated.copy(selectedSummary = buildSelectedSummary(updated))
                }
            }
            stNow.selectedGroupSlug?.let { slug ->
                val target = CanonicalAnatomyCatalog.resolveLeafSlugs(slug).firstOrNull() ?: slug
                loadExercisesForMuscleGroup(target)
            }
        }
    }

    private fun loadExercisesForMuscleGroup(muscleGroupSlug: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingExercises = true) }
            runCatching { repo.searchExercises(muscleGroup = muscleGroupSlug) }
                .onSuccess { list -> _uiState.update { it.copy(relatedExercises = list, isLoadingExercises = false) } }
                .onFailure { _uiState.update { it.copy(relatedExercises = emptyList(), isLoadingExercises = false) } }
        }
    }

    private fun buildSelectedSummary(
        state: MuscleIntelligenceUiState,
        tappedEvent: TappedMeshEvent? = null,
    ): SelectedMuscleSummary? {
        val groupSlug = state.selectedGroupSlug ?: return null
        val nodes = state.muscleMap?.muscles.orEmpty()
        val matchedNodes = CanonicalAnatomyCatalog.filterNodesForSelection(nodes, groupSlug, state.sideFilter)

        val groupName = CanonicalAnatomyCatalog.groupDisplayNames[groupSlug] ?: groupSlug
        val parentSlug = CanonicalAnatomyCatalog.childToParent[groupSlug]
        val parentName = parentSlug?.let { CanonicalAnatomyCatalog.groupDisplayNames[it] }
        val sideText = state.sideFilter.label

        val title = when {
            state.selectedSubMuscleLabel != null -> "${state.selectedSubMuscleLabel} ($sideText)"
            parentName != null -> "$parentName • $groupName ($sideText)"
            else -> "$groupName ($sideText)"
        }
        val overlapNote = if (tappedEvent != null && tappedEvent.canonicalGroups.size > 1) {
            " • Shared in: ${tappedEvent.canonicalGroups.joinToString(" & ") { CanonicalAnatomyCatalog.groupDisplayNames[it] ?: it }}"
        } else if (groupSlug == "abductors") {
            " • Includes Tensor Fasciae Latae, Gluteus Medius & Minimus"
        } else if (groupSlug == "glutes") {
            " • Gluteus Medius/Minimus shared with Abductors"
        } else {
            ""
        }
        val subtitle = "${groupName}${overlapNote}"

        val maxStimulus = matchedNodes.maxOfOrNull { it.stimulusScore } ?: 0.0
        val maxSets = matchedNodes.maxOfOrNull { it.effectiveSets } ?: 0.0
        val maxRemaining = matchedNodes.maxOfOrNull { it.remainingRecoveryHours } ?: 0.0
        val visualState = matchedNodes.firstOrNull { it.visualState != "not_recently_trained" }?.visualState
            ?: matchedNodes.firstOrNull()?.visualState
            ?: "not_recently_trained"

        val readinessNode = matchedNodes.firstOrNull()
        val readinessSlug = readinessNode?.muscleSlug ?: tappedEvent?.backendMuscleSlugs?.firstOrNull() ?: groupSlug
        val readinessName = readinessNode?.anatomicalName ?: title

        return SelectedMuscleSummary(
            title = title,
            subtitle = subtitle,
            primaryGroupSlug = groupSlug,
            parentGroupSlug = parentSlug,
            side = state.sideFilter.apiValue,
            meshName = state.selectedMeshName,
            backendSlugs = matchedNodes.map { it.muscleSlug }.distinct(),
            stimulusScore = maxStimulus,
            effectiveSets = maxSets,
            remainingRecoveryHours = maxRemaining,
            visualState = visualState,
            readinessSlug = readinessSlug,
            readinessDisplayName = readinessName,
        )
    }

    fun openReadinessCheck(muscleSlug: String, anatomicalName: String) {
        _uiState.update {
            it.copy(
                readinessDraft = ReadinessDraft(muscleSlug = muscleSlug, anatomicalName = anatomicalName),
                latestReadinessResult = null,
            )
        }
    }

    fun closeReadinessCheck() {
        _uiState.update { it.copy(readinessDraft = null) }
    }

    fun updateDraft(transform: (ReadinessDraft) -> ReadinessDraft) {
        _uiState.update { st -> st.copy(readinessDraft = st.readinessDraft?.let(transform)) }
    }

    fun submitReadiness() {
        val draft = _uiState.value.readinessDraft ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReadiness = true) }
            runCatching {
                repo.submitMuscleReadiness(
                    MuscleReadinessCreateDto(
                        muscleSlug = draft.muscleSlug,
                        sorenessLevel = draft.sorenessLevel,
                        unusualPain = draft.unusualPain,
                        strengthStatus = draft.strengthStatus,
                        overallFatigue = draft.overallFatigue,
                        warmupAssessmentPassed = draft.warmupPassed,
                    )
                )
            }.onSuccess { res ->
                _uiState.update {
                    it.copy(
                        isSubmittingReadiness = false,
                        readinessDraft = null,
                        latestReadinessResult = res,
                    )
                }
                refresh()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSubmittingReadiness = false, errorMessage = ApiErrorParser.toUserMessage(err, "Failed to submit readiness"))
                }
            }
        }
    }
}
