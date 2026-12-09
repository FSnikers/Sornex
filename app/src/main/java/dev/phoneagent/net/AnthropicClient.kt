package dev.phoneagent.net

import android.content.Context
import android.util.Base64
import dev.phoneagent.data.ApiMessage
import dev.phoneagent.data.ChatAttachments
import dev.phoneagent.data.ProviderConfig
import dev.phoneagent.data.ToolCall
import kotlinx.coroutines.suspendCancellableCoroutine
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

/** Native Messages API adapter. Chat history and tool execution stay in AgentEngine. */
internal class AnthropicClient(
    private val context: Context,
    private val provider: ProviderConfig,
    private val modelId: String,
    private val maxOutputTokens: Int
) {
    private val client = OkHttpClient.Builder()
        .enforceHttpsForPlay()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun complete(history: List<ApiMessage>, definitions: JSONArray): AssistantReply {
        val system = history.filter { it.role == "system" }
            .mapNotNull { it.content?.takeIf(String::isNotBlank) }
            .joinToString("\n\n")
        val body = JSONObject()
            .put("model", modelId)
            .put("max_tokens", maxOutputTokens.takeIf { it > 0 } ?: 8192)
            .put("messages", convertMessages(history))
        if (system.isNotBlank()) body.put("system", system)
        val tools = convertTools(definitions)
        if (tools.length() > 0) body.put("tools", tools)

        val url = provider.baseUrl.trimEnd('/') + "/messages"
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("x-api-key", provider.apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .header("User-Agent", "Sornex/2.6 (Android)")
            .build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(
                        ApiException("Сеть недоступна: ${e.message}")
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!continuation.isActive) return
                        if (!resp.isSuccessful) {
                            val detail = runCatching {
                                JSONObject(raw).optJSONObject("error")?.optString("message")
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: raw.take(700)
                            continuation.resumeWithException(ApiException("HTTP ${resp.code}: $detail"))
                            return
                        }
                        runCatching { parseReply(raw) }
                            .onSuccess { continuation.resume(it) }
                            .onFailure { continuation.resumeWithException(
                                ApiException("Некорректный ответ Claude API: ${it.message}")
                            ) }
                    }
                }
            })
        }
    }

    private fun convertMessages(history: List<ApiMessage>): JSONArray {
        val output = JSONArray()
        var pendingResults = JSONArray()
        fun flushResults() {
            if (pendingResults.length() > 0) {
                output.put(JSONObject().put("role", "user").put("content", pendingResults))
                pendingResults = JSONArray()
            }
        }
        for (message in history) {
            if (message.role == "system") continue
            if (message.role == "tool") {
                val id = message.toolCallId ?: continue
                pendingResults.put(JSONObject()
                    .put("type", "tool_result")
                    .put("tool_use_id", id)
                    .put("content", message.content.orEmpty()))
                continue
            }
            flushResults()
            if (message.role == "user") {
                val blocks = JSONArray()
                if (!message.content.isNullOrBlank()) {
                    blocks.put(JSONObject().put("type", "text").put("text", message.content))
                }
                message.images.forEach { image ->
                    val encoded = Base64.encodeToString(
                        ChatAttachments.imageBytes(context, image), Base64.NO_WRAP)
                    blocks.put(JSONObject().put("type", "image").put("source", JSONObject()
                        .put("type", "base64")
                        .put("media_type", image.mimeType)
                        .put("data", encoded)))
                }
                if (blocks.length() > 0) {
                    output.put(JSONObject().put("role", "user").put("content", blocks))
                }
            } else if (message.role == "assistant") {
                val blocks = JSONArray()
                if (!message.content.isNullOrBlank()) {
                    blocks.put(JSONObject().put("type", "text").put("text", message.content))
                }
                message.toolCalls.forEach { call ->
                    val input = runCatching { JSONObject(call.arguments) }.getOrElse { JSONObject() }
                    blocks.put(JSONObject().put("type", "tool_use")
                        .put("id", call.id)
                        .put("name", call.name)
                        .put("input", input))
                }
                if (blocks.length() > 0) {
                    output.put(JSONObject().put("role", "assistant").put("content", blocks))
                }
            }
        }
        flushResults()
        return output
    }

    private fun convertTools(definitions: JSONArray): JSONArray = JSONArray().apply {
        for (index in 0 until definitions.length()) {
            val fn = definitions.optJSONObject(index)?.optJSONObject("function") ?: continue
            val name = fn.optString("name")
            if (name.isBlank()) continue
            put(JSONObject().put("name", name)
                .put("description", fn.optString("description"))
                .put("input_schema", fn.optJSONObject("parameters")
                    ?: JSONObject().put("type", "object")))
        }
    }

    private fun parseReply(raw: String): AssistantReply {
        val blocks = JSONObject(raw).optJSONArray("content")
            ?: throw ApiException("В ответе нет content")
        val text = StringBuilder()
        val calls = mutableListOf<ToolCall>()
        for (index in 0 until blocks.length()) {
            val block = blocks.optJSONObject(index) ?: continue
            when (block.optString("type")) {
                "text" -> text.append(block.optString("text"))
                "tool_use" -> {
                    val name = block.optString("name")
                    if (name.isNotBlank()) calls.add(ToolCall(
                        id = block.optString("id").ifBlank { "call_$index" },
                        name = name,
                        arguments = (block.optJSONObject("input") ?: JSONObject()).toString()
                    ))
                }
            }
        }
        return AssistantReply(text.toString().ifBlank { null }, calls)
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
