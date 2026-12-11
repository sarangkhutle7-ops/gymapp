package com.gymapp.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.BuildConfig
import com.gymapp.core.designsystem.ApexAnimatedEntrance
import com.gymapp.core.designsystem.ApexBrandMark
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexRadius
import com.gymapp.core.designsystem.ApexScreenBackdrop
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val state by viewModel.authState.collectAsStateWithLifecycle()
    val serverUrl by viewModel.debugServerUrl.collectAsStateWithLifecycle()
    var showPassword by remember { mutableStateOf(false) }
    val c = ApexTheme.colors
    val sp = ApexTheme.spacing

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = c.textPrimary,
    ) { padding ->
        ApexScreenBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = sp.xl, vertical = sp.lg)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                ApexAnimatedEntrance(delayMillis = 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(sp.sm)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(sp.md),
                        ) {
                            ApexBrandMark(size = 54.dp)
                            Column {
                                ApexStatusPill(text = "3D MUSCLE & AI COACH", tone = ApexTone.PURPLE)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "ApexMuscle",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = c.textPrimary,
                                )
                            }
                        }
                        Text(
                            text = "Precision muscular anatomy, recovery intelligence & progressive overload tracking.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(sp.xl))

                ApexAnimatedEntrance(delayMillis = 60) {
                    ApexCard(tone = ApexTone.PURPLE) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(false to "Sign In", true to "Create Account").forEachIndexed { idx, (regMode, label) ->
                                SegmentedButton(
                                    selected = state.isRegisterMode == regMode,
                                    onClick = {
                                        if (state.isRegisterMode != regMode) viewModel.toggleAuthMode()
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                ) {
                                    Text(label, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        Spacer(Modifier.height(sp.xs))
                        Text(
                            text = if (state.isRegisterMode) "Create Athlete Account" else "Welcome Back, Athlete",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary,
                        )

                        AnimatedVisibility(
                            visible = state.isRegisterMode,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                Spacer(Modifier.height(sp.xs))
                                OutlinedTextField(
                                    value = state.name,
                                    onValueChange = viewModel::updateName,
                                    label = { Text("Full Name") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(ApexRadius.Input),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.email,
                            onValueChange = viewModel::updateEmail,
                            label = { Text("Email Address") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            shape = RoundedCornerShape(ApexRadius.Input),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = state.password,
                            onValueChange = viewModel::updatePassword,
                            label = { Text("Password (8+ characters)") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password",
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            shape = RoundedCornerShape(ApexRadius.Input),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        AnimatedVisibility(visible = state.errorMessage != null) {
                            state.errorMessage?.let { msg ->
                                ApexCard(tone = ApexTone.RED) {
                                    Text(
                                        text = msg,
                                        color = c.intensityRed,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(sp.xs))
                        ApexPrimaryButton(
                            text = if (state.isRegisterMode) "Create Account" else "Sign In",
                            onClick = viewModel::submitAuth,
                            tone = ApexTone.PURPLE,
                            icon = if (state.isRegisterMode) Icons.Default.PersonAdd else Icons.AutoMirrored.Filled.Login,
                            enabled = !state.isLoading,
                            isLoading = state.isLoading,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (BuildConfig.DEBUG) {
                    Spacer(Modifier.height(sp.lg))
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Cloud, contentDescription = null, tint = c.aiPurple)
                            Text("Server Endpoint (Debug)", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        }
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = viewModel::setDebugServerUrl,
                            singleLine = true,
                            shape = RoundedCornerShape(ApexRadius.Input),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                }
            }
        }
    }
}
