package com.example.ui.timer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.TimerSessionEntity
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** The kinds of sessions the user can pick when starting the timer. */
enum class SessionType(
    val titleAr: String,
    val titleEn: String,
    val icon: ImageVector,
    val tag: String
) {
    STUDY("دراسة", "Study", Icons.Filled.MenuBook, "session_study"),
    LEARNING("تعلم", "Learning", Icons.Filled.School, "session_learning"),
    WORK("عمل", "Work", Icons.Filled.Work, "session_work")
}

/** Periods the history summary can cover. `days == null` means all time. */
enum class HistoryPeriod(val days: Int?, val labelAr: String, val labelEn: String) {
    TODAY(1, "اليوم", "Today"),
    TWO_DAYS(2, "يومان", "2 days"),
    WEEK(7, "7 أيام", "7 days"),
    TEN_DAYS(10, "10 أيام", "10 days"),
    MONTH(30, "30 يومًا", "30 days"),
    ALL(null, "الكل", "All")
}

/** Start of the window: midnight of (today - (days - 1)), so "1 day" means today only. */
private fun periodStartMillis(days: Int): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, -(days - 1))
    return cal.timeInMillis
}

@Composable
fun TimerScreen(
    isArabic: Boolean,
    modifier: Modifier = Modifier,
    viewModel: TimerViewModel = viewModel()
) {
    val sessions by viewModel.sessions.collectAsState()

    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showTypeForm by rememberSaveable { mutableStateOf(false) }
    // The session is owned by the manager (and written to storage on every change), so leaving
    // this tab, closing the app or the process being killed never ends or resets it.
    val session by viewModel.session.collectAsState()
    val activeType = session?.let { current ->
        SessionType.values().firstOrNull { it.name == current.typeName }
    }
    var elapsedMs by remember {
        mutableLongStateOf(session?.elapsedMs(System.currentTimeMillis()) ?: 0L)
    }
    var restMs by remember {
        mutableLongStateOf(session?.restMs(System.currentTimeMillis()) ?: 0L)
    }

    // Wall clock, not elapsedRealtime: the numbers are right whether this screen was here or
    // not, and they keep counting while the user is on another tab. Rest keeps counting while
    // paused, which is the whole point of showing it.
    LaunchedEffect(session) {
        val current = session
        elapsedMs = current?.elapsedMs(System.currentTimeMillis()) ?: 0L
        restMs = current?.restMs(System.currentTimeMillis()) ?: 0L
        while (current != null) {
            elapsedMs = current.elapsedMs(System.currentTimeMillis())
            restMs = current.restMs(System.currentTimeMillis())
            delay(250)
        }
    }

    val timerContext = LocalContext.current

    // Android 13+ shows the ongoing session notification only with this permission.
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    val askForNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                timerContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // A focus session is watched, not interacted with: keep the screen on while
    // it runs, and let it sleep again the moment it is paused or finished.
    val timerView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(session?.isRunning) {
        timerView.keepScreenOn = session?.isRunning == true
        onDispose { timerView.keepScreenOn = false }
    }

    BackHandler(enabled = showHistory) { showHistory = false }

    if (showHistory) {
        SessionHistoryScreen(
            sessions = sessions,
            isArabic = isArabic,
            onBack = { showHistory = false },
            onDelete = { viewModel.deleteSession(it) },
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showHistory = true },
                    modifier = Modifier.testTag("timer_history_button")
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (isArabic) "جلساتك السابقة" else "Past sessions")
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (activeType == null) {
                    IdleContent(isArabic = isArabic, onStart = { showTypeForm = true })
                } else {
                    RunningContent(
                        type = activeType,
                        elapsedMs = elapsedMs,
                        restMs = restMs,
                        pauseCount = session?.pauseCount ?: 0,
                        goalMinutes = session?.goalMinutes ?: 0,
                        isRunning = session?.isRunning == true,
                        isArabic = isArabic,
                        onPauseResume = { viewModel.togglePause() },
                        onFinish = { viewModel.finish() }
                    )
                }
            }
        }
    }

    if (showTypeForm) {
        SessionTypeDialog(
            isArabic = isArabic,
            onDismiss = { showTypeForm = false },
            onConfirm = { type, goalMin ->
                showTypeForm = false
                askForNotificationPermission()
                viewModel.start(type, goalMin)
            }
        )
    }
}

