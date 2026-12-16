package com.example.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.LifeManagerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            HabitNotificationScheduler.createNotificationChannel(context)
            TaskNotificationScheduler.createNotificationChannel(context)

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = LifeManagerDatabase.getDatabase(context)
                    val habits = db.habitDao().getAllHabits().first()
                    for (habit in habits) {
                        if (habit.notificationEnabled) {
                            HabitNotificationScheduler.scheduleHabit(context, habit)
                        }
                    }
                } catch (_: Exception) {
                }

                // Task alarms are rebuilt from the database as well, so a reboot does not lose them.
                TaskNotificationScheduler.rescheduleAll(context)
                // The widget repaints itself after a reboot rather than sitting blank, and its
                // fifteen-minute pass is put back.
                com.example.widget.WidgetRefresh.refresh(context)
                com.example.widget.WidgetRefresh.schedule(context)
            }
        }
    }
}
