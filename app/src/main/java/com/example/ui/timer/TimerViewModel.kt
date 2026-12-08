package com.example.ui.timer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppContainer
import com.example.data.local.TimerSessionDao
import com.example.data.local.TimerSessionEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The timer screen's view of the session.
 *
 * The session itself is owned by [TimerSessionManager], which persists it, so this view model
 * holds no timer state of its own: leaving the tab or rotating the phone changes nothing.
 */
class TimerViewModel(
    private val dao: TimerSessionDao = AppContainer.timerSessionDao,
    private val manager: TimerSessionManager = AppContainer.timerSessionManager
) : ViewModel() {

    /** The running or paused session, or null when the timer is idle. */
    val session: StateFlow<FocusSession?> = manager.state

    val sessions: StateFlow<List<TimerSessionEntity>> = dao.getAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun start(type: SessionType, goalMinutes: Int) {
        manager.start(type.name, goalMinutes)
    }

    fun pause() {
        manager.pause()
    }

    fun resume() {
        manager.resume()
    }

    /** Rest so far, including a pause that is still open. */
    fun restMs(): Long = manager.restMs()

    fun togglePause() {
        manager.togglePause()
    }

    fun finish() {
        manager.finish()
    }

    fun deleteSession(id: String) {
        viewModelScope.launch { dao.deleteSession(id) }
    }
}
