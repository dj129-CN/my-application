package com.example.noteflow.companion.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The main app sends this explicit refresh action after each note write. The
 * receiver is exported but protected by a signature permission declared for the
 * ecosystem (see the main app manifest).
 */
class CompanionRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.d(TAG, "Companion refresh received: $action")
        val update: suspend (Context) -> Unit = when (action) {
            ACTION_REFRESH_WIDGET -> { ctx -> CompanionWidgetUpdater.updateAll(ctx) }
            ACTION_REFRESH_TODO_WIDGET, ACTION_REFRESH_THEME -> { ctx ->
                CompanionTodoWidgetUpdater.updateAll(ctx)
            }
            else -> return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                update(context)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                Log.w(TAG, "Cross-app widget refresh failed for $action", throwable)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "CompanionRefresh"
        const val ACTION_REFRESH_WIDGET =
            "com.example.noteflow.companion.action.REFRESH_WIDGET"
        const val ACTION_REFRESH_TODO_WIDGET =
            "com.example.noteflow.companion.action.REFRESH_TODO_WIDGET"
        const val ACTION_REFRESH_THEME =
            "com.example.noteflow.companion.action.REFRESH_THEME"
    }
}
