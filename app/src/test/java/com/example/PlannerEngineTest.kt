package com.example

import com.example.domain.engine.PlannerEngine
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerConfig
import com.example.domain.model.Priority
import com.example.domain.model.StudyTask
import com.example.domain.model.Subject
import com.example.domain.model.TaskStatus
import com.example.domain.model.TaskType
import com.example.domain.model.WizardDraft
import com.example.domain.util.DateTimeUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerEngineTest {

    @Test
    fun `wizard draft starts completely empty with no pre-assigned values`() {
        val draft = WizardDraft()
        assertTrue(draft.subjects.isEmpty())
        assertNull(draft.averageLectureMinutes)
        assertNull(draft.targetDateIso)
        assertNull(draft.wakeUpMinutes)
        assertNull(draft.sleepMinutes)
        assertNull(draft.attendsLiveClasses)
        assertTrue(draft.liveClasses.isEmpty())
        assertTrue(draft.extraActivities.isEmpty())
    }

    @Test
    fun `schedule never overlaps sleep, live classes, or extra activities and respects zero lecture subjects`() {
        val today = "2026-12-07"
        val target = "2026-12-12"
        val config = PlannerConfig(
            userId = "u1",
            averageLectureMinutes = 60,
            targetDateIso = target,
            wakeUpMinutes = 420, // 7:00 AM
            sleepMinutes = 1320, // 10:00 PM
            breakfastEnabled = true,
            breakfastStartMinutes = 480,
            breakfastDurationMinutes = 30,
            maxBacklogLecturesPerDay = 3,
            attendsLiveClasses = true,
            includeDailyRevision = true,
            includeDppPractice = true,
            includeWeeklyRevisionAndTests = false
        )
        val subjects = listOf(
            Subject(id = "s1", name = "Physics", pendingLectures = 5, pendingAssignments = 2, priority = Priority.HIGH.name),
            Subject(id = "s2", name = "Chemistry", pendingLectures = 0, pendingAssignments = 3, pendingRevisionTopics = 2, priority = Priority.MEDIUM.name)
        )
        val liveClasses = listOf(
            LiveClass(id = "lc1", name = "Math Live", startMinutes = 540, endMinutes = 660, daysOfWeek = listOf(1, 2, 3, 4, 5, 6, 7))
        )
        val activities = listOf(
            ExtraActivity(id = "a1", name = "Gym", category = "Exercise / Gym", startMinutes = 1020, endMinutes = 1080, daysOfWeek = listOf(1, 3, 5, 7), repeatWeekly = true)
        )

        val tasks = PlannerEngine.generateSchedule(
            config = config,
            subjects = subjects,
            liveClasses = liveClasses,
            extraActivities = activities,
            startDateIso = today
        )

        val studyTasks = tasks.filter { it.taskTypeEnum.isStudyWork }
        // All 5 lectures + 5 DPPs + 2 revisions accounted for (no silent drops!)
        assertEquals(5, studyTasks.count { it.taskTypeEnum == TaskType.LECTURE && it.unitCount > 0 })
        assertEquals(5, studyTasks.count { it.taskTypeEnum == TaskType.DPP && it.unitCount > 0 })
        assertEquals(2, studyTasks.count { it.subjectId == "s2" && it.taskTypeEnum == TaskType.REVISION && it.unitCount > 0 })

        // Verify no study task overlaps sleep, live classes, or extra activities, and no two tasks overlap
        tasks.groupBy { it.dateIso }.forEach { (_, dayTasks) ->
            for (t in dayTasks) {
                if (t.taskTypeEnum.isStudyWork) {
                    assertTrue("Task ${t.title} started before wake", t.startMinutes >= config.wakeUpMinutes)
                    assertTrue("Task ${t.title} ended after sleep", t.endMinutes <= config.sleepMinutes)
                }
            }
            val sorted = dayTasks.sortedBy { it.startMinutes }
            for (i in 0 until sorted.size - 1) {
                assertTrue(
                    "Overlap between ${sorted[i].title} and ${sorted[i + 1].title}",
                    sorted[i].endMinutes <= sorted[i + 1].startMinutes
                )
            }
        }
    }

    @Test
    fun `unrealistic target date reports feasibility warnings and still schedules all tasks`() {
        val today = "2026-12-07"
        val config = PlannerConfig(
            userId = "u1",
            averageLectureMinutes = 120,
            targetDateIso = today, // Only 1 day for 10 hours of lectures!
            wakeUpMinutes = 480,
            sleepMinutes = 1320,
            maxBacklogLecturesPerDay = 2
        )
        val subjects = listOf(
            Subject(id = "s1", name = "Biology", pendingLectures = 5, priority = Priority.HIGH.name)
        )

        val report = PlannerEngine.analyzeFeasibility(config, subjects, emptyList(), emptyList(), startDateIso = today)
        assertFalse(report.isRealistic)
        assertTrue(report.warnings.isNotEmpty())
        assertTrue(report.suggestions.isNotEmpty())
        assertTrue(DateTimeUtil.daysBetween(today, report.estimatedRealisticCompletionDateIso) > 0)

        val schedule = PlannerEngine.generateSchedule(config, subjects, emptyList(), emptyList(), startDateIso = today)
        assertEquals(5, schedule.count { it.taskTypeEnum == TaskType.LECTURE && it.unitCount > 0 })
    }

    @Test
    fun `regeneration preserves completed tasks and smart rescheduler avoids conflicts`() {
        val today = "2026-12-07"
        val config = PlannerConfig(
            userId = "u1",
            averageLectureMinutes = 60,
            targetDateIso = "2026-12-09",
            wakeUpMinutes = 480,
            sleepMinutes = 1320,
            maxBacklogLecturesPerDay = 2
        )
        val completedTask = StudyTask(
            id = "done_1",
            userId = "u1",
            dateIso = today,
            startMinutes = 540,
            endMinutes = 600,
            title = "Completed Physics Lecture #1",
            subjectId = "s1",
            taskType = TaskType.LECTURE.name,
            status = TaskStatus.COMPLETED.name,
            actualMinutes = 60,
            unitCount = 1
        )
        val missedTask = StudyTask(
            id = "missed_1",
            userId = "u1",
            dateIso = "2026-12-06",
            startMinutes = 540,
            endMinutes = 600,
            title = "Missed Math Lecture",
            subjectId = "s2",
            taskType = TaskType.LECTURE.name,
            status = TaskStatus.PENDING.name,
            unitCount = 1
        )
        val subjects = listOf(
            Subject(id = "s1", name = "Physics", pendingLectures = 2, completedLectures = 1, priority = Priority.HIGH.name)
        )

        val regenerated = PlannerEngine.generateSchedule(
            config = config,
            subjects = subjects,
            liveClasses = emptyList(),
            extraActivities = emptyList(),
            existingTasks = listOf(completedTask),
            startDateIso = today
        )

        assertTrue(regenerated.any { it.id == "done_1" && it.statusEnum == TaskStatus.COMPLETED })
        assertTrue(regenerated.none {
            it.id != "done_1" && it.dateIso == today && it.startMinutes < 600 && it.endMinutes > 540
        })

        val slots = PlannerEngine.findRescheduleSlots(
            task = missedTask,
            config = config,
            liveClasses = emptyList(),
            extraActivities = emptyList(),
            allExistingTasks = regenerated,
            fromDateIso = today
        )
        assertTrue(slots.isNotEmpty())
        val first = slots.first()
        assertNull(
            PlannerEngine.hasTimeOverlap(
                dateIso = first.dateIso,
                startMinutes = first.startMinutes,
                endMinutes = first.endMinutes,
                excludeTaskId = missedTask.id,
                allTasks = regenerated,
                config = config
            )
        )
    }

    @Test
    fun `overlap detector catches conflicting live class and activity`() {
        val lc = LiveClass(id = "1", name = "Chem Live", startMinutes = 600, endMinutes = 660, daysOfWeek = listOf(1, 3))
        val act = ExtraActivity(id = "2", name = "Travel", startMinutes = 630, endMinutes = 700, daysOfWeek = listOf(3, 5))
        val warnings = PlannerEngine.detectScheduleOverlaps(listOf(lc), listOf(act))
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("Wed"))
    }
}
