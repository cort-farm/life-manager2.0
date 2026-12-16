package com.example.ui.calendar

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Task
import com.example.ui.tasks.durationLabel
import com.example.util.DateTimeUtils
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The one time scale the week grid and the day timeline both draw on.
 *
 * They used to be two different pictures of the same day: seven tall boxes with chips stacked in
 * them for the week, and a 24-hour strip for the day. Now both are the same hour grid, so an hour
 * is the same size wherever he looks and switching between them changes nothing but the width.
 */
object TimeGrid {

    const val HOURS_IN_DAY = 24

    /** One hour on screen. Tall enough for a half-hour block to still show a line of text. */
    val HOUR_HEIGHT: Dp = 54.dp

    /** The column of hour labels. Shared by the whole week, not repeated per day. */
    val GUTTER_WIDTH: Dp = 44.dp

    /** The widest the hour labels may grow: past this they would wrap or crowd the grid. */
    const val GUTTER_MAX_FONT_SCALE = 1.3f

    /** A block never gets shorter than this, or a 15-minute task would be a line. */
    val MIN_BLOCK_HEIGHT: Dp = 16.dp

    /** One line of the "باقي 25 د" count, reserved under a day block's title. */
    val REMAINING_LINE_HEIGHT: Dp = 15.dp

    /** The row of untimed entries above the week's hours. It keeps its height even when empty. */
    val UNTIMED_STRIP_HEIGHT: Dp = 64.dp

    /** How far a tapped or dragged point snaps, so a time is always a readable one. */
    const val SNAP_MINUTES = 15

    val totalHeight: Dp get() = HOUR_HEIGHT * HOURS_IN_DAY

    /** Where a task starting at [startMinutes] sits, measured from midnight. */
    fun topFor(startMinutes: Int): Dp = HOUR_HEIGHT * (startMinutes / 60f)

    /** How tall a task of [durationMinutes] is: the height of the block is the length of it. */
    fun heightFor(durationMinutes: Int): Dp =
        (HOUR_HEIGHT * (durationMinutes / 60f)).coerceAtLeast(MIN_BLOCK_HEIGHT)

