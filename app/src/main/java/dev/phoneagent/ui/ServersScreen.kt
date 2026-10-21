package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.SshServer
import kotlinx.coroutines.launch

@Composable
fun ServersScreen(vm: MainViewModel) {
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SshServer?>(null) }
    var deleteTarget by remember { mutableStateOf<SshServer?>(null) }

    Column(Modifier.fillMaxSize()) {
        Button(
            onClick = { editing = null; showEditor = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Добавить сервер"))
        }

        if (vm.servers.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                    Column(Modifier.padding(18.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                RoundedCornerShape(13.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Text(tr("Добавьте первый профиль"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(4.dp))
                    Text(
                        tr("Подключите SSH-сервер или локальный Android shell. Учётные данные хранятся в зашифрованных настройках."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(vm.servers, key = { it.id }) { server ->
                    var menuExpanded by remember(server.id) { mutableStateOf(false) }
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(Modifier.padding(start = 13.dp, end = 7.dp, top = 12.dp, bottom = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                            RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Dns,
                                        contentDescription = null,
                                        modifier = Modifier.size(21.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        server.name.ifBlank {
                                            if (server.type == SshServer.TYPE_LOCAL) tr("Локальный shell") else server.host
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        if (server.type == SshServer.TYPE_LOCAL) {
                                            tr("Локальный shell · Android")
                                        } else {
                                            "${server.username}@${server.host}:${server.port}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuExpanded = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = tr("Действия с профилем"))
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(tr("Изменить")) },
                                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                            onClick = { menuExpanded = false; editing = server; showEditor = true }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(tr("Удалить")) },
                                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                            onClick = { menuExpanded = false; deleteTarget = server }
                                        )
                                    }
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(
                                modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Text(
                                when {
                                    server.type == SshServer.TYPE_LOCAL ->
                                        tr("Без авторизации · команды от UID приложения")
                                    server.authType == SshServer.AUTH_KEY -> tr("Авторизация: приватный ключ")
                                    else -> tr("Авторизация: пароль")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        ServerEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onTest = { vm.testServer(it) },
            onSave = {
                vm.saveServer(it)
                showEditor = false
            }
        )
    }

    deleteTarget?.let { server ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Удалить сервер?")) },
            text = { Text(tr("«${server.name.ifBlank { server.host }}» будет удалён вместе с сохранёнными учётными данными.",
                "${server.name.ifBlank { server.host }} and its saved credentials will be deleted.")) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteServer(server.id)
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
private fun ServerEditorDialog(
    initial: SshServer?,
    onDismiss: () -> Unit,
    onTest: suspend (SshServer) -> String,
    onSave: (SshServer) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: SshServer.TYPE_SSH) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 22).toString()) }
    var username by remember { mutableStateOf(initial?.username ?: "") }
    var authType by remember { mutableStateOf(initial?.authType ?: SshServer.AUTH_PASSWORD) }
    var password by remember { mutableStateOf(initial?.password ?: "") }
    var privateKey by remember { mutableStateOf(initial?.privateKey ?: "") }
    var passphrase by remember { mutableStateOf(initial?.passphrase ?: "") }
    var showSecrets by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun buildServer(): SshServer? {
        if (type == SshServer.TYPE_LOCAL) {
            error = if (name.isBlank()) tr("Укажи название профиля") else null
            if (error != null) return null
            return SshServer(
                id = initial?.id ?: "",
                type = SshServer.TYPE_LOCAL,
                name = name.trim(),
                host = "localhost",
                port = 0,
                username = "shell",
                authType = SshServer.AUTH_PASSWORD
            )
        }

        val parsedPort = port.toIntOrNull()
        error = when {
            host.isBlank() -> tr("Укажи хост")
            username.isBlank() -> tr("Укажи пользователя")
            parsedPort == null || parsedPort !in 1..65535 -> tr("Некорректный порт")
            authType == SshServer.AUTH_PASSWORD && password.isEmpty() -> tr("Укажи пароль")
            authType == SshServer.AUTH_KEY && privateKey.isBlank() -> tr("Вставь приватный ключ")
            else -> null
        }
        if (error != null) return null
        return SshServer(
            id = initial?.id ?: "",
            type = SshServer.TYPE_SSH,
            name = name.trim().ifBlank { host.trim() },
            host = host.trim(),
            port = parsedPort ?: 22,
            username = username.trim(),
            authType = authType,
            password = password,
            privateKey = privateKey,
            passphrase = passphrase
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("Новый профиль") else tr("Редактировать профиль")) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Название")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == SshServer.TYPE_SSH,
                        onClick = { type = SshServer.TYPE_SSH },
                        label = { Text(tr("SSH-сервер")) }
                    )
                    FilterChip(
                        selected = type == SshServer.TYPE_LOCAL,
                        onClick = { type = SshServer.TYPE_LOCAL },
                        label = { Text(tr("Локальный shell")) }
                    )
                }
                if (type == SshServer.TYPE_SSH) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text(tr("Хост")) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { c -> c.isDigit() } },
                        label = { Text(tr("Порт")) },
                        modifier = Modifier.width(96.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(tr("Пользователь")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = authType == SshServer.AUTH_PASSWORD,
                        onClick = { authType = SshServer.AUTH_PASSWORD },
                        label = { Text(tr("Пароль")) }
                    )
                    FilterChip(
                        selected = authType == SshServer.AUTH_KEY,
                        onClick = { authType = SshServer.AUTH_KEY },
                        label = { Text(tr("Ключ")) }
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { showSecrets = !showSecrets }) {
                        Icon(
                            if (showSecrets) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = tr("Показать секреты")
                        )
                    }
                }

                if (authType == SshServer.AUTH_PASSWORD) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(tr("Пароль")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                } else {
                    OutlinedTextField(
                        value = privateKey,
                        onValueChange = { privateKey = it },
                        label = { Text(tr("Приватный ключ (PEM / OpenSSH)")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(tr("Passphrase (если есть)")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            tr("Команды выполняются через sh от имени приложения, без root. Доступны getprop, date, ls, df и файлы в песочнице приложения."),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val server = buildServer() ?: return@OutlinedButton
                        testing = true
                        testResult = tr("Подключение…")
                        scope.launch {
                            testResult = onTest(server)
                            testing = false
                        }
                    },
                    enabled = !testing
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Проверить подключение"))
                }

                testResult?.let {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            it,
                            modifier = Modifier.padding(9.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val server = buildServer() ?: return@TextButton
                onSave(server)
            }) { Text(tr("Сохранить")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена")) }
        }
    )
}
