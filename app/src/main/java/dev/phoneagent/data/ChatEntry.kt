package dev.phoneagent.data

sealed interface ChatEntry {
    data class User(val text: String, val attachments: List<ChatAttachment> = emptyList()) : ChatEntry
    data class Assistant(val text: String) : ChatEntry
    data class File(val name: String, val path: String) : ChatEntry
    data class Tool(
        val name: String,
        val args: String,
        val result: String? = null
    ) : ChatEntry
    data class Error(val message: String) : ChatEntry
}