    /** Minutes past midnight right now, in the phone's own time zone. */
    fun nowMinutes(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    /**
     * The hour the grid opens at. Midnight is never the interesting part of a day, so a grid that
     * contains today opens just above the current time and any other week opens at the morning.
     */
    fun initialScrollHour(todayVisible: Boolean): Int {
        if (!todayVisible) return 8
        val now = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return (now - 1).coerceIn(0, HOURS_IN_DAY - 4)
    }

    /** "09:30" from minutes past midnight. Latin digits, like the rest of the app. */
    fun formatHourMinute(minutes: Int): String {
        val h = (minutes / 60).coerceIn(0, HOURS_IN_DAY - 1)
        val m = (minutes % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    /** The next quarter hour after [nowMinutes]: the first slot that is still ahead of him. */
    fun nextQuarterHour(nowMinutes: Int): Int {
        val rounded = ((nowMinutes / SNAP_MINUTES) + 1) * SNAP_MINUTES
        return rounded.coerceIn(SNAP_MINUTES, HOURS_IN_DAY * 60 - SNAP_MINUTES)
    }

    /** The nearest quarter hour, so a dragged or tapped time is one he could have picked. */
    fun snapMinutes(minutes: Int): Int {
        val rounded = ((minutes + SNAP_MINUTES / 2) / SNAP_MINUTES) * SNAP_MINUTES
        return rounded.coerceIn(0, HOURS_IN_DAY * 60 - SNAP_MINUTES)
    }

    /** The time a tap at [y] inside a grid [gridHeight] pixels tall means, snapped. */
    fun minutesAt(y: Float, gridHeight: Float): Int {
        if (gridHeight <= 0f) return 0
        val raw = (y / gridHeight) * HOURS_IN_DAY * 60f
        return snapMinutes(raw.toInt())
    }
}

/** Where a lifted block would land: which day, which minute, and the task as it would read. */
internal data class DragPreview(
    val task: Task,
    val dayIndex: Int,
    val day: Long,
    val minutes: Int
)

/** Where a week chip lands when he lets it go over the grid: a day, and a quarter hour. */
internal data class ChipDrop(val dayIndex: Int, val minutes: Int)

/**
 * Reads the finger's place over the week grid into a day and a quarter hour.
 *
 * [finger] and [contentTopLeft] are in the same space (the window), and [contentTopLeft] is the
 * drawn day itself rather than the window it is seen through: the day moves up as the grid
 * scrolls, so its own place already carries the scroll. Measuring against it is what makes the
 * hour the hour under his finger instead of an hour plus however far the grid had been scrolled.
 */
internal fun chipDropTarget(
    finger: Offset,
    contentTopLeft: Offset,
    contentWidthPx: Float,
    contentHeightPx: Float,
    columns: Int,
    rtl: Boolean,
    fromDayIndex: Int
): ChipDrop {
    if (contentWidthPx <= 0f || contentHeightPx <= 0f || columns <= 0) {
        return ChipDrop(dayIndex = fromDayIndex, minutes = 0)
    }
    val columnPx = contentWidthPx / columns
    val column = ((finger.x - contentTopLeft.x) / columnPx).toInt().coerceIn(0, columns - 1)
    // The first column is the right one in Arabic, so a column counted from the left is the
    // last day first.
    val index = if (rtl) columns - 1 - column else column
    return ChipDrop(
        dayIndex = index.coerceIn(0, columns - 1),
        minutes = TimeGrid.minutesAt(finger.y - contentTopLeft.y, contentHeightPx)
    )
}

/** A block being drawn on empty space, before it becomes an entry. */
internal data class DraftBlock(
    val dayIndex: Int,
    val startMinutes: Int,
    val durationMinutes: Int
) {
    val endMinutes: Int get() = startMinutes + durationMinutes
}

/** "09:30 – 10:45", the range he is drawing, shown in the hour gutter while he draws it. */
@Composable
internal fun DraftRangeChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 3.dp,
        modifier = modifier.testTag("calendar_draft_range")
    ) {
        Text(
            text = text,
            // "11:00 – 12:30" is a range of numbers, not an Arabic sentence: keep it left to
            // right so the bidi algorithm cannot swap the two ends around.
            style = MaterialTheme.typography.labelSmall.copy(
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
            ),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/** The block he is drawing, outlined so it reads as a draft and not as an entry. */
@Composable
internal fun DraftBlockView(draft: DraftBlock, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .offset(y = TimeGrid.topFor(draft.startMinutes))
            .fillMaxWidth()
            .height(TimeGrid.heightFor(draft.durationMinutes))
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .background(color.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
            .border(2.dp, color, RoundedCornerShape(8.dp))
            .testTag("calendar_draft")
    )
}

/** The text a draft shows: its start and its end, so the range is readable while he drags. */
internal fun draftRangeText(draft: DraftBlock): String =
    TimeGrid.formatHourMinute(draft.startMinutes) + " – " +
        TimeGrid.formatHourMinute(draft.endMinutes.coerceAtMost(TimeGrid.HOURS_IN_DAY * 60))

/**
 * Reads a long press on empty space into a block: the press is the anchor, and dragging either
 * way grows the block from it in quarter hours. A press with no drag gives half an hour.
 */
internal fun draftFrom(anchorMinutes: Int, currentMinutes: Int): DraftBlock {
    val from = minOf(anchorMinutes, currentMinutes)
    val to = maxOf(anchorMinutes, currentMinutes)
    val start = from.coerceIn(0, TimeGrid.HOURS_IN_DAY * 60 - TimeGrid.SNAP_MINUTES)
    // A plain long press is a half-hour; a drag is as long as it was drawn, in quarter hours.
    val length = (to - from).coerceAtLeast(30)
        .coerceAtMost(TimeGrid.HOURS_IN_DAY * 60 - start)
    return DraftBlock(dayIndex = 0, startMinutes = start, durationMinutes = length)
}

/** Which edge of a block is being pulled. */
internal enum class ResizeEdge { TOP, BOTTOM }

/** A block edge held and pulled: the entry, where it started, and how far the finger went. */
internal data class ResizeState(
    val task: Task,
    val fromMinutes: Int,
    val fromDuration: Int,
    val edge: ResizeEdge,
    val dy: Float = 0f,
    /** The edge as it now reads, worked out once from the finger and snapped once. */
    val minutes: Int = fromMinutes,
    val durationMinutes: Int = fromDuration
)

/** A block held by a long press, and how far the finger has taken it. */
internal data class DragState(
    val task: Task,
    val fromMinutes: Int,
    val fromDayIndex: Int,
    val dy: Float = 0f,
    val dx: Float = 0f,
    /**
     * Where it would land, worked out once from the finger and snapped once, when the finger
     * last moved. The block is drawn from this and the time he reads is this, so the two can
     * never disagree.
     */
    val minutes: Int = fromMinutes,
    val dayIndex: Int = fromDayIndex
)

/**
 * Carries a lifted block around the grid.
 *
 * Vertical movement changes the start time in quarter hours, horizontal movement changes the day
 * in the week. The block is drawn where it would land, and the other blocks are laid out around
 * it, so he sees the result before he lets go.
 */
internal class TimeGridDrag(
    private val dayStarts: List<Long>,
    private val density: Density,
    private val hourHeight: Dp,
    private val columnWidth: Dp,
    private val rtl: Boolean
) {

    var state by mutableStateOf<DragState?>(null)
        private set

    /** The lifted block, where it would land right now: the one value everything reads. */
    val preview: DragPreview? get() = state?.let { previewOf(it) }

    fun lift(task: Task, fromMinutes: Int, fromDayIndex: Int) {
        state = DragState(task = task, fromMinutes = fromMinutes, fromDayIndex = fromDayIndex)
    }

    fun moveBy(deltaX: Float, deltaY: Float) {
        val current = state ?: return
        state = resolve(current.copy(dy = current.dy + deltaY, dx = current.dx + deltaX))
    }

    /** The grid scrolled under the finger, so the block follows the content it sits on. */
    fun scrolledBy(pixels: Float) {
        val current = state ?: return
        state = resolve(current.copy(dy = current.dy + pixels))
    }

    /** Works the landing place out once, from the finger, and snaps it once. */
    private fun resolve(dragged: DragState): DragState {
        val hourPx = with(density) { hourHeight.toPx() }
        val columnPx = with(density) { columnWidth.toPx() }
        val minutes = TimeGrid.snapMinutes(
            dragged.fromMinutes + (dragged.dy / hourPx * 60f).toInt()
        )
        val dayShift = if (columnPx > 0f) (dragged.dx / columnPx).toInt() else 0
        // In Arabic the first column is the right one, so a finger moving right goes back a day.
        val index = (dragged.fromDayIndex + if (rtl) -dayShift else dayShift)
            .coerceIn(0, dayStarts.lastIndex)
        return dragged.copy(minutes = minutes, dayIndex = index)
    }

    private fun previewOf(dragged: DragState): DragPreview = DragPreview(
        task = dragged.task.copy(
            dueDate = dayStarts[dragged.dayIndex],
            dueTime = TimeGrid.formatHourMinute(dragged.minutes)
        ),
        dayIndex = dragged.dayIndex,
        day = dayStarts[dragged.dayIndex],
        minutes = dragged.minutes
    )

    /** Lets go. Returns where it landed, or null when it was dropped where it started. */
    fun release(): DragPreview? {
        val dragged = state ?: return null
        state = null
        // The place he last saw, not a fresh reading of the finger: the drop cannot land
        // somewhere the badge never said.
        val landed = previewOf(dragged)
        return landed.takeIf {
            it.minutes != dragged.fromMinutes || it.dayIndex != dragged.fromDayIndex
        }
    }

    fun cancel() {
        state = null
    }

    // ── pulling an edge ────────────────────────────────────────────────────
    var resize by mutableStateOf<ResizeState?>(null)
        private set

    /** The entry as it would read while its edge is being pulled. */
    val resizePreview: DragPreview? get() = resize?.let { resizePreviewOf(it) }

    fun beginResize(task: Task, fromMinutes: Int, fromDuration: Int, edge: ResizeEdge) {
        resize = ResizeState(
            task = task,
            fromMinutes = fromMinutes,
            fromDuration = fromDuration,
            edge = edge
        )
    }

    fun resizeBy(deltaY: Float) {
        val current = resize ?: return
        resize = resolveResizeState(current.copy(dy = current.dy + deltaY))
    }

    fun cancelResize() {
        resize = null
    }

    /** Lets go of an edge. Returns the entry as it now reads, or null when nothing changed. */
    fun finishResize(): DragPreview? {
        val held = resize ?: return null
        resize = null
        // The length he last saw, for the same reason the drop uses the place he last saw.
        val landed = resizePreviewOf(held)
        val changed = landed.minutes != held.fromMinutes ||
            landed.task.durationMinutes != held.fromDuration
        return landed.takeIf { changed }
    }

    /** Works the pulled edge out once, from the finger, and snaps it once. */
    private fun resolveResizeState(held: ResizeState): ResizeState {
        val hourPx = with(density) { hourHeight.toPx() }
        val deltaMinutes = (held.dy / hourPx * 60f).toInt()
        var start = held.fromMinutes
        var duration = held.fromDuration
        when (held.edge) {
            // The bottom edge moves the end: the start stays where it is.
            ResizeEdge.BOTTOM -> {
                val end = held.fromMinutes + held.fromDuration + deltaMinutes
                duration = (TimeGrid.snapMinutes(end) - held.fromMinutes)
                    .coerceAtLeast(TimeGrid.SNAP_MINUTES)
            }
            // The top edge moves the start and keeps the end where it is.
            ResizeEdge.TOP -> {
                val end = held.fromMinutes + held.fromDuration
                start = TimeGrid.snapMinutes(held.fromMinutes + deltaMinutes)
                    .coerceIn(0, end - TimeGrid.SNAP_MINUTES)
                duration = end - start
            }
        }
        return held.copy(minutes = start, durationMinutes = duration)
    }

    private fun resizePreviewOf(held: ResizeState): DragPreview {
        val task = held.task.copy(
            durationMinutes = held.durationMinutes,
            dueTime = TimeGrid.formatHourMinute(held.minutes)
        )
        return DragPreview(
            task = task,
            dayIndex = 0,
            day = held.task.dueDate,
            minutes = held.minutes
        )
    }

    /**
     * Scrolls the grid while the lifted block is held against the top or bottom edge, so a day
     * longer than the screen can still be dragged across.
     */
    suspend fun autoScroll(scroll: ScrollState) {
        val edge = with(density) { 46.dp.toPx() }
        val step = with(density) { 10.dp.toPx() }
        while (true) {
            val dragged = state ?: return
            val landed = resolve(dragged)
            val top = with(density) { TimeGrid.topFor(landed.minutes).toPx() }
            val bottom = top + with(density) { TimeGrid.heightFor(dragged.task.durationMinutes).toPx() }
            val viewTop = scroll.value.toFloat()
            val viewBottom = viewTop + scroll.viewportSize
            val moved = when {
                top < viewTop + edge -> scroll.scrollBy(-step)
                bottom > viewBottom - edge -> scroll.scrollBy(step)
                else -> 0f
            }
            if (moved != 0f) scrolledBy(moved)
            delay(16L)
        }
    }
}

/** The time a lifted block would land at, shown while it is still held. */
@Composable
internal fun DragTargetChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 4.dp,
        // The time is one label, so it can be read as the single thing this chip says.
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .testTag("calendar_drag_target")
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

/** "11:30", or "الخميس 17 ديسمبر · 11:30" when the block would land on another day. */
internal fun dragTargetText(preview: DragPreview, dayChanged: Boolean, isArabic: Boolean): String {
    val time = TimeGrid.formatHourMinute(preview.minutes)
    return if (dayChanged) CalendarMonth.dayTitle(preview.day, isArabic) + " · " + time else time
}

/** The hour labels down the side of a grid; it scrolls together with the grid it belongs to. */
@Composable
internal fun HourGutter(scroll: ScrollState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Column(
        modifier = modifier
            .width(rememberHourGutterWidth())
            .verticalScroll(scroll)
    ) {
        // The labels keep their size past the cap: a "23:00" that wraps to two lines is worse
        // than a label that stops growing.
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = density.density,
                fontScale = density.fontScale.coerceAtMost(TimeGrid.GUTTER_MAX_FONT_SCALE)
            )
        ) {
            repeat(TimeGrid.HOURS_IN_DAY) { hour ->
                Box(
                    modifier = Modifier
                        .height(TimeGrid.HOUR_HEIGHT)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = TimeGrid.formatHourMinute(hour * 60),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * The gutter is as wide as its widest label at the capped scale, so the label never wraps and the
 * grid never eats into it. It stops growing at the cap with the text.
 */
@Composable
internal fun rememberHourGutterWidth(): Dp {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
    val capped = density.fontScale.coerceAtMost(TimeGrid.GUTTER_MAX_FONT_SCALE)
    val labelPx = remember(measurer, style, capped, density) {
        measurer.measure(text = AnnotatedString("23:00"), style = style, maxLines = 1)
            .size.width * (capped / density.fontScale)
    }
    return with(density) { labelPx.toDp() + 10.dp }.coerceIn(TimeGrid.GUTTER_WIDTH, 72.dp)
}

/**
 * Everything behind the tasks: an hour line, a lighter half-hour line, a line between days, and
 * the line for the current time. Drawn once across the whole width so the hours line up across
 * every column instead of restarting in each one.
 */
@Composable
internal fun TimeGridBackground(
    dayColumns: Int,
    nowMinutes: Int?,
    todayColumn: Int?,
    modifier: Modifier = Modifier
) {
    val hourColor = MaterialTheme.colorScheme.outlineVariant
    val halfHourColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val dayColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    val nowColor = MaterialTheme.colorScheme.error
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(
        modifier = modifier.drawBehind {
            val hourPx = TimeGrid.HOUR_HEIGHT.toPx()
            val width = size.width

            for (hour in 0..TimeGrid.HOURS_IN_DAY) {
                val y = hour * hourPx
                drawLine(
                    color = hourColor,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            for (hour in 0 until TimeGrid.HOURS_IN_DAY) {
                val y = (hour + 0.5f) * hourPx
                drawLine(
                    color = halfHourColor,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 0.7.dp.toPx()
                )
            }

            if (dayColumns > 1) {
                for (index in 0..dayColumns) {
                    val x = width * index / dayColumns
                    drawLine(
                        color = dayColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }

            if (nowMinutes != null) {
                val y = hourPx * (nowMinutes / 60f)
                drawLine(
                    color = nowColor,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1.4.dp.toPx()
                )
                // A dot at the start of today's own column, so the line is not the only clue.
                if (todayColumn != null && dayColumns > 1) {
                    val columnWidth = width / dayColumns
                    val startEdge = if (rtl) {
                        width - todayColumn * columnWidth - 3.dp.toPx()
                    } else {
                        todayColumn * columnWidth + 3.dp.toPx()
                    }
                    drawCircle(
                        color = nowColor,
                        radius = 3.dp.toPx(),
                        center = Offset(startEdge, y)
                    )
                }
            }
        }
    )
}

/**
 * One entry on the grid, in its category colour, as tall as its duration.
 *
 * A task is a solid block: something to do. An occasion is an outlined block with a marker,
 * because it is something that happens and there is nothing to tick off.
 *
 * A tap opens the entry. A long press picks the block up so it can be dragged to another time,
 * and the block lifts under the finger so the two gestures never feel like one.
 */
@Composable
internal fun TimeBlock(
    slot: TimelineLayout.Slot,
    narrow: Boolean,
    dragging: Boolean,
    /** A week column is too narrow to read in: the block is then colour alone. */
    showTitle: Boolean = true,
    onOpen: () -> Unit,
    onLift: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    onResizeStart: (ResizeEdge) -> Unit,
    onResize: (Float) -> Unit,
    onResizeEnd: () -> Unit,
    onResizeCancel: () -> Unit,
    /** Minutes left in the entry that holds the current time, when this is that entry. */
    remainingMinutes: Int? = null,
    isArabic: Boolean = false,
    modifier: Modifier = Modifier
) {
    val color = CategoryColors.colorFor(slot.task.category)
    val done = slot.task.isCompleted
    val occasion = slot.task.isOccasion
    val small = narrow || slot.durationMinutes <= 30
    // The week never wraps: one line with an ellipsis, or no text at all when the block is too
    // short to hold a line. What the entry says lives in the sheet, one tap away.
    val singleLine = narrow

    // The block's height is the task's length, so the number of lines that fit is decided by the
    // block itself rather than a fixed cap that would spill out of a short one.
    val blockHeight = TimeGrid.heightFor(slot.durationMinutes).value
    val lineHeight = if (small) 15f else 18f
    // The line that counts the entry down keeps its own space on every block that could show it,
    // so the title never moves when the minute rolls over and the line comes or goes. A block
    // too short for two lines has none.
    val reserveRemaining = !narrow && !done && slot.durationMinutes > 0 &&
        blockHeight >= lineHeight + TimeGrid.REMAINING_LINE_HEIGHT.value + 10f
    // The title is measured against the room the count leaves, so the count is never squeezed
    // against the block's edge and the title never moves when the minute rolls over.
    val titleSpace = if (reserveRemaining) {
        blockHeight - TimeGrid.REMAINING_LINE_HEIGHT.value - 4f
    } else {
        blockHeight
    }
    val maxLines = if (singleLine) 1 else (titleSpace / lineHeight).toInt().coerceIn(1, 4)

    // The gesture coroutine outlives the composition that started it, so the callbacks are read
    // through a holder that always has the newest one.
    val openNow = rememberUpdatedState(onOpen)
    val liftNow = rememberUpdatedState(onLift)
    val dragNow = rememberUpdatedState(onDrag)
    val dropNow = rememberUpdatedState(onDrop)
    val cancelNow = rememberUpdatedState(onCancel)
    val resizeStartNow = rememberUpdatedState(onResizeStart)
    val resizeNow = rememberUpdatedState(onResize)
    val resizeEndNow = rememberUpdatedState(onResizeEnd)
    val resizeCancelNow = rememberUpdatedState(onResizeCancel)
    val haptics = LocalHapticFeedback.current
    // The block's own place on the screen. It moves while it is being carried, so a finger's
    // position read inside the block is measured against something that is itself moving; the
    // two are added together to get a place on the screen that does not.
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
            .then(
                if (occasion) {
                    Modifier
                        .background(color.copy(alpha = 0.10f), RoundedCornerShape(if (narrow) 5.dp else 8.dp))
                        .border(
                            width = 1.5.dp,
                            color = color.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(if (narrow) 5.dp else 8.dp)
                        )
                } else {
                    Modifier.background(
                        // A done task keeps its colour as a wash with coloured text: readable,
                        // still obviously the same task, and not a grey ghost.
                        color = if (done) color.copy(alpha = 0.16f) else color,
                        shape = RoundedCornerShape(if (narrow) 5.dp else 8.dp)
                    )
                }
            )
            .alpha(if (dragging) 0.75f else 1f)
            // One gesture owns the block, so a tap and a long press can never both fire and the
            // grid's own scroll keeps the presses it claims. No long press: it was a tap, and the
            // entry opens. Long press: the block is picked up and follows the finger.
            .pointerInput(slot.task.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id)
                    if (longPress == null) {
                        // Something else took the gesture (the grid scrolling), or the finger came
                        // up without anything claiming it: only the second one is a tap.
                        if (currentEvent.changes.none { it.isConsumed }) openNow.value()
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        liftNow.value()
                        // Followed by hand rather than with drag(): the offset is measured from
                        // the last position seen, so a frame that arrives late still counts the
                        // whole distance the finger travelled instead of losing a step.
                        //
                        // The positions are read against the screen, not against the block: the
                        // block is laid out where it would land, so it moves under the finger and
                        // a position measured inside it would swing back and forth every frame.
                        var last = rootOrigin + longPress.position
                        var ended = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val here = rootOrigin + change.position
                            val delta = here - last
                            if (delta.x != 0f || delta.y != 0f) {
                                last = here
                                dragNow.value(delta.x, delta.y)
                            }
                            // Checked before the change is consumed: consuming it first would
                            // make the release read as a cancel and the move would be thrown away.
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                ended = true
                                break
                            }
                            change.consume()
                        }
                        if (ended) dropNow.value() else cancelNow.value()
                    }
                }
            }
            .padding(horizontal = if (narrow) 2.dp else 6.dp, vertical = 1.dp)
            .testTag("calendar_block_${slot.task.id}")
    ) {
        Column {
        Row(verticalAlignment = Alignment.Top) {
            // An occasion carries a small marker, so a fixed thing is not mistaken for a task.
            if (occasion && showTitle) {
                Box(
                    modifier = Modifier
                        .padding(top = if (narrow) 4.dp else 5.dp, end = 3.dp)
                        .size(if (narrow) 4.dp else 5.dp)
                        .background(color, CircleShape)
                )
            }
            if (showTitle) Text(
                text = slot.task.title,
                style = if (small) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium
                },
                fontSize = if (narrow) 9.sp else if (small) 11.sp else 12.sp,
                color = if (done) color else if (occasion) color else Color.White,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                maxLines = maxLines,
                softWrap = !singleLine,
                overflow = TextOverflow.Ellipsis,
                // Measured without the block's height limit, so a block shorter than a line of
                // Arabic still shows the whole glyph instead of the top half of it.
                modifier = Modifier
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .testTag("calendar_block_text_${slot.task.id}")
            )
        }

        if (reserveRemaining) {
            TimeBlockRemaining(
                minutesLeft = remainingMinutes,
                onSolidColor = !occasion && !done,
                tint = color,
                small = small,
                taskId = slot.task.id,
                isArabic = isArabic
            )
        }
        }

        // A deadline is a moment of its own, so it gets a mark of its own rather than a colour:
        // the block keeps saying what kind of entry it is.
        if (!narrow && slot.task.deadlineAt != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 3.dp)
                    .size(5.dp)
                    .background(if (done || occasion) color else Color.White.copy(alpha = 0.9f), CircleShape)
                    .testTag("calendar_block_deadline_${slot.task.id}")
            )
        }

        // The same kind of mark for a series: a small repeat sign beside the deadline dot, so a
        // block says it is one of a series without changing what kind of entry it is.
        if (!narrow && slot.task.isSeriesOccurrence) {
            Icon(
                imageVector = Icons.Default.Repeat,
                contentDescription = null,
                tint = if (done || occasion) color else Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = if (slot.task.deadlineAt != null) 11.dp else 4.dp,
                        bottom = 1.dp
                    )
                    .size(8.dp)
                    .testTag("calendar_block_repeat_${slot.task.id}")
            )
        }

        // A quiet grab area on each edge: pulling the bottom makes the block longer, pulling the
        // top moves its start and keeps its end. Thin enough that the tap and the long press
        // still belong to the block itself.
        if (!dragging && blockHeight >= 34f) {
            // The start can be pulled too, but only the bottom edge carries a mark: two dashes on
            // every block read as an artifact, and a short block must not be half covered by one.
            ResizeHandle(
                edge = ResizeEdge.TOP,
                tint = Color.Transparent,
                onStart = resizeStartNow.value,
                onMove = resizeNow.value,
                onEnd = resizeEndNow.value,
                onCancel = resizeCancelNow.value,
                modifier = Modifier.align(Alignment.TopCenter).testTag("calendar_edge_top_${slot.task.id}")
            )
            ResizeHandle(
                edge = ResizeEdge.BOTTOM,
                tint = if (done || occasion) color.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.35f),
                onStart = resizeStartNow.value,
                onMove = resizeNow.value,
                onEnd = resizeEndNow.value,
                onCancel = resizeCancelNow.value,
                modifier = Modifier.align(Alignment.BottomCenter).testTag("calendar_edge_bottom_${slot.task.id}")
            )
        }
    }
}

/** One grab area: a thin strip on an edge with a small bar drawn in it. */
@Composable
private fun ResizeHandle(
    edge: ResizeEdge,
    tint: Color,
    onStart: (ResizeEdge) -> Unit,
    onMove: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val startNow = rememberUpdatedState(onStart)
    val moveNow = rememberUpdatedState(onMove)
    val endNow = rememberUpdatedState(onEnd)
    val cancelNow = rememberUpdatedState(onCancel)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .pointerInput(edge) {
                detectDragGestures(
                    onDragStart = { startNow.value(edge) },
                    onDrag = { change, amount ->
                        change.consume()
                        moveNow.value(amount.y)
                    },
                    onDragEnd = { endNow.value() },
                    onDragCancel = { cancelNow.value() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (tint.alpha > 0f) {
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(2.dp)
                    .background(tint, RoundedCornerShape(2.dp))
            )
        }
    }
}

/**
 * The week as a real time grid, the way Google Calendar draws it: one shared hour gutter, the
 * seven days on the same hour scale, hour and half-hour lines running across every column, each
 * entry at its hour and as tall as its duration, and a line for the current time.
 *
 * Tapping an entry opens it, tapping a day's name opens that day's own screen, a long press picks
 * the entry up to drag it to another hour or another day, and the grid opens near the current
 * hour instead of at midnight.
 */
/**
 * The block he is carrying, drawn over the grid at his finger with the time it would take
 * written under it.
 *
 * It is a layer of its own: the entry in the grid stays where it is and nothing in the list is
 * rewritten while he moves, so the only thing that changes frame by frame is this overlay. Its
 * height is the entry's length and its place follows the finger in pixels, unsnapped; the time
 * under it is the one snapped value the drop will use.
 */
@Composable
internal fun CarriedBlock(
    task: Task,
    minutes: Int,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val color = CategoryColors.colorFor(task.category)
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TimeGrid.heightFor(task.durationMinutes))
                .padding(horizontal = 2.dp, vertical = 1.dp)
                .background(color.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(4.dp))
        DragTargetChip(text = TimeGrid.formatHourMinute(minutes))
    }
}

