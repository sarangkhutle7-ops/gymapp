package com.gymapp.feature.auth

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexCard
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

    LaunchedEffect(Unit) {
        viewModel.loadEquipmentOptions()
    }

    val liveBmi = run {
        val h = state.heightCmText.toDoubleOrNull()
        val w = state.weightKgText.toDoubleOrNull()
        if (h != null && w != null) BmiCalculator.calculate(w, h) else null
    }

    Scaffold(containerColor = Color.Transparent) { padding ->
        ApexScreenBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ApexStatusPill(text = "Athlete Calibration", tone = ApexTone.PURPLE)
                Text("Set Up Your Fitness Profile", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Personalizes recovery baselines, training frequency, equipment availability, and BMI metrics.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                ApexCard(tone = ApexTone.NEUTRAL) {
                    Text("Body Biometrics", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = state.ageText,
                            onValueChange = { v -> viewModel.updateOnboarding { it.copy(ageText = v) } },
                            label = { Text("Age") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = state.gender,
                            onValueChange = { v -> viewModel.updateOnboarding { it.copy(gender = v) } },
                            label = { Text("Gender (opt)") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = state.heightCmText,
                            onValueChange = { v -> viewModel.updateOnboarding { it.copy(heightCmText = v) } },
                            label = { Text("Height (cm)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = state.weightKgText,
                            onValueChange = { v -> viewModel.updateOnboarding { it.copy(weightKgText = v) } },
                            label = { Text("Weight (kg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (liveBmi != null) {
                    ApexCard(tone = ApexTone.GREEN) {
                        Text(
                            "BMI Screening: ${liveBmi.bmi} (${liveBmi.category})",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.progressGreen,
                        )
                        Text(
                            liveBmi.disclaimer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                ApexCard(tone = ApexTone.NEUTRAL) {
                    Text("Experience Level", style = MaterialTheme.typography.titleMedium)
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
                    Text("Primary Goal", style = MaterialTheme.typography.titleMedium)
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
                    Text("Workout Location", style = MaterialTheme.typography.titleMedium)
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
                    Text("Weekly Frequency: ${state.weeklyFrequency} days/week", style = MaterialTheme.typography.titleMedium)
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
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (state.availableEquipment.isNotEmpty()) {
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Text("Available Equipment", style = MaterialTheme.typography.titleMedium)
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

                if (state.errorMessage != null) {
                    ApexCard(tone = ApexTone.RED) {
                        Text(state.errorMessage!!, color = c.intensityRed)
                    }
                }

                Button(
                    onClick = { viewModel.saveOnboarding(onCompleted) },
                    enabled = !state.isSaving,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.progressGreen, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp), color = Color.White)
                    } else {
                        Text("Complete Setup", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
