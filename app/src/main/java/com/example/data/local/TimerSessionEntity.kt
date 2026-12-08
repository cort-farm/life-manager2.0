package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "timer_sessions",
    indices = [Index("startedAt")]
)
data class TimerSessionEntity(
    @PrimaryKey
    val id: String,
    /** SessionType enum name: STUDY / LEARNING / WORK. */
    val type: String,
    val goalMinutes: Int,
    /** Focus only: paused spans are excluded. */
    val durationMs: Long,
    val startedAt: Long,
    val endedAt: Long,
    /** Total time spent paused during the session. */
    val restMs: Long = 0L,
    /** How many times the session was paused. */
    val pauseCount: Int = 0
)
