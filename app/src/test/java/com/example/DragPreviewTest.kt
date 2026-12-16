package com.example

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.model.Task
import com.example.ui.calendar.TimeGrid
import com.example.ui.calendar.TimeGridDrag
import com.example.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The drag's one value: the place it would land, worked out once from the finger and snapped
 * once, so the block he sees, the time he reads and the time it lands on are the same number.
 */
class DragPreviewTest {

    private val today = DateTimeUtils.getTodayStartOfDay()

    private fun drag(): TimeGridDrag = TimeGridDrag(
        dayStarts = listOf(today, today + 86_400_000L),
        density = Density(1f),
        hourHeight = TimeGrid.HOUR_HEIGHT,
        columnWidth = 120.dp,
        rtl = false
    )

    private fun task() = Task(
        id = "t",
        title = "اجتماع",
        dueDate = today,
        dueTime = "09:30",
        durationMinutes = 60
    )

    /** One hour is 54dp, so a pixel is a minute and a bit; the finger moves in small steps. */
    private val pxPerHour = with(Density(1f)) { TimeGrid.HOUR_HEIGHT.toPx() }

    @Test
    fun `the announced time never goes backwards as the finger moves one way`() {
        val drag = drag()
        drag.lift(task(), fromMinutes = 9 * 60 + 30, fromDayIndex = 0)
        val seen = mutableListOf<Int>()
        repeat(40) {
            drag.moveBy(0f, pxPerHour / 20f)
            seen.add(drag.preview!!.minutes)
        }
        seen.zipWithNext { before, after ->
            assertTrue("the time went from $before back to $after", after >= before)
        }
        assertTrue("it never moved", seen.last() > seen.first())
    }

    @Test
    fun `the time it lands on is the time it was last showing`() {
        val drag = drag()
        drag.lift(task(), fromMinutes = 9 * 60 + 30, fromDayIndex = 0)
        repeat(13) { drag.moveBy(0f, pxPerHour / 7f) }
        val shown = drag.preview
        assertNotNull(shown)
        val landed = drag.release()
        assertNotNull(landed)
        assertEquals("the drop left the time he was reading", shown!!.minutes, landed!!.minutes)
        assertEquals(shown.task.dueTime, landed.task.dueTime)
    }

    @Test
    fun `a drag that ends where it started changes nothing`() {
        val drag = drag()
        drag.lift(task(), fromMinutes = 9 * 60 + 30, fromDayIndex = 0)
        repeat(9) {
            drag.moveBy(0f, pxPerHour / 12f)
            drag.moveBy(0f, -pxPerHour / 12f)
        }
        assertEquals(9 * 60 + 30, drag.preview!!.minutes)
        assertEquals(null, drag.release())
    }

    @Test
    fun `every announced time is on a quarter hour`() {
        val drag = drag()
        drag.lift(task(), fromMinutes = 9 * 60 + 30, fromDayIndex = 0)
        repeat(30) {
            drag.moveBy(0f, pxPerHour / 17f)
            assertEquals(0, drag.preview!!.minutes % 15)
        }
    }

    @Test
    fun `pulling an edge also keeps one value`() {
        val drag = drag()
        drag.beginResize(task(), fromMinutes = 9 * 60 + 30, fromDuration = 60, edge = com.example.ui.calendar.ResizeEdge.BOTTOM)
        val seen = mutableListOf<Int>()
        repeat(20) {
            drag.resizeBy(pxPerHour / 10f)
            seen.add(drag.resizePreview!!.task.durationMinutes)
        }
        seen.zipWithNext { before, after ->
            assertTrue("the length went from $before back to $after", after >= before)
        }
        val shown = drag.resizePreview!!.task.durationMinutes
        assertEquals(shown, drag.finishResize()!!.task.durationMinutes)
    }
}
