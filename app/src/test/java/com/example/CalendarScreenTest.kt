package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.TaskRepository
import com.example.model.Task
import com.example.model.TaskPriority
import com.example.ui.calendar.CalendarScreen
import com.example.ui.tasks.TasksViewModel
import com.example.util.DateTimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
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
 * The schedule tab, rendered for real at phone size and photographed, plus the two behaviours
 * that matter: a day with tasks shows them, and a tap marks one done.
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

    private fun show(): FakeRepo {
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
                Task(id = "e1", title = "مراجعة الفصل الأول", dueDate = dayOffset(5), dueTime = "08:00 ص", category = "عمل"),
                Task(id = "e2", title = "تمرين", dueDate = dayOffset(5), dueTime = "10:00 ص", category = "صحة"),
                Task(id = "e3", title = "قراءة", dueDate = dayOffset(5), dueTime = "01:00 م", category = "تطوير"),
                Task(id = "e4", title = "ميزانية الشهر", dueDate = dayOffset(5), dueTime = "04:00 م", category = "مالية"),
                Task(id = "e5", title = "اتصال بالعائلة", dueDate = dayOffset(5), dueTime = "07:00 م", category = "شخصي")
            )
        )
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    // The screen itself has no background: the app's Scaffold paints it.
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        CalendarScreen(viewModel = TasksViewModel(repo), isArabic = true)
                    }
                }
            }
        }
        compose.waitForIdle()
        return repo
    }

    @Test
    fun taskCardsCarryTheirCategoryColour() {
        val today = dayOffset(0)
        val repo = FakeRepo(
            listOf(
                Task(id = "w", title = "تقرير العمل الأسبوعي", dueDate = today, dueTime = "09:00", category = "عمل"),
                Task(id = "h", title = "تمرين الصباح", dueDate = today, dueTime = "07:00", category = "صحة"),
                Task(id = "g", title = "قراءة فصل", dueDate = today, dueTime = "11:00", category = "تطوير")
            )
        )
        compose.setContent {
            contentView = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                com.example.ui.theme.MyApplicationTheme(darkTheme = false) {
                    androidx.compose.material3.Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) {
                        com.example.ui.tasks.TasksScreen(
                            viewModel = TasksViewModel(repo),
                            isArabic = true
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("task_item_w").assertExists()
        screenshot("05-task-cards")
    }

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

    @Test
    fun monthShowsColoredBarsAndADayOpensOnItsOwnScreen() {
        val repo = show()

        // The month is a grid of boxes; today and the busy day are in it, and the busy day
        // has more tasks than the box can show, so it must summarise the rest.
        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(0)).assertExists()
        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(5)).assertExists()
        screenshot("01-month")

        // The week view, from the toggle in the header.
        compose.onNodeWithTag("calendar_mode_week").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_week_day_" + dayOfMonthOffset(0)).assertExists()
        screenshot("02-week")

        // Back to the month, then into a day.
        compose.onNodeWithTag("calendar_mode_month").performClick()
        compose.waitForIdle()

        // Tapping a box opens that day's own screen: a 24-hour timeline.
        compose.onNodeWithTag("calendar_day_" + dayOfMonthOffset(0)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("calendar_day_screen").assertExists()
        compose.onNodeWithTag("calendar_timeline").assertExists()
        // The task with no hour sits in the strip, not on the grid.
        compose.onNodeWithTag("calendar_unscheduled_u").assertExists()
        compose.onNodeWithTag("calendar_block_a").assertExists()
        compose.onNodeWithTag("calendar_block_c").assertExists()
        screenshot("03-timeline")

        // Completion belongs to the task: one tap on its block and it is done.
        compose.onNodeWithTag("calendar_block_a").performClick()
        compose.waitForIdle()
        assertTrue(repo.store.value.first { it.id == "a" }.isCompleted)
        screenshot("04-timeline-after-tap")
    }

}
