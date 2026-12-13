package com.gymapp.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.CustomExerciseCreateDto
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.ExerciseAlternativesResponseDto
import com.gymapp.data.remote.dto.ExerciseDetailDto
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class ExerciseLibraryUiState(
    val query: String = "",
    val selectedMuscleSlug: String? = null,
    val selectedLocation: String? = null,
    val selectedDifficulty: String? = null,
    val selectedEquipmentSlug: String? = null,
    val customOnlyFilter: Boolean = false,
    val muscles: List<MuscleGroupDto> = emptyList(),
    val equipmentOptions: List<EquipmentDto> = emptyList(),
    val exercises: List<ExerciseSummaryDto> = emptyList(),
    val selectedDetail: ExerciseDetailDto? = null,
    val alternatives: ExerciseAlternativesResponseDto? = null,
    val showCustomCreator: Boolean = false,
    val isSavingCustom: Boolean = false,
    val customError: String? = null,
    val isDeletingCustom: Boolean = false,
    val deleteError: String? = null,
    val isLoading: Boolean = true,
    val isLoadingDetail: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class ExerciseViewModel @Inject constructor(
    private val repo: GymRepository,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExerciseLibraryUiState())
    val uiState: StateFlow<ExerciseLibraryUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            runCatching { repo.listMuscles() }
                .onSuccess { list -> _uiState.update { it.copy(muscles = list) } }
            runCatching { repo.listEquipment() }
                .onSuccess { eq -> _uiState.update { it.copy(equipmentOptions = eq) } }
            executeSearch()
        }
    }

    fun updateQuery(q: String) {
        _uiState.update { it.copy(query = q) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250)
            executeSearch()
        }
    }

    fun selectMuscle(slug: String?) {
        _uiState.update { it.copy(selectedMuscleSlug = if (it.selectedMuscleSlug == slug) null else slug) }
        launchSearch()
    }

    fun selectLocation(loc: String?) {
        _uiState.update { it.copy(selectedLocation = if (it.selectedLocation == loc) null else loc) }
        launchSearch()
    }

    fun selectDifficulty(diff: String?) {
        _uiState.update { it.copy(selectedDifficulty = if (it.selectedDifficulty == diff) null else diff) }
        launchSearch()
    }

    fun selectEquipment(slug: String?) {
        _uiState.update { it.copy(selectedEquipmentSlug = if (it.selectedEquipmentSlug == slug) null else slug) }
        launchSearch()
    }

    fun toggleCustomOnly() {
        _uiState.update { it.copy(customOnlyFilter = !it.customOnlyFilter) }
        launchSearch()
    }

    fun openCustomCreator() {
        _uiState.update { it.copy(showCustomCreator = true, customError = null) }
    }

    fun closeCustomCreator() {
        _uiState.update { it.copy(showCustomCreator = false, customError = null) }
    }

    fun createCustomExercise(
        payload: CustomExerciseCreateDto,
        onCreated: (ExerciseDetailDto) -> Unit = {},
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingCustom = true, customError = null) }
            runCatching { repo.createCustomExercise(payload) }
                .onSuccess { created ->
                    _uiState.update { it.copy(isSavingCustom = false, showCustomCreator = false, customError = null) }
                    executeSearch()
                    onCreated(created)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSavingCustom = false,
                            customError = ApiErrorParser.toUserMessage(err, "Unable to save custom exercise"),
                        )
                    }
                }
        }
    }

    fun deleteCustomExercise(exerciseId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingCustom = true, deleteError = null) }
            runCatching { repo.deleteCustomExercise(exerciseId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isDeletingCustom = false,
                            selectedDetail = null,
                            alternatives = null,
                            deleteError = null,
                        )
                    }
                    executeSearch()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDeletingCustom = false,
                            deleteError = ApiErrorParser.toUserMessage(err, "Unable to delete custom exercise"),
                        )
                    }
                }
        }
    }

    fun reloadCatalogSilent() {
        viewModelScope.launch {
            executeSearch()
        }
    }

    private fun launchSearch() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { executeSearch() }
    }

    private suspend fun executeSearch() {
        val st = _uiState.value
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        runCatching {
            repo.searchExercises(
                query = st.query,
                muscleGroup = st.selectedMuscleSlug,
                equipment = st.selectedEquipmentSlug,
                difficulty = st.selectedDifficulty,
                location = st.selectedLocation,
            )
        }.onSuccess { list ->
            val filtered = if (st.customOnlyFilter) list.filter { it.isCustom } else list
            _uiState.update { it.copy(isLoading = false, exercises = filtered) }
        }.onFailure { err ->
            val cached = repo.getCachedExercisesSnapshot()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    exercises = cached,
                    errorMessage = ApiErrorParser.toUserMessage(err, "Offline cache shown"),
                )
            }
        }
    }

    fun openExerciseDetail(idOrSlug: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetail = true, alternatives = null, errorMessage = null, deleteError = null) }
            runCatching { repo.getExerciseDetail(idOrSlug) }
                .onSuccess { detail ->
                    _uiState.update { it.copy(isLoadingDetail = false, selectedDetail = detail) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingDetail = false, errorMessage = ApiErrorParser.toUserMessage(err, "Unable to load exercise detail")) }
                }
        }
    }

    fun loadAlternatives(exerciseId: String) {
        viewModelScope.launch {
            runCatching { repo.getExerciseAlternatives(exerciseId, useMyEquipment = false) }
                .onSuccess { alts -> _uiState.update { it.copy(alternatives = alts) } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun closeExerciseDetail() {
        _uiState.update { it.copy(selectedDetail = null, alternatives = null, deleteError = null) }
    }
}
