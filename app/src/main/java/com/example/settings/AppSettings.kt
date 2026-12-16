package com.example.settings

import android.content.Context
import android.content.SharedPreferences

/** Which theme the user picked. SYSTEM follows the phone setting. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * Stores the two interface settings that must survive an app restart: the language and the theme.
 * Both live in SharedPreferences, so the app opens the way the user left it.
 */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Interface language. Arabic is the default for a fresh install. */
    val isArabic: Boolean
        get() = prefs.getBoolean(KEY_IS_ARABIC, true)

    fun setArabic(isArabic: Boolean) {
        prefs.edit().putBoolean(KEY_IS_ARABIC, isArabic).apply()
    }

    /** Stored theme choice. A fresh install follows the phone setting. */
    val themeMode: ThemeMode
        get() {
            val stored = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
            return try {
                ThemeMode.valueOf(stored ?: ThemeMode.SYSTEM.name)
            } catch (_: IllegalArgumentException) {
                ThemeMode.SYSTEM
            }
        }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    /** Whether completed entries are shown in the calendar. They are out of the way by default. */
    val showCompleted: Boolean
        get() = prefs.getBoolean(KEY_SHOW_COMPLETED, false)

    fun setShowCompleted(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_COMPLETED, show).apply()
    }

    companion object {
        private const val PREFS_NAME = "life_manager_app_settings"
        private const val KEY_IS_ARABIC = "is_arabic"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SHOW_COMPLETED = "show_completed"
    }
}
