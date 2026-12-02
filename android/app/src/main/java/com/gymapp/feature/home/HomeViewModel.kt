package com.gymapp.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.DashboardSummaryDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val summary: DashboardSummaryDto? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                runCatching { repo.syncPendingWorkouts() }
                repo.fetchAndCacheMe()
                repo.getDashboardSummary()
            }.onSuccess { dto ->
                _uiState.update { it.copy(isLoading = false, summary = dto) }
            }.onFailure { err ->
                val readableError = ApiErrorParser.toUserMessage(err, "Unable to load dashboard")
                val cached = repo.cachedProfileFlow.firstOrNull()
                if (cached != null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            summary = DashboardSummaryDto(
                                greetingName = cached.name,
                                onboardingCompleted = cached.onboardingCompleted,
                                currentWeightKg = cached.currentWeightKg,
                                latestBmi = cached.bmi,
                                latestBmiCategory = cached.bmiCategory,
                                bmiDisclaimer = cached.bmiDisclaimer ?: "",
                                weeklyFrequencyTarget = cached.weeklyFrequency,
                                weeklyWorkoutsCompleted = 0,
                                trainingStreakDays = 0,
                                weeklyVolumeKg = 0.0,
                                equipmentCount = 0,
                                statusNote = "Offline mode: showing cached profile.",
                            ),
                            errorMessage = readableError,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = readableError)
                    }
                }
            }
        }
    }
}
