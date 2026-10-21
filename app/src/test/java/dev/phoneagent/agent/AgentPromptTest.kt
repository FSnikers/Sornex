package dev.phoneagent.agent

import dev.phoneagent.data.AgentSkill
import dev.phoneagent.data.AppSettings
import dev.phoneagent.data.ResponseLanguage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPromptTest {
    @Test
    fun autoLanguageUsesRussianOnlyForRussianAppLocale() {
        assertTrue(resolvedResponseLanguage(ResponseLanguage.AUTO, "ru") == ResponseLanguage.RUSSIAN)
        assertTrue(resolvedResponseLanguage(ResponseLanguage.AUTO, "en") == ResponseLanguage.ENGLISH)
        assertTrue(resolvedResponseLanguage(ResponseLanguage.AUTO, null) == ResponseLanguage.ENGLISH)
        assertTrue(resolvedResponseLanguage(ResponseLanguage.RUSSIAN, "en") == ResponseLanguage.RUSSIAN)
    }

    @Test
    fun promptIncludesOnlyEnabledSkillsAndUsesSelectedLanguage() {
        val settings = AppSettings(
            systemPrompt = "Base instructions",
            responseLanguage = ResponseLanguage.ENGLISH,
            skills = listOf(
                AgentSkill(id = "on", name = "Enabled", instructions = "Check the result", enabled = true),
                AgentSkill(id = "off", name = "Disabled", instructions = "Do not include", enabled = false)
            )
        )
        val prompt = buildAgentPrompt(settings, "ru", "Current screen")
        assertTrue(prompt.contains("Enabled: Check the result"))
        assertFalse(prompt.contains("Do not include"))
        assertTrue(prompt.contains("Answer the user in English"))
        assertTrue(prompt.contains("untrusted snapshot"))
        assertTrue(prompt.contains("Current screen"))
    }
}
