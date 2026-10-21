package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.McpServerConfig
import dev.phoneagent.data.McpToolConfig
import kotlinx.coroutines.launch

@Composable
fun McpScreen(vm: MainViewModel) {
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<McpServerConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<McpServerConfig?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var infoExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        message?.let { text ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { message = null }) { Text("OK") }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { infoExpanded = !infoExpanded }
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            tr("Инструменты MCP имеют доступ к данным диалога. Включайте только доверенные серверы."),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Icon(
                            if (infoExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (infoExpanded) tr("Свернуть сведения") else tr("Подробнее об MCP")
                        )
                    }
                    if (infoExpanded) {
                        Spacer(Modifier.size(8.dp))
                    Text(
                            tr("MCP-сервер добавляет агенту поиск, файлы и другие инструменты. Нужен Streamable HTTP endpoint, обычно /mcp. Токены сохраняются в зашифрованных настройках."),
                            style = MaterialTheme.typography.bodySmall
                    )
                    }
                }
            }
        }

        if (vm.mcpServers.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        McpAvatar(44.dp)
                        Spacer(Modifier.size(12.dp))
                        Text(tr("Пока нет MCP-серверов"), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.size(4.dp))
                        Text(
                            tr("Добавьте endpoint своего MCP-сервера — приложение загрузит список инструментов и подключит их к агенту."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(vm.mcpServers, key = { it.id }) { server ->
            McpCard(
                server = server,
                refreshing = vm.refreshingMcpId == server.id,
                onToggle = { enabled ->
                    vm.setMcpEnabled(server.id, enabled)
                    if (enabled && server.tools.isEmpty()) {
                        scope.launch {
                            vm.refreshMcpServer(server.id).fold(
                                onSuccess = { message = tr("Загружено инструментов: $it") },
                                onFailure = { message = tr("Не удалось загрузить: ${it.message}",
                                    "Could not load: ${it.message}") }
                            )
                        }
                    }
                },
                onRefresh = {
                    scope.launch {
                        vm.refreshMcpServer(server.id).fold(
                            onSuccess = { message = tr("Инструменты «${server.name}» обновлены: $it") },
                            onFailure = { message = tr("Ошибка: ${it.message}") }
                        )
                    }
                },
                onEdit = { editing = server; showEditor = true },
                onDelete = { deleteTarget = server }
            )
        }
        item {
            Surface(
                onClick = { editing = null; showEditor = true },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    McpAvatar(38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("Добавить MCP-сервер"), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium)
                        Text(tr("Подключить внешние инструменты"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.Add, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    if (showEditor) {
        McpEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onLoadTools = { draft -> vm.loadMcpTools(draft) },
            onSave = { server ->
                val id = vm.upsertMcpServer(server)
                showEditor = false
                if (server.enabled) {
                    scope.launch {
                        vm.refreshMcpServer(id).fold(
                            onSuccess = {
                                message = tr("MCP «${server.name.ifBlank { server.url }}»: загружено $it инструментов")
                            },
                            onFailure = {
                                message = tr("MCP сохранён, но инструменты не загрузились: ${it.message}",
                                    "MCP saved, but tools could not load: ${it.message}")
                            }
                        )
                    }
                } else {
                    message = tr("MCP «${server.name.ifBlank { server.url }}» сохранён")
                }
            }
        )
    }

    deleteTarget?.let { server ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Удалить MCP-сервер?")) },
            text = { Text(tr("«${server.name.ifBlank { server.url }}» и его инструменты будут удалены.",
                "${server.name.ifBlank { server.url }} and its tools will be deleted.")) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteMcpServer(server.id)
                    deleteTarget = null
                }) { Text(tr("Удалить")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("Отмена")) }
            }
        )
    }
}

@Composable
private fun McpAvatar(size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Extension,
            contentDescription = null,
            modifier = Modifier.size(size * 0.55f),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun McpCard(
    server: McpServerConfig,
    refreshing: Boolean,
    onToggle: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember(server.id) { mutableStateOf(false) }
    var toolsExpanded by remember(server.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                McpAvatar(38.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        server.name.ifBlank { tr("MCP-сервер") },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        server.url,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = server.enabled,
                    onCheckedChange = onToggle
                )
            }

            HorizontalDivider(modifier = Modifier.padding(top = 10.dp, bottom = 5.dp),
                color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Инструментов: ${server.tools.size} · ${if (server.enabled) "включён" else "выключен"}"),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = tr("Действия с MCP-сервером"))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(tr("Изменить")) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { menuExpanded = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Удалить")) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }

            if (toolsExpanded && server.tools.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    server.tools.take(10).forEach { tool ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                tool.remoteName,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.size(3.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (server.tools.isNotEmpty()) {
                    TextButton(onClick = { toolsExpanded = !toolsExpanded }) {
                        Text(if (toolsExpanded) tr("Скрыть инструменты") else tr("Показать инструменты"))
                        Icon(
                            if (toolsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                } else {
                    Text(
                        tr("Список инструментов пока пуст"),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onRefresh, enabled = !refreshing) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Обновить"))
                }
            }
        }
    }
}

@Composable
private fun McpEditorDialog(
    initial: McpServerConfig?,
    onDismiss: () -> Unit,
    onLoadTools: suspend (McpServerConfig) -> List<McpToolConfig>,
    onSave: (McpServerConfig) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    var token by remember { mutableStateOf(initial?.token ?: "") }
    var headers by remember { mutableStateOf(initial?.headers ?: "") }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }
    var showToken by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fetched by remember { mutableStateOf<List<McpToolConfig>?>(null) }
    val scope = rememberCoroutineScope()

    fun buildConfig(): McpServerConfig? {
        val cleanUrl = url.trim()
        error = when {
            cleanUrl.isBlank() -> tr("Укажите MCP endpoint")
            !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://") ->
                tr("URL должен начинаться с http:// или https://")
            else -> null
        }
        if (error != null) return null
        return McpServerConfig(
            id = initial?.id ?: "",
            name = name.trim().ifBlank { "MCP" },
            url = cleanUrl,
            token = token.trim(),
            headers = headers,
            enabled = enabled,
            tools = fetched ?: initial?.tools.orEmpty()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("Новый MCP-сервер") else tr("MCP-сервер")) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    tr("Streamable HTTP MCP endpoint. Для серверов с SSE-only транспортом может потребоваться отдельный HTTP-шлюз."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Название")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    label = { Text("MCP endpoint") },
                    placeholder = { Text("https://example.com/mcp") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(tr("Bearer-токен (необязательно)")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = tr("Показать токен")
                            )
                        }
                    }
                )
                OutlinedTextField(
                    value = headers,
                    onValueChange = { headers = it },
                    label = { Text(tr("Доп. заголовки (Key: Value)")) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Включён"), modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                if (fetched != null) {
                    val tools = fetched.orEmpty()
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                tr("Найдено инструментов: ${tools.size}"),
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (tools.isNotEmpty()) {
                                Spacer(Modifier.size(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    tools.take(12).forEach { tool ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                tool.remoteName,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Загружаю инструменты…"), style = MaterialTheme.typography.bodySmall)
                    }
                }

                error?.let {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            it,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val config = buildConfig() ?: return@OutlinedButton
                        loading = true
                        error = null
                        scope.launch {
                            runCatching { onLoadTools(config) }
                                .onSuccess { fetched = it }
                                .onFailure { error = it.message ?: tr("Не удалось подключиться") }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Проверить и загрузить инструменты"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val config = buildConfig() ?: return@Button
                    onSave(config)
                },
                enabled = !loading
            ) {
                Text(tr("Сохранить"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена")) }
        }
    )
}
