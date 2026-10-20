package dev.phoneagent

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.phoneagent.agent.AgentEngine
import dev.phoneagent.agent.AgentEvent
import dev.phoneagent.data.ApiMessage
import dev.phoneagent.data.AppSettings
import dev.phoneagent.data.ChatEntry
import dev.phoneagent.data.ChatSession
import dev.phoneagent.data.ChatStore
import dev.phoneagent.data.DEFAULT_CHAT_TITLE
import dev.phoneagent.data.McpServerConfig
import dev.phoneagent.data.McpToolConfig
import dev.phoneagent.data.ModelInfo
import dev.phoneagent.data.ProviderConfig
import dev.phoneagent.data.ProviderType
import dev.phoneagent.data.SettingsStore
import dev.phoneagent.data.SshServer
import dev.phoneagent.net.McpClient
import dev.phoneagent.net.ProviderApi
import dev.phoneagent.net.ProviderApiException
import dev.phoneagent.ssh.SshRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SettingsStore(application)
    private val chatStore = ChatStore(application)
    private val writeDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    var settings by mutableStateOf(store.loadSettings())
        private set

    var servers by mutableStateOf(store.loadServers())
        private set

    var mcpServers by mutableStateOf(store.loadMcpServers())
        private set

    var refreshingMcpId by mutableStateOf<String?>(null)
        private set

    var sessions by mutableStateOf<List<ChatSession>>(emptyList())
        private set

    var currentSessionId by mutableStateOf<String?>(null)
        private set

    val chat = mutableStateListOf<ChatEntry>()

    var isRunning by mutableStateOf(false)
        private set

    var refreshingProviderId by mutableStateOf<String?>(null)
        private set

    private var apiHistory = mutableListOf<ApiMessage>()
    private var job: Job? = null
    private var sessionId = UUID.randomUUID().toString()

    val activeProvider: ProviderConfig?
        get() = settings.activeProvider()

    val activeModel: ModelInfo?
        get() = settings.activeModel()

    val currentSession: ChatSession?
        get() = sessions.firstOrNull { it.id == currentSessionId }

    init {
        val loaded = chatStore.loadAll()
        sessions = loaded
        val initial = loaded.firstOrNull { !it.archived }
        if (initial != null) {
            loadSession(initial)
        } else {
            createSessionInternal()
        }
    }

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || isRunning) return

        if (currentSessionId == null) createSessionInternal()

        val provider = activeProvider
        val model = activeModel
        val problem = when {
            provider == null -> "Сначала добавь провайдера и модель на вкладке «Модели»."
            model == null -> "У выбранного провайдера нет моделей. Обнови список моделей."
            provider.type != ProviderType.CUSTOM && provider.apiKey.isBlank() ->
                "Укажи API-ключ для провайдера «${provider.name}»."

            else -> null
        }
        if (problem != null) {
            chat.add(ChatEntry.Error(problem))
            persistCurrent()
            return
        }

        val boundSessionId = currentSessionId
        val current = currentSession
        val autoTitle = if (current == null || current.title.isBlank() || current.title == DEFAULT_CHAT_TITLE) {
            makeChatTitle(trimmed)
        } else {
            null
        }

        chat.add(ChatEntry.User(trimmed))
        persistCurrent(titleOverride = autoTitle)
        isRunning = true

        job = viewModelScope.launch {
            try {
                AgentEngine(getApplication(), store).send(
                    userText = trimmed,
                    history = apiHistory,
                    settings = settings,
                    provider = provider!!,
                    model = model!!,
                    sessionId = sessionId
                ) { event ->
                    withContext(NonCancellable + Dispatchers.Main) {
                        if (currentSessionId != boundSessionId) return@withContext
                        when (event) {
                            is AgentEvent.AssistantText ->
                                chat.add(ChatEntry.Assistant(event.text))

                            is AgentEvent.ToolStarted ->
                                chat.add(ChatEntry.Tool(event.name, event.args))

                            is AgentEvent.ToolFinished -> {
                                val index = chat.indexOfLast {
                                    it is ChatEntry.Tool && it.name == event.name && it.result == null
                                }
                                if (index >= 0) {
                                    val currentTool = chat[index] as ChatEntry.Tool
                                    chat[index] = currentTool.copy(result = event.result)
                                }
                            }
                        }
                        persistCurrent()
                    }
                }
            } catch (_: CancellationException) {
                withContext(NonCancellable + Dispatchers.Main) {
                    if (currentSessionId == boundSessionId) {
                        chat.add(ChatEntry.Error("Остановлено пользователем."))
                        persistCurrent()
                    }
                }
            } catch (t: Throwable) {
                withContext(NonCancellable + Dispatchers.Main) {
                    if (currentSessionId == boundSessionId) {
                        chat.add(ChatEntry.Error(t.message ?: t.javaClass.simpleName))
                        persistCurrent()
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    if (currentSessionId == boundSessionId) {
                        isRunning = false
                    }
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun clearChat() {
        chat.clear()
        apiHistory = mutableListOf()
        sessionId = UUID.randomUUID().toString()
        persistCurrent()
    }

    fun newChat() {
        if (currentSessionId != null && chat.isEmpty() && apiHistory.isEmpty()) return
        stopForSwitch()
        persistCurrent()
        createSessionInternal()
    }

    fun reloadSessionsFromDisk() {
        val loaded = chatStore.loadAll()
        sessions = loaded
        val current = currentSessionId
        if (current == null || loaded.none { it.id == current }) {
            val initial = loaded.firstOrNull { !it.archived }
            if (initial != null) {
                loadSession(initial)
                sessionId = UUID.randomUUID().toString()
            } else {
                createSessionInternal()
            }
        }
    }

    fun openChat(id: String) {
        if (id == currentSessionId) return
        stopForSwitch()
        persistCurrent()
        val session = sessions.firstOrNull { it.id == id } ?: return
        loadSession(session)
        sessionId = UUID.randomUUID().toString()
    }

    fun renameChat(id: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        if (id == currentSessionId) {
            persistCurrent(titleOverride = clean)
            return
        }
        val session = sessions.firstOrNull { it.id == id } ?: return
        val updated = session.copy(title = clean)
        sessions = sessions.map { if (it.id == id) updated else it }
        viewModelScope.launch(writeDispatcher) { chatStore.save(updated) }
    }

    fun toggleArchive(id: String) {
        val target = sessions.firstOrNull { it.id == id } ?: return
        val updated = target.copy(
            archived = !target.archived,
            updatedAt = System.currentTimeMillis()
        )
        sessions = sessions.map { if (it.id == id) updated else it }
            .sortedByDescending { it.updatedAt }
        viewModelScope.launch(writeDispatcher) { chatStore.save(updated) }

        if (updated.archived && id == currentSessionId) {
            stopForSwitch()
            val next = sessions.firstOrNull { !it.archived && it.id != id }
            if (next != null) {
                loadSession(next)
                sessionId = UUID.randomUUID().toString()
            } else {
                createSessionInternal()
            }
        }
    }

    fun deleteChat(id: String) {
        sessions = sessions.filterNot { it.id == id }
        viewModelScope.launch(writeDispatcher) { chatStore.delete(id) }
        if (id == currentSessionId) {
            stopForSwitch()
            val next = sessions.firstOrNull { !it.archived } ?: sessions.firstOrNull()
            if (next != null) {
                loadSession(next)
                sessionId = UUID.randomUUID().toString()
            } else {
                createSessionInternal()
            }
        }
    }

    fun saveBehaviorSettings(
        systemPrompt: String,
        maxSteps: Int,
        maxOutputTokens: Int,
        temperature: Double,
        historyLimit: Int
    ) {
        updateSettings(
            settings.copy(
                systemPrompt = systemPrompt.ifBlank { dev.phoneagent.data.DEFAULT_SYSTEM_PROMPT },
                maxSteps = maxSteps.coerceIn(1, 1000),
                maxOutputTokens = maxOutputTokens.coerceIn(0, 8192),
                temperature = temperature.coerceIn(0.0, 1.5),
                historyLimit = historyLimit.coerceIn(10, 200)
            )
        )
    }

    fun selectModel(providerId: String, modelId: String) {
        val provider = settings.providers.firstOrNull { it.id == providerId } ?: return
        if (provider.models.none { it.id == modelId }) return
        updateSettings(
            settings.copy(
                selectedProviderId = providerId,
                selectedModelId = modelId
            )
        )
    }

    fun selectProviderDefault(providerId: String) {
        val provider = settings.providers.firstOrNull { it.id == providerId } ?: return
        val model = provider.preferredModel() ?: return
        selectModel(providerId, model.id)
    }

    fun upsertProvider(provider: ProviderConfig) {
        val prepared = if (provider.id.isBlank()) {
            provider.copy(id = UUID.randomUUID().toString())
        } else {
            provider
        }
        val list = settings.providers.toMutableList()
        val index = list.indexOfFirst { it.id == prepared.id }
        if (index >= 0) list[index] = prepared else list.add(prepared)

        var newSettings = settings.copy(providers = list)
        when {
            newSettings.selectedProviderId == null -> {
                newSettings = newSettings.copy(
                    selectedProviderId = prepared.id,
                    selectedModelId = prepared.preferredModel()?.id
                )
            }

            newSettings.selectedProviderId == prepared.id -> {
                val selected = prepared.models.firstOrNull { it.id == newSettings.selectedModelId }
                    ?: prepared.preferredModel()
                newSettings = newSettings.copy(selectedModelId = selected?.id)
            }
        }
        updateSettings(newSettings)
    }

    fun deleteProvider(id: String) {
        val list = settings.providers.filterNot { it.id == id }
        var newSettings = settings.copy(providers = list)
        if (newSettings.selectedProviderId == id) {
            newSettings = newSettings.copy(selectedProviderId = null, selectedModelId = null)
        }
        updateSettings(newSettings)
    }

    suspend fun loadModels(draft: ProviderConfig): List<ModelInfo> {
        val all = ProviderApi.fetchModels(draft)
        val models = if (draft.freeOnly) all.filter { it.free } else all
        if (models.isEmpty() && draft.freeOnly) {
            throw ProviderApiException(
                "Бесплатных моделей не найдено. Отключи фильтр «Только бесплатные» и попробуй снова."
            )
        }
        return models
    }

    suspend fun refreshProvider(providerId: String): Result<Int> {
        val provider = settings.providers.firstOrNull { it.id == providerId }
            ?: return Result.failure(ProviderApiException("Провайдер не найден"))
        refreshingProviderId = providerId
        return try {
            val all = withContext(Dispatchers.IO) { ProviderApi.fetchModels(provider) }
            val models = if (provider.freeOnly) all.filter { it.free } else all
            if (models.isEmpty() && provider.freeOnly) {
                throw ProviderApiException("Бесплатных моделей не найдено. Отключи фильтр в настройках провайдера.")
            }
            upsertProvider(provider.copy(models = models))
            Result.success(models.size)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            refreshingProviderId = null
        }
    }

    fun upsertMcpServer(server: McpServerConfig): String {
        val prepared = if (server.id.isBlank()) {
            server.copy(id = UUID.randomUUID().toString())
        } else {
            server
        }
        val list = mcpServers.toMutableList()
        val index = list.indexOfFirst { it.id == prepared.id }
        if (index >= 0) list[index] = prepared else list.add(prepared)
        mcpServers = list
        store.saveMcpServers(list)
        return prepared.id
    }

    fun deleteMcpServer(id: String) {
        val list = mcpServers.filterNot { it.id == id }
        mcpServers = list
        store.saveMcpServers(list)
    }

    fun setMcpEnabled(id: String, enabled: Boolean) {
        val list = mcpServers.map { if (it.id == id) it.copy(enabled = enabled) else it }
        mcpServers = list
        store.saveMcpServers(list)
    }

    suspend fun loadMcpTools(draft: McpServerConfig): List<McpToolConfig> =
        withContext(Dispatchers.IO) { McpClient.fetchTools(draft) }

    suspend fun refreshMcpServer(id: String): Result<Int> {
        val server = mcpServers.firstOrNull { it.id == id }
            ?: return Result.failure(ProviderApiException("MCP-сервер не найден"))
        refreshingMcpId = id
        return try {
            val tools = withContext(Dispatchers.IO) { McpClient.fetchTools(server) }
            upsertMcpServer(server.copy(tools = tools))
            Result.success(tools.size)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            refreshingMcpId = null
        }
    }

    fun saveServer(server: SshServer) {
        val prepared = if (server.id.isBlank()) {
            server.copy(id = UUID.randomUUID().toString())
        } else {
            server
        }
        val list = servers.toMutableList()
        val index = list.indexOfFirst { it.id == prepared.id }
        if (index >= 0) list[index] = prepared else list.add(prepared)
        servers = list
        store.saveServers(list)
    }

    fun deleteServer(id: String) {
        val list = servers.filterNot { it.id == id }
        servers = list
        store.saveServers(list)
    }

    suspend fun testServer(server: SshServer): String = withContext(Dispatchers.IO) {
        runCatching {
            SshRunner.execute(server, "echo OK && uname -a", 20)
        }.getOrElse {
            "Ошибка: ${it.message ?: it.javaClass.simpleName}"
        }
    }

    private fun loadSession(session: ChatSession) {
        chat.clear()
        chat.addAll(session.entries)
        apiHistory = session.history.toMutableList()
        currentSessionId = session.id
    }

    private fun createSessionInternal() {
        val now = System.currentTimeMillis()
        val session = ChatSession(
            id = UUID.randomUUID().toString(),
            title = DEFAULT_CHAT_TITLE,
            createdAt = now,
            updatedAt = now
        )
        sessions = (sessions + session).sortedByDescending { it.updatedAt }
        chat.clear()
        apiHistory = mutableListOf()
        currentSessionId = session.id
        sessionId = UUID.randomUUID().toString()
        viewModelScope.launch(writeDispatcher) { chatStore.save(session) }
    }

    private fun persistCurrent(titleOverride: String? = null) {
        val id = currentSessionId ?: return
        val existing = sessions.firstOrNull { it.id == id } ?: return
        val updated = existing.copy(
            title = titleOverride ?: existing.title,
            updatedAt = System.currentTimeMillis(),
            entries = chat.toList(),
            history = apiHistory.toList()
        )
        sessions = sessions.map { if (it.id == id) updated else it }
            .sortedByDescending { it.updatedAt }
        viewModelScope.launch(writeDispatcher) { chatStore.save(updated) }
    }

    private fun stopForSwitch() {
        job?.cancel()
        job = null
        isRunning = false
    }

    private fun makeChatTitle(text: String): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return DEFAULT_CHAT_TITLE
        return if (clean.length <= 44) clean else clean.take(43) + "…"
    }

    private fun updateSettings(newSettings: AppSettings) {
        settings = newSettings.normalized()
        store.saveSettings(settings)
    }
}
