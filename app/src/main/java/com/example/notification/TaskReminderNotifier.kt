package com.example.notification

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * The reminder itself: the entry's title, and two things he can do without opening the app.
 * Completing it from here is the same act as the checkbox in the app; snoozing only moves the
 * reminder, never the entry on the grid.
 */
object TaskReminderNotifier {

    const val EXTRA_TASK_ID = "task_id"
    const val EXTRA_TASK_TITLE = "task_title"
    const val EXTRA_SNOOZE_AT = "snooze_at"

    const val ACTION_DONE = "com.example.notification.TASK_DONE"
    const val ACTION_SNOOZE = "com.example.notification.TASK_SNOOZE"

    fun doneLabel(isArabic: Boolean) = if (isArabic) "تم" else "Done"
    fun snoozeLabel(isArabic: Boolean) =
        if (isArabic) "أجل ${TaskSnoozeStore.SNOOZE_MINUTES} دقيقة" else "Snooze ${TaskSnoozeStore.SNOOZE_MINUTES} min"

    /** What the reminder says when it is due, and after it has been put off. */
    fun bodyText(isArabic: Boolean, snoozeAt: Long?): String = when {
        snoozeAt == null -> if (isArabic) "حان وقت هذه المهمة الآن" else "This task is due now"
        else -> if (isArabic) {
            "سنذكّرك بعد ${TaskSnoozeStore.SNOOZE_MINUTES} دقيقة"
        } else {
            "We will remind you in ${TaskSnoozeStore.SNOOZE_MINUTES} minutes"
        }
    }

    private fun action(
        context: Context,
        action: String,
        taskId: String,
        title: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, TaskActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, title)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun build(
        context: Context,
        taskId: String,
        title: String,
        isArabic: Boolean = true,
        snoozeAt: Long? = null
    ): Notification {
        TaskNotificationScheduler.createNotificationChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            taskId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = bodyText(isArabic, snoozeAt)
        return NotificationCompat.Builder(context, TaskNotificationScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(
                0,
                doneLabel(isArabic),
                action(context, ACTION_DONE, taskId, title, taskId.hashCode() + 1)
            )
            .addAction(
                0,
                snoozeLabel(isArabic),
                action(context, ACTION_SNOOZE, taskId, title, taskId.hashCode() + 2)
            )
            .build()
    }

    fun post(context: Context, taskId: String, title: String, isArabic: Boolean = true, snoozeAt: Long? = null) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(taskId.hashCode(), build(context, taskId, title, isArabic, snoozeAt))
    }

    fun cancel(context: Context, taskId: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(taskId.hashCode())
    }
}
