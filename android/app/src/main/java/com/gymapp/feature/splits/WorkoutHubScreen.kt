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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexAnimatedEntrance
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexSecondaryButton
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.WorkoutSplitDto
import com.gymapp.feature.exercises.CustomExerciseSheet
import com.gymapp.feature.exercises.ExerciseLibraryScreen
import com.gymapp.feature.exercises.ExerciseViewModel
import com.gymapp.feature.exercises.SearchableExercisePickerDialog
import com.gymapp.feature.workout.WorkoutTrackerScreen
import com.gymapp.feature.workout.WorkoutTrackerViewModel

@Composable
fun WorkoutHubScreen(
    trackerViewModel: WorkoutTrackerViewModel = hiltViewModel(),
    splitViewModel: SplitPlannerViewModel = hiltViewModel(),
    exerciseViewModel: ExerciseViewModel = hiltViewModel(),
) {
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) }
    val c = ApexTheme.colors
    val sp = ApexTheme.spacing

    LaunchedEffect(selectedSegment) {
        when (selectedSegment) {
            0 -> if (trackerViewModel.uiState.value.activeWorkout == null) trackerViewModel.refreshAll()
            1 -> splitViewModel.refresh()
            2 -> exerciseViewModel.reloadCatalogSilent()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sp.lg, vertical = sp.sm),
        ) {
            listOf(
                Triple("Track", Icons.Default.FitnessCenter, 0),
                Triple("Splits", Icons.Default.CalendarMonth, 1),
                Triple("Library", Icons.Default.MenuBook, 2),
            ).forEach { (label, icon, idx) ->
                SegmentedButton(
                    selected = selectedSegment == idx,
                    onClick = { selectedSegment = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                    icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                ) {
                    Text(label, maxLines = 1, softWrap = false)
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
    val sp = ApexTheme.spacing

    if (state.isLoading && state.allSplits.isEmpty()) {
        ApexLoadingView(message = "Loading splits & exercise library...")
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = sp.lg),
        verticalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        item {
            ApexSectionHeader(
                title = "Workout Split Planner",
                subtitle = "Structured split scheduling & recovery guardrails",
                trailing = {
                    ApexSecondaryButton(
                        text = "Custom",
                        onClick = viewModel::openNewBuilder,
                        tone = ApexTone.PURPLE,
                        icon = Icons.Default.Add,
                    )
                },
            )
        }

        if (state.errorMessage != null) {
            item {
                ApexCard(tone = ApexTone.RED) {
                    Text(state.errorMessage!!, color = c.intensityRed, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val active = state.currentPlan?.activeSplit
        item {
            ApexAnimatedEntrance(delayMillis = 0) {
                val activeTone = if (active?.validation?.hasWarnings == true) ApexTone.AMBER else ApexTone.GREEN
                ApexCard(tone = activeTone) {
                    ApexStatusPill(
                        text = if (active == null) "NO ACTIVE PLAN" else "ACTIVE SPLIT",
                        tone = activeTone,
                    )
                    if (active == null) {
                        Text(
                            state.currentPlan?.note ?: "No active split selected.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                    } else {
                        Text("${active.name} (${active.daysPerWeek} days/wk)", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        state.currentPlan?.todaysDay?.let { day ->
                            Text("Next Session: ${day.name}", color = c.progressGreen, style = MaterialTheme.typography.titleMedium)
                        }
                        if (active.validation.hasWarnings) {
                            Spacer(Modifier.height(4.dp))
                            active.validation.warnings.forEach { w ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = c.warningAmber, modifier = Modifier.size(16.dp))
                                    Text(w.message, style = MaterialTheme.typography.bodySmall, color = c.warningAmber)
                                }
                            }
                        } else {
                            Text(
                                "Recovery spacing check: No consecutive overlap warnings.",
                                color = c.progressGreen,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        ApexSecondaryButton(
                            text = "Edit / Add Exercises to Active Split",
                            onClick = { viewModel.openEditBuilder(active) },
                            tone = ApexTone.PURPLE,
                            icon = Icons.Default.Edit,
                            modifier = Modifier.fillMaxWidth(),
                        )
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
        item { Spacer(Modifier.height(sp.lg)) }
    }

    val draft = state.builderDraft
    if (draft != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeBuilder,
            containerColor = c.surface,
            contentColor = c.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            CustomSplitBuilderSheet(
                draft = draft,
                muscles = state.muscles,
                exercises = state.exercises,
                isLoadingCatalog = state.isLoading,
                isSaving = state.isSaving,
                errorMessage = state.errorMessage,
                onNameChange = viewModel::updateDraftName,
                onAddDay = viewModel::addDayToDraft,
                onRemoveDay = viewModel::removeDay,
                onMoveUp = viewModel::moveDayUp,
                onRenameDay = viewModel::renameDay,
                onToggleRest = viewModel::toggleRestDay,
                onToggleMuscle = viewModel::toggleDayMuscle,
                onToggleExercise = viewModel::toggleDayExercise,
                onOpenCustomForDay = viewModel::openCustomExerciseForDay,
                onSave = viewModel::saveDraft,
            )
        }
    }

    if (state.showCustomExerciseForDay != null) {
        CustomExerciseSheet(
            muscles = state.muscles,
            equipmentOptions = state.equipmentOptions,
            isSaving = state.isSavingCustomExercise,
            errorMessage = state.customExerciseError,
            onSave = viewModel::createCustomExerciseForDay,
            onDismiss = viewModel::closeCustomExerciseForDay,
        )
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(split.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${split.daysPerWeek} days/wk • ${if (split.isTemplate) "Template" else "My Split"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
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
                color = c.textSecondary,
            )
            if (!d.isRestDay && d.exercises.isNotEmpty()) {
                Text(
                    "  Exercises (${d.exercises.size}): ${d.exercises.joinToString(", ") { it.exerciseName }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.aiPurple,
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (!split.isActive) {
                ApexPrimaryButton(
                    text = if (split.isTemplate) "Use Template" else "Activate",
                    onClick = onActivate,
                    tone = ApexTone.GREEN,
                    icon = Icons.Default.PlayArrow,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f),
                )
            }
            ApexSecondaryButton(
                text = if (split.isTemplate) "Customize & Add Exercises" else "Edit / Add Exercises",
                onClick = onCustomize,
                tone = ApexTone.PURPLE,
                icon = Icons.Default.Edit,
                enabled = !isBusy,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomSplitBuilderSheet(
    draft: SplitBuilderDraft,
    muscles: List<MuscleGroupDto>,
    exercises: List<ExerciseSummaryDto>,
    isLoadingCatalog: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onNameChange: (String) -> Unit,
    onAddDay: () -> Unit,
    onRemoveDay: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onRenameDay: (Int, String) -> Unit,
    onToggleRest: (Int) -> Unit,
    onToggleMuscle: (Int, String) -> Unit,
    onToggleExercise: (Int, String) -> Unit,
    onOpenCustomForDay: (Int) -> Unit,
    onSave: () -> Unit,
) {
    val c = ApexTheme.colors
    var pickerDayIndex by remember { mutableStateOf<Int?>(null) }
    val exerciseById = remember(exercises) { exercises.associateBy { it.id } }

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
            color = c.textPrimary,
        )
        OutlinedTextField(
            value = draft.name,
            onValueChange = onNameChange,
            label = { Text("Split Name") },
            shape = RoundedCornerShape(ApexRadius.Input),
            modifier = Modifier.fillMaxWidth(),
        )

        draft.days.forEachIndexed { idx, day ->
            ApexCard(tone = if (day.isRestDay) ApexTone.NEUTRAL else ApexTone.PURPLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Day ${idx + 1}", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Row {
                        IconButton(onClick = { onMoveUp(idx) }, enabled = idx > 0) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move day up", tint = c.textPrimary)
                        }
                        IconButton(onClick = { onRemoveDay(idx) }, enabled = draft.days.size > 1) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove day", tint = c.intensityRed)
                        }
                    }
                }
                OutlinedTextField(
                    value = day.name,
                    onValueChange = { onRenameDay(idx, it) },
                    label = { Text("Day Label") },
                    shape = RoundedCornerShape(ApexRadius.Input),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Rest / Recovery Day", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    Switch(checked = day.isRestDay, onCheckedChange = { onToggleRest(idx) })
                }
                if (!day.isRestDay) {
                    Text("Target Muscles", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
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
                    Text(
                        "Assigned Exercises (${day.exerciseIds.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                    )
                    if (day.exerciseIds.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            day.exerciseIds.forEach { eid ->
                                val exName = exerciseById[eid]?.name ?: "Exercise"
                                FilterChip(
                                    selected = true,
                                    onClick = { onToggleExercise(idx, eid) },
                                    label = { Text(exName) },
                                    trailingIcon = {
                                        Icon(Icons.Default.Close, contentDescription = "Remove $exName", modifier = Modifier.size(16.dp))
                                    },
                                )
                            }
                        }
                    }
                    ApexSecondaryButton(
                        text = "Browse & Select Exercises (${exercises.size} in library)",
                        onClick = { pickerDayIndex = idx },
                        tone = ApexTone.PURPLE,
                        icon = Icons.Default.Add,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (draft.days.size < 7) {
            ApexSecondaryButton(
                text = "Add Workout Day (${draft.days.size}/7)",
                onClick = onAddDay,
                icon = Icons.Default.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        HorizontalDivider(color = c.borderSubtle)
        if (errorMessage != null) {
            ApexCard(tone = ApexTone.RED) {
                Text(errorMessage, color = c.intensityRed, style = MaterialTheme.typography.bodySmall)
            }
        }
        ApexPrimaryButton(
            text = if (isSaving) "Saving & Validating..." else "Save & Activate Split",
            onClick = onSave,
            tone = ApexTone.GREEN,
            icon = Icons.Default.Check,
            enabled = !isSaving,
            isLoading = isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }

    val targetIdx = pickerDayIndex
    val targetDay = targetIdx?.let { draft.days.getOrNull(it) }
    if (targetIdx != null && targetDay != null) {
        val targetMuscleNames = targetDay.muscleSlugs.mapNotNull { slug ->
            muscles.firstOrNull { it.slug == slug }?.name
        }.toSet()
        SearchableExercisePickerDialog(
            title = "Day ${targetIdx + 1}: ${targetDay.name.ifBlank { "Workout" }}",
            exercises = exercises,
            muscles = muscles,
            dayTargetMuscleNames = targetMuscleNames,
            selectedIds = targetDay.exerciseIds.toSet(),
            multiSelect = true,
            isLoadingCatalog = isLoadingCatalog,
            onToggleExercise = { ex -> onToggleExercise(targetIdx, ex.id) },
            onRequestCreateCustom = {
                pickerDayIndex = null
                onOpenCustomForDay(targetIdx)
            },
            onDismiss = { pickerDayIndex = null },
        )
    }
}
