package com.gymapp.feature.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.LocalWorkoutDraftPayload
import com.gymapp.data.WorkoutSyncResult
import com.gymapp.data.remote.dto.ConflictDetailPayload
import com.gymapp.data.remote.dto.CurrentWorkoutPlanDto
import com.gymapp.data.remote.dto.CustomExerciseCreateDto
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.ExerciseAlternativeDto
import com.gymapp.data.remote.dto.ExerciseAlternativesResponseDto
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.PersonalRecordDto
import com.gymapp.data.remote.dto.SessionExerciseInputDto
import com.gymapp.data.remote.dto.WorkoutSessionDto
import com.gymapp.data.remote.dto.WorkoutSessionUpdateDto
import com.gymapp.data.remote.dto.WorkoutSetInputDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

data class ActiveSetUi(
    val setNumber: Int,
    val setType: String = "working", // warmup | working | drop | failure
    val side: String = "bilateral",
    val weightText: String = "",
    val repsText: String = "",
    val rirText: String = "2",
    val restSec: Int = 90,
    val durationSecText: String = "",
    val distanceMText: String = "",
    val isCompleted: Boolean = false,
)

data class ActiveExerciseUi(
    val exerciseId: String,
    val name: String,
    val modality: String,
    val side: String = "bilateral",
    val sets: List<ActiveSetUi> = listOf(ActiveSetUi(1)),
)

data class ActiveWorkoutUi(
    val clientSessionId: String,
    val serverSessionId: String? = null,
    val expectedRevision: Int = 1,
    val splitId: String? = null,
    val splitDayId: String? = null,
    val workoutDayName: String,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val sleepHoursText: String = "",
    val notes: String = "",
    val exercises: List<ActiveExerciseUi> = emptyList(),
)

data class WorkoutTrackerUiState(
    val isLoading: Boolean = true,
    val currentPlan: CurrentWorkoutPlanDto? = null,
    val exerciseCatalog: List<ExerciseSummaryDto> = emptyList(),
    val muscles: List<MuscleGroupDto> = emptyList(),
    val equipmentOptions: List<EquipmentDto> = emptyList(),
    val activeWorkout: ActiveWorkoutUi? = null,
    val showCustomCreator: Boolean = false,
    val isSavingCustom: Boolean = false,
    val customError: String? = null,
    val restRemainingSec: Int = 0,
    val history: List<WorkoutSessionDto> = emptyList(),
    val personalRecords: List<PersonalRecordDto> = emptyList(),
    val compareSelection: List<String> = emptyList(),
    val conflictState: ConflictDetailPayload? = null,
    val swapTargetIndex: Int? = null,
    val swapAlternatives: ExerciseAlternativesResponseDto? = null,
    val statusBanner: String? = null,
    val isSyncing: Boolean = false,
)