@Composable
private fun IdleContent(isArabic: Boolean, onStart: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(60.dp)
                )
            }
        }
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onStart,
            modifier = Modifier.testTag("timer_start_button").height(56.dp).fillMaxWidth(0.6f),
            shape = RoundedCornerShape(28.dp)
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text(
                text = if (isArabic) "ابدأ" else "Start",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RunningContent(
    type: SessionType,
    elapsedMs: Long,
    restMs: Long,
    pauseCount: Int,
    goalMinutes: Int,
    isRunning: Boolean,
    isArabic: Boolean,
    onPauseResume: () -> Unit,
    onFinish: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    type.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (isArabic) type.titleAr else type.titleEn,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = formatElapsed(elapsedMs),
            fontSize = 56.sp,
            fontWeight = FontWeight.Bold,
            // Tabular figures so the digits do not jitter as the seconds tick.
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("timer_display")
        )
        Spacer(Modifier.height(16.dp))
        val goalMs = goalMinutes * 60_000L
        val progress = if (goalMs > 0) (elapsedMs.toFloat() / goalMs).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(0.8f).height(8.dp),
            color = if (isRunning) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.primary
            },
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        Spacer(Modifier.height(8.dp))
        // What is left is more useful than a percentage: "1:12:05 left of 2 h".
        Text(
            text = if (goalMinutes > 0) {
                val left = (goalMinutes * 60_000L - elapsedMs).coerceAtLeast(0L)
                (if (isArabic) "باقي " else "") + formatElapsed(left) +
                    (if (isArabic) " من " else " left of ") + formatHours(goalMinutes, isArabic)
            } else {
                if (isArabic) "جلسة مفتوحة" else "Open session"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("timer_goal_line")
        )
        // Rest is only worth a line once there has been some: it answers "how long was I away".
        if (restMs > 0) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = (if (isArabic) "استراحة " else "Rest ") + formatElapsed(restMs) +
                    "  ·  " + pauseLabel(pauseCount, isArabic),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.testTag("timer_rest_line")
            )
        }

        if (goalMs > 0 && elapsedMs >= goalMs) {
            Text(
                text = if (isArabic) "🎉 تم تحقيق الهدف" else "🎉 Goal reached",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("timer_goal_reached")
            )
        }
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = onPauseResume,
                modifier = Modifier.testTag("timer_pause_button")
            ) {
                Icon(
                    if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    if (isRunning) {
                        if (isArabic) "إيقاف مؤقت" else "Pause"
                    } else {
                        if (isArabic) "استئناف" else "Resume"
                    }
                )
            }
            OutlinedButton(
                onClick = onFinish,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("timer_finish_button")
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (isArabic) "إنهاء" else "Finish",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SessionTypeDialog(
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (SessionType, Int) -> Unit
) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var goalText by rememberSaveable { mutableStateOf("1") }

    val goalHours = parseHours(goalText)
    val goalValid = goalHours != null && goalHours > 0.0 && goalHours <= 24.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isArabic) "ما نوع الجلسة؟" else "What type of session?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SessionType.values().forEach { type ->
                    val isSelected = selected == type.name
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(type.tag)
                            .clickable { selected = type.name }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(type.icon, contentDescription = null)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = if (isArabic) type.titleAr else type.titleEn,
                                fontWeight = FontWeight.Medium,
                                fontSize = 16.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (isArabic) "الهدف كم ساعة؟" else "Goal: how many hours?",
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it.take(5) },
                    singleLine = true,
                    isError = !goalValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    suffix = { Text(if (isArabic) "ساعة" else "h") },
                    supportingText = {
                        if (!goalValid) {
                            Text(if (isArabic) "أدخل رقمًا بين 0.1 و 24" else "Enter a number between 0.1 and 24")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("session_goal_hours")
                )
                Spacer(Modifier.height(8.dp))
                // The common goals are one tap. These write the same decimal text the
                // field already holds, so nothing about how the goal is read changes.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "0.5" to (if (isArabic) "٣٠ د" else "30m"),
                        "1" to (if (isArabic) "ساعة" else "1h"),
                        "1.5" to (if (isArabic) "١.٥ س" else "1.5h"),
                        "2" to (if (isArabic) "ساعتان" else "2h")
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = goalText == value,
                            onClick = { goalText = value },
                            label = { Text(label, fontSize = 13.sp) },
                            modifier = Modifier.testTag("goal_preset_$value")
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected != null && goalValid,
                onClick = {
                    val type = SessionType.values().firstOrNull { it.name == selected }
                    if (type != null && goalHours != null) {
                        onConfirm(type, Math.round(goalHours * 60).toInt().coerceAtLeast(1))
                    }
                },
                modifier = Modifier.testTag("session_confirm")
            ) { Text(if (isArabic) "ابدأ الجلسة" else "Start session") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isArabic) "إلغاء" else "Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionHistoryScreen(
    sessions: List<TimerSessionEntity>,
    isArabic: Boolean,
    onBack: () -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var sessionToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var periodName by rememberSaveable { mutableStateOf(HistoryPeriod.WEEK.name) }
    val period = HistoryPeriod.values().firstOrNull { it.name == periodName } ?: HistoryPeriod.WEEK
    val filtered = remember(sessions, period) {
        val days = period.days
        if (days == null) sessions
        else {
            val start = periodStartMillis(days)
            sessions.filter { it.startedAt >= start }
        }
    }
    val dateFormat = remember(isArabic) {
        SimpleDateFormat("EEE d MMM yyyy، h:mm a", if (isArabic) Locale("ar") else Locale.getDefault())
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("history_back")) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (isArabic) "رجوع" else "Back"
                )
            }
            Text(
                text = if (isArabic) "جلساتك السابقة" else "Your past sessions",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // Period selector
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 8.dp).testTag("history_period_row")
        ) {
            items(HistoryPeriod.values().toList()) { p ->
                FilterChip(
                    selected = p == period,
                    onClick = { periodName = p.name },
                    label = { Text(if (isArabic) p.labelAr else p.labelEn) },
                    modifier = Modifier.testTag("period_" + p.name.lowercase())
                )
            }
        }

        // Per-type summary: time spent and goal completion
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("history_summary")
        ) {
            SessionType.values().forEach { type ->
                val ofType = filtered.filter { it.type == type.name }
                val spentMs = ofType.sumOf { it.durationMs }
                val goalMs = ofType.sumOf { it.goalMinutes * 60_000L }
                val percent = if (goalMs > 0) (spentMs * 100 / goalMs).toInt() else null
                Card(modifier = Modifier.weight(1f).testTag("summary_" + type.name.lowercase())) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            type.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isArabic) type.titleAr else type.titleEn,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatDuration(spentMs, isArabic),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { ((percent ?: 0) / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (percent != null) "$percent%" else "—",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (sessions.isEmpty()) {
                        if (isArabic) "لا توجد جلسات بعد" else "No sessions yet"
                    } else {
                        if (isArabic) "لا توجد جلسات في هذه المدة" else "No sessions in this period"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("history_empty")
                )
            }
        } else {
            Text(
                text = (if (isArabic) "إجمالي الوقت: " else "Total time: ") +
                    formatElapsed(filtered.sumOf { it.durationMs }) +
                    "  •  " + filtered.size + (if (isArabic) " جلسة" else " sessions"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).testTag("history_list")
            ) {
                items(filtered, key = { it.id }) { session ->
                    val type = SessionType.values().firstOrNull { it.name == session.type }
                    val reached = session.durationMs >= session.goalMinutes * 60_000L
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                type?.icon ?: Icons.Filled.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = type?.let { if (isArabic) it.titleAr else it.titleEn } ?: session.type,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = dateFormat.format(Date(session.startedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatElapsed(session.durationMs) + "  /  " +
                                        formatHours(session.goalMinutes, isArabic),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                // One line, three facts: how often he paused, how long he
                                // rested, and the focus the session actually earned.
                                if (session.pauseCount > 0 || session.restMs > 0) {
                                    Text(
                                        text = pauseLabel(session.pauseCount, isArabic) +
                                            "  ·  " + (if (isArabic) "راحة " else "rest ") +
                                            formatDuration(session.restMs, isArabic) +
                                            "  ·  " + (if (isArabic) "تركيز " else "focus ") +
                                            formatDuration(session.durationMs, isArabic),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("history_pauses_${session.id}")
                                    )
                                }
                                if (reached) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            text = if (isArabic) "تحقق الهدف" else "Goal reached",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { sessionToDelete = session.id }) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = if (isArabic) "حذف" else "Delete",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    sessionToDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            title = { Text(if (isArabic) "حذف الجلسة؟" else "Delete session?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(id)
                    sessionToDelete = null
                }) { Text(if (isArabic) "حذف" else "Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { sessionToDelete = null }) { Text(if (isArabic) "إلغاء" else "Cancel") }
            }
        )
    }
}

/** Parses "1.5", "1,5" and Arabic-Indic digits ("١٫٥") into hours. */
private fun parseHours(text: String): Double? {
    val normalized = buildString {
        text.trim().forEach { c ->
            append(
                when (c) {
                    in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                    ',', '\u066B', '\u066C' -> '.'
                    else -> c
                }
            )
        }
    }
    return normalized.toDoubleOrNull()
}

/** Arabic counts pauses like any counted noun: 1, the dual, 3-10, then the singular again. */
private fun pauseLabel(count: Int, isArabic: Boolean): String {
    if (!isArabic) return if (count == 1) "1 pause" else "$count pauses"
    return when (count) {
        0 -> "بلا توقفات"
        1 -> "توقف واحد"
        2 -> "توقفان"
        in 3..10 -> "$count توقفات"
        else -> "$count توقف"
    }
}

internal fun formatHours(minutes: Int, isArabic: Boolean): String {
    val whole = minutes % 60 == 0
    val text = if (whole) (minutes / 60).toString()
    else "%.1f".format(Locale.US, minutes / 60.0).trimEnd('0').trimEnd('.')
    if (!isArabic) return "$text h"
    // Arabic counts hours differently by number: 1 ساعة, 2 ساعتان (dual, no
    // numeral), 3-10 ساعات, 11 and up back to ساعة.
    val n = minutes / 60
    return when {
        !whole -> "$text ساعة"
        n == 1 -> "ساعة"
        n == 2 -> "ساعتان"
        n in 3..10 -> "$text ساعات"
        else -> "$text ساعة"
    }
}

private fun formatDuration(ms: Long, isArabic: Boolean): String {
    val totalMinutes = ms / 60_000
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h == 0L -> "$m" + if (isArabic) " د" else " m"
        m == 0L -> "$h" + if (isArabic) " س" else " h"
        else -> if (isArabic) "$h س $m د" else "${h}h ${m}m"
    }
}

private fun formatElapsed(ms: Long): String {
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return "%02d:%02d:%02d".format(h, m, s)
}
