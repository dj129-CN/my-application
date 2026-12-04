package com.example.noteflow.data.local

import android.content.Context
import com.example.noteflow.network.CollaborationRoom

data class CollaborationSnapshot(
    val roomCode: String,
    val total: Int,
    val completed: Int,
    val percent: Int,
    val label: String,
    val updatedAt: Long,
)

/** Main-app cache exposed to the companion through the collaboration URI. */
class CollaborationSnapshotStore(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(room: CollaborationRoom) {
        preferences.edit()
            .putString(KEY_ROOM_CODE, room.roomCode)
            .putInt(KEY_TOTAL, room.progress.total)
            .putInt(KEY_COMPLETED, room.progress.completed)
            .putInt(KEY_PERCENT, room.progress.percent)
            .putString(KEY_LABEL, room.progress.label)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    fun snapshot(): CollaborationSnapshot = CollaborationSnapshot(
        roomCode = preferences.getString(KEY_ROOM_CODE, null).orEmpty(),
        total = preferences.getInt(KEY_TOTAL, 0),
        completed = preferences.getInt(KEY_COMPLETED, 0),
        percent = preferences.getInt(KEY_PERCENT, 0),
        label = preferences.getString(KEY_LABEL, null)
            ?: "未加入协作",
        updatedAt = preferences.getLong(KEY_UPDATED_AT, 0L),
    )

    companion object {
        private const val PREFS_NAME = "collaboration_snapshot"
        private const val KEY_ROOM_CODE = "room_code"
        private const val KEY_TOTAL = "total"
        private const val KEY_COMPLETED = "completed"
        private const val KEY_PERCENT = "percent"
        private const val KEY_LABEL = "label"
        private const val KEY_UPDATED_AT = "updated_at"
    }
}
