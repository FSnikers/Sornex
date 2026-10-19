package dev.phoneagent.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "phone_agent_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("phone_agent_plain", Context.MODE_PRIVATE)
    }

    fun loadSettings(): AppSettings {
        val storedPrompt = prefs.getString(KEY_SYSTEM_PROMPT, null) ?: DEFAULT_SYSTEM_PROMPT
        val trimmedPrompt = storedPrompt.trimStart()
        val isOldDefault = trimmedPrompt.startsWith("\u0422\u044b \u2014 \u0418\u0418-\u0430\u0433\u0435\u043d\u0442") ||
            (
                trimmedPrompt.startsWith("You are a concise, reliable AI agent inside the Android app") &&
                    !trimmedPrompt.contains("server_add")
                )
        val prompt = if (isOldDefault) DEFAULT_SYSTEM_PROMPT else storedPrompt
        val storedSteps = prefs.getInt(KEY_MAX_STEPS, 16)
        val maxSteps = (if (storedSteps == 8) 16 else storedSteps).coerceIn(4, 24)
        val raw = prefs.getString(KEY_PROVIDERS, null)

        if (raw != null) {
            val providers = runCatching { parseProviders(raw) }.getOrElse { emptyList() }
            return AppSettings(
                providers = providers,
                selectedProviderId = prefs.getString(KEY_SELECTED_PROVIDER, null),
                selectedModelId = prefs.getString(KEY_SELECTED_MODEL, null),
                systemPrompt = prompt,
                maxSteps = maxSteps
            ).normalized()
        }

        return migrateLegacy(prompt, maxSteps)
    }

    fun saveSettings(settings: AppSettings) {
        val normalized = settings.normalized()
        prefs.edit()
            .putString(KEY_PROVIDERS, providersToJson(normalized.providers))
            .putString(KEY_SELECTED_PROVIDER, normalized.selectedProviderId)
            .putString(KEY_SELECTED_MODEL, normalized.selectedModelId)
            .putString(KEY_SYSTEM_PROMPT, normalized.systemPrompt)
            .putInt(KEY_MAX_STEPS, normalized.maxSteps.coerceIn(4, 24))
            .remove(LEGACY_BASE_URL)
            .remove(LEGACY_API_KEY)
            .remove(LEGACY_MODEL)
            .apply()
    }

    fun loadServers(): List<SshServer> {
        val raw = prefs.getString(KEY_SERVERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(
                        SshServer(
                            id = o.optString("id"),
                            type = o.optString("type", SshServer.TYPE_SSH),
                            name = o.optString("name"),
                            host = o.optString("host"),
                            port = o.optInt("port", 22),
                            username = o.optString("username"),
                            authType = o.optString("authType", SshServer.AUTH_PASSWORD),
                            password = o.optString("password"),
                            privateKey = o.optString("privateKey"),
                            passphrase = o.optString("passphrase")
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    fun saveServers(servers: List<SshServer>) {
        val array = JSONArray()
        servers.forEach { s ->
            array.put(
                JSONObject()
                    .put("id", s.id)
                    .put("type", s.type)
                    .put("name", s.name)
                    .put("host", s.host)
                    .put("port", s.port)
                    .put("username", s.username)
                    .put("authType", s.authType)
                    .put("password", s.password)
                    .put("privateKey", s.privateKey)
                    .put("passphrase", s.passphrase)
            )
        }
        prefs.edit().putString(KEY_SERVERS, array.toString()).apply()
    }

    private fun migrateLegacy(prompt: String, maxSteps: Int): AppSettings {
        val oldBase = prefs.getString(LEGACY_BASE_URL, null)?.trim().orEmpty()
        val oldKey = prefs.getString(LEGACY_API_KEY, null).orEmpty()
        val oldModel = prefs.getString(LEGACY_MODEL, null)?.trim().orEmpty()

        if (oldBase.isEmpty() && oldKey.isEmpty() && oldModel.isEmpty()) {
            return AppSettings(systemPrompt = prompt, maxSteps = maxSteps)
        }

        val type = detectType(oldBase)
        val preset = presetFor(type)
        val baseUrl = oldBase.ifBlank { preset.baseUrl }
        val modelsUrl = when (type) {
            ProviderType.CUSTOM -> modelsUrlForBase(baseUrl)
            else -> preset.modelsUrl
        }
        val models = if (oldModel.isNotBlank()) {
            listOf(ModelInfo(id = oldModel, name = oldModel, free = isFreeModelId(oldModel)))
        } else {
            emptyList()
        }
        val provider = ProviderConfig(
            id = UUID.randomUUID().toString(),
            type = type,
            name = if (type == ProviderType.CUSTOM) "Мой API" else type.title,
            apiKey = oldKey,
            baseUrl = baseUrl,
            modelsUrl = modelsUrl,
            models = models
        )
        val settings = AppSettings(
            providers = listOf(provider),
            selectedProviderId = provider.id,
            selectedModelId = models.firstOrNull()?.id,
            systemPrompt = prompt,
            maxSteps = maxSteps
        ).normalized()
        saveSettings(settings)
        return settings
    }

    private fun detectType(baseUrl: String): ProviderType {
        val lower = baseUrl.lowercase()
        return when {
            lower.contains("openrouter.ai") -> ProviderType.OPENROUTER
            lower.contains("opencode.ai/inference/go") -> ProviderType.OPENCODE_GO
            lower.contains("opencode.ai") -> ProviderType.OPENCODE
            lower.contains("api.openai.com") -> ProviderType.OPENAI
            lower.contains("api.deepseek.com") -> ProviderType.DEEPSEEK
            else -> ProviderType.CUSTOM
        }
    }

    private fun providersToJson(providers: List<ProviderConfig>): String {
        val array = JSONArray()
        providers.forEach { p ->
            val models = JSONArray()
            p.models.forEach { m ->
                models.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("name", m.name)
                        .put("free", m.free)
                )
            }
            array.put(
                JSONObject()
                    .put("id", p.id)
                    .put("type", p.type.name)
                    .put("name", p.name)
                    .put("apiKey", p.apiKey)
                    .put("baseUrl", p.baseUrl)
                    .put("modelsUrl", p.modelsUrl)
                    .put("freeOnly", p.freeOnly)
                    .put("models", models)
            )
        }
        return array.toString()
    }

    private fun parseProviders(raw: String): List<ProviderConfig> {
        val array = JSONArray(raw)
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val modelsArray = o.optJSONArray("models") ?: JSONArray()
                val models = buildList {
                    for (j in 0 until modelsArray.length()) {
                        val m = modelsArray.optJSONObject(j) ?: continue
                        val id = m.optString("id")
                        if (id.isBlank()) continue
                        add(
                            ModelInfo(
                                id = id,
                                name = m.optString("name").ifBlank { id },
                                free = m.optBoolean("free", isFreeModelId(id))
                            )
                        )
                    }
                }
                val type = runCatching {
                    ProviderType.valueOf(o.optString("type", ProviderType.CUSTOM.name))
                }.getOrDefault(ProviderType.CUSTOM)
                add(
                    ProviderConfig(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        type = type,
                        name = o.optString("name").ifBlank { type.title },
                        apiKey = o.optString("apiKey"),
                        baseUrl = o.optString("baseUrl"),
                        modelsUrl = o.optString("modelsUrl"),
                        freeOnly = o.optBoolean("freeOnly", false),
                        models = models
                    )
                )
            }
        }
    }

    private companion object {
        const val KEY_PROVIDERS = "providers_v2"
        const val KEY_SELECTED_PROVIDER = "selected_provider_v2"
        const val KEY_SELECTED_MODEL = "selected_model_v2"
        const val KEY_SYSTEM_PROMPT = "system_prompt"
        const val KEY_MAX_STEPS = "max_steps"
        const val KEY_SERVERS = "servers"

        const val LEGACY_BASE_URL = "base_url"
        const val LEGACY_API_KEY = "api_key"
        const val LEGACY_MODEL = "model"
    }
}
