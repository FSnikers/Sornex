package dev.phoneagent.net

import dev.phoneagent.data.McpServerConfig
import dev.phoneagent.data.McpToolConfig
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class McpException(message: String) : IOException(message)

object McpClient {

    private val client = OkHttpClient.Builder()
        .enforceHttpsForPlay()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val requestIds = AtomicInteger(1)

    suspend fun fetchTools(server: McpServerConfig): List<McpToolConfig> {
        val sessionId = initialize(server)
        val tools = JSONArray()
        var cursor: String? = null
        var pages = 0
        while (pages < 5) {
            val params = JSONObject()
            if (!cursor.isNullOrBlank()) params.put("cursor", cursor)
            val response = rpc(server, "tools/list", params, sessionId)
            val result = response.optJSONObject("result") ?: JSONObject()
            val page = result.optJSONArray("tools") ?: break
            for (i in 0 until page.length()) {
                page.optJSONObject(i)?.let { tools.put(it) }
            }
            cursor = result.optString("nextCursor").ifBlank { null }
            pages += 1
            if (cursor == null) break
        }
        val exposedNames = mutableSetOf<String>()
        val prefix = "mcp_" + server.id.replace("-", "").take(8) + "_"

        return buildList {
            for (i in 0 until tools.length()) {
                val item = tools.optJSONObject(i) ?: continue
                val remoteName = item.optString("name").trim()
                if (remoteName.isBlank()) continue
                val base = remoteName
                    .replace(Regex("[^A-Za-z0-9_-]"), "_")
                    .trim('_')
                    .ifBlank { "tool" }
                    .take(46)
                var exposed = (prefix + base).take(60)
                var suffix = 2
                while (!exposedNames.add(exposed)) {
                    exposed = (prefix + base).take(56) + "_$suffix"
                    suffix += 1
                }
                val schema = item.opt("inputSchema")
                add(
                    McpToolConfig(
                        exposedName = exposed,
                        remoteName = remoteName,
                        description = item.optString("description").take(700),
                        inputSchema = if (schema == null || schema == JSONObject.NULL) {
                            """{"type":"object","properties":{}}"""
                        } else {
                            schema.toString()
                        }
                    )
                )
            }
        }
    }

