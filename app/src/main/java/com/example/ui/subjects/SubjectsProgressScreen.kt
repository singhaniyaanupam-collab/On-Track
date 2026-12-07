package com.example.ui.subjects

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.model.Priority
import com.example.domain.model.Subject
import com.example.domain.model.SubjectProgressItem
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PriorityBadge
import com.example.ui.components.subjectColor
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.wizard.SubjectEditorDialog
import kotlin.math.roundToInt

@Composable
fun SubjectsProgressScreen(
    subjectProgress: List<SubjectProgressItem>,
    onSaveSubject: (Subject) -> Unit,
    onDeleteSubject: (String) -> Unit,
    onRegenerateRequested: () -> Unit
) {
    var editingSubject by remember { mutableStateOf<Subject?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showRegenBanner by remember { mutableStateOf(false) }

    if (showEditor) {
        SubjectEditorDialog(
            initial = editingSubject,
            onDismiss = { showEditor = false; editingSubject = null },
            onSave = { name, lec, dpp, rev, pri ->
                val base = editingSubject ?: Subject(colorIndex = subjectProgress.size % 10)
                onSaveSubject(
                    base.copy(
                        name = name,
                        pendingLectures = lec,
                        pendingAssignments = dpp,
                        pendingRevisionTopics = rev,
                        priority = pri.name
                    )
                )
                showEditor = false
                editingSubject = null
                showRegenBanner = true
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingSubject = null; showEditor = true },
                modifier = Modifier.testTag("subjects_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add subject")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showRegenBanner) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    "Backlog updated. Regenerate your remaining timetable to include these changes (completed tasks stay safe).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    showRegenBanner = false
                                    onRegenerateRequested()
                                }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Regenerate")
                                }
                            }
                        }
                    }
                }

                if (subjectProgress.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.MenuBook,
                            title = "No Subjects Yet",
                            subtitle = "Add your subjects and pending backlog counts to track progress.",
                            action = {
                                Button(onClick = { editingSubject = null; showEditor = true }) {
                                    Text("Add Subject")
                                }
                            }
                        )
                    }
                } else {
                    items(subjectProgress, key = { it.subject.id }) { item ->
                        val sub = item.subject
                        val accent = subjectColor(sub.colorIndex)

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(sub.name, style = MaterialTheme.typography.titleMedium)
                                            PriorityBadge(sub.priorityEnum)
                                        }
                                    }
                                    Text(
                                        text = "${item.completionPercent.roundToInt()}%",
                                        style = MonoNumberStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                    IconButton(onClick = { editingSubject = sub; showEditor = true }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${sub.name}")
                                    }
                                    IconButton(onClick = {
                                        onDeleteSubject(sub.id)
                                        showRegenBanner = true
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${sub.name}")
                                    }
                                }

                                LinearProgressIndicator(
                                    progress = { (item.completionPercent / 100f).coerceIn(0f, 1f) },
                                    color = accent,
                                    modifier = Modifier.fillMaxWidth().height(8.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    StatBlock("Lectures", item.completedLectures, item.pendingLectures, item.totalLectures)
                                    StatBlock("DPPs / Assign.", item.completedAssignments, item.pendingAssignments, item.totalAssignments)
                                    StatBlock("Revisions", item.completedRevisionTopics, item.pendingRevisionTopics, item.totalRevisionTopics)
                                }

                                OutlinedButton(
                                    onClick = { editingSubject = sub; showEditor = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Update Backlog Counts")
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
private fun StatBlock(label: String, completed: Int, pending: Int, total: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("$completed / $total done", style = MonoNumberStyle, fontWeight = FontWeight.SemiBold)
        Text("$pending pending", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
