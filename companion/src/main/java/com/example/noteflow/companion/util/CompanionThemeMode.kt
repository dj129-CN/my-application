package com.example.noteflow.companion.util

import androidx.annotation.StringRes
import com.example.noteflow.companion.R

/**
 * Theme modes exposed by the main app's /theme provider endpoint. UNKNOWN is a
 * companion-only fallback, never written back to the main app.
 */
enum class CompanionThemeMode(
    val apiValue: String,
    @StringRes val labelRes: Int,
) {
    LIGHT("light", R.string.companion_theme_light),
    DARK("dark", R.string.companion_theme_dark),
    BLUE("blue", R.string.companion_theme_blue),
    UNKNOWN("unknown", R.string.companion_theme_unknown),
    ;

    companion object {
        fun fromApi(value: String?): CompanionThemeMode =
            entries.firstOrNull { it.apiValue == value } ?: UNKNOWN
    }
}
