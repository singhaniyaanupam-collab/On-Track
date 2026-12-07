package com.example.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.PlannerConfig
import com.example.domain.model.StudyTask
import com.example.domain.model.TaskType
import com.example.domain.util.DateTimeUtil
import com.example.ui.theme.MonoNumberStyle

private enum class CalendarMode(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

@Composable
fun CalendarScreen(
    selectedDateIso: String,
    config: PlannerConfig?,
    allTasks: List<StudyTask>,
    onSelectDate: (String) -> Unit,
    onOpenDayTimeline: (String) -> Unit
) {
    var mode by remember { mutableStateOf(CalendarMode.MONTHLY) }
    val (initY, initM) = DateTimeUtil.yearMonthOf(selectedDateIso)
    var displayYear by remember(selectedDateIso) { mutableStateOf(initY) }
    var displayMonth by remember(selectedDateIso) { mutableStateOf(initM) }

    val tasksByDate = remember(allTasks) { allTasks.groupBy { it.dateIso } }
    val selectedDayTasks = tasksByDate[selectedDateIso].orEmpty()
    val targetDateIso = config?.targetDateIso

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CalendarMode.entries.forEachIndexed { idx, entry ->
                        SegmentedButton(
                            selected = mode == entry,
                            onClick = { mode = entry },
                            shape = SegmentedButtonDefaults.itemShape(idx, CalendarMode.entries.size),
                            modifier = Modifier.testTag("calendar_mode_${entry.name}")
                        ) {
                            Text(entry.label)
                        }
                    }
                }
            }

            // Legend
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(MaterialTheme.colorScheme.primary, "Study")
                    LegendDot(MaterialTheme.colorScheme.secondary, "Live Class")
                    LegendDot(MaterialTheme.colorScheme.tertiary, "Activity")
                    LegendDot(MaterialTheme.colorScheme.error, "Deadline")
                }
            }

            when (mode) {
                CalendarMode.MONTHLY -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = {
                                        val (ny, nm) = DateTimeUtil.shiftMonth(displayYear, displayMonth, -1)
                                        displayYear = ny; displayMonth = nm
                                    }) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month")
                                    }
                                    Text(
                                        text = DateTimeUtil.monthTitle(displayYear, displayMonth),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    IconButton(onClick = {
                                        val (ny, nm) = DateTimeUtil.shiftMonth(displayYear, displayMonth, 1)
                                        displayYear = ny; displayMonth = nm
                                    }) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month")
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    (1..7).forEach { dow ->
                                        Text(
                                            text = DateTimeUtil.dayShortName(dow).take(2),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))

                                val grid = DateTimeUtil.monthGridIsos(displayYear, displayMonth)
                                grid.chunked(7).forEach { week ->
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        week.forEach { iso ->
                                            if (iso == null) {
                                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                                            } else {
                                                val dayTasks = tasksByDate[iso].orEmpty()
                                                val hasStudy = dayTasks.any { it.taskTypeEnum.isStudyWork }
                                                val hasLive = dayTasks.any { it.taskTypeEnum == TaskType.LIVE_CLASS }
                                                val hasAct = dayTasks.any { it.taskTypeEnum == TaskType.EXTRA_ACTIVITY }
                                                val isDeadline = iso == targetDateIso
                                                val isSelected = iso == selectedDateIso
                                                val isToday = iso == DateTimeUtil.todayIso()
                                                val dayNum = iso.takeLast(2).toIntOrNull()?.toString() ?: ""

                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .padding(2.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(
                                                            when {
                                                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                                                isToday -> MaterialTheme.colorScheme.surfaceVariant
                                                                else -> Color.Transparent
                                                            }
                                                        )
                                                        .then(
                                                            if (isDeadline) Modifier.border(
                                                                1.5.dp,
                                                                MaterialTheme.colorScheme.error,
                                                                RoundedCornerShape(10.dp)
                                                            ) else Modifier
                                                        )
                                                        .clickable { onSelectDate(iso) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            text = dayNum,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                            else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            if (hasStudy) IndicatorDot(MaterialTheme.colorScheme.primary)
                                                            if (hasLive) IndicatorDot(MaterialTheme.colorScheme.secondary)
                                                            if (hasAct) IndicatorDot(MaterialTheme.colorScheme.tertiary)
                                                            if (isDeadline) IndicatorDot(MaterialTheme.colorScheme.error)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CalendarMode.WEEKLY -> {
                    item {
                        val weekDays = DateTimeUtil.weekDaysAround(selectedDateIso)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            weekDays.forEach { iso ->
                                val isSelected = iso == selectedDateIso
                                val dayTasks = tasksByDate[iso].orEmpty()
                                val studyCount = dayTasks.count { it.taskTypeEnum.isStudyWork }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (iso == targetDateIso) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelectDate(iso) }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            DateTimeUtil.dayShortName(DateTimeUtil.dayOfWeekIso(iso)).take(3),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        Text(
                                            iso.takeLast(2),
                                            style = MonoNumberStyle,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (studyCount > 0) "$studyCount" else "-",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                CalendarMode.DAILY -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onSelectDate(DateTimeUtil.addDays(selectedDateIso, -1)) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous day")
                            }
                            Text(
                                DateTimeUtil.formatDateReadable(selectedDateIso),
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(onClick = { onSelectDate(DateTimeUtil.addDays(selectedDateIso, 1)) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next day")
                            }
                        }
                    }
                }
            }

            // Selected Day Header + Deadline Badge
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = DateTimeUtil.formatDateReadable(selectedDateIso),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (selectedDateIso == targetDateIso) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                Text("Target Completion Deadline", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    Text(
                        text = "Open in Planner",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onOpenDayTimeline(selectedDateIso) }
                    )
                }
            }

            if (selectedDayTasks.isEmpty()) {
                item {
                    Text(
                        text = "No scheduled sessions on this date.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(selectedDayTasks, key = { it.id }) { task ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = DateTimeUtil.formatTime12h(task.startMinutes),
                                style = MonoNumberStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "${task.taskTypeEnum.label} • ${DateTimeUtil.formatDuration(task.durationMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IndicatorDot(color: Color) {
    Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(color))
}
