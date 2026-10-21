package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.AgentSkill
import dev.phoneagent.data.DEFAULT_AGENT_SKILLS
import java.util.Locale

private val englishBuiltInLabels = mapOf(
    "server_diagnostics" to ("Linux and SSH" to "Fast checks for load, storage, and logs"),
    "service_operations" to ("Services and containers" to "systemd, Docker, and web servers"),
    "network_checks" to ("Network, DNS, and HTTPS" to "Check routes, names, ports, and responses"),
    "code_and_files" to ("Code and files" to "Create and edit files, then verify them"),
    "phone_navigation" to ("Screen control" to "Precise actions in the visible interface"),
    "phone_diagnostics" to ("Android diagnostics" to "Version, battery, apps, and errors"),
    "mcp_workflow" to ("Connected tools" to "Choose the right MCP tool and verify its result")
)

private fun AgentSkill.localizedLabels(): AgentSkill {
    if (Locale.getDefault().language != "en") return this
    val builtIn = DEFAULT_AGENT_SKILLS.firstOrNull { it.id == id } ?: return this
    val labels = englishBuiltInLabels[id] ?: return this
    return copy(
        name = if (name == builtIn.name) labels.first else name,
        description = if (description == builtIn.description) labels.second else description
    )
}

private fun restoreBuiltInLabels(saved: AgentSkill, original: AgentSkill?): AgentSkill {
    if (original == null || Locale.getDefault().language != "en") return saved
    val builtIn = DEFAULT_AGENT_SKILLS.firstOrNull { it.id == original.id } ?: return saved
    val labels = englishBuiltInLabels[original.id] ?: return saved
    return saved.copy(
        name = if (original.name == builtIn.name && saved.name == labels.first) builtIn.name else saved.name,
        description = if (original.description == builtIn.description &&
            saved.description == labels.second) builtIn.description else saved.description
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillsSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<AgentSkill?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<AgentSkill?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Навыки агента"), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f))
                Icon(Icons.Default.AutoAwesome, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                tr("Включённые навыки добавляют методы работы к системному промпту. Они помогают агенту проверять результат, но не дают ему новых разрешений."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            vm.settings.skills.forEach { skill ->
                val displaySkill = skill.localizedLabels()
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(displaySkill.name, fontWeight = FontWeight.SemiBold)
                                if (displaySkill.description.isNotBlank()) {
                                    Text(displaySkill.description, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(checked = skill.enabled,
                                onCheckedChange = { vm.setSkillEnabled(skill.id, it) })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (DEFAULT_AGENT_SKILLS.any { it.id == skill.id }) tr("Встроенный") else tr("Мой навык"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { editing = skill; showEditor = true }) {
                                Icon(Icons.Default.Edit, contentDescription = tr("Изменить навык"))
                            }
                            if (DEFAULT_AGENT_SKILLS.none { it.id == skill.id }) {
                                IconButton(onClick = { deleteTarget = skill }) {
                                    Icon(Icons.Default.Delete, contentDescription = tr("Удалить навык"))
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { editing = null; showEditor = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(tr("Добавить навык"))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showEditor) {
        SkillEditorDialog(
            initial = editing?.localizedLabels(),
            onDismiss = { showEditor = false },
            onSave = { vm.upsertSkill(restoreBuiltInLabels(it, editing)); showEditor = false }
        )
    }
    deleteTarget?.let { skill ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Удалить навык?")) },
            text = { Text(tr("«${skill.localizedLabels().name}» больше не будет использоваться агентом.",
                "${skill.localizedLabels().name} will no longer be used by the agent.")) },
            confirmButton = {
                TextButton(onClick = { vm.deleteSkill(skill.id); deleteTarget = null }) {
                    Text(tr("Удалить"))
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(tr("Отмена")) } }
        )
    }
}

@Composable
private fun SkillEditorDialog(
    initial: AgentSkill?,
    onDismiss: () -> Unit,
    onSave: (AgentSkill) -> Unit
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var instructions by remember(initial?.id) { mutableStateOf(initial?.instructions.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("Новый навык") else tr("Изменить навык")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(tr("Опишите метод работы: когда его применять и как проверять результат."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = name, onValueChange = { name = it.take(60) },
                    label = { Text(tr("Название")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description,
                    onValueChange = { description = it.take(160) },
                    label = { Text(tr("Краткое описание")) }, maxLines = 2,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = instructions,
                    onValueChange = { instructions = it.take(4000) },
                    label = { Text(tr("Инструкции агенту")) }, minLines = 5, maxLines = 12,
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave((initial ?: AgentSkill(name = name, instructions = instructions)).copy(
                        name = name, description = description, instructions = instructions
                    ))
                },
                enabled = name.isNotBlank() && instructions.isNotBlank()
            ) { Text(tr("Сохранить")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Отмена")) } }
    )
}
