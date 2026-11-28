package com.example.noteflow.companion.util

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.BaseColumns

data class CompanionTodo(
    val id: Long,
    val title: String,
    val content: String,
    val createdAt: Long,
    val isCompleted: Boolean,
    val priority: String,
)

sealed interface CompanionConnectionState {
    data object MainNotInstalled : CompanionConnectionState
    data object PermissionDenied : CompanionConnectionState
    data object Empty : CompanionConnectionState
    data class Connected(val todos: List<CompanionTodo>) : CompanionConnectionState
    data object Error : CompanionConnectionState
}

/**
 * Thin ContentResolver wrapper around the main app's TodoContentProvider.
 *
 * The companion owns no database: every read/write below goes through the
 * signature-protected provider. SecurityException is intentionally surfaced
 * so the UI can distinguish "permission/signature mismatch" from an empty list.
 */
class TodoResolver(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    fun loadConnection(): CompanionConnectionState {
        if (!MainAppContract.isInstalled(appContext)) {
            return CompanionConnectionState.MainNotInstalled
        }

        return try {
            val todos = queryTodos()
            if (todos.isEmpty()) {
                CompanionConnectionState.Empty
            } else {
                CompanionConnectionState.Connected(todos)
            }
        } catch (_: SecurityException) {
            CompanionConnectionState.PermissionDenied
        } catch (_: Exception) {
            CompanionConnectionState.Error
        }
    }

    /** Theme query has a safe UNKNOWN fallback so a theme failure never hides todos. */
    fun queryTheme(): CompanionThemeMode {
        val projection = arrayOf(COLUMN_THEME_MODE)
        return resolver.query(
            MainAppContract.themeUri,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                CompanionThemeMode.fromApi(cursor.getString(0))
            } else {
                CompanionThemeMode.UNKNOWN
            }
        } ?: CompanionThemeMode.UNKNOWN
    }

    fun queryTodos(): List<CompanionTodo> {
        val projection = arrayOf(
            BaseColumns._ID,
            COLUMN_TITLE,
            COLUMN_CONTENT,
            COLUMN_CREATED_AT,
            COLUMN_IS_COMPLETED,
            COLUMN_PRIORITY,
        )
        return resolver.query(
            MainAppContract.todosUri,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(COLUMN_TITLE)
            val contentColumn = cursor.getColumnIndexOrThrow(COLUMN_CONTENT)
            val createdColumn = cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)
            val completedColumn = cursor.getColumnIndexOrThrow(COLUMN_IS_COMPLETED)
            val priorityColumn = cursor.getColumnIndexOrThrow(COLUMN_PRIORITY)
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        CompanionTodo(
                            id = cursor.getLong(idColumn),
                            title = cursor.getString(titleColumn).orEmpty(),
                            content = cursor.getString(contentColumn).orEmpty(),
                            createdAt = cursor.getLong(createdColumn),
                            isCompleted = cursor.getInt(completedColumn) != 0,
                            priority = cursor.getString(priorityColumn).orEmpty(),
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    /** Demonstrates the provider insert path; the generated id lives in the main app. */
    fun insertTodo(
        title: String,
        content: String = "",
        priority: String = PRIORITY_MEDIUM,
    ): Long {
        require(title.isNotBlank()) { "Todo title must not be blank" }
        val values = ContentValues().apply {
            put(COLUMN_TITLE, title.trim())
            put(COLUMN_CONTENT, content)
            put(COLUMN_PRIORITY, priority)
        }
        val uri = resolver.insert(MainAppContract.todosUri, values)
            ?: error("Main app provider returned no URI")
        return ContentUris.parseId(uri)
    }

    /** Demonstrates the provider update path for an existing main-app todo. */
    fun updateTodoCompletion(todoId: Long, completed: Boolean): Int {
        val values = ContentValues().apply {
            put(COLUMN_IS_COMPLETED, if (completed) 1 else 0)
        }
        return resolver.update(uriFor(todoId), values, null, null)
    }

    fun uriFor(todoId: Long): Uri = ContentUris.withAppendedId(MainAppContract.todosUri, todoId)

    private companion object {
        const val COLUMN_TITLE = "title"
        const val COLUMN_CONTENT = "content"
        const val COLUMN_CREATED_AT = "created_at"
        const val COLUMN_IS_COMPLETED = "is_completed"
        const val COLUMN_PRIORITY = "priority"
        const val COLUMN_THEME_MODE = "mode"
        const val PRIORITY_MEDIUM = "MEDIUM"
    }
}
