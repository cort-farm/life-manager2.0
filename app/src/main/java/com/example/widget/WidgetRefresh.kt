package com.example.widget

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.data.local.LifeManagerDatabase
import com.example.settings.AppSettings
import com.example.util.DateTimeUtils
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking

/**
 * Keeps the widget honest without a ticking timer: it repaints when something changes, and on a
 * fifteen-minute background pass, which the system batches and runs without waking the device.
 */
object WidgetRefresh {

    private const val WORK_NAME = "next_up_widget_refresh"

    /** What the widget should say right now, read from the database. */
    fun currentContent(context: Context, now: Long = System.currentTimeMillis()): WidgetContent {
        val isArabic = AppSettings(context).isArabic
        val entries = try {
            val tasks = runBlocking {
                LifeManagerDatabase.getDatabase(context).taskDao().getAllTasksSync()
            }
            tasks.mapNotNull { task ->
                val minutes = DateTimeUtils.parseHourMinute(task.dueTime) ?: return@mapNotNull null
                WidgetNext.Entry(
                    id = task.id,
                    title = task.title,
                    dayStart = DateTimeUtils.getStartOfDay(task.dueDate),
                    startMinutes = minutes.first * 60 + minutes.second,
                    durationMinutes = task.durationMinutes,
                    isCompleted = task.isCompleted
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        return WidgetNext.of(
            entries = entries,
            now = now,
            nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE),
            isArabic = isArabic
        )
    }

    /** Repaint every widget from the database. Safe to call often. */
    fun refresh(context: Context) {
        NextUpWidgetProvider.updateAll(context)
    }

    /** One fifteen-minute pass, kept single so the app never stacks these up. */
    fun schedule(context: Context) {
        try {
            val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } catch (_: Exception) {
        }
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        } catch (_: Exception) {
        }
    }
}

/** The background pass: read the database, repaint the widget, go back to sleep. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        WidgetRefresh.refresh(applicationContext)
        return Result.success()
    }
}
