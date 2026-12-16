package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.RoomTaskRepository
import com.example.data.local.LifeManagerDatabase
import com.example.model.RecurrenceEnd
import com.example.model.RecurrenceScope
import com.example.model.RecurrenceType
import com.example.model.Task
import com.example.util.DateTimeUtils
import java.util.Calendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A repeating entry as a series of real entries: the occurrences are written down ahead of time,
 * and working on one of them never touches its siblings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecurrenceSeriesTest {

    private lateinit var db: LifeManagerDatabase
    private lateinit var repo: RoomTaskRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = LifeManagerDatabase.getInMemoryDatabase(context)
        repo = RoomTaskRepository(
            taskDao = db.taskDao(),
            syncTombstoneDao = db.syncTombstoneDao(),
            skipDao = db.recurrenceSkipDao(),
            aheadDays = 40,
            behindDays = 0
        )
    }

    @After
    fun tearDown() = db.close()

    private fun today(): Long = DateTimeUtils.getTodayStartOfDay()

    private fun addDays(from: Long, days: Int): Long = Calendar.getInstance().apply {
        timeInMillis = DateTimeUtils.getStartOfDay(from)
        add(Calendar.DAY_OF_MONTH, days)
    }.timeInMillis

    private fun dayOfMonth(timestamp: Long): Int =
        Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.DAY_OF_MONTH)

    private suspend fun dailySeries(
        time: String = "09:00",
        end: RecurrenceEnd = RecurrenceEnd.CONTINUOUS,
        count: Int? = null
    ): Task {
        val head = Task(
            id = "series",
            title = "قراءة",
            dueDate = today(),
            dueTime = time,
            durationMinutes = 45,
            recurrenceType = RecurrenceType.DAILY,
            seriesId = "series",
            recurrenceEnd = end,
            recurrenceCount = count,
            occurrenceIndex = 1
        )
        repo.addTask(head)
        repo.materializeOccurrences(0L)
        return head
    }

    private suspend fun series(): List<Task> =
        repo.getTasks().first().filter { it.seriesId == "series" }.sortedBy { it.occurrenceIndex }

    @Test
    fun `a daily entry is written on every day ahead`() = runBlocking {
        dailySeries()
        val rows = series()
        assertTrue("a week of occurrences exists", rows.size >= 7)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), rows.take(7).map { it.occurrenceIndex })
        rows.take(7).forEachIndexed { index, task ->
            assertEquals(addDays(today(), index), DateTimeUtils.getStartOfDay(task.dueDate))
            // The same wall-clock time, the same length, on every one of them.
            assertEquals("09:00", task.dueTime)
            assertEquals(45, task.durationMinutes)
            assertFalse(task.isCompleted)
            assertEquals("series", task.seriesId)
        }
    }

    @Test
    fun `completing one occurrence leaves its siblings alone`() = runBlocking {
        dailySeries()
        val third = series()[2]
        repo.toggleTaskCompletion(third.id)
        val after = series()
        assertEquals("only the one he finished is done", 1, after.count { it.isCompleted })
        // Only the one he finished: the day before and the day after are untouched.
        assertTrue(after.first { it.id == third.id }.isCompleted)
        assertFalse(after[1].isCompleted)
        assertFalse(after[3].isCompleted)
        assertEquals(third.occurrenceIndex, after[2].occurrenceIndex)
    }

    @Test
    fun `moving one occurrence moves only that one and is not written again`() = runBlocking {
        dailySeries()
        val target = series()[2]
        val movedDay = addDays(target.dueDate, 1)
        repo.updateTaskScoped(
            target.copy(dueDate = movedDay, dueTime = "16:00"),
            RecurrenceScope.THIS_ONLY
        )
        repo.materializeOccurrences(0L)

        val after = series()
        assertEquals(1, after.count { it.occurrenceIndex == target.occurrenceIndex })
        assertEquals("16:00", after.first { it.occurrenceIndex == target.occurrenceIndex }.dueTime)
        // The neighbour of the day it was taken from still holds its own place and its own hour.
        assertEquals("09:00", after.first { it.occurrenceIndex == target.occurrenceIndex - 1 }.dueTime)
        assertEquals("09:00", after.first { it.occurrenceIndex == target.occurrenceIndex + 1 }.dueTime)
    }

    @Test
    fun `a deadline given to one occurrence does not reach the others`() = runBlocking {
        dailySeries()
        val target = series()[1]
        val deadline = Calendar.getInstance().apply {
            timeInMillis = target.dueDate
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 0)
        }.timeInMillis
        repo.updateTaskScoped(target.copy(deadlineAt = deadline), RecurrenceScope.THIS_ONLY)
        val after = series()
        assertEquals(deadline, after.first { it.id == target.id }.deadlineAt)
        assertEquals(null, after[0].deadlineAt)
        assertEquals(null, after[2].deadlineAt)
    }

    @Test
    fun `deleting one occurrence keeps it gone`() = runBlocking {
        dailySeries()
        val gone = series()[2]
        repo.deleteTaskScoped(gone.id, RecurrenceScope.THIS_ONLY)
        repo.materializeOccurrences(0L)
        val after = series()
        assertTrue("the deleted occurrence stays deleted", after.none { it.id == gone.id })
        assertEquals(
            "the place it held is not filled again",
            0,
            after.count { it.occurrenceIndex == gone.occurrenceIndex }
        )
        // And the days around it are still there.
        assertEquals(1, after.count { it.occurrenceIndex == gone.occurrenceIndex - 1 })
        assertEquals(1, after.count { it.occurrenceIndex == gone.occurrenceIndex + 1 })
    }

    @Test
    fun `deleting this one and the ones after stops the series`() = runBlocking {
        dailySeries()
        val rows = series()
        val from = rows[3]
        val removed = repo.deleteTaskScoped(from.id, RecurrenceScope.THIS_AND_AFTER)
        repo.materializeOccurrences(0L)

        assertEquals("everything from that day on went", rows.size - 3, removed.size)
        val after = series()
        assertEquals(3, after.size)
        assertEquals(listOf(1, 2, 3), after.map { it.occurrenceIndex })
        assertEquals(RecurrenceEnd.ON_DATE, after.first().recurrenceEnd)
        assertEquals(
            DateTimeUtils.getStartOfDay(after.last().dueDate),
            DateTimeUtils.getStartOfDay(after.first().recurrenceUntil!!)
        )
    }

    @Test
    fun `editing this one and the ones after changes only what is still ahead`() = runBlocking {
        dailySeries()
        val rows = series()
        val target = rows[2]
        repo.updateTaskScoped(
            target.copy(title = "قراءة أطول", dueTime = "11:00", durationMinutes = 90),
            RecurrenceScope.THIS_AND_AFTER
        )
        repo.materializeOccurrences(0L)

        val after = series()
        // The two before it keep what they had.
        assertEquals("قراءة", after[0].title)
        assertEquals("09:00", after[0].dueTime)
        assertEquals("قراءة", after[1].title)
        // From the edited one on, everything follows the change, including what is generated
        // afterwards.
        after.drop(2).forEach { task ->
            assertEquals("قراءة أطول", task.title)
            assertEquals("11:00", task.dueTime)
            assertEquals(90, task.durationMinutes)
        }
    }

    @Test
    fun `a series that ends after a number of times holds exactly that many`() = runBlocking {
        dailySeries(end = RecurrenceEnd.AFTER_COUNT, count = 5)
        val rows = series()
        assertEquals(5, rows.size)
        assertEquals(listOf(1, 2, 3, 4, 5), rows.map { it.occurrenceIndex })
    }

    @Test
    fun `shortening the series drops the occurrences it no longer has`() = runBlocking {
        dailySeries(end = RecurrenceEnd.AFTER_COUNT, count = 10)
        assertEquals(10, series().size)
        val head = series().first()
        repo.updateTaskScoped(
            head.copy(recurrenceEnd = RecurrenceEnd.AFTER_COUNT, recurrenceCount = 4),
            RecurrenceScope.THIS_AND_AFTER
        )
        repo.materializeOccurrences(0L)
        assertEquals(4, series().size)
    }

    @Test
    fun `a monthly series on the 31st has nothing in a short month`() = runBlocking {
        val start = Calendar.getInstance().apply {
            timeInMillis = today()
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, 31)
        }.timeInMillis
        val head = Task(
            id = "monthly",
            title = "كشف الحساب",
            dueDate = start,
            dueTime = "10:00",
            recurrenceType = RecurrenceType.MONTHLY,
            seriesId = "monthly",
            occurrenceIndex = 1
        )
        repo.addTask(head)
        repo.materializeOccurrences(DateTimeUtils.getTodayStartOfDay() + 400L * 24 * 3_600_000L)

        val rows = repo.getTasks().first().filter { it.seriesId == "monthly" }
        assertTrue("more than one month is written", rows.size >= 3)
        rows.forEach { assertEquals(31, dayOfMonth(it.dueDate)) }
        // Two consecutive occurrences are never in the same month.
        rows.zipWithNext { a, b ->
            val monthOf = { stamp: Long ->
                Calendar.getInstance().apply { timeInMillis = stamp }.get(Calendar.MONTH)
            }
            assertNotEquals(monthOf(a.dueDate), monthOf(b.dueDate))
        }
        Unit
    }

    @Test
    fun `an entry that does not repeat is left exactly as it was`() = runBlocking {
        val single = Task(id = "one", title = "مرة واحدة", dueDate = today(), dueTime = "09:00")
        repo.addTask(single)
        repo.materializeOccurrences(0L)
        val all = repo.getTasks().first()
        assertEquals(1, all.size)
        assertEquals("one", all.single().id)
    }
}
