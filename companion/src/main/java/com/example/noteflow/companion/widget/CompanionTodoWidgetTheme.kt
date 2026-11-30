package com.example.noteflow.companion.widget

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import com.example.noteflow.companion.R
import com.example.noteflow.companion.util.CompanionThemeMode

data class CompanionTodoWidgetPalette(
    @DrawableRes val background: Int,
    @ColorRes val title: Int,
    @ColorRes val secondary: Int,
    @ColorRes val accent: Int,
    @IdRes val progressBarId: Int,
)

object CompanionTodoWidgetTheme {

    fun palette(mode: CompanionThemeMode): CompanionTodoWidgetPalette = when (mode) {
        CompanionThemeMode.DARK -> CompanionTodoWidgetPalette(
            background = R.drawable.bg_companion_todo_dark,
            title = R.color.companion_todo_dark_title,
            secondary = R.color.companion_todo_dark_secondary,
            accent = R.color.companion_todo_dark_accent,
            progressBarId = R.id.todoProgressDark,
        )
        CompanionThemeMode.BLUE -> CompanionTodoWidgetPalette(
            background = R.drawable.bg_companion_todo_blue,
            title = R.color.companion_todo_blue_title,
            secondary = R.color.companion_todo_blue_secondary,
            accent = R.color.companion_todo_blue_accent,
            progressBarId = R.id.todoProgressBlue,
        )
        CompanionThemeMode.LIGHT,
        CompanionThemeMode.UNKNOWN,
        -> CompanionTodoWidgetPalette(
            background = R.drawable.bg_companion_todo_light,
            title = R.color.companion_todo_light_title,
            secondary = R.color.companion_todo_light_secondary,
            accent = R.color.companion_todo_light_accent,
            progressBarId = R.id.todoProgressLight,
        )
    }
}
