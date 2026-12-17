package com.gymapp.feature.splits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.CurrentWorkoutPlanDto
import com.gymapp.data.remote.dto.CustomExerciseCreateDto
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.ScheduledExerciseInputDto
import com.gymapp.data.remote.dto.WorkoutDayInputDto
import com.gymapp.data.remote.dto.WorkoutSplitCreateDto
import com.gymapp.data.remote.dto.WorkoutSplitDto
import com.gymapp.data.remote.dto.WorkoutSplitUpdateDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditableSplitDay(
    val dayOrder: Int,
    val name: String,
    val isRestDay: Boolean = false,
    val muscleSlugs: Set<String> = emptySet(),
    val exerciseIds: List<String> = emptyList(),
)

data class SplitBuilderDraft(
    val editingSplitId: String? = null,
    val name: String = "My Custom Split",
    val days: List<EditableSplitDay> = listOf(
        EditableSplitDay(1, "Day 1 - Upper", false, setOf("chest", "back")),
        EditableSplitDay(2, "Day 2 - Lower", false, setOf("quadriceps", "hamstrings")),
        EditableSplitDay(3, "Day 3 - Rest", true, emptySet()),
    ),
)

data class SplitPlannerUiState(
    val isLoading: Boolean = true,
    val currentPlan: CurrentWorkoutPlanDto? = null,
    val allSplits: List<WorkoutSplitDto> = emptyList(),
    val muscles: List<MuscleGroupDto> = emptyList(),
    val equipmentOptions: List<EquipmentDto> = emptyList(),
    val exercises: List<ExerciseSummaryDto> = emptyList(),
    val builderDraft: SplitBuilderDraft? = null,
    val showCustomExerciseForDay: Int? = null,
    val isSavingCustomExercise: Boolean = false,
    val customExerciseError: String? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class SplitPlannerViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SplitPlannerUiState())
    val uiState: StateFlow<SplitPlannerUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val exercisesResult = runCatching { repo.searchExercises() }
            val exercises = exercisesResult.getOrElse { repo.getCachedExercisesSnapshot() }
            val muscles = runCatching { repo.listMuscles() }.getOrDefault(emptyList())
            val equipment = runCatching { repo.listEquipment() }.getOrDefault(emptyList())

            runCatching {
                val plan = repo.getCurrentWorkoutPlan()
                val splits = repo.listWorkoutSplits()
                plan to splits
            }.onSuccess { (plan, splits) ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        currentPlan = plan,
                        allSplits = splits,
                        muscles = muscles.ifEmpty { it.muscles },
                        equipmentOptions = equipment.ifEmpty { it.equipmentOptions },
                        exercises = exercises.ifEmpty { it.exercises },
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        muscles = muscles.ifEmpty { it.muscles },
                        equipmentOptions = equipment.ifEmpty { it.equipmentOptions },
                        exercises = exercises.ifEmpty { it.exercises },
                        errorMessage = ApiErrorParser.toUserMessage(err, "Unable to load workout splits"),
                    )
                }
            }
        }
    }

    fun activateSplit(splitId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching { repo.activateWorkoutSplit(splitId) }
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false) }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = err.message) }
                }
        }
    }

    fun deleteCustomSplit(splitId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching { repo.deleteWorkoutSplit(splitId) }
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false) }
                    refresh()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSaving = false, errorMessage = err.message) }
                }
        }
    }

    fun openNewBuilder() {
        _uiState.update { it.copy(builderDraft = SplitBuilderDraft(), errorMessage = null) }
        if (_uiState.value.exercises.isEmpty()) refresh()
    }

    fun openEditBuilder(split: WorkoutSplitDto) {
        val draft = SplitBuilderDraft(
            editingSplitId = if (split.isTemplate) null else split.id,
            name = if (split.isTemplate) "${split.name} (Custom)" else split.name,
            days = split.days.map { d ->
                EditableSplitDay(
                    dayOrder = d.dayOrder,
                    name = d.name,
                    isRestDay = d.isRestDay,
                    muscleSlugs = d.muscleGroupSlugs.toSet(),
                    exerciseIds = d.exercises.map { it.exerciseId },
                )
            },
        )
        _uiState.update { it.copy(builderDraft = draft, errorMessage = null) }
        if (_uiState.value.exercises.isEmpty()) refresh()
    }

    fun closeBuilder() {
        _uiState.update { it.copy(builderDraft = null, errorMessage = null) }
    }

    fun updateDraftName(name: String) {
        _uiState.update { st -> st.copy(builderDraft = st.builderDraft?.copy(name = name)) }
    }

    fun addDayToDraft() {
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            if (draft.days.size >= 7) return@update st
            val nextOrder = draft.days.size + 1
            st.copy(
                builderDraft = draft.copy(
                    days = draft.days + EditableSplitDay(nextOrder, "Day $nextOrder")
                )
            )
        }
    }

    fun removeDay(index: Int) {
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            if (draft.days.size <= 1) return@update st
            val remaining = draft.days.filterIndexed { i, _ -> i != index }
                .mapIndexed { i, d -> d.copy(dayOrder = i + 1) }
            st.copy(builderDraft = draft.copy(days = remaining))
        }
    }

    fun moveDayUp(index: Int) {
        if (index <= 0) return
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            val mutable = draft.days.toMutableList()
            val tmp = mutable[index - 1]
            mutable[index - 1] = mutable[index]
            mutable[index] = tmp
            val reindexed = mutable.mapIndexed { i, d -> d.copy(dayOrder = i + 1) }
            st.copy(builderDraft = draft.copy(days = reindexed))
        }
    }

    fun renameDay(index: Int, name: String) {
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            val updated = draft.days.mapIndexed { i, d -> if (i == index) d.copy(name = name) else d }
            st.copy(builderDraft = draft.copy(days = updated))
        }
    }

    fun toggleRestDay(index: Int) {
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            val updated = draft.days.mapIndexed { i, d ->
                if (i == index) d.copy(isRestDay = !d.isRestDay) else d
            }
            st.copy(builderDraft = draft.copy(days = updated))
        }
    }

    fun toggleDayMuscle(index: Int, muscleSlug: String) {
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            val updated = draft.days.mapIndexed { i, d ->
                if (i == index) {
                    val nextSet = if (muscleSlug in d.muscleSlugs) d.muscleSlugs - muscleSlug else d.muscleSlugs + muscleSlug
                    d.copy(muscleSlugs = nextSet)
                } else d
            }
            st.copy(builderDraft = draft.copy(days = updated))
        }
    }

    fun toggleDayExercise(index: Int, exerciseId: String) {
        _uiState.update { st ->
            val draft = st.builderDraft ?: return@update st
            val updated = draft.days.mapIndexed { i, d ->
                if (i == index) {
                    val nextList = if (exerciseId in d.exerciseIds) d.exerciseIds - exerciseId else d.exerciseIds + exerciseId
                    d.copy(exerciseIds = nextList)
                } else d
            }
            st.copy(builderDraft = draft.copy(days = updated))
        }
    }

    fun openCustomExerciseForDay(dayIndex: Int) {
        _uiState.update { it.copy(showCustomExerciseForDay = dayIndex, customExerciseError = null) }
    }

    fun closeCustomExerciseForDay() {
        _uiState.update { it.copy(showCustomExerciseForDay = null, customExerciseError = null) }
    }

    fun createCustomExerciseForDay(payload: CustomExerciseCreateDto) {
        val targetDay = _uiState.value.showCustomExerciseForDay ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingCustomExercise = true, customExerciseError = null) }
            runCatching { repo.createCustomExercise(payload) }
                .onSuccess { created ->
                    val updatedCatalog = runCatching { repo.searchExercises() }
                        .getOrDefault(_uiState.value.exercises)
                    _uiState.update { st ->
                        val draft = st.builderDraft
                        val nextDraft = if (draft != null) {
                            val updatedDays = draft.days.mapIndexed { idx, d ->
                                if (idx == targetDay && created.id !in d.exerciseIds) {
                                    d.copy(exerciseIds = d.exerciseIds + created.id)
                                } else d
                            }
                            draft.copy(days = updatedDays)
                        } else null
                        st.copy(
                            exercises = updatedCatalog.ifEmpty { st.exercises },
                            builderDraft = nextDraft,
                            isSavingCustomExercise = false,
                            showCustomExerciseForDay = null,
                            customExerciseError = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSavingCustomExercise = false,
                            customExerciseError = ApiErrorParser.toUserMessage(err, "Unable to save custom exercise"),
                        )
                    }
                }
        }
    }

    fun saveDraft() {
        val draft = _uiState.value.builderDraft ?: return
        if (draft.name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a split name before saving.") }
            return
        }
        val dayInputs = draft.days.mapIndexed { idx, d ->
            WorkoutDayInputDto(
                dayOrder = idx + 1,
                name = d.name.ifBlank { "Day ${idx + 1}" },
                isRestDay = d.isRestDay,
                muscleGroupSlugs = if (d.isRestDay) emptyList() else d.muscleSlugs.toList(),
                exercises = if (d.isRestDay) emptyList() else d.exerciseIds.mapIndexed { exIdx, eid ->
                    ScheduledExerciseInputDto(exerciseId = eid, orderIndex = exIdx)
                },
            )
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = runCatching {
                if (draft.editingSplitId == null) {
                    repo.createWorkoutSplit(
                        WorkoutSplitCreateDto(
                            name = draft.name.trim(),
                            splitType = "custom",
                            daysPerWeek = dayInputs.size,
                            activate = true,
                            days = dayInputs,
                        )
                    )
                } else {
                    repo.updateWorkoutSplit(
                        splitId = draft.editingSplitId,
                        payload = WorkoutSplitUpdateDto(
                            name = draft.name.trim(),
                            daysPerWeek = dayInputs.size,
                            isActive = true,
                            days = dayInputs,
                        ),
                    )
                }
            }
            result.onSuccess {
                _uiState.update { it.copy(isSaving = false, builderDraft = null) }
                refresh()
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false, errorMessage = ApiErrorParser.toUserMessage(err, "Save failed")) }
            }
        }
    }
}
