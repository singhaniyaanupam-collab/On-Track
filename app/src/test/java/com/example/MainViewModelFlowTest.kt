package com.example

import com.example.data.LocalFallbackPlannerRepository
import com.example.data.ThemePreferenceRepository
import com.example.domain.model.Priority
import com.example.domain.model.TaskStatus
import com.example.domain.model.TaskType
import com.example.domain.util.DateTimeUtil
import com.example.ui.MainViewModel
import com.example.ui.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelFlowTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `complete student flow from empty wizard to generation, completion, and rescheduling`() = runTest {
        val repo = LocalFallbackPlannerRepository()
        // ThemePreferenceRepository is not invoked in this pure-planner flow test; pass null-safe or test via PlannerEngine + Repo directly
        // First launch: no config, no subjects, no tasks
        val initial = repo.observePlannerData("student_1").first()
        assertEquals(null, initial.config)
        assertTrue(initial.subjects.isEmpty())
        assertTrue(initial.tasks.isEmpty())

        // Simulate wizard completion & generation
        val today = DateTimeUtil.todayIso()
        val target = DateTimeUtil.addDays(today, 5)
        val config = com.example.domain.model.PlannerConfig(
            userId = "student_1",
            averageLectureMinutes = 60,
            targetDateIso = target,
            wakeUpMinutes = 420,
            sleepMinutes = 1380,
            maxBacklogLecturesPerDay = 3,
            attendsLiveClasses = true,
            hasGeneratedPlanner = true,
            plannerGeneratedAtIso = today
        )
        val subject = com.example.domain.model.Subject(
            id = "sub_math",
            userId = "student_1",
            name = "Calculus",
            pendingLectures = 4,
            pendingAssignments = 2,
            priority = Priority.HIGH.name
        )
        val liveClass = com.example.domain.model.LiveClass(
            id = "lc_1",
            userId = "student_1",
            name = "Calculus Live",
            startMinutes = 540,
            endMinutes = 600,
            daysOfWeek = listOf(1, 2, 3, 4, 5, 6, 7)
        )
        val activity = com.example.domain.model.ExtraActivity(
            id = "act_1",
            userId = "student_1",
            name = "Gym",
            category = "Exercise / Gym",
            startMinutes = 1080,
            endMinutes = 1140,
            daysOfWeek = listOf(1, 3, 5, 7),
            repeatWeekly = true
        )

        val generated = com.example.domain.engine.PlannerEngine.generateSchedule(
            config = config,
            subjects = listOf(subject),
            liveClasses = listOf(liveClass),
            extraActivities = listOf(activity),
            startDateIso = today
        )
        val saveRes = repo.saveGeneratedPlanner(
            userId = "student_1",
            config = config,
            subjects = listOf(subject),
            liveClasses = listOf(liveClass),
            extraActivities = listOf(activity),
            newScheduleTasks = generated,
            existingTasks = emptyList()
        )
        assertTrue(saveRes.isSuccess)

        val afterGen = repo.observePlannerData("student_1").first()
        assertNotNull(afterGen.config)
        assertEquals(1, afterGen.subjects.size)
        val firstLecture = afterGen.tasks.first { it.taskTypeEnum == TaskType.LECTURE }

        // Complete a task
        assertTrue(repo.updateTaskStatus("student_1", firstLecture.id, TaskStatus.COMPLETED, 60).isSuccess)
        val afterComplete = repo.observePlannerData("student_1").first()
        assertEquals(TaskStatus.COMPLETED, afterComplete.tasks.first { it.id == firstLecture.id }.statusEnum)

        // Reschedule another pending task
        val secondLecture = afterComplete.tasks.first {
            it.taskTypeEnum == TaskType.LECTURE && it.statusEnum == TaskStatus.PENDING
        }
        val slots = com.example.domain.engine.PlannerEngine.findRescheduleSlots(
            task = secondLecture,
            config = config,
            liveClasses = listOf(liveClass),
            extraActivities = listOf(activity),
            allExistingTasks = afterComplete.tasks,
            fromDateIso = today
        )
        assertTrue(slots.isNotEmpty())
        val chosen = slots.first()
        assertTrue(
            repo.rescheduleTask(
                userId = "student_1",
                taskId = secondLecture.id,
                newDateIso = chosen.dateIso,
                newStartMinutes = chosen.startMinutes,
                newEndMinutes = chosen.endMinutes
            ).isSuccess
        )
        val afterReschedule = repo.observePlannerData("student_1").first()
        val moved = afterReschedule.tasks.first { it.id == secondLecture.id }
        assertEquals(chosen.dateIso, moved.dateIso)
        assertEquals(chosen.startMinutes, moved.startMinutes)
    }
}
