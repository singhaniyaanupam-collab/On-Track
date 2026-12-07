package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.model.ExtraActivity
import com.example.domain.model.LiveClass
import com.example.domain.model.PlannerConfig
import com.example.domain.model.PlannerDataBundle
import com.example.domain.model.StudyTask
import com.example.domain.model.Subject
import com.example.domain.model.TaskStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

interface PlannerRepository {
    fun observePlannerData(userId: String): Flow<PlannerDataBundle>
    suspend fun saveConfig(userId: String, config: PlannerConfig): Result<Unit>
    suspend fun saveSubject(userId: String, subject: Subject): Result<Subject>
    suspend fun deleteSubject(userId: String, subjectId: String): Result<Unit>
    suspend fun saveLiveClass(userId: String, liveClass: LiveClass): Result<LiveClass>
    suspend fun deleteLiveClass(userId: String, classId: String): Result<Unit>
    suspend fun saveExtraActivity(userId: String, activity: ExtraActivity): Result<ExtraActivity>
    suspend fun deleteExtraActivity(userId: String, activityId: String): Result<Unit>
    suspend fun saveTask(userId: String, task: StudyTask): Result<StudyTask>
    suspend fun updateTaskStatus(
        userId: String,
        taskId: String,
        status: TaskStatus,
        actualMinutes: Int
    ): Result<Unit>
    suspend fun rescheduleTask(
        userId: String,
        taskId: String,
        newDateIso: String,
        newStartMinutes: Int,
        newEndMinutes: Int
    ): Result<Unit>
    suspend fun deleteTask(userId: String, taskId: String): Result<Unit>
    suspend fun saveGeneratedPlanner(
        userId: String,
        config: PlannerConfig,
        subjects: List<Subject>,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        newScheduleTasks: List<StudyTask>,
        existingTasks: List<StudyTask>
    ): Result<Unit>
}

class FirestorePlannerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : PlannerRepository {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        userId: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    override fun observePlannerData(userId: String): Flow<PlannerDataBundle> = flow {
        requireUserId(userId)
        val userDoc = db.collection("users").document(userId)

        val configFlow = userDoc.collection("planner").document("config")
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(PlannerConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            }
            .logFirestoreErrors(userId, OperationType.GET, "users/$userId/planner/config")

