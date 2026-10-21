package dev.phoneagent.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedNote(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
) {
    fun asChatText(): String = listOf(title.trim(), body.trim())
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
}

class NoteStore(context: Context) {
    private val file = File(context.filesDir, "notes.json")
    private val temporary = File(context.filesDir, "notes.json.tmp")

    @Synchronized
    fun loadAll(): List<SavedNote> = runCatching {
        val source = if (file.exists()) file else temporary
        if (!source.exists()) return emptyList()
        val array = JSONArray(source.readText(Charsets.UTF_8))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val title = item.optString("title").trim()
                val body = item.optString("body")
                if (title.isBlank() && body.isBlank()) continue
                add(SavedNote(
                    id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                    title = title,
                    body = body,
                    createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = item.optLong("updatedAt", System.currentTimeMillis())
                ))
            }
        }.sortedByDescending { it.updatedAt }
    }.getOrDefault(emptyList())

    @Synchronized
    fun saveAll(notes: List<SavedNote>) {
        val array = JSONArray()
        notes.forEach { note ->
            array.put(JSONObject()
                .put("id", note.id)
                .put("title", note.title)
                .put("body", note.body)
                .put("createdAt", note.createdAt)
                .put("updatedAt", note.updatedAt))
        }
        temporary.writeText(array.toString(), Charsets.UTF_8)
        if (!temporary.renameTo(file)) {
            file.writeText(array.toString(), Charsets.UTF_8)
            temporary.delete()
        }
    }
}
