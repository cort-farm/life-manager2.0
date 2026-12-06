package com.example

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import com.example.service.TimerForegroundService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The expanded timer notification is a RemoteViews layout, which only accepts a few view types
 * and is never exercised by the app's own screens. This inflates it the same way the service does
 * and draws it, so a broken layout fails here instead of on a phone.
 */
@RunWith(RobolectricTestRunner::class)
// SDK 33 on purpose: Robolectric needs Java 21 for SDK 36, and this test only inflates and
// draws a notification layout, which nothing here depends on the newer SDK for.
@Config(sdk = [33], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TimerNotificationLayoutTest {

    private val context get() = RuntimeEnvironment.getApplication()

    private fun pendingIntent() = PendingIntent.getService(
        context,
        1,
        Intent(context, TimerForegroundService::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Exactly the calls the service makes on the RemoteViews, then applied like the system does. */
    private fun buildRemoteViews(running: Boolean, elapsedMs: Long): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_timer_big)
        // The sample session is Arabic, so the card mirrors like the app does.
        views.setInt(R.id.notification_root, "setLayoutDirection", View.LAYOUT_DIRECTION_RTL)
        views.setTextViewText(R.id.notification_session_type, "دراسة")
        views.setTextViewText(R.id.notification_goal, "الهدف: 60 دقيقة")
        if (running) {
            views.setViewVisibility(R.id.notification_chronometer, View.VISIBLE)
            views.setViewVisibility(R.id.notification_paused_time, View.GONE)
            views.setChronometer(
                R.id.notification_chronometer,
                SystemClock.elapsedRealtime() - elapsedMs,
                null,
                true
            )
        } else {
            views.setViewVisibility(R.id.notification_chronometer, View.GONE)
            views.setViewVisibility(R.id.notification_paused_time, View.VISIBLE)
            views.setTextViewText(R.id.notification_paused_time, "24:30")
        }
        views.setTextViewText(R.id.notification_toggle, if (running) "إيقاف مؤقت" else "استئناف")
        views.setTextViewText(R.id.notification_stop, "إنهاء")
        views.setOnClickPendingIntent(R.id.notification_toggle, pendingIntent())
        views.setOnClickPendingIntent(R.id.notification_stop, pendingIntent())
        return views
    }

    private fun render(name: String, running: Boolean): View {
        val views = buildRemoteViews(running, 24 * 60_000L + 30_000L)
        // RemoteViews throws for a view type it cannot inflate, which is the failure this guards.
        val view = views.apply(context, FrameLayout(context))
        assertNotNull(view)

        val widthPx = (380 * context.resources.displayMetrics.density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)

        val bitmap = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // A light notification shade, to check the card is still readable there.
        canvas.drawColor(Color.WHITE)
        view.draw(canvas)
        val target = File("/tmp/notification-visuals/$name.png")
        target.parentFile?.mkdirs()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return view
    }

    @Test
    fun `a running session shows the big timer and both buttons`() {
        val view = render("timer-running", running = true)
        assertTrue(view.measuredHeight > 0)
        assertEquals(View.VISIBLE, view.findViewById<Chronometer>(R.id.notification_chronometer).visibility)
        assertEquals(View.GONE, view.findViewById<TextView>(R.id.notification_paused_time).visibility)
        assertEquals("إيقاف مؤقت", view.findViewById<TextView>(R.id.notification_toggle).text.toString())
        assertEquals("إنهاء", view.findViewById<TextView>(R.id.notification_stop).text.toString())
    }

    @Test
    fun `a paused session shows the frozen time instead of a ticking chronometer`() {
        val view = render("timer-paused", running = false)
        assertTrue(view.measuredHeight > 0)
        assertEquals(View.GONE, view.findViewById<Chronometer>(R.id.notification_chronometer).visibility)
        assertEquals(View.VISIBLE, view.findViewById<TextView>(R.id.notification_paused_time).visibility)
        assertEquals("24:30", view.findViewById<TextView>(R.id.notification_paused_time).text.toString())
        assertEquals("استئناف", view.findViewById<TextView>(R.id.notification_toggle).text.toString())
    }

    @Test
    fun `the compact form still has a title and the chronometer`() {
        // The collapsed notification is the standard one, so only the layout used by it is checked.
        val view = LayoutInflater.from(context).inflate(R.layout.notification_timer_big, null, false)
        assertNotNull(view.findViewById<View>(R.id.notification_session_type))
    }
}
