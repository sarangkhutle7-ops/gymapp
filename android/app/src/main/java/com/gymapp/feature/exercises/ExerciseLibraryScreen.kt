package com.gymapp.feature.exercises

import android.os.Build
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexSecondaryButton
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.ExerciseAlternativesResponseDto
import com.gymapp.data.remote.dto.ExerciseDetailDto
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.feature.intelligence.AnatomyCameraView
import com.gymapp.feature.intelligence.AnatomyWebView3D
import com.gymapp.feature.intelligence.BilateralSideFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseLibraryScreen(viewModel: ExerciseViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::updateQuery,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            label = { Text("Search exercises by name or description") },
            singleLine = true,
            shape = RoundedCornerShape(ApexRadius.Input),
            modifier = Modifier.fillMaxWidth(),
        )

        ApexPrimaryButton(
            text = "Create Custom Exercise (3D Mapped)",
            onClick = viewModel::openCustomCreator,
            icon = Icons.Default.Add,
            tone = ApexTone.PURPLE,
            modifier = Modifier.fillMaxWidth(),
        )

        // Location, Custom, & Difficulty quick filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.customOnlyFilter,
                onClick = viewModel::toggleCustomOnly,
                label = { Text("My Custom") },
            )
            listOf("gym" to "Gym", "home" to "Home").forEach { (key, label) ->
                FilterChip(
                    selected = state.selectedLocation == key,
                    onClick = { viewModel.selectLocation(key) },
                    label = { Text(label) },
                )
            }
            listOf("beginner", "intermediate", "advanced").forEach { diff ->
                FilterChip(
                    selected = state.selectedDifficulty == diff,
                    onClick = { viewModel.selectDifficulty(diff) },
                    label = { Text(diff.replaceFirstChar { it.uppercase() }) },
                )
            }
        }

        // Muscle group filter row
        if (state.muscles.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.muscles.forEach { mg ->
                    FilterChip(
                        selected = state.selectedMuscleSlug == mg.slug,
                        onClick = { viewModel.selectMuscle(mg.slug) },
                        label = { Text(mg.name) },
                    )
                }
            }
        }

        if (state.errorMessage != null) {
            Text(
                text = state.errorMessage!!,
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ApexLoadingView(message = "Loading exercises...")
            }
        } else if (state.exercises.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("No exercises match the selected filters.", color = c.textSecondary)
                    ApexSecondaryButton(
                        text = "Add as Custom Exercise",
                        onClick = viewModel::openCustomCreator,
                        icon = Icons.Default.Add,
                        tone = ApexTone.PURPLE,
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.exercises, key = { it.id }) { ex ->
                    ExerciseSummaryCard(
                        exercise = ex,
                        onClick = { viewModel.openExerciseDetail(ex.id) },
                    )
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    val detail = state.selectedDetail
    if (detail != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeExerciseDetail,
            containerColor = c.surface,
            contentColor = c.textPrimary,
        ) {
            ExerciseDetailSheet(
                detail = detail,
                alternatives = state.alternatives,
                isDeleting = state.isDeletingCustom,
                deleteError = state.deleteError,
                onFindAlternatives = { viewModel.loadAlternatives(detail.id) },
                onSelectAlternative = { altId -> viewModel.openExerciseDetail(altId) },
                onDeleteCustom = { viewModel.deleteCustomExercise(detail.id) },
                onClose = viewModel::closeExerciseDetail,
            )
        }
    }

    if (state.showCustomCreator) {
        CustomExerciseSheet(
            muscles = state.muscles,
            equipmentOptions = state.equipmentOptions,
            isSaving = state.isSavingCustom,
            errorMessage = state.customError,
            onSave = { payload ->
                viewModel.createCustomExercise(payload) { created ->
                    viewModel.openExerciseDetail(created.id)
                }
            },
            onDismiss = viewModel::closeCustomCreator,
        )
    }
}

