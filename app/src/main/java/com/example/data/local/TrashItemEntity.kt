package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A file or folder deleted from the Files page.
 *
 * This table is local only: it is never pushed to Firestore and never produces a sync
 * tombstone, so one phone's trash never shows up on another device.
 */
@Entity(tableName = "trash_items")
data class TrashItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val originalPath: String,
    val trashPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val deletedAt: Long
)

@Dao
interface TrashDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: TrashItemEntity)

    @Query("SELECT * FROM trash_items ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<TrashItemEntity>>

    @Query("SELECT * FROM trash_items ORDER BY deletedAt DESC")
    suspend fun getAll(): List<TrashItemEntity>

    @Query("SELECT * FROM trash_items WHERE id = :id")
    suspend fun getById(id: String): TrashItemEntity?

    @Query("DELETE FROM trash_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM trash_items")
    suspend fun clear()
}
