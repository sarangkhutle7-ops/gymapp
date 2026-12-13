package com.gymapp.feature.intelligence

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexIconBadgeButton
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexProgressBar
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.core.designsystem.MusclePalette
import com.gymapp.data.remote.dto.MuscleMapNodeDto
import com.gymapp.data.remote.dto.MuscleRecoveryItemDto

@Composable
fun MuscleIntelligenceScreen(
    viewModel: MuscleIntelligenceViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors

    LaunchedEffect(Unit) {
        viewModel.refreshSilentIfLoaded()
    }

    if (state.isLoading && state.muscleMap == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ApexLoadingView(message = "Loading 3D anatomy & recovery...")
        }
        return
    }

    val recBySlug = state.recovery?.estimates?.associateBy { it.muscleSlug } ?: emptyMap()
    val segColors = SegmentedButtonDefaults.colors(
        activeContainerColor = c.aiPurple.copy(alpha = 0.16f),
        activeContentColor = c.aiPurple,
        inactiveContainerColor = c.surface,
        inactiveContentColor = c.textSecondary,
        activeBorderColor = c.aiPurple.copy(alpha = 0.45f),
        inactiveBorderColor = c.borderSubtle,
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(6.dp))
            ApexSectionHeader(
                title = "3D Muscle Intelligence",
                subtitle = "Interactive anatomy, activation & recovery telemetry",
                trailing = {
                    ApexIconBadgeButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Refresh anatomy",
                        onClick = viewModel::refresh,
                        isSpinning = state.isLoading,
                    )
                },
            )
        }

        // Front / Back Anatomical View Toggle + Bilateral L/R/Both Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        AnatomyCameraView.FRONT to "Front (Anterior)",
                        AnatomyCameraView.BACK to "Back (Posterior)",
                    ).forEachIndexed { idx, (view, label) ->
                        SegmentedButton(
                            selected = state.cameraView == view,
                            onClick = { viewModel.setCameraView(view) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            colors = segColors,
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BilateralSideFilter.entries.forEachIndexed { idx, side ->
                        SegmentedButton(
                            selected = state.sideFilter == side,
                            onClick = { viewModel.setSideFilter(side) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = BilateralSideFilter.entries.size,
                            ),
                            colors = segColors,
                        ) {
                            Text("Side: ${side.label}", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Interactive 3D Three.js Draco GLB Viewer
        item {
            ApexCard(tone = ApexTone.NEUTRAL) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                ) {
                    AnatomyWebView3D(
                        isDarkTheme = c.isDark,
                        cameraView = state.cameraView,
                        selectedGroupSlug = state.selectedGroupSlug,
                        selectedSide = state.sideFilter,
                        selectedMeshName = state.selectedMeshName,
                        muscleNodes = state.muscleMap?.muscles.orEmpty(),
                        onModelReady = viewModel::onModelReady,
                        onMeshTapped = viewModel::onMeshTapped,
                        onSelectionCleared = viewModel::clearSelection,
                        onViewerError = viewModel::onViewerError,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                state.viewerError?.let { err ->
                    Text(
                        text = "3D Viewer Error: $err",
                        color = c.intensityRed,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendChip("Activated", c.intensityRed)
                    LegendChip("Recovering", c.warningAmber)
                    LegendChip("Ready", c.progressGreen)
                    LegendChip("Untrained", MusclePalette.SlateUntrained)
                    LegendChip("Selected", c.aiPurple)
                }
            }
        }

        // Parent / Sub-Muscle Canonical Selector Strip
        item {
            val viewSlugs = if (state.cameraView == AnatomyCameraView.FRONT) {
                CanonicalAnatomyCatalog.frontPrimarySlugs
            } else {
                CanonicalAnatomyCatalog.backPrimarySlugs
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (state.cameraView == AnatomyCameraView.FRONT) {
                        "Anterior Muscle Groups & Subdivisions"
                    } else {
                        "Posterior Muscle Groups & Subdivisions"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = state.selectedGroupSlug == null,
                        onClick = viewModel::clearSelection,
                        label = { Text("All (${state.loadedMeshCount})") },
                    )
                    viewSlugs.forEach { slug ->
                        val label = CanonicalAnatomyCatalog.groupDisplayNames[slug] ?: slug
                        FilterChip(
                            selected = state.selectedGroupSlug == slug,
                            onClick = { viewModel.selectParentOrGroup(slug) },
                            label = { Text(label) },
                        )
                    }
                }

                // Child sub-muscles whenever a Parent Group (Chest / Back / Shoulders) is active
                state.selectedParentSlug?.let { pSlug ->
                    val children = CanonicalAnatomyCatalog.parentChildren[pSlug].orEmpty()
                    if (children.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = state.selectedGroupSlug == pSlug,
                                onClick = { viewModel.selectParentOrGroup(pSlug) },
                                label = { Text("All ${CanonicalAnatomyCatalog.groupDisplayNames[pSlug]}") },
                            )
                            children.forEach { childSlug ->
                                FilterChip(
                                    selected = state.selectedGroupSlug == childSlug,
                                    onClick = { viewModel.selectParentOrGroup(childSlug) },
                                    label = { Text(CanonicalAnatomyCatalog.groupDisplayNames[childSlug] ?: childSlug) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selected Muscle Inspector Card
        state.selectedSummary?.let { sel ->
            item {
                ApexCard(tone = ApexTone.PURPLE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ApexStatusPill(text = "SELECTED TARGET", tone = ApexTone.PURPLE)
                            Text(sel.title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                            Text(
                                sel.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                        TextButton(onClick = viewModel::clearSelection) {
                            Text("Clear", color = c.aiPurple)
                        }
                    }

                    sel.meshName?.let { mName ->
                        Text(
                            "Mesh ID: $mName",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.aiPurple,
                        )
                    }

                    Text(
                        "Stimulus: ${sel.stimulusScore} • Effective sets: ${sel.effectiveSets} • Remaining: ${sel.remainingRecoveryHours}h (${sel.visualState.replace("_", " ")})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )

                    ApexPrimaryButton(
                        text = "Check Readiness",
                        onClick = { viewModel.openReadinessCheck(sel.readinessSlug, sel.readinessDisplayName) },
                        tone = ApexTone.PURPLE,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (state.isLoadingExercises) {
                        Text(
                            "Loading exercises for ${sel.primaryGroupSlug}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    } else if (state.relatedExercises.isNotEmpty()) {
                        Text(
                            "Targeted Exercises (${state.relatedExercises.size}): " +
                                state.relatedExercises.take(4).joinToString(", ") { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.progressGreen,
                        )
                    }
                }
            }
        }

        // Time Period Filter
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("today" to "Today", "yesterday" to "Yesterday", "7d" to "7 Days", "30d" to "30 Days").forEach { (key, label) ->
                    FilterChip(
                        selected = state.period == key,
                        onClick = { viewModel.selectPeriod(key) },
                        label = { Text(label) },
                    )
                }
            }
        }

        state.latestReadinessResult?.let { res ->
            item {
                val resTone = if (res.painOrWeaknessOverride) ApexTone.RED else ApexTone.GREEN
                ApexCard(tone = resTone) {
                    ApexStatusPill(
                        text = res.computedStatus.replace("_", " ").uppercase(),
                        tone = resTone,
                    )
                    Text(
                        res.rationale,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                    Text(
                        res.disclaimer,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        }

        val muscles = state.muscleMap?.muscles ?: emptyList()
        val filteredList = if (state.selectedGroupSlug != null) {
            CanonicalAnatomyCatalog.filterNodesForSelection(muscles, state.selectedGroupSlug, state.sideFilter)
        } else {
            muscles
        }
        val trainedFirst = filteredList.sortedWith(
            compareByDescending<MuscleMapNodeDto> { it.stimulusScore > 0 || it.remainingRecoveryHours > 0 }
                .thenByDescending { it.stimulusScore }
                .thenBy { it.anatomicalName }
        )

        items(trainedFirst, key = { it.individualMuscleId }) { node ->
            MuscleNodeCard(
                node = node,
                recoveryDetail = recBySlug[node.muscleSlug],
                onSelectIn3D = {
                    val targetSide = when (node.side) {
                        "left" -> BilateralSideFilter.LEFT
                        "right" -> BilateralSideFilter.RIGHT
                        else -> BilateralSideFilter.BOTH
                    }
                    viewModel.setSideFilter(targetSide)
                    viewModel.selectParentOrGroup(node.muscleGroupSlug)
                },
                onCheckReadiness = { viewModel.openReadinessCheck(node.muscleSlug, node.anatomicalName) },
            )
        }

        state.muscleMap?.let { map ->
            item {
                Text(
                    "${map.stimulusDisclaimer}\n${map.recoveryDisclaimer}\n3D Anatomy: Z-Anatomy / BodyParts3D (CC BY-SA 4.0).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    val draft = state.readinessDraft
    if (draft != null) {
        ReadinessDialog(
            draft = draft,
            isSubmitting = state.isSubmittingReadiness,
            onUpdate = viewModel::updateDraft,
            onDismiss = viewModel::closeReadinessCheck,
            onSubmit = viewModel::submitReadiness,
        )
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    val c = ApexTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
    }
}

@Composable
private fun MuscleNodeCard(
    node: MuscleMapNodeDto,
    recoveryDetail: MuscleRecoveryItemDto?,
    onSelectIn3D: () -> Unit,
    onCheckReadiness: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val c = ApexTheme.colors
    val (stateColor, cardTone) = when (node.visualState) {
        "recently_trained" -> c.intensityRed to ApexTone.RED
        "recovering" -> c.warningAmber to ApexTone.AMBER
        "recovery_window_reached" -> c.progressGreen to ApexTone.GREEN
        else -> MusclePalette.SlateUntrained to ApexTone.NEUTRAL
    }

    ApexCard(
        tone = cardTone,
        modifier = Modifier.animateContentSize(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(node.anatomicalName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    "${node.muscleGroupName} • ${node.visualState.replace("_", " ")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = stateColor,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onSelectIn3D) {
                    Text("Focus 3D", color = c.aiPurple)
                }
                OutlinedButton(
                    onClick = onCheckReadiness,
                    shape = RoundedCornerShape(ApexRadius.Chip),
                    border = BorderStroke(1.dp, stateColor.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary),
                ) {
                    Text("Readiness")
                }
            }
        }

        if (node.stimulusScore > 0 || node.estimatedRecoveryHours != null) {
            Text(
                "Stimulus: ${node.stimulusScore} • Effective sets: ${node.effectiveSets} • Remaining: ${node.remainingRecoveryHours}h / ${node.estimatedRecoveryHours ?: 0.0}h",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
            )
            ApexProgressBar(
                progress = (node.recoveryProgressPct / 100.0).toFloat().coerceIn(0f, 1f),
                tone = cardTone,
            )
        }

        node.latestReadinessStatus?.let { rs ->
            Text(
                "Latest Readiness Check: ${rs.replace("_", " ")}",
                style = MaterialTheme.typography.labelMedium,
                color = c.aiPurple,
            )
        }

        if (recoveryDetail != null) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    text = if (expanded) "Hide Formula & Inputs (${recoveryDetail.modelVersionTag})" else "Explain Recovery (${recoveryDetail.modelVersionTag})",
                    color = c.aiPurple,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    "Inputs: ${recoveryDetail.calculationInputs}\nBreakdown: ${recoveryDetail.formulaBreakdown}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ReadinessDialog(
    draft: ReadinessDraft,
    isSubmitting: Boolean,
    onUpdate: ((ReadinessDraft) -> ReadinessDraft) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val c = ApexTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        title = { Text("Readiness Check: ${draft.anatomicalName}", color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("1. Muscle soreness?", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("none", "mild", "moderate", "severe").forEach { lvl ->
                        FilterChip(
                            selected = draft.sorenessLevel == lvl,
                            onClick = { onUpdate { it.copy(sorenessLevel = lvl) } },
                            label = { Text(lvl) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("2. Unusual pain?", color = c.textPrimary)
                    Switch(
                        checked = draft.unusualPain,
                        onCheckedChange = { checked -> onUpdate { it.copy(unusualPain = checked) } },
                    )
                }
                Text("3. Subjective strength status", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("normal" to "Normal", "slightly_reduced" to "Slightly reduced", "significantly_reduced" to "Significantly reduced")
                        .forEach { (k, lbl) ->
                            FilterChip(
                                selected = draft.strengthStatus == k,
                                onClick = { onUpdate { it.copy(strengthStatus = k) } },
                                label = { Text(lbl) },
                            )
                        }
                }
                Text("4. Overall systemic fatigue", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("normal" to "Normal", "slightly_tired" to "Slightly tired", "very_tired" to "Very tired")
                        .forEach { (k, lbl) ->
                            FilterChip(
                                selected = draft.overallFatigue == k,
                                onClick = { onUpdate { it.copy(overallFatigue = k) } },
                                label = { Text(lbl) },
                            )
                        }
                }
            }
        },
        confirmButton = {
            ApexPrimaryButton(
                text = "Submit",
                onClick = onSubmit,
                enabled = !isSubmitting,
                isLoading = isSubmitting,
                tone = ApexTone.PURPLE,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        },
    )
}
