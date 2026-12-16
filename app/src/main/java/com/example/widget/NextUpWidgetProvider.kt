package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.R

/**
 * The home-screen widget: the next thing coming, and one tap into its day.
 *
 * It never ticks on its own. It repaints when the app changes something, when a reminder fires,
 * on a fifteen-minute background pass, and after a reboot, so it does not wake the device for a
 * clock that only needs to be right to the minute.
 */
class NextUpWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val content = WidgetRefresh.currentContent(context)
        for (id in ids) {
            manager.updateAppWidget(id, WidgetRenderer.build(context, content))
        }
        WidgetRefresh.schedule(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // A reboot, a locale change or a first placement: repaint rather than sit blank.
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCALE_CHANGED,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> WidgetRefresh.refresh(context)
        }
    }

    companion object {
        /** Every widget on the home screen, repainted with what the database says now. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextUpWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val content = WidgetRefresh.currentContent(context)
            for (id in ids) {
                manager.updateAppWidget(id, WidgetRenderer.build(context, content))
            }
        }
    }
}

/** Turns what the widget should say into the view the launcher draws. */
object WidgetRenderer {

    fun build(context: Context, content: WidgetContent): android.widget.RemoteViews {
        val views = android.widget.RemoteViews(context.packageName, R.layout.widget_next_up)
        views.setTextViewText(R.id.widget_time, content.timeText)
        views.setTextViewText(R.id.widget_title, content.titleText)
        views.setTextViewText(R.id.widget_line, content.lineText)
        // One line each, ellipsised rather than wrapped, whatever the launcher's own text size.
        for (id in intArrayOf(R.id.widget_time, R.id.widget_title, R.id.widget_line)) {
            views.setInt(id, "setMaxLines", 1)
        }

        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_WIDGET_DAY, content.day)
        }
        val pending = PendingIntent.getActivity(
            context,
            1000,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pending)
        return views
    }
}
