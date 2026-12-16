package com.example.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.LifeManagerDatabase
import com.example.data.local.TaskEntity
import com.example.util.DateTimeUtils
import java.util.Calendar

/**
 * One alarm per task that has a due date and a due time the app can read.
 *
 * Tasks used to have no reminder at all, even though every task carries a date and a time.
 * The alarm is set for the due moment itself and fires once; a recurring task gets its own
 * alarm when the next occurrence is created.
 */
object TaskNotificationScheduler {

    const val CHANNEL_ID = "tasks_due_channel"
    private const val CHANNEL_NAME = "Task Reminders"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders for tasks that have a due time"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** The moment a task is due, or null when it has no readable due time. */
    fun dueAtMillis(task: TaskEntity): Long? {
        val parsed = DateTimeUtils.parseHourMinute(task.dueTime) ?: return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getStartOfDay(task.dueDate)
            set(Calendar.HOUR_OF_DAY, parsed.first)
            set(Calendar.MINUTE, parsed.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun scheduleTask(context: Context, task: TaskEntity) {
        if (task.isCompleted) {
            cancelTask(context, task.id)
            return
        }
        val triggerAt = dueAtMillis(task) ?: run {
            cancelTask(context, task.id)
            return
        }
        // A due time that already passed is not worth an alarm.
        if (triggerAt <= System.currentTimeMillis()) {
            cancelTask(context, task.id)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(TaskReminderNotifier.EXTRA_TASK_ID, task.id)
            putExtra(TaskReminderNotifier.EXTRA_TASK_TITLE, task.title)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            task.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } catch (_: SecurityException) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    /** One reminder, pushed to [at]. The entry's own time is never touched. */
    fun scheduleSnooze(context: Context, taskId: String, at: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TaskReminderReceiver::class.java).apply {
            putExtra(TaskReminderNotifier.EXTRA_TASK_ID, taskId)
            putExtra(TaskReminderNotifier.EXTRA_SNOOZE_AT, at)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(taskId, at),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
        } catch (_: SecurityException) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, at, pendingIntent)
        }
    }

    /** Every snooze queued for a task, so completing it leaves nothing behind. */
    fun cancelSnoozes(context: Context, taskId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (at in TaskSnoozeStore.pending(context, taskId)) {
            val intent = Intent(context, TaskReminderReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                snoozeRequestCode(taskId, at),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    /** One request code per queued snooze, so two of them can be waiting at once. */
    fun snoozeRequestCode(taskId: String, at: Long): Int = (taskId + "@" + at).hashCode()

    fun cancelTask(context: Context, taskId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, TaskReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    /**
     * Rebuilds every task alarm from the database: tasks that were edited, completed or
     * deleted elsewhere (including a sync from another device) end up correct.
     */
    suspend fun rescheduleAll(context: Context) {
        try {
            createNotificationChannel(context)
            val tasks = LifeManagerDatabase.getDatabase(context).taskDao().getAllTasksSync()
            for (task in tasks) {
                scheduleTask(context, task)
            }
        } catch (_: Exception) {
        }
    }
}
