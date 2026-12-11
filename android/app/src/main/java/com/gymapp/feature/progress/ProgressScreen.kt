package com.gymapp.feature.progress

import android.graphics.Color as AndroidColor
import android.graphics.drawable.GradientDrawable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.gymapp.core.designsystem.ApexCard
import com.gymapp.core.designsystem.ApexIconBadgeButton
import com.gymapp.core.designsystem.ApexLoadingView
import com.gymapp.core.designsystem.ApexPrimaryButton
import com.gymapp.core.designsystem.ApexSectionHeader
import com.gymapp.core.designsystem.ApexStatusPill
import com.gymapp.core.designsystem.ApexTheme
import com.gymapp.core.designsystem.ApexTone
import com.gymapp.data.remote.dto.ExerciseProgressionResponseDto
import com.gymapp.data.remote.dto.MonthlyReportDto
import com.gymapp.data.remote.dto.MuscleBalanceResponseDto
import com.gymapp.data.remote.dto.ProgressionPointDto
import com.gymapp.data.remote.dto.TrainingLoadResponseDto
import com.gymapp.data.remote.dto.WeeklyReportDto
import com.gymapp.data.remote.dto.WeeklyTrainingLoadDto

@Composable
fun ProgressScreen(
    onOpenAiCoach: () -> Unit = {},
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = ApexTheme.colors
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexSectionHeader(
            title = "Progress & Analytics",
            subtitle = "Overload curves, symmetry logs, systemic fatigue & reports",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            trailing = {
                ApexIconBadgeButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh analytics",
                    onClick = viewModel::refresh,
                    isSpinning = state.isLoading,
                )
            },
        )

        val segColors = SegmentedButtonDefaults.colors(
            activeContainerColor = c.aiPurple.copy(alpha = 0.16f),
            activeContentColor = c.aiPurple,
            inactiveContainerColor = c.surface,
            inactiveContentColor = c.textSecondary,
            activeBorderColor = c.aiPurple.copy(alpha = 0.45f),
            inactiveBorderColor = c.borderSubtle,
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            listOf("Overload", "Balance", "Load", "Reports").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 4),
                    colors = segColors,
                ) {
                    Text(label, maxLines = 1, softWrap = false)
                }
            }
        }

        if (state.isLoading && state.progression == null && state.balance == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ApexLoadingView(message = "Loading progress & analytics...")
            }
            return
        }

        when (subTab) {
            0 -> OverloadTabContent(state = state, onSelectExercise = viewModel::selectExercise)
            1 -> BalanceTabContent(balance = state.balance, days = state.balanceDays, onSelectDays = viewModel::selectBalanceDays)
            2 -> TrainingLoadTabContent(load = state.trainingLoad)
            else -> ReportsTabContent(
                weekly = state.weeklyReport,
                monthly = state.monthlyReport,
                days = state.reportDays,
                onSelectDays = viewModel::selectReportDays,
                onOpenAiCoach = onOpenAiCoach,
            )
        }
    }
}

