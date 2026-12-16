package com.example.sync

import android.content.Context
import com.example.data.local.ChecklistEntity
import com.example.data.local.FolderEntity
import com.example.data.local.GoalCheckEntity
import com.example.data.local.GoalPlanEntity
import com.example.data.local.GoalTaskEntity
import com.example.data.local.HabitCompletionEntity
import com.example.data.local.HabitEntity
import com.example.data.local.HabitMissedResolutionEntity
import com.example.data.local.LifeManagerDatabase
import com.example.data.local.SurveyAnswerEntity
import com.example.data.local.SurveyEntity
import com.example.data.local.SurveyQuestionEntity
import com.example.data.local.SurveyResponseEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TaskEntity
import com.example.data.local.TextCardEntity
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed class SyncResult {
    object Success : SyncResult()
    object NotConfigured : SyncResult()
    object SignedOut : SyncResult()
    object Offline : SyncResult()
    data class Error(val message: String) : SyncResult()
}

suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
    kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            continuation.resume(result) {}
        }
        addOnFailureListener { exception ->
            continuation.resumeWith(Result.failure(exception))
        }
    }

class FirestoreSyncManager(
    private val context: Context,
    private val database: LifeManagerDatabase,
    private val syncPreferences: SyncPreferences
) {

    private val syncMutex = Mutex()

    // ---- Quota savers (Firestore free plan: 20K writes/day, 50K reads/day) ----
    private val hashPrefs by lazy {
        context.getSharedPreferences("life_manager_push_hashes", Context.MODE_PRIVATE)
    }
    private var pullThisSync = true

    private fun lastPullAt(): Long = hashPrefs.getLong("__last_pull_at", 0L)

    /** Writes the document only if its content changed since the last successful push. */
    private suspend fun pushIfChanged(
        ref: com.google.firebase.firestore.DocumentReference,
        map: Map<String, Any?>
    ) {
        val hash = map.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }.hashCode().toString()
        if (hashPrefs.getString(ref.path, null) == hash) return
        ref.set(map, SetOptions.merge()).await()
        hashPrefs.edit().putString(ref.path, hash).apply()
    }

    /** Reads a whole collection only when a pull is due; otherwise returns nothing (0 reads). */
    private suspend fun fetchRemote(
        col: com.google.firebase.firestore.CollectionReference
    ): RemoteDocs {
        if (!pullThisSync) return RemoteDocs(emptyList())
        return RemoteDocs(col.get().await().documents)
    }

    /**
     * Reads a whole collection straight from the server (never from the local cache), or returns
     * null when no pull is due. Used for goals, where a missing remote document means "deleted on
     * another device" - so a partial cache must never be mistaken for the full cloud state.
     */
    private suspend fun fetchRemoteFromServer(
        col: com.google.firebase.firestore.CollectionReference
    ): List<com.google.firebase.firestore.DocumentSnapshot>? {
        if (!pullThisSync) return null
        return col.get(com.google.firebase.firestore.Source.SERVER).await().documents
    }

    private class RemoteDocs(val documents: List<com.google.firebase.firestore.DocumentSnapshot>)

    /** Forget what was pushed so the next sync re-uploads everything. */
    fun resetPushCache() {
        hashPrefs.edit().clear().apply()
    }

    /** True while a sync is running. */
    val isSyncing: Boolean
        get() = syncMutex.isLocked

    /** Time the last sync finished (used to ignore the DB writes the sync itself makes). */
    @Volatile
    var lastFinishedAt: Long = 0L
        private set

    /** Only one sync runs at a time; a second caller waits for the first to finish. */
    suspend fun sync(forcePull: Boolean = false): SyncResult = syncMutex.withLock {
        try {
            pullThisSync = forcePull ||
                lastPullAt() == 0L ||
                System.currentTimeMillis() - lastPullAt() > PULL_INTERVAL_MS
            performSync()
        } finally {
            lastFinishedAt = System.currentTimeMillis()
        }
    }

    private suspend fun performSync(): SyncResult = withContext(Dispatchers.IO) {
        if (!FirebaseConfigHelper.isFirebaseConfigured(context)) {
            syncPreferences.updateSyncState(
                SyncState.NOT_CONFIGURED,
                isConfigured = false,
                errorMessage = "Firebase is not configured. google-services.json is missing."
            )
            return@withContext SyncResult.NotConfigured
        }

        // Obtain authenticated Firebase user - Firebase UID is the canonical identity
        val currentUser = try {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        }

        if (currentUser == null) {
            syncPreferences.updateSyncState(
                SyncState.SIGNED_OUT,
                isConfigured = true,
                uid = null,
                userEmail = null,
                errorMessage = "User is signed out. Local Room data is active."
            )
            return@withContext SyncResult.SignedOut
        }

        val uid = currentUser.uid
        val email = currentUser.email
        syncPreferences.setCurrentUser(uid, email)

        if (!NetworkUtils.isOnline(context)) {
            syncPreferences.updateSyncState(
                SyncState.OFFLINE,
                isConfigured = true,
                uid = uid,
                userEmail = email,
                errorMessage = "Device is currently offline."
            )
            return@withContext SyncResult.Offline
        }

        val firestore = FirebaseConfigHelper.getFirestore(context)
        if (firestore == null) {
            syncPreferences.updateSyncState(
                SyncState.NOT_CONFIGURED,
                isConfigured = false,
                uid = uid,
                userEmail = email,
                errorMessage = "Could not initialize Firestore."
            )
            return@withContext SyncResult.NotConfigured
        }

        syncPreferences.updateSyncState(
            SyncState.SYNCING,
            isConfigured = true,
            uid = uid,
            userEmail = email
        )

        try {
            // Strictly canonical cloud path: /users/{uid}/...
            val userDoc = firestore.collection("users").document(uid)

            // 1. Process local tombstones (deleted items)
            processTombstones(userDoc)

            // 2. Sync Tasks
            syncTasks(userDoc)

            // 3. Sync Habits & Completions & Missed Resolutions
            syncHabits(userDoc)
            syncHabitCompletions(userDoc)
            syncHabitResolutions(userDoc)

            // 4. Sync Data (Folders & TextCards)
            syncFolders(userDoc)
            syncTextCards(userDoc)
            syncChecklists(userDoc)

            // 5. Sync Surveys (Surveys, Questions, Responses, Answers)
            syncSurveys(userDoc)
            syncSurveyQuestions(userDoc)
            syncSurveyResponses(userDoc)
            syncSurveyAnswers(userDoc)

            // 6. Sync Goals (Plans, weekly Tasks, daily Checks)
            syncGoalPlans(userDoc)
            syncGoalTasks(userDoc)
            syncGoalChecks(userDoc)

            if (pullThisSync) hashPrefs.edit().putLong("__last_pull_at", System.currentTimeMillis()).apply()
            syncPreferences.updateSyncState(
                SyncState.SYNCED,
                isConfigured = true,
                uid = uid,
                userEmail = email
            )
            SyncResult.Success
        } catch (e: Exception) {
            syncPreferences.updateSyncState(
                SyncState.ERROR,
                isConfigured = true,
                uid = uid,
                userEmail = email,
                errorMessage = e.message ?: "Sync error occurred"
            )
            SyncResult.Error(e.message ?: "Unknown sync error")
        }
    }

    private suspend fun processTombstones(userDoc: com.google.firebase.firestore.DocumentReference) {
        val tombstones = database.syncTombstoneDao().getAllTombstones()
        for (t in tombstones) {
            try {
                when (t.entityType) {
                    "TASK" -> userDoc.collection("tasks").document(t.entityId).delete().await()
                    "HABIT" -> userDoc.collection("habits").document(t.entityId).delete().await()
                    "HABIT_COMPLETION" -> userDoc.collection("habit_completions").document("${t.entityId}__${t.extraId}").delete().await()
                    "FOLDER" -> userDoc.collection("folders").document(t.entityId).delete().await()
                    "TEXT_CARD" -> userDoc.collection("text_cards").document(t.entityId).delete().await()
                    "CHECKLIST" -> userDoc.collection("checklists").document(t.entityId).delete().await()
                    "SURVEY" -> userDoc.collection("surveys").document(t.entityId).delete().await()
                    "SURVEY_RESPONSE" -> userDoc.collection("survey_responses").document(t.entityId).delete().await()
                    "SURVEY_QUESTION" -> userDoc.collection("survey_questions").document(t.entityId).delete().await()
                    "SURVEY_ANSWER" -> userDoc.collection("survey_answers").document(t.entityId).delete().await()
                    "GOAL_PLAN" -> userDoc.collection("goal_plans").document(t.entityId).delete().await()
                    "GOAL_TASK" -> userDoc.collection("goal_tasks").document(t.entityId).delete().await()
                    "GOAL_CHECK" -> userDoc.collection("goal_checks").document("${t.entityId}__${t.extraId}").delete().await()
                }
                database.syncTombstoneDao().deleteTombstone(t.id)
            } catch (_: Exception) {}
        }
    }

    private suspend fun syncTasks(userDoc: com.google.firebase.firestore.DocumentReference) {
        val tasksCol = userDoc.collection("tasks")

        // Push local tasks

        val remoteTasks = fetchRemote(tasksCol)
        for (doc in remoteTasks.documents) {
            val id = doc.getString("id") ?: doc.id
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val localTask = database.taskDao().getTaskById(id)
            if (localTask == null) {
                val newTask = TaskEntity(
                    id = id,
                    title = doc.getString("title") ?: "",
                    description = doc.getString("description") ?: "",
                    dueDate = doc.getLong("dueDate") ?: 0L,
                    dueTime = doc.getString("dueTime"),
                    durationMinutes = (doc.getLong("durationMinutes") ?: 30L).toInt(),
                    kind = doc.getString("kind") ?: "TASK",
                    deadlineAt = doc.getLong("deadlineAt"),
                    isCompleted = doc.getBoolean("isCompleted") ?: false,
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    completedAt = doc.getLong("completedAt"),
                    updatedAt = remoteUpdatedAt,
                    priority = doc.getString("priority") ?: "MEDIUM",
                    category = doc.getString("category") ?: "عام",
                    syncStatus = SyncStatus.SYNCED.name,
                    recurrenceType = doc.getString("recurrenceType") ?: "NONE",
                    recurrenceDays = doc.getString("recurrenceDays") ?: "",
                    seriesId = doc.getString("seriesId"),
                    recurrenceEnd = doc.getString("recurrenceEnd") ?: "CONTINUOUS",
                    recurrenceCount = (doc.getLong("recurrenceCount"))?.toInt(),
                    recurrenceUntil = doc.getLong("recurrenceUntil"),
                    occurrenceIndex = (doc.getLong("occurrenceIndex") ?: 0L).toInt()
                )
                database.taskDao().insertTask(newTask)
            } else if (remoteUpdatedAt > localTask.updatedAt) {
                val updatedTask = localTask.copy(
                    title = doc.getString("title") ?: localTask.title,
                    description = doc.getString("description") ?: localTask.description,
                    dueDate = doc.getLong("dueDate") ?: localTask.dueDate,
                    dueTime = doc.getString("dueTime"),
                    durationMinutes = (doc.getLong("durationMinutes") ?: localTask.durationMinutes.toLong()).toInt(),
                    kind = doc.getString("kind") ?: localTask.kind,
                    deadlineAt = doc.getLong("deadlineAt") ?: localTask.deadlineAt,
                    isCompleted = doc.getBoolean("isCompleted") ?: localTask.isCompleted,
                    completedAt = doc.getLong("completedAt"),
                    updatedAt = remoteUpdatedAt,
                    priority = doc.getString("priority") ?: localTask.priority,
                    category = doc.getString("category") ?: localTask.category,
                    recurrenceType = doc.getString("recurrenceType") ?: "NONE",
                    recurrenceDays = doc.getString("recurrenceDays") ?: "",
                    seriesId = doc.getString("seriesId"),
                    recurrenceEnd = doc.getString("recurrenceEnd") ?: localTask.recurrenceEnd,
                    recurrenceCount = (doc.getLong("recurrenceCount"))?.toInt()
                        ?: localTask.recurrenceCount,
                    recurrenceUntil = doc.getLong("recurrenceUntil") ?: localTask.recurrenceUntil,
                    occurrenceIndex = (doc.getLong("occurrenceIndex") ?: 0L).toInt(),
                    syncStatus = SyncStatus.SYNCED.name
                )
                database.taskDao().updateTask(updatedTask)
            }
        }

        val localTasks = database.taskDao().getAllTasksSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (task in localTasks) {
            val taskMap = hashMapOf<String, Any?>(
                "id" to task.id,
                "title" to task.title,
                "description" to task.description,
                "dueDate" to task.dueDate,
                "dueTime" to task.dueTime,
                "durationMinutes" to task.durationMinutes,
                "kind" to task.kind,
                "deadlineAt" to task.deadlineAt,
                "isCompleted" to task.isCompleted,
                "createdAt" to task.createdAt,
                "completedAt" to task.completedAt,
                "updatedAt" to task.updatedAt,
                "priority" to task.priority,
                "category" to task.category,
                "recurrenceType" to task.recurrenceType,
                "recurrenceDays" to task.recurrenceDays,
                "seriesId" to task.seriesId,
                "recurrenceEnd" to task.recurrenceEnd,
                "recurrenceCount" to task.recurrenceCount,
                "recurrenceUntil" to task.recurrenceUntil,
                "occurrenceIndex" to task.occurrenceIndex
            )
            pushIfChanged(tasksCol.document(task.id), taskMap)
        }
    }

    private suspend fun syncHabits(userDoc: com.google.firebase.firestore.DocumentReference) {
        val habitsCol = userDoc.collection("habits")

        // Push local habits

        val remoteHabits = fetchRemote(habitsCol)
        for (doc in remoteHabits.documents) {
            val id = doc.getString("id") ?: doc.id
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val localHabit = database.habitDao().getHabitById(id)
            if (localHabit == null) {
                val newHabit = HabitEntity(
                    id = id,
                    name = doc.getString("name") ?: "",
                    description = doc.getString("description") ?: "",
                    isEveryDay = doc.getBoolean("isEveryDay") ?: true,
                    daysOfWeek = doc.getString("daysOfWeek") ?: "1,2,3,4,5,6,7",
                    notificationEnabled = doc.getBoolean("notificationEnabled") ?: false,
                    notificationTime = doc.getString("notificationTime"),
                    scheduledTime = doc.getString("scheduledTime"),
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = remoteUpdatedAt,
                    colorHex = doc.getLong("colorHex") ?: 0xFF006C5F,
                    categoryIcon = doc.getString("categoryIcon") ?: "check_circle",
                    sortOrder = doc.getLong("sortOrder")?.toInt() ?: 0,
                    syncStatus = SyncStatus.SYNCED.name
                )
                database.habitDao().insertHabit(newHabit)
            } else if (remoteUpdatedAt > localHabit.updatedAt) {
                val updatedHabit = localHabit.copy(
                    name = doc.getString("name") ?: localHabit.name,
                    description = doc.getString("description") ?: localHabit.description,
                    isEveryDay = doc.getBoolean("isEveryDay") ?: localHabit.isEveryDay,
                    daysOfWeek = doc.getString("daysOfWeek") ?: localHabit.daysOfWeek,
                    notificationEnabled = doc.getBoolean("notificationEnabled") ?: localHabit.notificationEnabled,
                    notificationTime = doc.getString("notificationTime"),
                    scheduledTime = if (doc.contains("scheduledTime")) doc.getString("scheduledTime") else localHabit.scheduledTime,
                    updatedAt = remoteUpdatedAt,
                    colorHex = doc.getLong("colorHex") ?: localHabit.colorHex,
                    categoryIcon = doc.getString("categoryIcon") ?: localHabit.categoryIcon,
                    sortOrder = doc.getLong("sortOrder")?.toInt() ?: localHabit.sortOrder,
                    syncStatus = SyncStatus.SYNCED.name
                )
                database.habitDao().updateHabit(updatedHabit)
            }
        }

        val localHabits = database.habitDao().getAllHabitsSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (h in localHabits) {
            val map = hashMapOf<String, Any?>(
                "id" to h.id,
                "name" to h.name,
                "description" to h.description,
                "isEveryDay" to h.isEveryDay,
                "daysOfWeek" to h.daysOfWeek,
                "notificationEnabled" to h.notificationEnabled,
                "notificationTime" to h.notificationTime,
                "scheduledTime" to h.scheduledTime,
                "createdAt" to h.createdAt,
                "updatedAt" to h.updatedAt,
                "colorHex" to h.colorHex,
                "categoryIcon" to h.categoryIcon,
                "sortOrder" to h.sortOrder
            )
            pushIfChanged(habitsCol.document(h.id), map)
        }
    }

    private suspend fun syncHabitCompletions(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("habit_completions")

        val remoteCompletions = fetchRemote(col)
        for (doc in remoteCompletions.documents) {
            val habitId = doc.getString("habitId") ?: continue
            val dateTimestamp = doc.getLong("dateTimestamp") ?: continue
            val completedAt = doc.getLong("completedAt") ?: System.currentTimeMillis()
            if (!database.habitDao().isCompletedOnDate(habitId, dateTimestamp)) {
                database.habitDao().insertCompletion(
                    HabitCompletionEntity(
                        habitId = habitId,
                        dateTimestamp = dateTimestamp,
                        completedAt = completedAt
                    )
                )
            }
        }

        val localCompletions = database.habitDao().getAllCompletionsSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (c in localCompletions) {
            val docId = "${c.habitId}__${c.dateTimestamp}"
            val map = hashMapOf(
                "habitId" to c.habitId,
                "dateTimestamp" to c.dateTimestamp,
                "completedAt" to c.completedAt
            )
            pushIfChanged(col.document(docId), map)
        }
    }

    private suspend fun syncHabitResolutions(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("habit_resolutions")

        val remoteResolutions = fetchRemote(col)
        for (doc in remoteResolutions.documents) {
            val habitId = doc.getString("habitId") ?: continue
            val dateTimestamp = doc.getLong("dateTimestamp") ?: continue
            val resolution = doc.getString("resolution") ?: "BROKEN"
            val resolvedAt = doc.getLong("resolvedAt") ?: System.currentTimeMillis()
            database.habitDao().insertMissedResolution(
                HabitMissedResolutionEntity(
                    habitId = habitId,
                    dateTimestamp = dateTimestamp,
                    resolution = resolution,
                    resolvedAt = resolvedAt
                )
            )
        }

        val localResolutions = database.habitDao().getAllMissedResolutionsSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (r in localResolutions) {
            val docId = "${r.habitId}__${r.dateTimestamp}"
            val map = hashMapOf(
                "habitId" to r.habitId,
                "dateTimestamp" to r.dateTimestamp,
                "resolution" to r.resolution,
                "resolvedAt" to r.resolvedAt
            )
            pushIfChanged(col.document(docId), map)
        }
    }

    private suspend fun syncFolders(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("folders")

        val remoteFolders = fetchRemote(col)
        for (doc in remoteFolders.documents) {
            val id = doc.getString("id") ?: doc.id
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val localFolder = database.folderDao().getFolderById(id)
            if (localFolder == null) {
                val newFolder = FolderEntity(
                    id = id,
                    name = doc.getString("name") ?: "",
                    description = doc.getString("description") ?: "",
                    colorHex = doc.getLong("colorHex") ?: 0xFF006C5F,
                    iconName = doc.getString("iconName") ?: "folder",
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = remoteUpdatedAt,
                    syncStatus = SyncStatus.SYNCED.name
                )
                database.folderDao().insertFolder(newFolder)
            } else if (remoteUpdatedAt > localFolder.updatedAt) {
                val updatedFolder = localFolder.copy(
                    name = doc.getString("name") ?: localFolder.name,
                    description = doc.getString("description") ?: localFolder.description,
                    colorHex = doc.getLong("colorHex") ?: localFolder.colorHex,
                    iconName = doc.getString("iconName") ?: localFolder.iconName,
                    updatedAt = remoteUpdatedAt,
                    syncStatus = SyncStatus.SYNCED.name
                )
                database.folderDao().updateFolder(updatedFolder)
            }
        }

        val localFolders = database.folderDao().getAllFoldersSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (f in localFolders) {
            val map = hashMapOf<String, Any?>(
                "id" to f.id,
                "name" to f.name,
                "description" to f.description,
                "colorHex" to f.colorHex,
                "iconName" to f.iconName,
                "createdAt" to f.createdAt,
                "updatedAt" to f.updatedAt
            )
            pushIfChanged(col.document(f.id), map)
        }
    }

    private suspend fun syncTextCards(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("text_cards")

        val remoteCards = fetchRemote(col)
        for (doc in remoteCards.documents) {
            val id = doc.getString("id") ?: doc.id
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val localCard = database.textCardDao().getCardById(id)
            if (localCard == null) {
                val newCard = TextCardEntity(
                    id = id,
                    title = doc.getString("title") ?: "",
                    content = doc.getString("content") ?: "",
                    folderId = doc.getString("folderId"),
                    isFavorite = doc.getBoolean("isFavorite") ?: false,
                    isPasswordProtected = doc.getBoolean("isPasswordProtected") ?: false,
                    passwordHash = doc.getString("passwordHash"),
                    tags = doc.getString("tags") ?: "",
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = remoteUpdatedAt
                )
                database.textCardDao().insertCard(newCard)
            } else if (remoteUpdatedAt > localCard.updatedAt) {
                val updatedCard = localCard.copy(
                    title = doc.getString("title") ?: localCard.title,
                    content = doc.getString("content") ?: localCard.content,
                    folderId = doc.getString("folderId"),
                    isFavorite = doc.getBoolean("isFavorite") ?: localCard.isFavorite,
                    isPasswordProtected = doc.getBoolean("isPasswordProtected") ?: localCard.isPasswordProtected,
                    passwordHash = doc.getString("passwordHash"),
                    tags = doc.getString("tags") ?: localCard.tags,
                    updatedAt = remoteUpdatedAt
                )
                database.textCardDao().updateCard(updatedCard)
            }
        }

        val localCards = database.textCardDao().getAllCardsSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (c in localCards) {
            val map = hashMapOf<String, Any?>(
                "id" to c.id,
                "title" to c.title,
                "content" to c.content,
                "folderId" to c.folderId,
                "isFavorite" to c.isFavorite,
                "isPasswordProtected" to c.isPasswordProtected,
                "passwordHash" to c.passwordHash,
                "tags" to c.tags,
                "createdAt" to c.createdAt,
                "updatedAt" to c.updatedAt
            )
            pushIfChanged(col.document(c.id), map)
        }
    }

    private suspend fun syncChecklists(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("checklists")
        val dao = database.checklistDao()

        val remote = fetchRemote(col)
        for (doc in remote.documents) {
            val id = doc.getString("id") ?: doc.id
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val existing = dao.getChecklistById(id)
            if (existing == null) {
                dao.insertChecklist(
                    ChecklistEntity(
                        id = id,
                        title = doc.getString("title") ?: "",
                        folderId = doc.getString("folderId"),
                        isFavorite = doc.getBoolean("isFavorite") ?: false,
                        itemsJson = doc.getString("itemsJson") ?: "[]",
                        ratingMode = doc.getString("ratingMode") ?: "SCORE",
                        ratingLabelsJson = doc.getString("ratingLabelsJson") ?: "[]",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                        updatedAt = remoteUpdatedAt
                    )
                )
            } else if (remoteUpdatedAt > existing.updatedAt) {
                dao.updateChecklist(
                    existing.copy(
                        title = doc.getString("title") ?: existing.title,
                        folderId = doc.getString("folderId"),
                        isFavorite = doc.getBoolean("isFavorite") ?: existing.isFavorite,
                        itemsJson = doc.getString("itemsJson") ?: existing.itemsJson,
                        ratingMode = doc.getString("ratingMode") ?: existing.ratingMode,
                        ratingLabelsJson = doc.getString("ratingLabelsJson") ?: existing.ratingLabelsJson,
                        updatedAt = remoteUpdatedAt
                    )
                )
            }
        }

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        val local = dao.getAllChecklistsSync()
        for (c in local) {
            val map = hashMapOf<String, Any?>(
                "id" to c.id,
                "title" to c.title,
                "folderId" to c.folderId,
                "isFavorite" to c.isFavorite,
                "itemsJson" to c.itemsJson,
                "ratingMode" to c.ratingMode,
                "ratingLabelsJson" to c.ratingLabelsJson,
                "createdAt" to c.createdAt,
                "updatedAt" to c.updatedAt
            )
            pushIfChanged(col.document(c.id), map)
        }
    }

    private suspend fun syncSurveys(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("surveys")

        val remoteSurveys = fetchRemote(col)
        for (doc in remoteSurveys.documents) {
            val id = doc.getString("id") ?: doc.id
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val localSurvey = database.surveyDao().getSurveyById(id)
            if (localSurvey == null) {
                val newSurvey = SurveyEntity(
                    id = id,
                    name = doc.getString("name") ?: "",
                    description = doc.getString("description") ?: "",
                    frequency = doc.getString("frequency") ?: "DAILY",
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = remoteUpdatedAt
                )
                database.surveyDao().insertSurvey(newSurvey)
            }
        }

        val localSurveys = database.surveyDao().getAllSurveysSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (s in localSurveys) {
            val map = hashMapOf<String, Any?>(
                "id" to s.id,
                "name" to s.name,
                "description" to s.description,
                "frequency" to s.frequency,
                "createdAt" to s.createdAt,
                "updatedAt" to s.updatedAt
            )
            pushIfChanged(col.document(s.id), map)
        }
    }

    private suspend fun syncSurveyQuestions(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("survey_questions")

        val remoteQuestions = fetchRemote(col)
        val questionsToInsert = mutableListOf<SurveyQuestionEntity>()
        for (doc in remoteQuestions.documents) {
            val id = doc.getString("id") ?: doc.id
            val surveyId = doc.getString("surveyId") ?: continue
            val questionOrder = doc.getLong("questionOrder")?.toInt() ?: 0
            val questionText = doc.getString("questionText") ?: ""
            questionsToInsert.add(
                SurveyQuestionEntity(
                    id = id,
                    surveyId = surveyId,
                    questionOrder = questionOrder,
                    questionText = questionText
                )
            )
        }
        if (questionsToInsert.isNotEmpty()) {
            database.surveyDao().insertQuestions(questionsToInsert)
        }

        val localQuestions = database.surveyDao().getAllQuestionsSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (q in localQuestions) {
            val map = hashMapOf(
                "id" to q.id,
                "surveyId" to q.surveyId,
                "questionOrder" to q.questionOrder,
                "questionText" to q.questionText
            )
            pushIfChanged(col.document(q.id), map)
        }
    }

    private suspend fun syncSurveyResponses(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("survey_responses")

        val remoteResponses = fetchRemote(col)
        for (doc in remoteResponses.documents) {
            val id = doc.getString("id") ?: doc.id
            val surveyId = doc.getString("surveyId") ?: continue
            val occurrenceNumber = doc.getLong("occurrenceNumber")?.toInt() ?: 1
            val occurrenceDate = doc.getLong("occurrenceDate") ?: System.currentTimeMillis()
            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
            val updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()

            val localResponse = database.surveyDao().getResponseById(id)
            if (localResponse == null) {
                database.surveyDao().insertResponse(
                    SurveyResponseEntity(
                        id = id,
                        surveyId = surveyId,
                        occurrenceNumber = occurrenceNumber,
                        occurrenceDate = occurrenceDate,
                        createdAt = createdAt,
                        updatedAt = updatedAt
                    )
                )
            } else if (updatedAt > localResponse.updatedAt) {
                database.surveyDao().updateResponse(
                    localResponse.copy(
                        occurrenceDate = occurrenceDate,
                        updatedAt = updatedAt
                    )
                )
            }
        }

        val localResponses = database.surveyDao().getAllResponsesSync()

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (r in localResponses) {
            val map = hashMapOf(
                "id" to r.id,
                "surveyId" to r.surveyId,
                "occurrenceNumber" to r.occurrenceNumber,
                "occurrenceDate" to r.occurrenceDate,
                "createdAt" to r.createdAt,
                "updatedAt" to r.updatedAt
            )
            pushIfChanged(col.document(r.id), map)
        }
    }

    private suspend fun syncSurveyAnswers(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("survey_answers")
        val localAnswers = database.surveyDao().getAllAnswersSync()

        val remoteAnswers = fetchRemote(col)
        val answersToInsert = mutableListOf<SurveyAnswerEntity>()
        // (responseId|questionId) -> id of the answer we already keep
        val owners = HashMap<String, String>()
        localAnswers.forEach { owners["${it.responseId}|${it.questionId}"] = it.id }
        for (doc in remoteAnswers.documents) {
            val id = doc.getString("id") ?: doc.id
            val responseId = doc.getString("responseId") ?: continue
            val questionId = doc.getString("questionId") ?: continue
            val answerText = doc.getString("answerText") ?: ""
            // Skip answers whose response no longer exists (deleted) - don't resurrect them
            if (database.surveyDao().getResponseById(responseId) == null) {
                database.syncTombstoneDao().insertTombstone(
                    com.example.data.local.SyncTombstoneEntity(entityType = "SURVEY_ANSWER", entityId = id)
                )
                continue
            }
            // Old duplicate answers for the same question: keep one, delete the stale cloud copy
            val key = "$responseId|$questionId"
            val owner = owners[key]
            if (owner != null && owner != id) {
                database.syncTombstoneDao().insertTombstone(
                    com.example.data.local.SyncTombstoneEntity(entityType = "SURVEY_ANSWER", entityId = id)
                )
                continue
            }
            owners[key] = id
            answersToInsert.add(
                SurveyAnswerEntity(
                    id = id,
                    responseId = responseId,
                    questionId = questionId,
                    answerText = answerText
                )
            )
        }
        if (answersToInsert.isNotEmpty()) {
            database.surveyDao().insertAnswers(answersToInsert)
        }


        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (a in localAnswers) {
            val map = hashMapOf(
                "id" to a.id,
                "responseId" to a.responseId,
                "questionId" to a.questionId,
                "answerText" to a.answerText
            )
            pushIfChanged(col.document(a.id), map)
        }
    }


    // ------------------------------------------------------------------ Goals

    private suspend fun syncGoalPlans(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("goal_plans")
        val dao = database.goalDao()

        val pulledAt = System.currentTimeMillis()
        // Pull first, then push: a newer cloud copy must never be overwritten by an older local one.
        val remote = fetchRemoteFromServer(col)
        val remoteIds = HashSet<String>()
        for (doc in remote ?: emptyList()) {
            val id = doc.getString("id") ?: doc.id
            remoteIds.add(id)
            val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
            val local = dao.getPlanById(id)
            if (local == null || remoteUpdatedAt > local.updatedAt) {
                dao.insertPlan(
                    GoalPlanEntity(
                        id = id,
                        title = doc.getString("title") ?: local?.title ?: "",
                        totalWeeks = (doc.getLong("totalWeeks")?.toInt() ?: local?.totalWeeks ?: 1).coerceIn(1, 52),
                        startDate = doc.getLong("startDate") ?: local?.startDate ?: System.currentTimeMillis(),
                        createdAt = doc.getLong("createdAt") ?: local?.createdAt ?: System.currentTimeMillis(),
                        updatedAt = remoteUpdatedAt
                    )
                )
            }
        }

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (p in dao.getAllPlansSync()) {
            pushIfChanged(
                col.document(p.id),
                hashMapOf<String, Any?>(
                    "id" to p.id,
                    "title" to p.title,
                    "totalWeeks" to p.totalWeeks,
                    "startDate" to p.startDate,
                    "createdAt" to p.createdAt,
                    "updatedAt" to p.updatedAt
                )
            )
        }

        // Plans deleted on another device: remove them here too (with their tasks and checks).
        // Only plans that already existed when the snapshot was taken can be missing from it, so a
        // plan created during this sync is never deleted by mistake.
        for (local in dao.getAllPlansSync()) {
            if (local.id !in remoteIds && remote != null && local.createdAt < pulledAt) {
                dao.deleteChecksForPlan(local.id)
                dao.deleteTasksForPlan(local.id)
                dao.deletePlan(local.id)
            }
        }
    }

    private suspend fun syncGoalTasks(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("goal_tasks")
        val dao = database.goalDao()

        val pulledAt = System.currentTimeMillis()
        // Pull first, then push: a newer cloud copy must never be overwritten by an older local one.
        val remote = fetchRemoteFromServer(col)
        val remoteIds = HashSet<String>()
        for (doc in remote ?: emptyList()) {
            val id = doc.getString("id") ?: doc.id
            val planId = doc.getString("planId") ?: continue
            // Orphan (its plan no longer exists): don't resurrect it, clean it from the cloud
            if (dao.getPlanById(planId) == null) {
                database.syncTombstoneDao().insertTombstone(
                    com.example.data.local.SyncTombstoneEntity(entityType = "GOAL_TASK", entityId = id)
                )
                continue
            }
            remoteIds.add(id)
            if (dao.getTaskById(id) == null) {
                dao.insertTasks(
                    listOf(
                        GoalTaskEntity(
                            id = id,
                            planId = planId,
                            weekNumber = doc.getLong("weekNumber")?.toInt() ?: 1,
                            title = doc.getString("title") ?: "",
                            days = doc.getString("days") ?: "",
                            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                        )
                    )
                )
            }
        }

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (t in dao.getAllTasksSync()) {
            pushIfChanged(
                col.document(t.id),
                hashMapOf<String, Any?>(
                    "id" to t.id,
                    "planId" to t.planId,
                    "weekNumber" to t.weekNumber,
                    "title" to t.title,
                    "days" to t.days,
                    "createdAt" to t.createdAt
                )
            )
        }

        // Tasks deleted on another device: only rows from before the snapshot can be missing from it.
        for (local in dao.getAllTasksSync()) {
            if (local.id !in remoteIds && remote != null && local.createdAt < pulledAt) {
                dao.deleteChecksForTask(local.id)
                dao.deleteTask(local.id)
            }
        }
    }

    private suspend fun syncGoalChecks(userDoc: com.google.firebase.firestore.DocumentReference) {
        val col = userDoc.collection("goal_checks")
        val dao = database.goalDao()

        val pulledAt = System.currentTimeMillis()
        val remote = fetchRemoteFromServer(col)
        val remoteKeys = HashSet<String>()
        val toInsert = mutableListOf<GoalCheckEntity>()
        for (doc in remote ?: emptyList()) {
            val taskId = doc.getString("taskId") ?: continue
            val dayOffset = doc.getLong("dayOffset")?.toInt() ?: continue
            // Orphan (its task no longer exists): don't resurrect it, clean it from the cloud
            if (dao.getTaskById(taskId) == null) {
                database.syncTombstoneDao().insertTombstone(
                    com.example.data.local.SyncTombstoneEntity(
                        entityType = "GOAL_CHECK", entityId = taskId, extraId = dayOffset.toString()
                    )
                )
                continue
            }
            remoteKeys.add("$taskId|$dayOffset")
            if (!dao.isChecked(taskId, dayOffset)) {
                toInsert.add(GoalCheckEntity(taskId, dayOffset, doc.getLong("completedAt") ?: System.currentTimeMillis()))
            }
        }
        if (toInsert.isNotEmpty()) dao.insertChecks(toInsert)

        // Push after the merge, so an older local copy never overwrites a newer cloud one.
        for (c in dao.getAllChecksSync()) {
            pushIfChanged(
                col.document("${c.taskId}__${c.dayOffset}"),
                hashMapOf<String, Any?>(
                    "taskId" to c.taskId,
                    "dayOffset" to c.dayOffset,
                    "completedAt" to c.completedAt
                )
            )
        }

        // Checks that were un-ticked on another device (again, only rows older than the snapshot).
        for (local in dao.getAllChecksSync()) {
            if ("${local.taskId}|${local.dayOffset}" !in remoteKeys && remote != null && local.completedAt < pulledAt) {
                dao.deleteCheck(local.taskId, local.dayOffset)
            }
        }
    }

    companion object {
        /** Full pull from the cloud at most this often (unless the user taps Sync manually). */
        private const val PULL_INTERVAL_MS = 60 * 60 * 1000L
    }
}
