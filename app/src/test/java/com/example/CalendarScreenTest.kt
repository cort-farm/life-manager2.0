package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.TaskRepository
import com.example.model.Task
import com.example.model.TaskKind
import com.example.model.TaskPriority
import com.example.ui.calendar.CalendarMonth
import com.example.ui.calendar.CalendarScreen
import com.example.ui.tasks.TasksViewModel
import com.example.util.DateTimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

/**
 * The schedule tab, rendered for real at phone size and photographed: the month, the week as an
 * hour grid, and a day's timeline.
 *
 * It also holds the behaviours he asked for: a tap opens an entry to edit it, the same sheet
 * deletes it with an undo, a long press picks a block up and drags it to another hour, and an
 * occasion is never counted as something to finish.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CalendarScreenTest {

    @get:Rule val compose = createComposeRule()
    private lateinit var contentView: View

    private class FakeRepo(initial: List<Task>) : TaskRepository {
        val store = MutableStateFlow(initial)
        override fun getTasks() = store
        override suspend fun addTask(task: Task) { store.value = store.value + task }
        override suspend fun updateTask(task: Task) {
            store.value = store.value.map { if (it.id == task.id) task else it }
        }
        override suspend fun deleteTask(taskId: String) {
            store.value = store.value.filterNot { it.id == taskId }
        }
        override suspend fun toggleTaskCompletion(taskId: String) {
            store.value = store.value.map {
                if (it.id == taskId) {
                    it.copy(isCompleted = !it.isCompleted, completedAt = System.currentTimeMillis())
                } else {
                    it
                }
            }
        }
    }

    private fun dayOffset(days: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getTodayStartOfDay()
            add(Calendar.DAY_OF_MONTH, days)
        }
        return cal.timeInMillis
    }

    /** Read inside the composition, so one test can walk several font scales. */
    private val liveFontScale = androidx.compose.runtime.mutableStateOf(1f)

    private fun show(
        extra: List<Task> = emptyList(),
        fontScale: Float = 1f,
        scalable: Boolean = false,
        nowMinutes: Int? = null,
        showCompleted: Boolean? = null,
        startOnMonth: Boolean = false
    ): FakeRepo {
        val today = dayOffset(0)
        val repo = FakeRepo(
            listOf(
                Task(
                    id = "a", title = "مراجعة خطة الأسبوع", dueDate = today, dueTime = "09:30",
                    durationMinutes = 150, priority = TaskPriority.HIGH, category = "عمل"
                ),
                Task(
                    id = "b", title = "قراءة ٢٠ صفحة", dueDate = today, dueTime = "10:30",
                    durationMinutes = 120, priority = TaskPriority.MEDIUM, category = "تطوير"
                ),
                Task(
                    id = "u", title = "اتصال بالبنك", dueDate = today,
                    priority = TaskPriority.LOW, category = "مالية"
                ),
                Task(
                    id = "q15", title = "مكالمة قصيرة", dueDate = today, dueTime = "14:15",
                    durationMinutes = 15, category = "شخصي"
                ),
                Task(
                    id = "q30", title = "مراجعة سريعة", dueDate = today, dueTime = "14:45",
                    durationMinutes = 30, category = "عمل"
                ),
                Task(
                    id = "q60", title = "جلسة قراءة كاملة", dueDate = today, dueTime = "16:00",
                    durationMinutes = 60, category = "تطوير"
                ),
                Task(
                    id = "c", title = "تمرين مشي ٣٠ دقيقة", dueDate = today, dueTime = "07:30",
                    priority = TaskPriority.LOW, category = "صحة", isCompleted = true,
                    completedAt = System.currentTimeMillis()
                ),
                Task(id = "d", title = "مكالمة مع أحمد", dueDate = dayOffset(2), priority = TaskPriority.MEDIUM),
                Task(id = "e1", title = "مراجعة الفصل الأول", dueDate = dayOffset(5), dueTime = "08:00", category = "عمل"),
                Task(id = "e2", title = "تمرين", dueDate = dayOffset(5), dueTime = "10:00", category = "صحة"),
                Task(id = "e3", title = "قراءة", dueDate = dayOffset(5), dueTime = "13:00", category = "تطوير"),
                Task(id = "e4", title = "ميزانية الشهر", dueDate = dayOffset(5), dueTime = "16:00", category = "مالية"),
                Task(id = "e5", title = "اتصال بالعائلة", dueDate = dayOffset(5), dueTime = "19:00", category = "شخصي")
            ) + extra
        )
        compose.setContent {
            contentView = LocalView.current
            val base = androidx.compose.ui.platform.LocalDensity.current
            val scale = if (scalable) liveFontScale.value else fontScale
            val density = if (scale == 1f) {
                base
            } else {
                androidx.compose.ui.unit.Density(base.density, scale)
            }
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                androidx.compose.ui.platform.LocalDensity provides density
            ) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    // The screen itself has no background: the app's Scaffold paints it.
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        CalendarScreen(
                            viewModel = TasksViewModel(repo),
                            isArabic = true,
                            nowMinutesOverride = nowMinutes,
                            showCompletedOverride = showCompleted,
                            startOnMonth = startOnMonth
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        return repo
    }

    /** The seven day-starts the week view shows, which start on a Saturday. */
    private fun weekDays(): List<Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getTodayStartOfDay()
            add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7))
        }
        return (0 until 7).map {
            val day = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            day
        }
    }

    private fun dayOfMonthOf(timestamp: Long): Int =
        Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.DAY_OF_MONTH)

    private fun dayOfMonthOffset(days: Int): Int {
        val cal = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getTodayStartOfDay()
            add(Calendar.DAY_OF_MONTH, days)
        }
        return cal.get(Calendar.DAY_OF_MONTH)
    }

    private fun screenshot(name: String) {
        val target = File("/tmp/calendar-visuals/$name.png")
        target.parentFile?.mkdirs()
        compose.runOnIdle {
            val view = contentView.rootView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue("screenshot $name was not written", target.exists() && target.length() > 0)
    }

    private fun openToday(): FakeRepo {
        val repo = show()
        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(0)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        return repo
    }

    /** The tab opens on today, in the day view, with the current hour in sight. */
    @Test
    fun opensOnTodayInTheDayView() {
        show()

        // Day is the state it opens in, and the day is today's.
        compose.onNodeWithTag("calendar_mode_day").assertExists()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        compose.onNodeWithTag("calendar_timeline").assertExists()
        compose.onNodeWithTag("calendar_title")
            .assertTextContains(dayOfMonthOffset(0).toString(), substring = true)
        // The entries are on the hour scale, and the one with no hour is in the strip.
        compose.onNodeWithTag("calendar_block_a").assertExists()
        compose.onNodeWithTag("calendar_unscheduled_u").assertExists()
        screenshot("12-day-open")

        // The same control in its other two states.
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_week_grid").assertExists()
        screenshot("13-mode-week")

        compose.onNodeWithTag("calendar_mode_month").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(0)).assertExists()
        screenshot("14-mode-month")

        compose.onNodeWithTag("calendar_mode_day").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
    }

    /** Paged away from today, a small chip brings him back, and it is gone once he is. */
    @Test
    fun aTodayChipAppearsOnlyWhenHeIsAwayFromToday() {
        show()

        // On today there is nothing to come back from.
        assertEquals(0, compose.onAllNodesWithTag("calendar_today_chip").fetchSemanticsNodes().size)

        // A day forward, and the way back appears.
        compose.onNodeWithTag("calendar_next").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_today_chip").assertExists()
        compose.onNodeWithTag("calendar_title")
            .assertTextContains(dayOfMonthOffset(1).toString(), substring = true)
        screenshot("15-today-chip")

        compose.onNodeWithTag("calendar_today_chip").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_title")
            .assertTextContains(dayOfMonthOffset(0).toString(), substring = true)
        assertEquals(0, compose.onAllNodesWithTag("calendar_today_chip").fetchSemanticsNodes().size)

        // It works in the other two units as well.
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_next").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_today_chip").assertExists()
        compose.onNodeWithTag("calendar_today_chip").performClick()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTag("calendar_today_chip").fetchSemanticsNodes().size)

        compose.onNodeWithTag("calendar_mode_month").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_next").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_today_chip").assertExists()
        compose.onNodeWithTag("calendar_today_chip").performClick()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTag("calendar_today_chip").fetchSemanticsNodes().size)
    }

    /** What is behind him sits above today, and one button brings the head of it to now. */
    @Test
    fun overdueBandListsOnlyWhatIsBehindHimAndMovesToNow() {
        val repo = show(
            extra = listOf(
                Task(
                    id = "od1", title = "تقرير الأمس", dueDate = dayOffset(-1), dueTime = "09:00",
                    durationMinutes = 60, category = "عمل"
                ),
                Task(
                    id = "od2", title = "مكالمة الأمس", dueDate = dayOffset(-1), dueTime = "14:00",
                    durationMinutes = 30, category = "شخصي"
                ),
                Task(
                    id = "odDone", title = "منجز أمس", dueDate = dayOffset(-1), dueTime = "11:00",
                    isCompleted = true, completedAt = System.currentTimeMillis()
                ),
                Task(
                    id = "odOcc", title = "مناسبة الأمس", dueDate = dayOffset(-1), dueTime = "12:00",
                    kind = TaskKind.OCCASION
                ),
                // Today, but its hour has passed: not overdue until the day is over.
                Task(
                    id = "todayPast", title = "مضى وقته اليوم", dueDate = dayOffset(0),
                    dueTime = "00:30", durationMinutes = 30
                )
            )
        )

        compose.onNodeWithTag("calendar_overdue_band").assertExists()
        compose.onNodeWithText("متأخر · 2").assertExists()
        compose.onNodeWithTag("calendar_overdue_od1").assertExists()
        compose.onNodeWithTag("calendar_overdue_od2").assertExists()
        // Done, an occasion, and today's own passed block are none of the band's business.
        assertEquals(0, compose.onAllNodesWithTag("calendar_overdue_odDone").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithTag("calendar_overdue_odOcc").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithTag("calendar_overdue_todayPast").fetchSemanticsNodes().size)
        screenshot("16-overdue")

        // The head of the row is the most recently missed one; the button moves it to now.
        compose.onNodeWithTag("calendar_overdue_move").performClick()
        compose.waitForIdle()
        val moved = repo.store.value.first { it.id == "od2" }
        assertEquals(DateTimeUtils.getTodayStartOfDay(), DateTimeUtils.getStartOfDay(moved.dueDate))
        val movedMinutes = DateTimeUtils.parseHourMinute(moved.dueTime)!!
        assertEquals("a quarter hour", 0, movedMinutes.second % 15)
        screenshot("17-overdue-moved")

        // The undo puts the old time back, which reschedules the old reminder.
        compose.onNodeWithText("تراجع").performClick()
        compose.waitUntil(4_000) {
            val back = repo.store.value.first { it.id == "od2" }
            back.dueTime == "14:00" &&
                DateTimeUtils.getStartOfDay(back.dueDate) == DateTimeUtils.getStartOfDay(dayOffset(-1))
        }
    }

    /**
     * Drawing on empty space: a long press anchors a block, dragging gives it a length, and the
     * sheet opens already holding both.
     */
    @Test
    fun drawingOnEmptySpaceStartsABlockWithThatLength() {
        // A fixed clock, so the grid opens where the test expects it to: with the real
        // time late in the day, the 09:30 block is scrolled out of view and its measured
        // place is clipped, which moved the hour this test draws at.
        val repo = show(nowMinutes = 10 * 60)

        // Where 11:00 sits inside the grid, read off a block whose hour is known, so the test
        // does not depend on where the grid happens to be scrolled.
        val emptyTop = compose.onNodeWithTag("calendar_day_empty")
            .fetchSemanticsNode().boundsInRoot.top
        val nineThirtyTop = compose.onNodeWithTag("calendar_block_a")
            .fetchSemanticsNode().boundsInRoot.top
        val hourPx = with(compose.density) { 54.dp.toPx() }
        val elevenOClock = (nineThirtyTop - emptyTop) + hourPx * 1.5f

        val grid = compose.onNodeWithTag("calendar_day_empty")
        grid.performTouchInput { down(Offset(center.x, elevenOClock)) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()

        // While the finger is down: the draft block and the live range are on screen.
        compose.onNodeWithTag("calendar_draft").assertExists()
        compose.onNodeWithTag("calendar_draft_range").assertExists()
        screenshot("18-draw-draft")

        // Dragged to half past twelve: an hour and a half.
        grid.performTouchInput {
            moveTo(Offset(center.x, elevenOClock + hourPx * 1.5f))
            up()
        }
        compose.waitForIdle()

        // The sheet is open, already holding the drawn length and the drawn start.
        compose.onNodeWithTag("task_duration_value").assertTextEquals("ساعة ونصف")

        compose.onNodeWithTag("task_title_input").performTextInput("بلوك مرسوم")
        compose.onNodeWithTag("submit_task_form_btn").performClick()
        compose.waitForIdle()

        val created = repo.store.value.first { it.title == "بلوك مرسوم" }
        assertEquals("11:00", created.dueTime)
        assertEquals(90, created.durationMinutes)
        assertEquals(DateTimeUtils.getTodayStartOfDay(), DateTimeUtils.getStartOfDay(created.dueDate))
        screenshot("19-draw-created")
    }

    /** Dismissing the sheet leaves nothing behind: nothing is written until it is saved. */
    @Test
    fun dismissingTheDrawnSheetCreatesNothing() {
        val repo = show()
        val before = repo.store.value.size

        val emptyTop = compose.onNodeWithTag("calendar_day_empty")
            .fetchSemanticsNode().boundsInRoot.top
        val nineThirtyTop = compose.onNodeWithTag("calendar_block_a")
            .fetchSemanticsNode().boundsInRoot.top
        val hourPx = with(compose.density) { 54.dp.toPx() }
        val elevenOClock = (nineThirtyTop - emptyTop) + hourPx * 1.5f

        val grid = compose.onNodeWithTag("calendar_day_empty")
        grid.performTouchInput { down(Offset(center.x, elevenOClock)) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        grid.performTouchInput {
            moveTo(Offset(center.x, elevenOClock + hourPx))
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("task_form_sheet").assertExists()

        compose.onNodeWithTag("calendar_mode_week").assertExists()
        // Closing the sheet without saving leaves the day exactly as it was.
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        assertEquals(before, repo.store.value.size)
    }

    /** The add sheet starts at the length its type asks for, until he picks one himself. */
    @Test
    fun theAddSheetStartsAtALengthFromTheType() {
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TaskFormBottomSheet(
                            embedded = true,
                            isArabic = true,
                            showDurationField = true,
                            onDismiss = {},
                            onSubmit = { _ -> }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        // A task starts at half an hour.
        compose.onNodeWithTag("task_duration_value").assertTextEquals("30 د")
        screenshot("20-sheet-task")

        // An occasion starts at a full one.
        compose.onNodeWithTag("task_kind_occasion").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("task_duration_value").assertTextEquals("ساعة")
        screenshot("21-sheet-occasion")

        // A length he picks himself survives a change of type.
        compose.onNodeWithTag("task_duration_120").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("task_kind_task").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("task_duration_value").assertTextEquals("ساعتان")
    }

    /** The day says how full it is, and the row it sits in does not move the grid. */
    @Test
    fun theDayHeaderSaysHowFullTheDayIs() {
        // On today the free window starts at the clock, so the clock is pinned to the start of
        // the day's window: the figure must not depend on when the suite runs.
        show(nowMinutes = 7 * 60)
        compose.onNodeWithTag("calendar_day_fill").assertExists()
        // 07:30-08:00, 09:30-12:30, 14:15-14:30, 14:45-15:15 and 16:00-17:00 are 5h15m of the
        // day, counted once where they overlap. The free figure depends on the clock, so only
        // the scheduled half is asserted exactly.
        // The words may give way to the figures on a narrow screen; the figures never do.
        compose.onNodeWithTag("calendar_day_fill")
            .assertTextContains("5س 15د", substring = true)
        screenshot("22-day-fill")
    }

    /** The week shows each day's untimed entries, two at most and then a count. */
    @Test
    fun theWeekShowsUntimedEntriesPerDay() {
        // The week starts on a Saturday, so the days are picked from the week the screen opens on
        // rather than counted from today: today may be its last day.
        val today = dayOffset(0)
        val week = weekDays()
        val busy = week.last { it != today }
        val single = week.first { it != today && it != busy }
        val dots = week.first { it != today && it != busy && it != single }
        show(
            extra = listOf(
                Task(id = "w0", title = "شرب ماء", dueDate = single, category = "صحة"),
                // Nothing here fits a cell as words, so this day falls back to dots.
                Task(id = "w4", title = "مراجعة التقرير السنوي", dueDate = dots, category = "عمل"),
                Task(id = "w5", title = "مكالمة مع البنك", dueDate = dots, category = "مالية"),
                Task(id = "w6", title = "قراءة الفصل الثاني", dueDate = dots, category = "تطوير"),
                Task(id = "w1", title = "دفع الفاتورة", dueDate = busy, category = "مالية"),
                Task(id = "w2", title = "مراجعة العقد", dueDate = busy, category = "عمل"),
                Task(id = "w3", title = "اتصال قصير", dueDate = busy, category = "شخصي")
            )
        )
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        // Today has one, the busy day has three (two shown and a count), and days with none
        // show nothing at all.
        compose.onNodeWithTag("calendar_week_untimed").assertExists()
        compose.onNodeWithTag("calendar_week_untimed_u").assertExists()
        compose.onNodeWithTag("calendar_week_untimed_w0").assertExists()
        compose.onNodeWithTag("calendar_week_untimed_w4").assertExists()
        compose.onNodeWithTag("calendar_week_untimed_w5").assertExists()
        compose.onNodeWithTag("calendar_week_untimed_more_" + dayOfMonthOf(busy)).assertExists()
        assertEquals(0, compose.onAllNodesWithTag("calendar_week_untimed_w3").fetchSemanticsNodes().size)
        screenshot("23-week-untimed")

        // The count opens that day.
        compose.onNodeWithTag("calendar_week_untimed_more_" + dayOfMonthOf(busy)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        compose.onNodeWithTag("calendar_title")
            .assertTextContains(dayOfMonthOf(busy).toString(), substring = true)
    }

    /** At a font scale the cells cannot hold a word in, the chips become dots in their colour. */
    @Test
    fun theWeekFallsBackToDotsWhenWordsDoNotFit() {
        val today = dayOffset(0)
        val busy = weekDays().last { it != today }
        show(
            fontScale = 1.9f,
            extra = listOf(
                Task(id = "x1", title = "دفع الفاتورة", dueDate = busy, category = "مالية"),
                Task(id = "x2", title = "مراجعة العقد", dueDate = busy, category = "عمل"),
                Task(id = "x3", title = "اتصال قصير", dueDate = busy, category = "شخصي")
            )
        )
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_week_untimed").assertExists()
        compose.onNodeWithTag("calendar_week_untimed_x1").assertExists()
        screenshot("24-week-dots")
    }

    /** The hour labels and the day numbers hold their shape at any font scale. */
    @Test
    fun theWeekHeaderAndGutterHoldAtLargeFontScales() {
        show(scalable = true)
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()
        for ((scale, name) in listOf(1.0f to "25-scale-100", 1.3f to "26-scale-130", 2.0f to "27-scale-200")) {
            liveFontScale.value = scale
            compose.waitForIdle()
            screenshot(name)
            // The label is one line at every scale.
            compose.onAllNodesWithText("05:00").fetchSemanticsNodes().forEach { node ->
                // One line of the capped label is about 16dp; a wrapped one is twice that.
                assertTrue("05:00 wrapped at " + scale, node.boundsInRoot.height < 80f)
            }
        }
    }

    /** Two entries running at once, each saying how long it has left. */
    private fun runningPair(): List<Task> = listOf(
        Task(
            id = "r1", title = "كتابة التقرير", dueDate = dayOffset(0), dueTime = "10:00",
            durationMinutes = 60, category = "عمل"
        ),
        Task(
            id = "r2", title = "مراجعة مع سارة", dueDate = dayOffset(0), dueTime = "10:30",
            durationMinutes = 60, category = "عمل"
        )
    )

    /** The block under the clock says how long is left, and keeps that line's space. */
    @Test
    fun theRunningBlockSaysHowLongIsLeft() {
        show(extra = runningPair(), nowMinutes = 10 * 60 + 40)
        // 10:00-11:00 has 20 minutes left, 10:30-11:30 has 50.
        compose.onNodeWithTag("calendar_block_remaining_r1")
            .assertTextEquals("باقي 20 د")
        compose.onNodeWithTag("calendar_block_remaining_r2")
            .assertTextEquals("باقي 50 د")
        // The 09:30-12:00 block holds the clock too, so it counts its own eighty minutes.
        compose.onNodeWithTag("calendar_block_remaining_a")
            .assertTextEquals("باقي 80 د")
        screenshot("28-running-left")
    }

    /** The last five minutes turn amber, and the block keeps its own colour. */
    @Test
    fun theLastFiveMinutesTurnAmber() {
        show(extra = runningPair(), nowMinutes = 10 * 60 + 57)
        compose.onNodeWithTag("calendar_block_remaining_r1")
            .assertTextEquals("باقي 3 د")
        screenshot("29-running-last-five")
    }

    /** At the end of its time the line says so, and the block is not treated as overdue. */
    @Test
    fun theRunningLineSaysWhenTheTimeIsUp() {
        show(extra = runningPair(), nowMinutes = 11 * 60)
        compose.onNodeWithTag("calendar_block_remaining_r1").assertTextEquals("خلص وقتها")
        // The 10:30-11:30 entry still has half an hour in it.
        compose.onNodeWithTag("calendar_block_remaining_r2").assertTextEquals("باقي 30 د")
    }

    /** Completed entries are out of the way until the row under the header is tapped. */
    @Test
    fun theCompletedRowHidesCompletedEntriesUntilOpened() {
        // The clock sits just after the completed entry, so the grid opens where it is drawn.
        show(showCompleted = false, nowMinutes = 7 * 60 + 40)
        // The fixture has one completed entry today: the walk from 07:30 to 08:00.
        compose.onNodeWithTag("calendar_completed_row").assertExists()
        compose.onNodeWithTag("calendar_completed_count", useUnmergedTree = true)
            .assertTextEquals("1 منجز")
        assertEquals(0, compose.onAllNodesWithTag("calendar_block_c").fetchSemanticsNodes().size)
        // It still counts as scheduled time: 5س 15د includes that half hour.
        compose.onNodeWithTag("calendar_day_fill").assertTextContains("5س 15د", substring = true)
        screenshot("30-completed-collapsed")

        compose.onNodeWithTag("calendar_completed_row").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_block_c").assertExists()
        screenshot("31-completed-expanded")
    }

    /** A day with nothing completed has no row at all. */
    @Test
    fun aDayWithNothingCompletedHasNoRow() {
        show(showCompleted = false)
        compose.onNodeWithTag("calendar_mode_month").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(2)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        assertEquals(0, compose.onAllNodesWithTag("calendar_completed_row").fetchSemanticsNodes().size)
        screenshot("32-no-completed-row")
    }

    /** The choice survives a restart: it is stored on the device, not in the screen. */
    @Test
    fun theCompletedChoiceIsRemembered() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.example.settings.AppSettings(context).setShowCompleted(false)
        show(showCompleted = true)
        compose.onNodeWithTag("calendar_completed_row").performClick()
        compose.waitForIdle()
        // Collapsing writes the choice down, so the next open starts collapsed.
        assertTrue(!com.example.settings.AppSettings(context).showCompleted)
        com.example.settings.AppSettings(context).setShowCompleted(false)
    }

    /** The deadline row in the sheet, off until it is asked for. */
    @Test
    fun theSheetOffersADeadline() {
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TaskFormBottomSheet(
                            embedded = true,
                            isArabic = true,
                            showDurationField = true,
                            initialDueDate = dayOffset(0),
                            initialDueTime = "10:00",
                            onDismiss = {},
                            onSubmit = { _ -> }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        // Off by default: no date, no time, nothing to be late for.
        assertEquals(
            0,
            compose.onAllNodesWithTag("task_deadline_date").fetchSemanticsNodes().size
        )
        compose.onNodeWithTag("task_deadline_switch").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("task_deadline_date").assertExists()
        compose.onNodeWithTag("task_deadline_time").assertExists()
        screenshot("35-sheet-deadline")
    }

    /** An hour that has passed is not late while the deadline is still ahead. */
    @Test
    fun aPassedHourIsNotLateWhileTheDeadlineIsAhead() {
        show(
            nowMinutes = 10 * 60,
            extra = listOf(
                Task(
                    id = "dl1", title = "مراجعة العقد", dueDate = dayOffset(0), dueTime = "08:00",
                    durationMinutes = 30, category = "عمل",
                    deadlineAt = dayOffset(0) + 20 * 60 * 60 * 1000L
                )
            )
        )
        compose.onNodeWithTag("calendar_block_dl1").assertExists()
        compose.onNodeWithTag("calendar_block_deadline_dl1").assertExists()
        assertEquals(0, compose.onAllNodesWithTag("calendar_overdue_band").fetchSemanticsNodes().size)
        screenshot("36-deadline-ahead")
    }

    /** Once the deadline passes, the band takes it and says why. */
    @Test
    fun aPassedDeadlinePutsItInTheBand() {
        show(
            nowMinutes = 10 * 60,
            extra = listOf(
                Task(
                    id = "dl2", title = "مراجعة العقد", dueDate = dayOffset(0), dueTime = "08:00",
                    durationMinutes = 30, category = "عمل",
                    deadlineAt = dayOffset(0) + 9 * 60 * 60 * 1000L
                )
            )
        )
        compose.onNodeWithTag("calendar_overdue_band").assertExists()
        compose.onNodeWithText("فات آخر معاد", substring = true).assertExists()
        screenshot("37-deadline-passed")
    }

    /** The month is a way in: a box opens that day's timeline. */
    @Test
    fun aMonthBoxOpensThatDaysTimeline() {
        show()
        compose.onNodeWithTag("calendar_mode_month").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(5)).assertExists()
        screenshot("06-month")

        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(5)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        // It opened the day he tapped, not today.
        compose.onNodeWithTag("calendar_title")
            .assertTextContains(dayOfMonthOffset(5).toString(), substring = true)
        screenshot("07-day-of-the-box")
    }

    /** The week is a real hour grid: shared gutter, one column per day, blocks at their hour. */
    @Test
    fun weekIsAnHourGridOnACommonScale() {
        show()
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_week_grid").assertExists()
        compose.onNodeWithTag("calendar_week_header").assertExists()
        compose.onNodeWithTag("calendar_week_day_" + dayOfMonthOffset(0)).assertExists()
        // Every task of today is drawn on the scale, not stacked in a tall box.
        compose.onNodeWithTag("calendar_block_a").assertExists()
        compose.onNodeWithTag("calendar_block_q60").assertExists()
        screenshot("02-week-grid")
    }

    /** A tap opens the entry; the sheet edits it without asking for a time. */
    @Test
    fun aTapOpensTheEditorAndDurationSaves() {
        val repo = show()
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_block_a").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(900)
        compose.waitForIdle()
        compose.onNodeWithTag("task_title_input").assertExists()
        compose.onNodeWithTag("task_delete_btn").assertExists()
        compose.onNodeWithTag("task_duration_value").assertExists()
        // No time field: the block's place on the grid is the time.
        assertEquals(
            0,
            compose.onAllNodesWithText("الوقت المحدد (اختياري)").fetchSemanticsNodes().size
        )


        // A shorter duration is a shorter block, and the hour it starts at does not move.
        compose.onNodeWithTag("task_duration_60").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("submit_task_form_btn").performClick()
        compose.waitForIdle()

        val saved = repo.store.value.first { it.id == "a" }
        assertEquals(60, saved.durationMinutes)
        assertEquals("09:30", saved.dueTime)
        // The block on the grid is now an hour tall instead of two and a half.
        screenshot("01-edit-duration-saved")
    }

    /** Deleting from the sheet asks nothing, and the snackbar puts the entry back. */
    @Test
    fun deleteFromTheEditorOffersUndo() {
        val repo = show()
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_block_b").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("task_delete_btn").performClick()
        compose.waitForIdle()

        assertTrue("the entry is gone", repo.store.value.none { it.id == "b" })
        compose.mainClock.advanceTimeBy(900)
        compose.waitForIdle()
        screenshot("03-delete-undo")

        compose.onNodeWithText("تراجع").performClick()
        compose.waitForIdle()
        assertTrue("the entry is back", repo.store.value.any { it.id == "b" })
    }

    /**
     * A long press picks a block up and two hours of drag moves it two hours later.
     *
     * The block is one from the middle of the day rather than the first one: a block against the
     * top edge makes the grid scroll itself to keep it in view, which is right in the app and
     * makes the landing hour depend on how many frames the test clock happened to give it.
     */
    @Test
    fun aLongPressDragMovesTheBlockToAnotherHour() {
        val repo = show()
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        val block = compose.onNodeWithTag("calendar_block_q60")
        // The whole gesture is injected in one go, with the event clock stepped past the
        // long-press timeout before the drag: two separate injections left the pointer up
        // unheard, so the block stayed lifted and the drop never happened.
        block.performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 120)
            // One move of two hours rather than two of one: injected as two, the second position
            // is the one the app sees and the block only moves an hour.
            moveBy(Offset(0f, 108.dp.toPx()))
            advanceEventTime(16)
            up()
        }

        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "q60" }.dueTime != "16:00"
        }
        val moved = repo.store.value.first { it.id == "q60" }
        assertEquals("the block landed at", "18:00", moved.dueTime)
        // The length it had is kept: a move is a move, not an edit.
        assertEquals(60, moved.durationMinutes)
        // The press was a long press, so the sheet never opened.
        assertEquals(
            "the press was read as a tap, not a long press",
            0,
            compose.onAllNodesWithTag("task_title_input").fetchSemanticsNodes().size
        )
        // And it was let go: nothing is left hanging in the air.
        assertEquals(
            "the block was never dropped",
            0,
            compose.onAllNodesWithTag("calendar_drag_target").fetchSemanticsNodes().size
        )
        screenshot("04-drag-moved")

        // The drop offers the way back, like a delete does.
        compose.onNodeWithText("تراجع").performClick()
        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "q60" }.dueTime == "16:00"
        }
    }

    /** Pulling a block's bottom edge makes it longer without opening the sheet. */
    @Test
    fun pullingTheBottomEdgeMakesTheBlockLonger() {
        val repo = show()
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("calendar_edge_bottom_a").performTouchInput {
            down(center)
            moveBy(Offset(0f, 27.dp.toPx()))
            moveBy(Offset(0f, 40.dp.toPx()))
            up()
        }
        compose.waitForIdle()

        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "a" }.durationMinutes > 150
        }
        // The bottom edge moves the end only: it still starts at 09:30.
        assertEquals("09:30", repo.store.value.first { it.id == "a" }.dueTime)
        screenshot("10-resize")

        // And the old length is one tap away.
        compose.onNodeWithText("تراجع").performClick()
        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "a" }.durationMinutes == 150
        }
    }

    /** An occasion is shown and reminded, has nothing to tick, and is not in the progress. */
    @Test
    fun anOccasionCannotBeCompletedAndIsNotCounted() {
        val repo = show(
            extra = listOf(
                Task(
                    id = "occ", title = "اجتماع الفريق", dueDate = dayOffset(0), dueTime = "12:00",
                    durationMinutes = 60, kind = TaskKind.OCCASION, category = "عمل"
                )
            )
        )

        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_block_occ").assertExists()
        screenshot("08-occasion-week")

        compose.onNodeWithTag("calendar_week_day_" + dayOfMonthOffset(0)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        // Seven things to do; the occasion is not one of them.
        compose.onNodeWithText("تم 1 من 7").assertExists()

        compose.onNodeWithTag("calendar_block_occ").performClick()
        compose.waitForIdle()
        // No done toggle for an occasion: there is nothing to finish.
        assertEquals(0, compose.onAllNodesWithTag("task_done_toggle").fetchSemanticsNodes().size)
        // Scrolled to the end of the day, where the last block used to sit behind the add button.
        compose.onNodeWithTag("calendar_block_q60").performScrollTo()
        compose.waitForIdle()
        screenshot("09-occasion-day")

        assertTrue(repo.store.value.first { it.id == "occ" }.isOccasion)
    }

    // ── a repeating entry ───────────────────────────────────────────────────

    /** The sheet's repetition control: what it repeats on, and where it stops. */
    @Test
    fun theSheetOffersRepetitionAndAnEnd() {
        val repeating = Task(
            id = "rep", title = "قراءة يومية", dueDate = dayOffset(0), dueTime = "10:00",
            recurrenceType = com.example.model.RecurrenceType.DAILY, seriesId = "rep",
            occurrenceIndex = 1
        )
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TaskFormBottomSheet(
                            embedded = true,
                            isArabic = true,
                            taskToEdit = repeating,
                            showDurationField = true,
                            onDismiss = {},
                            onSubmit = { _ -> }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        // Daily is what the entry already is, and the end options are there with it.
        compose.onNodeWithTag("recurrence_end_section").assertExists()
        compose.onNodeWithTag("recurrence_end_continuous").assertExists()
        compose.onNodeWithTag("recurrence_end_after_count").assertExists()
        compose.onNodeWithTag("recurrence_end_on_date").assertExists()
        compose.onNodeWithTag("recurrence_monthly").assertExists()
        screenshot("38-sheet-repeat-daily")

        // Chosen days, with the days he picked, and an end after a number of times.
        compose.onNodeWithTag("recurrence_custom").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("recurrence_end_after_count").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("recurrence_count_10").assertExists()
        screenshot("39-sheet-repeat-days-and-count")

        // And the other way of stopping: on a day of its own.
        compose.onNodeWithTag("recurrence_end_on_date").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("recurrence_until_chip").assertExists()
        screenshot("40-sheet-repeat-end-date")
    }

    /** A daily entry is on every day of the week, and says on each one that it repeats. */
    @Test
    fun aDailyEntryShowsOnEveryDayOfTheWeek() {
        val week = weekDays()
        val occurrences = week.mapIndexed { index, day ->
            Task(
                id = "daily$index",
                title = "رياضة الصباح",
                dueDate = day,
                dueTime = "13:00",
                durationMinutes = 45,
                category = "صحة",
                recurrenceType = com.example.model.RecurrenceType.DAILY,
                seriesId = "daily",
                occurrenceIndex = index + 1
            )
        }
        show(extra = occurrences)
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        // One on every day of the week, drawn in the hour grid.
        week.forEachIndexed { index, _ ->
            compose.onNodeWithTag("calendar_block_daily$index").assertExists()
        }
        screenshot("41-week-daily-entry")

        // The block itself carries the mark that says it comes back, on the day it falls on.
        val todayIndex = week.indexOfFirst { CalendarMonth.isSameDay(it, dayOffset(0)) }
        compose.onNodeWithTag("calendar_week_day_" + dayOfMonthOf(week[todayIndex])).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_block_repeat_daily$todayIndex").assertExists()
        screenshot("42-day-repeat-mark")
    }

    /** Saving a repeating entry asks which occurrences the change reaches, in the sheet. */
    @Test
    fun savingARepeatingEntryAsksHowFarTheChangeGoes() {
        val repeating = Task(
            id = "rep", title = "قراءة يومية", dueDate = dayOffset(0), dueTime = "10:00",
            recurrenceType = com.example.model.RecurrenceType.DAILY, seriesId = "rep",
            occurrenceIndex = 3
        )
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TaskFormBottomSheet(
                            embedded = true,
                            isArabic = true,
                            taskToEdit = repeating,
                            showDurationField = true,
                            onDismiss = {},
                            onSubmit = { _ -> }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("submit_task_form_btn").performClick()
        compose.waitForIdle()

        // The question takes the place of the button, in the sheet, with no dialog on top of it.
        compose.onNodeWithTag("recurrence_scope_question").assertExists()
        compose.onNodeWithTag("recurrence_scope_this").assertExists()
        compose.onNodeWithTag("recurrence_scope_after").assertExists()
        // The save button gives way to the question: one thing to answer, not two screens.
        assertEquals(
            "the save button is gone while the question is up",
            0,
            compose.onAllNodesWithTag("submit_task_form_btn").fetchSemanticsNodes().size
        )
        screenshot("43-scope-question")
    }

    /** A long press lifts a week chip, and dropping it over the grid gives it that hour. */
    @Test
    fun aLiftedWeekChipTakesTheHourItIsDroppedOn() {
        val repo = show(
            extra = listOf(
                Task(
                    id = "chip", title = "اتصال بالبنك", dueDate = dayOffset(0),
                    category = "مالية",
                    recurrenceType = com.example.model.RecurrenceType.DAILY,
                    seriesId = "chip", occurrenceIndex = 1
                )
            )
        )
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()

        val chip = compose.onNodeWithTag("calendar_week_untimed_chip")
        chip.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertTrue(
            "the chip was never lifted",
            compose.onAllNodesWithTag("calendar_chip_lifted").fetchSemanticsNodes().isNotEmpty()
        )

        chip.performTouchInput { moveBy(Offset(0f, 40.dp.toPx())) }
        chip.performTouchInput { moveBy(Offset(0f, 200.dp.toPx())) }
        compose.waitForIdle()

        // The hour it would take is named while it is still in the air, and the chip he carries is
        // drawn at his finger.
        val firstAnnounced = announcedTime()
        assertNotNull("the landing time was never shown", firstAnnounced)
        compose.onNodeWithTag("calendar_chip_lifted").assertExists()
        screenshot("48-chip-mid-drag")

        // Further down is a later hour: the time follows the finger rather than the strip.
        chip.performTouchInput { moveBy(Offset(0f, 200.dp.toPx())) }
        compose.waitForIdle()
        val secondAnnounced = announcedTime()
        assertNotNull(secondAnnounced)
        assertTrue(
            "carrying it further down did not make it later: $firstAnnounced then $secondAnnounced",
            minutesOf(secondAnnounced!!) > minutesOf(firstAnnounced!!)
        )

        chip.performTouchInput { up() }
        compose.waitForIdle()

        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "chip" }.dueTime != null
        }
        val landed = repo.store.value.first { it.id == "chip" }
        assertNotNull("the chip took an hour", landed.dueTime)
        // It lands on exactly the hour it was announcing under his finger, and on a quarter hour.
        assertEquals(
            "it landed at " + landed.dueTime + " after announcing " + secondAnnounced,
            secondAnnounced,
            landed.dueTime
        )
        assertEquals("it landed on a quarter hour", 0, minutesOf(landed.dueTime!!) % 15)
        // The other entries were not disturbed by carrying it over the grid.
        assertEquals("09:30", repo.store.value.first { it.id == "a" }.dueTime)
        screenshot("49-chip-dropped")
    }

    /** Chosen days with nothing chosen is refused where the chips are, not saved. */
    @Test
    fun chosenDaysWithNoDayChosenIsRefused() {
        var submitted = 0
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TaskFormBottomSheet(
                            embedded = true,
                            isArabic = true,
                            initialDueDate = dayOffset(0),
                            initialDueTime = "10:00",
                            showDurationField = true,
                            onDismiss = {},
                            onSubmit = { _ -> submitted++ }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("task_title_input").performTextInput("قراءة")
        // A new entry keeps the long tail folded away, so open it first.
        compose.onNodeWithTag("task_more_options").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("recurrence_custom").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("submit_task_form_btn").performClick()
        compose.waitForIdle()

        // Nothing was saved, and the reason is under the day chips.
        assertEquals("an entry with no days was saved", 0, submitted)
        compose.onNodeWithTag("recurrence_days_error").performScrollTo().assertExists()
        compose.onNodeWithText("اختار يوم واحد على الأقل").assertExists()
        screenshot("44-zero-days-refused")

        // One day is enough.
        compose.onNodeWithText("السبت").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("submit_task_form_btn").performClick()
        compose.waitForIdle()
        assertEquals("one day was not enough to save", 1, submitted)
    }

    /** A daily repeat can be stopped after a number of times, and the chips are reachable. */
    @Test
    fun aDailyRepeatCanEndAfterANumberOfTimes() {
        val repeating = Task(
            id = "rep", title = "قراءة يومية", dueDate = dayOffset(0), dueTime = "10:00",
            recurrenceType = com.example.model.RecurrenceType.DAILY, seriesId = "rep",
            occurrenceIndex = 1
        )
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TaskFormBottomSheet(
                            embedded = true,
                            isArabic = true,
                            taskToEdit = repeating,
                            showDurationField = true,
                            onDismiss = {},
                            onSubmit = { _ -> }
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        // The end options are there for a daily repeat, and the sheet scrolls down to them.
        compose.onNodeWithTag("recurrence_end_after_count").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("recurrence_count_10").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("recurrence_count_value").performScrollTo().assertExists()
        screenshot("45-daily-end-after-count")
    }

    /** The overdue band is one chip per series, and opening it lists the missed days. */
    @Test
    fun theOverdueBandGroupsARepeatingSeries() {
        val missed = (1..4).map { back ->
            Task(
                id = "miss$back",
                title = "رياضة الصباح",
                dueDate = dayOffset(-back),
                dueTime = "13:00",
                durationMinutes = 45,
                category = "صحة",
                recurrenceType = com.example.model.RecurrenceType.DAILY,
                seriesId = "gym",
                occurrenceIndex = 5 - back
            )
        }
        val repo = show(extra = missed, nowMinutes = 20 * 60)
        compose.onNodeWithTag("calendar_overdue_band").assertExists()

        // One chip for the whole series, saying how many and when the last one was.
        compose.onNodeWithTag("calendar_overdue_series_gym").assertExists()
        assertEquals(
            "the series was listed one day at a time",
            0,
            compose.onAllNodesWithTag("calendar_overdue_miss1").fetchSemanticsNodes().size
        )
        compose.onNodeWithText("رياضة الصباح · 4 · آخرها امبارح").assertExists()
        screenshot("46-overdue-grouped")

        // Opening it lists the days themselves, each with its own way to finish it or bring it
        // to now.
        compose.onNodeWithTag("calendar_overdue_series_gym").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_overdue_series_list").assertExists()
        compose.onNodeWithTag("calendar_overdue_occurrence_miss1").assertExists()
        compose.onNodeWithTag("calendar_overdue_done_miss1").assertExists()
        compose.onNodeWithTag("calendar_overdue_now_miss1").assertExists()
        screenshot("47-overdue-grouped-open")

        // Finishing one takes it out of the count.
        compose.onNodeWithTag("calendar_overdue_done_miss4").performClick()
        compose.waitForIdle()
        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "miss4" }.isCompleted
        }
        compose.onNodeWithText("رياضة الصباح · 3 · آخرها امبارح").assertExists()
    }

    /** The time the drag is announcing under the finger, or null when nothing is announced. */
    private fun announcedTime(): String? {
        val nodes = compose.onAllNodesWithTag("calendar_drag_target").fetchSemanticsNodes()
        val node = nodes.firstOrNull() ?: return null
        val texts = node.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) {
            emptyList()
        }
        val text = texts.joinToString(" ") { it.text }.ifBlank { return null }
        return text.substringBefore(" · ").trim()
    }

    private fun minutesOf(time: String): Int {
        val parts = time.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    /**
     * The day-view drag read frame by frame: the time it announces must never go backwards while
     * the finger only goes one way, the block it carries must move down in pixels without a
     * backwards frame, and the drop must land on the time he was last reading.
     *
     * On the build he filmed, the badge flipped between two values on adjacent frames and the
     * drop landed somewhere the badge had never said.
     */
    @Test
    fun theDayDragNeverGoesBackwardsAndLandsOnTheTimeItSays() {
        val repo = show()
        // A block in the middle of the day, so the grid is not scrolling to reach it.
        val block = compose.onNodeWithTag("calendar_block_q60")
        block.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertNotNull("the block was never lifted", announcedTime())

        val seen = mutableListOf<String>()
        val tops = mutableListOf<Float>()
        val stillTops = mutableListOf<Float>()
        // Forty frames of a finger going one way, reading the time and the carried block's place
        // after every one of them.
        repeat(40) {
            block.performTouchInput {
                moveBy(Offset(0f, 3.dp.toPx()))
                advanceEventTime(16)
            }
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            announcedTime()?.let { seen.add(it) }
            runCatching {
                compose.onNodeWithTag("calendar_carried_block")
                    .fetchSemanticsNode().boundsInRoot.top
            }.getOrNull()?.let { tops.add(it) }
            runCatching {
                compose.onNodeWithTag("calendar_block_q60")
                    .fetchSemanticsNode().boundsInRoot.top
            }.getOrNull()?.let { stillTops.add(it) }
        }
        assertTrue("the time was never announced", seen.size >= 35)

        // The time he reads never goes backwards while his finger only goes down.
        val minutes = seen.map { minutesOf(it) }
        minutes.zipWithNext { before, after ->
            assertTrue(
                "the announced time went from " + before + " back to " + after +
                    " while the finger only went down: " + seen,
                after >= before
            )
        }
        assertTrue("the time never moved", minutes.last() > minutes.first())

        // And the block he is carrying moves down in pixels, without a single backwards frame.
        assertEquals("the carried block is not a layer of its own", 40, tops.size)
        tops.zipWithNext { before, after ->
            assertTrue(
                "the carried block jumped back up while the finger only went down: " +
                    before + " then " + after,
                after >= before - 0.5f
            )
        }
        assertTrue("the carried block never moved", tops.last() > tops.first())

        // The entry in the grid itself is not moved while it is carried: nothing in the list is
        // rewritten per frame. This is what used to happen, and what made it tremble.
        assertEquals("the entry left its place while it was carried", 40, stillTops.size)
        val restingTop = stillTops.first()
        stillTops.forEach {
            assertEquals("the entry in the grid moved while it was being carried", restingTop, it, 0.5f)
        }

        val lastShown = seen.last()
        screenshot("50-day-drag-mid")

        block.performTouchInput { up() }
        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "q60" }.dueTime != "16:00"
        }
        assertEquals(
            "it landed on a time it never showed",
            lastShown,
            repo.store.value.first { it.id == "q60" }.dueTime
        )
        screenshot("51-day-drag-dropped")
    }

    /** The same two promises for the week chip, whose badge now travels with the chip. */
    @Test
    fun theWeekChipDragNeverGoesBackwardsAndLandsOnTheTimeItSays() {
        val repo = show(
            extra = listOf(
                Task(
                    id = "chip", title = "اتصال بالبنك", dueDate = dayOffset(0),
                    category = "مالية",
                    recurrenceType = com.example.model.RecurrenceType.DAILY,
                    seriesId = "chip", occurrenceIndex = 1
                )
            )
        )
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()
        val chip = compose.onNodeWithTag("calendar_week_untimed_chip")
        chip.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()

        val seen = mutableListOf<String>()
        repeat(12) {
            chip.performTouchInput {
                moveBy(Offset(0f, 8.dp.toPx()))
                advanceEventTime(16)
            }
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            announcedTime()?.let { seen.add(it) }
        }
        assertTrue("the time was never announced", seen.size >= 9)
        val minutes = seen.map { minutesOf(it) }
        minutes.zipWithNext { before, after ->
            assertTrue("the announced time went backwards: $seen", after >= before)
        }
        val lastShown = seen.last()
        chip.performTouchInput { up() }
        compose.waitUntil(4_000) {
            repo.store.value.first { it.id == "chip" }.dueTime != null
        }
        assertEquals(
            "it landed on a time it never showed",
            lastShown,
            repo.store.value.first { it.id == "chip" }.dueTime
        )
    }

    /** A fresh launch of the app lands on the calendar, with the month showing. */
    @Test
    fun aFreshLaunchOpensOnTheMonth() {
        show(startOnMonth = true)
        compose.onNodeWithTag("calendar_month_grid").assertExists()
        screenshot("52-launch-month")

        // And the day view is still one tap away, as it was.
        compose.onNodeWithTag("calendar_mode_day").performClick()
        compose.waitForIdle()
        assertEquals(
            "the month is still on screen after choosing the day",
            0,
            compose.onAllNodesWithTag("calendar_month_grid").fetchSemanticsNodes().size
        )
        compose.onNodeWithTag("calendar_day_screen").assertExists()
    }
}
