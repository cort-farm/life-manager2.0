package com.example

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.widget.WidgetNext
import com.example.widget.WidgetRenderer
import com.example.widget.WidgetContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

/**
 * What the widget says: the next thing coming, how far away it is, and what it says when the day
 * has nothing left. The second half renders the widget's own layout, so the text, the direction
 * and the background are checked on the view the launcher would draw.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class WidgetNextTest {

    private fun dayStart(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val now = 1_700_000_000_000L
    private val today = dayStart(now)
    private val tomorrow = today + 24 * 60 * 60 * 1000L

    private fun entry(
        id: String,
        start: Int,
        duration: Int = 30,
        completed: Boolean = false,
        day: Long = today
    ) = WidgetNext.Entry(
        id = id,
        title = "عنوان $id",
        dayStart = day,
        startMinutes = start,
        durationMinutes = duration,
        isCompleted = completed
    )

    @Test
    fun theNextEntryIsTheSoonestOneStillToCome() {
        val content = WidgetNext.of(
            entries = listOf(entry("late", 15 * 60), entry("soon", 10 * 60 + 30), entry("early", 9 * 60)),
            now = now,
            nowMinutes = 10 * 60,
            isArabic = true
        )
        assertEquals("soon", content.taskId)
        assertEquals("10:30", content.timeText)
        assertEquals("بعد 30 د", content.lineText)
        assertTrue(content.hasNext)
    }

    @Test
    fun aRunningEntrySaysNow() {
        val content = WidgetNext.of(
            entries = listOf(entry("running", 10 * 60, duration = 60)),
            now = now,
            nowMinutes = 10 * 60 + 25,
            isArabic = true
        )
        assertEquals("running", content.taskId)
        assertEquals("دلوقتي", content.lineText)
    }

    @Test
    fun anEntryThatEndedAndACompletedOneAreBothSkipped() {
        val content = WidgetNext.of(
            entries = listOf(
                entry("ended", 8 * 60, duration = 30),
                entry("done", 11 * 60, completed = true),
                entry("next", 12 * 60)
            ),
            now = now,
            nowMinutes = 10 * 60,
            isArabic = true
        )
        assertEquals("next", content.taskId)
        assertEquals("بعد 120 د", content.lineText)
    }

    @Test
    fun tomorrowsEntryIsNotTodaysNews() {
        val content = WidgetNext.of(
            entries = listOf(entry("tomorrow", 9 * 60, day = tomorrow)),
            now = now,
            nowMinutes = 20 * 60,
            isArabic = true
        )
        assertFalse(content.hasNext)
        assertNull(content.taskId)
        assertEquals("مفيش حاجة جاية", content.titleText)
        assertEquals(today, content.day)
        // A widget with nothing to say still says which day it is.
        assertTrue(content.timeText.isNotBlank())
        assertTrue(content.timeText != "مفيش حاجة جاية")
    }

    @Test
    fun aTimeIsWrittenTheWayTheGridWritesIt() {
        assertEquals("09:05", WidgetNext.clock(9 * 60 + 5))
        assertEquals("00:00", WidgetNext.clock(0))
        assertEquals("23:59", WidgetNext.clock(24 * 60 - 1))
    }

    @Test
    fun theWidgetDrawsTheContentRightToLeftOnTheAppsLightSurface() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val content = WidgetNext.of(
            entries = listOf(entry("next", 10 * 60 + 30)),
            now = now,
            nowMinutes = 10 * 60,
            isArabic = true
        )
        val view = WidgetRenderer.build(context, content)
            .apply(context, FrameLayout(context)) as ViewGroup

        val root = view.findViewById<LinearLayout>(R.id.widget_root)
        val title = view.findViewById<TextView>(R.id.widget_title)
        // Right-aligned in its own right, so it stays right-aligned whatever direction the
        // launcher hands the widget.
        assertEquals(Gravity.RIGHT, title.gravity and Gravity.RIGHT)
        assertEquals(Gravity.RIGHT, view.findViewById<TextView>(R.id.widget_time).gravity and Gravity.RIGHT)
        assertEquals("عنوان next", title.text.toString())
        // One line with an ellipsis: the layout says so and the renderer sets it again, so a
        // launcher's own text size cannot make the title wrap.
        assertEquals(android.text.TextUtils.TruncateAt.END, title.ellipsize)
        assertEquals("10:30", view.findViewById<TextView>(R.id.widget_time).text.toString())
        assertEquals("بعد 30 د", view.findViewById<TextView>(R.id.widget_line).text.toString())
        // The app's light surface, not a dark card of the widget's own.
        val background = root.background
        assertTrue(background is android.graphics.drawable.GradientDrawable)
        assertEquals(
            0xFFFBFAF6.toInt(),
            (background as android.graphics.drawable.GradientDrawable).color?.defaultColor
        )
    }

    /** Draws the widget's own layout, so its pixels can be looked at without a home screen. */
    @Test
    fun theWidgetLayoutRendersAsAWidgetWould() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val content = WidgetNext.of(
            entries = listOf(entry("next", 10 * 60 + 30)),
            now = now,
            nowMinutes = 10 * 60,
            isArabic = true
        )
        drawWidget(context, content, "33-widget-next")
        drawWidget(
            context,
            WidgetContent(today, null, WidgetNext.dateText(today, true), "مفيش حاجة جاية", ""),
            "34-widget-empty"
        )
    }

    private fun drawWidget(context: Context, content: WidgetContent, name: String) {
        val view = WidgetRenderer.build(context, content)
            .apply(context, FrameLayout(context)) as ViewGroup
        val density = context.resources.displayMetrics.density
        val width = (300 * density).toInt()
        val height = (120 * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val file = java.io.File("/tmp/calendar-visuals/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun aWidgetWithNothingComingShowsTheDateAndTheQuietLine() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val content = WidgetContent(
            day = today,
            taskId = null,
            timeText = "الخميس 16 نوفمبر",
            titleText = "مفيش حاجة جاية",
            lineText = ""
        )
        val view = WidgetRenderer.build(context, content)
            .apply(context, FrameLayout(context)) as ViewGroup
        assertEquals("الخميس 16 نوفمبر", view.findViewById<TextView>(R.id.widget_time).text.toString())
        assertEquals("مفيش حاجة جاية", view.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("", view.findViewById<TextView>(R.id.widget_line).text.toString())
    }
}
