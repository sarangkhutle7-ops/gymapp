package com.gymapp.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexAnimatedEntrance
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexProgressBar
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexScreenBackdrop
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.domain.BmiCalculator
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    viewModel: AuthViewModel,
    onCompleted: () -> Unit,
) {
    val state by viewModel.onboardingState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors
    val sp = ApexTheme.spacing

    LaunchedEffect(Unit) {
        viewModel.loadEquipmentOptions()
    }

    val liveBmi = run {
        val h = state.heightCmText.toDoubleOrNull()
        val w = state.weightKgText.toDoubleOrNull()
        if (h != null && w != null) BmiCalculator.calculate(w, h) else null
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = c.textPrimary,
    ) { padding ->
        ApexScreenBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = sp.lg, vertical = sp.md)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(sp.md),
            ) {
                ApexAnimatedEntrance(delayMillis = 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ApexStatusPill(text = "ATHLETE CALIBRATION", tone = ApexTone.PURPLE)
                        Text("Set Up Your Fitness Profile", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                        Text(
                            "Personalizes recovery baselines, training frequency, available equipment, and BMI metrics.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                    }
                }

                ApexAnimatedEntrance(delayMillis = 50) {
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = c.aiPurple)
                            Text("Body Biometrics", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = state.ageText,
                                onValueChange = { v -> viewModel.updateOnboarding { it.copy(ageText = v) } },
                                label = { Text("Age") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(ApexRadius.Input),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = state.gender,
                                onValueChange = { v -> viewModel.updateOnboarding { it.copy(gender = v) } },
                                label = { Text("Gender (opt)") },
                                shape = RoundedCornerShape(ApexRadius.Input),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = state.heightCmText,
                                onValueChange = { v -> viewModel.updateOnboarding { it.copy(heightCmText = v) } },
                                label = { Text("Height (cm)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(ApexRadius.Input),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = state.weightKgText,
                                onValueChange = { v -> viewModel.updateOnboarding { it.copy(weightKgText = v) } },
                                label = { Text("Weight (kg)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(ApexRadius.Input),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = liveBmi != null) {
                    liveBmi?.let { bmiRes ->
                        ApexCard(tone = ApexTone.GREEN) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Live BMI Screening", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                ApexStatusPill(text = "${bmiRes.bmi} • ${bmiRes.category}", tone = ApexTone.GREEN)
                            }
                            ApexProgressBar(
                                progress = ((bmiRes.bmi - 15.0) / 25.0).toFloat(),
                                tone = ApexTone.GREEN,
                            )
                            Text(
                                bmiRes.disclaimer,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                }

                ApexCard(tone = ApexTone.NEUTRAL) {
                    Text("Experience Level", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("beginner", "intermediate", "advanced").forEach { level ->
                            FilterChip(
                                selected = state.experienceLevel == level,
                                onClick = { viewModel.updateOnboarding { it.copy(experienceLevel = level) } },
                                label = { Text(level.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Primary Goal", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "muscle_gain" to "Muscle Gain",
                            "fat_loss" to "Fat Loss",
                            "strength_development" to "Strength",
                            "general_fitness" to "General Fitness",
                            "endurance" to "Endurance",
                            "fitness_maintenance" to "Maintenance",
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = state.primaryGoal == key,
                                onClick = { viewModel.updateOnboarding { it.copy(primaryGoal = key) } },
                                label = { Text(label) },
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Workout Location", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("gym" to "Commercial Gym", "home" to "Home", "both" to "Both").forEach { (key, label) ->
                            FilterChip(
                                selected = state.workoutLocation == key,
                                onClick = { viewModel.updateOnboarding { it.copy(workoutLocation = key) } },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                ApexCard(tone = ApexTone.PURPLE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = c.aiPurple)
                        Text(
                            "Weekly Frequency: ${state.weeklyFrequency} days/week",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.textPrimary,
                        )
                    }
                    Slider(
                        value = state.weeklyFrequency.toFloat(),
                        onValueChange = { v -> viewModel.updateOnboarding { it.copy(weeklyFrequency = v.roundToInt()) } },
                        valueRange = 1f..7f,
                        steps = 5,
                    )
                    OutlinedTextField(
                        value = state.durationMinText,
                        onValueChange = { v -> viewModel.updateOnboarding { it.copy(durationMinText = v) } },
                        label = { Text("Preferred Workout Duration (minutes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(ApexRadius.Input),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (state.availableEquipment.isNotEmpty()) {
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = c.progressGreen)
                            Text(
                                "Available Equipment (${state.selectedEquipmentSlugs.size} selected)",
                                style = MaterialTheme.typography.titleMedium,
                                color = c.textPrimary,
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.availableEquipment.forEach { eq ->
                                FilterChip(
                                    selected = eq.slug in state.selectedEquipmentSlugs,
                                    onClick = { viewModel.toggleEquipment(eq.slug) },
                                    label = { Text(eq.name) },
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = state.errorMessage != null) {
                    state.errorMessage?.let { msg ->
                        ApexCard(tone = ApexTone.RED) {
                            Text(msg, color = c.intensityRed, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                ApexPrimaryButton(
                    text = "Complete Setup",
                    onClick = { viewModel.saveOnboarding(onCompleted) },
                    tone = ApexTone.GREEN,
                    icon = Icons.Default.CheckCircle,
                    enabled = !state.isSaving,
                    isLoading = state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(sp.lg))
            }
        }
    }
}
