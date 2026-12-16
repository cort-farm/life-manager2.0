package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** The places in a repeating series he deleted on their own. */
@Dao
interface RecurrenceSkipDao {

    @Query("SELECT * FROM recurrence_skips")
    suspend fun getAllSkips(): List<RecurrenceSkipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkip(skip: RecurrenceSkipEntity)

    @Query("DELETE FROM recurrence_skips WHERE seriesId = :seriesId")
    suspend fun clearSkips(seriesId: String)
}
