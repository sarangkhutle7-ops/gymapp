package com.gymapp.feature.splits

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.WorkoutSplitDto
import com.gymapp.feature.exercises.ExerciseLibraryScreen
import com.gymapp.feature.exercises.ExerciseViewModel
import com.gymapp.feature.workout.WorkoutTrackerScreen
import com.gymapp.feature.workout.WorkoutTrackerViewModel

@Composable
fun WorkoutHubScreen(
    trackerViewModel: WorkoutTrackerViewModel = hiltViewModel(),
    splitViewModel: SplitPlannerViewModel = hiltViewModel(),
    exerciseViewModel: ExerciseViewModel = hiltViewModel(),
) {
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            listOf("Track & History", "Splits & Plan", "Library").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedSegment == idx,
                    onClick = { selectedSegment = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                ) {
                    Text(label)
                }
            }
        }

        when (selectedSegment) {
            0 -> WorkoutTrackerScreen(trackerViewModel)
            1 -> SplitPlannerContent(splitViewModel)
            else -> ExerciseLibraryScreen(exerciseViewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitPlannerContent(viewModel: SplitPlannerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors

    if (state.isLoading && state.allSplits.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ApexSectionHeader(
                title = "Workout Split Planner",
                subtitle = "Structured split scheduling & overlap guardrails",
                trailing = {
                    Button(
                        onClick = viewModel::openNewBuilder,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.aiPurple, contentColor = androidx.compose.ui.graphics.Color.White),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("Custom", maxLines = 1, softWrap = false)
                    }
                },
            )
        }

        if (state.errorMessage != null) {
            item {
                ApexCard(tone = ApexTone.RED) {
                    Text(state.errorMessage!!, color = c.intensityRed)
                }
            }
        }

        // Active split card + validation warnings
        val active = state.currentPlan?.activeSplit
        item {
            val activeTone = if (active?.validation?.hasWarnings == true) ApexTone.AMBER else ApexTone.GREEN
            ApexCard(tone = activeTone) {
                ApexStatusPill(
                    text = if (active == null) "NO ACTIVE PLAN" else "ACTIVE SPLIT",
                    tone = activeTone,
                )
                if (active == null) {
                    Text(state.currentPlan?.note ?: "No active split selected.")
                } else {
                    Text("${active.name} (${active.daysPerWeek} days/wk)", style = MaterialTheme.typography.titleLarge)
                    state.currentPlan?.todaysDay?.let { day ->
                        Text("Next Session: ${day.name}", color = c.progressGreen, style = MaterialTheme.typography.titleMedium)
                    }
                    if (active.validation.hasWarnings) {
                        Spacer(Modifier.height(4.dp))
                        active.validation.warnings.forEach { w ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = c.warningAmber)
                                Text(w.message, style = MaterialTheme.typography.bodyMedium, color = c.warningAmber)
                            }
                        }
                    } else {
                        Text("Recovery spacing check: No consecutive overlap warnings.", color = c.progressGreen)
                    }
                }
            }
        }

        items(state.allSplits, key = { it.id }) { split ->
            SplitCard(
                split = split,
                isBusy = state.isSaving,
                onActivate = { viewModel.activateSplit(split.id) },
                onCustomize = { viewModel.openEditBuilder(split) },
                onDelete = { viewModel.deleteCustomSplit(split.id) },
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    val draft = state.builderDraft
    if (draft != null) {
        ModalBottomSheet(onDismissRequest = viewModel::closeBuilder) {
            CustomSplitBuilderSheet(
                draft = draft,
                muscles = state.muscles,
                exercises = state.exercises,
                isSaving = state.isSaving,
                onNameChange = viewModel::updateDraftName,
                onAddDay = viewModel::addDayToDraft,
                onRemoveDay = viewModel::removeDay,
                onMoveUp = viewModel::moveDayUp,
                onRenameDay = viewModel::renameDay,
                onToggleRest = viewModel::toggleRestDay,
                onToggleMuscle = viewModel::toggleDayMuscle,
                onToggleExercise = viewModel::toggleDayExercise,
                onSave = viewModel::saveDraft,
            )
        }
    }
}

@Composable
private fun SplitCard(
    split: WorkoutSplitDto,
    isBusy: Boolean,
    onActivate: () -> Unit,
    onCustomize: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = ApexTheme.colors
    ApexCard(tone = if (split.isActive) ApexTone.GREEN else ApexTone.NEUTRAL) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(split.name, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${split.daysPerWeek} days/wk • ${if (split.isTemplate) "Template" else "My Split"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (split.isActive) {
                        ApexStatusPill(text = "ACTIVE", tone = ApexTone.GREEN)
                    }
                }
            }
            if (!split.isTemplate) {
                IconButton(onClick = onDelete, enabled = !isBusy) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete split", tint = c.intensityRed)
                }
            }
        }

        split.days.forEach { d ->
            Text(
                "Day ${d.dayOrder}: ${d.name}" + if (d.isRestDay) " (Rest)" else " — ${d.muscleGroupNames.joinToString(", ")}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!split.isActive) {
                Button(
                    onClick = onActivate,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (split.isTemplate) "Use Template" else "Activate")
                }
            }
            OutlinedButton(
                onClick = onCustomize,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(if (split.isTemplate) "Customize Copy" else "Edit Split")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomSplitBuilderSheet(
    draft: SplitBuilderDraft,
    muscles: List<MuscleGroupDto>,
    exercises: List<ExerciseSummaryDto>,
    isSaving: Boolean,
    onNameChange: (String) -> Unit,
    onAddDay: () -> Unit,
    onRemoveDay: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onRenameDay: (Int, String) -> Unit,
    onToggleRest: (Int) -> Unit,
    onToggleMuscle: (Int, String) -> Unit,
    onToggleExercise: (Int, String) -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (draft.editingSplitId == null) "Create Custom Split" else "Edit Custom Split",
            style = MaterialTheme.typography.headlineMedium,
        )
        OutlinedTextField(
            value = draft.name,
            onValueChange = onNameChange,
            label = { Text("Split Name") },
            modifier = Modifier.fillMaxWidth(),
        )

        draft.days.forEachIndexed { idx, day ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Day ${idx + 1}", style = MaterialTheme.typography.titleMedium)
                        Row {
                            IconButton(onClick = { onMoveUp(idx) }, enabled = idx > 0) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move day up")
                            }
                            IconButton(onClick = { onRemoveDay(idx) }, enabled = draft.days.size > 1) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove day")
                            }
                        }
                    }
                    OutlinedTextField(
                        value = day.name,
                        onValueChange = { onRenameDay(idx, it) },
                        label = { Text("Day Label") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Rest / Recovery Day")
                        Switch(checked = day.isRestDay, onCheckedChange = { onToggleRest(idx) })
                    }
                    if (!day.isRestDay) {
                        Text("Target Muscles", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            muscles.forEach { mg ->
                                FilterChip(
                                    selected = mg.slug in day.muscleSlugs,
                                    onClick = { onToggleMuscle(idx, mg.slug) },
                                    label = { Text(mg.name) },
                                )
                            }
                        }
                        Text("Assign Exercises", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            exercises.forEach { ex ->
                                FilterChip(
                                    selected = ex.id in day.exerciseIds,
                                    onClick = { onToggleExercise(idx, ex.id) },
                                    label = { Text(ex.name) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (draft.days.size < 7) {
            OutlinedButton(onClick = onAddDay, modifier = Modifier.fillMaxWidth()) {
                Text("Add Workout Day (${draft.days.size}/7)")
            }
        }

        HorizontalDivider()
        Button(
            onClick = onSave,
            enabled = !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Text(if (isSaving) "Saving & Validating..." else "Save & Activate Split")
        }
        Spacer(Modifier.height(24.dp))
    }
}
