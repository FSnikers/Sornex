package dev.phoneagent.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSkillTest {
    @Test
    fun upgradeAddsNewSkillsAndKeepsDisabledChoice() {
        val legacy = LEGACY_AGENT_SKILLS.first().copy(enabled = false)
        val custom = AgentSkill(id = "my-skill", name = "Mine", instructions = "Do this")

        val result = mergeBuiltInSkills(listOf(legacy, custom))

        assertEquals(DEFAULT_AGENT_SKILLS.size + 1, result.size)
        assertEquals(DEFAULT_AGENT_SKILLS.first().instructions, result.first().instructions)
        assertFalse(result.first().enabled)
        assertTrue(result.any { it.id == "phone_diagnostics" })
        assertEquals(custom, result.last())
    }

    @Test
    fun upgradePreservesEditedBuiltIn() {
        val edited = LEGACY_AGENT_SKILLS.first().copy(instructions = "My server procedure")

        val result = mergeBuiltInSkills(listOf(edited))

        assertEquals(edited, result.first { it.id == "server_diagnostics" })
    }
}