@Composable
private fun OverloadTabContent(
    state: ProgressUiState,
    onSelectExercise: (String) -> Unit,
) {
    val c = ApexTheme.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Select Exercise", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.exercises.forEach { ex ->
                    FilterChip(
                        selected = state.selectedExerciseId == ex.id,
                        onClick = { onSelectExercise(ex.id) },
                        label = { Text(ex.name) },
                    )
                }
            }
        }

        val prog: ExerciseProgressionResponseDto? = state.progression
        if (prog != null) {
            item {
                val positiveTrend = prog.latestTrend.lowercase() in setOf("increasing", "improving", "up", "stable")
                val trendTone = if (positiveTrend) ApexTone.GREEN else ApexTone.AMBER
                ApexCard(tone = ApexTone.PURPLE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ApexStatusPill(text = prog.latestTrend.uppercase(), tone = trendTone)
                        Text("Consistency ${prog.consistencyPct}%", style = MaterialTheme.typography.labelMedium, color = c.aiPurple)
                    }
                    Text(prog.exerciseName, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                    Text(prog.recommendationText, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                    if (prog.suggestedNextWeightKg != null || prog.suggestedNextReps != null) {
                        Text(
                            "Conservative Next Target: ${prog.suggestedNextWeightKg ?: "—"} kg × ${prog.suggestedNextReps ?: "—"} reps",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.progressGreen,
                        )
                    }
                }
            }

            if (prog.history.isNotEmpty()) {
                item {
                    ApexCard(tone = ApexTone.NEUTRAL) {
                        Text("Estimated 1RM Progression (kg)", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        ProgressionLineChart(points = prog.history)
                    }
                }
            }

            if (prog.personalRecords.isNotEmpty()) {
                item {
                    ApexCard(tone = ApexTone.GREEN) {
                        ApexStatusPill(text = "PERSONAL RECORDS", tone = ApexTone.GREEN)
                        prog.personalRecords.forEach { (k, v) ->
                            Text("• $k: $v", style = MaterialTheme.typography.bodyMedium, color = c.progressGreen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressionLineChart(points: List<ProgressionPointDto>) {
    val c = ApexTheme.colors
    val axisColor = c.textSecondary.toArgb()
    val valueColor = c.textPrimary.toArgb()
    val lineColor = c.aiPurple.toArgb()
    val circleColor = c.progressGreen.toArgb()
    val gridColor = c.borderSubtle.toArgb()

    AndroidView(
        factory = { ctx ->
            LineChart(ctx).apply {
                description.isEnabled = false
                axisRight.isEnabled = false
                setTouchEnabled(true)
            }
        },
        update = { chart ->
            chart.legend.textColor = axisColor
            chart.xAxis.textColor = axisColor
            chart.xAxis.gridColor = gridColor
            chart.axisLeft.textColor = axisColor
            chart.axisLeft.gridColor = gridColor

            val entries = points.mapIndexed { idx, p ->
                val y = (p.estimated1rmKg ?: p.maxWeightKg).toFloat()
                Entry(idx.toFloat(), y)
            }
            val dataSet = LineDataSet(entries, "Est. 1RM (kg)").apply {
                color = lineColor
                setCircleColor(circleColor)
                circleRadius = 4.2f
                lineWidth = 2.8f
                mode = LineDataSet.Mode.CUBIC_BEZIER
                setDrawFilled(true)
                fillDrawable = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        AndroidColor.argb(105, AndroidColor.red(lineColor), AndroidColor.green(lineColor), AndroidColor.blue(lineColor)),
                        AndroidColor.argb(8, AndroidColor.red(lineColor), AndroidColor.green(lineColor), AndroidColor.blue(lineColor)),
                    ),
                )
                valueTextColor = valueColor
            }
            chart.data = LineData(dataSet)
            val animKey = points.size to points.lastOrNull()?.estimated1rmKg
            if (chart.tag != animKey) {
                chart.tag = animKey
                chart.animateY(450)
            } else {
                chart.invalidate()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
    )
}

@Composable
private fun BalanceTabContent(
    balance: MuscleBalanceResponseDto?,
    days: Int,
    onSelectDays: (Int) -> Unit,
) {
    if (balance == null) return
    val c = ApexTheme.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7 to "7 Days", 30 to "30 Days").forEach { (d, label) ->
                    FilterChip(selected = days == d, onClick = { onSelectDays(d) }, label = { Text(label) })
                }
            }
        }

        item {
            ApexCard(tone = ApexTone.PURPLE) {
                ApexStatusPill(text = "LOGGED SYMMETRY TELEMETRY", tone = ApexTone.PURPLE)
                Text(
                    text = balance.disclaimer,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }
        }

        item { Text("Antagonist Training Ratios", style = MaterialTheme.typography.titleMedium, color = c.textPrimary) }
        items(balance.antagonistRatios.size) { idx ->
            val r = balance.antagonistRatios[idx]
            ApexCard(tone = ApexTone.NEUTRAL) {
                Text(r.pairName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(r.note, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }

        item { Text("Unilateral Left vs Right Logs", style = MaterialTheme.typography.titleMedium, color = c.textPrimary) }
        items(balance.unilateralDeltas.size) { idx ->
            val u = balance.unilateralDeltas[idx]
            ApexCard(tone = ApexTone.NEUTRAL) {
                Text(u.regionName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    "Left: ${u.leftVolumeKg.toInt()} kg (${u.leftSets} sets) • Right: ${u.rightVolumeKg.toInt()} kg (${u.rightSets} sets)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
                Text(u.note, style = MaterialTheme.typography.bodyMedium, color = c.aiPurple)
            }
        }

        if (balance.neglectedMuscleGroups.isNotEmpty()) {
            item {
                ApexCard(tone = ApexTone.RED) {
                    ApexStatusPill(text = "LOW FREQUENCY", tone = ApexTone.RED)
                    Text(balance.neglectedMuscleGroups.joinToString(", "), color = c.intensityRed)
                }
            }
        }
    }
}

@Composable
private fun TrainingLoadTabContent(load: TrainingLoadResponseDto?) {
    if (load == null) return
    val c = ApexTheme.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val tone = if (load.spikeDetected) ApexTone.RED else ApexTone.GREEN
            ApexCard(tone = tone) {
                ApexStatusPill(
                    text = if (load.spikeDetected) "LOAD SPIKE DETECTED" else "OPTIMAL LOAD ZONE",
                    tone = tone,
                )
                Text(
                    "Systemic Fatigue: ${load.fatigueStatus.replace("_", " ").uppercase()}",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (load.spikeDetected) c.intensityRed else c.progressGreen,
                )
                Text(
                    "This Week: ${load.currentWeek.workoutCount} workouts • ${load.currentWeek.totalWorkingSets} working sets • ${load.currentWeek.totalVolumeKg.toInt()} kg • Consistency ${load.consistencyPct}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                )
                Text(load.recommendation, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        }

        if (load.history.isNotEmpty()) {
            item {
                ApexCard(tone = ApexTone.NEUTRAL) {
                    Text("Weekly Training Volume (kg)", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    WeeklyVolumeBarChart(weeks = load.history, spikeDetected = load.spikeDetected)
                }
            }
        }

        item {
            Text(load.disclaimer, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
    }
}

@Composable
private fun WeeklyVolumeBarChart(weeks: List<WeeklyTrainingLoadDto>, spikeDetected: Boolean) {
    val c = ApexTheme.colors
    val axisColor = c.textSecondary.toArgb()
    val valueColor = c.textPrimary.toArgb()
    val barColor = if (spikeDetected) c.intensityRed.toArgb() else c.aiPurple.toArgb()
    val gridColor = c.borderSubtle.toArgb()

    AndroidView(
        factory = { ctx ->
            BarChart(ctx).apply {
                description.isEnabled = false
                axisRight.isEnabled = false
            }
        },
        update = { chart ->
            chart.legend.textColor = axisColor
            chart.xAxis.textColor = axisColor
            chart.xAxis.gridColor = gridColor
            chart.axisLeft.textColor = axisColor
            chart.axisLeft.gridColor = gridColor

            val entries = weeks.mapIndexed { idx, w ->
                BarEntry(idx.toFloat(), w.totalVolumeKg.toFloat())
            }
            val dataSet = BarDataSet(entries, "Weekly Volume (kg)").apply {
                color = barColor
                valueTextColor = valueColor
            }
            chart.data = BarData(dataSet)
            val animKey = weeks.size to weeks.lastOrNull()?.totalVolumeKg
            if (chart.tag != animKey) {
                chart.tag = animKey
                chart.animateY(450)
            } else {
                chart.invalidate()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
    )
}

@Composable
private fun ReportsTabContent(
    weekly: WeeklyReportDto?,
    monthly: MonthlyReportDto?,
    days: Int,
    onSelectDays: (Int) -> Unit,
    onOpenAiCoach: () -> Unit,
) {
    val c = ApexTheme.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90).forEach { windowDays ->
                    FilterChip(
                        selected = days == windowDays,
                        onClick = { onSelectDays(windowDays) },
                        label = { Text("${windowDays}d") },
                    )
                }
            }
        }

        item {
            ApexCard(tone = ApexTone.PURPLE) {
                ApexStatusPill(text = "AI WORKOUT INTELLIGENCE", tone = ApexTone.PURPLE)
                Text("Ask Your Coach About These Metrics", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text(
                    "Explore neglected muscles, recovery readiness, and next-session swaps grounded in your logged data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
                ApexPrimaryButton(
                    text = "Open AI Fitness Coach",
                    onClick = onOpenAiCoach,
                    tone = ApexTone.PURPLE,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (weekly != null) {
            item {
                ApexCard(tone = ApexTone.GREEN) {
                    ApexStatusPill(text = "WINDOW REPORT (${weekly.startDate} – ${weekly.endDate})", tone = ApexTone.GREEN)
                    Text(
                        "${weekly.completedWorkouts} workouts • ${weekly.totalSets} sets • ${weekly.totalRepetitions} reps • ${weekly.totalVolumeKg.toInt()} kg",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                    Text(
                        "Weekly Target Adherence: ${weekly.consistencyPct}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.progressGreen,
                    )
                    if (weekly.readyMuscles.isNotEmpty()) {
                        Text("Ready: ${weekly.readyMuscles.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = c.progressGreen)
                    }
                    if (weekly.recoveringMuscles.isNotEmpty()) {
                        Text("Recovering: ${weekly.recoveringMuscles.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = c.warningAmber)
                    }
                    if (weekly.potentiallyNeglectedMuscles.isNotEmpty()) {
                        Text("Low-frequency: ${weekly.potentiallyNeglectedMuscles.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = c.intensityRed)
                    }
                    if (weekly.strengthHighlights.isNotEmpty()) {
                        Text("Strength Highlights:", style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
                        weekly.strengthHighlights.forEach { hl ->
                            Text("• $hl", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                }
            }
        }

        if (monthly != null) {
            item {
                ApexCard(tone = ApexTone.NEUTRAL) {
                    ApexStatusPill(text = "MONTHLY SUMMARY (${monthly.startDate} – ${monthly.endDate})", tone = ApexTone.PURPLE)
                    Text(
                        "${monthly.completedWorkouts} workouts • ${monthly.totalVolumeKg.toInt()} kg total volume • ${monthly.personalRecordsCount} PRs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                    monthly.volumeChangePct?.let { delta ->
                        val sign = if (delta >= 0) "+" else ""
                        Text(
                            "Volume change vs prior window: $sign$delta% (prior ${monthly.previousPeriodVolumeKg.toInt()} kg)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (delta >= 0) c.progressGreen else c.intensityRed,
                        )
                    }
                    Text("Weekly Consistency: ${monthly.weeklyConsistencyPct}%", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    if (monthly.personalRecordHighlights.isNotEmpty()) {
                        Text("Recent PRs:", style = MaterialTheme.typography.labelLarge, color = c.progressGreen)
                        monthly.personalRecordHighlights.forEach { pr ->
                            Text("• $pr", style = MaterialTheme.typography.bodySmall, color = c.progressGreen)
                        }
                    }
                    if (monthly.exercisePerformanceTrends.isNotEmpty()) {
                        Text("Exercise Trends:", style = MaterialTheme.typography.labelLarge, color = c.textPrimary)
                        monthly.exercisePerformanceTrends.forEach { tr ->
                            Text("• $tr", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                    if (monthly.weightProgression.isNotEmpty()) {
                        Text(
                            "Body Weight Entries: ${monthly.weightProgression.size} (latest ${monthly.weightProgression.last().weightKg} kg)",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