        val subjectsFlow = userDoc.collection("subjects")
            .snapshots()
            .map { snap -> snap.toObjects(Subject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/subjects")

        val liveClassesFlow = userDoc.collection("liveClasses")
            .snapshots()
            .map { snap -> snap.toObjects(LiveClass::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/liveClasses")

        val activitiesFlow = userDoc.collection("extraActivities")
            .snapshots()
            .map { snap -> snap.toObjects(ExtraActivity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/extraActivities")

        val tasksFlow = userDoc.collection("tasks")
            .snapshots()
            .map { snap -> snap.toObjects(StudyTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(userId, OperationType.LIST, "users/$userId/tasks")

        emitAll(
            combine(configFlow, subjectsFlow, liveClassesFlow, activitiesFlow, tasksFlow) {
                config, subjects, liveClasses, activities, tasks ->
                PlannerDataBundle(
                    config = config,
                    subjects = subjects.sortedBy { it.name.lowercase() },
                    liveClasses = liveClasses.sortedBy { it.startMinutes },
                    extraActivities = activities.sortedBy { it.startMinutes },
                    tasks = tasks.sortedWith(compareBy({ it.dateIso }, { it.startMinutes }))
                )
            }
        )
    }

    override suspend fun saveConfig(userId: String, config: PlannerConfig): Result<Unit> {
        val path = "users/$userId/planner/config"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("planner").document("config")
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(configUpdateMap(config)).await()
            } else {
                docRef.set(configCreateMap(uid, config)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveSubject(userId: String, subject: Subject): Result<Subject> {
        val docId = subject.id.takeIf { it.isNotBlank() } ?: newSafeId("sub")
        val path = "users/$userId/subjects/$docId"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = subject.name.trim().take(100)
            require(trimmedName.isNotEmpty()) { "Subject name cannot be empty" }
            val clean = subject.copy(
                id = docId,
                userId = uid,
                name = trimmedName,
                pendingLectures = subject.pendingLectures.coerceIn(0, 2000),
                completedLectures = subject.completedLectures.coerceIn(0, 2000),
                pendingAssignments = subject.pendingAssignments.coerceIn(0, 2000),
                completedAssignments = subject.completedAssignments.coerceIn(0, 2000),
                pendingRevisionTopics = subject.pendingRevisionTopics.coerceIn(0, 2000),
                completedRevisionTopics = subject.completedRevisionTopics.coerceIn(0, 2000),
                colorIndex = subject.colorIndex.coerceIn(0, 20)
            )
            val docRef = db.collection("users").document(uid).collection("subjects").document(docId)
            val exists = subject.id.isNotBlank() && docRef.get().await().exists()
            if (exists) {
                docRef.update(subjectUpdateMap(clean)).await()
            } else {
                docRef.set(subjectCreateMap(uid, clean)).await()
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteSubject(userId: String, subjectId: String): Result<Unit> {
        val path = "users/$userId/subjects/$subjectId"
        return try {
            val uid = requireUserId(userId)
            require(subjectId.isNotBlank())
            db.collection("users").document(uid).collection("subjects").document(subjectId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveLiveClass(userId: String, liveClass: LiveClass): Result<LiveClass> {
        val docId = liveClass.id.takeIf { it.isNotBlank() } ?: newSafeId("lc")
        val path = "users/$userId/liveClasses/$docId"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = liveClass.name.trim().take(100)
            require(trimmedName.isNotEmpty()) { "Class name cannot be empty" }
            require(liveClass.endMinutes > liveClass.startMinutes) { "End time must be after start time" }
            require(liveClass.daysOfWeek.isNotEmpty()) { "Select at least one day" }
            val clean = liveClass.copy(
                id = docId,
                userId = uid,
                name = trimmedName,
                daysOfWeek = liveClass.daysOfWeek.distinct().sorted()
            )
            val docRef = db.collection("users").document(uid).collection("liveClasses").document(docId)
            val exists = liveClass.id.isNotBlank() && docRef.get().await().exists()
            if (exists) {
                docRef.update(liveClassUpdateMap(clean)).await()
            } else {
                docRef.set(liveClassCreateMap(uid, clean)).await()
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteLiveClass(userId: String, classId: String): Result<Unit> {
        val path = "users/$userId/liveClasses/$classId"
        return try {
            val uid = requireUserId(userId)
            require(classId.isNotBlank())
            db.collection("users").document(uid).collection("liveClasses").document(classId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveExtraActivity(userId: String, activity: ExtraActivity): Result<ExtraActivity> {
        val docId = activity.id.takeIf { it.isNotBlank() } ?: newSafeId("act")
        val path = "users/$userId/extraActivities/$docId"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = activity.name.trim().take(100)
            require(trimmedName.isNotEmpty()) { "Activity name cannot be empty" }
            require(activity.endMinutes > activity.startMinutes) { "End time must be after start time" }
            require(activity.daysOfWeek.isNotEmpty()) { "Select at least one day" }
            val clean = activity.copy(
                id = docId,
                userId = uid,
                name = trimmedName,
                category = activity.category.ifBlank { "Personal" }.take(50),
                daysOfWeek = activity.daysOfWeek.distinct().sorted(),
                specificDateIso = activity.specificDateIso?.takeIf { it.length == 10 }
            )
            val docRef = db.collection("users").document(uid).collection("extraActivities").document(docId)
            val exists = activity.id.isNotBlank() && docRef.get().await().exists()
            if (exists) {
                docRef.update(activityUpdateMap(clean)).await()
            } else {
                docRef.set(activityCreateMap(uid, clean)).await()
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteExtraActivity(userId: String, activityId: String): Result<Unit> {
        val path = "users/$userId/extraActivities/$activityId"
        return try {
            val uid = requireUserId(userId)
            require(activityId.isNotBlank())
            db.collection("users").document(uid).collection("extraActivities").document(activityId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveTask(userId: String, task: StudyTask): Result<StudyTask> {
        val docId = task.id.takeIf { it.isNotBlank() } ?: newSafeId("task")
        val path = "users/$userId/tasks/$docId"
        return try {
            val uid = requireUserId(userId)
            val clean = task.copy(
                id = docId,
                userId = uid,
                title = task.title.trim().ifBlank { "Study Session" }.take(150),
                subjectId = task.subjectId?.takeIf { it.isNotBlank() }?.take(128),
                subjectName = task.subjectName?.takeIf { it.isNotBlank() }?.take(100),
                notes = task.notes?.takeIf { it.isNotBlank() }?.take(300),
                actualMinutes = task.actualMinutes.coerceIn(0, 720),
                unitCount = task.unitCount.coerceIn(0, 50)
            )
            val docRef = db.collection("users").document(uid).collection("tasks").document(docId)
            val exists = task.id.isNotBlank() && docRef.get().await().exists()
            if (exists) {
                docRef.update(taskUpdateMap(clean)).await()
            } else {
                docRef.set(taskCreateMap(uid, clean)).await()
            }
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateTaskStatus(
        userId: String,
        taskId: String,
        status: TaskStatus,
        actualMinutes: Int
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "actualMinutes" to actualMinutes.coerceIn(0, 720),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun rescheduleTask(
        userId: String,
        taskId: String,
        newDateIso: String,
        newStartMinutes: Int,
        newEndMinutes: Int
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank())
            require(newDateIso.length == 10)
            require(newEndMinutes > newStartMinutes)
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "dateIso" to newDateIso,
                        "startMinutes" to newStartMinutes,
                        "endMinutes" to newEndMinutes,
                        "status" to TaskStatus.PENDING.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(uid).collection("tasks").document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveGeneratedPlanner(
        userId: String,
        config: PlannerConfig,
        subjects: List<Subject>,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        newScheduleTasks: List<StudyTask>,
        existingTasks: List<StudyTask>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val userDoc = db.collection("users").document(uid)

            val configExists = userDoc.collection("planner").document("config").get().await().exists()
            val existingSubjectIds = userDoc.collection("subjects").get().await().documents.map { it.id }.toSet()
            val existingClassIds = userDoc.collection("liveClasses").get().await().documents.map { it.id }.toSet()
            val existingActIds = userDoc.collection("extraActivities").get().await().documents.map { it.id }.toSet()

            val operations = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

            // 1. Config
            val configRef = userDoc.collection("planner").document("config")
            operations.add { batch ->
                if (configExists) batch.update(configRef, configUpdateMap(config))
                else batch.set(configRef, configCreateMap(uid, config))
            }

            // 2. Subjects
            val newSubjectIds = subjects.map { it.id.ifBlank { newSafeId("sub") } }.toSet()
            for (removed in existingSubjectIds - newSubjectIds) {
                val ref = userDoc.collection("subjects").document(removed)
                operations.add { it.delete(ref) }
            }
            for (sub in subjects) {
                val subId = sub.id.ifBlank { newSafeId("sub") }
                val clean = sub.copy(id = subId, userId = uid)
                val ref = userDoc.collection("subjects").document(subId)
                operations.add { batch ->
                    if (subId in existingSubjectIds) batch.update(ref, subjectUpdateMap(clean))
                    else batch.set(ref, subjectCreateMap(uid, clean))
                }
            }

            // 3. Live classes
            val newClassIds = liveClasses.map { it.id.ifBlank { newSafeId("lc") } }.toSet()
            for (removed in existingClassIds - newClassIds) {
                val ref = userDoc.collection("liveClasses").document(removed)
                operations.add { it.delete(ref) }
            }
            for (lc in liveClasses) {
                val lcId = lc.id.ifBlank { newSafeId("lc") }
                val clean = lc.copy(id = lcId, userId = uid)
                val ref = userDoc.collection("liveClasses").document(lcId)
                operations.add { batch ->
                    if (lcId in existingClassIds) batch.update(ref, liveClassUpdateMap(clean))
                    else batch.set(ref, liveClassCreateMap(uid, clean))
                }
            }

            // 4. Extra activities
            val newActIds = extraActivities.map { it.id.ifBlank { newSafeId("act") } }.toSet()
            for (removed in existingActIds - newActIds) {
                val ref = userDoc.collection("extraActivities").document(removed)
                operations.add { it.delete(ref) }
            }
            for (act in extraActivities) {
                val actId = act.id.ifBlank { newSafeId("act") }
                val clean = act.copy(id = actId, userId = uid)
                val ref = userDoc.collection("extraActivities").document(actId)
                operations.add { batch ->
                    if (actId in existingActIds) batch.update(ref, activityUpdateMap(clean))
                    else batch.set(ref, activityCreateMap(uid, clean))
                }
            }

            // 5. Tasks: preserve completed tasks, delete old non-completed tasks, create new non-completed tasks
            val completedIds = existingTasks.filter { it.statusEnum == TaskStatus.COMPLETED }.map { it.id }.toSet()
            val nonCompletedOld = existingTasks.filter { it.statusEnum != TaskStatus.COMPLETED }
            for (old in nonCompletedOld) {
                if (old.id.isNotBlank()) {
                    val ref = userDoc.collection("tasks").document(old.id)
                    operations.add { it.delete(ref) }
                }
            }
            for (task in newScheduleTasks) {
                if (task.statusEnum == TaskStatus.COMPLETED && task.id in completedIds) {
                    continue // Already stored and preserved untouched
                }
                val taskId = task.id.takeIf { it.isNotBlank() } ?: newSafeId("task")
                val clean = task.copy(id = taskId, userId = uid)
                val ref = userDoc.collection("tasks").document(taskId)
                operations.add { batch ->
                    batch.set(ref, taskCreateMap(uid, clean))
                }
            }

            // Commit in chunks of 350 to stay safely below Firestore's 500-write batch limit
            for (chunk in operations.chunked(350)) {
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun newSafeId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun configCreateMap(uid: String, c: PlannerConfig): Map<String, Any> =
        (configUpdateMap(c) + mapOf(
            "userId" to uid,
            "createdAt" to FieldValue.serverTimestamp()
        )).filterValues { it != null } as Map<String, Any>

    private fun configUpdateMap(c: PlannerConfig): Map<String, Any> =
        mapOf(
            "averageLectureMinutes" to c.averageLectureMinutes.coerceIn(15, 480),
            "targetDateIso" to c.targetDateIso,
            "wakeUpMinutes" to c.wakeUpMinutes.coerceIn(0, 1439),
            "sleepMinutes" to c.sleepMinutes.coerceIn(0, 1439),
            "breakfastEnabled" to c.breakfastEnabled,
            "breakfastStartMinutes" to c.breakfastStartMinutes.coerceIn(0, 1439),
            "breakfastDurationMinutes" to c.breakfastDurationMinutes.coerceIn(5, 180),
            "lunchEnabled" to c.lunchEnabled,
            "lunchStartMinutes" to c.lunchStartMinutes.coerceIn(0, 1439),
            "lunchDurationMinutes" to c.lunchDurationMinutes.coerceIn(5, 180),
            "dinnerEnabled" to c.dinnerEnabled,
            "dinnerStartMinutes" to c.dinnerStartMinutes.coerceIn(0, 1439),
            "dinnerDurationMinutes" to c.dinnerDurationMinutes.coerceIn(5, 180),
            "preferredSessionMinutes" to c.preferredSessionMinutes.coerceIn(15, 240),
            "shortBreakMinutes" to c.shortBreakMinutes.coerceIn(5, 60),
            "longBreakMinutes" to c.longBreakMinutes.coerceIn(5, 120),
            "maxBacklogLecturesPerDay" to c.maxBacklogLecturesPerDay.coerceIn(1, 20),
            "morningPreferredSubjectIds" to c.morningPreferredSubjectIds.take(50),
            "includeDailyRevision" to c.includeDailyRevision,
            "includeDppPractice" to c.includeDppPractice,
            "includeWeeklyRevisionAndTests" to c.includeWeeklyRevisionAndTests,
            "attendsLiveClasses" to c.attendsLiveClasses,
            "hasGeneratedPlanner" to c.hasGeneratedPlanner,
            "plannerGeneratedAtIso" to c.plannerGeneratedAtIso?.take(32),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

    private fun subjectCreateMap(uid: String, s: Subject): Map<String, Any> =
        (subjectUpdateMap(s) + mapOf(
            "userId" to uid,
            "createdAt" to FieldValue.serverTimestamp()
        )).filterValues { it != null } as Map<String, Any>

    private fun subjectUpdateMap(s: Subject): Map<String, Any> =
        mapOf(
            "name" to s.name.trim().take(100),
            "pendingLectures" to s.pendingLectures.coerceIn(0, 2000),
            "completedLectures" to s.completedLectures.coerceIn(0, 2000),
            "pendingAssignments" to s.pendingAssignments.coerceIn(0, 2000),
            "completedAssignments" to s.completedAssignments.coerceIn(0, 2000),
            "pendingRevisionTopics" to s.pendingRevisionTopics.coerceIn(0, 2000),
            "completedRevisionTopics" to s.completedRevisionTopics.coerceIn(0, 2000),
            "priority" to s.priorityEnum.name,
            "colorIndex" to s.colorIndex.coerceIn(0, 20),
            "updatedAt" to FieldValue.serverTimestamp()
        )

    private fun liveClassCreateMap(uid: String, lc: LiveClass): Map<String, Any> =
        (liveClassUpdateMap(lc) + mapOf(
            "userId" to uid,
            "createdAt" to FieldValue.serverTimestamp()
        )).filterValues { it != null } as Map<String, Any>

    private fun liveClassUpdateMap(lc: LiveClass): Map<String, Any> =
        mapOf(
            "name" to lc.name.trim().take(100),
            "startMinutes" to lc.startMinutes.coerceIn(0, 1439),
            "endMinutes" to lc.endMinutes.coerceIn(1, 1440),
            "daysOfWeek" to lc.daysOfWeek.distinct().sorted(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

    private fun activityCreateMap(uid: String, act: ExtraActivity): Map<String, Any> =
        (activityUpdateMap(act) + mapOf(
            "userId" to uid,
            "createdAt" to FieldValue.serverTimestamp()
        )).filterValues { it != null } as Map<String, Any>

    private fun activityUpdateMap(act: ExtraActivity): Map<String, Any> =
        mapOf(
            "name" to act.name.trim().take(100),
            "category" to act.category.ifBlank { "Personal" }.take(50),
            "startMinutes" to act.startMinutes.coerceIn(0, 1439),
            "endMinutes" to act.endMinutes.coerceIn(1, 1440),
            "daysOfWeek" to act.daysOfWeek.distinct().sorted(),
            "repeatWeekly" to act.repeatWeekly,
            "specificDateIso" to act.specificDateIso?.takeIf { it.length == 10 },
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

    private fun taskCreateMap(uid: String, t: StudyTask): Map<String, Any> =
        (taskUpdateMap(t) + mapOf(
            "userId" to uid,
            "createdAt" to FieldValue.serverTimestamp()
        )).filterValues { it != null } as Map<String, Any>

    private fun taskUpdateMap(t: StudyTask): Map<String, Any> =
        mapOf(
            "dateIso" to t.dateIso,
            "startMinutes" to t.startMinutes.coerceIn(0, 1439),
            "endMinutes" to t.endMinutes.coerceIn(1, 1440),
            "title" to t.title.trim().take(150),
            "subjectId" to t.subjectId?.takeIf { it.isNotBlank() }?.take(128),
            "subjectName" to t.subjectName?.takeIf { it.isNotBlank() }?.take(100),
            "taskType" to t.taskTypeEnum.name,
            "status" to t.statusEnum.name,
            "actualMinutes" to t.actualMinutes.coerceIn(0, 720),
            "unitCount" to t.unitCount.coerceIn(0, 50),
            "notes" to t.notes?.takeIf { it.isNotBlank() }?.take(300),
            "manual" to t.manual,
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
}

/**
 * In-memory / local fallback implementation for offline fallback or automated Robolectric/JVM tests.
 */
class LocalFallbackPlannerRepository : PlannerRepository {
    private val state = MutableStateFlow(PlannerDataBundle(null, emptyList(), emptyList(), emptyList(), emptyList()))

    override fun observePlannerData(userId: String): Flow<PlannerDataBundle> = state

    override suspend fun saveConfig(userId: String, config: PlannerConfig): Result<Unit> {
        state.value = state.value.copy(config = config.copy(userId = userId))
        return Result.success(Unit)
    }

    override suspend fun saveSubject(userId: String, subject: Subject): Result<Subject> {
        val id = subject.id.ifBlank { "sub_${UUID.randomUUID().toString().take(8)}" }
        val clean = subject.copy(id = id, userId = userId)
        val list = state.value.subjects.filterNot { it.id == id } + clean
        state.value = state.value.copy(subjects = list.sortedBy { it.name.lowercase() })
        return Result.success(clean)
    }

    override suspend fun deleteSubject(userId: String, subjectId: String): Result<Unit> {
        state.value = state.value.copy(subjects = state.value.subjects.filterNot { it.id == subjectId })
        return Result.success(Unit)
    }

    override suspend fun saveLiveClass(userId: String, liveClass: LiveClass): Result<LiveClass> {
        val id = liveClass.id.ifBlank { "lc_${UUID.randomUUID().toString().take(8)}" }
        val clean = liveClass.copy(id = id, userId = userId)
        val list = state.value.liveClasses.filterNot { it.id == id } + clean
        state.value = state.value.copy(liveClasses = list.sortedBy { it.startMinutes })
        return Result.success(clean)
    }

    override suspend fun deleteLiveClass(userId: String, classId: String): Result<Unit> {
        state.value = state.value.copy(liveClasses = state.value.liveClasses.filterNot { it.id == classId })
        return Result.success(Unit)
    }

    override suspend fun saveExtraActivity(userId: String, activity: ExtraActivity): Result<ExtraActivity> {
        val id = activity.id.ifBlank { "act_${UUID.randomUUID().toString().take(8)}" }
        val clean = activity.copy(id = id, userId = userId)
        val list = state.value.extraActivities.filterNot { it.id == id } + clean
        state.value = state.value.copy(extraActivities = list.sortedBy { it.startMinutes })
        return Result.success(clean)
    }

    override suspend fun deleteExtraActivity(userId: String, activityId: String): Result<Unit> {
        state.value = state.value.copy(extraActivities = state.value.extraActivities.filterNot { it.id == activityId })
        return Result.success(Unit)
    }

    override suspend fun saveTask(userId: String, task: StudyTask): Result<StudyTask> {
        val id = task.id.ifBlank { "task_${UUID.randomUUID().toString().take(8)}" }
        val clean = task.copy(id = id, userId = userId)
        val list = state.value.tasks.filterNot { it.id == id } + clean
        state.value = state.value.copy(tasks = list.sortedWith(compareBy({ it.dateIso }, { it.startMinutes })))
        return Result.success(clean)
    }

    override suspend fun updateTaskStatus(
        userId: String,
        taskId: String,
        status: TaskStatus,
        actualMinutes: Int
    ): Result<Unit> {
        state.value = state.value.copy(
            tasks = state.value.tasks.map {
                if (it.id == taskId) it.copy(status = status.name, actualMinutes = actualMinutes) else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun rescheduleTask(
        userId: String,
        taskId: String,
        newDateIso: String,
        newStartMinutes: Int,
        newEndMinutes: Int
    ): Result<Unit> {
        state.value = state.value.copy(
            tasks = state.value.tasks.map {
                if (it.id == taskId) it.copy(
                    dateIso = newDateIso,
                    startMinutes = newStartMinutes,
                    endMinutes = newEndMinutes,
                    status = TaskStatus.PENDING.name
                ) else it
            }.sortedWith(compareBy({ it.dateIso }, { it.startMinutes }))
        )
        return Result.success(Unit)
    }

    override suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        state.value = state.value.copy(tasks = state.value.tasks.filterNot { it.id == taskId })
        return Result.success(Unit)
    }

    override suspend fun saveGeneratedPlanner(
        userId: String,
        config: PlannerConfig,
        subjects: List<Subject>,
        liveClasses: List<LiveClass>,
        extraActivities: List<ExtraActivity>,
        newScheduleTasks: List<StudyTask>,
        existingTasks: List<StudyTask>
    ): Result<Unit> {
        val preserved = existingTasks.filter { it.statusEnum == TaskStatus.COMPLETED }
        val mergedIds = preserved.map { it.id }.toSet()
        val finalTasks = preserved + newScheduleTasks.filterNot { it.id in mergedIds }
        state.value = PlannerDataBundle(
            config = config.copy(userId = userId),
            subjects = subjects.map { it.copy(userId = userId) },
            liveClasses = liveClasses.map { it.copy(userId = userId) },
            extraActivities = extraActivities.map { it.copy(userId = userId) },
            tasks = finalTasks.sortedWith(compareBy({ it.dateIso }, { it.startMinutes }))
        )
        return Result.success(Unit)
    }
}
