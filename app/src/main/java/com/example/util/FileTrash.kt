package com.example.util

import android.os.Environment
import com.example.data.local.TrashDao
import com.example.data.local.TrashItemEntity
import java.io.File
import java.util.UUID

/**
 * Local trash for the Files page.
 *
 * Deleting a file moves it into a hidden folder on the same storage volume, so the move is a
 * rename (instant, no copying) and the bytes are never touched until the user empties the
 * trash. The matching row in the local `trash_items` table is what the Trash screen lists.
 * Nothing here talks to the network: the trash stays on this phone and is never synced.
 */
object FileTrash {

    /** Hidden folder at the root of shared storage; the listings skip dot-folders. */
    const val TRASH_DIR_NAME = ".life_manager_trash"

    fun trashDir(): File = File(Environment.getExternalStorageDirectory(), TRASH_DIR_NAME)

    /** A name that does not collide with anything already in the trash folder. */
    fun uniqueTrashName(dir: File, name: String, deletedAt: Long): String {
        val candidate = "${deletedAt}_$name"
        if (!File(dir, candidate).exists()) return candidate
        var counter = 1
        while (File(dir, "${deletedAt}_${counter}_$name").exists()) counter++
        return "${deletedAt}_${counter}_$name"
    }

    /** Total bytes of a file, or of everything under a folder. */
    fun sizeOf(file: File): Long =
        if (file.isDirectory) {
            (file.listFiles() ?: emptyArray()).sumOf { sizeOf(it) }
        } else {
            file.length()
        }

    /**
     * Moves [file] into the trash and records it. Returns false when the file is gone or the
     * move fails, so the caller can tell the user instead of pretending it worked.
     */
    suspend fun moveToTrash(file: File, dao: TrashDao): Boolean {
        if (!file.exists()) return false
        val dir = trashDir()
        if (!dir.exists() && !dir.mkdirs()) return false

        val deletedAt = System.currentTimeMillis()
        val target = File(dir, uniqueTrashName(dir, file.name, deletedAt))
        if (!file.renameTo(target)) return false

        dao.insert(
            TrashItemEntity(
                id = UUID.randomUUID().toString(),
                name = file.name,
                originalPath = file.absolutePath,
                trashPath = target.absolutePath,
                isDirectory = file.isDirectory,
                sizeBytes = sizeOf(target),
                deletedAt = deletedAt
            )
        )
        return true
    }

    /**
     * Puts an item back where it came from. Returns false when the file is gone or something
     * already sits at the original path.
     */
    suspend fun restore(item: TrashItemEntity, dao: TrashDao): Boolean {
        val from = File(item.trashPath)
        if (!from.exists()) {
            dao.deleteById(item.id)
            return false
        }
        val to = File(item.originalPath)
        if (to.exists()) return false
        to.parentFile?.mkdirs()
        if (!from.renameTo(to)) return false
        dao.deleteById(item.id)
        return true
    }

    /** Deletes one item for good. */
    suspend fun deleteForever(item: TrashItemEntity, dao: TrashDao) {
        File(item.trashPath).deleteRecursively()
        dao.deleteById(item.id)
    }

    /** Empties the whole trash: every file on disk and every row. */
    suspend fun empty(dao: TrashDao) {
        dao.getAll().forEach { File(it.trashPath).deleteRecursively() }
        dao.clear()
        trashDir().delete()
    }
}
