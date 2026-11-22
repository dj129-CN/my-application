package com.example.noteflow.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Theme changes are delivered as a same-package broadcast so every widget type
 * refreshes its RemoteViews with the new palette.
 */
class WidgetThemeChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_THEME_CHANGED) {
            WidgetRefreshManager.refreshAll(context)
        }
    }

    companion object {
        const val ACTION_THEME_CHANGED =
            "com.example.noteflow.action.WIDGET_THEME_CHANGED"

        fun notifyThemeChanged(context: Context) {
            val intent = Intent(ACTION_THEME_CHANGED).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(intent)
        }
    }
}
