package dev.phoneagent.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ChatSession(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val archived: Boolean = false,
    val entries: List<ChatEntry> = emptyList(),
    val history: List<ApiMessage> = emptyList()
)

const val DEFAULT_CHAT_TITLE = "Новый чат"

class ChatStore(context: Context) {

    private val dir: File = File(context.filesDir, "chats").apply { mkdirs() }

    @Synchronized
    fun loadAll(): List<ChatSession> {
        val files = dir.listFiles { file -> file.isFile && file.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { readSession(file) }.getOrNull()
        }.sortedByDescending { it.updatedAt }
    }

    @Synchronized
    fun save(session: ChatSession) {
        val file = File(dir, "${session.id}.json")
        val tmp = File(dir, "${session.id}.json.tmp")
        val data = toJson(session).toString()
        runCatching {
            tmp.writeText(data)
            if (!tmp.renameTo(file)) {
                file.writeText(data)
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun delete(id: String) {
        File(dir, "$id.json").delete()
        File(dir, "$id.json.tmp").delete()
    }

    private fun toJson(session: ChatSession): JSONObject {
        val entries = JSONArray()
        session.entries.forEach { entry ->
            val o = JSONObject()
            when (entry) {
                is ChatEntry.User -> o.put("type", "user").put("text", entry.text)
                    .put("attachments", attachmentsToJson(entry.attachments))
                is ChatEntry.Assistant -> o.put("type", "assistant").put("text", entry.text)
                is ChatEntry.File -> o.put("type", "file").put("name", entry.name).put("path", entry.path)
                is ChatEntry.Tool -> o
                    .put("type", "tool")
                    .put("name", entry.name)
                    .put("args", entry.args)
                    .put("result", entry.result ?: JSONObject.NULL)

                is ChatEntry.Error -> o.put("type", "error").put("message", entry.message)
            }
            entries.put(o)
        }

        val history = JSONArray()
        session.history.forEach { message ->
            val o = JSONObject()
                .put("role", message.role)
                .put("content", message.content ?: JSONObject.NULL)
            if (message.toolCallId != null) o.put("toolCallId", message.toolCallId)
            if (message.name != null) o.put("name", message.name)
            if (message.images.isNotEmpty()) o.put("images", attachmentsToJson(message.images))
            if (message.toolCalls.isNotEmpty()) {
                val calls = JSONArray()
                message.toolCalls.forEach { call ->
                    calls.put(
                        JSONObject()
                            .put("id", call.id)
                            .put("name", call.name)
                            .put("arguments", call.arguments)
                    )
                }
                o.put("toolCalls", calls)
            }
            history.put(o)
        }

        return JSONObject()
            .put("id", session.id)
            .put("title", session.title)
            .put("createdAt", session.createdAt)
            .put("updatedAt", session.updatedAt)
            .put("archived", session.archived)
            .put("entries", entries)
            .put("history", history)
    }

    private fun readSession(file: File): ChatSession {
        val o = JSONObject(file.readText())
        val id = o.optString("id").ifBlank { file.nameWithoutExtension }
        val entriesArray = o.optJSONArray("entries") ?: JSONArray()
        val entries = buildList {
            for (i in 0 until entriesArray.length()) {
                val e = entriesArray.optJSONObject(i) ?: continue
                when (e.optString("type")) {
                    "user" -> add(ChatEntry.User(e.optString("text"),
                        attachmentsFromJson(e.optJSONArray("attachments"))))
                    "assistant" -> add(ChatEntry.Assistant(e.optString("text")))
                    "file" -> add(ChatEntry.File(e.optString("name"), e.optString("path")))
                    "tool" -> add(
                        ChatEntry.Tool(
                            name = e.optString("name"),
                            args = e.optString("args"),
                            result = if (e.isNull("result")) null else e.optString("result")
                        )
                    )

                    "error" -> add(ChatEntry.Error(e.optString("message")))
                }
            }
        }

        val historyArray = o.optJSONArray("history") ?: JSONArray()
        val history = buildList {
            for (i in 0 until historyArray.length()) {
                val m = historyArray.optJSONObject(i) ?: continue
                val role = m.optString("role")
                if (role.isBlank()) continue
                val calls = mutableListOf<ToolCall>()
                val callsArray = m.optJSONArray("toolCalls")
                if (callsArray != null) {
                    for (j in 0 until callsArray.length()) {
                        val c = callsArray.optJSONObject(j) ?: continue
                        calls.add(
                            ToolCall(
                                id = c.optString("id"),
                                name = c.optString("name"),
                                arguments = c.optString("arguments")
                            )
                        )
                    }
                }
                add(
                    ApiMessage(
                        role = role,
                        content = if (m.isNull("content")) null else m.optString("content"),
                        toolCalls = calls,
                        toolCallId = m.optString("toolCallId").ifBlank { null },
                        name = m.optString("name").ifBlank { null },
                        images = attachmentsFromJson(m.optJSONArray("images"))
                    )
                )
            }
        }

        return ChatSession(
            id = id,
            title = o.optString("title").ifBlank { DEFAULT_CHAT_TITLE },
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            archived = o.optBoolean("archived", false),
            entries = entries,
            history = history
        )
    }

    private fun attachmentsToJson(attachments: List<ChatAttachment>): JSONArray = JSONArray().apply {
        attachments.forEach { attachment ->
            put(JSONObject().put("name", attachment.name).put("path", attachment.path)
                .put("mime", attachment.mimeType).put("size", attachment.size))
        }
    }

    private fun attachmentsFromJson(array: JSONArray?): List<ChatAttachment> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val name = item.optString("name")
            val path = item.optString("path")
            if (name.isNotBlank() && path.isNotBlank()) {
                add(ChatAttachment(name, path, item.optString("mime"), item.optLong("size")))
            }
        }
    }
}