/** A chip picked up out of the week's strip, and where the finger is holding it. */
internal data class ChipLift(
    val task: Task,
    val fromDayIndex: Int,
    val finger: Offset
)

/** The chip he is carrying: his entry's name, in its own colour, above his finger. */
@Composable
internal fun LiftedChip(title: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp,
        modifier = modifier.widthIn(max = 120.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun WeekTimeGrid(
    anchor: Long,
    tasksByDay: Map<Long, List<Task>>,
    /** Completed entries follow the same setting as the day: hidden until he opens them. */
    showCompleted: Boolean = true,
    today: Long,
    isArabic: Boolean,
    onOpenDay: (Long) -> Unit,
    onOpenTask: (Task) -> Unit,
    onMoveTask: (Task, Long, String?) -> Unit,
    onResizeTask: (Task, Long, String?, Int) -> Unit,
    onCreateAt: (Long, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val days = remember(anchor) { CalendarMonth.week(anchor) }
    val labels = CalendarMonth.weekdayLabels(isArabic)
    val todayIndex = remember(days, today) {
        days.indexOfFirst { CalendarMonth.isSameDay(it, today) }
    }
    val scroll = rememberGridScroll(
        key = days.first(),
        openAtMinutes = null,
        fallbackHour = TimeGrid.initialScrollHour(todayIndex >= 0)
    )
    val now = rememberNowMinutes()

    val dayStarts = remember(days) { days.map { DateTimeUtils.getStartOfDay(it) } }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Where a chip picked up from the strip would land, and where the finger is holding it.
    var chipLift by remember { mutableStateOf<ChipLift?>(null) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    // Where the drawn day sits right now, and how big it is: it slides up as the grid scrolls.
    var dayTopLeft by remember { mutableStateOf(Offset.Zero) }
    var dayWidthPx by remember { mutableStateOf(0f) }
    var dayHeightPx by remember { mutableStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier.onGloballyPositioned { rootOrigin = it.positionInRoot() }
    ) {
        val gutter = rememberHourGutterWidth()
        val columnWidth = (maxWidth - gutter) / days.size
        val drag = remember(dayStarts, columnWidth, rtl) {
            TimeGridDrag(
                dayStarts = dayStarts,
                density = density,
                hourHeight = TimeGrid.HOUR_HEIGHT,
                columnWidth = columnWidth,
                rtl = rtl
            )
        }
        val resizing = drag.resizePreview
        val preview = drag.preview ?: resizing

        // Placed from the entries themselves and never from the drag: the carried block is a
        // layer of its own, so no column is rewritten while he moves.
        val perDay = remember(tasksByDay, dayStarts) {
            dayStarts.map { start ->
                val all = tasksByDay[start].orEmpty()
                all to TimelineLayout.place(all)
            }
        }
        // An entry with no hour cannot sit on an hour scale, so it keeps a strip of its own
        // rather than disappearing from the week entirely.
        val untimed = remember(perDay) {
            perDay.flatMap { it.first }
                .filter { TimelineLayout.startMinutes(it) == null }
                .sortedBy { it.isCompleted }
        }

        // The block being drawn on empty space, if any.
        var draft by remember { mutableStateOf<DraftBlock?>(null) }

        LaunchedEffect(drag.state != null) {
            if (drag.state != null) drag.autoScroll(scroll)
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calendar_week_header")
            ) {
                Spacer(Modifier.width(gutter))
                days.forEachIndexed { index, day ->
                    WeekDayHeader(
                        label = labels[index],
                        dayOfMonth = CalendarMonth.dayOfMonth(day),
                        isToday = index == todayIndex,
                        onClick = { onOpenDay(dayStarts[index]) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calendar_week_day_" + CalendarMonth.dayOfMonth(day))
                    )
                }
            }

            // Untimed entries, per day, in the layout under the day names: a row of its own
            // that the grid sits below, so it never floats over the first hour.
            WeekUntimedRow(
                days = days,
                tasksByDay = tasksByDay,
                showCompleted = showCompleted,
                today = today,
                isArabic = isArabic,
                onOpenTask = onOpenTask,
                onOpenDay = onOpenDay,
                onLiftChip = { task, dayIndex, finger ->
                    chipLift = ChipLift(task = task, fromDayIndex = dayIndex, finger = finger)
                },
                onDragChip = { finger ->
                    chipLift = chipLift?.copy(finger = finger)
                },
                onDropChip = {
                    val held = chipLift
                    chipLift = null
                    val landing = held?.let {
                        chipDropTarget(
                            finger = it.finger,
                            contentTopLeft = dayTopLeft,
                            contentWidthPx = dayWidthPx,
                            contentHeightPx = dayHeightPx,
                            columns = days.size,
                            rtl = rtl,
                            fromDayIndex = it.fromDayIndex
                        )
                    }
                    if (held != null && landing != null) {
                        onMoveTask(
                            held.task,
                            dayStarts[landing.dayIndex],
                            TimeGrid.formatHourMinute(landing.minutes)
                        )
                    }
                },
                onCancelChip = { chipLift = null }
            )

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                HourGutter(scroll = scroll)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(scroll)
                        .testTag("calendar_week_grid")
                ) {
                    Column(
                        modifier = Modifier
                            .onGloballyPositioned {
                                dayTopLeft = it.positionInRoot()
                                dayWidthPx = it.size.width.toFloat()
                                dayHeightPx = it.size.height.toFloat()
                            }
                            .testTag("calendar_week_grid_day")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(TimeGrid.totalHeight)
                        ) {
                        TimeGridBackground(
                            dayColumns = days.size,
                            nowMinutes = if (todayIndex >= 0) now else null,
                            todayColumn = todayIndex.takeIf { it >= 0 },
                            modifier = Modifier.matchParentSize()
                        )

                        Row(modifier = Modifier.matchParentSize()) {
                            perDay.forEachIndexed { index, pair ->
                                WeekDayColumn(
                                    slots = pair.second,
                                    dayIndex = index,
                                    drag = drag,
                                    onOpenDay = { onOpenDay(dayStarts[index]) },
                                    onOpenTask = onOpenTask,
                                    onMoveTask = onMoveTask,
                                    onResizeTask = onResizeTask,
                                    draft = draft?.takeIf { it.dayIndex == index },
                                    onDraftChange = { draft = it?.copy(dayIndex = index) },
                                    onDraftDone = { drawn ->
                                        draft = null
                                        if (drawn != null) {
                                            onCreateAt(
                                                dayStarts[index],
                                                drawn.startMinutes,
                                                drawn.durationMinutes
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }

                        // The block he is carrying, over the grid at his finger. It moves in
                        // pixels and the entry it came from stays where it was.
                        drag.state?.let { held ->
                            val column = held.dayIndex
                            val colWidth = columnWidth
                            val left = if (rtl) colWidth * (days.size - 1 - column) else colWidth * column
                            CarriedBlock(
                                task = held.task,
                                minutes = held.minutes,
                                isArabic = isArabic,
                                modifier = Modifier
                                    .offset {
                                        androidx.compose.ui.unit.IntOffset(
                                            with(density) { left.toPx() }.toInt(),
                                            (
                                                with(density) {
                                                    TimeGrid.topFor(held.fromMinutes).toPx()
                                                } + held.dy
                                                ).toInt()
                                        )
                                    }
                                    .width(colWidth)
                                    .testTag("calendar_carried_block")
                            )
                        }
                        }
                    }
                }
            }
        }

        // The range he is drawing, in the gutter where the hours are.
        draft?.let { drawn ->
            DraftRangeChip(
                text = draftRangeText(drawn),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp)
            )
        }

        // A chip lifted out of the strip, carried over the grid: it follows the finger, and the
        // hour it would take is named under it.
        chipLift?.let { held ->
            val landing = chipDropTarget(
                finger = held.finger,
                contentTopLeft = dayTopLeft,
                contentWidthPx = dayWidthPx,
                contentHeightPx = dayHeightPx,
                columns = days.size,
                rtl = rtl,
                fromDayIndex = held.fromDayIndex
            )
            // The chip and the hour it would take travel together: the time he reads is the time
            // under the chip he is holding, not a label somewhere else on the screen.
            Column(
                modifier = Modifier
                    // Its corner is the finger, so where it is drawn is exactly where he is.
                    .offset {
                        IntOffset(
                            (held.finger.x - rootOrigin.x).toInt(),
                            (held.finger.y - rootOrigin.y).toInt()
                        )
                    }
                    .testTag("calendar_chip_lifted")
            ) {
                LiftedChip(title = held.task.title)
                Spacer(Modifier.height(4.dp))
                DragTargetChip(
                    text = TimeGrid.formatHourMinute(landing.minutes) +
                        if (landing.dayIndex != held.fromDayIndex) {
                            " · " + CalendarMonth.dayTitle(dayStarts[landing.dayIndex], isArabic)
                        } else {
                            ""
                        }
                )
            }
        }

        // A pulled edge has nothing to sit beside, so its length is named along the bottom.
        resizing?.let { landed ->
            DragTargetChip(
                text = TimeGrid.formatHourMinute(landed.minutes) + " · " +
                    durationLabel(landed.task.durationMinutes, isArabic),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
            )
        }
    }
}

/** A day's name and number above its column; tapping it opens that day on its own screen. */
@Composable
private fun WeekDayHeader(
    label: String,
    dayOfMonth: Int,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        // The circle is a floor, not a size: a large font scale makes it grow with its number
        // rather than clip it.
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 22.dp, minHeight = 22.dp)
                .background(
                    color = if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = CircleShape
                )
                .padding(horizontal = 5.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                color = if (isToday) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

/**
 * One day of the week grid: its entries placed by the hour, sharing the width when two of them
 * overlap. A tap on the empty space opens the day, as the tall columns did before.
 */
@Composable
private fun WeekDayColumn(
    slots: List<TimelineLayout.Slot>,
    dayIndex: Int,
    drag: TimeGridDrag,
    draft: DraftBlock?,
    onDraftChange: (DraftBlock?) -> Unit,
    onDraftDone: (DraftBlock?) -> Unit,
    onOpenDay: () -> Unit,
    onOpenTask: (Task) -> Unit,
    onMoveTask: (Task, Long, String?) -> Unit,
    onResizeTask: (Task, Long, String?, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val columnWidth = maxWidth
        val lifted = drag.state

        // Declared before the blocks so it sits behind them: a tap on an entry belongs to it.
        // A tap opens the day; a long press on empty space draws a block at that hour.
        Box(
            modifier = Modifier
                .matchParentSize()
                .testTag("calendar_week_empty_" + dayIndex)
                .pointerInput(dayIndex) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val longPress = awaitLongPressOrCancellation(down.id)
                        if (longPress == null) {
                            val up = waitForUpOrCancellation()
                            if (up != null) {
                                up.consume()
                                onOpenDay()
                            }
                        } else {
                            val gridHeight = size.height.toFloat()
                            val anchor = TimeGrid.minutesAt(longPress.position.y, gridHeight)
                            var drawn = draftFrom(anchor, anchor)
                            onDraftChange(drawn)
                            var ended = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                drawn = draftFrom(
                                    anchor,
                                    TimeGrid.minutesAt(change.position.y, gridHeight)
                                )
                                onDraftChange(drawn)
                                if (change.changedToUpIgnoreConsumed()) {
                                    change.consume()
                                    ended = true
                                    break
                                }
                                change.consume()
                            }
                            onDraftDone(if (ended) drawn else null)
                        }
                    }
                }
        )


        slots.forEach { slot ->
            val isDragging = lifted?.task?.id == slot.task.id
            Box(
                modifier = Modifier
                    .offset(
                        x = columnWidth * (slot.column / slot.columns.toFloat()),
                        y = TimeGrid.topFor(slot.startMinutes)
                    )
                    .fillMaxWidth(1f / slot.columns)
                    .height(TimeGrid.heightFor(slot.durationMinutes))
                    .padding(horizontal = 1.dp, vertical = 1.dp)
            ) {
                TimeBlock(
                    slot = slot,
                    narrow = true,
                    dragging = isDragging,
                    // Roughly 56dp is the narrowest a column can be and still show a word.
                    showTitle = (columnWidth / slot.columns) >= 56.dp &&
                        TimeGrid.heightFor(slot.durationMinutes) >= 22.dp,
                    onOpen = { onOpenTask(slot.task) },
                    onLift = {
                        drag.lift(
                            task = slot.task,
                            fromMinutes = slot.startMinutes,
                            fromDayIndex = dayIndex
                        )
                    },
                    onDrag = { dx, dy -> drag.moveBy(deltaX = dx, deltaY = dy) },
                    onDrop = {
                        // The entry as it was before it was lifted: the slot carries the preview.
                        val original = drag.state?.task
                        val landed = drag.release()
                        if (original != null && landed != null) {
                            onMoveTask(original, landed.day, landed.task.dueTime)
                        }
                    },
                    onCancel = { drag.cancel() },
                    onResizeStart = { edge ->
                        drag.beginResize(
                            task = slot.task,
                            fromMinutes = slot.startMinutes,
                            fromDuration = slot.durationMinutes,
                            edge = edge
                        )
                    },
                    onResize = { dy -> drag.resizeBy(dy) },
                    onResizeEnd = {
                        val original = drag.resize?.task
                        val landed = drag.finishResize()
                        if (original != null && landed != null) {
                            onResizeTask(
                                original,
                                landed.day,
                                landed.task.dueTime,
                                landed.task.durationMinutes
                            )
                        }
                    },
                    onResizeCancel = { drag.cancelResize() }
                )
            }
        }

        // Drawn last, so the block he is drawing shows over anything it crosses.
        draft?.let { drawn -> DraftBlockView(draft = drawn) }
    }
}

/**
 * Untimed entries, one cell per day, under the day names and above the first hour.
 *
 * A cell shows the entry's first words when they fit, and a plain dot in the entry's colour when
 * they do not: a column of three dots is honest, a column of three half-words is not. Two word
 * chips fit at most, then a "+N" opens that day; a cell of dots holds three. The row keeps its
 * height on a day with nothing so the grid does not jump, and it sits in the layout rather than
 * over the grid, so the first hour is never covered.
 */
@Composable
private fun WeekUntimedRow(
    days: List<Long>,
    tasksByDay: Map<Long, List<Task>>,
    showCompleted: Boolean,
    today: Long,
    isArabic: Boolean,
    onOpenTask: (Task) -> Unit,
    onOpenDay: (Long) -> Unit,
    /** A chip held down and picked up, with the day it came from and where the finger is. */
    onLiftChip: (Task, Int, Offset) -> Unit,
    onDragChip: (Offset) -> Unit,
    onDropChip: () -> Unit,
    onCancelChip: () -> Unit
) {
    val measurer = rememberTextMeasurer()
    val wordStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 9.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.SemiBold
    )
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TimeGrid.UNTIMED_STRIP_HEIGHT)
            .testTag("calendar_week_untimed")
    ) {
        Spacer(Modifier.width(rememberHourGutterWidth()))
        days.forEachIndexed { dayIndex, day ->
            val start = DateTimeUtils.getStartOfDay(day)
            // What the strip shows follows the same setting as the day, and the +N counts what
            // is actually left out, not what was filtered away.
            val untimed = tasksByDay[start].orEmpty()
                .filter { TimelineLayout.startMinutes(it) == null }
                .filter { showCompleted || !it.isCompleted }
                .sortedBy { it.isCompleted }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 1.dp)
            ) {
                val inner = (constraints.maxWidth - with(density) { 4.dp.roundToPx() })
                    .coerceAtLeast(1)
                // Eight characters is the least that reads as a word rather than a stub.
                val fits = untimed.associateWith { task ->
                    measurer.measure(
                        text = AnnotatedString(task.title.take(8)),
                        style = wordStyle,
                        maxLines = 1
                    ).size.width <= inner
                }
                val anyWords = fits.values.any { it }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (anyWords) {
                        val shown = untimed.take(2)
                        shown.forEach { task ->
                            WeekUntimedMark(
                                task = task,
                                words = fits[task] == true,
                                overdue = !task.isCompleted &&
                                    DateTimeUtils.getStartOfDay(task.dueDate) < today,
                                onClick = { onOpenTask(task) },
                                onLift = { finger -> onLiftChip(task, dayIndex, finger) },
                                onDragTo = onDragChip,
                                onDrop = onDropChip,
                                onCancel = onCancelChip
                            )
                        }
                        val extra = untimed.size - shown.size
                        if (extra > 0) {
                            WeekUntimedCount(
                                count = extra,
                                onClick = { onOpenDay(start) },
                                dayOfMonth = CalendarMonth.dayOfMonth(day)
                            )
                        }
                    } else {
                        // Nothing here reads as a word, so the cell becomes dots: three at most.
                        val shown = untimed.take(3)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            shown.forEach { task ->
                                WeekUntimedMark(
                                    task = task,
                                    words = false,
                                    overdue = !task.isCompleted &&
                                        DateTimeUtils.getStartOfDay(task.dueDate) < today,
                                    onClick = { onOpenTask(task) },
                                    onLift = { finger -> onLiftChip(task, dayIndex, finger) },
                                    onDragTo = onDragChip,
                                    onDrop = onDropChip,
                                    onCancel = onCancelChip,
                                    modifier = Modifier.width(14.dp)
                                )
                            }
                        }
                        val extra = untimed.size - shown.size
                        if (extra > 0) {
                            WeekUntimedCount(
                                count = extra,
                                onClick = { onOpenDay(start) },
                                dayOfMonth = CalendarMonth.dayOfMonth(day)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The entries a cell had no room for: centred under them, and it opens that day. */
@Composable
private fun WeekUntimedCount(count: Int, onClick: () -> Unit, dayOfMonth: Int) {
    Text(
        text = "+$count",
        style = MaterialTheme.typography.labelSmall.copy(
            textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
            lineHeight = 11.sp
        ),
        fontSize = 9.sp,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 1.dp)
            .testTag("calendar_week_untimed_more_$dayOfMonth")
    )
}

/**
 * One untimed entry: its first words on its own colour, or a dot in that colour when the words
 * will not fit. Either way the whole mark takes the tap.
 */
@Composable
private fun WeekUntimedMark(
    task: Task,
    words: Boolean,
    overdue: Boolean,
    onClick: () -> Unit,
    /** A long press picks the chip up; from there the finger carries it over the grid. */
    onLift: (Offset) -> Unit,
    onDragTo: (Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = CategoryColors.colorFor(task.category)
    val occasion = task.isOccasion
    val done = task.isCompleted
    val haptics = LocalHapticFeedback.current

    // The mark's own place on the screen, so the finger's position can be read against the grid
    // rather than against a cell 16dp tall.
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val pickUpGesture = Modifier
        .onGloballyPositioned { rootOrigin = it.positionInRoot() }
        .pointerInput(task.id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val longPress = awaitLongPressOrCancellation(down.id)
                if (longPress == null) {
                    // No long press: it was a tap, and the entry opens.
                    val up = waitForUpOrCancellation()
                    if (up != null) {
                        up.consume()
                        onClick()
                    }
                } else {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLift(rootOrigin + longPress.position)
                    var dropped = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        onDragTo(rootOrigin + change.position)
                        // Read before it is consumed: consuming first would make the release
                        // look like a cancel and the time would be thrown away.
                        if (change.changedToUpIgnoreConsumed()) {
                            change.consume()
                            dropped = true
                            break
                        }
                        change.consume()
                    }
                    if (dropped) onDrop() else onCancel()
                }
            }
        }

    if (!words) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(16.dp)
                .then(pickUpGesture)
                .testTag("calendar_week_untimed_${task.id}"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(
                        color = if (done) color.copy(alpha = 0.45f) else color,
                        shape = CircleShape
                    )
                    .then(
                        if (overdue) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.error, CircleShape)
                        } else {
                            Modifier
                        }
                    )
            )
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .background(
                color = when {
                    occasion -> color.copy(alpha = 0.12f)
                    done -> color.copy(alpha = 0.35f)
                    else -> color
                },
                shape = RoundedCornerShape(4.dp)
            )
            .border(
                width = if (occasion || overdue) 1.dp else 0.dp,
                color = if (overdue) MaterialTheme.colorScheme.error else color,
                shape = RoundedCornerShape(4.dp)
            )
            .then(pickUpGesture)
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .testTag("calendar_week_untimed_${task.id}")
    ) {
        Text(
            text = task.title,
            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 11.sp),
            fontSize = 9.sp,
            color = if (occasion || done) color else Color.White,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (done) TextDecoration.LineThrough else null,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(1f, fill = false)
        )
        // The same mark the block carries: this entry has a deadline of its own.
        if (task.deadlineAt != null) {
            Box(
                modifier = Modifier
                    .padding(start = 3.dp)
                    .size(4.dp)
                    .background(if (occasion || done) color else Color.White.copy(alpha = 0.9f), CircleShape)
                    .testTag("calendar_week_untimed_deadline_${task.id}")
            )
        }
        // And the mark that says it comes back: one of a series, next to the deadline dot.
        if (task.isSeriesOccurrence) {
            Icon(
                imageVector = Icons.Default.Repeat,
                contentDescription = null,
                tint = if (occasion || done) color else Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .padding(start = 3.dp)
                    .size(7.dp)
                    .testTag("calendar_week_untimed_repeat_${task.id}")
            )
        }
    }
}

