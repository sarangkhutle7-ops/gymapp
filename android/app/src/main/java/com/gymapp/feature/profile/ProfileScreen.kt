package com.gymapp.feature.profile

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.BuildConfig
import com.gymapp.core.designsystem.ApexAnimatedEntrance
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexIconBadgeButton
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexProgressBar
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexSecondaryButton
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
    val sp = ApexTheme.spacing

    if (state.isLoading && profile == null) {
        ApexLoadingView(message = "Loading athlete profile...")
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = sp.lg, vertical = sp.md)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(sp.md),
    ) {
        ApexSectionHeader(
            title = "Profile & Settings",
            subtitle = "Biometrics, appearance & cloud sync controls",
            trailing = {
                ApexIconBadgeButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh profile",
                    onClick = viewModel::refresh,
                    tone = ApexTone.PURPLE,
                    isSpinning = state.isLoading,
                )
            },
        )

        if (profile != null) {
            ApexAnimatedEntrance(delayMillis = 0) {
                ApexCard(tone = ApexTone.PURPLE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val initials = profile.name
                            .split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                            .take(2)
                            .joinToString("")
                            .ifEmpty { "A" }
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(c.aiPurple, c.intensityRed))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                            Text(profile.email, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                        ApexStatusPill(text = profile.experienceLevel.uppercase(), tone = ApexTone.PURPLE)
                    }

                    HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Goal & Location", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                            Text(
                                "${(profile.primaryGoal ?: "General").replace("_", " ")} • ${profile.workoutLocation}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textPrimary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Schedule", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                            Text(
                                "${profile.weeklyFrequency} d/wk • ${profile.preferredDurationMin}m",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textPrimary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Height: ${profile.heightCm ?: "—"} cm • Weight: ${profile.currentWeightKg ?: "—"} kg",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                        if (profile.bmi != null) {
                            ApexStatusPill(
                                text = "BMI ${profile.bmi} (${profile.bmiCategory})",
                                tone = ApexTone.GREEN,
                            )
                        }
                    }
                    if (profile.bmi != null) {
                        ApexProgressBar(
                            progress = ((profile.bmi - 15.0) / 25.0).toFloat(),
                            tone = ApexTone.GREEN,
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    ApexSecondaryButton(
                        text = "Edit Profile & Equipment",
                        onClick = onEditOnboarding,
                        tone = ApexTone.PURPLE,
                        icon = Icons.Default.Tune,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        ApexAnimatedEntrance(delayMillis = 50) {
            ApexCard(tone = ApexTone.NEUTRAL) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = c.progressGreen)
                    Text("Log Weight & Measurements", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                }
                OutlinedTextField(
                    value = state.weightInput,
                    onValueChange = viewModel::updateWeightInput,
                    label = { Text("Weight (kg)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(ApexRadius.Input),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = state.bodyFatInput,
                        onValueChange = viewModel::updateBodyFatInput,
                        label = { Text("Body Fat % (opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(ApexRadius.Input),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = state.waistInput,
                        onValueChange = viewModel::updateWaistInput,
                        label = { Text("Waist cm (opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(ApexRadius.Input),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.bodyFatInput.isNotBlank()) {
                    OutlinedTextField(
                        value = state.bodyFatMethodInput,
                        onValueChange = viewModel::updateBodyFatMethod,
                        label = { Text("Body Fat Measurement Method") },
                        shape = RoundedCornerShape(ApexRadius.Input),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.errorMessage != null) {
                    Text(state.errorMessage!!, color = c.intensityRed, style = MaterialTheme.typography.bodySmall)
                }
                ApexPrimaryButton(
                    text = if (state.isSavingMeasurement) "Saving..." else "Save Measurement",
                    onClick = viewModel::logMeasurement,
                    tone = ApexTone.GREEN,
                    icon = Icons.Default.Save,
                    enabled = !state.isSavingMeasurement,
                    isLoading = state.isSavingMeasurement,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        ApexCard(tone = ApexTone.NEUTRAL) {
            Text("Weight & BMI History", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            if (state.measurements.isEmpty()) {
                Text("No body measurements logged yet.", color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
            } else {
                state.measurements.take(10).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.recordedAt.take(10), style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                        Text(
                            "${item.weightKg} kg • BMI ${item.bmi ?: "—"} (${item.bmiCategory ?: "—"})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.progressGreen,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    HorizontalDivider(color = c.borderSubtle)
                }
            }
        }

        // Theme Mode: Dark / Light / System
        ApexCard(tone = ApexTone.NEUTRAL) {
            Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(
                "Switch smoothly between deep charcoal Dark mode, bright Light mode, or System default.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AppThemeMode.entries.forEachIndexed { idx, mode ->
                    val icon = when (mode) {
                        AppThemeMode.DARK -> Icons.Default.DarkMode
                        AppThemeMode.LIGHT -> Icons.Default.LightMode
                        AppThemeMode.SYSTEM -> Icons.Default.SettingsBrightness
                    }
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = AppThemeMode.entries.size,
                        ),
                        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    ) {
                        Text(mode.label, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Cloud, contentDescription = null, tint = c.aiPurple, modifier = Modifier.size(18.dp))
                    Text("Debug Backend Server URL", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                }
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = viewModel::setDebugServerUrl,
                    singleLine = true,
                    shape = RoundedCornerShape(ApexRadius.Input),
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

            HorizontalDivider(color = c.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))
            ApexSecondaryButton(
                text = "About & Asset Attributions",
                onClick = { viewModel.toggleLicensesDialog(true) },
                icon = Icons.Default.Info,
                modifier = Modifier.fillMaxWidth(),
            )
            ApexPrimaryButton(
                text = "Sign Out",
                onClick = viewModel::logout,
                tone = ApexTone.RED,
                icon = Icons.AutoMirrored.Filled.Logout,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(sp.lg))
    }

    if (state.showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.toggleLicensesDialog(false) },
            containerColor = c.surface,
            titleContentColor = c.textPrimary,
            textContentColor = c.textSecondary,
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
