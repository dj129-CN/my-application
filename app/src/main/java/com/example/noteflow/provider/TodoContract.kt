package com.example.noteflow.provider

import android.content.ContentUris
import android.net.Uri
import android.provider.BaseColumns
import com.example.noteflow.BuildConfig

/**
 * Public, controlled IPC contract for todos.
 *
 * URI forms:
 * - content://<authority>/todos
 * - content://<authority>/todos?completed=true|false
 * - content://<authority>/todos/<id>
 *
 * Observers should register on [CONTENT_URI]; the provider notifies both the
 * collection and the concrete item URI after mutations.
 */
object TodoContract {

    const val PATH_TODOS = "todos"
    const val PATH_THEME = "theme"
    const val PATH_WEATHER = "weather"
    const val PATH_COLLABORATION = "collaboration"
    const val QUERY_COMPLETED = "completed"

    const val COLUMN_THEME_MODE = "mode"
    const val COLUMN_THEME_IS_DARK = "is_dark"

    const val COLUMN_WEATHER_CITY = "city"
    const val COLUMN_WEATHER_CONDITION = "condition"
    const val COLUMN_WEATHER_TEMPERATURE = "temperature_c"
    const val COLUMN_WEATHER_HUMIDITY = "humidity"
    const val COLUMN_WEATHER_HIGH = "high_c"
    const val COLUMN_WEATHER_LOW = "low_c"
    const val COLUMN_WEATHER_FORECAST = "forecast"
    const val COLUMN_WEATHER_SUMMARY = "summary"
    const val COLUMN_WEATHER_SOURCE = "source"
    const val COLUMN_WEATHER_UPDATED_AT = "updated_at"

    const val COLUMN_COLLAB_TOTAL = "total"
    const val COLUMN_COLLAB_COMPLETED = "completed"
    const val COLUMN_COLLAB_PERCENT = "percent"
    const val COLUMN_COLLAB_LABEL = "label"
    const val COLUMN_COLLAB_UPDATED_AT = "updated_at"

    const val COLUMN_TITLE = "title"
    const val COLUMN_CONTENT = "content"
    const val COLUMN_CREATED_AT = "created_at"
    const val COLUMN_IS_COMPLETED = "is_completed"
    const val COLUMN_PRIORITY = "priority"

    const val PRIORITY_LOW = "LOW"
    const val PRIORITY_MEDIUM = "MEDIUM"
    const val PRIORITY_HIGH = "HIGH"

    val AUTHORITY: String = "${BuildConfig.APPLICATION_ID}.todo"
    val PERMISSION: String = "${BuildConfig.APPLICATION_ID}.permission.ACCESS_TODOS"

    val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_TODOS")
    val THEME_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_THEME")
    val WEATHER_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_WEATHER")
    val COLLABORATION_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_COLLABORATION")

    val MIME_TYPE_DIR: String = "vnd.android.cursor.dir/vnd.$AUTHORITY.todo"
    val MIME_TYPE_ITEM: String = "vnd.android.cursor.item/vnd.$AUTHORITY.todo"

    val DEFAULT_PROJECTION: Array<String> = arrayOf(
        BaseColumns._ID,
        COLUMN_TITLE,
        COLUMN_CONTENT,
        COLUMN_CREATED_AT,
        COLUMN_IS_COMPLETED,
        COLUMN_PRIORITY,
    )

    fun contentUriFor(todoId: Long): Uri = ContentUris.withAppendedId(CONTENT_URI, todoId)

    fun contentUriForCompleted(completed: Boolean): Uri = CONTENT_URI.buildUpon()
        .appendQueryParameter(QUERY_COMPLETED, completed.toString())
        .build()
}
