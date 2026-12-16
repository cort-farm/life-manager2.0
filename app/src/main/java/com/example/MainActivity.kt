package com.example

import android.os.Bundle
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.settings.AppSettings
import com.example.settings.ThemeMode
import com.example.ui.MainScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        /** The day a tap on the widget asked for. */
        const val EXTRA_WIDGET_DAY = "widget_day"

        /**
         * True until the first activity of this process has been created. A rotation keeps the
         * process, so it is false there and the screen keeps what he was looking at; a fresh
         * launch, including one after the process was killed, starts true and opens the calendar
         * on the month.
         */
        @Volatile
        private var freshProcess = true
    }

    override fun onStart() {
        super.onStart()
        try {
            com.example.data.AppContainer.initialize(applicationContext)
            com.example.data.AppContainer.requestSyncOnForeground(applicationContext)
            // A focus session that was running when the app closed comes back with its notification.
            com.example.data.AppContainer.timerSessionManager.restore()
            lifecycleScope.launch(Dispatchers.IO) {
                com.example.notification.TaskNotificationScheduler.rescheduleAll(applicationContext)
            }
            // The widget repaints whenever the app comes forward, so it never lags behind.
            com.example.widget.WidgetRefresh.refresh(applicationContext)
            com.example.widget.WidgetRefresh.schedule(applicationContext)
        } catch (_: Exception) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Read once: a launch that follows a killed process is still a launch to him.
        val coldStart = freshProcess
        freshProcess = false
        // A tap on the widget opens the app on that entry's day.
        var widgetDay by mutableStateOf(intent?.getLongExtra(EXTRA_WIDGET_DAY, -1L)?.takeIf { it > 0L })
        com.example.data.AppContainer.initialize(applicationContext)
        setContent {
            val context = LocalContext.current
            val settings = remember { AppSettings(context) }
            val systemDark = isSystemInDarkTheme()
            // The theme choice is stored on the device, so it survives restarts.
            var themeMode by remember { mutableStateOf(settings.themeMode) }
            val isDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Status/navigation bar icons follow the in-app theme (not the system one)
            DisposableEffect(isDarkTheme) {
                val style = SystemBarStyle.auto(
                    lightScrim = AndroidColor.TRANSPARENT,
                    darkScrim = AndroidColor.TRANSPARENT,
                    detectDarkMode = { isDarkTheme }
                )
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                MainScreen(
                    coldStart = coldStart,
                    isDarkTheme = isDarkTheme,
                    widgetDay = widgetDay,
                    onToggleTheme = {
                        val nextMode = if (isDarkTheme) ThemeMode.LIGHT else ThemeMode.DARK
                        themeMode = nextMode
                        settings.setThemeMode(nextMode)
                    }
                )
            }
        }
    }
}
