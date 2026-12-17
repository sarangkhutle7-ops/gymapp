package com.gymapp.feature.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexAnimatedEntrance
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexIconBadgeButton
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexProgressBar
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexSecondaryButton
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.WorkoutSessionDto
import com.gymapp.feature.exercises.CustomExerciseSheet
import com.gymapp.feature.exercises.SearchableExercisePickerDialog
import kotlinx.coroutines.delay

@Composable
fun WorkoutTrackerScreen(viewModel: WorkoutTrackerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingDrafts by viewModel.pendingDrafts.collectAsStateWithLifecycle()
    var showExercisePicker by remember { mutableStateOf(false) }
    val c = ApexTheme.colors
    val sp = ApexTheme.spacing

    val active = state.activeWorkout
    if (active != null) {
        ActiveWorkoutView(
            active = active,
            liveVolumeKg = viewModel.computeLiveVolumeKg(active),
            restRemainingSec = state.restRemainingSec,
            isSyncing = state.isSyncing,
            onAddExercise = { showExercisePicker = true },
            onRemoveExercise = viewModel::removeExerciseFromActive,
            onSwapExercise = viewModel::openSwapAlternatives,
            onAddSet = viewModel::addSet,
            onUpdateSet = viewModel::updateSet,
            onUpdateNotes = viewModel::updateActiveNotes,
            onUpdateSleep = viewModel::updateActiveSleep,
            onComplete = { viewModel.completeActiveWorkout(false) },
            onDiscard = viewModel::discardActiveWorkout,
        )
    } else if (state.isLoading && state.history.isEmpty() && state.currentPlan == null) {
        ApexLoadingView(message = "Loading workout tracker...")
        return
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = sp.lg),
            verticalArrangement = Arrangement.spacedBy(sp.md),
        ) {
            item {
                ApexSectionHeader(
                    title = "Workout Tracker & History",
                    subtitle = "Offline-first session logging with automatic cloud sync",
                    trailing = {
                        ApexIconBadgeButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "Refresh workouts",
                            onClick = viewModel::refreshAll,
                            tone = ApexTone.NEUTRAL,
                            isSpinning = state.isLoading,
                        )
                    },
                )
            }

            if (state.statusBanner != null) {
                item {
                    ApexCard(tone = ApexTone.PURPLE) {
                        Text(
                            text = state.statusBanner!!,
                            color = c.aiPurple,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            val queued = pendingDrafts.filter { it.syncState != "DRAFT" }
            if (queued.isNotEmpty()) {
                items(queued, key = { it.clientSessionId }) { draft ->
                    ApexCard(tone = ApexTone.AMBER) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pending Offline Sync (${draft.syncState})", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                Text("Revision ${draft.expectedRevision}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                            ApexSecondaryButton(
                                text = "Retry Sync",
                                onClick = { viewModel.retryPendingDraft(draft.payloadJson, draft.expectedRevision) },
                                tone = ApexTone.AMBER,
                            )
                        }
                    }
                }
            }

            item {
                ApexAnimatedEntrance(delayMillis = 0) {
                    ApexCard(tone = ApexTone.GREEN) {
                        val todayName = state.currentPlan?.todaysDay?.name
                        ApexStatusPill(
                            text = if (todayName != null) "SCHEDULED WORKOUT" else "OPEN SESSION",
                            tone = ApexTone.GREEN,
                        )
                        Text(
                            text = todayName ?: "Ready to Train",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                        )
                        if (state.currentPlan?.todaysDay?.exercises?.isNotEmpty() == true) {
                            val scheduled = state.currentPlan!!.todaysDay!!.exercises
                            Text(
                                text = "Planned (${scheduled.size}): ${scheduled.joinToString(", ") { it.exerciseName }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            ApexPrimaryButton(
                                text = if (todayName != null) "Start Plan" else "Start Session",
                                onClick = viewModel::startScheduledWorkout,
                                tone = ApexTone.GREEN,
                                icon = Icons.Default.PlayArrow,
                                modifier = Modifier.weight(1f),
                            )
                            ApexSecondaryButton(
                                text = "Empty Workout",
                                onClick = viewModel::startEmptyWorkout,
                                tone = ApexTone.NEUTRAL,
                                icon = Icons.Default.Add,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (state.compareSelection.size == 2) {
                val a = state.history.firstOrNull { it.id == state.compareSelection[0] }
                val b = state.history.firstOrNull { it.id == state.compareSelection[1] }
                if (a != null && b != null) {
                    item {
                        SessionComparisonCard(sessionA = a, sessionB = b)
                    }
                }
            }

            item {
                Text(
                    "Completed Sessions (${state.history.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
            }

            if (state.history.isEmpty()) {
                item {
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Text(
                            "No completed workouts recorded yet. Start your scheduled plan or an empty session above.",
                            color = c.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                items(state.history, key = { it.id }) { session ->
                    WorkoutHistoryCard(
                        session = session,
                        isSelectedForCompare = session.id in state.compareSelection,
                        onToggleCompare = { viewModel.toggleCompareSession(session.id) },
                        onEdit = { viewModel.editPastSession(session) },
                    )
                }
            }

            if (state.personalRecords.isNotEmpty()) {
                item {
                    ApexCard(tone = ApexTone.GREEN) {
                        ApexStatusPill(text = "RECENT PERSONAL RECORDS", tone = ApexTone.GREEN)
                        state.personalRecords.take(8).forEach { pr ->
                            Text(
                                "• ${pr.exerciseName}: ${pr.recordType.replace("_", " ")} = ${pr.value}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.progressGreen,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(sp.lg)) }
        }
    }

    if (showExercisePicker) {
        SearchableExercisePickerDialog(
            title = "Add Exercise to Workout",
            exercises = state.exerciseCatalog,
            muscles = state.muscles,
            multiSelect = false,
            isLoadingCatalog = state.isLoading,
            onToggleExercise = { ex ->
                viewModel.addExerciseToActive(ex)
                showExercisePicker = false
            },
            onRequestCreateCustom = {
                showExercisePicker = false
                viewModel.openCustomCreator()
            },
            onDismiss = { showExercisePicker = false },
        )
    }

    if (state.showCustomCreator) {
        CustomExerciseSheet(
            muscles = state.muscles,
            equipmentOptions = state.equipmentOptions,
            isSaving = state.isSavingCustom,
            errorMessage = state.customError,
            onSave = viewModel::createCustomExerciseAndAddToActive,
            onDismiss = viewModel::closeCustomCreator,
        )
    }

    val conflict = state.conflictState
    if (conflict != null) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = c.surface,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
            title = { Text("Workout Sync Conflict") },
            text = {
                Text(
                    "${conflict.message}\n" +
                        "Server Revision: ${conflict.serverRevision} (Volume ${conflict.serverSession.totalVolumeKg.toInt()} kg)\n" +
                        "Your Local Revision: ${conflict.clientRevision}\n\n" +
                        "Choose which version to keep:"
                )
            },
            confirmButton = {
                ApexPrimaryButton(
                    text = "Overwrite Local",
                    onClick = viewModel::resolveConflictForceOverwrite,
                    tone = ApexTone.PURPLE,
                )
            },
            dismissButton = {
                ApexSecondaryButton(
                    text = "Keep Server",
                    onClick = viewModel::resolveConflictKeepServer,
                )
            },
        )
    }

    val swapAlts = state.swapAlternatives
    if (state.swapTargetIndex != null && swapAlts != null) {
        AlertDialog(
            onDismissRequest = viewModel::closeSwapAlternatives,
            containerColor = c.surface,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
            title = { Text("Swap ${swapAlts.originalExerciseName}") },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(swapAlts.disclaimer, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    if (swapAlts.alternatives.isEmpty()) {
                        item { Text("No equipment-compatible alternatives found.", color = c.textPrimary) }
                    } else {
                        items(swapAlts.alternatives, key = { it.exerciseId }) { alt ->
                            ApexCard(tone = ApexTone.PURPLE) {
                                Text(
                                    "${alt.name} (${alt.equipmentName ?: "Bodyweight"})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.textPrimary,
                                )
                                Text(alt.whySuitable, style = MaterialTheme.typography.bodySmall, color = c.progressGreen)
                                Text(
                                    "Diff: ${alt.biomechanicalDifferences}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                ApexSecondaryButton(
                                    text = "Use Replacement",
                                    onClick = { viewModel.applySwapAlternative(alt) },
                                    tone = ApexTone.PURPLE,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::closeSwapAlternatives) { Text("Close") }
            },
        )
    }
}

@Composable
private fun ActiveWorkoutView(
    active: ActiveWorkoutUi,
    liveVolumeKg: Double,
    restRemainingSec: Int,
    isSyncing: Boolean,
    onAddExercise: () -> Unit,
    onRemoveExercise: (Int) -> Unit,
    onSwapExercise: (Int) -> Unit,
    onAddSet: (Int) -> Unit,
    onUpdateSet: (Int, Int, (ActiveSetUi) -> ActiveSetUi) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onUpdateSleep: (String) -> Unit,
    onComplete: () -> Unit,
    onDiscard: () -> Unit,
) {
    val c = ApexTheme.colors
    var elapsedSec by remember(active.clientSessionId, active.startedAtMillis) {
        mutableLongStateOf(((System.currentTimeMillis() - active.startedAtMillis) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(active.clientSessionId, active.startedAtMillis) {
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - active.startedAtMillis) / 1000L).coerceAtLeast(0L)
            delay(1_000)
        }
    }
    val elapsedFormatted = remember(elapsedSec) {
        val m = elapsedSec / 60L
        val s = elapsedSec % 60L
        "%02d:%02d".format(m, s)
    }
    val completedSetsCount = remember(active.exercises) {
        active.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ApexCard(tone = ApexTone.RED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ApexStatusPill(text = "LIVE • $elapsedFormatted", tone = ApexTone.RED, icon = Icons.Default.Timer)
                    IconButton(onClick = onDiscard) {
                        Icon(Icons.Default.Close, contentDescription = "Discard workout draft", tint = c.textSecondary)
                    }
                }
                Text(active.workoutDayName, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedContent(targetState = liveVolumeKg.toInt(), label = "volCounter") { vol ->
                        Text(
                            "Volume: $vol kg • $completedSetsCount sets completed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.progressGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = restRemainingSec > 0,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text(
                            text = "Rest Countdown: ${restRemainingSec}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.intensityRed,
                        )
                        ApexProgressBar(
                            progress = (restRemainingSec / 90f).coerceIn(0f, 1f),
                            tone = ApexTone.RED,
                        )
                    }
                }
            }
        }

        items(active.exercises.size) { exIdx ->
            val ex = active.exercises[exIdx]
            ApexCard(tone = ApexTone.NEUTRAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ex.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Text(ex.modality.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    ApexSecondaryButton(
                        text = "Swap",
                        onClick = { onSwapExercise(exIdx) },
                        tone = ApexTone.PURPLE,
                        icon = Icons.Default.SwapHoriz,
                    )
                    IconButton(onClick = { onRemoveExercise(exIdx) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove exercise", tint = c.intensityRed)
                    }
                }

                ex.sets.forEachIndexed { setIdx, s ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = s.setType == "warmup",
                            onClick = {
                                onUpdateSet(exIdx, setIdx) {
                                    it.copy(setType = if (it.setType == "warmup") "working" else "warmup")
                                }
                            },
                            label = { Text(if (s.setType == "warmup") "W" else "${s.setNumber}") },
                        )
                        OutlinedTextField(
                            value = s.weightText,
                            onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(weightText = v) } },
                            label = { Text(if (ex.modality == "assisted") "Assist" else "kg") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(ApexRadius.Chip),
                            modifier = Modifier.weight(1f),
                        )
                        if (ex.modality == "timed") {
                            OutlinedTextField(
                                value = s.durationSecText,
                                onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(durationSecText = v) } },
                                label = { Text("sec") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(ApexRadius.Chip),
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            OutlinedTextField(
                                value = s.repsText,
                                onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(repsText = v) } },
                                label = { Text("Reps") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(ApexRadius.Chip),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = s.rirText,
                            onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(rirText = v) } },
                            label = { Text("RIR") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(ApexRadius.Chip),
                            modifier = Modifier.weight(0.75f),
                        )
                        Checkbox(
                            checked = s.isCompleted,
                            onCheckedChange = { chk -> onUpdateSet(exIdx, setIdx) { it.copy(isCompleted = chk) } },
                        )
                    }
                }

                ApexSecondaryButton(
                    text = "Add Set",
                    onClick = { onAddSet(exIdx) },
                    icon = Icons.Default.Add,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            ApexSecondaryButton(
                text = "Add Exercise from Library",
                onClick = onAddExercise,
                tone = ApexTone.PURPLE,
                icon = Icons.Default.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = active.sleepHoursText,
                    onValueChange = onUpdateSleep,
                    label = { Text("Sleep hrs (opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(ApexRadius.Input),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = active.notes,
                    onValueChange = onUpdateNotes,
                    label = { Text("Session notes") },
                    shape = RoundedCornerShape(ApexRadius.Input),
                    modifier = Modifier.weight(2f),
                )
            }
        }

        item {
            ApexPrimaryButton(
                text = if (isSyncing) "Syncing..." else "Complete & Save Workout",
                onClick = onComplete,
                tone = ApexTone.GREEN,
                icon = Icons.Default.CheckCircle,
                enabled = !isSyncing,
                isLoading = isSyncing,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun WorkoutHistoryCard(
    session: WorkoutSessionDto,
    isSelectedForCompare: Boolean,
    onToggleCompare: () -> Unit,
    onEdit: () -> Unit,
) {
    val c = ApexTheme.colors
    ApexCard(tone = if (isSelectedForCompare) ApexTone.PURPLE else ApexTone.NEUTRAL) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(session.workoutDayNameSnapshot, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            ApexStatusPill(text = session.startedAt.take(10), tone = ApexTone.GREEN)
        }
        Text(
            "Volume: ${session.totalVolumeKg.toInt()} kg • Sets: ${session.totalCompletedSets} • Reps: ${session.totalReps} • ${session.durationSec / 60}m",
            style = MaterialTheme.typography.bodyMedium,
            color = c.aiPurple,
        )
        if (session.muscleContributions.isNotEmpty()) {
            Text(
                "Activated: ${session.muscleContributions.keys.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = c.intensityRed,
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = isSelectedForCompare,
                onClick = onToggleCompare,
                label = { Text(if (isSelectedForCompare) "Comparing" else "Compare") },
            )
            ApexSecondaryButton(
                text = "View / Edit",
                onClick = onEdit,
                icon = Icons.Default.Edit,
            )
        }
    }
}

@Composable
private fun SessionComparisonCard(sessionA: WorkoutSessionDto, sessionB: WorkoutSessionDto) {
    val c = ApexTheme.colors
    val volDelta = (sessionB.totalVolumeKg - sessionA.totalVolumeKg).toInt()
    val setDelta = sessionB.totalCompletedSets - sessionA.totalCompletedSets
    ApexCard(tone = ApexTone.PURPLE) {
        ApexStatusPill(text = "SESSION COMPARISON", tone = ApexTone.PURPLE, icon = Icons.Default.CompareArrows)
        HorizontalDivider(color = c.borderSubtle)
        Text(
            "${sessionA.workoutDayNameSnapshot} (${sessionA.startedAt.take(10)}) vs ${sessionB.workoutDayNameSnapshot} (${sessionB.startedAt.take(10)})",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textPrimary,
        )
        Text(
            "Volume delta: ${if (volDelta >= 0) "+" else ""}$volDelta kg • Completed sets delta: ${if (setDelta >= 0) "+" else ""}$setDelta",
            style = MaterialTheme.typography.titleSmall,
            color = if (volDelta >= 0) c.progressGreen else c.intensityRed,
        )
    }
}
