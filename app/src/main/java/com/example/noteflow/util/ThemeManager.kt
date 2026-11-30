package com.example.noteflow.util

import android.app.Activity
import androidx.appcompat.app.AppCompatDelegate
import com.example.noteflow.R
import com.example.noteflow.provider.TodoContentProvider
import com.example.noteflow.widget.CompanionBridge
import com.example.noteflow.widget.WidgetThemeChangeReceiver

/**
 * Applies the persisted theme to activities and performs instant switching.
 *
 * Activity themes are set before super.onCreate so every page (and every
 * fragment inflated afterwards) uses the selected palette. Widgets are told to
 * refresh through a same-package broadcast.
 */
object ThemeManager {

    fun applyActivityTheme(activity: Activity) {
        val mode = ThemePreferences(activity).mode
        activity.setTheme(
            if (mode == ThemeMode.BLUE) {
                R.style.Theme_NoteFlow_Blue
            } else {
                R.style.Theme_NoteFlow
            },
        )
    }

    fun switchTheme(activity: Activity, mode: ThemeMode) {
        val preferences = ThemePreferences(activity)
        if (preferences.mode == mode) return

        preferences.mode = mode
        TodoContentProvider.notifyThemeChanged(activity)
        WidgetThemeChangeReceiver.notifyThemeChanged(activity)
        CompanionBridge.notifyThemeChanged(activity)

        if (AppCompatDelegate.getDefaultNightMode() != mode.nightMode) {
            AppCompatDelegate.setDefaultNightMode(mode.nightMode)
        } else {
            // LIGHT and BLUE share MODE_NIGHT_NO, so AppCompat will not
            // recreate by itself. Recreate explicitly to apply the overlay.
            activity.recreate()
        }
    }
}
