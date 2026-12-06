package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppContainer
import com.example.settings.AppSettings
import com.example.ui.timer.FocusSession
import com.example.ui.timer.SessionType

/**
 * Keeps a running focus session alive while the app is in the background and shows it in an
 * ongoing notification with a live chronometer and pause / resume / stop actions.
 *
 * The session itself is stored by [com.example.ui.timer.TimerSessionManager], never here, so the
 * service can be killed and restarted without losing a second: it reads the stored session back
 * and redraws the notification from it.
 */
class TimerForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // The service can be recreated on its own (for example after the process was killed),
        // so it makes sure the shared container is ready before reading the session.
        runCatching { AppContainer.initialize(applicationContext) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> {
                manager()?.togglePauseFromNotification()
                showNotification()
            }
            ACTION_STOP -> {
                manager()?.finishFromNotification()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            // ACTION_UPDATE, or the system restarting the service with no intent at all:
            // draw the notification from whatever session is stored.
            else -> showNotification()
        }
        // If the OS kills the process mid-session, the service comes back and restores from storage.
        return START_STICKY
    }

    private fun manager() = runCatching { AppContainer.timerSessionManager }.getOrNull()

    private fun showNotification() {
        val session = manager()?.state?.value
        if (session == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val notification = buildNotification(session)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(session: FocusSession): Notification {
        val isArabic = AppSettings(this).isArabic
        val typeLabel = SessionType.values()
            .firstOrNull { it.name == session.typeName }
            ?.let { if (isArabic) it.titleAr else it.titleEn }
            ?: session.typeName
        val elapsed = session.elapsedMs(System.currentTimeMillis())

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, TimerForegroundService::class.java).apply {
            action = ACTION_TOGGLE
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TimerForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isArabic) "جلسة $typeLabel" else "$typeLabel session"
        val goalText = if (session.goalMinutes > 0) {
            if (isArabic) "الهدف: ${session.goalMinutes} دقيقة" else "Goal: ${session.goalMinutes} min"
        } else ""
        val pausedText = if (isArabic) "متوقف مؤقتاً" else "Paused"
        val toggleLabel = if (session.isRunning) {
            if (isArabic) "إيقاف مؤقت" else "Pause"
        } else {
            if (isArabic) "استئناف" else "Resume"
        }
        val stopLabel = if (isArabic) "إنهاء" else "Stop"
        val stateText = when {
            session.isRunning -> goalText
            goalText.isBlank() -> pausedText
            else -> "$pausedText · $goalText"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_logo)
            .setContentTitle(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, stopLabel, stopPending)
            // The expanded form: a big live timer with the same two buttons.
            .setCustomBigContentView(
                buildBigView(
                    session = session,
                    isArabic = isArabic,
                    typeLabel = typeLabel,
                    stateText = stateText,
                    toggleLabel = toggleLabel,
                    stopLabel = stopLabel,
                    togglePending = togglePending,
                    stopPending = stopPending
                )
            )

        if (session.isRunning) {
            // The chronometer counts up from the real elapsed time, so it matches the screen
            // and keeps ticking even while the app is not running.
            builder.setContentText(goalText)
                .setUsesChronometer(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() - elapsed)
        } else {
            builder.setContentText(stateText)
                .setUsesChronometer(false)
                .setShowWhen(false)
                .setSubText(formatElapsed(elapsed))
        }
        return builder.build()
    }

    /**
     * The expanded notification: a large live timer, the session type, and the pause/resume and
     * stop buttons. The chronometer is a real Chronometer view, so it keeps ticking inside the
     * system shade without the app waking up.
     */
    private fun buildBigView(
        session: FocusSession,
        isArabic: Boolean,
        typeLabel: String,
        stateText: String,
        toggleLabel: String,
        stopLabel: String,
        togglePending: PendingIntent,
        stopPending: PendingIntent
    ): RemoteViews {
        val views = RemoteViews(packageName, R.layout.notification_timer_big)
        val elapsed = session.elapsedMs(System.currentTimeMillis())

        // The card follows the app's language, so an Arabic session reads right to left like the app.
        // RemoteViews has no public layout-direction call, so it goes through the view's own setter.
        if (isArabic) {
            views.setInt(R.id.notification_root, "setLayoutDirection", View.LAYOUT_DIRECTION_RTL)
        }

        views.setTextViewText(R.id.notification_session_type, typeLabel)
        views.setTextViewText(R.id.notification_goal, stateText)

        if (session.isRunning) {
            views.setViewVisibility(R.id.notification_chronometer, View.VISIBLE)
            views.setViewVisibility(R.id.notification_paused_time, View.GONE)
            // A Chronometer counts from elapsedRealtime, so its base is now minus the elapsed time.
            views.setChronometer(
                R.id.notification_chronometer,
                SystemClock.elapsedRealtime() - elapsed,
                null,
                true
            )
        } else {
            // A stopped Chronometer would show the wrong number, so a paused session shows a
            // plain text time that simply stays where it was paused.
            views.setViewVisibility(R.id.notification_chronometer, View.GONE)
            views.setViewVisibility(R.id.notification_paused_time, View.VISIBLE)
            views.setTextViewText(R.id.notification_paused_time, formatElapsed(elapsed))
        }

        views.setTextViewText(R.id.notification_toggle, toggleLabel)
        views.setTextViewText(R.id.notification_stop, stopLabel)
        views.setOnClickPendingIntent(R.id.notification_toggle, togglePending)
        views.setOnClickPendingIntent(R.id.notification_stop, stopPending)
        return views
    }

    private fun formatElapsed(ms: Long): String {
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Focus timer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows the running focus session"
                setShowBadge(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "timer_foreground_channel"
        private const val NOTIFICATION_ID = 4301

        private const val ACTION_UPDATE = "com.example.action.TIMER_UPDATE"
        private const val ACTION_TOGGLE = "com.example.action.TIMER_TOGGLE"
        private const val ACTION_STOP = "com.example.action.TIMER_STOP"

        /** Starts the service, or refreshes its notification from the stored session. */
        fun update(context: Context) {
            try {
                val intent = Intent(context, TimerForegroundService::class.java).apply {
                    action = ACTION_UPDATE
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // A restricted start must never crash the timer; the session is already saved.
            }
        }

        /** Stops the service and removes the notification. The session is already cleared by the manager. */
        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, TimerForegroundService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
