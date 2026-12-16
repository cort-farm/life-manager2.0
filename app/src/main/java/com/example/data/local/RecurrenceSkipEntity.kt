package com.example.data.local

import androidx.room.Entity

/**
 * One occurrence of a repeating entry that he deleted on its own.
 *
 * Every occurrence is a real entry, so deleting one removes its row. The series would otherwise
 * fill that place in again the next time it looks ahead, so the series remembers the places he
 * cleared. A skip belongs to the series and to the occurrence's place in it.
 */
@Entity(tableName = "recurrence_skips", primaryKeys = ["seriesId", "occurrenceIndex"])
data class RecurrenceSkipEntity(
    val seriesId: String,
    val occurrenceIndex: Int
)
