package com.example.ui.planner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.model.RescheduleSlotOption
import com.example.domain.model.StudyTask
import com.example.domain.model.Subject
import com.example.domain.model.TaskStatus
import com.example.domain.model.TaskType
import com.example.domain.util.DateTimeUtil
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OnTrackDatePickerDialog
import com.example.ui.components.OnTrackTimePickerDialog
import com.example.ui.components.TimeSelectionField
import com.example.ui.theme.MonoNumberStyle

@Composable
fun DailyPlannerScreen(
    selectedDateIso: String,
    tasksForDate: List<StudyTask>,
    subjects: List<Subject>,
    onShiftDate: (Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onToggleTask: (StudyTask) -> Unit,
    onSkipTask: (StudyTask) -> Unit,
    onFindRescheduleSlots: (StudyTask) -> List<RescheduleSlotOption>,
    onConfirmReschedule: (StudyTask, RescheduleSlotOption) -> Unit,
    onSaveOrUpdateTask: (
        existing: StudyTask?,
        dateIso: String,
        start: Int,
        end: Int,
        title: String,
        subject: Subject?,
        type: TaskType,
        notes: String?
    ) -> String?,
    onDeleteTask: (String) -> Unit
) {
    var editingTask by remember { mutableStateOf<StudyTask?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var rescheduleTarget by remember { mutableStateOf<StudyTask?>(null) }
    var rescheduleOptions by remember { mutableStateOf<List<RescheduleSlotOption>>(emptyList()) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        OnTrackDatePickerDialog(
            initialDateIso = selectedDateIso,
            onDismiss = { showDatePicker = false },
            onConfirm = {
                onSelectDate(it)
                showDatePicker = false
            }
        )
    }

    if (showTaskDialog) {
        TaskEditorDialog(
            initial = editingTask,
            defaultDateIso = editingTask?.dateIso ?: selectedDateIso,
            subjects = subjects,
            onDismiss = { showTaskDialog = false; editingTask = null },
            onSave = { dateIso, start, end, title, subject, type, notes ->
                val error = onSaveOrUpdateTask(editingTask, dateIso, start, end, title, subject, type, notes)
                if (error == null) {
                    showTaskDialog = false
                    editingTask = null
                }
                error
            }
        )
    }

    if (rescheduleTarget != null) {
        RescheduleDialog(
            task = rescheduleTarget!!,
            options = rescheduleOptions,
            onDismiss = { rescheduleTarget = null },
            onConfirmOption = { opt ->
                onConfirmReschedule(rescheduleTarget!!, opt)
                rescheduleTarget = null
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingTask = null; showTaskDialog = true },
                modifier = Modifier.testTag("add_manual_task_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add manual task")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
            ) {
                // Date Navigation Header
                Surface(
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { onShiftDate(-1) }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous day")
                        }
                        TextButton(onClick = { showDatePicker = true }) {
                            Text(
                                text = if (selectedDateIso == DateTimeUtil.todayIso()) "Today • ${DateTimeUtil.formatDateShort(selectedDateIso)}"
                                else DateTimeUtil.formatDateReadable(selectedDateIso),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Row {
                            IconButton(onClick = { onSelectDate(DateTimeUtil.todayIso()) }) {
                                Icon(Icons.Rounded.Today, contentDescription = "Jump to today")
                            }
                            IconButton(onClick = { onShiftDate(1) }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next day")
                            }
                        }
                    }
                }

                if (tasksForDate.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        EmptyStateCard(
                            icon = Icons.Rounded.EventNote,
                            title = "Nothing Scheduled",
                            subtitle = "No tasks are scheduled on ${DateTimeUtil.formatDateReadable(selectedDateIso)}. Tap + to add a custom task.",
                            action = {
                                Button(onClick = { editingTask = null; showTaskDialog = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Task")
                                }
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(tasksForDate, key = { it.id }) { task ->
                            TimelineTaskCard(
                                task = task,
                                onToggleComplete = { onToggleTask(task) },
                                onEdit = { editingTask = task; showTaskDialog = true },
                                onSkip = { onSkipTask(task) },
                                onReschedule = {
                                    rescheduleOptions = onFindRescheduleSlots(task)
                                    rescheduleTarget = task
                                },
                                onDelete = { onDeleteTask(task.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineTaskCard(
    task: StudyTask,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onSkip: () -> Unit,
    onReschedule: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val status = task.statusEnum
    val type = task.taskTypeEnum

    val containerColor = when (type) {
        TaskType.BREAK, TaskType.MEAL -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        TaskType.LIVE_CLASS -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        TaskType.EXTRA_ACTIVITY -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.surface
    }

    val badgeColor = when (type) {
        TaskType.LECTURE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        TaskType.DPP -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        TaskType.REVISION, TaskType.WEEKLY_TEST -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        TaskType.LIVE_CLASS -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(74.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = DateTimeUtil.formatTime12h(task.startMinutes),
                    style = MonoNumberStyle,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = DateTimeUtil.formatTime12h(task.endMinutes),
                    style = MonoNumberStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (type.isStudyWork) {
                Checkbox(
                    checked = status == TaskStatus.COMPLETED,
                    onCheckedChange = { onToggleComplete() },
                    modifier = Modifier.testTag("task_checkbox_${task.id}")
                )
            } else {
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (status == TaskStatus.COMPLETED || status == TaskStatus.SKIPPED)
                        TextDecoration.LineThrough else TextDecoration.None
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(color = badgeColor.first, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = type.label,
                            color = badgeColor.second,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (status == TaskStatus.SKIPPED) {
                        Text("Skipped", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (!task.notes.isNullOrBlank()) {
                        Text(
                            text = task.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Task actions")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit Task") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { menuExpanded = false; onEdit() }
                    )
                    if (type.isStudyWork && status != TaskStatus.COMPLETED) {
                        DropdownMenuItem(
                            text = { Text("Smart Reschedule") },
                            leadingIcon = { Icon(Icons.Rounded.Update, contentDescription = null) },
                            onClick = { menuExpanded = false; onReschedule() }
                        )
                        DropdownMenuItem(
                            text = { Text("Skip Task") },
                            leadingIcon = { Icon(Icons.Rounded.SkipNext, contentDescription = null) },
                            onClick = { menuExpanded = false; onSkip() }
                        )
                    }
                    if (task.manual || type.isStudyWork) {
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RescheduleDialog(
    task: StudyTask,
    options: List<RescheduleSlotOption>,
    onDismiss: () -> Unit,
    onConfirmOption: (RescheduleSlotOption) -> Unit
) {
    var selectedOption by remember { mutableStateOf(options.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Smart Reschedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Move '${task.title}' (${DateTimeUtil.formatDuration(task.durationMinutes)}) to an open slot without overlapping classes, activities, or sleep:",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (options.isEmpty()) {
                    Text(
                        "No free slots found in the next 21 days. Try adjusting your routine or target date.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    options.forEach { opt ->
                        val isSelected = selectedOption == opt
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectedOption = opt }
                        ) {
                            Text(
                                text = opt.label,
                                style = MonoNumberStyle,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedOption?.let(onConfirmOption) },
                enabled = selectedOption != null
            ) {
                Text("Confirm Move")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskEditorDialog(
    initial: StudyTask?,
    defaultDateIso: String,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onSave: (
        dateIso: String,
        start: Int,
        end: Int,
        title: String,
        subject: Subject?,
        type: TaskType,
        notes: String?
    ) -> String?
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var dateIso by remember { mutableStateOf(initial?.dateIso ?: defaultDateIso) }
    var startMin by remember { mutableStateOf(initial?.startMinutes ?: 960) }
    var endMin by remember { mutableStateOf(initial?.endMinutes ?: 1020) }
    var selectedType by remember { mutableStateOf(initial?.taskTypeEnum ?: TaskType.LECTURE) }
    var selectedSubject by remember {
        mutableStateOf(subjects.firstOrNull { it.id == initial?.subjectId })
    }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    if (showStartPicker) {
        OnTrackTimePickerDialog("Start Time", startMin, { showStartPicker = false }) {
            startMin = it
            showStartPicker = false
            errorText = null
        }
    }
    if (showEndPicker) {
        OnTrackTimePickerDialog("End Time", endMin, { showEndPicker = false }) {
            endMin = it
            showEndPicker = false
            errorText = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Task" else "Edit Task") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = { Text("Task Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                )

                Text("Task Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TaskType.LECTURE, TaskType.DPP, TaskType.REVISION, TaskType.EXTRA_ACTIVITY).forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (subjects.isNotEmpty() && selectedType.isStudyWork) {
                    Text("Subject (Optional)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        subjects.forEach { sub ->
                            FilterChip(
                                selected = selectedSubject?.id == sub.id,
                                onClick = {
                                    selectedSubject = if (selectedSubject?.id == sub.id) null else sub
                                },
                                label = { Text(sub.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                TimeSelectionField("Start Time", startMin, testTag = "task_start_field") {
                    showStartPicker = true
                }
                TimeSelectionField("End Time", endMin, testTag = "task_end_field") {
                    showEndPicker = true
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.trim().isEmpty()) {
                        errorText = "Enter a task title."
                        return@Button
                    }
                    val err = onSave(dateIso, startMin, endMin, title, selectedSubject, selectedType, notes)
                    if (err != null) errorText = err
                },
                modifier = Modifier.testTag("save_manual_task_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
