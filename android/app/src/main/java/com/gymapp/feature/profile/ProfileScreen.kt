package com.gymapp.feature.profile

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.BuildConfig
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.core.designsystem.AppThemeMode

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onEditOnboarding: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val serverUrl by viewModel.debugServerUrl.collectAsStateWithLifecycle()
    val profile = state.profile
    val c = ApexTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ApexSectionHeader(
            title = "Profile & Settings",
            subtitle = "Body metrics, appearance & developer endpoint controls",
        )

        if (profile != null) {
            ApexCard(tone = ApexTone.PURPLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, style = MaterialTheme.typography.titleLarge)
                        Text(profile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ApexStatusPill(text = profile.experienceLevel.uppercase(), tone = ApexTone.PURPLE)
                }
                Spacer(Modifier.height(4.dp))
                Text("Goal: ${profile.primaryGoal ?: "Not set"} • Location: ${profile.workoutLocation}")
                Text("Schedule: ${profile.weeklyFrequency} days/wk (${profile.preferredDurationMin} min)")
                Text("Height: ${profile.heightCm ?: "—"} cm • Weight: ${profile.currentWeightKg ?: "—"} kg")
                if (profile.bmi != null) {
                    Text(
                        "BMI: ${profile.bmi} (${profile.bmiCategory})",
                        color = c.progressGreen,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onEditOnboarding,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Edit Profile & Equipment")
                }
            }
        }

        ApexCard(tone = ApexTone.NEUTRAL) {
            Text("Log Weight & Measurements", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = state.weightInput,
                onValueChange = viewModel::updateWeightInput,
                label = { Text("Weight (kg)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.bodyFatInput,
                    onValueChange = viewModel::updateBodyFatInput,
                    label = { Text("Body Fat % (opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = state.waistInput,
                    onValueChange = viewModel::updateWaistInput,
                    label = { Text("Waist cm (opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }
            if (state.bodyFatInput.isNotBlank()) {
                OutlinedTextField(
                    value = state.bodyFatMethodInput,
                    onValueChange = viewModel::updateBodyFatMethod,
                    label = { Text("Body Fat Measurement Method") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.errorMessage != null) {
                Text(state.errorMessage!!, color = c.intensityRed)
            }
            Button(
                onClick = viewModel::logMeasurement,
                enabled = !state.isSavingMeasurement,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.progressGreen, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.isSavingMeasurement) "Saving..." else "Save Measurement", fontWeight = FontWeight.SemiBold)
            }
        }

        ApexCard(tone = ApexTone.NEUTRAL) {
            Text("Weight & BMI History", style = MaterialTheme.typography.titleMedium)
            if (state.measurements.isEmpty()) {
                Text("No body measurements logged yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                state.measurements.take(10).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.recordedAt.take(10), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${item.weightKg} kg • BMI ${item.bmi ?: "—"} (${item.bmiCategory ?: "—"})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.progressGreen,
                        )
                    }
                    HorizontalDivider(color = c.borderSubtle)
                }
            }
        }

        // Theme Mode: Dark / Light / System
        ApexCard(tone = ApexTone.NEUTRAL) {
            Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose deep charcoal Dark mode, clean Light mode, or follow Android System.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AppThemeMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = AppThemeMode.entries.size,
                        ),
                    ) {
                        Text(mode.label, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                HorizontalDivider(color = c.borderSubtle)
                Text("Debug Backend Server URL", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = viewModel::setDebugServerUrl,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "Cloud HTTPS" to BuildConfig.CLOUD_API_BASE_URL,
                        "Phone ADB" to "http://127.0.0.1:8000/",
                        "Emulator" to "http://10.0.2.2:8000/",
                        "Wi-Fi LAN" to "http://192.168.1.8:8000/",
                    ).forEach { (label, url) ->
                        FilterChip(
                            selected = serverUrl == url,
                            onClick = { viewModel.setDebugServerUrl(url) },
                            label = { Text(label) },
                        )
                    }
                }
            }

            HorizontalDivider(color = c.borderSubtle)
            OutlinedButton(
                onClick = { viewModel.toggleLicensesDialog(true) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("About & Asset Attributions")
            }
            Button(
                onClick = viewModel::logout,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.intensityRed, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Sign Out", fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (state.showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.toggleLicensesDialog(false) },
            title = { Text("About & Asset Licensing") },
            text = {
                Text(
                    "• Exercise Dataset: free-exercise-db (Public Domain / Unlicense)\n" +
                        "• 3D Anatomy: Z-Anatomy - The libre 3D atlas of anatomy (CC-BY-SA 4.0) & BodyParts3D - DBCLS (CC-BY-SA 2.1 Japan)\n" +
                        "• 3D Engine: Three.js (MIT) & Draco Compression (Apache 2.0)\n" +
                        "• Security: JWT + Tink AES-256-GCM + Android Keystore"
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.toggleLicensesDialog(false) }) {
                    Text("Close")
                }
            },
        )
    }
}