@HiltViewModel
class WorkoutTrackerViewModel @Inject constructor(
    private val repo: GymRepository,
    private val json: Json,
) : ViewModel() {

    val pendingDrafts = repo.offlineDraftsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(WorkoutTrackerUiState())
    val uiState: StateFlow<WorkoutTrackerUiState> = _uiState.asStateFlow()

    private var restTimerJob: Job? = null

    init {
        restoreInterruptedDraft()
        refreshAll()
    }

    private fun restoreInterruptedDraft() {
        viewModelScope.launch {
            if (_uiState.value.activeWorkout != null) return@launch
            val saved = repo.getLatestActiveDraft() ?: return@launch
            val (draft, rev) = saved
            if (draft.exercises.isEmpty() && draft.sessionNotes.isNullOrBlank()) return@launch
            val catalogById = repo.cachedExercisesFlow.firstOrNull().orEmpty().associateBy { it.id }
            val restored = ActiveWorkoutUi(
                clientSessionId = draft.clientSessionId,
                serverSessionId = draft.serverSessionId,
                expectedRevision = rev,
                splitId = draft.splitId,
                splitDayId = draft.splitDayId,
                workoutDayName = draft.workoutDayName,
                startedAtMillis = System.currentTimeMillis() - (draft.durationSec * 1000L),
                sleepHoursText = draft.sleepHoursPrior?.toString() ?: "",
                notes = draft.sessionNotes ?: "",
                exercises = draft.exercises.map { se ->
                    val meta = catalogById[se.exerciseId]
                    ActiveExerciseUi(
                        exerciseId = se.exerciseId,
                        name = meta?.name ?: "Exercise",
                        modality = meta?.modality ?: "weighted",
                        side = se.side,
                        sets = se.sets.map { s ->
                            ActiveSetUi(
                                setNumber = s.setNumber,
                                setType = s.setType,
                                side = s.side,
                                weightText = if (s.weightKg > 0) s.weightKg.toString() else "",
                                repsText = if (s.reps > 0) s.reps.toString() else "",
                                rirText = s.rir?.toString() ?: "",
                                restSec = s.restSec ?: 90,
                                durationSecText = s.durationSec?.toString() ?: "",
                                distanceMText = s.distanceM?.toString() ?: "",
                                isCompleted = s.isCompleted,
                            )
                        },
                    )
                },
            )
            _uiState.update {
                if (it.activeWorkout == null) {
                    it.copy(
                        activeWorkout = restored,
                        statusBanner = "Resumed local workout draft (${restored.workoutDayName}).",
                    )
                } else it
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val autoSynced = runCatching { repo.syncPendingWorkouts() }.getOrDefault(0)
            val catalog = runCatching { repo.searchExercises() }.getOrElse { repo.getCachedExercisesSnapshot() }
            val muscles = runCatching { repo.listMuscles() }.getOrDefault(emptyList())
            val equipment = runCatching { repo.listEquipment() }.getOrDefault(emptyList())

            runCatching {
                val plan = repo.getCurrentWorkoutPlan()
                val history = repo.getWorkoutHistory()
                val prs = repo.listPersonalRecords()
                Triple(plan, history, prs)
            }.onSuccess { (plan, history, prs) ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        currentPlan = plan,
                        exerciseCatalog = catalog.ifEmpty { it.exerciseCatalog },
                        muscles = muscles.ifEmpty { it.muscles },
                        equipmentOptions = equipment.ifEmpty { it.equipmentOptions },
                        history = history,
                        personalRecords = prs,
                        statusBanner = if (autoSynced > 0) "Synced $autoSynced offline workout(s) to cloud." else it.statusBanner,
                    )
                }
            }.onFailure { err ->
                val cachedPlan = repo.cachedCurrentPlanFlow.firstOrNull()?.let { ent ->
                    runCatching { json.decodeFromString<CurrentWorkoutPlanDto>(ent.planJson) }.getOrNull()
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        currentPlan = it.currentPlan ?: cachedPlan,
                        exerciseCatalog = it.exerciseCatalog.ifEmpty { catalog },
                        muscles = muscles.ifEmpty { it.muscles },
                        equipmentOptions = equipment.ifEmpty { it.equipmentOptions },
                        statusBanner = "Offline mode: ${ApiErrorParser.toUserMessage(err)}",
                    )
                }
            }
        }
    }

    fun startScheduledWorkout() {
        val plan = _uiState.value.currentPlan
        val day = plan?.todaysDay
        val catalogById = _uiState.value.exerciseCatalog.associateBy { it.id }

        val exercises = day?.exercises?.map { se ->
            val meta = catalogById[se.exerciseId]
            ActiveExerciseUi(
                exerciseId = se.exerciseId,
                name = se.exerciseName,
                modality = meta?.modality ?: "weighted",
                sets = (1..se.targetSets.coerceAtLeast(1)).map { idx -> ActiveSetUi(setNumber = idx) },
            )
        } ?: emptyList()

        val active = ActiveWorkoutUi(
            clientSessionId = UUID.randomUUID().toString(),
            splitId = plan?.activeSplit?.id,
            splitDayId = day?.id,
            workoutDayName = day?.name ?: "Quick Custom Workout",
            exercises = exercises,
        )
        _uiState.update { it.copy(activeWorkout = active, statusBanner = null) }
        persistDraft(active)
    }

    fun startEmptyWorkout() {
        val active = ActiveWorkoutUi(
            clientSessionId = UUID.randomUUID().toString(),
            workoutDayName = "Custom Workout",
            exercises = emptyList(),
        )
        _uiState.update { it.copy(activeWorkout = active, statusBanner = null) }
        persistDraft(active)
    }

    fun editPastSession(session: WorkoutSessionDto) {
        val active = ActiveWorkoutUi(
            clientSessionId = session.clientSessionId ?: session.id,
            serverSessionId = session.id,
            expectedRevision = session.revision,
            splitId = session.splitId,
            workoutDayName = session.workoutDayNameSnapshot,
            sleepHoursText = session.sleepHoursPrior?.toString() ?: "",
            notes = session.sessionNotes ?: "",
            exercises = session.exercises.map { se ->
                ActiveExerciseUi(
                    exerciseId = se.exerciseId,
                    name = se.exerciseNameSnapshot,
                    modality = se.modalitySnapshot,
                    side = se.side,
                    sets = se.sets.map { s ->
                        ActiveSetUi(
                            setNumber = s.setNumber,
                            setType = s.setType,
                            side = s.side,
                            weightText = if (s.weightKg > 0) s.weightKg.toString() else "",
                            repsText = if (s.reps > 0) s.reps.toString() else "",
                            rirText = s.rir?.toString() ?: "",
                            restSec = s.restSec ?: 90,
                            durationSecText = s.durationSec?.toString() ?: "",
                            distanceMText = s.distanceM?.toString() ?: "",
                            isCompleted = s.isCompleted,
                        )
                    },
                )
            },
        )
        _uiState.update { it.copy(activeWorkout = active, statusBanner = "Editing session rev ${session.revision}") }
    }

    fun openCustomCreator() {
        _uiState.update { it.copy(showCustomCreator = true, customError = null) }
    }

    fun closeCustomCreator() {
        _uiState.update { it.copy(showCustomCreator = false, customError = null) }
    }

    fun createCustomExerciseAndAddToActive(payload: CustomExerciseCreateDto) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingCustom = true, customError = null) }
            runCatching { repo.createCustomExercise(payload) }
                .onSuccess { created ->
                    val updatedCatalog = runCatching { repo.searchExercises() }
                        .getOrDefault(_uiState.value.exerciseCatalog)
                    val summary = ExerciseSummaryDto(
                        id = created.id,
                        slug = created.slug,
                        name = created.name,
                        category = created.category,
                        modality = created.modality,
                        difficulty = created.difficulty,
                        locationSupport = created.locationSupport,
                        equipmentSlug = created.equipmentSlug,
                        equipmentName = created.equipmentName,
                        primaryMuscles = created.muscleTargets.filter { it.role == "primary" }.map { it.muscleGroupName }.distinct(),
                        secondaryMuscles = created.muscleTargets.filter { it.role == "secondary" }.map { it.muscleGroupName }.distinct(),
                        thumbnailUrl = created.media.firstOrNull()?.url,
                        suggestedSets = created.suggestedSets,
                        suggestedReps = created.suggestedReps,
                        isCustom = true,
                    )
                    _uiState.update {
                        it.copy(
                            exerciseCatalog = updatedCatalog.ifEmpty { it.exerciseCatalog },
                            isSavingCustom = false,
                            showCustomCreator = false,
                            customError = null,
                        )
                    }
                    addExerciseToActive(summary)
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

    fun addExerciseToActive(exercise: ExerciseSummaryDto) {
        val cur = _uiState.value.activeWorkout ?: return
        val updated = cur.copy(
            exercises = cur.exercises + ActiveExerciseUi(
                exerciseId = exercise.id,
                name = exercise.name,
                modality = exercise.modality,
                sets = listOf(ActiveSetUi(1), ActiveSetUi(2), ActiveSetUi(3)),
            )
        )
        _uiState.update { it.copy(activeWorkout = updated) }
        persistDraft(updated)
    }

    fun removeExerciseFromActive(index: Int) {
        val cur = _uiState.value.activeWorkout ?: return
        val updated = cur.copy(exercises = cur.exercises.filterIndexed { i, _ -> i != index })
        _uiState.update { it.copy(activeWorkout = updated) }
        persistDraft(updated)
    }

    fun openSwapAlternatives(exIndex: Int) {
        val cur = _uiState.value.activeWorkout ?: return
        val target = cur.exercises.getOrNull(exIndex) ?: return
        _uiState.update { it.copy(swapTargetIndex = exIndex, swapAlternatives = null) }
        viewModelScope.launch {
            runCatching { repo.getExerciseAlternatives(target.exerciseId, useMyEquipment = true) }
                .onSuccess { resp -> _uiState.update { it.copy(swapAlternatives = resp) } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = ApiErrorParser.toUserMessage(err, "Unable to load alternatives")) } }
        }
    }

    fun closeSwapAlternatives() {
        _uiState.update { it.copy(swapTargetIndex = null, swapAlternatives = null) }
    }

    fun applySwapAlternative(alt: ExerciseAlternativeDto) {
        val idx = _uiState.value.swapTargetIndex ?: return
        val cur = _uiState.value.activeWorkout ?: return
        val catalogMatch = _uiState.value.exerciseCatalog.firstOrNull { it.id == alt.exerciseId }
        val updatedEx = cur.exercises.mapIndexed { i, ex ->
            if (i != idx) ex
            else ex.copy(
                exerciseId = alt.exerciseId,
                name = alt.name,
                modality = catalogMatch?.modality ?: "weighted",
            )
        }
        val updated = cur.copy(exercises = updatedEx)
        _uiState.update {
            it.copy(
                activeWorkout = updated,
                swapTargetIndex = null,
                swapAlternatives = null,
                statusBanner = "Swapped to ${alt.name}",
            )
        }
        persistDraft(updated)
    }

    fun addSet(exIndex: Int) {
        val cur = _uiState.value.activeWorkout ?: return
        val updatedEx = cur.exercises.mapIndexed { i, ex ->
            if (i != exIndex) ex
            else {
                val prev = ex.sets.lastOrNull()
                ex.copy(
                    sets = ex.sets + ActiveSetUi(
                        setNumber = ex.sets.size + 1,
                        weightText = prev?.weightText ?: "",
                        repsText = prev?.repsText ?: "",
                        rirText = prev?.rirText ?: "2",
                    )
                )
            }
        }
        val updated = cur.copy(exercises = updatedEx)
        _uiState.update { it.copy(activeWorkout = updated) }
        persistDraft(updated)
    }

    fun updateSet(exIndex: Int, setIndex: Int, transform: (ActiveSetUi) -> ActiveSetUi) {
        val cur = _uiState.value.activeWorkout ?: return
        var startedRestSec: Int? = null
        val updatedEx = cur.exercises.mapIndexed { ei, ex ->
            if (ei != exIndex) ex
            else ex.copy(
                sets = ex.sets.mapIndexed { si, s ->
                    if (si != setIndex) s
                    else {
                        val next = transform(s)
                        if (!s.isCompleted && next.isCompleted && next.restSec > 0) {
                            startedRestSec = next.restSec
                        }
                        next
                    }
                }
            )
        }
        val updated = cur.copy(exercises = updatedEx)
        _uiState.update { it.copy(activeWorkout = updated) }
        persistDraft(updated)
        startedRestSec?.let { startRestTimer(it) }
    }

    fun updateActiveNotes(notes: String) {
        val cur = _uiState.value.activeWorkout ?: return
        val updated = cur.copy(notes = notes)
        _uiState.update { it.copy(activeWorkout = updated) }
        persistDraft(updated)
    }

    fun updateActiveSleep(sleepText: String) {
        val cur = _uiState.value.activeWorkout ?: return
        val updated = cur.copy(sleepHoursText = sleepText)
        _uiState.update { it.copy(activeWorkout = updated) }
        persistDraft(updated)
    }

    private fun startRestTimer(seconds: Int) {
        restTimerJob?.cancel()
        restTimerJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining >= 0) {
                _uiState.update { it.copy(restRemainingSec = remaining) }
                if (remaining == 0) break
                delay(1_000)
                remaining--
            }
        }
    }

    fun completeActiveWorkout(forceOverwrite: Boolean = false) {
        val active = _uiState.value.activeWorkout ?: return
        val payload = toDraftPayload(active)
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusBanner = null) }
            val result = if (active.serverSessionId != null) {
                repo.updateCompletedWorkout(
                    sessionId = active.serverSessionId,
                    expectedRevision = active.expectedRevision,
                    forceOverwrite = forceOverwrite,
                    payload = WorkoutSessionUpdateDto(
                        expectedRevision = active.expectedRevision,
                        forceOverwrite = forceOverwrite,
                        workoutDayName = payload.workoutDayName,
                        durationSec = payload.durationSec,
                        sleepHoursPrior = payload.sleepHoursPrior,
                        sessionNotes = payload.sessionNotes,
                        exercises = payload.exercises,
                    ),
                )
            } else {
                repo.syncAndCompleteWorkout(payload, active.expectedRevision)
            }

            when (result) {
                is WorkoutSyncResult.Synced -> {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            activeWorkout = null,
                            conflictState = null,
                            statusBanner = "Saved! Volume: ${result.session.totalVolumeKg.toInt()} kg • PRs: ${result.session.newPersonalRecords.size}",
                        )
                    }
                    refreshAll()
                }
                is WorkoutSyncResult.Conflict -> {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            conflictState = result.detail,
                            statusBanner = "Sync conflict detected (server rev ${result.detail.serverRevision}).",
                        )
                    }
                }
                is WorkoutSyncResult.QueuedOffline -> {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            activeWorkout = null,
                            statusBanner = result.message,
                        )
                    }
                }
            }
        }
    }

    fun retryPendingDraft(payloadJson: String, expectedRevision: Int) {
        val draft = runCatching { json.decodeFromString<LocalWorkoutDraftPayload>(payloadJson) }.getOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            when (val res = repo.syncAndCompleteWorkout(draft, expectedRevision)) {
                is WorkoutSyncResult.Synced -> {
                    _uiState.update { it.copy(isSyncing = false, statusBanner = "Offline workout synced!") }
                    refreshAll()
                }
                is WorkoutSyncResult.Conflict -> {
                    _uiState.update { it.copy(isSyncing = false, conflictState = res.detail) }
                }
                is WorkoutSyncResult.QueuedOffline -> {
                    _uiState.update { it.copy(isSyncing = false, statusBanner = res.message) }
                }
            }
        }
    }

    fun resolveConflictKeepServer() {
        val active = _uiState.value.activeWorkout
        viewModelScope.launch {
            if (active != null) repo.resolveDiscardConflict(active.clientSessionId)
            _uiState.update {
                it.copy(
                    conflictState = null,
                    activeWorkout = null,
                    statusBanner = "Kept server version of workout session.",
                )
            }
            refreshAll()
        }
    }

    fun resolveConflictForceOverwrite() {
        val conflict = _uiState.value.conflictState ?: return
        val active = _uiState.value.activeWorkout
        if (active != null) {
            _uiState.update {
                it.copy(
                    activeWorkout = active.copy(
                        serverSessionId = conflict.serverSession.id,
                        expectedRevision = conflict.serverRevision,
                    )
                )
            }
            completeActiveWorkout(forceOverwrite = true)
        }
    }

    fun toggleCompareSession(sessionId: String) {
        _uiState.update { st ->
            val current = st.compareSelection
            val next = when {
                sessionId in current -> current - sessionId
                current.size < 2 -> current + sessionId
                else -> listOf(current.last(), sessionId)
            }
            st.copy(compareSelection = next)
        }
    }

    fun computeLiveVolumeKg(active: ActiveWorkoutUi): Double {
        return active.exercises.sumOf { ex ->
            ex.sets.filter { it.isCompleted && it.setType != "warmup" }.sumOf { s ->
                val w = s.weightText.toDoubleOrNull() ?: 0.0
                val r = s.repsText.toIntOrNull() ?: 0
                w * r
            }
        }
    }

    fun discardActiveWorkout() {
        val active = _uiState.value.activeWorkout ?: return
        restTimerJob?.cancel()
        viewModelScope.launch {
            repo.resolveDiscardConflict(active.clientSessionId)
            _uiState.update {
                it.copy(
                    activeWorkout = null,
                    restRemainingSec = 0,
                    statusBanner = "Discarded active workout draft.",
                )
            }
        }
    }

    private fun persistDraft(active: ActiveWorkoutUi) {
        viewModelScope.launch {
            repo.saveLocalWorkoutDraft(toDraftPayload(active), active.expectedRevision, "DRAFT")
        }
    }

    private fun toDraftPayload(active: ActiveWorkoutUi): LocalWorkoutDraftPayload {
        val durationSec = ((System.currentTimeMillis() - active.startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
        return LocalWorkoutDraftPayload(
            clientSessionId = active.clientSessionId,
            serverSessionId = active.serverSessionId,
            splitId = active.splitId,
            splitDayId = active.splitDayId,
            workoutDayName = active.workoutDayName,
            durationSec = durationSec,
            sleepHoursPrior = active.sleepHoursText.toDoubleOrNull(),
            sessionNotes = active.notes.takeIf { it.isNotBlank() },
            exercises = active.exercises.mapIndexed { idx, ex ->
                SessionExerciseInputDto(
                    exerciseId = ex.exerciseId,
                    orderIndex = idx,
                    side = ex.side,
                    sets = ex.sets.map { s ->
                        WorkoutSetInputDto(
                            setNumber = s.setNumber,
                            setType = s.setType,
                            side = s.side,
                            weightKg = s.weightText.toDoubleOrNull() ?: 0.0,
                            reps = s.repsText.toIntOrNull() ?: 0,
                            durationSec = s.durationSecText.toIntOrNull(),
                            distanceM = s.distanceMText.toDoubleOrNull(),
                            rir = s.rirText.toDoubleOrNull(),
                            restSec = s.restSec,
                            isCompleted = s.isCompleted,
                        )
                    },
                )
            },
        )
    }
}
