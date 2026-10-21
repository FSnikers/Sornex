package dev.phoneagent.ui

import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import android.widget.Toast
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.ChatEntry
import dev.phoneagent.data.ChatAttachment
import dev.phoneagent.data.ModelInfo
import dev.phoneagent.data.ProviderConfig
import java.io.File

@Composable
fun ChatTopBar(
    vm: MainViewModel,
    onOpenDrawer: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenDrawer) {
                Icon(Icons.Default.Menu, contentDescription = tr("Список чатов", "Chats"))
            }
            Text(vm.currentSession?.title?.let(::tr) ?: tr("Новый чат", "New chat"),
                modifier = Modifier.weight(1f).padding(start = 6.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = vm::newChat) {
                Icon(Icons.Default.Add, contentDescription = tr("Начать новый чат", "Start new chat"))
            }
        }
    }
}

@Composable
private fun ModelChip(
    provider: ProviderConfig?,
    model: ModelInfo?,
    onClick: () -> Unit
) {
    val color = provider?.let { providerColor(it.type) } ?: MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.70f),
        contentColor = color
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(color, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(
            text = model?.let { shortModelName(it.id, 24) } ?: tr("Выбрать модель", "Choose model"),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp)
            )
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun ChatScreen(
    vm: MainViewModel,
    onOpenModels: () -> Unit,
    onPickModel: () -> Unit
) {
    var input by rememberSaveable(vm.currentSessionId, vm.draftResetToken) {
        mutableStateOf("")
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importAttachment(uri)
    }
    val listState = rememberLazyListState()
    val lastEntry = vm.chat.lastOrNull()

    LaunchedEffect(vm.chat.size, lastEntry, vm.isRunning) {
        if (vm.chat.isNotEmpty() || vm.isRunning) {
            val target = if (vm.isRunning) vm.chat.size else (vm.chat.size - 1).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    fun submit() {
        if ((input.isNotBlank() || vm.pendingAttachments.isNotEmpty()) && !vm.isRunning) {
            vm.send(input)
            input = ""
        }
    }

    Column(Modifier.fillMaxWidth().imePadding()) {
        if (vm.chat.isEmpty()) {
            EmptyChat(
                hasModel = vm.activeModel != null,
                onSuggestion = { input = it },
                onSetup = onOpenModels,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(vm.chat) { entry ->
                    ChatBubble(
                        entry = entry,
                        canRepeat = !vm.isRunning,
                        isRunning = vm.isRunning,
                        onEdit = { input = it },
                        onRepeat = { if (!vm.isRunning) vm.send(it) }
                    )
                }
                if (vm.isRunning) {
                    item { WorkingBubble() }
                }
            }
        }

        if (vm.activeModel == null && vm.chat.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("Модель не выбрана"),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    TextButton(onClick = onPickModel) { Text(tr("Выбрать")) }
                }
            }
        }

        vm.attachmentError?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp))
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                if (vm.pendingAttachments.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.pendingAttachments.forEach { attachment ->
                            Surface(shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant) {
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 9.dp)) {
                                    Icon(Icons.Default.InsertDriveFile, contentDescription = null,
                                        modifier = Modifier.size(16.dp))
                                    Text(attachment.name, modifier = Modifier.padding(start = 5.dp),
                                        maxLines = 1, style = MaterialTheme.typography.labelSmall)
                                    IconButton(onClick = { vm.removeAttachment(attachment.path) },
                                        modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = tr("Убрать файл", "Remove file"),
                                            modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.size(8.dp))
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 7.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    minLines = 2, maxLines = 6,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    decorationBox = { inner ->
                        Box {
                            if (input.isEmpty()) {
                                Text(tr("Написать сообщение…", "Message…"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            inner()
                        }
                    }
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.AttachFile, contentDescription = tr("Прикрепить файл", "Attach file"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ModelChip(provider = vm.activeProvider, model = vm.activeModel,
                        onClick = onPickModel)
                    Spacer(Modifier.weight(1f))
                    FilledIconButton(
                        onClick = { if (vm.isRunning) vm.stop() else submit() },
                        enabled = vm.isRunning || input.isNotBlank() || vm.pendingAttachments.isNotEmpty(),
                        modifier = Modifier.size(40.dp), shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                    ) {
                        Icon(if (vm.isRunning) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (vm.isRunning) tr("Остановить", "Stop")
                            else tr("Отправить", "Send"), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChat(
    hasModel: Boolean,
    onSuggestion: (String) -> Unit,
    onSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        ChatSuggestion(
            Icons.Default.Description,
            tr("Объясни код"),
            tr("Разобрать файл или фрагмент"),
            tr("Помоги разобраться с кодом и объясни, как он работает")
        ),
        ChatSuggestion(
            Icons.Default.Lightbulb,
            tr("Идеи и план"),
            tr("Разбить задачу на шаги"),
            tr("Помоги составить план для моей задачи")
        ),
        ChatSuggestion(
            Icons.Default.Dns,
            tr("Работа с серверами"),
            tr("Проверить состояние и найти причину"),
            tr("Проверь доступные серверы и расскажи об их состоянии")
        )
    )
    Box(modifier.fillMaxWidth().padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (hasModel) tr("Чем помочь?", "How can I help?")
                else tr("Подключите модель", "Connect a model"),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.size(8.dp))
            Text(if (hasModel) tr("Спросите, приложите файл или поручите задачу агенту.",
                    "Ask a question, attach a file, or give the agent a task.")
                else tr("Добавьте провайдера и выберите модель, чтобы начать диалог.",
                    "Add a provider and choose a model to start chatting."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!hasModel) TextButton(onClick = onSetup) {
                Text(tr("Настроить модель", "Set up model"))
            }
            Spacer(Modifier.size(26.dp))
            suggestions.forEach { suggestion ->
                Surface(onClick = { onSuggestion(suggestion.prompt) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(suggestion.icon, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp))
                        Text(suggestion.title, modifier = Modifier.weight(1f).padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

private data class ChatSuggestion(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val prompt: String
)

@Composable
private fun ChatBubble(
    entry: ChatEntry,
    canRepeat: Boolean,
    isRunning: Boolean,
    onEdit: (String) -> Unit,
    onRepeat: (String) -> Unit
) {
    when (entry) {
        is ChatEntry.User -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.Top
        ) {
            MessageMenu(
                text = entry.text,
                isUser = true,
                canRepeat = canRepeat && entry.attachments.isEmpty(),
                onEdit = { onEdit(entry.text) },
                onRepeat = { onRepeat(entry.text) }
            )
            Spacer(Modifier.width(2.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (entry.text.isNotBlank()) SelectionContainer { Text(entry.text) }
                    entry.attachments.forEach { attachment ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.InsertDriveFile, contentDescription = null,
                                modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(attachment.name, style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        is ChatEntry.Assistant -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.widthIn(max = 330.dp)
            ) {
                SelectionContainer {
                    MarkdownText(
                        entry.text,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
            Spacer(Modifier.width(2.dp))
            MessageMenu(
                text = entry.text,
                isUser = false,
                canRepeat = false,
                onEdit = {},
                onRepeat = {}
            )
        }

        is ChatEntry.Tool -> ToolBubble(entry, isRunning)

        is ChatEntry.File -> FileBubble(entry)

        is ChatEntry.Error -> Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                entry.message,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun MessageMenu(
    text: String,
    isUser: Boolean,
    canRepeat: Boolean,
    onEdit: () -> Unit,
    onRepeat: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = tr("Действия с сообщением"),
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(tr("Копировать")) },
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                onClick = {
                    clipboard.setText(AnnotatedString(text))
                    expanded = false
                }
            )
            if (isUser) {
                DropdownMenuItem(
                    text = { Text(tr("Повторить")) },
                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                    enabled = canRepeat,
                    onClick = {
                        expanded = false
                        onRepeat()
                    }
                )
                DropdownMenuItem(
                    text = { Text(tr("Изменить")) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onEdit()
                    }
                )
            }
        }
    }
}

private fun transcript(entries: List<ChatEntry>): String = buildString {
    entries.forEach { entry ->
        when (entry) {
            is ChatEntry.User -> {
                append(tr("Вы:\n")).append(entry.text)
                entry.attachments.forEach { append("\n📎 ").append(it.name) }
                append("\n\n")
            }
            is ChatEntry.Assistant -> append(tr("Ассистент:\n")).append(entry.text).append("\n\n")
            is ChatEntry.File -> append(tr("Файл: ")).append(entry.name).append("\n\n")
            is ChatEntry.Tool -> {
                append(tr("Инструмент ")).append(entry.name).append(":\n")
                append(entry.result ?: tr("(выполняется)")).append("\n\n")
            }

            is ChatEntry.Error -> append(tr("Ошибка: ")).append(entry.message).append("\n\n")
        }
    }
}

@Composable
private fun FileBubble(entry: ChatEntry.File) {
    val context = LocalContext.current
    val file = File(entry.path)
    val exists = file.isFile
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
        ?: "application/octet-stream"
    fun launch(action: String) {
        if (!file.isFile) return
        runCatching {
            val uri = FileProvider.getUriForFile(context,
                "${context.packageName}.fileprovider", file)
            val intent = Intent(action).setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (action == Intent.ACTION_SEND) {
                intent.setDataAndType(null, mime).putExtra(Intent.EXTRA_STREAM, uri)
            }
            context.startActivity(if (action == Intent.ACTION_SEND)
                Intent.createChooser(intent, trFileShareTitle(context)) else intent)
        }.onFailure {
            Toast.makeText(context, it.message ?: tr("Не удалось открыть файл"), Toast.LENGTH_SHORT).show()
        }
    }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.InsertDriveFile, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(entry.name, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(if (exists) tr("Готов к открытию", "Ready to open")
                    else tr("Файл недоступен", "File unavailable"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { launch(Intent.ACTION_VIEW) }, enabled = exists) {
                Icon(Icons.Default.OpenInNew, contentDescription = tr("Открыть", "Open"))
            }
            IconButton(onClick = { launch(Intent.ACTION_SEND) }, enabled = exists) {
                Icon(Icons.Default.Share, contentDescription = tr("Поделиться", "Share"))
            }
        }
    }
}

private fun trFileShareTitle(context: android.content.Context): String =
    if (context.resources.configuration.locales[0]?.language == "en") "Share file" else tr("Поделиться файлом")

@Composable
private fun ToolBubble(entry: ChatEntry.Tool, isRunning: Boolean) {
    var expanded by remember(entry.name, entry.args) { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    entry.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.result == null && isRunning) {
                    CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        if (entry.result == null || entry.result == "Прервано")
                            tr("Прервано", "Interrupted") else tr("Готово"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) tr("Свернуть вызов") else tr("Показать вызов"),
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded && entry.args.isNotBlank() && entry.args != "{}") {
                Spacer(Modifier.size(7.dp))
                Text(
                    entry.args,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (expanded) entry.result?.let { result ->
                Spacer(Modifier.size(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.size(8.dp))
                Text(
                    result,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun WorkingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    tr("Думаю…"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
