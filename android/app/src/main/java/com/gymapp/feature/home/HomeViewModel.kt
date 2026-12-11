package com.gymapp.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.DashboardSummaryDto
import com.gymapp.data.remote.dto.MuscleRecoveryResponseDto
import com.gymapp.data.remote.dto.TrainingLoadResponseDto
import com.gymapp.data.remote.dto.WorkoutSessionDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeAlertItem(
    val title: String,
    val message: String,
    val tone: ApexTone,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val summary: DashboardSummaryDto? = null,
    val recentSessions: List<WorkoutSessionDto> = emptyList(),
    val muscleRecovery: MuscleRecoveryResponseDto? = null,
    val trainingLoad: TrainingLoadResponseDto? = null,
    val notifications: List<HomeAlertItem> = emptyList(),
    val showNotificationsDialog: Boolean = false,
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

    fun toggleNotifications(show: Boolean) {
        _uiState.update { it.copy(showNotificationsDialog = show) }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                runCatching { repo.syncPendingWorkouts() }
                repo.fetchAndCacheMe()
                coroutineScope {
                    val summaryDef = async { repo.getDashboardSummary() }
                    val historyDef = async { runCatching { repo.getWorkoutHistory() }.getOrDefault(emptyList()) }
                    val recDef = async { runCatching { repo.getMuscleRecovery() }.getOrNull() }
                    val loadDef = async { runCatching { repo.getTrainingLoad() }.getOrNull() }
                    val pendingDef = async { runCatching { repo.offlineDraftsFlow.firstOrNull().orEmpty() }.getOrDefault(emptyList()) }
                    val summary = summaryDef.await()
                    val history = historyDef.await().filter { it.status == "completed" }.take(4)
                    val rec = recDef.await()
                    val load = loadDef.await()
                    val pendingCount = pendingDef.await().count { it.syncState != "DRAFT" }
                    Triple(summary, history, Triple(rec, load, pendingCount))
                }
            }.onSuccess { (dto, history, extras) ->
                val (rec, load, pendingCount) = extras
                val alerts = buildAlerts(dto, rec, load, pendingCount)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        summary = dto,
                        recentSessions = history,
                        muscleRecovery = rec,
                        trainingLoad = load,
                        notifications = alerts,
                    )
                }
            }.onFailure { err ->
                val readableError = ApiErrorParser.toUserMessage(err, "Unable to load dashboard")
                val cached = repo.cachedProfileFlow.firstOrNull()
                if (cached != null) {
                    val offlineDto = DashboardSummaryDto(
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
                        statusNote = "Offline mode: showing cached athlete profile.",
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            summary = offlineDto,
                            notifications = listOf(
                                HomeAlertItem("Offline Mode", readableError, ApexTone.AMBER)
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

    private fun buildAlerts(
        summary: DashboardSummaryDto,
        rec: MuscleRecoveryResponseDto?,
        load: TrainingLoadResponseDto?,
        pendingSyncCount: Int,
    ): List<HomeAlertItem> = buildList {
        if (pendingSyncCount > 0) {
            add(
                HomeAlertItem(
                    title = "$pendingSyncCount Offline Workout(s) Pending",
                    message = "Tap Sync in Workout Tracker once connected to upload queued sessions.",
                    tone = ApexTone.AMBER,
                )
            )
        }
        if (!summary.onboardingCompleted) {
            add(
                HomeAlertItem(
                    title = "Complete Athlete Onboarding",
                    message = "Add body metrics and available equipment for personalized recovery & exercise filtering.",
                    tone = ApexTone.AMBER,
                )
            )
        }
        if (load?.spikeDetected == true) {
            add(
                HomeAlertItem(
                    title = "Workload Spike Detected",
                    message = load.recommendation,
                    tone = ApexTone.RED,
                )
            )
        }
        val recoveringCount = rec?.estimates?.count { it.dynamicStatus in setOf("recently_trained", "recovering") } ?: 0
        if (recoveringCount > 0) {
            add(
                HomeAlertItem(
                    title = "$recoveringCount Muscle Region(s) Recovering",
                    message = "Open 3D Body to inspect estimated recovery windows before heavy loading.",
                    tone = ApexTone.PURPLE,
                )
            )
        }
        if (summary.lowFrequencyMuscles.isNotEmpty()) {
            add(
                HomeAlertItem(
                    title = "Low-Frequency Muscles (7d)",
                    message = "Neglected groups: ${summary.lowFrequencyMuscles.joinToString(", ")}.",
                    tone = ApexTone.GREEN,
                )
            )
        }
    }
}
