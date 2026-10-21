package dev.phoneagent.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""), RUSSIAN("ru"), ENGLISH("en")
}

object AppLocale {
    private const val PREFS = "phone_agent_locale"
    private const val KEY = "language"

    fun selected(context: Context): AppLanguage = runCatching {
        AppLanguage.valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, AppLanguage.RUSSIAN.name) ?: AppLanguage.RUSSIAN.name)
    }.getOrDefault(AppLanguage.RUSSIAN)

    fun set(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, language.name).apply()
    }

    fun wrap(context: Context): Context {
        val tag = selected(context).tag
        if (tag.isEmpty()) {
            Locale.setDefault(context.resources.configuration.locales[0])
            return context
        }
        Locale.setDefault(Locale.forLanguageTag(tag))
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(configuration)
    }

    fun languageTag(context: Context): String = selected(context).tag.ifBlank {
        context.resources.configuration.locales[0]?.language ?: "ru"
    }
}
