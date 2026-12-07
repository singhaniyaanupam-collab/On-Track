package com.example.domain.engine

import com.example.domain.model.DailyStudyAnalyticsPoint
import com.example.domain.model.DashboardSummary
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerConfig
import com.example.domain.model.PlannerFeasibilityReport
import com.example.domain.model.Priority
import com.example.domain.model.RescheduleSlotOption
import com.example.domain.model.StudyTask
import com.example.domain.model.Subject
import com.example.domain.model.SubjectProgressItem
import com.example.domain.model.TaskStatus
import com.example.domain.model.TaskType
import com.example.domain.util.DateTimeUtil
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class TimeInterval(val start: Int, val end: Int) {
    val length: Int get() = (end - start).coerceAtLeast(0)
}

object PlannerEngine {

    private const val BUFFER_RATIO = 0.12 // Keep ~12% daily flexibility buffer
    private const val REVISION_SESSION_MINUTES = 30
    private const val WEEKLY_TEST_MINUTES = 60
    private const val MAX_GENERATION_HORIZON_DAYS = 365

    /**
     * Detects overlapping live classes or extra activities across shared days of the week.
     */
    fun detectScheduleOverlaps(
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>
    ): List<String> {
        val warnings = mutableListOf<String>()

        data class Block(val label: String, val start: Int, val end: Int, val days: Set<Int>)

        val blocks = buildList {
            liveClasses.forEach {
                add(Block("Live Class: ${it.name}", it.startMinutes, it.endMinutes, it.daysOfWeek.toSet()))
            }
            extraActivities.forEach {
                add(Block("Activity: ${it.name}", it.startMinutes, it.endMinutes, it.daysOfWeek.toSet()))
            }
        }

        for (i in blocks.indices) {
            for (j in i + 1 until blocks.size) {
                val a = blocks[i]
                val b = blocks[j]
                val sharedDays = a.days.intersect(b.days)
                if (sharedDays.isNotEmpty() && a.start < b.end && b.start < a.end) {
                    val dayNames = sharedDays.sorted().joinToString(", ") { DateTimeUtil.dayShortName(it) }
                    warnings.add("${a.label} overlaps with ${b.label} on $dayNames")
                }
            }
        }
        return warnings
    }

    /**
     * Computes awake windows for a single calendar day [0..1440].
     */
    fun awakeIntervalsForDay(wakeUpMinutes: Int, sleepMinutes: Int): List<TimeInterval> {
        val wake = wakeUpMinutes.coerceIn(0, 1439)
        val sleep = sleepMinutes.coerceIn(0, 1439)
        return when {
            wake < sleep -> listOf(TimeInterval(wake, sleep))
            wake > sleep -> buildList {
                if (sleep > 0) add(TimeInterval(0, sleep))
                if (wake < 1440) add(TimeInterval(wake, 1440))
            }
            else -> listOf(TimeInterval(0, 1440))
        }
    }

    /**
     * Subtracts an occupied interval from a list of free intervals.
     */
    fun subtractInterval(free: List<TimeInterval>, occupied: TimeInterval): List<TimeInterval> {
        if (occupied.length <= 0) return free
        val result = mutableListOf<TimeInterval>()
        for (slot in free) {
            if (occupied.end <= slot.start || occupied.start >= slot.end) {
                result.add(slot)
            } else {
                if (occupied.start > slot.start) {
                    result.add(TimeInterval(slot.start, occupied.start))
                }
                if (occupied.end < slot.end) {
                    result.add(TimeInterval(occupied.end, slot.end))
                }
            }
        }
        return result
    }

