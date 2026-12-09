package dev.phoneagent.net

import android.content.Context
import android.util.Base64
import dev.phoneagent.data.ApiMessage
import dev.phoneagent.data.ChatAttachments
import dev.phoneagent.data.ProviderConfig
import dev.phoneagent.data.ProviderType
import dev.phoneagent.data.ToolCall
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AssistantReply(
    val content: String?,
    val toolCalls: List<ToolCall>
)

class ApiException(message: String) : IOException(message)

class OpenAiClient(
    private val context: Context,
    private val provider: ProviderConfig,
    private val modelId: String,
    private val sessionId: String,
    private val maxOutputTokens: Int = 0,
    private val temperature: Double = 0.7
) {

    private val client = OkHttpClient.Builder()
        .enforceHttpsForPlay()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun complete(
        messages: List<ApiMessage>,
        tools: JSONArray
    ): AssistantReply {
        if (provider.type == ProviderType.CLAUDE) {
            return AnthropicClient(context, provider, modelId, maxOutputTokens)
                .complete(messages, tools)
        }
        val body = withContext(Dispatchers.IO) {
            val targetMessages = if (provider.type == ProviderType.ACP_BRIDGE) {
                val user = messages.lastOrNull { it.role == "user" }
                    ?: throw ApiException("Для ACP нужен текст пользователя")
                if (user.images.isNotEmpty()) throw ApiException("ACP-мост пока принимает только текст")
                listOf(user)
            } else messages
            val bodyObject = JSONObject()
                .put("model", modelId)
                .put("messages", messagesToJson(targetMessages))
                .put("stream", false)
            if (provider.type != ProviderType.ACP_BRIDGE) {
                bodyObject.put("tools", tools).put("tool_choice", "auto")
            }
            if (provider.type != ProviderType.KIMI) bodyObject.put("temperature", temperature)
            if (maxOutputTokens > 0) bodyObject.put("max_tokens", maxOutputTokens)
            bodyObject.toString()
        }

        return try {
            execute(provider, body)
        } catch (e: ApiException) {
            if (provider.type == ProviderType.OPENCODE && shouldTryGo(e)) {
                execute(
                    provider.copy(
                        type = ProviderType.OPENCODE_GO,
                        baseUrl = GO_BASE_URL,
                        modelsUrl = GO_MODELS_URL
                    ),
                    body
                )
            } else {
                throw e
            }
        }
    }

    private suspend fun execute(target: ProviderConfig, body: String): AssistantReply {
        val requestBuilder = Request.Builder()
            .url(target.chatCompletionsUrl())
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("User-Agent", "Sornex/2.6 (Android)")

        if (target.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${target.apiKey.trim()}")
        }
        if (target.type == ProviderType.OPENROUTER) {
            requestBuilder.header("HTTP-Referer", "https://github.com/phone-ai-agent")
            requestBuilder.header("X-Title", "Sornex")
        }
        if (target.type == ProviderType.OPENCODE || target.type == ProviderType.OPENCODE_GO) {
            requestBuilder.header("x-opencode-session", sessionId)
        }
        if (target.type == ProviderType.ACP_BRIDGE) {
            requestBuilder.header("X-Sornex-Session", sessionId)
        }

        val request = requestBuilder.build()

        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { runCatching { call.cancel() } }

            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            ApiException("Сеть недоступна: ${e.message}")
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            val detail = extractError(text).ifBlank { resp.message }
                            if (continuation.isActive) {
                                continuation.resumeWithException(
                                    ApiException("HTTP ${resp.code}: $detail")
                                )
                            }
                            return
                        }
                        runCatching { parseReply(text) }
                            .onSuccess { if (continuation.isActive) continuation.resume(it) }
                            .onFailure {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(
                                        ApiException("Некорректный ответ API: ${it.message}. ${text.take(500)}")
                                    )
                                }
                            }
                    }
                }
            })
        }
    }

    private fun shouldTryGo(error: ApiException): Boolean {
        val message = error.message.orEmpty()
        return message.contains("HTTP 402") ||
            message.contains("HTTP 403") ||
            message.contains("insufficient", ignoreCase = true) ||
            message.contains("free tier", ignoreCase = true)
    }

    private fun extractError(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val o = JSONObject(trimmed)
            when (val err = o.opt("error")) {
                is JSONObject -> err.optString("message")
                is String -> err
                else -> o.optString("message")
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: trimmed.take(1_000)
    }

    private fun parseReply(text: String): AssistantReply {
        val root = JSONObject(text)
        val choices = root.optJSONArray("choices")
            ?: throw ApiException("В ответе нет choices")
        if (choices.length() == 0) throw ApiException("Пустой ответ модели")
        val message = choices.getJSONObject(0).optJSONObject("message")
            ?: throw ApiException("В ответе нет message")

        val content = parseContent(message.opt("content"))
        val toolCalls = mutableListOf<ToolCall>()
        val rawCalls = message.optJSONArray("tool_calls")
        if (rawCalls != null) {
            for (i in 0 until rawCalls.length()) {
                val item = rawCalls.optJSONObject(i) ?: continue
                val fn = item.optJSONObject("function") ?: continue
                val name = fn.optString("name")
                if (name.isBlank()) continue
                val args = when (val rawArgs = fn.opt("arguments")) {
                    is String -> rawArgs
                    null -> "{}"
                    else -> rawArgs.toString()
                }
                toolCalls.add(
                    ToolCall(
                        id = item.optString("id").ifBlank { "call_$i" },
                        name = name,
                        arguments = args
                    )
                )
            }
        }
        return AssistantReply(content, toolCalls)
    }

    private fun parseContent(raw: Any?): String? {
        return when (raw) {
            is String -> raw
            is JSONArray -> buildString {
                for (i in 0 until raw.length()) {
                    val part = raw.optJSONObject(i) ?: continue
                    val t = part.optString("text")
                    if (t.isNotEmpty()) append(t)
                }
            }.ifBlank { null }
            else -> null
        }
    }

    private fun messagesToJson(messages: List<ApiMessage>): JSONArray {
        val array = JSONArray()
        messages.forEach { m ->
            val o = JSONObject().put("role", m.role)
            when {
                m.role == "assistant" && m.toolCalls.isNotEmpty() -> {
                    o.put("content", m.content ?: JSONObject.NULL)
                    o.put("tool_calls", JSONArray().apply {
                        m.toolCalls.forEach { tc ->
                            put(
                                JSONObject()
                                    .put("id", tc.id)
                                    .put("type", "function")
                                    .put(
                                        "function",
                                        JSONObject()
                                            .put("name", tc.name)
                                            .put("arguments", tc.arguments)
                                    )
                            )
                        }
                    })
                }
                m.role == "user" && m.images.isNotEmpty() -> {
                    val parts = JSONArray()
                    if (!m.content.isNullOrBlank()) {
                        parts.put(JSONObject().put("type", "text").put("text", m.content))
                    }
                    m.images.forEach { image ->
                        val encoded = Base64.encodeToString(
                            ChatAttachments.imageBytes(context, image), Base64.NO_WRAP)
                        parts.put(JSONObject().put("type", "image_url").put("image_url",
                            JSONObject().put("url", "data:${image.mimeType};base64,$encoded")))
                    }
                    o.put("content", parts)
                }
                m.content == null -> o.put("content", JSONObject.NULL)
                else -> o.put("content", m.content)
            }
            if (m.toolCallId != null) o.put("tool_call_id", m.toolCallId)
            if (m.name != null) o.put("name", m.name)
            array.put(o)
        }
        return array
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val GO_BASE_URL = "https://opencode.ai/inference/go/openai/v1"
        private const val GO_MODELS_URL = "https://opencode.ai/inference/go/v1/models"
    }
}
