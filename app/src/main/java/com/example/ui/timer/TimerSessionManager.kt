package com.example.ui.timer

import android.content.Context
import com.example.data.local.TimerSessionDao
import com.example.data.local.TimerSessionEntity
import com.example.service.TimerForegroundService
import com.example.ui.celebration.CelebrationCenter
import com.example.ui.celebration.CelebrationKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * The one place the running focus session lives.
 *
 * The screen, the foreground service and the notification all go through this object, and every
 * change is written to storage before it is announced, so a session keeps counting while the user
 * is on another tab, with the app in the background, or after the process was killed.
 */
class TimerSessionManager(
    context: Context,
    private val dao: TimerSessionDao,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val tracker = FocusSessionTracker(PrefsFocusSessionStore(appContext))

    private val _state = MutableStateFlow(tracker.session)

    /** The running or paused session, or null when the timer is idle. */
    val state: StateFlow<FocusSession?> = _state.asStateFlow()

    fun start(typeName: String, goalMinutes: Int) {
        tracker.start(typeName, goalMinutes)
        publish(showNotification = true)
    }

    fun pause() {
        tracker.pause()
        publish(showNotification = true)
    }

    fun resume() {
        tracker.resume()
        publish(showNotification = true)
    }

    /** Pause from the screen; the service keeps the notification in step. */
    fun togglePause() {
        tracker.toggle()
        publish(showNotification = true)
    }

    /** Pause or resume from the notification, which redraws itself. */
    fun togglePauseFromNotification() {
        tracker.toggle()
        _state.value = tracker.session
    }

    /** Ends the session from the screen: saves it and takes the notification away. */
    fun finish(): Boolean {
        val saved = endSession()
        TimerForegroundService.stop(appContext)
        return saved
    }

    /** Ends the session from the notification, which is already shutting itself down. */
    fun finishFromNotification(): Boolean = endSession()

    /** Time rested so far, including a pause that is still open. */
    fun restMs(): Long = tracker.restMs()

    /** After the app comes back to the foreground: show the notification again if a session survived. */
    fun restore() {
        if (tracker.session != null) TimerForegroundService.update(appContext)
    }

    private fun endSession(): Boolean {
        val finished = tracker.finish()
        _state.value = tracker.session
        if (finished == null) return false
        scope.launch { save(finished) }
        return true
    }

    private fun publish(showNotification: Boolean) {
        _state.value = tracker.session
        if (showNotification) TimerForegroundService.update(appContext)
    }

    private suspend fun save(finished: FinishedSession) {
        try {
            val previousTotalMin = dao.getAllSessions().first().sumOf { it.durationMs } / 60_000L
            dao.insertSession(
                TimerSessionEntity(
                    id = UUID.randomUUID().toString(),
                    type = finished.typeName,
                    goalMinutes = finished.goalMinutes,
                    durationMs = finished.durationMs,
                    startedAt = finished.startedAt,
                    endedAt = System.currentTimeMillis(),
                    restMs = finished.restMs,
                    pauseCount = finished.pauseCount
                )
            )
            celebrate(previousTotalMin, finished.durationMs)
        } catch (_: Exception) {
            // Losing the celebration must never lose the saved session.
        }
    }

    // Surprise encouragement: crossing an all-time focus total outranks the
    // single-session pat on the back.
    private fun celebrate(previousTotalMin: Long, durationMs: Long) {
        val newTotalMin = previousTotalMin + durationMs / 60_000L
        val crossed = TOTAL_MINUTE_MILESTONES.firstOrNull { it in (previousTotalMin + 1)..newTotalMin }
        if (crossed != null) {
            CelebrationCenter.celebrate(CelebrationKind.TIMER_TOTAL_MILESTONE, crossed.toInt())
        } else {
            CelebrationCenter.celebrate(CelebrationKind.TIMER_SESSION, (durationMs / 60_000L).toInt())
        }
    }

    private companion object {
        val TOTAL_MINUTE_MILESTONES = listOf(60L, 100L, 300L, 600L, 1500L, 3000L, 6000L)
    }
}
