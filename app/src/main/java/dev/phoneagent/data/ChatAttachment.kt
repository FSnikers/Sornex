package dev.phoneagent.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

data class ChatAttachment(
    val name: String,
    val path: String,
    val mimeType: String,
    val size: Long
) {
    val isImage: Boolean get() = mimeType in setOf("image/jpeg", "image/png", "image/webp")
    val isText: Boolean get() = mimeType == "text/plain"
}

object ChatAttachments {
    private val textExtensions = setOf("txt", "md", "json", "xml", "yaml", "yml", "csv", "tsv",
        "log", "kt", "java", "cs", "py", "js", "ts", "html", "css", "sh", "sql", "ini", "toml")

    fun import(context: Context, uri: Uri): ChatAttachment {
        val resolver = context.contentResolver
        var name = "file"
        var declaredSize = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }
                    ?.let { name = cursor.getString(it) ?: name }
                cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }
                    ?.let { if (!cursor.isNull(it)) declaredSize = cursor.getLong(it) }
            }
        }
        name = name.substringAfterLast('/').substringAfterLast('\\').take(120).ifBlank { "file" }
        val mime = resolver.getType(uri)?.lowercase() ?: "application/octet-stream"
        val image = mime in setOf("image/jpeg", "image/png", "image/webp")
        val text = mime.startsWith("text/") || name.substringAfterLast('.', "").lowercase() in textExtensions ||
            mime in setOf("application/json", "application/xml", "application/javascript")
        val maxBytes = if (image) 5_000_000L else if (text) 1_000_000L else 10_000_000L
        require(declaredSize <= maxBytes) { "Файл слишком большой" }

        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val suffix = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        val file = File(dir, "${UUID.randomUUID()}_$suffix")
        try {
            resolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var copied = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        copied += count
                        require(copied <= maxBytes) { "Файл слишком большой" }
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Не удалось открыть файл")
            return ChatAttachment(name, file.absolutePath, if (text) "text/plain" else mime,
                file.length())
        } catch (t: Throwable) {
            file.delete()
            throw t
        }
    }

    fun content(context: Context, attachment: ChatAttachment): String {
        val root = File(context.filesDir, "attachments").canonicalFile
        val file = File(attachment.path).canonicalFile
        require(file.parentFile == root && file.isFile) { "Вложение не найдено" }
        return file.readText(Charsets.UTF_8).take(100_000)
    }

    fun imageBytes(context: Context, attachment: ChatAttachment): ByteArray {
        require(attachment.isImage) { "Это не изображение" }
        val root = File(context.filesDir, "attachments").canonicalFile
        val file = File(attachment.path).canonicalFile
        require(file.parentFile == root && file.isFile && file.length() <= 5_000_000L) {
            "Вложение не найдено"
        }
        return file.readBytes()
    }
}
