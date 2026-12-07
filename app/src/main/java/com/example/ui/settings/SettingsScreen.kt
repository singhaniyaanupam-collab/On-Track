package com.example.ui.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerConfig
import com.example.domain.model.Subject
import com.example.domain.model.ThemeMode
import com.example.domain.util.DateTimeUtil
import com.example.ui.components.OnTrackDatePickerDialog
import com.example.ui.components.OnTrackTimePickerDialog
import com.example.ui.components.TimeSelectionField
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.wizard.ExtraActivityEditorDialog
import com.example.ui.wizard.LiveClassEditorDialog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: PlannerConfig?,
    subjects: List<Subject>,
    liveClasses: List<LiveClass>,
    extraActivities: List<ExtraActivity>,
    themeMode: ThemeMode,
    userEmail: String?,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUpdateConfig: (PlannerConfig) -> Unit,
    onSaveLiveClass: (LiveClass) -> Unit,
    onDeleteLiveClass: (String) -> Unit,
    onSaveActivity: (ExtraActivity) -> Unit,
    onDeleteActivity: (String) -> Unit,
    onManageSubjectsClick: () -> Unit,
    onRegenerateConfirmed: () -> Unit,
    onSignOutClick: () -> Unit
) {
    var showTargetDatePicker by remember { mutableStateOf(false) }
    var activeTimeTarget by remember { mutableStateOf<String?>(null) }
    var editingLiveClass by remember { mutableStateOf<LiveClass?>(null) }
    var showLiveClassDialog by remember { mutableStateOf(false) }
    var editingActivity by remember { mutableStateOf<ExtraActivity?>(null) }
    var showActivityDialog by remember { mutableStateOf(false) }
    var showRegenConfirm by remember { mutableStateOf(false) }

    if (config != null) {
        if (showTargetDatePicker) {
            OnTrackDatePickerDialog(
                initialDateIso = config.targetDateIso,
                onDismiss = { showTargetDatePicker = false },
                onConfirm = { newIso ->
                    if (DateTimeUtil.daysBetween(DateTimeUtil.todayIso(), newIso) >= 0) {
                        onUpdateConfig(config.copy(targetDateIso = newIso))
                    }
                    showTargetDatePicker = false
                }
            )
        }

        when (activeTimeTarget) {
            "wake" -> OnTrackTimePickerDialog("Wake-up Time", config.wakeUpMinutes, { activeTimeTarget = null }) {
                onUpdateConfig(config.copy(wakeUpMinutes = it)); activeTimeTarget = null
            }
            "sleep" -> OnTrackTimePickerDialog("Sleep Time", config.sleepMinutes, { activeTimeTarget = null }) {
                onUpdateConfig(config.copy(sleepMinutes = it)); activeTimeTarget = null
            }
            "breakfast" -> OnTrackTimePickerDialog("Breakfast Time", config.breakfastStartMinutes, { activeTimeTarget = null }) {
                onUpdateConfig(config.copy(breakfastEnabled = true, breakfastStartMinutes = it)); activeTimeTarget = null
            }
            "lunch" -> OnTrackTimePickerDialog("Lunch Time", config.lunchStartMinutes, { activeTimeTarget = null }) {
                onUpdateConfig(config.copy(lunchEnabled = true, lunchStartMinutes = it)); activeTimeTarget = null
            }
            "dinner" -> OnTrackTimePickerDialog("Dinner Time", config.dinnerStartMinutes, { activeTimeTarget = null }) {
                onUpdateConfig(config.copy(dinnerEnabled = true, dinnerStartMinutes = it)); activeTimeTarget = null
            }
        }
    }

    if (showLiveClassDialog) {
        LiveClassEditorDialog(
            initial = editingLiveClass,
            onDismiss = { showLiveClassDialog = false; editingLiveClass = null },
            onSave = { name, st, en, days ->
                val base = editingLiveClass ?: LiveClass()
                onSaveLiveClass(base.copy(name = name, startMinutes = st, endMinutes = en, daysOfWeek = days))
                if (config != null && !config.attendsLiveClasses) {
                    onUpdateConfig(config.copy(attendsLiveClasses = true))
                }
                showLiveClassDialog = false; editingLiveClass = null
            }
        )
    }

    if (showActivityDialog) {
        ExtraActivityEditorDialog(
            initial = editingActivity,
            onDismiss = { showActivityDialog = false; editingActivity = null },
            onSave = { name, cat, st, en, days, rep ->
                val base = editingActivity ?: ExtraActivity()
                onSaveActivity(
                    base.copy(name = name, category = cat, startMinutes = st, endMinutes = en, daysOfWeek = days, repeatWeekly = rep)
                )
                showActivityDialog = false; editingActivity = null
            }
        )
    }

    if (showRegenConfirm) {
        AlertDialog(
            onDismissRequest = { showRegenConfirm = false },
            title = { Text("Regenerate Planner?") },
            text = {
                Text(
                    "Your updated subjects, target date, routine, live classes, and preferences will be used to rebuild pending sessions. All completed tasks will be preserved."
                )
            },
            confirmButton = {
                Button(
                    onClick = { showRegenConfirm = false; onRegenerateConfirmed() },
                    modifier = Modifier.testTag("confirm_regenerate_button")
                ) {
                    Text("Regenerate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegenConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Appearance
            item {
                SettingsSectionCard("Appearance") {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size)
                            ) {
                                Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                            }
                        }
                    }
                }
            }

            if (config != null) {
                // Regenerate CTA
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Rebuild Schedule", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Preserves all completed tasks while applying your latest changes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { showRegenConfirm = true },
                                modifier = Modifier.testTag("regenerate_planner_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Regenerate")
                            }
                        }
                    }
                }

                // Subjects Shortcut
                item {
                    SettingsSectionCard("Subjects & Backlog") {
                        Text(
                            "${subjects.size} subject(s) • ${subjects.sumOf { it.pendingLectures }} pending lectures",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(onClick = onManageSubjectsClick, modifier = Modifier.fillMaxWidth()) {
                            Text("Edit Subjects & Backlog")
                        }
                    }
                }

                // Target Date & Lecture Duration
                item {
                    SettingsSectionCard("Goal & Lecture Duration") {
                        OutlinedButton(
                            onClick = { showTargetDatePicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Target Date: ${DateTimeUtil.formatDateReadable(config.targetDateIso)}")
                        }

                        Text("Average Lecture Duration", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 60, 90, 120, 150, 180).forEach { mins ->
                                FilterChip(
                                    selected = config.averageLectureMinutes == mins,
                                    onClick = { onUpdateConfig(config.copy(averageLectureMinutes = mins)) },
                                    label = { Text(DateTimeUtil.formatDuration(mins)) }
                                )
                            }
                        }
                    }
                }

                // Daily Routine
                item {
                    SettingsSectionCard("Daily Routine & Meals") {
                        TimeSelectionField("Wake-up Time", config.wakeUpMinutes, testTag = "settings_wake") {
                            activeTimeTarget = "wake"
                        }
                        TimeSelectionField("Sleep Time", config.sleepMinutes, testTag = "settings_sleep") {
                            activeTimeTarget = "sleep"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Breakfast (${DateTimeUtil.formatTime12h(config.breakfastStartMinutes)})")
                            Switch(
                                checked = config.breakfastEnabled,
                                onCheckedChange = { onUpdateConfig(config.copy(breakfastEnabled = it)) }
                            )
                        }
                        if (config.breakfastEnabled) {
                            TimeSelectionField("Breakfast Time", config.breakfastStartMinutes, testTag = "settings_bf") {
                                activeTimeTarget = "breakfast"
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lunch (${DateTimeUtil.formatTime12h(config.lunchStartMinutes)})")
                            Switch(
                                checked = config.lunchEnabled,
                                onCheckedChange = { onUpdateConfig(config.copy(lunchEnabled = it)) }
                            )
                        }
                        if (config.lunchEnabled) {
                            TimeSelectionField("Lunch Time", config.lunchStartMinutes, testTag = "settings_ln") {
                                activeTimeTarget = "lunch"
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Dinner (${DateTimeUtil.formatTime12h(config.dinnerStartMinutes)})")
                            Switch(
                                checked = config.dinnerEnabled,
                                onCheckedChange = { onUpdateConfig(config.copy(dinnerEnabled = it)) }
                            )
                        }
                        if (config.dinnerEnabled) {
                            TimeSelectionField("Dinner Time", config.dinnerStartMinutes, testTag = "settings_dn") {
                                activeTimeTarget = "dinner"
                            }
                        }
                    }
                }

                // Live Classes
                item {
                    SettingsSectionCard("Live Classes (${liveClasses.size})") {
                        liveClasses.forEach { lc ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lc.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${DateTimeUtil.formatTime12h(lc.startMinutes)} – ${DateTimeUtil.formatTime12h(lc.endMinutes)}",
                                        style = MonoNumberStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingLiveClass = lc; showLiveClassDialog = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit live class")
                                }
                                IconButton(onClick = { onDeleteLiveClass(lc.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete live class")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { editingLiveClass = null; showLiveClassDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Live Class")
                        }
                    }
                }

                // Extra Activities
                item {
                    SettingsSectionCard("Extra Daily Activities (${extraActivities.size})") {
                        extraActivities.forEach { act ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(act.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${DateTimeUtil.formatTime12h(act.startMinutes)} – ${DateTimeUtil.formatTime12h(act.endMinutes)} • ${act.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingActivity = act; showActivityDialog = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit activity")
                                }
                                IconButton(onClick = { onDeleteActivity(act.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete activity")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { editingActivity = null; showActivityDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Extra Activity")
                        }
                    }
                }

                // Study & Break Preferences
                item {
                    SettingsSectionCard("Study & Break Preferences") {
                        Text("Max Backlog Lectures / Day", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3, 4, 5, 6, 8).forEach { cap ->
                                FilterChip(
                                    selected = config.maxBacklogLecturesPerDay == cap,
                                    onClick = { onUpdateConfig(config.copy(maxBacklogLecturesPerDay = cap)) },
                                    label = { Text("$cap/day") }
                                )
                            }
                        }
                        Text("Short Break / Long Break", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 15).forEach { sb ->
                                FilterChip(
                                    selected = config.shortBreakMinutes == sb,
                                    onClick = { onUpdateConfig(config.copy(shortBreakMinutes = sb)) },
                                    label = { Text("Short ${sb}m") }
                                )
                            }
                            listOf(20, 25, 30, 45).forEach { lb ->
                                FilterChip(
                                    selected = config.longBreakMinutes == lb,
                                    onClick = { onUpdateConfig(config.copy(longBreakMinutes = lb)) },
                                    label = { Text("Long ${lb}m") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Daily Revision")
                            Switch(
                                checked = config.includeDailyRevision,
                                onCheckedChange = { onUpdateConfig(config.copy(includeDailyRevision = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("DPP / Assignment Practice")
                            Switch(
                                checked = config.includeDppPractice,
                                onCheckedChange = { onUpdateConfig(config.copy(includeDppPractice = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Weekly Revision & Tests")
                            Switch(
                                checked = config.includeWeeklyRevisionAndTests,
                                onCheckedChange = { onUpdateConfig(config.copy(includeWeeklyRevisionAndTests = it)) }
                            )
                        }
                    }
                }
            }

            // Account
            item {
                SettingsSectionCard("Account") {
                    if (!userEmail.isNullOrBlank()) {
                        Text("Signed in as $userEmail", style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedButton(
                        onClick = onSignOutClick,
                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
