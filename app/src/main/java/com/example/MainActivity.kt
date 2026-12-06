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
    override fun onStart() {
        super.onStart()
        try {
            com.example.data.AppContainer.initialize(applicationContext)
            com.example.data.AppContainer.requestSyncOnForeground(applicationContext)
            lifecycleScope.launch(Dispatchers.IO) {
                com.example.notification.TaskNotificationScheduler.rescheduleAll(applicationContext)
            }
        } catch (_: Exception) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.data.AppContainer.initialize(applicationContext)
        // Seed once, then safely reorder unchanged legacy schedule rows, including later sync pulls.
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                com.example.data.StudyPlanSeeder.seedIfNeeded(
                    applicationContext,
                    com.example.data.AppContainer.taskRepository
                )
            } catch (_: Exception) {}
        }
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
                    isDarkTheme = isDarkTheme,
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