    private fun fixedBlocksForDate(
        dateIso: String,
        config: PlannerConfig,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        userId: String
    ): List<StudyTask> {
        val dow = DateTimeUtil.dayOfWeekIso(dateIso)
        val items = mutableListOf<StudyTask>()

        if (config.breakfastEnabled) {
            val end = min(1440, config.breakfastStartMinutes + config.breakfastDurationMinutes)
            if (end > config.breakfastStartMinutes) {
                items.add(
                    StudyTask(
                        id = stableId("meal_bf_$dateIso"),
                        userId = userId,
                        dateIso = dateIso,
                        startMinutes = config.breakfastStartMinutes,
                        endMinutes = end,
                        title = "Breakfast",
                        taskType = TaskType.MEAL.name,
                        status = TaskStatus.PENDING.name
                    )
                )
            }
        }
        if (config.lunchEnabled) {
            val end = min(1440, config.lunchStartMinutes + config.lunchDurationMinutes)
            if (end > config.lunchStartMinutes) {
                items.add(
                    StudyTask(
                        id = stableId("meal_ln_$dateIso"),
                        userId = userId,
                        dateIso = dateIso,
                        startMinutes = config.lunchStartMinutes,
                        endMinutes = end,
                        title = "Lunch",
                        taskType = TaskType.MEAL.name,
                        status = TaskStatus.PENDING.name
                    )
                )
            }
        }
        if (config.dinnerEnabled) {
            val end = min(1440, config.dinnerStartMinutes + config.dinnerDurationMinutes)
            if (end > config.dinnerStartMinutes) {
                items.add(
                    StudyTask(
                        id = stableId("meal_dn_$dateIso"),
                        userId = userId,
                        dateIso = dateIso,
                        startMinutes = config.dinnerStartMinutes,
                        endMinutes = end,
                        title = "Dinner",
                        taskType = TaskType.MEAL.name,
                        status = TaskStatus.PENDING.name
                    )
                )
            }
        }

        if (config.attendsLiveClasses) {
            liveClasses.filter { dow in it.daysOfWeek }.forEachIndexed { idx, lc ->
                items.add(
                    StudyTask(
                        id = stableId("lc_${dateIso}_${lc.id}_$idx"),
                        userId = userId,
                        dateIso = dateIso,
                        startMinutes = lc.startMinutes,
                        endMinutes = lc.endMinutes,
                        title = lc.name,
                        subjectName = lc.name,
                        taskType = TaskType.LIVE_CLASS.name,
                        status = TaskStatus.PENDING.name
                    )
                )
            }
        }

        extraActivities.filter { act ->
            if (act.repeatWeekly) dow in act.daysOfWeek
            else act.specificDateIso == dateIso || (act.specificDateIso.isNullOrBlank() && dow in act.daysOfWeek)
        }.forEachIndexed { idx, act ->
            items.add(
                StudyTask(
                    id = stableId("act_${dateIso}_${act.id}_$idx"),
                    userId = userId,
                    dateIso = dateIso,
                    startMinutes = act.startMinutes,
                    endMinutes = act.endMinutes,
                    title = act.name,
                    subjectName = act.category,
                    taskType = TaskType.EXTRA_ACTIVITY.name,
                    status = TaskStatus.PENDING.name
                )
            )
        }

        return items.sortedBy { it.startMinutes }
    }

    fun availableStudyMinutesOnDate(
        dateIso: String,
        config: PlannerConfig,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        preservedTasksOnDate: List<StudyTask> = emptyList()
    ): Int {
        var free = awakeIntervalsForDay(config.wakeUpMinutes, config.sleepMinutes)
        val fixed = fixedBlocksForDate(dateIso, config, liveClasses, extraActivities, config.userId)
        for (block in fixed) {
            free = subtractInterval(free, TimeInterval(block.startMinutes, block.endMinutes))
        }
        for (task in preservedTasksOnDate) {
            free = subtractInterval(free, TimeInterval(task.startMinutes, task.endMinutes))
        }
        val rawMinutes = free.sumOf { it.length }
        // Reserve ~12% buffer for breaks & delays
        return (rawMinutes * (1.0 - BUFFER_RATIO)).toInt().coerceAtLeast(0)
    }

