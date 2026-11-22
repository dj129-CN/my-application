package com.example.noteflow.widget

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.example.noteflow.R
import com.example.noteflow.util.ThemeMode
import com.example.noteflow.util.ThemePreferences

data class WidgetPalette(
    @DrawableRes val background: Int,
    @DrawableRes val statusBackground: Int,
    @ColorRes val textPrimary: Int,
    @ColorRes val textSecondary: Int,
    @ColorRes val accent: Int,
)

/**
 * Maps the app's three theme modes to RemoteViews-safe resources. Kept in one
 * place so every widget (note, 4x1 todo, 2x2 quick actions) stays in sync.
 */
object WidgetTheme {

    fun mode(context: Context): ThemeMode = ThemePreferences(context).mode

    fun palette(context: Context): WidgetPalette = when (mode(context)) {
        ThemeMode.LIGHT -> WidgetPalette(
            background = R.drawable.bg_widget_light,
            statusBackground = R.drawable.bg_widget_status_light,
            textPrimary = R.color.widget_light_text_primary,
            textSecondary = R.color.widget_light_text_secondary,
            accent = R.color.widget_light_accent,
        )
        ThemeMode.DARK -> WidgetPalette(
            background = R.drawable.bg_widget_dark,
            statusBackground = R.drawable.bg_widget_status_dark,
            textPrimary = R.color.widget_dark_text_primary,
            textSecondary = R.color.widget_dark_text_secondary,
            accent = R.color.widget_dark_accent,
        )
        ThemeMode.BLUE -> WidgetPalette(
            background = R.drawable.bg_widget_blue,
            statusBackground = R.drawable.bg_widget_status_blue,
            textPrimary = R.color.widget_blue_text_primary,
            textSecondary = R.color.widget_blue_text_secondary,
            accent = R.color.widget_blue_accent,
        )
    }

    fun refreshIcon(mode: ThemeMode): Int = when (mode) {
        ThemeMode.DARK -> R.drawable.ic_todo_widget_refresh_dark
        ThemeMode.BLUE -> R.drawable.ic_todo_widget_refresh_blue
        ThemeMode.LIGHT -> R.drawable.ic_todo_widget_refresh_light
    }

    fun quickAddIcon(mode: ThemeMode): Int = when (mode) {
        ThemeMode.DARK -> R.drawable.ic_todo_quick_add_dark
        ThemeMode.BLUE -> R.drawable.ic_todo_quick_add_blue
        ThemeMode.LIGHT -> R.drawable.ic_todo_quick_add
    }

    fun quickListIcon(mode: ThemeMode): Int = when (mode) {
        ThemeMode.DARK -> R.drawable.ic_todo_quick_list_dark
        ThemeMode.BLUE -> R.drawable.ic_todo_quick_list_blue
        ThemeMode.LIGHT -> R.drawable.ic_todo_quick_list
    }

    fun quickCompleteIcon(mode: ThemeMode): Int = when (mode) {
        ThemeMode.DARK -> R.drawable.ic_todo_quick_complete_dark
        ThemeMode.BLUE -> R.drawable.ic_todo_quick_complete_blue
        ThemeMode.LIGHT -> R.drawable.ic_todo_quick_complete
    }
}
