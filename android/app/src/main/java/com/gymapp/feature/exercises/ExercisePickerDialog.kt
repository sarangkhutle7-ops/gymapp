package com.gymapp.feature.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexSecondaryButton
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.MuscleGroupDto

/**
 * Full-library searchable exercise picker used by both Custom Split day scheduling (multi-select)
 * and Active Workout logging (single tap add), ensuring every library exercise is selectable.
 */
@Composable
fun SearchableExercisePickerDialog(
    title: String,
    exercises: List<ExerciseSummaryDto>,
    muscles: List<MuscleGroupDto> = emptyList(),
    dayTargetMuscleNames: Set<String> = emptySet(),
    selectedIds: Set<String> = emptySet(),
    multiSelect: Boolean,
    isLoadingCatalog: Boolean = false,
    onToggleExercise: (ExerciseSummaryDto) -> Unit,
    onRequestCreateCustom: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = ApexTheme.colors
    var query by remember { mutableStateOf("") }
    var selectedMuscleFilter by remember { mutableStateOf<String?>(null) }
    var dayMusclesOnly by remember { mutableStateOf(false) }
    var locationFilter by remember { mutableStateOf<String?>(null) }

    val availableMuscleNames = remember(muscles, exercises) {
        if (muscles.isNotEmpty()) {
            muscles.map { it.name }
        } else {
            exercises.flatMap { it.primaryMuscles }.distinct().sorted()
        }
    }

    val filteredExercises = remember(exercises, query, selectedMuscleFilter, dayMusclesOnly, dayTargetMuscleNames, locationFilter) {
        ExerciseCatalogFilter.filter(
            exercises = exercises,
            query = query,
            muscleFilterName = selectedMuscleFilter,
            targetMuscleNames = if (dayMusclesOnly) dayTargetMuscleNames else emptySet(),
            locationFilter = locationFilter,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = c.textPrimary)
                Text(
                    text = if (multiSelect) {
                        "Showing ${filteredExercises.size} of ${exercises.size} library exercises • ${selectedIds.size} selected"
                    } else {
                        "Showing ${filteredExercises.size} of ${exercises.size} library exercises"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search exercises") },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    placeholder = { Text("Search name, muscle, or equipment") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = !dayMusclesOnly && selectedMuscleFilter == null && locationFilter == null,
                        onClick = {
                            dayMusclesOnly = false
                            selectedMuscleFilter = null
                            locationFilter = null
                        },
                        label = { Text("All (${exercises.size})") },
                    )
                    if (dayTargetMuscleNames.isNotEmpty()) {
                        FilterChip(
                            selected = dayMusclesOnly,
                            onClick = {
                                dayMusclesOnly = !dayMusclesOnly
                                if (dayMusclesOnly) selectedMuscleFilter = null
                            },
                            label = { Text("Day Muscles") },
                        )
                    }
                    listOf("gym" to "Gym", "home" to "Home").forEach { (locKey, label) ->
                        FilterChip(
                            selected = locationFilter == locKey,
                            onClick = { locationFilter = if (locationFilter == locKey) null else locKey },
                            label = { Text(label) },
                        )
                    }
                }

                if (availableMuscleNames.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableMuscleNames.forEach { mName ->
                            FilterChip(
                                selected = selectedMuscleFilter == mName,
                                onClick = {
                                    dayMusclesOnly = false
                                    selectedMuscleFilter = if (selectedMuscleFilter == mName) null else mName
                                },
                                label = { Text(mName) },
                            )
                        }
                    }
                }

                HorizontalDivider(color = c.borderSubtle)

                if (isLoadingCatalog && exercises.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ApexLoadingView(message = "Loading full exercise library...")
                    }
                } else if (filteredExercises.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "No library exercises match your filters.",
                                color = c.textSecondary,
                            )
                            if (onRequestCreateCustom != null) {
                                ApexSecondaryButton(
                                    text = "Create Custom Exercise",
                                    onClick = onRequestCreateCustom,
                                    icon = Icons.Default.Add,
                                    tone = ApexTone.PURPLE,
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filteredExercises, key = { it.id }) { ex ->
                            val isSelected = ex.id in selectedIds
                            ApexCard(
                                tone = if (isSelected) ApexTone.PURPLE else ApexTone.NEUTRAL,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleExercise(ex) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (multiSelect) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { onToggleExercise(ex) },
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = ex.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = c.textPrimary,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (ex.isCustom) {
                                                ApexStatusPill(text = "CUSTOM", tone = ApexTone.PURPLE)
                                            }
                                        }
                                        if (ex.primaryMuscles.isNotEmpty()) {
                                            Text(
                                                text = "Primary: ${ex.primaryMuscles.joinToString(", ")}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.intensityRed,
                                            )
                                        }
                                        Text(
                                            text = "${ex.equipmentName ?: "Bodyweight"} • ${ex.locationSupport} • ${ex.modality}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = if (onRequestCreateCustom != null) {
            {
                TextButton(onClick = onRequestCreateCustom) {
                    Text("+ New Custom", color = c.aiPurple)
                }
            }
        } else null,
        confirmButton = {
            if (multiSelect) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = c.aiPurple, contentColor = Color.White),
                ) {
                    Text("Done (${selectedIds.size})")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}
