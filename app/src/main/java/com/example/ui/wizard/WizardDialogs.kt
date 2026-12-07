package com.example.ui.wizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerFeasibilityReport
import com.example.domain.model.Priority
import com.example.domain.model.Subject
import com.example.domain.util.DateTimeUtil
import com.example.ui.components.DayOfWeekSelector
import com.example.ui.components.OnTrackTimePickerDialog
import com.example.ui.components.TimeSelectionField
import com.example.ui.theme.MonoNumberStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectEditorDialog(
    initial: Subject?,
    onDismiss: () -> Unit,
    onSave: (name: String, lectures: Int, assignments: Int, revisions: Int, priority: Priority) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var lecturesStr by remember { mutableStateOf(initial?.pendingLectures?.toString() ?: "") }
    var assignmentsStr by remember { mutableStateOf(initial?.pendingAssignments?.takeIf { it > 0 }?.toString() ?: "") }
    var revisionsStr by remember { mutableStateOf(initial?.pendingRevisionTopics?.takeIf { it > 0 }?.toString() ?: "") }
    var priority by remember { mutableStateOf(initial?.priorityEnum ?: Priority.MEDIUM) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Subject" else "Edit Subject") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Subject Name *") },
                    placeholder = { Text("e.g., Organic Chemistry, Calculus") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subject_name_input")
                )

                OutlinedTextField(
                    value = lecturesStr,
                    onValueChange = {
                        if (it.all(Char::isDigit)) {
                            lecturesStr = it
                            errorText = null
                        }
                    },
                    label = { Text("Pending Lecture Count (0 allowed)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subject_lectures_input")
                )

                OutlinedTextField(
                    value = assignmentsStr,
                    onValueChange = { if (it.all(Char::isDigit)) assignmentsStr = it },
                    label = { Text("Pending DPPs / Assignments (Optional)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subject_assignments_input")
                )

                OutlinedTextField(
                    value = revisionsStr,
                    onValueChange = { if (it.all(Char::isDigit)) revisionsStr = it },
                    label = { Text("Pending Revision Topics (Optional)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subject_revisions_input")
                )

                Text("Priority", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Priority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) },
                            modifier = Modifier.testTag("priority_chip_${p.name}")
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Please enter a subject name."
                        return@Button
                    }
                    val lec = lecturesStr.toIntOrNull() ?: 0
                    val dpp = assignmentsStr.toIntOrNull() ?: 0
                    val rev = revisionsStr.toIntOrNull() ?: 0
                    if (lec < 0 || dpp < 0 || rev < 0) {
                        errorText = "Counts cannot be negative."
                        return@Button
                    }
                    onSave(trimmed, lec, dpp, rev, priority)
                },
                modifier = Modifier.testTag("save_subject_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LiveClassEditorDialog(
    initial: LiveClass?,
    onDismiss: () -> Unit,
    onSave: (name: String, startMinutes: Int, endMinutes: Int, daysOfWeek: List<Int>) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var startMinutes by remember { mutableStateOf(initial?.startMinutes) }
    var useDurationMode by remember { mutableStateOf(false) }
    var endMinutes by remember { mutableStateOf(initial?.endMinutes) }
    var durationMinutesStr by remember {
        mutableStateOf(
            if (initial != null) (initial.endMinutes - initial.startMinutes).toString() else "60"
        )
    }
    var selectedDays by remember { mutableStateOf(initial?.daysOfWeek ?: emptyList()) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    if (showStartPicker) {
        OnTrackTimePickerDialog(
            title = "Live Class Start Time",
            initialMinutes = startMinutes ?: 540,
            onDismiss = { showStartPicker = false },
            onConfirm = {
                startMinutes = it
                showStartPicker = false
                errorText = null
            }
        )
    }
    if (showEndPicker) {
        OnTrackTimePickerDialog(
            title = "Live Class End Time",
            initialMinutes = endMinutes ?: ((startMinutes ?: 540) + 60).coerceAtMost(1439),
            onDismiss = { showEndPicker = false },
            onConfirm = {
                endMinutes = it
                showEndPicker = false
                errorText = null
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Live Class" else "Edit Live Class") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Class / Subject Name *") },
                    placeholder = { Text("e.g., Physics Live Batch") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("live_class_name_input")
                )

                TimeSelectionField(
                    label = "Start Time *",
                    minutes = startMinutes,
                    testTag = "live_class_start_picker",
                    onClick = { showStartPicker = true }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Specify by Duration instead of End Time", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = useDurationMode,
                        onCheckedChange = { useDurationMode = it }
                    )
                }

                if (useDurationMode) {
                    OutlinedTextField(
                        value = durationMinutesStr,
                        onValueChange = { if (it.all(Char::isDigit)) durationMinutesStr = it },
                        label = { Text("Duration (minutes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    TimeSelectionField(
                        label = "End Time *",
                        minutes = endMinutes,
                        testTag = "live_class_end_picker",
                        onClick = { showEndPicker = true }
                    )
                }

                Text("Days of the Week *", style = MaterialTheme.typography.labelLarge)
                DayOfWeekSelector(
                    selectedDays = selectedDays,
                    onToggleDay = { day ->
                        selectedDays = if (day in selectedDays) selectedDays - day else (selectedDays + day).sorted()
                        errorText = null
                    }
                )

                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val start = startMinutes
                    if (trimmed.isEmpty()) {
                        errorText = "Enter a class name."
                        return@Button
                    }
                    if (start == null) {
                        errorText = "Select a start time."
                        return@Button
                    }
                    val end = if (useDurationMode) {
                        val dur = durationMinutesStr.toIntOrNull() ?: 0
                        if (dur <= 0) {
                            errorText = "Duration must be greater than 0 minutes."
                            return@Button
                        }
                        (start + dur).coerceAtMost(1440)
                    } else {
                        endMinutes ?: run {
                            errorText = "Select an end time."
                            return@Button
                        }
                    }
                    if (end <= start) {
                        errorText = "End time must be after start time."
                        return@Button
                    }
                    if (selectedDays.isEmpty()) {
                        errorText = "Select at least one day."
                        return@Button
                    }
                    onSave(trimmed, start, end, selectedDays)
                },
                modifier = Modifier.testTag("save_live_class_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtraActivityEditorDialog(
    initial: ExtraActivity?,
    onDismiss: () -> Unit,
    onSave: (name: String, category: String, startMinutes: Int, endMinutes: Int, days: List<Int>, repeatWeekly: Boolean) -> Unit
) {
    val categories = listOf(
        "School / College",
        "Tuition Teaching",
        "Coaching",
        "Exercise / Gym",
        "Travel",
        "Household Work",
        "Personal",
        "Custom"
    )
    var selectedCategory by remember { mutableStateOf(initial?.category ?: "School / College") }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var startMinutes by remember { mutableStateOf(initial?.startMinutes) }
    var useDurationMode by remember { mutableStateOf(false) }
    var endMinutes by remember { mutableStateOf(initial?.endMinutes) }
    var durationStr by remember {
        mutableStateOf(
            if (initial != null) (initial.endMinutes - initial.startMinutes).toString() else "60"
        )
    }
    var selectedDays by remember { mutableStateOf(initial?.daysOfWeek ?: emptyList()) }
    var repeatWeekly by remember { mutableStateOf(initial?.repeatWeekly ?: true) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    if (showStartPicker) {
        OnTrackTimePickerDialog(
            title = "Activity Start Time",
            initialMinutes = startMinutes ?: 960,
            onDismiss = { showStartPicker = false },
            onConfirm = { startMinutes = it; showStartPicker = false; errorText = null }
        )
    }
    if (showEndPicker) {
        OnTrackTimePickerDialog(
            title = "Activity End Time",
            initialMinutes = endMinutes ?: ((startMinutes ?: 960) + 60).coerceAtMost(1439),
            onDismiss = { showEndPicker = false },
            onConfirm = { endMinutes = it; showEndPicker = false; errorText = null }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Daily Activity" else "Edit Daily Activity") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                if (name.isBlank() && cat != "Custom") name = cat
                            },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Activity Name *") },
                    placeholder = { Text("e.g., Morning Gym, Commute, College") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("activity_name_input")
                )

                TimeSelectionField(
                    label = "Start Time *",
                    minutes = startMinutes,
                    testTag = "activity_start_picker",
                    onClick = { showStartPicker = true }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Use Duration instead of End Time", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = useDurationMode, onCheckedChange = { useDurationMode = it })
                }

                if (useDurationMode) {
                    OutlinedTextField(
                        value = durationStr,
                        onValueChange = { if (it.all(Char::isDigit)) durationStr = it },
                        label = { Text("Duration (minutes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    TimeSelectionField(
                        label = "End Time *",
                        minutes = endMinutes,
                        testTag = "activity_end_picker",
                        onClick = { showEndPicker = true }
                    )
                }

                Text("Days of the Week *", style = MaterialTheme.typography.labelLarge)
                DayOfWeekSelector(
                    selectedDays = selectedDays,
                    onToggleDay = { day ->
                        selectedDays = if (day in selectedDays) selectedDays - day else (selectedDays + day).sorted()
                        errorText = null
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Repeat weekly", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = repeatWeekly, onCheckedChange = { repeatWeekly = it })
                }

                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val start = startMinutes
                    if (trimmed.isEmpty()) {
                        errorText = "Enter an activity name."
                        return@Button
                    }
                    if (start == null) {
                        errorText = "Select a start time."
                        return@Button
                    }
                    val end = if (useDurationMode) {
                        val dur = durationStr.toIntOrNull() ?: 0
                        if (dur <= 0) {
                            errorText = "Duration must be greater than 0."
                            return@Button
                        }
                        (start + dur).coerceAtMost(1440)
                    } else {
                        endMinutes ?: run {
                            errorText = "Select an end time."
                            return@Button
                        }
                    }
                    if (end <= start) {
                        errorText = "End time must be after start time."
                        return@Button
                    }
                    if (selectedDays.isEmpty()) {
                        errorText = "Select at least one day."
                        return@Button
                    }
                    onSave(trimmed, selectedCategory, start, end, selectedDays, repeatWeekly)
                },
                modifier = Modifier.testTag("save_activity_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FeasibilityWarningDialog(
    report: PlannerFeasibilityReport,
    onAdjustPlan: () -> Unit,
    onGenerateAnyway: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onAdjustPlan,
        title = {
            Text("Target Date Tight for Workload", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Your selected target date doesn't have enough free study hours for your full backlog. We won't silently drop any tasks—overflow sessions will extend past your target date unless you adjust.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricLine("Total Estimated Workload", DateTimeUtil.formatHoursDecimal(report.totalEstimatedWorkloadHours))
                        MetricLine("Available Study Time", DateTimeUtil.formatHoursDecimal(report.availableStudyHours))
                        MetricLine("Required Study / Day", DateTimeUtil.formatHoursDecimal(report.requiredStudyHoursPerDay))
                        MetricLine(
                            "Realistic Completion Date",
                            DateTimeUtil.formatDateReadable(report.estimatedRealisticCompletionDateIso)
                        )
                    }
                }

                if (report.suggestions.isNotEmpty()) {
                    Text("Suggestions", style = MaterialTheme.typography.labelLarge)
                    report.suggestions.forEach { s ->
                        Text("• $s", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onGenerateAnyway,
                modifier = Modifier.testTag("generate_anyway_button")
            ) {
                Text("Generate Full Plan")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onAdjustPlan,
                modifier = Modifier.testTag("adjust_plan_button")
            ) {
                Text("Adjust Settings")
            }
        }
    )
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MonoNumberStyle, fontWeight = FontWeight.SemiBold)
    }
}