    /**
     * Analyzes total backlog workload vs. available study time up to targetDateIso.
     */
    fun analyzeFeasibility(
        config: PlannerConfig,
        subjects: List<Subject>,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        startDateIso: String = DateTimeUtil.todayIso()
    ): PlannerFeasibilityReport {
        val totalLectures = subjects.sumOf { it.pendingLectures.coerceAtLeast(0) }
        val totalAssignments = subjects.sumOf { it.pendingAssignments.coerceAtLeast(0) }
        val totalRevisions = subjects.sumOf { it.pendingRevisionTopics.coerceAtLeast(0) }

        val dppDuration = max(30, min(60, config.preferredSessionMinutes))
        val lectureMinutes = totalLectures * config.averageLectureMinutes
        val dppMinutes = totalAssignments * dppDuration
        val revisionMinutes = totalRevisions * REVISION_SESSION_MINUTES
        val extraDailyRevisionMinutes = if (config.includeDailyRevision && totalRevisions == 0 && totalLectures > 0) {
            val daysCount = DateTimeUtil.daysBetween(startDateIso, config.targetDateIso).coerceAtLeast(1) + 1
            daysCount * 20
        } else 0

        val totalWorkloadMinutes = lectureMinutes + dppMinutes + revisionMinutes + extraDailyRevisionMinutes
        val totalWorkloadHours = totalWorkloadMinutes / 60.0

        val rawDays = DateTimeUtil.daysBetween(startDateIso, config.targetDateIso)
        val remainingDays = if (rawDays < 0) 0 else rawDays + 1

        var availableMinutesUntilTarget = 0
        if (remainingDays > 0) {
            for (d in 0 until remainingDays) {
                val iso = DateTimeUtil.addDays(startDateIso, d)
                availableMinutesUntilTarget += availableStudyMinutesOnDate(
                    iso, config, liveClasses, extraActivities
                )
            }
        }
        val availableStudyHours = availableMinutesUntilTarget / 60.0
        val requiredHoursPerDay = if (remainingDays > 0) totalWorkloadHours / remainingDays else totalWorkloadHours
        val avgAvailableHoursPerDay = if (remainingDays > 0) availableStudyHours / remainingDays else 0.0

        // Calculate realistic completion date by simulating forward
        var accumulatedMinutes = 0
        var accumulatedLectureCap = 0
        var realisticEndIso = startDateIso
        var daysSimulated = 0
        while ((accumulatedMinutes < totalWorkloadMinutes || accumulatedLectureCap < totalLectures) &&
            daysSimulated < MAX_GENERATION_HORIZON_DAYS
        ) {
            val iso = DateTimeUtil.addDays(startDateIso, daysSimulated)
            val dayAvail = availableStudyMinutesOnDate(iso, config, liveClasses, extraActivities)
            // Effective study minutes after break overhead (~15%)
            val effectiveDayStudy = (dayAvail * 0.85).toInt()
            accumulatedMinutes += effectiveDayStudy
            accumulatedLectureCap += config.maxBacklogLecturesPerDay
            realisticEndIso = iso
            daysSimulated++
        }

        val warnings = mutableListOf<String>()
        val suggestions = mutableListOf<String>()
        val maxLecturesFit = remainingDays * config.maxBacklogLecturesPerDay

        if (rawDays < 0) {
            warnings.add("Selected target date is in the past.")
            suggestions.add("Pick today or a future target completion date.")
        }
        if (totalLectures == 0 && totalAssignments == 0 && totalRevisions == 0) {
            warnings.add("No pending backlog lectures, assignments, or revision topics were entered.")
        }
        if (remainingDays > 0 && availableMinutesUntilTarget < totalWorkloadMinutes) {
            warnings.add(
                "Available study time (${DateTimeUtil.formatHoursDecimal(availableStudyHours)}) is less than estimated workload (${DateTimeUtil.formatHoursDecimal(totalWorkloadHours)})."
            )
            suggestions.add("Extend your target completion date to at least ${DateTimeUtil.formatDateReadable(realisticEndIso)}.")
            suggestions.add("Free up extra daily activities or reduce break durations if possible.")
        }
        if (remainingDays > 0 && totalLectures > maxLecturesFit) {
            warnings.add(
                "At ${config.maxBacklogLecturesPerDay} backlog lectures/day, $remainingDays days only fits $maxLecturesFit of $totalLectures lectures."
            )
            suggestions.add("Increase 'Max backlog lectures per day' or extend your target date to ${DateTimeUtil.formatDateReadable(realisticEndIso)}.")
        }

        val isRealistic = rawDays >= 0 &&
            availableMinutesUntilTarget >= totalWorkloadMinutes &&
            totalLectures <= maxLecturesFit

        return PlannerFeasibilityReport(
            totalPendingLectures = totalLectures,
            totalPendingAssignments = totalAssignments,
            totalPendingRevisionTopics = totalRevisions,
            totalEstimatedWorkloadHours = totalWorkloadHours,
            availableStudyHours = availableStudyHours,
            remainingDays = remainingDays,
            requiredStudyHoursPerDay = requiredHoursPerDay,
            averageAvailableHoursPerDay = avgAvailableHoursPerDay,
            isRealistic = isRealistic,
            estimatedRealisticCompletionDateIso = realisticEndIso,
            warnings = warnings,
            suggestions = suggestions
        )
    }

    private data class WorkUnit(
        val subjectId: String,
        val subjectName: String,
        val priority: Priority,
        val taskType: TaskType,
        val title: String,
        val durationMinutes: Int,
        val unitCount: Int
    )

