package com.example.noteflow.util

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.example.noteflow.data.local.NoteEntity
import com.example.noteflow.data.local.TodoEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class BackupResult(
    val success: Boolean,
    val path: String,
    val usedFallback: Boolean,
)

/**
 * Writes a JSON snapshot of notes and todos. API 29+ uses MediaStore Downloads
 * without a storage permission; API 26-28 uses WRITE_EXTERNAL_STORAGE when
 * granted. If public storage is unavailable or denied, the export silently
 * degrades to the app-private external/files directory.
 */
object BackupExporter {

    private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    suspend fun export(
        context: Context,
        notes: List<NoteEntity>,
        todos: List<TodoEntity>,
    ): BackupResult = withContext(Dispatchers.IO) {
        val fileName = "noteflow_backup_${LocalDateTime.now().format(fileNameFormatter)}.json"
        val json = buildJson(notes, todos).toString()

        val publicPath = writePublic(context, fileName, json)
        if (publicPath != null) {
            return@withContext BackupResult(true, publicPath, usedFallback = false)
        }

        val fallbackPath = writePrivate(context, fileName, json)
        if (fallbackPath != null) {
            BackupResult(true, fallbackPath, usedFallback = true)
        } else {
            BackupResult(false, "", usedFallback = true)
        }
    }

    private fun buildJson(notes: List<NoteEntity>, todos: List<TodoEntity>): JSONObject =
        JSONObject().apply {
            put("app", "NoteFlow")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put(
                "notes",
                JSONArray().apply {
                    notes.forEach { note ->
                        put(
                            JSONObject().apply {
                                put("id", note.id)
                                put("title", note.title)
                                put("content", note.content)
                                put("createdAt", note.createdAt)
                                put("updatedAt", note.updatedAt)
                            },
                        )
                    }
                },
            )
            put(
                "todos",
                JSONArray().apply {
                    todos.forEach { todo ->
                        put(
                            JSONObject().apply {
                                put("id", todo.id)
                                put("title", todo.title)
                                put("content", todo.content)
                                put("createdAt", todo.createdAt)
                                put("isCompleted", todo.isCompleted)
                                put("priority", todo.priority.name)
                            },
                        )
                    }
                },
            )
        }

    private fun writePublic(
        context: Context,
        fileName: String,
        json: String,
    ): String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        writeMediaStore(context, fileName, json)
    } else {
        writeLegacyDownloads(context, fileName, json)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeMediaStore(
        context: Context,
        fileName: String,
        json: String,
    ): String? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/NoteFlow",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { output ->
                output.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open MediaStore output stream")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "${Environment.DIRECTORY_DOWNLOADS}/NoteFlow/$fileName"
        } catch (throwable: Throwable) {
            resolver.delete(uri, null, null)
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun writeLegacyDownloads(
        context: Context,
        fileName: String,
        json: String,
    ): String? {
        if (!PermissionStatus.hasLegacyStoragePermission(context)) return null
        val directory = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "NoteFlow",
        )
        if (!directory.exists() && !directory.mkdirs()) return null
        val file = File(directory, fileName)
        return try {
            file.writeText(json, Charsets.UTF_8)
            file.absolutePath
        } catch (throwable: Throwable) {
            null
        }
    }

    private fun writePrivate(
        context: Context,
        fileName: String,
        json: String,
    ): String? {
        val directory = context.getExternalFilesDir("backups")
            ?: File(context.filesDir, "backups")
        if (!directory.exists() && !directory.mkdirs()) return null
        val file = File(directory, fileName)
        return try {
            file.writeText(json, Charsets.UTF_8)
            file.absolutePath
        } catch (throwable: Throwable) {
            null
        }
    }
}
