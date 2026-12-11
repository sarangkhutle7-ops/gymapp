package com.gymapp.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexAnimatedEntrance
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexIconBadgeButton
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexMetricTile
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexProgressBar
import com.gymapp.core.designsystem.ApexProgressRing
import com.gymapp.core.designsystem.ApexSecondaryButton
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.WeeklyTrainingLoadDto
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenOnboarding: () -> Unit,
    onNavigateWorkout: () -> Unit,
    onNavigateBody3D: () -> Unit = {},
    onNavigateProfile: () -> Unit = {},
    onOpenAiCoach: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors
    val sp = ApexTheme.spacing

    if (state.isLoading && state.summary == null) {
        ApexLoadingView(message = "Loading your readiness telemetry...")
        return
    }

    val summary = state.summary
    val timeGreeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = sp.lg, vertical = sp.md)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        // Top Header: Avatar + Greeting + Notifications + Refresh
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onNavigateProfile),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val name = summary?.greetingName ?: "Athlete"
                val initials = name
                    .split(" ")
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                    .take(2)
                    .joinToString("")
                    .ifEmpty { "A" }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(c.aiPurple, c.intensityRed))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$timeGreeting,",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApexIconBadgeButton(
                    icon = Icons.Default.Notifications,
                    contentDescription = "Training notifications",
                    onClick = { viewModel.toggleNotifications(true) },
                    tone = if (state.notifications.isNotEmpty()) ApexTone.PURPLE else ApexTone.NEUTRAL,
                    badgeCount = state.notifications.size,
                )
                ApexIconBadgeButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh dashboard",
                    onClick = viewModel::refresh,
                    tone = ApexTone.NEUTRAL,
                    isSpinning = state.isLoading,
                )
            }
        }

        AnimatedVisibility(visible = state.errorMessage != null) {
            state.errorMessage?.let { msg ->
                ApexCard(tone = ApexTone.RED) {
                    Text(
                        text = "Sync Notice: $msg",
                        color = c.intensityRed,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        if (summary != null && !summary.onboardingCompleted) {
            ApexAnimatedEntrance(delayMillis = 30) {
                ApexCard(tone = ApexTone.AMBER) {
                    ApexStatusPill(text = "SETUP INCOMPLETE", tone = ApexTone.AMBER)
                    Text("Complete Fitness Profile", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Text(
                        "Add height, weight, goals, and equipment to calibrate BMI and recovery baselines.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    ApexPrimaryButton(
                        text = "Finish Setup",
                        onClick = onOpenOnboarding,
                        tone = ApexTone.AMBER,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (summary != null) {
            // Hero Card: Weekly Goal Ring + Today's Session + Streak
            ApexAnimatedEntrance(delayMillis = 40) {
                ApexCard(tone = ApexTone.GREEN) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val target = summary.weeklyFrequencyTarget.coerceAtLeast(1)
                        val progress = summary.weeklyWorkoutsCompleted.toFloat() / target.toFloat()
                        ApexProgressRing(
                            progress = progress,
                            centerLabel = "${summary.weeklyWorkoutsCompleted}/$target",
                            centerSubLabel = "this wk",
                            tone = ApexTone.GREEN,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ApexStatusPill(text = "TODAY'S SESSION", tone = ApexTone.GREEN)
                                ApexStatusPill(
                                    text = "${summary.trainingStreakDays}d",
                                    tone = ApexTone.RED,
                                    icon = Icons.Default.LocalFireDepartment,
                                )
                            }
                            Text(
                                text = summary.todaysWorkoutTitle ?: "Ready for an open training session",
                                style = MaterialTheme.typography.titleLarge,
                                color = c.textPrimary,
                            )
                        }
                    }

                    if (summary.recentlyTrainedMuscles.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            summary.recentlyTrainedMuscles.forEach { muscle ->
                                ApexStatusPill(text = muscle, tone = ApexTone.RED)
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    ApexPrimaryButton(
                        text = "Start Workout",
                        onClick = onNavigateWorkout,
                        tone = ApexTone.GREEN,
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 2x2 Real KPI Grid
            ApexAnimatedEntrance(delayMillis = 80) {
                Column(verticalArrangement = Arrangement.spacedBy(sp.md)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(sp.md), modifier = Modifier.fillMaxWidth()) {
                        ApexMetricTile(
                            title = "Weekly Volume",
                            value = "${summary.weeklyVolumeKg.toInt()} kg",
                            subtitle = state.trainingLoad?.let { "${it.currentWeek.totalWorkingSets} working sets logged" }
                                ?: "Total volume this week",
                            tone = ApexTone.RED,
                            icon = Icons.Default.FitnessCenter,
                            onClick = onNavigateWorkout,
                            modifier = Modifier.weight(1f),
                        )
                        ApexMetricTile(
                            title = "Body Weight",
                            value = summary.currentWeightKg?.let { "$it kg" } ?: "Not set",
                            subtitle = summary.weightChangeKg?.let {
                                val prefix = if (it >= 0) "+" else ""
                                "$prefix$it kg logged delta"
                            } ?: "Log in Profile to track",
                            tone = ApexTone.PURPLE,
                            icon = Icons.Default.MonitorWeight,
                            onClick = onNavigateProfile,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(sp.md), modifier = Modifier.fillMaxWidth()) {
                        ApexMetricTile(
                            title = "BMI Screening",
                            value = summary.latestBmi?.toString() ?: "—",
                            subtitle = summary.latestBmiCategory ?: "Set height & weight",
                            tone = ApexTone.NEUTRAL,
                            icon = Icons.Default.Speed,
                            onClick = onNavigateProfile,
                            modifier = Modifier.weight(1f),
                        )
                        ApexMetricTile(
                            title = "Active Streak",
                            value = "${summary.trainingStreakDays} days",
                            subtitle = "${summary.equipmentCount} equipment configured",
                            tone = ApexTone.GREEN,
                            icon = Icons.Default.LocalFireDepartment,
                            onClick = onNavigateWorkout,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Muscle Recovery & Readiness Snapshot Card
            val recoveryEstimates = state.muscleRecovery?.estimates.orEmpty()
            val readyCount = recoveryEstimates.count { it.dynamicStatus == "recovery_window_reached" }
            val recoveringCount = recoveryEstimates.count { it.dynamicStatus in setOf("recently_trained", "recovering") }
            ApexAnimatedEntrance(delayMillis = 120) {
                ApexCard(tone = ApexTone.NEUTRAL, onClick = onNavigateBody3D) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = c.aiPurple)
                            Text("Muscle Recovery & Readiness", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        }
                        ApexStatusPill(text = "3D MAP", tone = ApexTone.PURPLE)
                    }

                    if (recoveryEstimates.isEmpty()) {
                        Text(
                            text = "Complete a workout or run a readiness check to map muscle stimulus & recovery windows on the 3D anatomy model.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                    } else {
                        val readyFraction = (readyCount.toFloat() / recoveryEstimates.size.coerceAtLeast(1))
                        Text(
                            text = "$readyCount ready • $recoveringCount recovering",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                        ApexProgressBar(
                            progress = readyFraction,
                            tone = if (recoveringCount > readyCount) ApexTone.AMBER else ApexTone.GREEN,
                        )
                    }

                    if (summary.lowFrequencyMuscles.isNotEmpty()) {
                        Text(
                            text = "Needs focus (7d): ${summary.lowFrequencyMuscles.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.warningAmber,
                        )
                    }
                    ApexSecondaryButton(
                        text = "Inspect 3D Muscle Anatomy",
                        onClick = onNavigateBody3D,
                        tone = ApexTone.PURPLE,
                        icon = Icons.Default.AccessibilityNew,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Real Weekly Progress Bar Visualization
            val historyWeeks = state.trainingLoad?.history.orEmpty()
            if (historyWeeks.isNotEmpty()) {
                ApexCard(tone = ApexTone.NEUTRAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Weekly Volume Trend", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        state.trainingLoad?.let { load ->
                            ApexStatusPill(
                                text = if (load.spikeDetected) "SPIKE" else "${load.consistencyPct}% CONSISTENT",
                                tone = if (load.spikeDetected) ApexTone.RED else ApexTone.GREEN,
                            )
                        }
                    }
                    WeeklyMiniBarRow(weeks = historyWeeks.takeLast(6))
                }
            }

            // Recently Completed Workouts
            if (state.recentSessions.isNotEmpty()) {
                ApexCard(tone = ApexTone.NEUTRAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Recent Workouts", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        TextButton(onClick = onNavigateWorkout) {
                            Text("View All")
                        }
                    }
                    state.recentSessions.forEachIndexed { idx, s ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateWorkout)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.workoutDayNameSnapshot, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Text(
                                    "${s.startedAt.take(10)} • ${s.totalCompletedSets} sets • ${s.durationSec / 60}m",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                            }
                            ApexStatusPill(
                                text = "${s.totalVolumeKg.toInt()} kg",
                                tone = ApexTone.GREEN,
                            )
                        }
                        if (idx < state.recentSessions.lastIndex) {
                            HorizontalDivider(color = c.borderSubtle)
                        }
                    }
                }
            }

            // AI Fitness Coach CTA Card
            ApexCard(tone = ApexTone.PURPLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ApexStatusPill(text = "AI COACH", tone = ApexTone.PURPLE, icon = Icons.Default.AutoAwesome)
                }
                Text("AI Fitness Coach & Planner", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    text = if (summary.aiSuggestionsAvailable) {
                        "Generate recovery-aware sessions, check neglected muscles, and query your real workout history."
                    } else {
                        "AI coaching service is currently offline in this environment."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                ApexPrimaryButton(
                    text = "Open AI Coach & Recommendations",
                    onClick = onOpenAiCoach,
                    tone = ApexTone.PURPLE,
                    icon = Icons.Default.AutoAwesome,
                    enabled = summary.aiSuggestionsAvailable,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Footer Status & Disclaimer
            ApexCard(tone = ApexTone.NEUTRAL) {
                Text("Telemetry Status", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(summary.statusNote, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                if (summary.bmiDisclaimer.isNotBlank()) {
                    Text(summary.bmiDisclaimer, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
            Spacer(Modifier.height(sp.lg))
        }
    }

    if (state.showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.toggleNotifications(false) },
            containerColor = c.surface,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
            title = { Text("Training Notifications") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.notifications.isEmpty()) {
                        Text("You're all caught up! No recovery warnings or pending sync alerts.")
                    } else {
                        state.notifications.forEach { item ->
                            ApexCard(tone = item.tone) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Text(item.message, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.toggleNotifications(false) }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun WeeklyMiniBarRow(weeks: List<WeeklyTrainingLoadDto>) {
    val c = ApexTheme.colors
    val maxVol = (weeks.maxOfOrNull { it.totalVolumeKg } ?: 1.0).coerceAtLeast(1.0)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .horizontalScroll(rememberScrollState())
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        weeks.forEachIndexed { idx, w ->
            val targetFraction = (w.totalVolumeKg / maxVol).toFloat().coerceIn(0.08f, 1f)
            val animatedFrac by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
                label = "wkBar$idx",
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.fillMaxHeight(),
            ) {
                Text(
                    text = "${w.totalVolumeKg.toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 64.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animatedFrac)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        if (idx == weeks.lastIndex) c.progressGreen else c.aiPurple,
                                        (if (idx == weeks.lastIndex) c.progressGreen else c.aiPurple).copy(alpha = 0.55f),
                                    )
                                )
                            ),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = w.weekStartDate.takeLast(5),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
            }
        }
    }
}
