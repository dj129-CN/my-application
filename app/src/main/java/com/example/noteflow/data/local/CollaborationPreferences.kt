package com.example.noteflow.data.local

import android.content.Context

class CollaborationPreferences(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var serverUrl: String
        get() = preferences.getString(KEY_SERVER_URL, null)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_SERVER_URL
        set(value) {
            preferences.edit().putString(KEY_SERVER_URL, value.trim().trimEnd('/')).apply()
        }

    var memberName: String
        get() = preferences.getString(KEY_MEMBER_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: "我"
        set(value) {
            preferences.edit().putString(KEY_MEMBER_NAME, value.trim()).apply()
        }

    var roomCode: String?
        get() = preferences.getString(KEY_ROOM_CODE, null)
        set(value) {
            preferences.edit().putString(KEY_ROOM_CODE, value).apply()
        }

    var memberId: String?
        get() = preferences.getString(KEY_MEMBER_ID, null)
        set(value) {
            preferences.edit().putString(KEY_MEMBER_ID, value).apply()
        }

    fun saveSession(serverUrl: String, memberName: String, roomCode: String, memberId: String) {
        preferences.edit()
            .putString(KEY_SERVER_URL, serverUrl.trim().trimEnd('/'))
            .putString(KEY_MEMBER_NAME, memberName.trim())
            .putString(KEY_ROOM_CODE, roomCode)
            .putString(KEY_MEMBER_ID, memberId)
            .apply()
    }

    fun clearSession() {
        preferences.edit()
            .remove(KEY_ROOM_CODE)
            .remove(KEY_MEMBER_ID)
            .apply()
    }

    companion object {
        const val DEFAULT_SERVER_URL = "http://10.0.2.2:8080"
        private const val PREFS_NAME = "collaboration"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_MEMBER_NAME = "member_name"
        private const val KEY_ROOM_CODE = "room_code"
        private const val KEY_MEMBER_ID = "member_id"
    }
}