    /**
     * Generates a complete personalized, conflict-free study timetable.
     * Preserves any existing COMPLETED tasks (on regeneration) and NEVER silently drops pending work.
     */
    fun generateSchedule(
        config: PlannerConfig,
        subjects: List<Subject>,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        existingTasks: List<StudyTask> = emptyList(),
        startDateIso: String = DateTimeUtil.todayIso()
    ): List<StudyTask> {
        val userId = config.userId
        val preservedCompleted = existingTasks.filter { it.statusEnum == TaskStatus.COMPLETED }
        val completedByDate = preservedCompleted.groupBy { it.dateIso }

        // Build ordered backlog queue per subject weighted by Priority
        val lectureQueues = mutableMapOf<String, ArrayDeque<WorkUnit>>()
        val dppQueues = mutableMapOf<String, ArrayDeque<WorkUnit>>()
        val revQueues = mutableMapOf<String, ArrayDeque<WorkUnit>>()

        val sortedSubjects = subjects.sortedByDescending { it.priorityEnum.weight }
        for (sub in sortedSubjects) {
            val lecQ = ArrayDeque<WorkUnit>()
            val startIdx = sub.completedLectures + 1
            for (n in 0 until sub.pendingLectures.coerceAtLeast(0)) {
                lecQ.addLast(
                    WorkUnit(
                        subjectId = sub.id,
                        subjectName = sub.name,
                        priority = sub.priorityEnum,
                        taskType = TaskType.LECTURE,
                        title = "${sub.name} Lecture #${startIdx + n}",
                        durationMinutes = config.averageLectureMinutes,
                        unitCount = 1
                    )
                )
            }
            if (lecQ.isNotEmpty()) lectureQueues[sub.id] = lecQ

            val dppQ = ArrayDeque<WorkUnit>()
            val dppStartIdx = sub.completedAssignments + 1
            val dppDur = max(30, min(60, config.preferredSessionMinutes))
            for (n in 0 until sub.pendingAssignments.coerceAtLeast(0)) {
                dppQ.addLast(
                    WorkUnit(
                        subjectId = sub.id,
                        subjectName = sub.name,
                        priority = sub.priorityEnum,
                        taskType = TaskType.DPP,
                        title = "${sub.name} DPP / Assignment #${dppStartIdx + n}",
                        durationMinutes = dppDur,
                        unitCount = 1
                    )
                )
            }
            if (dppQ.isNotEmpty()) dppQueues[sub.id] = dppQ

            val revQ = ArrayDeque<WorkUnit>()
            val revStartIdx = sub.completedRevisionTopics + 1
            for (n in 0 until sub.pendingRevisionTopics.coerceAtLeast(0)) {
                revQ.addLast(
                    WorkUnit(
                        subjectId = sub.id,
                        subjectName = sub.name,
                        priority = sub.priorityEnum,
                        taskType = TaskType.REVISION,
                        title = "${sub.name} Revision Topic #${revStartIdx + n}",
                        durationMinutes = REVISION_SESSION_MINUTES,
                        unitCount = 1
                    )
                )
            }
            if (revQ.isNotEmpty()) revQueues[sub.id] = revQ
        }

        // Priority-weighted round-robin ring for lectures
        val priorityOrderSubjects = buildList {
            for (sub in sortedSubjects) {
                repeat(sub.priorityEnum.weight) { add(sub) }
            }
        }
        var ringCursor = 0

        val generatedTasks = mutableListOf<StudyTask>()
        generatedTasks.addAll(preservedCompleted)

        val targetDaysCount = (DateTimeUtil.daysBetween(startDateIso, config.targetDateIso) + 1).coerceAtLeast(1)
        var dayOffset = 0

        fun hasRemainingBacklog(): Boolean =
            lectureQueues.values.any { it.isNotEmpty() } ||
                dppQueues.values.any { it.isNotEmpty() } ||
                revQueues.values.any { it.isNotEmpty() }

        while ((dayOffset < targetDaysCount || hasRemainingBacklog()) && dayOffset < MAX_GENERATION_HORIZON_DAYS) {
            val dateIso = DateTimeUtil.addDays(startDateIso, dayOffset)
            val completedToday = completedByDate[dateIso].orEmpty()

            // 1. Add fixed routine items (meals, live classes, extra activities) avoiding duplicate completed ones
            val fixedToday = fixedBlocksForDate(dateIso, config, liveClasses, extraActivities, userId)
                .filter { fixed ->
                    completedToday.none { done ->
                        done.taskType == fixed.taskType && done.startMinutes == fixed.startMinutes
                    }
                }
            generatedTasks.addAll(fixedToday)

            // 2. Compute free intervals for study
            var freeSlots = awakeIntervalsForDay(config.wakeUpMinutes, config.sleepMinutes)
            for (block in fixedToday) {
                freeSlots = subtractInterval(freeSlots, TimeInterval(block.startMinutes, block.endMinutes))
            }
            for (done in completedToday) {
                freeSlots = subtractInterval(freeSlots, TimeInterval(done.startMinutes, done.endMinutes))
            }

            // Apply realistic daily buffer (12%) by keeping small breathing room at end of day
            val totalDayFree = freeSlots.sumOf { it.length }
            val maxSchedulableToday = (totalDayFree * (1.0 - BUFFER_RATIO)).toInt()
            var scheduledStudyMinutesToday = 0
            var lecturesScheduledToday = 0
            var consecutiveDemandingSessions = 0
            var dailyRevisionAddedToday = false

            // Sort free slots chronologically
            val queueSlots = ArrayDeque(freeSlots.filter { it.length >= 20 }.sortedBy { it.start })

            // Weekly test on every 7th day if enabled
            val isWeeklyTestDay = config.includeWeeklyRevisionAndTests && ((dayOffset + 1) % 7 == 0)
            var weeklyTestScheduledToday = false

            while (queueSlots.isNotEmpty() && scheduledStudyMinutesToday < maxSchedulableToday) {
                val slot = queueSlots.removeFirst()
                if (slot.length < 20) continue
                val isMorning = slot.start < 720 // Before 12:00 PM

                // Pick next unit to place in `slot`
                var chosenUnit: WorkUnit? = null

                // A. Weekly revision & test on day 7 if slot >= 45m
                if (isWeeklyTestDay && !weeklyTestScheduledToday && slot.length >= 45) {
                    val dur = min(WEEKLY_TEST_MINUTES, slot.length)
                    chosenUnit = WorkUnit(
                        subjectId = "",
                        subjectName = "All Subjects",
                        priority = Priority.HIGH,
                        taskType = TaskType.WEEKLY_TEST,
                        title = "Weekly Revision & Practice Test",
                        durationMinutes = dur,
                        unitCount = 1
                    )
                    weeklyTestScheduledToday = true
                }

                // B. Morning preferred subject lecture if morning & under daily cap
                if (chosenUnit == null && isMorning && lecturesScheduledToday < config.maxBacklogLecturesPerDay &&
                    config.morningPreferredSubjectIds.isNotEmpty()
                ) {
                    val prefId = config.morningPreferredSubjectIds.firstOrNull { id ->
                        lectureQueues[id]?.isNotEmpty() == true
                    }
                    if (prefId != null) {
                        val candidate = lectureQueues[prefId]!!.first()
                        if (slot.length >= min(candidate.durationMinutes, 30)) {
                            chosenUnit = lectureQueues[prefId]!!.removeFirst()
                            lecturesScheduledToday++
                        }
                    }
                }

                // C. Weighted round-robin lecture if under daily cap
                if (chosenUnit == null && lecturesScheduledToday < config.maxBacklogLecturesPerDay &&
                    lectureQueues.values.any { it.isNotEmpty() } && priorityOrderSubjects.isNotEmpty()
                ) {
                    var attempts = 0
                    while (attempts < priorityOrderSubjects.size) {
                        val sub = priorityOrderSubjects[ringCursor % priorityOrderSubjects.size]
                        ringCursor++
                        attempts++
                        val q = lectureQueues[sub.id]
                        if (q != null && q.isNotEmpty()) {
                            val candidate = q.first()
                            if (slot.length >= min(candidate.durationMinutes, 30)) {
                                chosenUnit = q.removeFirst()
                                lecturesScheduledToday++
                                break
                            }
                        }
                    }
                }

                // D. DPP / assignment practice
                if (chosenUnit == null && config.includeDppPractice && dppQueues.values.any { it.isNotEmpty() }) {
                    val sub = sortedSubjects.firstOrNull { dppQueues[it.id]?.isNotEmpty() == true }
                    if (sub != null) {
                        val candidate = dppQueues[sub.id]!!.first()
                        if (slot.length >= min(candidate.durationMinutes, 25)) {
                            chosenUnit = dppQueues[sub.id]!!.removeFirst()
                        }
                    }
                }

                // E. Revision backlog or daily spaced revision
                if (chosenUnit == null && revQueues.values.any { it.isNotEmpty() }) {
                    val sub = sortedSubjects.firstOrNull { revQueues[it.id]?.isNotEmpty() == true }
                    if (sub != null && slot.length >= 20) {
                        chosenUnit = revQueues[sub.id]!!.removeFirst()
                    }
                } else if (chosenUnit == null && config.includeDailyRevision && !dailyRevisionAddedToday &&
                    subjects.isNotEmpty() && slot.length >= 25 && lecturesScheduledToday > 0
                ) {
                    val revSub = sortedSubjects[dayOffset % sortedSubjects.size]
                    chosenUnit = WorkUnit(
                        subjectId = revSub.id,
                        subjectName = revSub.name,
                        priority = revSub.priorityEnum,
                        taskType = TaskType.REVISION,
                        title = "Daily Quick Revision: ${revSub.name}",
                        durationMinutes = min(REVISION_SESSION_MINUTES, slot.length),
                        unitCount = 0
                    )
                    dailyRevisionAddedToday = true
                }

                if (chosenUnit == null) continue

                // Fit task inside slot; if lecture exceeds slot, split or fit cleanly without overlap
                val sessionEnd = if (chosenUnit.durationMinutes <= slot.length) {
                    slot.start + chosenUnit.durationMinutes
                } else {
                    // Split into part 1 and push remaining minutes back to queue if significant
                    val fitDuration = slot.length
                    val remainder = chosenUnit.durationMinutes - fitDuration
                    if (remainder >= 20 && chosenUnit.taskType == TaskType.LECTURE) {
                        lectureQueues.getOrPut(chosenUnit.subjectId) { ArrayDeque() }.addFirst(
                            chosenUnit.copy(
                                title = "${chosenUnit.title} (Part 2)",
                                durationMinutes = remainder,
                                unitCount = 0
                            )
                        )
                    }
                    slot.start + fitDuration
                }

                val taskTitle = if (sessionEnd - slot.start < chosenUnit.durationMinutes &&
                    chosenUnit.taskType == TaskType.LECTURE &&
                    !chosenUnit.title.contains("(Part")
                ) {
                    "${chosenUnit.title} (Part 1)"
                } else {
                    chosenUnit.title
                }

                generatedTasks.add(
                    StudyTask(
                        id = stableId("st_${dateIso}_${slot.start}_${chosenUnit.subjectId}_${generatedTasks.size}"),
                        userId = userId,
                        dateIso = dateIso,
                        startMinutes = slot.start,
                        endMinutes = sessionEnd,
                        title = taskTitle,
                        subjectId = chosenUnit.subjectId.ifBlank { null },
                        subjectName = chosenUnit.subjectName.ifBlank { null },
                        taskType = chosenUnit.taskType.name,
                        status = TaskStatus.PENDING.name,
                        actualMinutes = 0,
                        unitCount = chosenUnit.unitCount,
                        notes = if (dayOffset >= targetDaysCount) "Scheduled beyond target date due to workload" else null,
                        manual = false
                    )
                )

                scheduledStudyMinutesToday += (sessionEnd - slot.start)
                consecutiveDemandingSessions++

                var nextStart = sessionEnd
                // Insert short or long break after demanding sessions if space remains
                val remainingInSlot = slot.end - nextStart
                val breakLen = if (consecutiveDemandingSessions >= 2) {
                    consecutiveDemandingSessions = 0
                    config.longBreakMinutes
                } else {
                    config.shortBreakMinutes
                }

                if (remainingInSlot >= breakLen + 20) {
                    generatedTasks.add(
                        StudyTask(
                            id = stableId("brk_${dateIso}_${nextStart}_${generatedTasks.size}"),
                            userId = userId,
                            dateIso = dateIso,
                            startMinutes = nextStart,
                            endMinutes = nextStart + breakLen,
                            title = if (breakLen >= config.longBreakMinutes) "Long Break" else "Short Break",
                            taskType = TaskType.BREAK.name,
                            status = TaskStatus.PENDING.name,
                            unitCount = 0
                        )
                    )
                    nextStart += breakLen
                }

                if (slot.end - nextStart >= 20) {
                    queueSlots.addFirst(TimeInterval(nextStart, slot.end))
                }
            }

            dayOffset++
        }

        return generatedTasks.sortedWith(compareBy({ it.dateIso }, { it.startMinutes }))
    }

