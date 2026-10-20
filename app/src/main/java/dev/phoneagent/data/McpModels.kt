package dev.phoneagent.data

import java.util.UUID

data class McpToolConfig(
    val exposedName: String,
    val remoteName: String,
    val description: String,
    val inputSchema: String
)

data class McpServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val url: String = "",
    val token: String = "",
    val headers: String = "",
    val enabled: Boolean = true,
    val tools: List<McpToolConfig> = emptyList()
)
