@file:OptIn(ExperimentalFoundationApi::class)

package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.ChatEntry
import dev.phoneagent.data.ChatSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ChatDrawer(
    vm: MainViewModel,
    onClose: () -> Unit,
    onOpenModelPicker: () -> Unit
) {
    var actionSession by remember { mutableStateOf<ChatSession?>(null) }
    var renameSession by remember { mutableStateOf<ChatSession?>(null) }
    var deleteSession by remember { mutableStateOf<ChatSession?>(null) }
    var archiveExpanded by remember { mutableStateOf(false) }

    val active = vm.sessions.filterNot { it.archived }
    val archived = vm.sessions.filter { it.archived }
    val groups = groupSessions(active)

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.widthIn(max = 310.dp)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            DrawerHeader(onClose)

            Button(
                onClick = {
                    vm.newChat()
                    onClose()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Новый чат"), fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.size(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                if (active.isEmpty()) {
                    item(key = "empty_active") {
                        Text(
                            tr("Пока нет активных чатов"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp)
                        )
                    }
                }

                groups.forEach { (label, sessions) ->
                    item(key = "group_$label") {
                        SectionLabel(label)
                    }
                    items(sessions, key = { it.id }) { session ->
                        ChatRow(
                            session = session,
                            selected = session.id == vm.currentSessionId,
                            onOpen = {
                                vm.openChat(session.id)
                                onClose()
                            },
                            onActions = { actionSession = session }
                        )
                    }
                }

                if (archived.isNotEmpty()) {
                    item(key = "archive_header") {
                        ArchiveHeader(
                            count = archived.size,
                            expanded = archiveExpanded,
                            onClick = { archiveExpanded = !archiveExpanded }
                        )
                    }
                    if (archiveExpanded) {
                        items(archived, key = { "archived_${it.id}" }) { session ->
                            ChatRow(
                                session = session,
                                selected = session.id == vm.currentSessionId,
                                onOpen = {
                                    vm.openChat(session.id)
                                    onClose()
                                },
                                onActions = { actionSession = session },
                                archived = true
                            )
                        }
                    }
                }
            }

            Text(
                tr("Долгое нажатие — переименовать, архивировать или удалить"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 8.dp)
            )
        }
    }

    actionSession?.let { session ->
        AlertDialog(
            onDismissRequest = { actionSession = null },
            title = {
                Text(
                    session.title.ifBlank { tr("Чат") },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DrawerAction(tr("Переименовать"), Icons.Default.Edit) {
                        actionSession = null
                        renameSession = session
                    }
                    DrawerAction(
                        if (session.archived) tr("Вернуть из архива") else tr("Архивировать"),
                        if (session.archived) Icons.Default.Unarchive else Icons.Default.Archive
                    ) {
                        actionSession = null
                        vm.toggleArchive(session.id)
                    }
                    DrawerAction(tr("Удалить"), Icons.Default.Delete, destructive = true) {
                        actionSession = null
                        deleteSession = session
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionSession = null }) { Text(tr("Закрыть")) }
            }
        )
    }

    renameSession?.let { session ->
        RenameChatDialog(
            initial = session.title,
            onDismiss = { renameSession = null },
            onRename = {
                vm.renameChat(session.id, it)
                renameSession = null
            }
        )
    }

    deleteSession?.let { session ->
        AlertDialog(
            onDismissRequest = { deleteSession = null },
            title = { Text(tr("Удалить чат?")) },
            text = { Text(tr(
                "«${session.title.ifBlank { "Чат" }}» будет удалён без возможности восстановления.",
                "${session.title.ifBlank { "Chat" }} will be deleted permanently."
            )) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteChat(session.id)
                    deleteSession = null
                }) { Text(tr("Удалить")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteSession = null }) { Text(tr("Отмена")) }
            }
        )
    }
}

@Composable
private fun DrawerHeader(onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 6.dp, top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.SmartToy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(23.dp)
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tr("История чатов", "Chat history"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                tr("Выберите диалог", "Choose a conversation"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onClose) {
            Icon(
                Icons.Default.Close,
                contentDescription = tr("Закрыть меню"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionLabel(label: String) {
    Text(
        label.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 5.dp)
    )
}

@Composable
private fun ChatRow(
    session: ChatSession,
    selected: Boolean,
    onOpen: () -> Unit,
    onActions: () -> Unit,
    archived: Boolean = false
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .alpha(if (archived) 0.72f else 1f)
            .combinedClickable(onClick = onOpen, onLongClick = onActions)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (selected) Icons.Default.ChatBubble else Icons.Default.ChatBubbleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr(session.title.ifBlank { tr("Чат") }),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        relativeTime(session.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    previewOf(session),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onActions) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = tr("Действия с чатом"),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ArchiveHeader(count: Int, expanded: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Archive,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            tr("Архив"),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Text(
                "$count",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (expanded) tr("Свернуть архив") else tr("Развернуть архив"),
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CurrentModelCard(vm: MainViewModel, onClick: () -> Unit) {
    val provider = vm.activeProvider
    val model = vm.activeModel
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (provider != null) {
                ProviderAvatar(provider.type, 34.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Текущая модель"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    model?.let { shortModelName(it.id, 30) } ?: tr("Не выбрана"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    provider?.name ?: tr("Добавьте провайдера"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = tr("Сменить модель"),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DrawerAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (destructive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = if (destructive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RenameChatDialog(
    initial: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Название чата")) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(title) }, enabled = title.isNotBlank()) {
                Text(tr("Сохранить"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена")) }
        }
    )
}

private fun groupSessions(sessions: List<ChatSession>): List<Pair<String, List<ChatSession>>> {
    if (sessions.isEmpty()) return emptyList()
    val today = Calendar.getInstance()
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val buckets = linkedMapOf(
        tr("Сегодня") to mutableListOf<ChatSession>(),
        tr("Вчера") to mutableListOf<ChatSession>(),
        tr("Ранее") to mutableListOf<ChatSession>()
    )
    sessions.forEach { session ->
        val calendar = Calendar.getInstance().apply { timeInMillis = session.updatedAt }
        val label = when {
            isSameDay(calendar, today) -> tr("Сегодня")
            isSameDay(calendar, yesterday) -> tr("Вчера")
            else -> tr("Ранее")
        }
        buckets.getValue(label).add(session)
    }
    return buckets
        .filterValues { it.isNotEmpty() }
        .map { it.key to it.value }
}

private fun isSameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

private fun previewOf(session: ChatSession): String {
    val entry = session.entries.lastOrNull() ?: return tr("Пустой чат")
    val raw = when (entry) {
        is ChatEntry.User -> tr("Вы: ${entry.text.ifBlank { entry.attachments.firstOrNull()?.name ?: "" }}")
        is ChatEntry.Assistant -> entry.text
        is ChatEntry.File -> tr("Файл: ${entry.name}")
        is ChatEntry.Tool -> tr("Инструмент: ${entry.name}")
        is ChatEntry.Error -> entry.message
    }
    val clean = raw
        .replace(Regex("[`*_#>~\\[\\]()]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
    return if (clean.length <= 62) clean else clean.take(61) + "…"
}

private fun relativeTime(timestamp: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = timestamp }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "dd.MM"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
}
