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

data class CompanionWeather(
    val city: String,
    val condition: String,
    val temperatureC: Int,
    val humidity: Int,
    val highC: Int,
    val lowC: Int,
    val forecast: String,
    val source: String,
    val updatedAt: Long,
)

data class CompanionCollaboration(
    val total: Int,
    val completed: Int,
    val percent: Int,
    val label: String,
    val updatedAt: Long,
)

sealed interface MainDataState {
    data object MainNotInstalled : MainDataState
    data object PermissionDenied : MainDataState
    data class Empty(
        val weather: CompanionWeather?,
        val theme: CompanionThemeMode,
        val collaboration: CompanionCollaboration?,
    ) : MainDataState
    data class Connected(
        val todos: List<CompanionTodo>,
        val weather: CompanionWeather?,
        val theme: CompanionThemeMode,
        val collaboration: CompanionCollaboration?,
    ) : MainDataState
    data object Error : MainDataState
}

/**
 * Unified read/write bridge to the main app's TodoContentProvider. Four data
 * families are read here: todos, weather, theme and collaboration progress.
 * The companion owns no database and never performs network I/O.
 */
class MainDataResolver(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    fun loadState(): MainDataState {
        if (!MainAppContract.isInstalled(appContext)) {
            return MainDataState.MainNotInstalled
        }
        return try {
            val theme = queryTheme()
            val todos = queryTodos()
            val weather = queryWeather()
            val collaboration = queryCollaboration()
            if (todos.isEmpty()) {
                MainDataState.Empty(weather, theme, collaboration)
            } else {
                MainDataState.Connected(todos, weather, theme, collaboration)
            }
        } catch (_: SecurityException) {
            MainDataState.PermissionDenied
        } catch (_: Exception) {
            MainDataState.Error
        }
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

    fun queryWeather(): CompanionWeather? {
        val projection = arrayOf(
            COLUMN_WEATHER_CITY,
            COLUMN_WEATHER_CONDITION,
            COLUMN_WEATHER_TEMPERATURE,
            COLUMN_WEATHER_HUMIDITY,
            COLUMN_WEATHER_HIGH,
            COLUMN_WEATHER_LOW,
            COLUMN_WEATHER_FORECAST,
            COLUMN_WEATHER_SOURCE,
            COLUMN_WEATHER_UPDATED_AT,
        )
        return resolver.query(
            MainAppContract.weatherUri,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            CompanionWeather(
                city = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_CITY))
                    .orEmpty(),
                condition = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_CONDITION))
                    .orEmpty(),
                temperatureC = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_TEMPERATURE)),
                humidity = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_HUMIDITY)),
                highC = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_HIGH)),
                lowC = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_LOW)),
                forecast = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_FORECAST))
                    .orEmpty(),
                source = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_SOURCE))
                    .orEmpty(),
                updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_WEATHER_UPDATED_AT)),
            )
        }
    }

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

    fun queryCollaboration(): CompanionCollaboration? {
        val projection = arrayOf(
            COLUMN_COLLAB_TOTAL,
            COLUMN_COLLAB_COMPLETED,
            COLUMN_COLLAB_PERCENT,
            COLUMN_COLLAB_LABEL,
            COLUMN_COLLAB_UPDATED_AT,
        )
        return resolver.query(
            MainAppContract.collaborationUri,
            projection,
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            CompanionCollaboration(
                total = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_COLLAB_TOTAL)),
                completed = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_COLLAB_COMPLETED)),
                percent = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_COLLAB_PERCENT)),
                label = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_COLLAB_LABEL))
                    .orEmpty(),
                updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_COLLAB_UPDATED_AT)),
            )
        }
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
        const val COLUMN_WEATHER_CITY = "city"
        const val COLUMN_WEATHER_CONDITION = "condition"
        const val COLUMN_WEATHER_TEMPERATURE = "temperature_c"
        const val COLUMN_WEATHER_HUMIDITY = "humidity"
        const val COLUMN_WEATHER_HIGH = "high_c"
        const val COLUMN_WEATHER_LOW = "low_c"
        const val COLUMN_WEATHER_FORECAST = "forecast"
        const val COLUMN_WEATHER_SOURCE = "source"
        const val COLUMN_WEATHER_UPDATED_AT = "updated_at"
        const val COLUMN_COLLAB_TOTAL = "total"
        const val COLUMN_COLLAB_COMPLETED = "completed"
        const val COLUMN_COLLAB_PERCENT = "percent"
        const val COLUMN_COLLAB_LABEL = "label"
        const val COLUMN_COLLAB_UPDATED_AT = "updated_at"
        const val PRIORITY_MEDIUM = "MEDIUM"
    }
}
