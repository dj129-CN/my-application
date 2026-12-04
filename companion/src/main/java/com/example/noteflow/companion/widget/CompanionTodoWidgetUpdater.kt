package com.example.noteflow.companion.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.noteflow.companion.R
import com.example.noteflow.companion.data.CompanionProviderClient
import com.example.noteflow.companion.util.CompanionThemeMode
import com.example.noteflow.companion.util.CompanionTodoWidgetData
import com.example.noteflow.companion.util.MainAppContract
import com.example.noteflow.companion.util.MainDataResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * 4x2 detail widget for the companion app. It reads today's todos and theme
 * from the main app's TodoContentProvider and renders five fixed RemoteViews
 * rows (no collection service).
 */
object CompanionTodoWidgetUpdater {

    private const val TAG = "CompanionTodoWidget"
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val REQUEST_ADD = 700
    private const val REQUEST_DETAIL_BASE = 710
    private const val REQUEST_RETRY = 720

    private val renderLock = Any()
    private var lastSignature: String? = null

    private val rowIds = intArrayOf(
        R.id.todoRow1,
        R.id.todoRow2,
        R.id.todoRow3,
        R.id.todoRow4,
        R.id.todoRow5,
    )
    private val titleIds = intArrayOf(
        R.id.todoRowTitle1,
        R.id.todoRowTitle2,
        R.id.todoRowTitle3,
        R.id.todoRowTitle4,
        R.id.todoRowTitle5,
    )
    private val statusIds = intArrayOf(
        R.id.todoRowStatus1,
        R.id.todoRowStatus2,
        R.id.todoRowStatus3,
        R.id.todoRowStatus4,
        R.id.todoRowStatus5,
    )

    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                updateAll(appContext)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                Log.w(TAG, "Unable to refresh companion todo widget", throwable)
            }
        }
    }

    suspend fun updateAll(context: Context, force: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(
            ComponentName(context, CompanionTodoWidgetProvider::class.java),
        )
        if (ids.isEmpty()) return
        updateWidgets(context, manager, ids, force)
    }

    suspend fun updateWidgets(
        context: Context,
        widgetIds: IntArray,
        force: Boolean = false,
    ) {
        if (widgetIds.isEmpty()) return
        updateWidgets(context, AppWidgetManager.getInstance(context), widgetIds, force)
    }

    private suspend fun updateWidgets(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
        force: Boolean,
    ) {
        val installed = MainAppContract.isInstalled(context)
        var error: Int? = if (installed) null else R.string.companion_todo_widget_not_installed
        var theme = CompanionThemeMode.UNKNOWN
        var data = CompanionTodoWidgetData(emptyList(), 0, 0)

        if (installed) {
            val resolver = MainDataResolver(context)
            theme = runCatching { resolver.queryTheme() }
                .getOrDefault(CompanionThemeMode.UNKNOWN)
            try {
                val todos = resolver.queryTodos()
                val zone = ZoneId.systemDefault()
                val start = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
                val end = LocalDate.now(zone).plusDays(1)
                    .atStartOfDay(zone).toInstant().toEpochMilli()
                data = CompanionTodoWidgetData.from(todos, start, end)
            } catch (_: SecurityException) {
                error = R.string.companion_todo_widget_permission
            } catch (_: Exception) {
                error = R.string.companion_todo_widget_error
            }
        }

        val signature = buildSignature(widgetIds, theme, data, error)
        synchronized(renderLock) {
            if (!force && signature == lastSignature) return
            lastSignature = signature
        }

        val views = buildRemoteViews(context, theme, data, error)
        widgetIds.forEach { widgetId ->
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun buildSignature(
        widgetIds: IntArray,
        theme: CompanionThemeMode,
        data: CompanionTodoWidgetData,
        error: Int?,
    ): String = buildString {
        append(widgetIds.sorted().joinToString(","))
        append('|').append(theme.apiValue)
        append('|').append(error ?: "ok")
        append('|').append(data.totalToday).append('/').append(data.completedToday)
        data.visible.forEach { todo ->
            append('|').append(todo.id).append(':').append(todo.title)
                .append(':').append(todo.isCompleted)
        }
    }

    private fun buildRemoteViews(
        context: Context,
        mode: CompanionThemeMode,
        data: CompanionTodoWidgetData,
        error: Int?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_companion_todo)
        val palette = CompanionTodoWidgetTheme.palette(mode)
        val titleColor = ContextCompat.getColor(context, palette.title)
        val secondaryColor = ContextCompat.getColor(context, palette.secondary)
        val accentColor = ContextCompat.getColor(context, palette.accent)

        views.setInt(R.id.companionTodoRoot, "setBackgroundResource", palette.background)
        views.setTextColor(R.id.todoWidgetTitle, titleColor)
        views.setTextColor(R.id.todoWidgetCount, secondaryColor)
        views.setTextColor(R.id.todoWidgetAddButton, accentColor)
        views.setTextColor(
            R.id.todoWidgetPlaceholder,
            if (error != null) accentColor else secondaryColor,
        )

        val progress = if (error != null) 0 else data.progressPercent
        intArrayOf(
            R.id.todoProgressLight,
            R.id.todoProgressDark,
            R.id.todoProgressBlue,
        ).forEach { id ->
            views.setViewVisibility(id, View.GONE)
            views.setProgressBar(id, 100, progress, false)
        }
        views.setViewVisibility(palette.progressBarId, View.VISIBLE)

        views.setTextViewText(
            R.id.todoWidgetCount,
            if (error != null) {
                context.getString(R.string.companion_todo_widget_count_error)
            } else {
                context.getString(
                    R.string.companion_todo_widget_count,
                    data.completedToday,
                    data.totalToday,
                )
            },
        )

        val addPendingIntent = CompanionProviderClient.mainAppPendingIntent(
            context,
            MainAppContract.TODO_ADD_DEEP_LINK,
            REQUEST_ADD,
        ) ?: CompanionProviderClient.companionPendingIntent(context, REQUEST_ADD)
        views.setOnClickPendingIntent(R.id.todoWidgetAddButton, addPendingIntent)

        rowIds.forEachIndexed { index, rowId ->
            val todo = data.visible.getOrNull(index)
            if (todo == null || error != null) {
                views.setViewVisibility(rowId, View.GONE)
                return@forEachIndexed
            }
            views.setViewVisibility(rowId, View.VISIBLE)
            views.setTextViewText(titleIds[index], todo.title)
            views.setTextViewText(
                statusIds[index],
                context.getString(
                    if (todo.isCompleted) {
                        R.string.companion_todo_widget_done
                    } else {
                        R.string.companion_todo_widget_pending
                    },
                ),
            )
            views.setTextColor(
                titleIds[index],
                if (todo.isCompleted) secondaryColor else titleColor,
            )
            views.setTextColor(statusIds[index], accentColor)

            val detailPendingIntent = CompanionProviderClient.mainAppPendingIntent(
                context,
                MainAppContract.todoDetailDeepLink(todo.id),
                REQUEST_DETAIL_BASE + index,
            )
            if (detailPendingIntent != null) {
                views.setOnClickPendingIntent(rowId, detailPendingIntent)
            }
        }

        val placeholder = when {
            error != null -> error
            data.visible.isEmpty() -> R.string.companion_todo_widget_empty
            else -> null
        }
        if (placeholder == null) {
            views.setViewVisibility(R.id.todoWidgetPlaceholder, View.GONE)
        } else {
            views.setViewVisibility(R.id.todoWidgetPlaceholder, View.VISIBLE)
            views.setTextViewText(R.id.todoWidgetPlaceholder, context.getString(placeholder))
        }

        val retryIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_RETRY,
            Intent(context, CompanionTodoWidgetProvider::class.java).apply {
                action = CompanionTodoWidgetProvider.ACTION_REFRESH
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (error != null) {
            views.setOnClickPendingIntent(R.id.todoWidgetPlaceholder, retryIntent)
            views.setOnClickPendingIntent(R.id.todoWidgetTitle, retryIntent)
        }

        return views
    }
}
