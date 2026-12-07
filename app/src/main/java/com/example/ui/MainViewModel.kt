package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PlannerRepository
import com.example.data.ThemePreferenceRepository
import com.example.domain.engine.PlannerEngine
import com.example.domain.model.DashboardSummary
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerConfig
import com.example.domain.model.PlannerDataBundle
import com.example.domain.model.PlannerFeasibilityReport
import com.example.domain.model.Priority
import com.example.domain.model.RescheduleSlotOption
import com.example.domain.model.StudyTask
import com.example.domain.model.Subject
import com.example.domain.model.TaskStatus
import com.example.domain.model.TaskType
import com.example.domain.model.ThemeMode
import com.example.domain.model.WizardDraft
import com.example.domain.util.DateTimeUtil
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class MainViewModel(
    private val repository: PlannerRepository,
    private val themeRepository: ThemePreferenceRepository,
    private val currentUserId: String
) : ViewModel() {

    val plannerState: StateFlow<UiState<PlannerDataBundle>> = repository.observePlannerData(currentUserId)
        .map<PlannerDataBundle, UiState<PlannerDataBundle>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing planner data", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load your study planner"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val themeMode: StateFlow<ThemeMode> = themeRepository.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ThemeMode.SYSTEM
        )

    private val _wizardDraft = MutableStateFlow(WizardDraft())
    val wizardDraft: StateFlow<WizardDraft> = _wizardDraft.asStateFlow()

    private val _wizardActive = MutableStateFlow(false)
    val wizardActive: StateFlow<Boolean> = _wizardActive.asStateFlow()

    private val _wizardStep = MutableStateFlow(1)
    val wizardStep: StateFlow<Int> = _wizardStep.asStateFlow()

    private val _selectedDateIso = MutableStateFlow(DateTimeUtil.todayIso())
    val selectedDateIso: StateFlow<String> = _selectedDateIso.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingFeasibilityDialog = MutableStateFlow<PlannerFeasibilityReport?>(null)
    val pendingFeasibilityDialog: StateFlow<PlannerFeasibilityReport?> = _pendingFeasibilityDialog.asStateFlow()

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissFeasibilityDialog() {
        _pendingFeasibilityDialog.value = null
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themeRepository.setThemeMode(mode)
        }
    }

    fun selectDate(iso: String) {
        _selectedDateIso.value = iso
    }

    fun shiftSelectedDate(deltaDays: Int) {
        _selectedDateIso.value = DateTimeUtil.addDays(_selectedDateIso.value, deltaDays)
    }

    fun startFreshWizard() {
        _wizardDraft.value = WizardDraft()
        _wizardStep.value = 1
        _wizardActive.value = true
    }

    fun exitWizard() {
        _wizardActive.value = false
    }

    fun setWizardStep(step: Int) {
        _wizardStep.value = step.coerceIn(1, 7)
    }

    // --- Wizard Draft Mutations ---

    fun addOrUpdateDraftSubject(
        existingId: String?,
        name: String,
        pendingLectures: Int,
        pendingAssignments: Int,
        pendingRevisions: Int,
        priority: Priority
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val current = _wizardDraft.value.subjects.toMutableList()
        if (existingId != null) {
            val idx = current.indexOfFirst { it.id == existingId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(
                    name = trimmed,
                    pendingLectures = pendingLectures.coerceAtLeast(0),
                    pendingAssignments = pendingAssignments.coerceAtLeast(0),
                    pendingRevisionTopics = pendingRevisions.coerceAtLeast(0),
                    priority = priority.name
                )
            }
        } else {
            val id = "sub_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            current.add(
                Subject(
                    id = id,
                    userId = currentUserId,
                    name = trimmed,
                    pendingLectures = pendingLectures.coerceAtLeast(0),
                    completedLectures = 0,
                    pendingAssignments = pendingAssignments.coerceAtLeast(0),
                    completedAssignments = 0,
                    pendingRevisionTopics = pendingRevisions.coerceAtLeast(0),
                    completedRevisionTopics = 0,
                    priority = priority.name,
                    colorIndex = current.size % 10
                )
            )
        }
        _wizardDraft.value = _wizardDraft.value.copy(subjects = current)
    }

    fun deleteDraftSubject(subjectId: String) {
        _wizardDraft.value = _wizardDraft.value.copy(
            subjects = _wizardDraft.value.subjects.filterNot { it.id == subjectId },
            morningPreferredSubjectIds = _wizardDraft.value.morningPreferredSubjectIds.filterNot { it == subjectId }
        )
    }

    fun setDraftLectureDuration(minutes: Int) {
        _wizardDraft.value = _wizardDraft.value.copy(averageLectureMinutes = minutes.coerceIn(15, 480))
    }

    fun setDraftTargetDate(iso: String) {
        _wizardDraft.value = _wizardDraft.value.copy(targetDateIso = iso)
    }

    fun updateDraftRoutine(
        wakeUpMinutes: Int? = _wizardDraft.value.wakeUpMinutes,
        sleepMinutes: Int? = _wizardDraft.value.sleepMinutes,
        breakfastEnabled: Boolean = _wizardDraft.value.breakfastEnabled,
        breakfastStartMinutes: Int? = _wizardDraft.value.breakfastStartMinutes,
        breakfastDurationMinutes: Int = _wizardDraft.value.breakfastDurationMinutes,
        lunchEnabled: Boolean = _wizardDraft.value.lunchEnabled,
        lunchStartMinutes: Int? = _wizardDraft.value.lunchStartMinutes,
        lunchDurationMinutes: Int = _wizardDraft.value.lunchDurationMinutes,
        dinnerEnabled: Boolean = _wizardDraft.value.dinnerEnabled,
        dinnerStartMinutes: Int? = _wizardDraft.value.dinnerStartMinutes,
        dinnerDurationMinutes: Int = _wizardDraft.value.dinnerDurationMinutes
    ) {
        _wizardDraft.value = _wizardDraft.value.copy(
            wakeUpMinutes = wakeUpMinutes,
            sleepMinutes = sleepMinutes,
            breakfastEnabled = breakfastEnabled,
            breakfastStartMinutes = breakfastStartMinutes,
            breakfastDurationMinutes = breakfastDurationMinutes.coerceIn(5, 180),
            lunchEnabled = lunchEnabled,
            lunchStartMinutes = lunchStartMinutes,
            lunchDurationMinutes = lunchDurationMinutes.coerceIn(5, 180),
            dinnerEnabled = dinnerEnabled,
            dinnerStartMinutes = dinnerStartMinutes,
            dinnerDurationMinutes = dinnerDurationMinutes.coerceIn(5, 180)
        )
    }

    fun setDraftAttendsLiveClasses(attends: Boolean) {
        _wizardDraft.value = _wizardDraft.value.copy(
            attendsLiveClasses = attends,
            liveClasses = if (!attends) emptyList() else _wizardDraft.value.liveClasses
        )
    }

    fun addOrUpdateDraftLiveClass(
        existingId: String?,
        name: String,
        startMinutes: Int,
        endMinutes: Int,
        daysOfWeek: List<Int>
    ) {
        val current = _wizardDraft.value.liveClasses.toMutableList()
        if (existingId != null) {
            val idx = current.indexOfFirst { it.id == existingId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(
                    name = name.trim(),
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    daysOfWeek = daysOfWeek.distinct().sorted()
                )
            }
        } else {
            current.add(
                LiveClass(
                    id = "lc_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    userId = currentUserId,
                    name = name.trim(),
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    daysOfWeek = daysOfWeek.distinct().sorted()
                )
            )
        }
        _wizardDraft.value = _wizardDraft.value.copy(liveClasses = current)
    }

    fun deleteDraftLiveClass(classId: String) {
        _wizardDraft.value = _wizardDraft.value.copy(
            liveClasses = _wizardDraft.value.liveClasses.filterNot { it.id == classId }
        )
    }

    fun addOrUpdateDraftActivity(
        existingId: String?,
        name: String,
        category: String,
        startMinutes: Int,
        endMinutes: Int,
        daysOfWeek: List<Int>,
        repeatWeekly: Boolean
    ) {
        val current = _wizardDraft.value.extraActivities.toMutableList()
        if (existingId != null) {
            val idx = current.indexOfFirst { it.id == existingId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(
                    name = name.trim(),
                    category = category,
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    daysOfWeek = daysOfWeek.distinct().sorted(),
                    repeatWeekly = repeatWeekly
                )
            }
        } else {
            current.add(
                ExtraActivity(
                    id = "act_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    userId = currentUserId,
                    name = name.trim(),
                    category = category,
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    daysOfWeek = daysOfWeek.distinct().sorted(),
                    repeatWeekly = repeatWeekly
                )
            )
        }
        _wizardDraft.value = _wizardDraft.value.copy(extraActivities = current)
    }

    fun deleteDraftActivity(activityId: String) {
        _wizardDraft.value = _wizardDraft.value.copy(
            extraActivities = _wizardDraft.value.extraActivities.filterNot { it.id == activityId }
        )
    }

    fun updateDraftPreferences(
        preferredSessionMinutes: Int = _wizardDraft.value.preferredSessionMinutes,
        shortBreakMinutes: Int = _wizardDraft.value.shortBreakMinutes,
        longBreakMinutes: Int = _wizardDraft.value.longBreakMinutes,
        maxBacklogLecturesPerDay: Int = _wizardDraft.value.maxBacklogLecturesPerDay,
        morningPreferredSubjectIds: List<String> = _wizardDraft.value.morningPreferredSubjectIds,
        includeDailyRevision: Boolean = _wizardDraft.value.includeDailyRevision,
        includeDppPractice: Boolean = _wizardDraft.value.includeDppPractice,
        includeWeeklyRevisionAndTests: Boolean = _wizardDraft.value.includeWeeklyRevisionAndTests
    ) {
        _wizardDraft.value = _wizardDraft.value.copy(
            preferredSessionMinutes = preferredSessionMinutes.coerceIn(15, 240),
            shortBreakMinutes = shortBreakMinutes.coerceIn(5, 60),
            longBreakMinutes = longBreakMinutes.coerceIn(5, 120),
            maxBacklogLecturesPerDay = maxBacklogLecturesPerDay.coerceIn(1, 20),
            morningPreferredSubjectIds = morningPreferredSubjectIds,
            includeDailyRevision = includeDailyRevision,
            includeDppPractice = includeDppPractice,
            includeWeeklyRevisionAndTests = includeWeeklyRevisionAndTests
        )
    }

    fun draftToConfig(): PlannerConfig? {
        val d = _wizardDraft.value
        val lecMin = d.averageLectureMinutes ?: return null
        val target = d.targetDateIso?.takeIf { it.length == 10 } ?: return null
        val wake = d.wakeUpMinutes ?: return null
        val sleep = d.sleepMinutes ?: return null
        return PlannerConfig(
            id = "config",
            userId = currentUserId,
            averageLectureMinutes = lecMin,
            targetDateIso = target,
            wakeUpMinutes = wake,
            sleepMinutes = sleep,
            breakfastEnabled = d.breakfastEnabled && d.breakfastStartMinutes != null,
            breakfastStartMinutes = d.breakfastStartMinutes ?: 480,
            breakfastDurationMinutes = d.breakfastDurationMinutes,
            lunchEnabled = d.lunchEnabled && d.lunchStartMinutes != null,
            lunchStartMinutes = d.lunchStartMinutes ?: 780,
            lunchDurationMinutes = d.lunchDurationMinutes,
            dinnerEnabled = d.dinnerEnabled && d.dinnerStartMinutes != null,
            dinnerStartMinutes = d.dinnerStartMinutes ?: 1200,
            dinnerDurationMinutes = d.dinnerDurationMinutes,
            preferredSessionMinutes = d.preferredSessionMinutes,
            shortBreakMinutes = d.shortBreakMinutes,
            longBreakMinutes = d.longBreakMinutes,
            maxBacklogLecturesPerDay = d.maxBacklogLecturesPerDay,
            morningPreferredSubjectIds = d.morningPreferredSubjectIds,
            includeDailyRevision = d.includeDailyRevision,
            includeDppPractice = d.includeDppPractice,
            includeWeeklyRevisionAndTests = d.includeWeeklyRevisionAndTests,
            attendsLiveClasses = d.attendsLiveClasses ?: false,
            hasGeneratedPlanner = true,
            plannerGeneratedAtIso = DateTimeUtil.todayIso()
        )
    }

    fun evaluateDraftFeasibility(): PlannerFeasibilityReport? {
        val config = draftToConfig() ?: return null
        val d = _wizardDraft.value
        return PlannerEngine.analyzeFeasibility(
            config = config,
            subjects = d.subjects,
            liveClasses = d.liveClasses,
            extraActivities = d.extraActivities
        )
    }

    fun requestGenerateFromWizard(forceProceed: Boolean = false) {
        val config = draftToConfig()
        val d = _wizardDraft.value
        if (config == null || d.subjects.isEmpty()) {
            _snackbarMessage.value = "Please complete your subjects, lecture duration, target date, and routine first."
            return
        }
        val hasAnyWork = d.subjects.any {
            it.pendingLectures > 0 || it.pendingAssignments > 0 || it.pendingRevisionTopics > 0
        }
        if (!hasAnyWork) {
            _snackbarMessage.value = "Please add at least one pending lecture, assignment, or revision topic."
            return
        }

        val feasibility = PlannerEngine.analyzeFeasibility(
            config = config,
            subjects = d.subjects,
            liveClasses = d.liveClasses,
            extraActivities = d.extraActivities
        )

        if (!feasibility.isRealistic && !forceProceed) {
            _pendingFeasibilityDialog.value = feasibility
            return
        }

        _pendingFeasibilityDialog.value = null
        val existingTasks = (plannerState.value as? UiState.Success)?.data?.tasks.orEmpty()

        viewModelScope.launch {
            _isBusy.value = true
            val schedule = PlannerEngine.generateSchedule(
                config = config,
                subjects = d.subjects,
                liveClasses = d.liveClasses,
                extraActivities = d.extraActivities,
                existingTasks = existingTasks
            )
            val result = repository.saveGeneratedPlanner(
                userId = currentUserId,
                config = config,
                subjects = d.subjects,
                liveClasses = d.liveClasses,
                extraActivities = d.extraActivities,
                newScheduleTasks = schedule,
                existingTasks = existingTasks
            )
            _isBusy.value = false
            result.onSuccess {
                _wizardActive.value = false
                _selectedDateIso.value = DateTimeUtil.todayIso()
                _snackbarMessage.value = "Your personalized study planner is ready!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not save your planner. Please try again."
            }
        }
    }

    // --- Post-Setup Editing & Regeneration ---

    fun regenerateFromSaved(forceProceed: Boolean = false) {
        val bundle = (plannerState.value as? UiState.Success)?.data ?: return
        val config = bundle.config ?: return
        if (bundle.subjects.isEmpty()) {
            _snackbarMessage.value = "Please add at least one subject before regenerating your planner."
            return
        }
        val feasibility = PlannerEngine.analyzeFeasibility(
            config = config,
            subjects = bundle.subjects,
            liveClasses = bundle.liveClasses,
            extraActivities = bundle.extraActivities
        )
        if (!feasibility.isRealistic && !forceProceed) {
            _pendingFeasibilityDialog.value = feasibility
            return
        }
        _pendingFeasibilityDialog.value = null

        viewModelScope.launch {
            _isBusy.value = true
            val updatedConfig = config.copy(
                hasGeneratedPlanner = true,
                plannerGeneratedAtIso = DateTimeUtil.todayIso()
            )
            val schedule = PlannerEngine.generateSchedule(
                config = updatedConfig,
                subjects = bundle.subjects,
                liveClasses = bundle.liveClasses,
                extraActivities = bundle.extraActivities,
                existingTasks = bundle.tasks
            )
            val res = repository.saveGeneratedPlanner(
                userId = currentUserId,
                config = updatedConfig,
                subjects = bundle.subjects,
                liveClasses = bundle.liveClasses,
                extraActivities = bundle.extraActivities,
                newScheduleTasks = schedule,
                existingTasks = bundle.tasks
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Planner regenerated while preserving completed tasks."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to regenerate planner."
            }
        }
    }

    fun updateSavedConfig(updated: PlannerConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveConfig(currentUserId, updated)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update settings." }
        }
    }

    fun saveSavedSubject(subject: Subject) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveSubject(currentUserId, subject)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save subject." }
        }
    }

    fun deleteSavedSubject(subjectId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteSubject(currentUserId, subjectId)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete subject." }
        }
    }

    fun saveSavedLiveClass(liveClass: LiveClass) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveLiveClass(currentUserId, liveClass)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save live class." }
        }
    }

    fun deleteSavedLiveClass(classId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteLiveClass(currentUserId, classId)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete live class." }
        }
    }

    fun saveSavedExtraActivity(activity: ExtraActivity) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveExtraActivity(currentUserId, activity)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save activity." }
        }
    }

    fun deleteSavedExtraActivity(activityId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteExtraActivity(currentUserId, activityId)
            _isBusy.value = false
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete activity." }
        }
    }

    // --- Task Actions ---

    fun toggleTaskCompletion(task: StudyTask) {
        val bundle = (plannerState.value as? UiState.Success)?.data ?: return
        val newStatus = if (task.statusEnum == TaskStatus.COMPLETED) TaskStatus.PENDING else TaskStatus.COMPLETED
        val actualMin = if (newStatus == TaskStatus.COMPLETED) task.durationMinutes else 0

        viewModelScope.launch {
            val res = repository.updateTaskStatus(currentUserId, task.id, newStatus, actualMin)
            res.onSuccess {
                // Keep Subject counters synchronized
                val subId = task.subjectId
                if (!subId.isNullOrBlank() && task.unitCount > 0) {
                    val subject = bundle.subjects.firstOrNull { it.id == subId }
                    if (subject != null) {
                        val delta = if (newStatus == TaskStatus.COMPLETED) 1 else -1
                        val updatedSub = when (task.taskTypeEnum) {
                            TaskType.LECTURE -> subject.copy(
                                completedLectures = (subject.completedLectures + delta).coerceAtLeast(0),
                                pendingLectures = (subject.pendingLectures - delta).coerceAtLeast(0)
                            )
                            TaskType.DPP -> subject.copy(
                                completedAssignments = (subject.completedAssignments + delta).coerceAtLeast(0),
                                pendingAssignments = (subject.pendingAssignments - delta).coerceAtLeast(0)
                            )
                            TaskType.REVISION -> subject.copy(
                                completedRevisionTopics = (subject.completedRevisionTopics + delta).coerceAtLeast(0),
                                pendingRevisionTopics = (subject.pendingRevisionTopics - delta).coerceAtLeast(0)
                            )
                            else -> null
                        }
                        if (updatedSub != null) {
                            repository.saveSubject(currentUserId, updatedSub)
                        }
                    }
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update task."
            }
        }
    }

    fun skipTask(task: StudyTask) {
        viewModelScope.launch {
            val res = repository.updateTaskStatus(currentUserId, task.id, TaskStatus.SKIPPED, 0)
            res.onSuccess {
                _snackbarMessage.value = "'${task.title}' marked as skipped."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to skip task."
            }
        }
    }

    fun findRescheduleOptions(task: StudyTask): List<RescheduleSlotOption> {
        val bundle = (plannerState.value as? UiState.Success)?.data ?: return emptyList()
        val config = bundle.config ?: return emptyList()
        val fromIso = maxOf(DateTimeUtil.todayIso(), task.dateIso)
        return PlannerEngine.findRescheduleSlots(
            task = task,
            config = config,
            liveClasses = bundle.liveClasses,
            extraActivities = bundle.extraActivities,
            allExistingTasks = bundle.tasks,
            fromDateIso = fromIso
        )
    }

    fun confirmRescheduleTask(task: StudyTask, option: RescheduleSlotOption) {
        val bundle = (plannerState.value as? UiState.Success)?.data ?: return
        val overlapError = PlannerEngine.hasTimeOverlap(
            dateIso = option.dateIso,
            startMinutes = option.startMinutes,
            endMinutes = option.endMinutes,
            excludeTaskId = task.id,
            allTasks = bundle.tasks,
            config = bundle.config
        )
        if (overlapError != null) {
            _snackbarMessage.value = overlapError
            return
        }
        viewModelScope.launch {
            val res = repository.rescheduleTask(
                userId = currentUserId,
                taskId = task.id,
                newDateIso = option.dateIso,
                newStartMinutes = option.startMinutes,
                newEndMinutes = option.endMinutes
            )
            res.onSuccess {
                _snackbarMessage.value = "Rescheduled '${task.title}' to ${option.label}"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not reschedule task."
            }
        }
    }

    fun saveOrUpdateManualTask(
        existingTask: StudyTask?,
        dateIso: String,
        startMinutes: Int,
        endMinutes: Int,
        title: String,
        subject: Subject?,
        taskType: TaskType,
        notes: String?
    ): String? {
        val bundle = (plannerState.value as? UiState.Success)?.data
        val overlap = PlannerEngine.hasTimeOverlap(
            dateIso = dateIso,
            startMinutes = startMinutes,
            endMinutes = endMinutes,
            excludeTaskId = existingTask?.id,
            allTasks = bundle?.tasks.orEmpty(),
            config = bundle?.config
        )
        if (overlap != null) return overlap

        val task = (existingTask ?: StudyTask()).copy(
            userId = currentUserId,
            dateIso = dateIso,
            startMinutes = startMinutes,
            endMinutes = endMinutes,
            title = title.trim(),
            subjectId = subject?.id,
            subjectName = subject?.name,
            taskType = taskType.name,
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
            manual = existingTask?.manual ?: true
        )
        viewModelScope.launch {
            val res = repository.saveTask(currentUserId, task)
            res.onSuccess {
                _snackbarMessage.value = if (existingTask == null) "Task added to schedule." else "Task updated."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save task."
            }
        }
        return null
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            val res = repository.deleteTask(currentUserId, taskId)
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to delete task." }
        }
    }

    fun computeSummary(bundle: PlannerDataBundle): DashboardSummary =
        PlannerEngine.computeDashboardSummary(
            config = bundle.config,
            subjects = bundle.subjects,
            tasks = bundle.tasks
        )

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