    suspend fun callTool(
        server: McpServerConfig,
        remoteName: String,
        argumentsJson: String
    ): String {
        val sessionId = initialize(server)
        val args = runCatching {
            if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
        }.getOrElse { JSONObject() }
        val params = JSONObject()
            .put("name", remoteName)
            .put("arguments", args)
        val response = rpc(server, "tools/call", params, sessionId)
        val result = response.optJSONObject("result") ?: JSONObject()
        val isError = result.optBoolean("isError", false)
        val builder = StringBuilder()
        val content = result.optJSONArray("content")
        if (content != null) {
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                when (item.optString("type")) {
                    "text" -> builder.append(item.optString("text"))
                    "image" -> builder.append("[image ").append(item.optString("mimeType", "image")).append("]")
                    "audio" -> builder.append("[audio ").append(item.optString("mimeType", "audio")).append("]")
                    "resource" -> {
                        val resource = item.optJSONObject("resource")
                        builder.append(
                            resource?.optString("text")
                                ?: resource?.optString("uri")
                                ?: item.toString()
                        )
                    }

                    else -> builder.append(item.toString())
                }
                if (i != content.length() - 1) builder.append('\n')
            }
        }
        val structured = result.opt("structuredContent")
        if (structured != null && structured != JSONObject.NULL && builder.isEmpty()) {
            builder.append(structured.toString())
        }
        if (builder.isEmpty()) {
            builder.append(if (isError) "Инструмент вернул ошибку без описания" else "Инструмент выполнен без текстового результата")
        }
        val text = builder.toString().take(20_000)
        return if (isError) "Ошибка MCP: $text" else text
    }

    private suspend fun initialize(server: McpServerConfig): String? {
        val versions = listOf("2025-03-26", "2024-11-05")
        var lastError: Throwable? = null
        for (version in versions) {
            try {
                val params = JSONObject()
                    .put("protocolVersion", version)
                    .put("capabilities", JSONObject())
                    .put(
                        "clientInfo",
                        JSONObject()
                            .put("name", "Sornex")
                            .put("version", "2.6")
                    )
                val result = postRpc(server, "initialize", params, null)
                val sessionId = result.first
                notifyInitialized(server, sessionId)
                return sessionId
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: McpException("Не удалось инициализировать MCP-сессию")
    }

    private suspend fun notifyInitialized(server: McpServerConfig, sessionId: String?) {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", "notifications/initialized")
        runCatching { post(server, body.toString(), sessionId) }
    }

    private suspend fun rpc(
        server: McpServerConfig,
        method: String,
        params: JSONObject,
        sessionId: String?
    ): JSONObject {
        val result = postRpc(server, method, params, sessionId)
        return result.second
    }

    private suspend fun postRpc(
        server: McpServerConfig,
        method: String,
        params: JSONObject,
        sessionId: String?
    ): Pair<String?, JSONObject> {
        val id = requestIds.getAndIncrement()
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", method)
            .put("params", params)
        val http = post(server, body.toString(), sessionId)
        if (http.code !in 200..299) {
            if (http.code == 401 || http.code == 403) {
                throw McpException("MCP отклонил авторизацию (HTTP ${http.code}). Проверьте токен/заголовки.")
            }
            throw McpException("MCP HTTP ${http.code}: ${http.body.take(500)}")
        }
        val message = parseRpcMessage(http.body, id) ?: throw McpException("Пустой ответ MCP")
        val error = message.optJSONObject("error")
        if (error != null) {
            throw McpException(error.optString("message", "Ошибка MCP"))
        }
        return http.sessionId to message
    }

    private suspend fun post(
        server: McpServerConfig,
        body: String,
        sessionId: String?
    ): HttpResult {
        val builder = Request.Builder()
            .url(server.url)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("User-Agent", "Sornex/2.6 (Android)")
        if (server.token.isNotBlank()) {
            builder.header("Authorization", "Bearer ${server.token.trim()}")
        }
        server.headers.lines().forEach { line ->
            val index = line.indexOf(':')
            if (index > 0) {
                val name = line.substring(0, index).trim()
                val value = line.substring(index + 1).trim()
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    builder.header(name, value)
                }
            }
        }
        if (!sessionId.isNullOrBlank()) {
            builder.header("Mcp-Session-Id", sessionId)
        }
        val request = builder.build()
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            McpException("MCP недоступен: ${e.message}")
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val text = resp.body?.string().orEmpty()
                        val sid = resp.header("Mcp-Session-Id")
                        if (continuation.isActive) {
                            continuation.resume(
                                HttpResult(
                                    code = resp.code,
                                    body = text,
                                    sessionId = sid
                                )
                            )
                        }
                    }
                }
            })
        }
    }

    private fun parseRpcMessage(text: String, id: Int): JSONObject? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("{")) {
            return runCatching { JSONObject(trimmed) }.getOrNull()
        }
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed).optJSONObject(0) }.getOrNull()
        }

        var candidate: JSONObject? = null
        val data = StringBuilder()
        for (line in trimmed.lineSequence()) {
            when {
                line.startsWith("data:") -> {
                    if (data.isNotEmpty()) data.append('\n')
                    data.append(line.removePrefix("data:").trimStart())
                }

                line.isBlank() && data.isNotEmpty() -> {
                    val parsed = runCatching { JSONObject(data.toString()) }.getOrNull()
                    data.setLength(0)
                    if (parsed != null) {
                        if (parsed.optInt("id", -1) == id) return parsed
                        if (parsed.has("result") || parsed.has("error")) candidate = parsed
                    }
                }
            }
        }
        if (data.isNotEmpty()) {
            val parsed = runCatching { JSONObject(data.toString()) }.getOrNull()
            if (parsed != null) {
                if (parsed.optInt("id", -1) == id) return parsed
                if (parsed.has("result") || parsed.has("error")) candidate = parsed
            }
        }
        return candidate
    }

    private data class HttpResult(
        val code: Int,
        val body: String,
        val sessionId: String?
    )

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
}
