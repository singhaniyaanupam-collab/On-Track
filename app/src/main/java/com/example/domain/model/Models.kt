package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class Priority(val label: String, val weight: Int) {
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    LOW("Low", 1);

    companion object {
        fun safeValueOf(raw: String?): Priority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskType(val label: String, val isStudyWork: Boolean) {
    LECTURE("Lecture", true),
    DPP("DPP / Assignment", true),
    REVISION("Revision", true),
    WEEKLY_TEST("Weekly Revision & Test", true),
    LIVE_CLASS("Live Class", false),
    BREAK("Break", false),
    EXTRA_ACTIVITY("Extra Activity", false),
    MEAL("Meal", false);

    companion object {
        fun safeValueOf(raw: String?): TaskType =
            entries.firstOrNull { it.name == raw } ?: LECTURE
    }
}

enum class TaskStatus(val label: String) {
    PENDING("Pending"),
    COMPLETED("Completed"),
    SKIPPED("Skipped"),
    RESCHEDULED("Rescheduled");

    companion object {
        fun safeValueOf(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class PlannerConfig(
    @DocumentId val id: String = "config",
    val userId: String = "",
    val averageLectureMinutes: Int = 60,
    val targetDateIso: String = "",
    val wakeUpMinutes: Int = 420,
    val sleepMinutes: Int = 1380,
    val breakfastEnabled: Boolean = false,
    val breakfastStartMinutes: Int = 480,
    val breakfastDurationMinutes: Int = 30,
    val lunchEnabled: Boolean = false,
    val lunchStartMinutes: Int = 780,
    val lunchDurationMinutes: Int = 45,
    val dinnerEnabled: Boolean = false,
    val dinnerStartMinutes: Int = 1200,
    val dinnerDurationMinutes: Int = 45,
    val preferredSessionMinutes: Int = 60,
    val shortBreakMinutes: Int = 10,
    val longBreakMinutes: Int = 25,
    val maxBacklogLecturesPerDay: Int = 4,
    val morningPreferredSubjectIds: List<String> = emptyList(),
    val includeDailyRevision: Boolean = true,
    val includeDppPractice: Boolean = true,
    val includeWeeklyRevisionAndTests: Boolean = true,
    val attendsLiveClasses: Boolean = false,
    val hasGeneratedPlanner: Boolean = false,
    val plannerGeneratedAtIso: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Subject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val pendingLectures: Int = 0,
    val completedLectures: Int = 0,
    val pendingAssignments: Int = 0,
    val completedAssignments: Int = 0,
    val pendingRevisionTopics: Int = 0,
    val completedRevisionTopics: Int = 0,
    val priority: String = Priority.MEDIUM.name,
    val colorIndex: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val priorityEnum: Priority get() = Priority.safeValueOf(priority)
    val totalLectures: Int get() = pendingLectures + completedLectures
    val totalAssignments: Int get() = pendingAssignments + completedAssignments
    val totalRevisionTopics: Int get() = pendingRevisionTopics + completedRevisionTopics
}

@Keep
@IgnoreExtraProperties
data class LiveClass(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val startMinutes: Int = 540,
    val endMinutes: Int = 600,
    val daysOfWeek: List<Int> = emptyList(), // 1=Mon .. 7=Sun
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExtraActivity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "Personal",
    val startMinutes: Int = 960,
    val endMinutes: Int = 1020,
    val daysOfWeek: List<Int> = emptyList(), // 1=Mon .. 7=Sun
    val repeatWeekly: Boolean = true,
    val specificDateIso: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateIso: String = "",
    val startMinutes: Int = 0,
    val endMinutes: Int = 60,
    val title: String = "",
    val subjectId: String? = null,
    val subjectName: String? = null,
    val taskType: String = TaskType.LECTURE.name,
    val status: String = TaskStatus.PENDING.name,
    val actualMinutes: Int = 0,
    val unitCount: Int = 1,
    val notes: String? = null,
    val manual: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val taskTypeEnum: TaskType get() = TaskType.safeValueOf(taskType)
    val statusEnum: TaskStatus get() = TaskStatus.safeValueOf(status)
    val durationMinutes: Int get() = (endMinutes - startMinutes).coerceAtLeast(0)
}

/**
 * Wizard Draft State: starts completely empty with NO pre-assigned student values.
 */
data class WizardDraft(
    val subjects: List<Subject> = emptyList(),
    val averageLectureMinutes: Int? = null,
    val targetDateIso: String? = null,
    val wakeUpMinutes: Int? = null,
    val sleepMinutes: Int? = null,
    val breakfastEnabled: Boolean = false,
    val breakfastStartMinutes: Int? = null,
    val breakfastDurationMinutes: Int = 30,
    val lunchEnabled: Boolean = false,
    val lunchStartMinutes: Int? = null,
    val lunchDurationMinutes: Int = 45,
    val dinnerEnabled: Boolean = false,
    val dinnerStartMinutes: Int? = null,
    val dinnerDurationMinutes: Int = 45,
    val attendsLiveClasses: Boolean? = null,
    val liveClasses: List<LiveClass> = emptyList(),
    val extraActivities: List<ExtraActivity> = emptyList(),
    val preferredSessionMinutes: Int = 60,
    val shortBreakMinutes: Int = 10,
    val longBreakMinutes: Int = 25,
    val maxBacklogLecturesPerDay: Int = 4,
    val morningPreferredSubjectIds: List<String> = emptyList(),
    val includeDailyRevision: Boolean = true,
    val includeDppPractice: Boolean = true,
    val includeWeeklyRevisionAndTests: Boolean = true
)

data class PlannerFeasibilityReport(
    val totalPendingLectures: Int,
    val totalPendingAssignments: Int,
    val totalPendingRevisionTopics: Int,
    val totalEstimatedWorkloadHours: Double,
    val availableStudyHours: Double,
    val remainingDays: Int,
    val requiredStudyHoursPerDay: Double,
    val averageAvailableHoursPerDay: Double,
    val isRealistic: Boolean,
    val estimatedRealisticCompletionDateIso: String,
    val warnings: List<String>,
    val suggestions: List<String>
)

data class RescheduleSlotOption(
    val dateIso: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val label: String
)

data class PlannerDataBundle(
    val config: PlannerConfig?,
    val subjects: List<Subject>,
    val liveClasses: List<LiveClass>,
    val extraActivities: List<ExtraActivity>,
    val tasks: List<StudyTask>
)

data class SubjectProgressItem(
    val subject: Subject,
    val totalLectures: Int,
    val completedLectures: Int,
    val pendingLectures: Int,
    val totalAssignments: Int,
    val completedAssignments: Int,
    val pendingAssignments: Int,
    val totalRevisionTopics: Int,
    val completedRevisionTopics: Int,
    val pendingRevisionTopics: Int,
    val completionPercent: Float
)

data class DailyStudyAnalyticsPoint(
    val dateIso: String,
    val shortLabel: String,
    val plannedMinutes: Int,
    val actualMinutes: Int
)

data class DashboardSummary(
    val todayIso: String,
    val daysRemaining: Int,
    val totalPendingLectures: Int,
    val totalCompletedLectures: Int,
    val totalPendingAssignments: Int,
    val totalCompletedAssignments: Int,
    val overallCompletionPercent: Float,
    val todayPlannedStudyMinutes: Int,
    val todayCompletedStudyMinutes: Int,
    val todayTotalStudyTasks: Int,
    val todayCompletedStudyTasks: Int,
    val weeklyPlannedMinutes: Int,
    val weeklyCompletedMinutes: Int,
    val currentStreakDays: Int,
    val subjectProgress: List<SubjectProgressItem>,
    val missedTasks: List<StudyTask>,
    val dailyChartPoints: List<DailyStudyAnalyticsPoint>
)
