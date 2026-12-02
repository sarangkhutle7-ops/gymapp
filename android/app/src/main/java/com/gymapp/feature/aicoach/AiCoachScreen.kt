package com.gymapp.feature.aicoach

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone

@Composable
fun AiCoachSheetContent(
    onClose: () -> Unit,
    viewModel: AiCoachViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val c = ApexTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                ApexStatusPill(text = "AI WORKOUT INTELLIGENCE", tone = ApexTone.PURPLE)
                Spacer(Modifier.height(4.dp))
                Text("AI Fitness Coach", style = MaterialTheme.typography.headlineMedium)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close AI Coach")
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("Coach Chat", "Smart Suggestions").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                ) {
                    Text(label)
                }
            }
        }

        if (state.errorMessage != null) {
            ApexCard(tone = ApexTone.RED) {
                Text(state.errorMessage!!, color = c.intensityRed)
            }
        }

        if (tab == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.suggestedQuestions.forEach { q ->
                    AssistChip(onClick = { viewModel.sendMessage(q) }, label = { Text(q) })
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        ApexCard(tone = ApexTone.PURPLE) {
                            Text(
                                "Ask anything about your workouts, recovery windows, neglected muscles, progression, or equipment alternatives. Responses use only your verified backend telemetry.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(state.messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    ApexCard(tone = if (isUser) ApexTone.PURPLE else ApexTone.NEUTRAL) {
                        Text(
                            if (isUser) "You" else "AI Coach (${msg.providerUsed ?: "assistant"})",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isUser) c.aiPurple else c.progressGreen,
                        )
                        Text(msg.content, style = MaterialTheme.typography.bodyLarge)
                        if (msg.citations.isNotEmpty()) {
                            Text(
                                "Refs: ${msg.citations.joinToString(" | ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.inputMessage,
                    onValueChange = viewModel::updateInput,
                    label = { Text("Ask AI Coach...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.sendMessage() }, enabled = !state.isSending) {
                    if (state.isSending) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = c.aiPurple)
                }
            }
        } else {
            Button(
                onClick = viewModel::generateRecommendation,
                enabled = !state.isGeneratingRec,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.aiPurple, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (state.isGeneratingRec) "Analyzing History..." else "Generate Recovery-Aware Plan",
                    fontWeight = FontWeight.SemiBold,
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.recommendations, key = { it.id }) { item ->
                    val rec = item.recommendation
                    ApexCard(tone = ApexTone.PURPLE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ApexStatusPill(text = item.providerUsed.uppercase(), tone = ApexTone.PURPLE)
                        }
                        Text(rec.headline, style = MaterialTheme.typography.titleMedium)
                        Text(rec.summary, style = MaterialTheme.typography.bodyMedium)
                        if (rec.avoidMuscles.isNotEmpty()) {
                            ApexStatusPill(
                                text = "Avoiding (Pain/Readiness): ${rec.avoidMuscles.joinToString(", ")}",
                                tone = ApexTone.RED,
                            )
                        }
                        rec.suggestedExercises.forEach { ex ->
                            Text(
                                "• ${ex.exerciseName} (${ex.targetSets} × ${ex.targetReps}) — ${ex.rationale}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.progressGreen,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
