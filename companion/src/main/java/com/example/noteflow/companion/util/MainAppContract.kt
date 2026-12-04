package com.example.noteflow.companion.util

import android.content.Context
import android.net.Uri
import com.example.noteflow.companion.BuildConfig

/**
 * The companion's only integration surface with the main app. Values are
 * generated per build type so debug/release packages never cross-connect.
 */
object MainAppContract {

    val packageName: String = BuildConfig.MAIN_PACKAGE
    val noteAuthority: String = BuildConfig.MAIN_NOTE_AUTHORITY
    val todoAuthority: String = BuildConfig.MAIN_TODO_AUTHORITY

    val todosUri: Uri = Uri.parse("content://$todoAuthority/todos")
    val themeUri: Uri = Uri.parse("content://$todoAuthority/theme")
    val weatherUri: Uri = Uri.parse("content://$todoAuthority/weather")
    val collaborationUri: Uri = Uri.parse("content://$todoAuthority/collaboration")

    const val TODO_LIST_DEEP_LINK = "todo://app/list"
    const val TODO_ADD_DEEP_LINK = "todo://app/add"

    fun todoDetailDeepLink(todoId: Long): String = "todo://app/detail?id=$todoId"

    fun isInstalled(context: Context): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: Exception) {
        false
    }
}