    /**
     * Finds the next available non-overlapping slots for a missed or rescheduled task.
     */
    fun findRescheduleSlots(
        task: StudyTask,
        config: PlannerConfig,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        allExistingTasks: List<StudyTask>,
        fromDateIso: String = DateTimeUtil.todayIso(),
        maxOptions: Int = 5
    ): List<RescheduleSlotOption> {
        val neededMinutes = task.durationMinutes.coerceAtLeast(20)
        val options = mutableListOf<RescheduleSlotOption>()

        for (dayOffset in 0..21) {
            val dateIso = DateTimeUtil.addDays(fromDateIso, dayOffset)
            var free = awakeIntervalsForDay(config.wakeUpMinutes, config.sleepMinutes)
            val occupiedOnDay = allExistingTasks.filter {
                it.dateIso == dateIso && it.id != task.id && it.statusEnum != TaskStatus.SKIPPED
            }
            for (other in occupiedOnDay) {
                free = subtractInterval(free, TimeInterval(other.startMinutes, other.endMinutes))
            }
            // Also guard against live classes & extra activities directly
            val fixed = fixedBlocksForDate(dateIso, config, liveClasses, extraActivities, config.userId)
            for (f in fixed) {
                free = subtractInterval(free, TimeInterval(f.startMinutes, f.endMinutes))
            }

            for (slot in free) {
                if (slot.length >= neededMinutes) {
                    val start = slot.start
                    val end = start + neededMinutes
                    val dayLabel = if (dateIso == DateTimeUtil.todayIso()) "Today"
                    else if (dateIso == DateTimeUtil.addDays(DateTimeUtil.todayIso(), 1)) "Tomorrow"
                    else DateTimeUtil.formatDateShort(dateIso)

                    options.add(
                        RescheduleSlotOption(
                            dateIso = dateIso,
                            startMinutes = start,
                            endMinutes = end,
                            label = "$dayLabel • ${DateTimeUtil.formatTime12h(start)} – ${DateTimeUtil.formatTime12h(end)}"
                        )
                    )
                    if (options.size >= maxOptions) return options
                }
            }
        }
        return options
    }

