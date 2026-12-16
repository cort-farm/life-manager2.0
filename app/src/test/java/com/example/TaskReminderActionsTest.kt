package com.example

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LifeManagerDatabase
import com.example.data.local.TaskEntity
import com.example.notification.TaskActionReceiver
import com.example.notification.TaskNotificationScheduler
import com.example.notification.TaskReminderNotifier
import com.example.notification.TaskReminderReceiver
import com.example.notification.TaskSnoozeStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The two actions on a reminder, without the app being open: done finishes the entry, snooze
 * moves only the reminder, and neither can bring back an entry that is already finished.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TaskReminderActionsTest {

    private lateinit var context: Context
    private lateinit var db: LifeManagerDatabase

    private val taskId = "task-8"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = LifeManagerDatabase.getDatabase(context)
        TaskNotificationScheduler.createNotificationChannel(context)
        TaskSnoozeStore.clear(context, taskId)
        // Robolectric keeps posted notifications and the database between tests in one class.
        TaskReminderNotifier.cancel(context, taskId)
        runBlocking { db.taskDao().deleteTaskById(taskId) }
    }

    @After
    fun tearDown() {
        TaskReminderNotifier.cancel(context, taskId)
        TaskSnoozeStore.clear(context, taskId)
        TaskNotificationScheduler.cancelTask(context, taskId)
        TaskNotificationScheduler.cancelSnoozes(context, taskId)
    }

    private fun storeTask(completed: Boolean = false) = runBlocking {
        db.taskDao().insertTask(
            TaskEntity(
                id = taskId,
                title = "مراجعة التقرير",
                dueDate = System.currentTimeMillis(),
                dueTime = "09:00",
                durationMinutes = 30,
                isCompleted = completed
            )
        )
    }

    private fun snooze() {
        val intent = Intent(context, TaskActionReceiver::class.java).apply {
            action = TaskReminderNotifier.ACTION_SNOOZE
            putExtra(TaskReminderNotifier.EXTRA_TASK_ID, taskId)
            putExtra(TaskReminderNotifier.EXTRA_TASK_TITLE, "مراجعة التقرير")
        }
        TaskActionReceiver().onReceive(context, intent)
    }

    private fun done() {
        val intent = Intent(context, TaskActionReceiver::class.java).apply {
            action = TaskReminderNotifier.ACTION_DONE
            putExtra(TaskReminderNotifier.EXTRA_TASK_ID, taskId)
            putExtra(TaskReminderNotifier.EXTRA_TASK_TITLE, "مراجعة التقرير")
        }
        TaskActionReceiver().onReceive(context, intent)
    }

    /** A snooze that fires: the alarm the scheduler would raise for it. */
    private fun fireSnooze(at: Long) {
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(TaskReminderNotifier.EXTRA_TASK_ID, taskId)
            putExtra(TaskReminderNotifier.EXTRA_SNOOZE_AT, at)
        }
        TaskReminderReceiver().onReceive(context, intent)
    }

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what")
    }

    private fun manager() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun alarms(): List<Long> {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtTime }
    }

    @Test
    fun theReminderCarriesBothActions() {
        val notification = TaskReminderNotifier.build(context, taskId, "مراجعة التقرير", isArabic = true)
        val actions = notification.actions
        assertEquals(2, actions.size)
        assertEquals("تم", actions[0].title.toString())
        assertEquals("أجل 15 دقيقة", actions[1].title.toString())
        // Dismissible by hand, and it does not sit there for ever.
        assertEquals(0, notification.flags and android.app.Notification.FLAG_ONGOING_EVENT)
        assertTrue(notification.flags and android.app.Notification.FLAG_AUTO_CANCEL != 0)
    }

    @Test
    fun snoozingTwiceQueuesTwoRemindersAndSaysItWillComeBack() {
        storeTask()
        val before = System.currentTimeMillis()
        snooze()
        snooze()
        val queued = TaskSnoozeStore.pending(context, taskId)
        assertEquals(2, queued.size)
        assertTrue(queued[0] in (before + 15 * 60_000L)..(before + 16 * 60_000L))
        assertTrue(queued[1] in (queued[0] + 15 * 60_000L)..(queued[0] + 16 * 60_000L))
        // Both are real alarms, so both survive the app being killed.
        assertTrue(alarms().containsAll(queued))

        val posted = shadowOf(manager()).getNotification(taskId.hashCode())
        assertNotNull(posted)
        val text = posted.extras.getCharSequence("android.text").toString()
        assertEquals("سنذكّرك بعد 15 دقيقة", text)
        // The entry itself has not moved.
        val task = runBlocking { db.taskDao().getTaskById(taskId) }
        assertEquals("09:00", task?.dueTime)
        assertEquals(false, task?.isCompleted)
    }

    @Test
    fun doneFinishesTheEntryAndTakesEveryReminderWithIt() {
        storeTask()
        snooze()
        assertEquals(1, TaskSnoozeStore.pending(context, taskId).size)

        done()
        await("the entry to be completed") {
            runBlocking { db.taskDao().getTaskById(taskId) }?.isCompleted == true
        }
        await("the notification to go") {
            shadowOf(manager()).getNotification(taskId.hashCode()) == null
        }
        assertTrue(TaskSnoozeStore.pending(context, taskId).isEmpty())
        assertTrue(alarms().none { it > System.currentTimeMillis() + 60_000L })
    }

    @Test
    fun aSnoozeThatFiresAfterTheEntryIsFinishedDoesNothing() {
        storeTask(completed = true)
        fireSnooze(System.currentTimeMillis() + 15 * 60_000L)
        Thread.sleep(300)
        assertNull(shadowOf(manager()).getNotification(taskId.hashCode()))
    }

    @Test
    fun aSnoozeThatFiresAfterTheEntryIsDeletedDoesNothing() {
        fireSnooze(System.currentTimeMillis() + 15 * 60_000L)
        Thread.sleep(300)
        assertNull(shadowOf(manager()).getNotification(taskId.hashCode()))
    }

    @Test
    fun aSnoozeThatFiresForALiveEntryShowsTheReminderAgain() {
        storeTask()
        fireSnooze(System.currentTimeMillis() + 15 * 60_000L)
        await("the reminder to come back") {
            shadowOf(manager()).getNotification(taskId.hashCode()) != null
        }
        val posted = shadowOf(manager()).getNotification(taskId.hashCode())
        assertEquals("حان وقت هذه المهمة الآن", posted.extras.getCharSequence("android.text").toString())
        assertEquals(2, posted.actions.size)
    }
}
