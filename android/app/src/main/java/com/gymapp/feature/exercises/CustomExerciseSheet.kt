package com.gymapp.feature.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexSecondaryButton
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.core.designsystem.MusclePalette
import com.gymapp.data.remote.dto.CustomExerciseCreateDto
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.MuscleMapNodeDto
import com.gymapp.feature.intelligence.AnatomyCameraView
import com.gymapp.feature.intelligence.AnatomyWebView3D
import com.gymapp.feature.intelligence.BilateralSideFilter
import com.gymapp.feature.intelligence.CanonicalAnatomyCatalog

/**
 * Converts selected primary/secondary canonical group slugs into synthetic 3D viewer nodes
 * so [AnatomyWebView3D] highlights primary targets in red and secondary targets in amber live.
 */
fun buildPreviewMuscleNodes(
    primarySlugs: Set<String>,
    secondarySlugs: Set<String>,
): List<MuscleMapNodeDto> {
    val resolvedPrimary = primarySlugs.flatMap { CanonicalAnatomyCatalog.resolveLeafSlugs(it) }.toSet()
    val resolvedSecondary = secondarySlugs.flatMap { CanonicalAnatomyCatalog.resolveLeafSlugs(it) }.toSet() - resolvedPrimary

    val leafSlugs = CanonicalAnatomyCatalog.groupDisplayNames.keys.filterNot {
        CanonicalAnatomyCatalog.parentChildren.containsKey(it)
    }

    return buildList {
        leafSlugs.forEach { leaf ->
            val state = when (leaf) {
                in resolvedPrimary -> "recently_trained"
                in resolvedSecondary -> "recovering"
                else -> "not_recently_trained"
            }
            val displayName = CanonicalAnatomyCatalog.groupDisplayNames[leaf] ?: leaf
            val sides = if (leaf == "abdominals") listOf("bilateral") else listOf("left", "right")
            sides.forEach { side ->
                add(
                    MuscleMapNodeDto(
                        individualMuscleId = "preview-$leaf-$side",
                        muscleSlug = "${leaf}_$side",
                        anatomicalName = displayName,
                        muscleGroupSlug = leaf,
                        muscleGroupName = displayName,
                        side = side,
                        visualState = state,
                        stimulusScore = if (state == "recently_trained") 1.0 else if (state == "recovering") 0.5 else 0.0,
                        normalizedStimulus = if (state == "recently_trained") 1.0 else if (state == "recovering") 0.5 else 0.0,
                        effectiveSets = 0.0,
                        volumeKg = 0.0,
                        remainingRecoveryHours = 0.0,
                        recoveryProgressPct = if (state == "not_recently_trained") 100.0 else 0.0,
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomExerciseSheet(
    muscles: List<MuscleGroupDto>,
    equipmentOptions: List<EquipmentDto>,
    isSaving: Boolean,
    errorMessage: String?,
    onSave: (CustomExerciseCreateDto) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ApexTheme.colors

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("compound") }
    var modality by remember { mutableStateOf("weighted") }
    var difficulty by remember { mutableStateOf("intermediate") }
    var locationSupport by remember { mutableStateOf("both") }
    var equipmentSlug by remember { mutableStateOf<String?>(null) }
    var suggestedSets by remember { mutableStateOf("3-4") }
    var suggestedReps by remember { mutableStateOf("8-12") }
    var primarySlugs by remember { mutableStateOf(setOf<String>()) }
    var secondarySlugs by remember { mutableStateOf(setOf<String>()) }
    var cameraView by remember { mutableStateOf(AnatomyCameraView.FRONT) }
    var tapAssignMode by remember { mutableIntStateOf(0) } // 0 = Primary, 1 = Secondary

    val selectableMuscles = remember(muscles) {
        if (muscles.isNotEmpty()) {
            muscles.filterNot { CanonicalAnatomyCatalog.parentChildren.containsKey(it.slug) }
                .ifEmpty { muscles }
        } else {
            CanonicalAnatomyCatalog.groupDisplayNames.entries
                .filterNot { CanonicalAnatomyCatalog.parentChildren.containsKey(it.key) }
                .map { (slug, label) ->
                    MuscleGroupDto(id = slug, slug = slug, name = label, displayOrder = 0)
                }
        }
    }

    val previewNodes = remember(primarySlugs, secondarySlugs) {
        buildPreviewMuscleNodes(primarySlugs, secondarySlugs)
    }

    val segColors = SegmentedButtonDefaults.colors(
        activeContainerColor = c.aiPurple.copy(alpha = 0.16f),
        activeContentColor = c.aiPurple,
        inactiveContainerColor = c.surface,
        inactiveContentColor = c.textSecondary,
        activeBorderColor = c.aiPurple.copy(alpha = 0.45f),
        inactiveBorderColor = c.borderSubtle,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(ApexRadius.CardHero),
            color = c.surface,
            contentColor = c.textPrimary,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ApexStatusPill(text = "CUSTOM 3D MAPPING", tone = ApexTone.PURPLE)
                    Text("Create Custom Exercise", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }

            // Live 3D Anatomical Preview
            ApexCard(tone = ApexTone.NEUTRAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Live 3D Muscle Preview", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(
                        text = "Tap 3D or chips",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.aiPurple,
                    )
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        AnatomyCameraView.FRONT to "Front",
                        AnatomyCameraView.BACK to "Back",
                    ).forEachIndexed { idx, (view, label) ->
                        SegmentedButton(
                            selected = cameraView == view,
                            onClick = { cameraView = view },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            colors = segColors,
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                ) {
                    AnatomyWebView3D(
                        isDarkTheme = c.isDark,
                        cameraView = cameraView,
                        selectedGroupSlug = null,
                        selectedSide = BilateralSideFilter.BOTH,
                        selectedMeshName = null,
                        muscleNodes = previewNodes,
                        onModelReady = {},
                        onMeshTapped = { ev ->
                            val tapped = ev.canonicalGroups.firstOrNull() ?: return@AnatomyWebView3D
                            if (tapAssignMode == 0) {
                                primarySlugs = if (tapped in primarySlugs) primarySlugs - tapped else primarySlugs + tapped
                                secondarySlugs = secondarySlugs - tapped
                            } else {
                                secondarySlugs = if (tapped in secondarySlugs) secondarySlugs - tapped else secondarySlugs + tapped
                                primarySlugs = primarySlugs - tapped
                            }
                        },
                        onSelectionCleared = {},
                        onViewerError = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = tapAssignMode == 0,
                        onClick = { tapAssignMode = 0 },
                        leadingIcon = {
                            Box(Modifier.size(8.dp).background(c.intensityRed, CircleShape))
                        },
                        label = { Text("Tap assigns Primary (${primarySlugs.size})") },
                    )
                    FilterChip(
                        selected = tapAssignMode == 1,
                        onClick = { tapAssignMode = 1 },
                        leadingIcon = {
                            Box(Modifier.size(8.dp).background(c.warningAmber, CircleShape))
                        },
                        label = { Text("Secondary (${secondarySlugs.size})") },
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Exercise Name *") },
                placeholder = { Text("e.g., Bayesian Cable Curl") },
                singleLine = true,
                shape = RoundedCornerShape(ApexRadius.Input),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Notes / Technique Cue (optional)") },
                shape = RoundedCornerShape(ApexRadius.Input),
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            // Primary Muscle Chips
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(10.dp).background(c.intensityRed, CircleShape))
                Text(
                    "Primary Muscles * (highlighted red in 3D)",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                selectableMuscles.forEach { mg ->
                    val selected = mg.slug in primarySlugs
                    FilterChip(
                        selected = selected,
                        onClick = {
                            primarySlugs = if (selected) primarySlugs - mg.slug else primarySlugs + mg.slug
                            secondarySlugs = secondarySlugs - mg.slug
                        },
                        label = { Text(mg.name) },
                    )
                }
            }

            // Secondary Muscle Chips
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(10.dp).background(c.warningAmber, CircleShape))
                Text(
                    "Secondary Muscles (optional, amber in 3D)",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                selectableMuscles.forEach { mg ->
                    val selected = mg.slug in secondarySlugs
                    FilterChip(
                        selected = selected,
                        onClick = {
                            secondarySlugs = if (selected) secondarySlugs - mg.slug else secondarySlugs + mg.slug
                            primarySlugs = primarySlugs - mg.slug
                        },
                        label = { Text(mg.name) },
                    )
                }
            }

            // Equipment Selector
            Text("Equipment", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = equipmentSlug == null,
                    onClick = { equipmentSlug = null },
                    label = { Text("Bodyweight / None") },
                )
                equipmentOptions.forEach { eq ->
                    FilterChip(
                        selected = equipmentSlug == eq.slug,
                        onClick = { equipmentSlug = eq.slug },
                        label = { Text(eq.name) },
                    )
                }
            }

            // Category & Modality
            Text("Category", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("compound", "isolation", "core", "cardio", "mobility").forEach { item ->
                    FilterChip(
                        selected = category == item,
                        onClick = { category = item },
                        label = { Text(item.replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Text("Tracking Modality", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("weighted", "bodyweight", "unilateral", "assisted", "timed", "distance").forEach { item ->
                    FilterChip(
                        selected = modality == item,
                        onClick = { modality = item },
                        label = { Text(item.replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            // Difficulty & Location
            Text("Difficulty & Location", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("beginner", "intermediate", "advanced").forEach { item ->
                    FilterChip(
                        selected = difficulty == item,
                        onClick = { difficulty = item },
                        label = { Text(item.replaceFirstChar { it.uppercase() }) },
                    )
                }
                listOf("both" to "Gym & Home", "gym" to "Gym Only", "home" to "Home Only").forEach { (k, lbl) ->
                    FilterChip(
                        selected = locationSupport == k,
                        onClick = { locationSupport = k },
                        label = { Text(lbl) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = suggestedSets,
                    onValueChange = { suggestedSets = it },
                    label = { Text("Suggested Sets") },
                    singleLine = true,
                    shape = RoundedCornerShape(ApexRadius.Input),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = suggestedReps,
                    onValueChange = { suggestedReps = it },
                    label = { Text("Suggested Reps") },
                    singleLine = true,
                    shape = RoundedCornerShape(ApexRadius.Input),
                    modifier = Modifier.weight(1f),
                )
            }

            if (errorMessage != null) {
                ApexCard(tone = ApexTone.RED) {
                    Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = c.intensityRed)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ApexSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                ApexPrimaryButton(
                    text = "Save Exercise",
                    onClick = {
                        onSave(
                            CustomExerciseCreateDto(
                                name = name.trim(),
                                description = description.trim(),
                                category = category,
                                modality = modality,
                                difficulty = difficulty,
                                locationSupport = locationSupport,
                                equipmentSlug = equipmentSlug,
                                suggestedSets = suggestedSets.ifBlank { "3-4" }.trim(),
                                suggestedReps = suggestedReps.ifBlank { "8-12" }.trim(),
                                primaryMuscleSlugs = primarySlugs.toList(),
                                secondaryMuscleSlugs = secondarySlugs.toList(),
                            )
                        )
                    },
                    enabled = name.trim().length >= 2 && primarySlugs.isNotEmpty() && !isSaving,
                    isLoading = isSaving,
                    tone = ApexTone.PURPLE,
                    modifier = Modifier.weight(1.4f),
                )
            }

            Spacer(Modifier.height(12.dp))
            }
        }
    }
}
