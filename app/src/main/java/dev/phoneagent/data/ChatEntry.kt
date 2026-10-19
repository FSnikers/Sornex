package dev.phoneagent.data

sealed interface ChatEntry {
    data class User(val text: String) : ChatEntry
    data class Assistant(val text: String) : ChatEntry
    data class Tool(
        val name: String,
        val args: String,
        val result: String? = null
    ) : ChatEntry
    data class Error(val message: String) : ChatEntry
}
