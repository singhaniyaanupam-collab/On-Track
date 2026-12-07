package com.example.ui.wizard

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.engine.PlannerEngine
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerFeasibilityReport
import com.example.domain.model.Subject
import com.example.domain.model.WizardDraft
import com.example.domain.util.DateTimeUtil
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OnTrackDatePickerDialog
import com.example.ui.components.OnTrackTimePickerDialog
import com.example.ui.components.PriorityBadge
import com.example.ui.components.TimeSelectionField
import com.example.ui.components.subjectColor
import com.example.ui.theme.MonoNumberStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    step: Int,
    draft: WizardDraft,
    isBusy: Boolean,
    feasibilityDialogReport: PlannerFeasibilityReport?,
    onStepChange: (Int) -> Unit,
    onClose: () -> Unit,
    onSaveSubject: (String?, String, Int, Int, Int, com.example.domain.model.Priority) -> Unit,
    onDeleteSubject: (String) -> Unit,
    onSetLectureDuration: (Int) -> Unit,
    onSetTargetDate: (String) -> Unit,
    onUpdateRoutine: (
        wake: Int?, sleep: Int?,
        bfOn: Boolean, bfStart: Int?, bfDur: Int,
        lnOn: Boolean, lnStart: Int?, lnDur: Int,
        dnOn: Boolean, dnStart: Int?, dnDur: Int
    ) -> Unit,
    onSetAttendsLive: (Boolean) -> Unit,
    onSaveLiveClass: (String?, String, Int, Int, List<Int>) -> Unit,
    onDeleteLiveClass: (String) -> Unit,
    onSaveActivity: (String?, String, String, Int, Int, List<Int>, Boolean) -> Unit,
    onDeleteActivity: (String) -> Unit,
    onUpdatePreferences: (
        sessionMin: Int, shortBreak: Int, longBreak: Int, maxLectures: Int,
        morningIds: List<String>, dailyRev: Boolean, dppPractice: Boolean, weeklyTest: Boolean
    ) -> Unit,
    onEvaluateFeasibility: () -> PlannerFeasibilityReport?,
    onGenerateClick: (forceProceed: Boolean) -> Unit,
    onDismissFeasibilityDialog: () -> Unit
) {
    var validationError by remember(step) { mutableStateOf<String?>(null) }

    BackHandler {
        if (step > 1) onStepChange(step - 1) else onClose()
    }

    if (feasibilityDialogReport != null) {
        FeasibilityWarningDialog(
            report = feasibilityDialogReport,
            onAdjustPlan = onDismissFeasibilityDialog,
            onGenerateAnyway = { onGenerateClick(true) }
        )
    }

    fun validateAndAdvance() {
        validationError = when (step) {
            1 -> {
                if (draft.subjects.isEmpty()) "Add at least one subject before continuing."
                else if (draft.subjects.none { it.pendingLectures > 0 || it.pendingAssignments > 0 || it.pendingRevisionTopics > 0 })
                    "Add at least one pending lecture, assignment, or revision topic."
                else null
            }
            2 -> if (draft.averageLectureMinutes == null) "Select or enter your average lecture duration." else null
            3 -> {
                val t = draft.targetDateIso
                if (t == null) "Select a target completion date."
                else if (DateTimeUtil.daysBetween(DateTimeUtil.todayIso(), t) < 0)
                    "Target completion date cannot be in the past."
                else null
            }
            4 -> {
                if (draft.wakeUpMinutes == null || draft.sleepMinutes == null)
                    "Select both your wake-up time and sleep time."
                else if (draft.wakeUpMinutes == draft.sleepMinutes)
                    "Wake-up time and sleep time cannot be identical."
                else null
            }
            5 -> {
                when (draft.attendsLiveClasses) {
                    null -> "Please select Yes or No."
                    true -> if (draft.liveClasses.isEmpty()) "Add at least one live class or switch to No." else null
                    false -> null
                }
            }
            else -> null
        }
        if (validationError == null && step < 7) {
            onStepChange(step + 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Setup Your Planner", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Step $step of 7",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { if (step > 1) onStepChange(step - 1) else onClose() },
                        modifier = Modifier.testTag("wizard_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    if (validationError != null) {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (step > 1) {
                            OutlinedButton(
                                onClick = { onStepChange(step - 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("wizard_prev_button")
                            ) {
                                Text("Previous")
                            }
                        }
                        if (step < 7) {
                            Button(
                                onClick = { validateAndAdvance() },
                                modifier = Modifier
                                    .weight(2f)
                                    .height(50.dp)
                                    .testTag("wizard_next_button")
                            ) {
                                Text("Continue")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                            }
                        } else {
                            Button(
                                onClick = { onGenerateClick(false) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(2f)
                                    .height(52.dp)
                                    .testTag("generate_my_planner_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Generate My Planner", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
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
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
            ) {
                LinearProgressIndicator(
                    progress = { step / 7f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                )

                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "wizard_step"
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (currentStep) {
                            1 -> Step1Subjects(
                                subjects = draft.subjects,
                                onSaveSubject = { id, n, l, a, r, p ->
                                    validationError = null
                                    onSaveSubject(id, n, l, a, r, p)
                                },
                                onDeleteSubject = onDeleteSubject
                            )
                            2 -> Step2LectureDuration(
                                selectedMinutes = draft.averageLectureMinutes,
                                onSelectMinutes = {
                                    validationError = null
                                    onSetLectureDuration(it)
                                }
                            )
                            3 -> Step3TargetDate(
                                draft = draft,
                                onSelectDate = {
                                    validationError = null
                                    onSetTargetDate(it)
                                },
                                onEvaluateFeasibility = onEvaluateFeasibility
                            )
                            4 -> Step4DailyRoutine(
                                draft = draft,
                                onUpdate = { w, s, bOn, bSt, bDur, lOn, lSt, lDur, dOn, dSt, dDur ->
                                    validationError = null
                                    onUpdateRoutine(w, s, bOn, bSt, bDur, lOn, lSt, lDur, dOn, dSt, dDur)
                                }
                            )
                            5 -> Step5LiveClasses(
                                attendsLive = draft.attendsLiveClasses,
                                liveClasses = draft.liveClasses,
                                extraActivities = draft.extraActivities,
                                onSetAttends = {
                                    validationError = null
                                    onSetAttendsLive(it)
                                },
                                onSaveClass = { id, n, st, en, d ->
                                    validationError = null
                                    onSaveLiveClass(id, n, st, en, d)
                                },
                                onDeleteClass = onDeleteLiveClass
                            )
                            6 -> Step6ExtraActivities(
                                liveClasses = draft.liveClasses,
                                activities = draft.extraActivities,
                                onSaveActivity = onSaveActivity,
                                onDeleteActivity = onDeleteActivity
                            )
                            7 -> Step7StudyPreferences(
                                draft = draft,
                                onUpdate = onUpdatePreferences
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Step1Subjects(
    subjects: List<Subject>,
    onSaveSubject: (String?, String, Int, Int, Int, com.example.domain.model.Priority) -> Unit,
    onDeleteSubject: (String) -> Unit
) {
    var editingSubject by remember { mutableStateOf<Subject?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    if (showEditor) {
        SubjectEditorDialog(
            initial = editingSubject,
            onDismiss = { showEditor = false; editingSubject = null },
            onSave = { name, lec, dpp, rev, pri ->
                onSaveSubject(editingSubject?.id, name, lec, dpp, rev, pri)
                showEditor = false
                editingSubject = null
            }
        )
    }

    Text("Backlog & Subjects", style = MaterialTheme.typography.headlineMedium)
    Text(
        "Add every subject you want to study. You can set lecture count to 0 for assignment-only or revision-only subjects.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (subjects.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Rounded.MenuBook,
            title = "No Subjects Added Yet",
            subtitle = "Start by adding your first subject and its pending backlog.",
            action = {
                Button(
                    onClick = { editingSubject = null; showEditor = true },
                    modifier = Modifier.testTag("add_first_subject_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Subject")
                }
            }
        )
    } else {
        subjects.forEach { sub ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = subjectColor(sub.colorIndex),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.size(width = 6.dp, height = 44.dp)
                    ) {}
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(sub.name, style = MaterialTheme.typography.titleMedium)
                            PriorityBadge(sub.priorityEnum)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${sub.pendingLectures} lectures • ${sub.pendingAssignments} DPPs • ${sub.pendingRevisionTopics} revisions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { editingSubject = sub; showEditor = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${sub.name}")
                    }
                    IconButton(onClick = { onDeleteSubject(sub.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${sub.name}")
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { editingSubject = null; showEditor = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("add_another_subject_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Add Another Subject")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step2LectureDuration(
    selectedMinutes: Int?,
    onSelectMinutes: (Int) -> Unit
) {
    val quickOptions = listOf(
        30 to "30 min",
        60 to "1 hour",
        90 to "1.5 hours",
        120 to "2 hours",
        150 to "2.5 hours",
        180 to "3 hours"
    )
    var showCustom by remember { mutableStateOf(false) }
    var customHours by remember { mutableStateOf(selectedMinutes?.let { (it / 60).toString() } ?: "") }
    var customMins by remember { mutableStateOf(selectedMinutes?.let { (it % 60).toString() } ?: "") }

    Text("What is the average duration of one lecture?", style = MaterialTheme.typography.headlineMedium)
    Text(
        "This helps convert your lecture backlog into accurate daily study hours.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        quickOptions.forEach { (mins, label) ->
            FilterChip(
                selected = selectedMinutes == mins && !showCustom,
                onClick = {
                    showCustom = false
                    onSelectMinutes(mins)
                },
                label = { Text(label) },
                modifier = Modifier.testTag("duration_chip_$mins")
            )
        }
        FilterChip(
            selected = showCustom || (selectedMinutes != null && quickOptions.none { it.first == selectedMinutes }),
            onClick = { showCustom = true },
            label = { Text("Custom") },
            modifier = Modifier.testTag("duration_chip_custom")
        )
    }

    if (showCustom || (selectedMinutes != null && quickOptions.none { it.first == selectedMinutes })) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = customHours,
                onValueChange = {
                    if (it.all(Char::isDigit)) {
                        customHours = it
                        val total = (it.toIntOrNull() ?: 0) * 60 + (customMins.toIntOrNull() ?: 0)
                        if (total >= 15) onSelectMinutes(total)
                    }
                },
                label = { Text("Hours") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = customMins,
                onValueChange = {
                    if (it.all(Char::isDigit)) {
                        customMins = it
                        val total = (customHours.toIntOrNull() ?: 0) * 60 + (it.toIntOrNull() ?: 0)
                        if (total >= 15) onSelectMinutes(total)
                    }
                },
                label = { Text("Minutes") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (selectedMinutes != null) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Selected duration: ${DateTimeUtil.formatDuration(selectedMinutes)} per lecture",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

@Composable
private fun Step3TargetDate(
    draft: WizardDraft,
    onSelectDate: (String) -> Unit,
    onEvaluateFeasibility: () -> PlannerFeasibilityReport?
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val todayIso = remember { DateTimeUtil.todayIso() }

    if (showDatePicker) {
        OnTrackDatePickerDialog(
            initialDateIso = draft.targetDateIso,
            onDismiss = { showDatePicker = false },
            onConfirm = {
                onSelectDate(it)
                showDatePicker = false
            }
        )
    }

    Text("When do you want to complete your backlog?", style = MaterialTheme.typography.headlineMedium)
    Text(
        "Today is ${DateTimeUtil.formatDateReadable(todayIso)}. Pick your target date manually.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showDatePicker = true }
            .testTag("target_date_picker_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Target Completion Date", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = draft.targetDateIso?.let { DateTimeUtil.formatDateReadable(it) } ?: "Tap to choose date",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (draft.targetDateIso != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick target date", tint = MaterialTheme.colorScheme.primary)
        }
    }

    val chosen = draft.targetDateIso
    if (chosen != null) {
        val diff = DateTimeUtil.daysBetween(todayIso, chosen)
        if (diff < 0) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        "Selected date is in the past. Please choose today or a future date.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            val remainingDaysInclusive = diff + 1
            val totalLec = draft.subjects.sumOf { it.pendingLectures }
            val avgMin = draft.averageLectureMinutes ?: 60
            val estHours = (totalLec * avgMin) / 60.0
            val reqPerDay = estHours / remainingDaysInclusive

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "$remainingDaysInclusive days remaining (including today)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Lecture workload alone: ${DateTimeUtil.formatHoursDecimal(estHours)} (~${DateTimeUtil.formatHoursDecimal(reqPerDay)}/day)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (reqPerDay > 10.0) {
                        Text(
                            "Warning: Over 10 hours/day of lectures alone looks unrealistic. Consider extending your date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Full feasibility if wake/sleep already chosen during edits
            val report = onEvaluateFeasibility()
            if (report != null && !report.isRealistic) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Note: Based on your routine, a realistic completion date is ${DateTimeUtil.formatDateReadable(report.estimatedRealisticCompletionDateIso)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Step4DailyRoutine(
    draft: WizardDraft,
    onUpdate: (
        wake: Int?, sleep: Int?,
        bfOn: Boolean, bfStart: Int?, bfDur: Int,
        lnOn: Boolean, lnStart: Int?, lnDur: Int,
        dnOn: Boolean, dnStart: Int?, dnDur: Int
    ) -> Unit
) {
    var activeTimeField by remember { mutableStateOf<String?>(null) }

    when (activeTimeField) {
        "wake" -> OnTrackTimePickerDialog("Wake-up Time", draft.wakeUpMinutes ?: 420, { activeTimeField = null }) {
            onUpdate(it, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
            activeTimeField = null
        }
        "sleep" -> OnTrackTimePickerDialog("Sleep Time", draft.sleepMinutes ?: 1380, { activeTimeField = null }) {
            onUpdate(draft.wakeUpMinutes, it, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
            activeTimeField = null
        }
        "breakfast" -> OnTrackTimePickerDialog("Breakfast Time", draft.breakfastStartMinutes ?: 480, { activeTimeField = null }) {
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, true, it, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
            activeTimeField = null
        }
        "lunch" -> OnTrackTimePickerDialog("Lunch Time", draft.lunchStartMinutes ?: 780, { activeTimeField = null }) {
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, true, it, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
            activeTimeField = null
        }
        "dinner" -> OnTrackTimePickerDialog("Dinner Time", draft.dinnerStartMinutes ?: 1200, { activeTimeField = null }) {
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, true, it, draft.dinnerDurationMinutes)
            activeTimeField = null
        }
    }

    Text("Daily Routine", style = MaterialTheme.typography.headlineMedium)
    Text(
        "On Track will never schedule study tasks during your sleep or meal hours.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    TimeSelectionField(
        label = "Wake-up Time *",
        minutes = draft.wakeUpMinutes,
        testTag = "wake_up_time_field",
        onClick = { activeTimeField = "wake" }
    )
    TimeSelectionField(
        label = "Sleep Time *",
        minutes = draft.sleepMinutes,
        testTag = "sleep_time_field",
        onClick = { activeTimeField = "sleep" }
    )

    MealRoutineToggleRow(
        title = "Breakfast (Optional)",
        enabled = draft.breakfastEnabled,
        startMinutes = draft.breakfastStartMinutes,
        durationMinutes = draft.breakfastDurationMinutes,
        onToggle = { enabled ->
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, enabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
        },
        onPickTime = { activeTimeField = "breakfast" },
        onDurationChange = { dur ->
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, dur, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
        }
    )

    MealRoutineToggleRow(
        title = "Lunch (Optional)",
        enabled = draft.lunchEnabled,
        startMinutes = draft.lunchStartMinutes,
        durationMinutes = draft.lunchDurationMinutes,
        onToggle = { enabled ->
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, enabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
        },
        onPickTime = { activeTimeField = "lunch" },
        onDurationChange = { dur ->
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, dur, draft.dinnerEnabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
        }
    )

    MealRoutineToggleRow(
        title = "Dinner (Optional)",
        enabled = draft.dinnerEnabled,
        startMinutes = draft.dinnerStartMinutes,
        durationMinutes = draft.dinnerDurationMinutes,
        onToggle = { enabled ->
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, enabled, draft.dinnerStartMinutes, draft.dinnerDurationMinutes)
        },
        onPickTime = { activeTimeField = "dinner" },
        onDurationChange = { dur ->
            onUpdate(draft.wakeUpMinutes, draft.sleepMinutes, draft.breakfastEnabled, draft.breakfastStartMinutes, draft.breakfastDurationMinutes, draft.lunchEnabled, draft.lunchStartMinutes, draft.lunchDurationMinutes, draft.dinnerEnabled, draft.dinnerStartMinutes, dur)
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealRoutineToggleRow(
    title: String,
    enabled: Boolean,
    startMinutes: Int?,
    durationMinutes: Int,
    onToggle: (Boolean) -> Unit,
    onPickTime: () -> Unit,
    onDurationChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            if (enabled) {
                TimeSelectionField(
                    label = "Start Time",
                    minutes = startMinutes,
                    testTag = "${title.lowercase()}_time_field",
                    onClick = onPickTime
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 30, 45, 60).forEach { dur ->
                        FilterChip(
                            selected = durationMinutes == dur,
                            onClick = { onDurationChange(dur) },
                            label = { Text("${dur}m") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Step5LiveClasses(
    attendsLive: Boolean?,
    liveClasses: List<LiveClass>,
    extraActivities: List<ExtraActivity>,
    onSetAttends: (Boolean) -> Unit,
    onSaveClass: (String?, String, Int, Int, List<Int>) -> Unit,
    onDeleteClass: (String) -> Unit
) {
    var editing by remember { mutableStateOf<LiveClass?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    if (showEditor) {
        LiveClassEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false; editing = null },
            onSave = { n, st, en, d ->
                onSaveClass(editing?.id, n, st, en, d)
                showEditor = false
                editing = null
            }
        )
    }

    Text("Do you attend live classes?", style = MaterialTheme.typography.headlineMedium)
    Text(
        "Live class hours are reserved as occupied time so backlog study sessions never overlap them.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ChoiceOptionCard(
            title = "Yes",
            subtitle = "Add my live schedule",
            selected = attendsLive == true,
            onClick = { onSetAttends(true) },
            modifier = Modifier.weight(1f).testTag("live_classes_yes")
        )
        ChoiceOptionCard(
            title = "No",
            subtitle = "Self-study only",
            selected = attendsLive == false,
            onClick = { onSetAttends(false) },
            modifier = Modifier.weight(1f).testTag("live_classes_no")
        )
    }

    if (attendsLive == true) {
        val overlaps = PlannerEngine.detectScheduleOverlaps(liveClasses, extraActivities)
        if (overlaps.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    overlaps.forEach { Text("Overlap: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer) }
                }
            }
        }

        if (liveClasses.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.School,
                title = "No Live Classes Added",
                subtitle = "Add each live class with its timing and days of the week.",
                action = {
                    Button(
                        onClick = { editing = null; showEditor = true },
                        modifier = Modifier.testTag("add_live_class_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add Live Class")
                    }
                }
            )
        } else {
            liveClasses.forEach { lc ->
                Card(
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lc.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${DateTimeUtil.formatTime12h(lc.startMinutes)} – ${DateTimeUtil.formatTime12h(lc.endMinutes)}",
                                style = MonoNumberStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                lc.daysOfWeek.joinToString(", ") { DateTimeUtil.dayShortName(it) },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { editing = lc; showEditor = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit live class")
                        }
                        IconButton(onClick = { onDeleteClass(lc.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete live class")
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { editing = null; showEditor = true },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Another Live Class")
            }
        }
    }
}

@Composable
private fun Step6ExtraActivities(
    liveClasses: List<LiveClass>,
    activities: List<ExtraActivity>,
    onSaveActivity: (String?, String, String, Int, Int, List<Int>, Boolean) -> Unit,
    onDeleteActivity: (String) -> Unit
) {
    var editing by remember { mutableStateOf<ExtraActivity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    if (showEditor) {
        ExtraActivityEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false; editing = null },
            onSave = { n, cat, st, en, d, rep ->
                onSaveActivity(editing?.id, n, cat, st, en, d, rep)
                showEditor = false
                editing = null
            }
        )
    }

    Text("Do you have any other daily activities?", style = MaterialTheme.typography.headlineMedium)
    Text(
        "Reserve time for school/college, coaching, tuition, gym, travel, household work, or personal routines. This step is optional.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val overlaps = PlannerEngine.detectScheduleOverlaps(liveClasses, activities)
    if (overlaps.isNotEmpty()) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                overlaps.forEach { Text("Overlap: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer) }
            }
        }
    }

    if (activities.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Rounded.Schedule,
            title = "No Extra Activities Added",
            subtitle = "You can add commitments like College, Gym, or Travel, or tap Continue if your day is open.",
            action = {
                OutlinedButton(
                    onClick = { editing = null; showEditor = true },
                    modifier = Modifier.testTag("add_activity_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Activity")
                }
            }
        )
    } else {
        activities.forEach { act ->
            Card(
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(act.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${DateTimeUtil.formatTime12h(act.startMinutes)} – ${DateTimeUtil.formatTime12h(act.endMinutes)} • ${act.category}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            act.daysOfWeek.joinToString(", ") { DateTimeUtil.dayShortName(it) } +
                                if (act.repeatWeekly) " (Weekly)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { editing = act; showEditor = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit activity")
                    }
                    IconButton(onClick = { onDeleteActivity(act.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete activity")
                    }
                }
            }
        }
        OutlinedButton(
            onClick = { editing = null; showEditor = true },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Add Another Activity")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step7StudyPreferences(
    draft: WizardDraft,
    onUpdate: (Int, Int, Int, Int, List<String>, Boolean, Boolean, Boolean) -> Unit
) {
    Text("Study Preferences", style = MaterialTheme.typography.headlineMedium)
    Text(
        "Customize session lengths, breaks, and daily limits before generating your timetable.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    PreferenceChipSection(
        title = "Preferred Study Session Duration",
        options = listOf(45 to "45m", 60 to "60m", 90 to "90m", 120 to "2h"),
        selectedValue = draft.preferredSessionMinutes,
        onSelect = {
            onUpdate(it, draft.shortBreakMinutes, draft.longBreakMinutes, draft.maxBacklogLecturesPerDay, draft.morningPreferredSubjectIds, draft.includeDailyRevision, draft.includeDppPractice, draft.includeWeeklyRevisionAndTests)
        }
    )

    PreferenceChipSection(
        title = "Short Break Duration",
        options = listOf(5 to "5m", 10 to "10m", 15 to "15m", 20 to "20m"),
        selectedValue = draft.shortBreakMinutes,
        onSelect = {
            onUpdate(draft.preferredSessionMinutes, it, draft.longBreakMinutes, draft.maxBacklogLecturesPerDay, draft.morningPreferredSubjectIds, draft.includeDailyRevision, draft.includeDppPractice, draft.includeWeeklyRevisionAndTests)
        }
    )

    PreferenceChipSection(
        title = "Long Break Duration (after 2 sessions)",
        options = listOf(15 to "15m", 25 to "25m", 30 to "30m", 45 to "45m"),
        selectedValue = draft.longBreakMinutes,
        onSelect = {
            onUpdate(draft.preferredSessionMinutes, draft.shortBreakMinutes, it, draft.maxBacklogLecturesPerDay, draft.morningPreferredSubjectIds, draft.includeDailyRevision, draft.includeDppPractice, draft.includeWeeklyRevisionAndTests)
        }
    )

    PreferenceChipSection(
        title = "Max Backlog Lectures Per Day",
        options = listOf(2 to "2/day", 3 to "3/day", 4 to "4/day", 5 to "5/day", 6 to "6/day"),
        selectedValue = draft.maxBacklogLecturesPerDay,
        onSelect = {
            onUpdate(draft.preferredSessionMinutes, draft.shortBreakMinutes, draft.longBreakMinutes, it, draft.morningPreferredSubjectIds, draft.includeDailyRevision, draft.includeDppPractice, draft.includeWeeklyRevisionAndTests)
        }
    )

    if (draft.subjects.isNotEmpty()) {
        Text("Preferred Subjects for Morning Study (Optional)", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            draft.subjects.forEach { sub ->
                val selected = sub.id in draft.morningPreferredSubjectIds
                FilterChip(
                    selected = selected,
                    onClick = {
                        val updated = if (selected) draft.morningPreferredSubjectIds - sub.id
                        else draft.morningPreferredSubjectIds + sub.id
                        onUpdate(draft.preferredSessionMinutes, draft.shortBreakMinutes, draft.longBreakMinutes, draft.maxBacklogLecturesPerDay, updated, draft.includeDailyRevision, draft.includeDppPractice, draft.includeWeeklyRevisionAndTests)
                    },
                    label = { Text(sub.name) }
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PreferenceSwitchRow("Include Daily Revision", draft.includeDailyRevision) {
                onUpdate(draft.preferredSessionMinutes, draft.shortBreakMinutes, draft.longBreakMinutes, draft.maxBacklogLecturesPerDay, draft.morningPreferredSubjectIds, it, draft.includeDppPractice, draft.includeWeeklyRevisionAndTests)
            }
            PreferenceSwitchRow("Include DPP / Assignment Practice", draft.includeDppPractice) {
                onUpdate(draft.preferredSessionMinutes, draft.shortBreakMinutes, draft.longBreakMinutes, draft.maxBacklogLecturesPerDay, draft.morningPreferredSubjectIds, draft.includeDailyRevision, it, draft.includeWeeklyRevisionAndTests)
            }
            PreferenceSwitchRow("Include Weekly Revision & Tests", draft.includeWeeklyRevisionAndTests) {
                onUpdate(draft.preferredSessionMinutes, draft.shortBreakMinutes, draft.longBreakMinutes, draft.maxBacklogLecturesPerDay, draft.morningPreferredSubjectIds, draft.includeDailyRevision, draft.includeDppPractice, it)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferenceChipSection(
    title: String,
    options: List<Pair<Int, String>>,
    selectedValue: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = selectedValue == value,
                    onClick = { onSelect(value) },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChoiceOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
