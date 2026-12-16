package com.example.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.LifeManagerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The two things the reminder can do without the app being open.
 *
 * Done marks the entry complete the way the checkbox does, and takes every reminder for it with
 * it: the alarm, the queued snoozes and the notification itself. Snooze moves only the reminder,
 * queues the next one fifteen minutes after the last queued one, and leaves the entry's time on
 * the grid alone.
 */
class TaskActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(TaskReminderNotifier.EXTRA_TASK_ID) ?: return
        val title = intent.getStringExtra(TaskReminderNotifier.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "مهمة مستحقة"
        val appContext = context.applicationContext

        when (intent.action) {
            TaskReminderNotifier.ACTION_DONE -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val now = System.currentTimeMillis()
                        LifeManagerDatabase.getDatabase(appContext).taskDao()
                            .updateTaskCompletion(taskId, true, now, now)
                        // Nothing about this entry should come back.
                        TaskNotificationScheduler.cancelTask(appContext, taskId)
                        TaskNotificationScheduler.cancelSnoozes(appContext, taskId)
                        TaskSnoozeStore.clear(appContext, taskId)
                        TaskReminderNotifier.cancel(appContext, taskId)
                        com.example.widget.WidgetRefresh.refresh(appContext)
                    } finally {
                        pending.finish()
                    }
                }
            }

            TaskReminderNotifier.ACTION_SNOOZE -> {
                val now = System.currentTimeMillis()
                val at = TaskSnoozeStore.nextAt(appContext, taskId, now)
                TaskSnoozeStore.add(appContext, taskId, at)
                TaskNotificationScheduler.scheduleSnooze(appContext, taskId, at)
                // The reminder stays where it is, saying when it will come back.
                TaskReminderNotifier.post(appContext, taskId, title, snoozeAt = at)
            }
        }
    }
}
