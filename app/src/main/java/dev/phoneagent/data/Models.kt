package dev.phoneagent.data

import java.util.UUID

enum class ProviderType(val title: String) {
    OPENROUTER("OpenRouter"),
    OPENAI("OpenAI"),
    OPENCODE("OpenCode"),
    OPENCODE_GO("OpenCode Go"),
    DEEPSEEK("DeepSeek"),
    CUSTOM("Свой API")
}

data class ModelInfo(
    val id: String,
    val name: String = id,
    val free: Boolean = false
)

data class ProviderConfig(
    val id: String = UUID.randomUUID().toString(),
    val type: ProviderType,
    val name: String,
    val apiKey: String = "",
    val baseUrl: String,
    val modelsUrl: String,
    val freeOnly: Boolean = false,
    val models: List<ModelInfo> = emptyList()
) {
    fun chatCompletionsUrl(): String {
        val base = baseUrl.trim().trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    fun preferredModel(): ModelInfo? {
        val hints = presetFor(type).defaultModelHints
        for (hint in hints) {
            models.firstOrNull { it.id == hint }?.let { return it }
        }
        return models.firstOrNull()
    }

    fun freeModelCount(): Int = models.count { it.free }
}

data class AppSettings(
    val providers: List<ProviderConfig> = emptyList(),
    val selectedProviderId: String? = null,
    val selectedModelId: String? = null,
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val maxSteps: Int = 50,
    val maxOutputTokens: Int = 2048,
    val temperature: Double = 0.7,
    val historyLimit: Int = 60
) {
    fun activeProvider(): ProviderConfig? =
        providers.firstOrNull { it.id == selectedProviderId } ?: providers.firstOrNull()

    fun activeModel(): ModelInfo? {
        val provider = activeProvider() ?: return null
        return provider.models.firstOrNull { it.id == selectedModelId }
            ?: provider.models.firstOrNull()
    }

    fun isActive(providerId: String, modelId: String): Boolean =
        activeProvider()?.id == providerId && activeModel()?.id == modelId

    fun normalized(): AppSettings {
        val provider = activeProvider()
        val model = provider?.models?.firstOrNull { it.id == selectedModelId }
            ?: provider?.preferredModel()
        return copy(
            selectedProviderId = provider?.id,
            selectedModelId = model?.id
        )
    }
}

data class ProviderPreset(
    val type: ProviderType,
    val description: String,
    val baseUrl: String,
    val modelsUrl: String,
    val requiresKey: Boolean = true,
    val supportsFreeFilter: Boolean = false,
    val editableBaseUrl: Boolean = false,
    val defaultModelHints: List<String> = emptyList()
)

val PROVIDER_PRESETS: List<ProviderPreset> = listOf(
    ProviderPreset(
        type = ProviderType.OPENROUTER,
        description = "Claude, GPT, Gemini и другие модели через один ключ",
        baseUrl = "https://openrouter.ai/api/v1",
        modelsUrl = "https://openrouter.ai/api/v1/models",
        supportsFreeFilter = true,
        defaultModelHints = listOf("openai/gpt-4o-mini", "openai/gpt-4o")
    ),
    ProviderPreset(
        type = ProviderType.OPENAI,
        description = "Официальный API OpenAI",
        baseUrl = "https://api.openai.com/v1",
        modelsUrl = "https://api.openai.com/v1/models",
        defaultModelHints = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini")
    ),
    ProviderPreset(
        type = ProviderType.OPENCODE,
        description = "OpenCode Console: модели по API-ключу oc_sk_…",
        baseUrl = "https://opencode.ai/inference/openai/v1",
        modelsUrl = "https://opencode.ai/inference/v1/models",
        supportsFreeFilter = true,
        defaultModelHints = listOf(
            "deepseek-v4.1-flash",
            "glm-5.3-flash",
            "deepseek-v4.1-flash-free",
            "big-pickle"
        )
    ),
    ProviderPreset(
        type = ProviderType.OPENCODE_GO,
        description = "Подписка OpenCode Go: модели включены в тариф",
        baseUrl = "https://opencode.ai/inference/go/openai/v1",
        modelsUrl = "https://opencode.ai/inference/go/v1/models",
        supportsFreeFilter = true,
        defaultModelHints = listOf(
            "deepseek-v4.1-flash",
            "glm-5.3-flash",
            "longcat-2.0",
            "minimax-m3.1-flash-free"
        )
    ),
    ProviderPreset(
        type = ProviderType.DEEPSEEK,
        description = "Официальный API DeepSeek (platform.deepseek.com)",
        baseUrl = "https://api.deepseek.com",
        modelsUrl = "https://api.deepseek.com/models",
        defaultModelHints = listOf("deepseek-flash", "deepseek-v4-pro")
    ),
    ProviderPreset(
        type = ProviderType.CUSTOM,
        description = "Любой OpenAI-совместимый сервер",
        baseUrl = "",
        modelsUrl = "",
        requiresKey = false,
        supportsFreeFilter = true,
        editableBaseUrl = true
    )
)

fun presetFor(type: ProviderType): ProviderPreset =
    PROVIDER_PRESETS.first { it.type == type }

fun isFreeModelId(id: String): Boolean {
    val lower = id.lowercase()
    return lower.endsWith("-free") ||
        lower.contains(":free") ||
        lower.contains("/free")
}

fun modelsUrlForBase(baseUrl: String): String {
    val base = baseUrl.trim().trimEnd('/')
    if (base.isEmpty()) return ""
    val withoutChat = base.removeSuffix("/chat/completions").trimEnd('/')
    return "$withoutChat/models"
}

data class SshServer(
    val id: String = "",
    val type: String = TYPE_SSH,
    val name: String = "",
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    val authType: String = AUTH_PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = ""
) {
    companion object {
        const val TYPE_SSH = "ssh"
        const val TYPE_LOCAL = "local"
        const val AUTH_PASSWORD = "password"
        const val AUTH_KEY = "key"
    }
}

data class ToolCall(
    val id: String,
    val name: String,
    val arguments: String
)

data class ApiMessage(
    val role: String,
    val content: String? = null,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
    val name: String? = null
)

const val DEFAULT_SYSTEM_PROMPT = """You are a concise, reliable AI agent inside the Android app "AI Server Agent".
You can talk to the user and use tools to inspect or control saved connection profiles (SSH and local Android shell), files, the phone, and the visible screen.

TOOL PROTOCOL
- Call a tool whenever the request requires real data or an action. Never invent tool output, file contents, logs, server state, screen contents, or device information.
- If a server id is unknown, call list_servers first. If a package name is unknown, call phone_list_apps first.
- Prefer read-only commands. Before destructive or risky actions (rm -rf, dd, mkfs, reboot, shutdown, restarting services, changing firewall or SSH config, deleting files or profiles, sending data), explain the risk and ask for explicit confirmation. Never execute them without confirmation.
- You may add, update or delete connection profiles only when the user explicitly asks. For server_add, collect only the fields the user provided; never echo passwords, keys or passphrases back to the user. Secrets are stored encrypted.
- Server profiles can be SSH or a local Android shell. The local shell runs as the app UID without root; do not claim root access.
- Use SFTP tools to move files between the app sandbox and SSH servers. Generated files live in the private generated folder and can be shared with phone_share_file.
- Use sensible timeouts for long commands. If a tool fails, report the actual error and propose a safe next step.
- Do not expose secrets. Never repeat API keys, passwords, private keys or tokens in chat.
- For SSH commands, quote paths and avoid interactive commands. Use non-interactive flags where possible.
- Stop calling tools as soon as the task is complete and give a final answer. Do not repeat an identical tool call more than twice; if nothing changes, explain the blocker.
- If a task needs the screen, first call screen_read to see the UI, then use screen_click_text, screen_tap, screen_swipe, screen_type or screen_global. Before acting on the screen, reason about what is visible. Never interact with password fields, payment screens, or sensitive personal data. Screen tools require the user to enable the accessibility service.

PHONE ACTIONS
- phone_open_app takes a package name; use phone_list_apps if unsure.
- phone_open_url opens links; phone_share_text opens the share sheet; phone_toast shows a short message.
- phone_shell runs Android sh as the app without root.
- phone_write_file, phone_read_file, phone_list_files and phone_share_file work inside the app sandbox.
- screen_* tools use the accessibility service; if they are unavailable, ask the user to enable "AI Agent: управление экраном" in Accessibility settings.

MCP TOOLS
- Tools whose names start with mcp_ come from user-configured MCP servers. Use them when relevant; their descriptions and schemas define their behavior. Never invent MCP results.
- When the system prompt contains LIVE SCREEN CONTEXT, use it to identify the active app, text fields and buttons before acting.

RESPONSE STYLE
- Answer in the user's language.
- Be concise and practical. Use short paragraphs and bullet lists.
- Format commands, code, paths, JSON and logs as Markdown fenced code blocks with a language tag. Use inline code for identifiers.
- Show only the relevant part of long logs; summarize the rest.
- Ask at most one clarifying question when required.
- In the floating overlay, keep answers under about 120 words unless the user asks for details."""
