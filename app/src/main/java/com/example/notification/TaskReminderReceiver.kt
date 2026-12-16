package com.example.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.LifeManagerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Shows the reminder for a task whose due time, or whose snooze, has arrived.
 *
 * The database is the judge, not the alarm: an entry that was completed or deleted in the
 * meantime is never brought back by a reminder that was queued before that happened.
 */
class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskReminderNotifier.EXTRA_TASK_ID) ?: return
        val fallbackTitle = intent.getStringExtra(TaskReminderNotifier.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "مهمة مستحقة"
        val snoozedAt = intent.getLongExtra(TaskReminderNotifier.EXTRA_SNOOZE_AT, -1L)
            .takeIf { it > 0L }
        val appContext = context.applicationContext
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val task = LifeManagerDatabase.getDatabase(appContext).taskDao().getTaskById(taskId)
                if (snoozedAt != null) {
                    // This snooze is spent whether or not the reminder still has something to say.
                    TaskSnoozeStore.remove(appContext, taskId, snoozedAt)
                }
                if (task == null || task.isCompleted) {
                    TaskReminderNotifier.cancel(appContext, taskId)
                    return@launch
                }
                TaskReminderNotifier.post(
                    context = appContext,
                    taskId = taskId,
                    title = task.title.ifBlank { fallbackTitle },
                    isArabic = com.example.settings.AppSettings(appContext).isArabic
                )
                // A reminder firing is news to the widget too: what is coming has changed.
                com.example.widget.WidgetRefresh.refresh(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}
