package com.example.noteflow.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class Collaborator(
    val id: String,
    val name: String,
    val lastSeen: Long,
)

data class SharedTodo(
    val id: String,
    val title: String,
    val completed: Boolean,
    val createdBy: String,
    val updatedAt: Long,
)

data class CollaborationProgress(
    val total: Int,
    val completed: Int,
    val percent: Int,
    val label: String,
)

data class CollaborationRoom(
    val roomCode: String,
    val revision: Long,
    val updatedAt: Long,
    val members: List<Collaborator>,
    val todos: List<SharedTodo>,
    val progress: CollaborationProgress,
)

data class CollaborationSession(
    val memberId: String,
    val memberName: String,
    val room: CollaborationRoom,
)

class CollaborationException(message: String) : Exception(message)

/**
 * Minimal HTTP client for the local collaboration server. Uses HttpURLConnection
 * and org.json so the app does not need another networking dependency.
 */
class CollaborationApi(baseUrl: String) {

    private val base = baseUrl.trim().trimEnd('/')

    init {
        require(base.startsWith("http://") || base.startsWith("https://")) {
            "协作服务器地址必须以 http:// 或 https:// 开头"
        }
    }

    suspend fun createRoom(memberName: String): CollaborationSession {
        val body = JSONObject().put("memberName", memberName)
        return parseSession(request("POST", "/rooms", body))
    }

    suspend fun joinRoom(roomCode: String, memberName: String): CollaborationSession {
        val body = JSONObject().put("memberName", memberName)
        return parseSession(
            request("POST", "/rooms/${encode(roomCode)}/join", body),
        )
    }

    suspend fun fetchRoom(roomCode: String, memberId: String): CollaborationRoom {
        val query = "?memberId=${encode(memberId)}"
        return parseRoom(request("GET", "/rooms/${encode(roomCode)}$query", null))
    }

    suspend fun addTodo(roomCode: String, memberId: String, title: String): CollaborationRoom {
        val body = JSONObject()
            .put("memberId", memberId)
            .put("title", title)
        return parseRoom(
            request("POST", "/rooms/${encode(roomCode)}/todos", body),
        )
    }

    suspend fun setTodoCompleted(
        roomCode: String,
        memberId: String,
        todoId: String,
        completed: Boolean,
    ): CollaborationRoom {
        val body = JSONObject()
            .put("memberId", memberId)
            .put("completed", completed)
        return parseRoom(
            request(
                "PATCH",
                "/rooms/${encode(roomCode)}/todos/${encode(todoId)}",
                body,
            ),
        )
    }

    suspend fun leaveRoom(roomCode: String, memberId: String) {
        runCatching {
            request(
                "POST",
                "/rooms/${encode(roomCode)}/leave",
                JSONObject().put("memberId", memberId),
            )
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject?,
    ): JSONObject = withContext(Dispatchers.IO) {
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NoteFlow-Android")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { output ->
                    output.write(body.toString().toByteArray(StandardCharsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching {
                    JSONObject(text).optString("error")
                }.getOrNull().orEmpty()
                throw CollaborationException(
                    if (message.isBlank()) "协作服务返回 HTTP $status" else message,
                )
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSession(root: JSONObject): CollaborationSession {
        val member = root.getJSONObject("member")
        return CollaborationSession(
            memberId = member.getString("id"),
            memberName = member.optString("name", "我"),
            room = parseRoom(root),
        )
    }

    private fun parseRoom(root: JSONObject): CollaborationRoom {
        val members = root.optJSONArray("members")?.mapObjects { item ->
            Collaborator(
                id = item.getString("id"),
                name = item.optString("name", "访客"),
                lastSeen = item.optLong("lastSeen"),
            )
        }.orEmpty()
        val todos = root.optJSONArray("todos")?.mapObjects { item ->
            SharedTodo(
                id = item.getString("id"),
                title = item.optString("title"),
                completed = item.optBoolean("completed"),
                createdBy = item.optString("createdBy", "访客"),
                updatedAt = item.optLong("updatedAt"),
            )
        }.orEmpty()
        val progress = root.optJSONObject("progress")
        return CollaborationRoom(
            roomCode = root.optString("roomCode"),
            revision = root.optLong("revision"),
            updatedAt = root.optLong("updatedAt"),
            members = members,
            todos = todos,
            progress = CollaborationProgress(
                total = progress?.optInt("total") ?: todos.size,
                completed = progress?.optInt("completed")
                    ?: todos.count { it.completed },
                percent = progress?.optInt("percent") ?: 0,
                label = progress?.optString("label").orEmpty(),
            ),
        )
    }

    private fun <T> JSONArray.mapObjects(block: (JSONObject) -> T): List<T> =
        buildList {
            for (index in 0 until length()) {
                add(block(getJSONObject(index)))
            }
        }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