    /**
     * Validates whether a manually added or edited task overlaps any existing active block on that date.
     */
    fun hasTimeOverlap(
        dateIso: String,
        startMinutes: Int,
        endMinutes: Int,
        excludeTaskId: String?,
        allTasks: List<StudyTask>,
        config: PlannerConfig?
    ): String? {
        if (endMinutes <= startMinutes) return "End time must be after start time."
        if (config != null) {
            val awake = awakeIntervalsForDay(config.wakeUpMinutes, config.sleepMinutes)
            val insideAwake = awake.any { startMinutes >= it.start && endMinutes <= it.end }
            if (!insideAwake) {
                return "Cannot schedule during sleep hours (${DateTimeUtil.formatTime12h(config.sleepMinutes)} – ${DateTimeUtil.formatTime12h(config.wakeUpMinutes)})."
            }
        }
        val overlapping = allTasks.firstOrNull { other ->
            other.id != excludeTaskId &&
                other.dateIso == dateIso &&
                other.statusEnum != TaskStatus.SKIPPED &&
                other.taskTypeEnum != TaskType.BREAK &&
                startMinutes < other.endMinutes &&
                other.startMinutes < endMinutes
        }
        return overlapping?.let {
            "Overlaps with '${it.title}' (${DateTimeUtil.formatTime12h(it.startMinutes)} – ${DateTimeUtil.formatTime12h(it.endMinutes)})."
        }
    }

