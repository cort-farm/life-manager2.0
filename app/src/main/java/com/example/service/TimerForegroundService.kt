package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Keeps a running focus session alive while the app is in the background.
 *
 * The timer state itself still lives in the screen, but the foreground service keeps the
 * process alive and shows the running clock in the notification, so switching apps or locking
 * the phone no longer loses the session.
 */
class TimerForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForeground(NOTIFICATION_ID, buildNotification(intent, running = true))
            }
            ACTION_PAUSE -> {
                startForeground(NOTIFICATION_ID, buildNotification(intent, running = false))
            }
            ACTION_RESUME -> {
                startForeground(NOTIFICATION_ID, buildNotification(intent, running = true))
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(intent: Intent, running: Boolean): Notification {
        val typeName = intent.getStringExtra(EXTRA_TYPE_NAME).orEmpty()
        val goalMinutes = intent.getLongExtra(EXTRA_GOAL_MINUTES, 0L)
        // Chronometer counts from this base, so the clock in the notification matches the timer.
        val base = SystemClock.elapsedRealtime() - intent.getLongExtra(EXTRA_ELAPSED_MS, 0L)

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TimerForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            typeName.isBlank() -> "جلسة تركيز"
            running -> "جلسة $typeName جارية"
            else -> "جلسة $typeName متوقفة مؤقتاً"
        }
        val goalText = if (goalMinutes > 0) "الهدف: $goalMinutes دقيقة" else ""

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(goalText)
            .setOngoing(running)
            .setOnlyAlertOnce(true)
            .setShowWhen(running)
            .setWhen(System.currentTimeMillis() - (SystemClock.elapsedRealtime() - base))
            .setUsesChronometer(running)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "إنهاء", stopPending)
            .build()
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
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "timer_foreground_channel"
        private const val NOTIFICATION_ID = 4301

        private const val ACTION_START = "com.example.action.TIMER_START"
        private const val ACTION_PAUSE = "com.example.action.TIMER_PAUSE"
        private const val ACTION_RESUME = "com.example.action.TIMER_RESUME"
        private const val ACTION_STOP = "com.example.action.TIMER_STOP"

        private const val EXTRA_TYPE_NAME = "type_name"
        private const val EXTRA_GOAL_MINUTES = "goal_minutes"
        private const val EXTRA_ELAPSED_MS = "elapsed_ms"

        /** Starts (or updates) the foreground service for a running session. */
        fun start(context: Context, typeName: String, goalMinutes: Long, elapsedMs: Long) {
            send(context, ACTION_START, typeName, goalMinutes, elapsedMs)
        }

        fun pause(context: Context, typeName: String, goalMinutes: Long, elapsedMs: Long) {
            send(context, ACTION_PAUSE, typeName, goalMinutes, elapsedMs)
        }

        fun resume(context: Context, typeName: String, goalMinutes: Long, elapsedMs: Long) {
            send(context, ACTION_RESUME, typeName, goalMinutes, elapsedMs)
        }

        /** Removes the notification and lets the process sleep again. */
        fun stop(context: Context) {
            try {
                val intent = Intent(context, TimerForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        private fun send(
            context: Context,
            action: String,
            typeName: String,
            goalMinutes: Long,
            elapsedMs: Long
        ) {
            try {
                val intent = Intent(context, TimerForegroundService::class.java).apply {
                    this.action = action
                    putExtra(EXTRA_TYPE_NAME, typeName)
                    putExtra(EXTRA_GOAL_MINUTES, goalMinutes)
                    putExtra(EXTRA_ELAPSED_MS, elapsedMs)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // A missing permission or a restricted start must not crash the timer screen.
            }
        }
    }
}
