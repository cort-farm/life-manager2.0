package com.example.data

import android.content.Context
import androidx.room.InvalidationTracker
import com.example.auth.AuthManager
import com.example.data.local.LifeManagerDatabase
import com.example.data.local.TimerSessionDao
import com.example.sync.FirestoreSyncManager
import com.example.sync.SyncPreferences
import com.example.sync.SyncWorker
import com.example.ui.timer.TimerSessionManager
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AppContainer {
    @Volatile
    private var _database: LifeManagerDatabase? = null

    @Volatile
    private var _taskRepository: TaskRepository? = null

    @Volatile
    private var _habitRepository: HabitRepository? = null

    @Volatile
    private var _dataRepository: DataRepository? = null

    @Volatile
    private var _surveyRepository: SurveyRepository? = null

    @Volatile
    private var _goalRepository: GoalRepository? = null

    @Volatile
    private var _timerSessionDao: TimerSessionDao? = null

    @Volatile
    private var _timerSessionManager: TimerSessionManager? = null

    @Volatile
    private var _syncPreferences: SyncPreferences? = null

    @Volatile
    private var _syncManager: FirestoreSyncManager? = null

    @Volatile
    private var _authManager: AuthManager? = null

    val taskRepository: TaskRepository
        get() = _taskRepository ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val habitRepository: HabitRepository
        get() = _habitRepository ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val dataRepository: DataRepository
        get() = _dataRepository ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val surveyRepository: SurveyRepository
        get() = _surveyRepository ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val goalRepository: GoalRepository
        get() = _goalRepository ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val database: LifeManagerDatabase
        get() = _database ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val timerSessionDao: TimerSessionDao
        get() = _timerSessionDao ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val timerSessionManager: TimerSessionManager
        get() = _timerSessionManager ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val syncPreferences: SyncPreferences
        get() = _syncPreferences ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val syncManager: FirestoreSyncManager
        get() = _syncManager ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    val authManager: AuthManager
        get() = _authManager ?: throw IllegalStateException("AppContainer is not initialized yet. Call AppContainer.initialize(context)")

    fun initialize(context: Context, databaseOverride: LifeManagerDatabase? = null) {
        if (_database == null) {
            synchronized(this) {
                if (_database == null) {
                    val db = databaseOverride ?: LifeManagerDatabase.getDatabase(context.applicationContext)
                    _database = db
                    val tombstoneDao = db.syncTombstoneDao()
                    _taskRepository = RoomTaskRepository(db.taskDao(), tombstoneDao, db.recurrenceSkipDao())
                    _habitRepository = RoomHabitRepository(db.habitDao(), context.applicationContext, tombstoneDao)
                    _dataRepository = RoomDataRepository(db.folderDao(), db.textCardDao(), tombstoneDao, db.checklistDao())
                    _surveyRepository = RoomSurveyRepository(db.surveyDao(), tombstoneDao)
                    _goalRepository = RoomGoalRepository(db.goalDao(), tombstoneDao)

                    _timerSessionDao = db.timerSessionDao()
                    // One owner for the running focus session, shared by the screen and the service.
                    _timerSessionManager = TimerSessionManager(
                        context.applicationContext,
                        _timerSessionDao!!,
                        CoroutineScope(SupervisorJob() + Dispatchers.IO)
                    )

                    val prefs = SyncPreferences(context.applicationContext)
                    _syncPreferences = prefs
                    _syncManager = FirestoreSyncManager(context.applicationContext, db, prefs)
                    _authManager = AuthManager(context.applicationContext)

                    // Auto-sync: any local write (tasks, habits, notes, surveys, deletions)
                    // schedules a debounced background sync.
                    val appContext = context.applicationContext
                    db.invalidationTracker.addObserver(
                        object : InvalidationTracker.Observer(
                            arrayOf(
                                "tasks", "habits", "habit_completions", "habit_missed_resolutions",
                                "folders", "text_cards", "checklists", "surveys", "survey_questions",
                                "survey_responses", "survey_answers", "sync_tombstones",
                                "goal_plans", "goal_tasks", "goal_checks"
                            )
                        ) {
                            override fun onInvalidated(tables: Set<String>) {
                                // A task may have gained, changed or lost its due time.
                                if (tables.contains("tasks")) {
                                    CoroutineScope(Dispatchers.IO).launch {
                                        com.example.notification.TaskNotificationScheduler
                                            .rescheduleAll(appContext)
                                    }
                                }
                                val auth = _authManager ?: return
                                val sync = _syncManager ?: return
                                if (!auth.isUserSignedIn) return
                                // Ignore the writes the sync itself makes while pulling data
                                if (sync.isSyncing) return
                                if (System.currentTimeMillis() - sync.lastFinishedAt < 2_000L) return
                                SyncWorker.triggerDebouncedSync(appContext)
                            }
                        }
                    )

                    // If user is already signed in at startup, schedule periodic background sync
                    if (_authManager?.isUserSignedIn == true) {
                        SyncWorker.schedulePeriodicSync(context.applicationContext)
                        // Trigger startup background sync without waiting
                        try {
                            SyncWorker.triggerImmediateSync(context.applicationContext)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    /** Sync now when the app comes to the foreground (pulls changes made on other devices). */
    fun requestSyncOnForeground(context: Context) {
        val auth = _authManager ?: return
        val sync = _syncManager ?: return
        if (!auth.isUserSignedIn || sync.isSyncing) return
        if (System.currentTimeMillis() - sync.lastFinishedAt < 30_000L) return
        SyncWorker.triggerImmediateSync(context.applicationContext)
    }
}
