package dev.phoneagent.data

import java.util.UUID

enum class ResponseLanguage {
    AUTO,
    RUSSIAN,
    ENGLISH
}

data class AgentSkill(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val instructions: String,
    val enabled: Boolean = true
)

val DEFAULT_AGENT_SKILLS = listOf(
    AgentSkill(
        id = "server_diagnostics",
        name = "Диагностика сервера",
        description = "Проверки и выводы без изменения системы",
        instructions = "For server diagnostics, identify the target profile first. Collect only relevant read-only facts (status, disk, memory, logs, versions), distinguish observations from hypotheses, and cite the command or tool result behind each conclusion. Propose a repair only after identifying the cause; do not execute changes without the user's request and required confirmation."
    ),
    AgentSkill(
        id = "code_and_files",
        name = "Код и файлы",
        description = "Точные изменения с проверкой результата",
        instructions = "For code or file tasks, inspect the relevant files before editing. Make the smallest coherent change, preserve unrelated content, and verify with an appropriate build, test, or read-back. Report the changed paths and any check that could not be run."
    ),
    AgentSkill(
        id = "phone_navigation",
        name = "Управление телефоном",
        description = "Пошаговая работа с видимым экраном",
        instructions = "For phone UI tasks, inspect the current screen with screen_read, take one meaningful action at a time, and inspect again to verify its effect. If the target is ambiguous, ask before tapping. Stop at password, payment, or other sensitive screens."
    )
)
