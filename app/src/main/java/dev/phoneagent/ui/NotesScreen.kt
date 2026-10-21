package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.SavedNote

@Composable
fun NotesScreen(vm: MainViewModel, onInsert: (SavedNote) -> Unit) {
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<SavedNote?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SavedNote?>(null) }
    val visible = remember(vm.notes, search) {
        vm.notes.filter { note ->
            search.isBlank() || note.title.contains(search, ignoreCase = true) ||
                note.body.contains(search, ignoreCase = true)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("Ваши заметки", "Your notes"), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f))
            TextButton(onClick = { editing = null; editorOpen = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("Добавить", "Add"))
            }
        }

        if (vm.notes.isNotEmpty()) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text(tr("Поиск по заметкам", "Search notes")) },
                shape = RoundedCornerShape(14.dp)
            )
        }

        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.Description, contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (search.isBlank()) tr("Пока нет заметок", "No notes yet")
                        else tr("Ничего не найдено", "No matching notes"),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (search.isBlank()) {
                        Text(
                            tr("Запишите команду, идею или контекст для агента.",
                                "Keep a command, idea, or context for the agent."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp)
            ) {
                items(visible, key = { it.id }) { note ->
                    Card(
                        onClick = { editing = note; editorOpen = true },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
                            Text(
                                note.title.ifBlank { tr("Без названия", "Untitled") },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (note.body.isNotBlank()) {
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    note.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { deleteTarget = note }) {
                                    Icon(Icons.Outlined.DeleteOutline,
                                        contentDescription = tr("Удалить заметку", "Delete note"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { onInsert(note) }) {
                                    Text(tr("Вставить в чат", "Insert into chat"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        NoteEditorDialog(
            note = editing,
            onDismiss = { editorOpen = false },
            onSave = { title, body, insert ->
                val saved = vm.saveNote((editing ?: SavedNote(title = "", body = ""))
                    .copy(title = title, body = body))
                editorOpen = false
                if (insert) onInsert(saved)
            }
        )
    }

    deleteTarget?.let { note ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr("Удалить заметку?", "Delete note?")) },
            text = { Text(note.title.ifBlank { tr("Без названия", "Untitled") }) },
            confirmButton = {
                TextButton(onClick = { vm.deleteNote(note.id); deleteTarget = null }) {
                    Text(tr("Удалить", "Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(tr("Отмена", "Cancel")) }
            }
        )
    }
}

@Composable
private fun NoteEditorDialog(
    note: SavedNote?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var title by remember(note?.id) { mutableStateOf(note?.title.orEmpty()) }
    var body by remember(note?.id) { mutableStateOf(note?.body.orEmpty()) }
    val canSave = title.isNotBlank() || body.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (note == null) tr("Новая заметка", "New note")
                else tr("Редактировать заметку", "Edit note"))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text(tr("Название", "Title")) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(20_000) },
                    label = { Text(tr("Текст заметки", "Note text")) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 10
                )
                Text(
                    tr("В чате текст можно дополнить перед отправкой.",
                        "You can edit the text in chat before sending."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onSave(title, body, false) }, enabled = canSave) {
                    Text(tr("Сохранить", "Save"))
                }
                Button(onClick = { onSave(title, body, true) }, enabled = canSave) {
                    Text(tr("В чат", "To chat"))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Отмена", "Cancel")) }
        }
    )
}
