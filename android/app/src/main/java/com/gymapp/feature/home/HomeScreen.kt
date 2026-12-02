package com.gymapp.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexMetricTile
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenOnboarding: () -> Unit,
    onNavigateWorkout: () -> Unit,
    onOpenAiCoach: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors

    if (state.isLoading && state.summary == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val summary = state.summary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ApexSectionHeader(
            title = "Hello, ${summary?.greetingName ?: "Athlete"}",
            subtitle = "Training readiness & recovery snapshot",
            trailing = {
                OutlinedButton(onClick = viewModel::refresh, shape = RoundedCornerShape(12.dp)) {
                    Text("Refresh", maxLines = 1, softWrap = false)
                }
            },
        )

        if (state.errorMessage != null) {
            ApexCard(tone = ApexTone.RED) {
                Text(
                    text = "Sync Alert: ${state.errorMessage}",
                    color = c.intensityRed,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (summary != null && !summary.onboardingCompleted) {
            ApexCard(tone = ApexTone.AMBER) {
                ApexStatusPill(text = "Setup Incomplete", tone = ApexTone.AMBER)
                Text("Complete Fitness Profile", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Add height, weight, goals, and available equipment to compute BMI and personalize splits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onOpenOnboarding,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Finish Setup")
                }
            }
        }

        if (summary != null) {
            // Today's Training Hero Card (Green = progress / active session CTA)
            ApexCard(tone = ApexTone.GREEN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ApexStatusPill(text = "TODAY'S SESSION", tone = ApexTone.GREEN)
                    Text(
                        text = "${summary.weeklyWorkoutsCompleted}/${summary.weeklyFrequencyTarget} this week",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.progressGreen,
                    )
                }
                Text(
                    text = summary.todaysWorkoutTitle ?: "Ready for an open training session",
                    style = MaterialTheme.typography.titleLarge,
                )
                if (summary.recentlyTrainedMuscles.isNotEmpty()) {
                    Text(
                        text = "Activated (7d): ${summary.recentlyTrainedMuscles.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.intensityRed,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onNavigateWorkout,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.progressGreen,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text("Start Workout", fontWeight = FontWeight.SemiBold)
                }
            }

            // 2x2 Semantic Metric Grid
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile(
                    title = "Current Weight",
                    value = summary.currentWeightKg?.let { "$it kg" } ?: "Not set",
                    subtitle = summary.weightChangeKg?.let {
                        val prefix = if (it >= 0) "+" else ""
                        "$prefix$it kg logged delta"
                    } ?: "Log measurements to track",
                    tone = ApexTone.PURPLE,
                    modifier = Modifier.weight(1f),
                )
                ApexMetricTile(
                    title = "BMI Screening",
                    value = summary.latestBmi?.toString() ?: "—",
                    subtitle = summary.latestBmiCategory ?: "Set height & weight",
                    tone = ApexTone.NEUTRAL,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile(
                    title = "Weekly Progress",
                    value = "${summary.weeklyWorkoutsCompleted} / ${summary.weeklyFrequencyTarget}",
                    subtitle = "Streak: ${summary.trainingStreakDays} days",
                    tone = ApexTone.GREEN,
                    modifier = Modifier.weight(1f),
                )
                ApexMetricTile(
                    title = "Weekly Volume",
                    value = "${summary.weeklyVolumeKg.toInt()} kg",
                    subtitle = "Equipment: ${summary.equipmentCount} selected",
                    tone = ApexTone.RED,
                    modifier = Modifier.weight(1f),
                )
            }

            // AI Features & Analytics Card (Purple = AI & Premium Intelligence)
            ApexCard(tone = ApexTone.PURPLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ApexStatusPill(text = "AI COACH", tone = ApexTone.PURPLE)
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = c.aiPurple)
                }
                Text("AI Fitness Coach & Planner", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (summary.aiSuggestionsAvailable) {
                        "Generate recovery-aware sessions, check neglected muscles, and query your real workout history."
                    } else {
                        "AI coaching service is currently offline in this environment."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onOpenAiCoach,
                    enabled = summary.aiSuggestionsAvailable,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.aiPurple,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open AI Coach & Recommendations", fontWeight = FontWeight.SemiBold)
                }
            }

            ApexCard(tone = ApexTone.NEUTRAL) {
                Text("System Status", style = MaterialTheme.typography.titleMedium)
                Text(
                    summary.statusNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    summary.bmiDisclaimer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
