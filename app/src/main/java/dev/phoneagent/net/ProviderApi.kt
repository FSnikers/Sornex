package dev.phoneagent.net

import dev.phoneagent.data.ModelInfo
import dev.phoneagent.data.ProviderConfig
import dev.phoneagent.data.ProviderType
import dev.phoneagent.data.isFreeModelId
import dev.phoneagent.data.modelsUrlForBase
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ProviderApiException(message: String) : IOException(message)

object ProviderApi {

    private val client = OkHttpClient.Builder()
        .enforceHttpsForPlay()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun fetchModels(provider: ProviderConfig): List<ModelInfo> {
        val url = provider.modelsUrl.trim().ifBlank {
            modelsUrlForBase(provider.baseUrl)
        }
        if (url.isBlank()) throw ProviderApiException("Не задан URL списка моделей")

        val builder = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", "Sornex/2.6 (Android)")

        if (provider.type == ProviderType.CLAUDE) {
            builder.header("x-api-key", provider.apiKey.trim())
            builder.header("anthropic-version", "2023-06-01")
        } else if (provider.apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${provider.apiKey.trim()}")
        }
        if (provider.type == ProviderType.OPENROUTER) {
            builder.header("HTTP-Referer", "https://github.com/phone-ai-agent")
            builder.header("X-Title", "Sornex")
        }

        val request = builder.build()
        val (code, text) = execute(request)
        if (code !in 200..299) {
            throw ProviderApiException("HTTP $code: ${extractError(text)}")
        }

        val models = runCatching { parseModels(text, provider.type) }.getOrElse {
            throw ProviderApiException("Не удалось разобрать список моделей: ${it.message}")
        }
        if (models.isEmpty()) {
            throw ProviderApiException("Провайдер вернул пустой список моделей")
        }
        return models
    }

    private suspend fun execute(request: Request): Pair<Int, String> =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            ProviderApiException("Сеть недоступна: ${e.message}")
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (continuation.isActive) {
                            continuation.resume(resp.code to text)
                        }
                    }
                }
            })
        }

    private fun parseModels(text: String, type: ProviderType): List<ModelInfo> {
        val root = runCatching { JSONObject(text) }.getOrNull()
        val data = if (root == null) {
            JSONArray(text)
        } else {
            root.optJSONArray("data")
                ?: root.optJSONArray("models")
                ?: JSONArray()
        }

        val result = mutableListOf<ModelInfo>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id").ifBlank { item.optString("name") }.trim()
            if (id.isEmpty()) continue
            if (item.optString("lifecycle") == "retired") continue
            if (!isChatModel(type, id)) continue

            val name = item.optString("display_name")
                .ifBlank { item.optString("name") }
                .ifBlank { id }
            val pricing = item.optJSONObject("pricing")
            val promptPrice = pricing?.opt("prompt")?.toString()?.trim()
            val free = when (type) {
                ProviderType.OPENROUTER ->
                    id.contains(":free", ignoreCase = true) ||
                        promptPrice == "0" || promptPrice == "0.0" || promptPrice == "0.00"

                ProviderType.OPENCODE, ProviderType.OPENCODE_GO -> id.endsWith("-free")
                else -> isFreeModelId(id)
            }
            result.add(ModelInfo(id = id, name = name, free = free))
        }

        return result
            .distinctBy { it.id }
            .sortedWith(compareByDescending<ModelInfo> { it.free }.thenBy { it.name.lowercase() })
    }

    private fun isChatModel(type: ProviderType, id: String): Boolean {
        val lower = id.lowercase()

        val blockedFragments = listOf(
            "embedding", "embed-", "whisper", "tts", "dall-e", "moderation",
            "transcribe", "realtime", "gpt-image", "sora", "rerank", "bge-",
            "stable-diffusion", "flux-", "colpali", "search-preview", "computer-use",
            "instruct", "davinci", "babbage"
        )
        if (blockedFragments.any { lower.contains(it) }) return false
        if (lower == "test" || lower.startsWith("jev-")) return false

        return when (type) {
            ProviderType.OPENCODE -> {
                if (lower.endsWith("-free")) true
                else listOf(
                    "deepseek-", "glm-", "minimax-", "kimi-", "mistral-large",
                    "big-pickle", "qwen3.8-max"
                ).any { lower.startsWith(it) }
            }

            ProviderType.OPENCODE_GO -> {
                if (lower.endsWith("-free")) true
                else listOf(
                    "deepseek-", "glm-", "kimi-", "longcat-", "mimo-",
                    "hy3", "hy4-", "step-5-"
                ).any { lower.startsWith(it) }
            }

            else -> true
        }
    }

    private fun extractError(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return "пустой ответ"
        val parsed = runCatching {
            val o = JSONObject(trimmed)
            when (val err = o.opt("error")) {
                is JSONObject -> err.optString("message")
                is String -> err
                else -> o.optString("message")
            }
        }.getOrNull()
        return parsed?.takeIf { it.isNotBlank() }?.take(800) ?: trimmed.take(800)
    }
}
