package com.example.noteflow.util

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate

/**
 * Built-in app themes. All three are explicit choices; the legacy "system"
 * preference is migrated to LIGHT/DARK on first read.
 */
enum class ThemeMode(
    val storageValue: String,
    val nightMode: Int,
) {
    LIGHT("light", AppCompatDelegate.MODE_NIGHT_NO),
    DARK("dark", AppCompatDelegate.MODE_NIGHT_YES),
    BLUE("blue", AppCompatDelegate.MODE_NIGHT_NO),
    ;

    companion object {
        fun fromStorage(value: String?): ThemeMode = when (value) {
            DARK.storageValue -> DARK
            BLUE.storageValue -> BLUE
            else -> LIGHT
        }
    }
}

/**
 * Persisted app-wide theme preference. Widgets cannot read AppCompat's night
 * mode, so they resolve the selected mode through this store as well.
 */
class ThemePreferences(context: Context) {

    private val appContext = context.applicationContext
    private val preferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() {
            val raw = preferences.getString(KEY_MODE, null)
            if (raw == LEGACY_SYSTEM) {
                val dark = (appContext.resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val migrated = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
                preferences.edit().putString(KEY_MODE, migrated.storageValue).apply()
                return migrated
            }
            return ThemeMode.fromStorage(raw)
        }
        set(value) {
            preferences.edit().putString(KEY_MODE, value.storageValue).apply()
        }

    fun isDark(): Boolean = mode == ThemeMode.DARK

    companion object {
        private const val PREFS_NAME = "note_theme"
        private const val KEY_MODE = "theme_mode"
        private const val LEGACY_SYSTEM = "system"
    }
}