/** The amber the app warns with, lifted where it sits on a solid block so it still reads. */
private val RemainingAmber = Color(0xFFFFC46B)

/**
 * How long the entry under the clock has left: a quiet second line while there is time, the
 * amber the app warns with in the last five minutes, and "خلص وقتها" once the minute is up. The
 * block keeps its own colour throughout; running out is not the same as being overdue.
 */
@Composable
private fun TimeBlockRemaining(
    minutesLeft: Int?,
    onSolidColor: Boolean,
    tint: Color,
    small: Boolean,
    taskId: String,
    isArabic: Boolean
) {
    val running = minutesLeft != null
    val lastFive = minutesLeft != null && minutesLeft in 0..5
    val text = when {
        minutesLeft == null -> ""
        minutesLeft <= 0 -> if (isArabic) "خلص وقتها" else "Time is up"
        isArabic -> "باقي $minutesLeft د"
        else -> "$minutesLeft min left"
    }
    val amber = if (onSolidColor) RemainingAmber else MaterialTheme.colorScheme.tertiary
    val color = when {
        !running -> Color.Transparent
        lastFive -> amber
        onSolidColor -> Color.White.copy(alpha = 0.82f)
        else -> tint.copy(alpha = 0.85f)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontSize = if (small) 9.sp else 10.sp,
        color = color,
        fontWeight = if (lastFive) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            // The line's space is reserved on every block that could show it, so the title
            // above it never moves when the minute rolls over.
            .height(TimeGrid.REMAINING_LINE_HEIGHT)
            .wrapContentHeight(align = Alignment.Top)
            .testTag("calendar_block_remaining_$taskId")
    )
}