    /**
     * Computes Dashboard & Progress Analytics summary from current subjects and tasks.
     */
    fun computeDashboardSummary(
        config: PlannerConfig?,
        subjects: List<Subject>,
        tasks: List<StudyTask>,
        todayIso: String = DateTimeUtil.todayIso()
    ): DashboardSummary {
        val studyTasks = tasks.filter { it.taskTypeEnum.isStudyWork }
        val todayStudyTasks = studyTasks.filter { it.dateIso == todayIso && it.statusEnum != TaskStatus.SKIPPED }
        val todayCompleted = todayStudyTasks.filter { it.statusEnum == TaskStatus.COMPLETED }

        val todayPlannedMinutes = todayStudyTasks.sumOf { it.durationMinutes }
        val todayCompletedMinutes = todayCompleted.sumOf {
            if (it.actualMinutes > 0) it.actualMinutes else it.durationMinutes
        }

        // Subject progress
        val subjectProgress = subjects.map { sub ->
            val subTasks = studyTasks.filter { it.subjectId == sub.id }
            val completedLecFromTasks = subTasks.count {
                it.taskTypeEnum == TaskType.LECTURE && it.statusEnum == TaskStatus.COMPLETED && it.unitCount > 0
            }
            val pendingLecFromTasks = subTasks.count {
                it.taskTypeEnum == TaskType.LECTURE && it.statusEnum == TaskStatus.PENDING && it.unitCount > 0
            }
            val completedDppFromTasks = subTasks.count {
                it.taskTypeEnum == TaskType.DPP && it.statusEnum == TaskStatus.COMPLETED && it.unitCount > 0
            }
            val pendingDppFromTasks = subTasks.count {
                it.taskTypeEnum == TaskType.DPP && it.statusEnum == TaskStatus.PENDING && it.unitCount > 0
            }

            val compLec = max(sub.completedLectures, completedLecFromTasks)
            val pendLec = if (subTasks.any { it.taskTypeEnum == TaskType.LECTURE }) pendingLecFromTasks else sub.pendingLectures
            val totLec = compLec + pendLec

            val compDpp = max(sub.completedAssignments, completedDppFromTasks)
            val pendDpp = if (subTasks.any { it.taskTypeEnum == TaskType.DPP }) pendingDppFromTasks else sub.pendingAssignments
            val totDpp = compDpp + pendDpp

            val compRev = sub.completedRevisionTopics
            val pendRev = sub.pendingRevisionTopics
            val totRev = compRev + pendRev

            val totalUnits = totLec + totDpp + totRev
            val doneUnits = compLec + compDpp + compRev
            val pct = if (totalUnits > 0) (doneUnits.toFloat() / totalUnits.toFloat()) * 100f else 0f

            SubjectProgressItem(
                subject = sub,
                totalLectures = totLec,
                completedLectures = compLec,
                pendingLectures = pendLec,
                totalAssignments = totDpp,
                completedAssignments = compDpp,
                pendingAssignments = pendDpp,
                totalRevisionTopics = totRev,
                completedRevisionTopics = compRev,
                pendingRevisionTopics = pendRev,
                completionPercent = pct.coerceIn(0f, 100f)
            )
        }

        val totalPendingLectures = subjectProgress.sumOf { it.pendingLectures }
        val totalCompletedLectures = subjectProgress.sumOf { it.completedLectures }
        val totalPendingAssignments = subjectProgress.sumOf { it.pendingAssignments }
        val totalCompletedAssignments = subjectProgress.sumOf { it.completedAssignments }

        val totalUnitsAll = subjectProgress.sumOf { it.totalLectures + it.totalAssignments + it.totalRevisionTopics }
        val doneUnitsAll = subjectProgress.sumOf { it.completedLectures + it.completedAssignments + it.completedRevisionTopics }
        val overallPct = if (totalUnitsAll > 0) (doneUnitsAll.toFloat() / totalUnitsAll.toFloat()) * 100f else 0f

        val daysRemaining = config?.targetDateIso?.takeIf { it.isNotBlank() }?.let {
            DateTimeUtil.daysBetween(todayIso, it).coerceAtLeast(0)
        } ?: 0

        // Weekly chart points (Mon..Sun of current week)
        val weekDates = DateTimeUtil.weekDaysAround(todayIso)
        val chartPoints = weekDates.map { iso ->
            val dayStudy = studyTasks.filter { it.dateIso == iso && it.statusEnum != TaskStatus.SKIPPED }
            val planned = dayStudy.sumOf { it.durationMinutes }
            val actual = dayStudy.filter { it.statusEnum == TaskStatus.COMPLETED }.sumOf {
                if (it.actualMinutes > 0) it.actualMinutes else it.durationMinutes
            }
            DailyStudyAnalyticsPoint(
                dateIso = iso,
                shortLabel = DateTimeUtil.dayShortName(DateTimeUtil.dayOfWeekIso(iso)).take(3),
                plannedMinutes = planned,
                actualMinutes = actual
            )
        }

        val weeklyPlanned = chartPoints.sumOf { it.plannedMinutes }
        val weeklyCompleted = chartPoints.sumOf { it.actualMinutes }

        // Current study streak (consecutive days ending today or yesterday with >=1 completed study task)
        var streak = 0
        var checkIso = todayIso
        val completedDates = studyTasks.filter { it.statusEnum == TaskStatus.COMPLETED }.map { it.dateIso }.toSet()
        if (todayIso !in completedDates) {
            checkIso = DateTimeUtil.addDays(todayIso, -1)
        }
        while (checkIso in completedDates) {
            streak++
            checkIso = DateTimeUtil.addDays(checkIso, -1)
        }

        // Missed tasks: past dates still PENDING
        val missed = studyTasks.filter {
            it.dateIso < todayIso && it.statusEnum == TaskStatus.PENDING
        }.sortedWith(compareBy({ it.dateIso }, { it.startMinutes }))

        return DashboardSummary(
            todayIso = todayIso,
            daysRemaining = daysRemaining,
            totalPendingLectures = totalPendingLectures,
            totalCompletedLectures = totalCompletedLectures,
            totalPendingAssignments = totalPendingAssignments,
            totalCompletedAssignments = totalCompletedAssignments,
            overallCompletionPercent = overallPct.coerceIn(0f, 100f),
            todayPlannedStudyMinutes = todayPlannedMinutes,
            todayCompletedStudyMinutes = todayCompletedMinutes,
            todayTotalStudyTasks = todayStudyTasks.size,
            todayCompletedStudyTasks = todayCompleted.size,
            weeklyPlannedMinutes = weeklyPlanned,
            weeklyCompletedMinutes = weeklyCompleted,
            currentStreakDays = streak,
            subjectProgress = subjectProgress,
            missedTasks = missed,
            dailyChartPoints = chartPoints
        )
    }

    private fun stableId(seed: String): String {
        val clean = seed.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return if (clean.length <= 64) clean else UUID.nameUUIDFromBytes(seed.toByteArray()).toString()
    }
}