@Composable
private fun ExerciseSummaryCard(
    exercise: ExerciseSummaryDto,
    onClick: () -> Unit,
) {
    val c = ApexTheme.colors
    ApexCard(tone = ApexTone.NEUTRAL, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = exercise.thumbnailUrl,
                contentDescription = exercise.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        exercise.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (exercise.isCustom) {
                        ApexStatusPill(text = "CUSTOM", tone = ApexTone.PURPLE)
                    }
                }
                Text(
                    text = "Activates: ${exercise.primaryMuscles.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.intensityRed,
                )
                Text(
                    text = "${exercise.equipmentName ?: "Bodyweight"} • ${exercise.difficulty} • ${exercise.locationSupport} • ${exercise.suggestedSets}×${exercise.suggestedReps}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ExerciseDetailSheet(
    detail: ExerciseDetailDto,
    alternatives: ExerciseAlternativesResponseDto?,
    isDeleting: Boolean,
    deleteError: String?,
    onFindAlternatives: () -> Unit,
    onSelectAlternative: (String) -> Unit,
    onDeleteCustom: () -> Unit,
    onClose: () -> Unit,
) {
    val c = ApexTheme.colors
    val context = LocalContext.current
    val gifLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            .build()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (detail.isCustom) {
                    ApexStatusPill(text = "CUSTOM EXERCISE", tone = ApexTone.PURPLE)
                }
                Text(
                    detail.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.textPrimary,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = c.textSecondary)
            }
        }

        Text(
            "${detail.category} • ${detail.modality} • ${detail.difficulty} • ${detail.equipmentName ?: "Bodyweight"}",
            style = MaterialTheme.typography.bodyMedium,
            color = c.aiPurple,
        )
        Text(detail.description, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)

        // Demonstration Media (supports MP4 via Media3 ExoPlayer and GIF/Images via Coil)
        if (detail.media.isNotEmpty()) {
            Text("Demonstrations", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                detail.media.forEach { m ->
                    if (m.mediaType == "mp4") {
                        Mp4DemoPlayer(url = m.url)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AsyncImage(
                                model = m.url,
                                imageLoader = gifLoader,
                                contentDescription = m.caption ?: detail.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 220.dp, height = 160.dp)
                                    .clip(RoundedCornerShape(ApexRadius.CardCompact)),
                            )
                            if (m.caption != null) {
                                Text(m.caption, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        Text("Target Muscles (3D Highlight)", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        val distinctTargets = detail.muscleTargets.distinctBy { "${it.muscleGroupSlug}:${it.role}" }
        distinctTargets.forEach { t ->
            AssistChip(
                onClick = {},
                label = {
                    Text("${t.muscleGroupName} (${t.role} • weight ${t.contributionWeight})")
                },
            )
        }

        if (distinctTargets.isNotEmpty()) {
            var previewView by remember { mutableStateOf(AnatomyCameraView.FRONT) }
            val primaryTargetSlugs = remember(detail.id) {
                detail.muscleTargets.filter { it.role == "primary" }.map { it.muscleGroupSlug }.toSet()
            }
            val secondaryTargetSlugs = remember(detail.id) {
                detail.muscleTargets.filter { it.role != "primary" }.map { it.muscleGroupSlug }.toSet()
            }
            val previewNodes = remember(detail.id) {
                buildPreviewMuscleNodes(primaryTargetSlugs, secondaryTargetSlugs)
            }
            val segColors = SegmentedButtonDefaults.colors(
                activeContainerColor = c.aiPurple.copy(alpha = 0.16f),
                activeContentColor = c.aiPurple,
                inactiveContainerColor = c.surface,
                inactiveContentColor = c.textSecondary,
                activeBorderColor = c.aiPurple.copy(alpha = 0.45f),
                inactiveBorderColor = c.borderSubtle,
            )
            ApexCard(tone = ApexTone.NEUTRAL) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        AnatomyCameraView.FRONT to "Front",
                        AnatomyCameraView.BACK to "Back",
                    ).forEachIndexed { idx, (view, label) ->
                        SegmentedButton(
                            selected = previewView == view,
                            onClick = { previewView = view },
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
                        .height(190.dp),
                ) {
                    AnatomyWebView3D(
                        isDarkTheme = c.isDark,
                        cameraView = previewView,
                        selectedGroupSlug = null,
                        selectedSide = BilateralSideFilter.BOTH,
                        selectedMeshName = null,
                        muscleNodes = previewNodes,
                        onModelReady = {},
                        onMeshTapped = {},
                        onSelectionCleared = {},
                        onViewerError = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        GuidanceSection("Starting Position", detail.startingPosition)
        GuidanceSection("Movement Technique", detail.movementTechnique)
        GuidanceSection("Breathing", detail.breathingInstructions)
        if (detail.commonMistakes.isNotEmpty()) {
            GuidanceSection(
                "Common Mistakes",
                detail.commonMistakes.joinToString("\n") { "• $it" },
            )
        }
        GuidanceSection("Safety Considerations", detail.safetyConsiderations)

        val licenseLine = detail.media.firstOrNull()?.attributionText ?: "${detail.sourceName} (${detail.licenseSpdx})"
        Text(
            "Suggested: ${detail.suggestedSets} sets × ${detail.suggestedReps} reps • Source: $licenseLine",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )

        ApexSecondaryButton(
            text = "Find Smart Alternatives",
            onClick = onFindAlternatives,
            modifier = Modifier.fillMaxWidth(),
        )

        if (detail.isCustom) {
            if (deleteError != null) {
                Text(deleteError, style = MaterialTheme.typography.bodySmall, color = c.intensityRed)
            }
            ApexSecondaryButton(
                text = if (isDeleting) "Deleting..." else "Delete Custom Exercise",
                onClick = onDeleteCustom,
                enabled = !isDeleting,
                tone = ApexTone.RED,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (alternatives != null) {
            ApexStatusPill(text = "SMART REPLACEMENTS", tone = ApexTone.PURPLE)
            Text(alternatives.disclaimer, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            alternatives.alternatives.forEach { alt ->
                ApexCard(tone = ApexTone.PURPLE) {
                    Text("${alt.name} (${alt.equipmentName ?: "Bodyweight"})", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(alt.whySuitable, style = MaterialTheme.typography.bodyMedium, color = c.progressGreen)
                    Text("Differences: ${alt.biomechanicalDifferences}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    ApexPrimaryButton(
                        text = "View Exercise",
                        onClick = { onSelectAlternative(alt.exerciseId) },
                        tone = ApexTone.PURPLE,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GuidanceSection(title: String, body: String) {
    val c = ApexTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
    }
}

@Composable
private fun Mp4DemoPlayer(url: String) {
    val c = ApexTheme.colors
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = ExoPlayer.REPEAT_MODE_ALL
            prepare()
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { this.player = player } },
        modifier = Modifier
            .size(width = 240.dp, height = 160.dp)
            .clip(RoundedCornerShape(14.dp)),
    )
}
