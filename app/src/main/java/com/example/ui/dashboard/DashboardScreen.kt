package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.model.DashboardSummary
import com.example.domain.model.PlannerConfig
import com.example.domain.model.StudyTask
import com.example.domain.model.TaskStatus
import com.example.domain.util.DateTimeUtil
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProgressRing
import com.example.ui.components.subjectColor
import com.example.ui.theme.MonoNumberStyle
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    config: PlannerConfig?,
    todayTasks: List<StudyTask>,
    onToggleTask: (StudyTask) -> Unit,
    onOpenDailyPlanner: () -> Unit,
    onOpenSubjects: () -> Unit,
    onRescheduleMissedTask: (StudyTask) -> Unit
) {
    val todayProgressFraction = if (summary.todayTotalStudyTasks > 0) {
        summary.todayCompletedStudyTasks.toFloat() / summary.todayTotalStudyTasks.toFloat()
    } else 0f

    val weeklyProgressFraction = if (summary.weeklyPlannedMinutes > 0) {
        (summary.weeklyCompletedMinutes.toFloat() / summary.weeklyPlannedMinutes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Today's Progress Hero
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Today's Progress",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = DateTimeUtil.formatDateReadable(summary.todayIso),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${summary.todayCompletedStudyTasks} of ${summary.todayTotalStudyTasks} study tasks done",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Today's study: ${DateTimeUtil.formatDuration(summary.todayCompletedStudyMinutes)} / ${DateTimeUtil.formatDuration(summary.todayPlannedStudyMinutes)}",
                                style = MonoNumberStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        ProgressRing(
                            progress = todayProgressFraction,
                            size = 86.dp,
                            strokeWidth = 9.dp
                        ) {
                            Text(
                                text = "${(todayProgressFraction * 100).roundToInt()}%",
                                style = MonoNumberStyle,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 2. Missed Tasks Alert Banner
            if (summary.missedTasks.isNotEmpty()) {
                item {
                    val firstMissed = summary.missedTasks.first()
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${summary.missedTasks.size} missed study task(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Reschedule '${firstMissed.title}' into your next open slot.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Button(
                                onClick = { onRescheduleMissedTask(firstMissed) },
                                modifier = Modifier.testTag("dashboard_reschedule_button")
                            ) {
                                Icon(Icons.Rounded.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reschedule")
                            }
                        }
                    }
                }
            }

            // 3. Key Metrics Grid (2x2 + Overall / Days Remaining)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            label = "Pending Lectures",
                            value = summary.totalPendingLectures.toString(),
                            icon = Icons.Rounded.PlayCircle,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            label = "Completed Lectures",
                            value = summary.totalCompletedLectures.toString(),
                            icon = Icons.Rounded.CheckCircle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            label = "Pending DPPs",
                            value = summary.totalPendingAssignments.toString(),
                            icon = Icons.Rounded.Assignment,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            label = "Days Remaining",
                            value = "${summary.daysRemaining}d",
                            subtext = config?.targetDateIso?.takeIf { it.isNotBlank() }?.let { "Target ${DateTimeUtil.formatDateShort(it)}" },
                            icon = Icons.Rounded.EventAvailable,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Overall Completion + Weekly Progress
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Overall Completion", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${summary.overallCompletionPercent.roundToInt()}%",
                                style = MonoNumberStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (summary.overallCompletionPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Weekly Progress", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${DateTimeUtil.formatDuration(summary.weeklyCompletedMinutes)} / ${DateTimeUtil.formatDuration(summary.weeklyPlannedMinutes)}",
                                style = MonoNumberStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { weeklyProgressFraction },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Current study streak: ${summary.currentStreakDays} day(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 5. Today's Schedule Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Today's Schedule", style = MaterialTheme.typography.titleLarge)
                    TextButton(
                        onClick = onOpenDailyPlanner,
                        modifier = Modifier.testTag("view_full_schedule_button")
                    ) {
                        Text("Open Timeline")
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (todayTasks.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.EventAvailable,
                        title = "No Tasks Scheduled Today",
                        subtitle = "Open the Daily Planner to add a task or view upcoming days."
                    )
                }
            } else {
                items(todayTasks.take(6), key = { it.id }) { task ->
                    DashboardTaskRow(task = task, onToggle = { onToggleTask(task) })
                }
            }

            // 6. Subject-wise Progress
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Subject-wise Progress", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onOpenSubjects) {
                        Text("Manage")
                    }
                }
            }

            items(summary.subjectProgress, key = { it.subject.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSubjects() }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.subject.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${item.completionPercent.roundToInt()}%",
                                style = MonoNumberStyle,
                                color = subjectColor(item.subject.colorIndex)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (item.completionPercent / 100f).coerceIn(0f, 1f) },
                            color = subjectColor(item.subject.colorIndex),
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                        Text(
                            text = "${item.completedLectures}/${item.totalLectures} lectures • ${item.completedAssignments}/${item.totalAssignments} DPPs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtext: String? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (subtext != null) {
                Text(subtext, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DashboardTaskRow(task: StudyTask, onToggle: () -> Unit) {
    val isCompleted = task.statusEnum == TaskStatus.COMPLETED
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (task.taskTypeEnum.isStudyWork) {
                Checkbox(checked = isCompleted, onCheckedChange = { onToggle() })
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(
                    text = "${DateTimeUtil.formatTime12h(task.startMinutes)} – ${DateTimeUtil.formatTime12h(task.endMinutes)} • ${task.taskTypeEnum.label}",
                    style = MonoNumberStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
