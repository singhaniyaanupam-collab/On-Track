package com.example.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.DailyStudyAnalyticsPoint
import com.example.domain.model.DashboardSummary
import com.example.domain.util.DateTimeUtil
import com.example.ui.components.subjectColor
import com.example.ui.theme.MonoNumberStyle
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    summary: DashboardSummary
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top KPI row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnalyticsStatCard(
                        title = "Study Streak",
                        value = "${summary.currentStreakDays} days",
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        title = "Weekly Study",
                        value = DateTimeUtil.formatDuration(summary.weeklyCompletedMinutes),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnalyticsStatCard(
                        title = "Completed Lectures",
                        value = "${summary.totalCompletedLectures}",
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        title = "Completed DPPs",
                        value = "${summary.totalCompletedAssignments}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Daily Study Hours & Planned vs Actual Chart
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Planned vs. Actual Study Time (This Week)", style = MaterialTheme.typography.titleMedium)

                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            ChartLegend(MaterialTheme.colorScheme.surfaceVariant, "Planned")
                            ChartLegend(MaterialTheme.colorScheme.primary, "Actual Completed")
                        }

                        WeeklyPlannedVsActualChart(
                            points = summary.dailyChartPoints,
                            plannedColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            actualColor = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            summary.dailyChartPoints.forEach { pt ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(pt.shortLabel, style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        String.format("%.1fh", pt.actualMinutes / 60.0),
                                        style = MonoNumberStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Subject-wise completion
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Subject-wise Completion", style = MaterialTheme.typography.titleMedium)
                        if (summary.subjectProgress.isEmpty()) {
                            Text(
                                "No subjects available yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            summary.subjectProgress.forEach { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(item.subject.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "${item.completionPercent.roundToInt()}%",
                                            style = MonoNumberStyle,
                                            color = subjectColor(item.subject.colorIndex)
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (item.completionPercent / 100f).coerceIn(0f, 1f) },
                                        color = subjectColor(item.subject.colorIndex),
                                        modifier = Modifier.fillMaxWidth().height(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyPlannedVsActualChart(
    points: List<DailyStudyAnalyticsPoint>,
    plannedColor: Color,
    actualColor: Color
) {
    val maxMinutes = max(60, points.maxOfOrNull { max(it.plannedMinutes, it.actualMinutes) } ?: 60)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .padding(top = 8.dp)
    ) {
        if (points.isEmpty()) return@Canvas
        val slotWidth = size.width / points.size
        val barWidth = (slotWidth * 0.28f).coerceAtMost(24.dp.toPx())
        val gap = 4.dp.toPx()

        points.forEachIndexed { idx, pt ->
            val centerX = idx * slotWidth + slotWidth / 2f
            val plannedHeight = (pt.plannedMinutes.toFloat() / maxMinutes.toFloat()) * size.height
            val actualHeight = (pt.actualMinutes.toFloat() / maxMinutes.toFloat()) * size.height

            drawRoundRect(
                color = plannedColor,
                topLeft = Offset(centerX - barWidth - gap / 2f, size.height - plannedHeight),
                size = Size(barWidth, plannedHeight.coerceAtLeast(4f)),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = actualColor,
                topLeft = Offset(centerX + gap / 2f, size.height - actualHeight),
                size = Size(barWidth, actualHeight.coerceAtLeast(4f)),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
    }
}

@Composable
private fun AnalyticsStatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ChartLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
