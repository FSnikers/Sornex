package dev.phoneagent.agent

import android.content.Context
import dev.phoneagent.data.ApiMessage
import dev.phoneagent.data.AppLocale
import dev.phoneagent.data.AppSettings
import dev.phoneagent.data.ChatAttachment
import dev.phoneagent.data.ChatAttachments
import dev.phoneagent.data.ModelInfo
import dev.phoneagent.data.ProviderConfig
import dev.phoneagent.data.SettingsStore
import dev.phoneagent.data.ResponseLanguage
import dev.phoneagent.net.OpenAiClient
import dev.phoneagent.tools.ToolRegistry
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface AgentEvent {
    data class AssistantText(val text: String) : AgentEvent
    data class ToolStarted(val name: String, val args: String) : AgentEvent
    data class ToolFinished(val name: String, val result: String) : AgentEvent
}

class AgentEngine(
    private val context: Context,
    private val store: SettingsStore
) {

    suspend fun send(
        userText: String,
        history: MutableList<ApiMessage>,
        settings: AppSettings,
        provider: ProviderConfig,
        model: ModelInfo,
        sessionId: String,
        extraContext: String? = null,
        attachments: List<ChatAttachment> = emptyList(),
        onEvent: suspend (AgentEvent) -> Unit
    ) {
        sanitizeHistory(history)
        val textAttachments = attachments.filter { it.isText }
        val otherAttachments = attachments.filterNot { it.isImage || it.isText }
        val attachmentText = withContext(Dispatchers.IO) {
            textAttachments.joinToString("\n\n") { attachment ->
                "[Attached file: ${attachment.name}]\n" + ChatAttachments.content(context, attachment)
            }
        }
        val otherText = otherAttachments.joinToString("\n") { attachment ->
            "[Attached file: ${attachment.name}; type: ${attachment.mimeType}; local path: ${attachment.path}. " +
                "The file content is not embedded. Use the available phone tools to inspect it.]"
        }
        val messageText = listOf(userText, attachmentText, otherText).filter { it.isNotBlank() }
            .joinToString("\n\n")
        history.add(ApiMessage(role = "user", content = messageText,
            images = attachments.filter { it.isImage }))

        val client = OpenAiClient(
            context = context,
            provider = provider,
            modelId = model.id,
            sessionId = sessionId,
            maxOutputTokens = settings.maxOutputTokens,
            temperature = settings.temperature
        )
        val registry = ToolRegistry(context, store)
        val tools = registry.definitions()
        val maxSteps = settings.maxSteps.coerceIn(1, 1000)
        val appLanguage = AppLocale.languageTag(context)
        val systemContent = buildAgentPrompt(settings.copy(responseLanguage = ResponseLanguage.AUTO),
            appLanguage, extraContext) +
            "\n\nWhen you create a file with phone_write_file or sftp_download, the app shows it as a downloadable card in the chat."
        var finished = false
        var lastFingerprint: String? = null
        var repeatCount = 0
        var consecutiveFailures = 0

        for (step in 0 until maxSteps) {
            currentCoroutineContext().ensureActive()

            val trimmedHistory = trimHistory(history, settings.historyLimit)
            val request = ArrayList<ApiMessage>(trimmedHistory.size + 1)
            request.add(ApiMessage(role = "system", content = systemContent))
            request.addAll(trimmedHistory)

            val reply = client.complete(request, tools)
            val text = reply.content?.trim().orEmpty()

            if (reply.toolCalls.isEmpty()) {
                val answer = text.ifBlank { "(модель вернула пустой ответ)" }
                history.add(ApiMessage(role = "assistant", content = answer))
                onEvent(AgentEvent.AssistantText(answer))
                finished = true
                break
            }

            history.add(
                ApiMessage(
                    role = "assistant",
                    content = reply.content,
                    toolCalls = reply.toolCalls
                )
            )
            if (text.isNotEmpty()) onEvent(AgentEvent.AssistantText(text))

            var stopReason: String? = null
            for ((index, call) in reply.toolCalls.withIndex()) {
                if (stopReason != null) {
                    history.add(
                        ApiMessage(
                            role = "tool",
                            content = "Пропущено: агент остановился без прогресса.",
                            toolCallId = call.id,
                            name = call.name
                        )
                    )
                    continue
                }

                currentCoroutineContext().ensureActive()
                val fingerprint = call.name + "|" + call.arguments
                if (fingerprint == lastFingerprint) {
                    repeatCount += 1
                } else {
                    lastFingerprint = fingerprint
                    repeatCount = 1
                }
                if (repeatCount >= 3) {
                    stopReason = "Я трижды повторил одно и то же действие без нового результата и останавливаюсь. Уточни задачу или проверь доступность инструмента."
                    history.add(
                        ApiMessage(
                            role = "tool",
                            content = "Команда не выполнена: обнаружен цикл повторяющихся вызовов.",
                            toolCallId = call.id,
                            name = call.name
                        )
                    )
                    continue
                }

                onEvent(AgentEvent.ToolStarted(call.name, call.arguments))
                val result = registry.execute(call)
                history.add(
                    ApiMessage(
                        role = "tool",
                        content = result,
                        toolCallId = call.id,
                        name = call.name
                    )
                )
                onEvent(AgentEvent.ToolFinished(call.name, result))

                if (result.startsWith("Ошибка")) {
                    consecutiveFailures += 1
                    if (consecutiveFailures >= 4) {
                        stopReason = "Четыре инструмента подряд вернули ошибку. Останавливаюсь. Последняя ошибка: ${result.take(300)}"
                    }
                } else {
                    consecutiveFailures = 0
                }

                if (index == reply.toolCalls.lastIndex && stopReason != null) {
                    break
                }
            }

            if (stopReason != null) {
                val remaining = reply.toolCalls.dropWhile { call ->
                    history.any { it.role == "tool" && it.toolCallId == call.id }
                }
                remaining.forEach { call ->
                    history.add(
                        ApiMessage(
                            role = "tool",
                            content = "Пропущено: агент остановился без прогресса.",
                            toolCallId = call.id,
                            name = call.name
                        )
                    )
                }
                history.add(ApiMessage(role = "assistant", content = stopReason))
                onEvent(AgentEvent.AssistantText(stopReason))
                finished = true
                break
            }
        }

        if (!finished) {
            val message = "Достигнут лимит шагов ($maxSteps). Увеличь лимит в настройках или уточни задачу."
            history.add(ApiMessage(role = "assistant", content = message))
            onEvent(AgentEvent.AssistantText(message))
        }
    }

    private fun trimHistory(history: List<ApiMessage>, limit: Int): List<ApiMessage> {
        if (limit <= 0 || history.size <= limit) return history
        var start = history.size - limit
        while (start < history.size && history[start].role != "user") {
            start++
        }
        if (start >= history.size) {
            val lastUser = history.indexOfLast { it.role == "user" }
            start = if (lastUser >= 0) lastUser else 0
        }
        while (start < history.size && history[start].role == "tool") {
            start++
        }
        return if (start <= 0) history else history.subList(start, history.size)
    }

    private fun sanitizeHistory(history: MutableList<ApiMessage>) {
        var i = 0
        while (i < history.size) {
            val message = history[i]
            if (message.role == "assistant" && message.toolCalls.isNotEmpty()) {
                val answered = mutableSetOf<String>()
                var j = i + 1
                while (j < history.size && history[j].role == "tool") {
                    history[j].toolCallId?.let { answered.add(it) }
                    j++
                }
                message.toolCalls
                    .filter { it.id !in answered }
                    .forEach { tc ->
                        history.add(
                            j,
                            ApiMessage(
                                role = "tool",
                                content = "Не выполнено: шаг был прерван.",
                                toolCallId = tc.id,
                                name = tc.name
                            )
                        )
                        j++
                    }
                i = j
            } else {
                i++
            }
        }
    }
}
