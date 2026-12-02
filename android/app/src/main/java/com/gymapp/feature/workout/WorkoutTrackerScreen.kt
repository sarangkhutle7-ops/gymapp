package com.gymapp.feature.workout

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.WorkoutSessionDto

@Composable
fun WorkoutTrackerScreen(viewModel: WorkoutTrackerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingDrafts by viewModel.pendingDrafts.collectAsStateWithLifecycle()
    var showExercisePicker by remember { mutableStateOf(false) }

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
        )
    } else {
        val c = ApexTheme.colors
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ApexSectionHeader(
                    title = "Workout Tracker & History",
                    subtitle = "Offline-first session logging with idempotent sync",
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
                                Text("Pending Offline Sync (${draft.syncState})", style = MaterialTheme.typography.titleMedium)
                                Text("Rev ${draft.expectedRevision}", style = MaterialTheme.typography.bodyMedium)
                            }
                            Button(onClick = { viewModel.retryPendingDraft(draft.payloadJson, draft.expectedRevision) }) {
                                Text("Retry Sync")
                            }
                        }
                    }
                }
            }

            item {
                ApexCard(tone = ApexTone.GREEN) {
                    val todayName = state.currentPlan?.todaysDay?.name
                    ApexStatusPill(
                        text = if (todayName != null) "SCHEDULED WORKOUT" else "OPEN SESSION",
                        tone = ApexTone.GREEN,
                    )
                    Text(
                        text = todayName ?: "Ready to Train",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = viewModel::startScheduledWorkout,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.progressGreen, contentColor = Color.White),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Text(if (todayName != null) "Start Plan" else "Start Session", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = viewModel::startEmptyWorkout,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Empty Workout")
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
                Text("Completed Sessions (${state.history.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (state.history.isEmpty()) {
                item {
                    Text(
                        "No completed workouts recorded yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                    Text("Recent Personal Records", style = MaterialTheme.typography.titleMedium)
                }
                items(state.personalRecords.take(8), key = { it.id }) { pr ->
                    Text(
                        "• ${pr.exerciseName}: ${pr.recordType} = ${pr.value}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showExercisePicker) {
        AlertDialog(
            onDismissRequest = { showExercisePicker = false },
            title = { Text("Add Exercise") },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(state.exerciseCatalog, key = { it.id }) { ex ->
                        TextButton(
                            onClick = {
                                viewModel.addExerciseToActive(ex)
                                showExercisePicker = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${ex.name} (${ex.modality})", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExercisePicker = false }) { Text("Close") }
            },
        )
    }

    val conflict = state.conflictState
    if (conflict != null) {
        AlertDialog(
            onDismissRequest = {},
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
                Button(onClick = viewModel::resolveConflictForceOverwrite) {
                    Text("Overwrite with Local")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = viewModel::resolveConflictKeepServer) {
                    Text("Keep Server Version")
                }
            },
        )
    }

    val swapAlts = state.swapAlternatives
    if (state.swapTargetIndex != null && swapAlts != null) {
        AlertDialog(
            onDismissRequest = viewModel::closeSwapAlternatives,
            title = { Text("Swap ${swapAlts.originalExerciseName}") },
            text = {
                LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(swapAlts.disclaimer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (swapAlts.alternatives.isEmpty()) {
                        item { Text("No equipment-compatible alternatives found.") }
                    } else {
                        items(swapAlts.alternatives, key = { it.exerciseId }) { alt ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${alt.name} (${alt.equipmentName ?: "Bodyweight"})", style = MaterialTheme.typography.titleMedium)
                                    Text(alt.whySuitable, style = MaterialTheme.typography.bodyMedium)
                                    Text("Diff: ${alt.biomechanicalDifferences}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Button(onClick = { viewModel.applySwapAlternative(alt) }) {
                                        Text("Replace")
                                    }
                                }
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
) {
    val c = ApexTheme.colors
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
                    ApexStatusPill(text = "LIVE SESSION", tone = ApexTone.RED)
                    Text(
                        text = "Rest Timer: ${restRemainingSec}s",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (restRemainingSec > 0) c.intensityRed else c.textSecondary,
                    )
                }
                Text(active.workoutDayName, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Working External Volume: ${liveVolumeKg.toInt()} kg",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.progressGreen,
                )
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
                            Text(ex.name, style = MaterialTheme.typography.titleMedium)
                            Text(ex.modality, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { onSwapExercise(exIdx) }) {
                            Text("Swap")
                        }
                        IconButton(onClick = { onRemoveExercise(exIdx) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove exercise")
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
                                modifier = Modifier.weight(1f),
                            )
                            if (ex.modality == "timed") {
                                OutlinedTextField(
                                    value = s.durationSecText,
                                    onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(durationSecText = v) } },
                                    label = { Text("sec") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                OutlinedTextField(
                                    value = s.repsText,
                                    onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(repsText = v) } },
                                    label = { Text("Reps") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            OutlinedTextField(
                                value = s.rirText,
                                onValueChange = { v -> onUpdateSet(exIdx, setIdx) { it.copy(rirText = v) } },
                                label = { Text("RIR") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.75f),
                            )
                            Checkbox(
                                checked = s.isCompleted,
                                onCheckedChange = { chk -> onUpdateSet(exIdx, setIdx) { it.copy(isCompleted = chk) } },
                            )
                        }
                    }

                    OutlinedButton(onClick = { onAddSet(exIdx) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("Add Set")
                    }
            }
        }

        item {
            OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Add Exercise")
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = active.sleepHoursText,
                    onValueChange = onUpdateSleep,
                    label = { Text("Sleep hrs (opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = active.notes,
                    onValueChange = onUpdateNotes,
                    label = { Text("Session notes") },
                    modifier = Modifier.weight(2f),
                )
            }
        }

        item {
            Button(
                onClick = onComplete,
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.progressGreen, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Text(if (isSyncing) "Syncing..." else "Complete & Save Workout", fontWeight = FontWeight.SemiBold)
            }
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
            Text(session.workoutDayNameSnapshot, style = MaterialTheme.typography.titleMedium)
            ApexStatusPill(text = session.startedAt.take(10), tone = ApexTone.GREEN)
        }
        Text(
            "Volume: ${session.totalVolumeKg.toInt()} kg • Sets: ${session.totalCompletedSets} • Reps: ${session.totalReps} • ${(session.durationSec / 60)}m",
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
        ) {
            FilterChip(
                selected = isSelectedForCompare,
                onClick = onToggleCompare,
                label = { Text(if (isSelectedForCompare) "Comparing" else "Compare") },
            )
            OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(12.dp)) {
                Text("View / Edit")
            }
        }
    }
}

@Composable
private fun SessionComparisonCard(sessionA: WorkoutSessionDto, sessionB: WorkoutSessionDto) {
    val volDelta = (sessionB.totalVolumeKg - sessionA.totalVolumeKg).toInt()
    val setDelta = sessionB.totalCompletedSets - sessionA.totalCompletedSets
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Session Comparison", style = MaterialTheme.typography.titleMedium)
            HorizontalDivider()
            Text("${sessionA.workoutDayNameSnapshot} (${sessionA.startedAt.take(10)}) vs ${sessionB.workoutDayNameSnapshot} (${sessionB.startedAt.take(10)})")
            Text("Volume delta: ${if (volDelta >= 0) "+" else ""}$volDelta kg • Completed sets delta: ${if (setDelta >= 0) "+" else ""}$setDelta")
        }
    }
}
