package com.example.noteflow.util

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.noteflow.R
import com.example.noteflow.ui.MainActivity

/**
 * Optional sync-result notification. If POST_NOTIFICATIONS is denied the sync
 * still runs; only this notification is skipped.
 */
object SyncNotification {

    private const val TAG = "SyncNotification"
    private const val CHANNEL_ID = "sync_status"
    private const val NOTIFICATION_ID = 1001
    private const val REQUEST_OPEN_NOTES = 1002

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_sync),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.notification_channel_sync_description)
                },
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun showResult(context: Context, noteCount: Int, success: Boolean) {
        if (!PermissionStatus.hasNotificationPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(NoteDeepLinks.OPEN_NOTES)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_NOTES,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = context.getString(
            if (success) R.string.notification_sync_success_title
            else R.string.notification_sync_failure_title,
        )
        val text = if (success) {
            context.getString(R.string.notification_sync_success_text, noteCount)
        } else {
            context.getString(R.string.notification_sync_failure_text)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (throwable: Throwable) {
            Log.w(TAG, "Unable to post sync notification", throwable)
        }
    }
}
