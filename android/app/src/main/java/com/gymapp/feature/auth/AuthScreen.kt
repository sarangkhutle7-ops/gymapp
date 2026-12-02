package com.gymapp.feature.auth

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.BuildConfig
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexScreenBackdrop
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val state by viewModel.authState.collectAsStateWithLifecycle()
    val serverUrl by viewModel.debugServerUrl.collectAsStateWithLifecycle()
    val c = ApexTheme.colors

    Scaffold(containerColor = Color.Transparent) { padding ->
        ApexScreenBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                ApexStatusPill(text = "3D Muscle & AI Platform", tone = ApexTone.PURPLE)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ApexMuscle",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Precision anatomy, recovery intelligence & progressive overload.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))

                ApexCard(tone = ApexTone.PURPLE) {
                    Text(
                        text = if (state.isRegisterMode) "Create Athlete Account" else "Welcome Back",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Spacer(Modifier.height(8.dp))

                    if (state.isRegisterMode) {
                        OutlinedTextField(
                            value = state.name,
                            onValueChange = viewModel::updateName,
                            label = { Text("Full Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                    }

                    OutlinedTextField(
                        value = state.email,
                        onValueChange = viewModel::updateEmail,
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = state.password,
                        onValueChange = viewModel::updatePassword,
                        label = { Text("Password (8+ characters)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (state.errorMessage != null) {
                        Spacer(Modifier.height(6.dp))
                        ApexCard(tone = ApexTone.RED) {
                            Text(
                                text = state.errorMessage!!,
                                color = c.intensityRed,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = viewModel::submitAuth,
                        enabled = !state.isLoading,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.aiPurple,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp), color = Color.White)
                        } else {
                            Text(
                                if (state.isRegisterMode) "Create Account" else "Sign In",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    TextButton(
                        onClick = viewModel::toggleAuthMode,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (state.isRegisterMode) {
                                "Already have an account? Sign In"
                            } else {
                                "New here? Create an account"
                            }
                        )
                    }
                }

                if (BuildConfig.DEBUG) {
                    Spacer(Modifier.height(16.dp))
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Text("Debug Server Endpoint", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = viewModel::setDebugServerUrl,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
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
