package com.gymapp.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.ExerciseProgressionResponseDto
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MonthlyReportDto
import com.gymapp.data.remote.dto.MuscleBalanceResponseDto
import com.gymapp.data.remote.dto.TrainingLoadResponseDto
import com.gymapp.data.remote.dto.WeeklyReportDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProgressUiState(
    val isLoading: Boolean = true,
    val balanceDays: Int = 7,
    val reportDays: Int = 7,
    val exercises: List<ExerciseSummaryDto> = emptyList(),
    val selectedExerciseId: String? = null,
    val progression: ExerciseProgressionResponseDto? = null,
    val balance: MuscleBalanceResponseDto? = null,
    val trainingLoad: TrainingLoadResponseDto? = null,
    val weeklyReport: WeeklyReportDto? = null,
    val monthlyReport: MonthlyReportDto? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProgressUiState())
    val uiState: StateFlow<ProgressUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val days = _uiState.value.balanceDays
        val repDays = _uiState.value.reportDays
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val catalog = repo.searchExercises()
                val exId = _uiState.value.selectedExerciseId ?: catalog.firstOrNull()?.id
                val prog = exId?.let { repo.getExerciseProgression(it) }
                val bal = repo.getMuscleBalance(days)
                val load = repo.getTrainingLoad()
                val weekly = repo.getWeeklyReport(repDays)
                val monthly = repo.getMonthlyReport(if (repDays >= 30) repDays else 30)
                listOf(catalog, prog, bal, load, weekly, monthly)
            }.onSuccess { results ->
                @Suppress("UNCHECKED_CAST")
                val catalog = results[0] as List<ExerciseSummaryDto>
                val prog = results[1] as ExerciseProgressionResponseDto?
                val bal = results[2] as MuscleBalanceResponseDto
                val load = results[3] as TrainingLoadResponseDto
                val weekly = results[4] as WeeklyReportDto
                val monthly = results[5] as MonthlyReportDto
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        exercises = catalog,
                        selectedExerciseId = prog?.exerciseId ?: it.selectedExerciseId,
                        progression = prog,
                        balance = bal,
                        trainingLoad = load,
                        weeklyReport = weekly,
                        monthlyReport = monthly,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = ApiErrorParser.toUserMessage(err, "Failed to load analytics"))
                }
            }
        }
    }

    fun selectExercise(exerciseId: String) {
        _uiState.update { it.copy(selectedExerciseId = exerciseId) }
        viewModelScope.launch {
            runCatching { repo.getExerciseProgression(exerciseId) }
                .onSuccess { prog -> _uiState.update { it.copy(progression = prog) } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun selectBalanceDays(days: Int) {
        _uiState.update { it.copy(balanceDays = days) }
        viewModelScope.launch {
            runCatching { repo.getMuscleBalance(days) }
                .onSuccess { bal -> _uiState.update { it.copy(balance = bal) } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun selectReportDays(days: Int) {
        _uiState.update { it.copy(reportDays = days) }
        viewModelScope.launch {
            runCatching {
                val weekly = repo.getWeeklyReport(days)
                val monthly = repo.getMonthlyReport(if (days >= 30) days else 30)
                weekly to monthly
            }.onSuccess { (weekly, monthly) ->
                _uiState.update { it.copy(weeklyReport = weekly, monthlyReport = monthly) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }
}