/**
 * Entries with no hour yet: a horizontal strip of coloured chips. They cannot sit on an hour
 * scale, and leaving them out of the week would hide them, so they keep a line of their own.
 */
@Composable
internal fun UnscheduledStrip(
    tasks: List<Task>,
    isArabic: Boolean,
    onOpen: (Task) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(
            text = if (isArabic) "بدون وقت" else "No time yet",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 3.dp)
                .testTag("calendar_unscheduled_label")
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("calendar_unscheduled_strip")
        ) {
            items(tasks, key = { it.id }) { task ->
                val color = CategoryColors.colorFor(task.category)
                val occasion = task.isOccasion
                Row(
                    modifier = Modifier
                        .then(
                            if (occasion) {
                                Modifier
                                    .background(color.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                                    .border(1.5.dp, color.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                            } else {
                                Modifier.background(
                                    color = color.copy(alpha = if (task.isCompleted) 0.35f else 1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        )
                        .clickable { onOpen(task) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("calendar_unscheduled_${task.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (occasion) color else Color.White,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // No hour to show, so the deadline takes its place.
                    task.deadlineAt?.let { deadline ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = TimeGrid.formatHourMinute(
                                java.util.Calendar.getInstance().apply { timeInMillis = deadline }
                                    .let {
                                        it.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                                            it.get(java.util.Calendar.MINUTE)
                                    }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (occasion) color.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.testTag("calendar_unscheduled_deadline_${task.id}")
                        )
                    }
                }
            }
        }
    }
}

/**
 * The scroll state both the gutter and the grid share, already scrolled to where the day is
 * instead of to midnight. It waits for the grid to be measured before it scrolls, so the first
 * frame is never stuck at the top.
 *
 * When [openAtMinutes] is given, that minute is put about a third of the way down the screen, so
 * the line for the current time sits in view with the hours around it; otherwise the grid opens
 * at [fallbackHour]. [key] restarts the scroll when the day or the week on screen changes.
 */
@Composable
internal fun rememberGridScroll(
    key: Any,
    openAtMinutes: Int?,
    fallbackHour: Int
): ScrollState {
    val scroll = rememberScrollState()
    val density = LocalDensity.current

    LaunchedEffect(key) {
        val hourPx = with(density) { TimeGrid.HOUR_HEIGHT.toPx() }
        val viewport = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val target = if (openAtMinutes == null) {
            hourPx * fallbackHour
        } else {
            // A third of the screen above the current time leaves the rest of the day below it.
            hourPx * (openAtMinutes / 60f) - viewport / 3f
        }
        scroll.scrollTo(target.toInt().coerceIn(0, scroll.maxValue.coerceAtLeast(0)))
    }
    return scroll
}

/** Minutes past midnight, kept up to date while the screen stays open. */
@Composable
internal fun rememberNowMinutes(): Int {
    var now by remember { mutableIntStateOf(TimeGrid.nowMinutes()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = TimeGrid.nowMinutes()
        }
    }
    return now
}
