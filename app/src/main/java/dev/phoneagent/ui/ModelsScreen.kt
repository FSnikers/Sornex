@file:OptIn(ExperimentalLayoutApi::class)

package dev.phoneagent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.phoneagent.MainViewModel
import dev.phoneagent.data.ModelInfo
import dev.phoneagent.data.PROVIDER_PRESETS
import dev.phoneagent.data.ProviderConfig
import dev.phoneagent.data.ProviderPreset
import dev.phoneagent.data.ProviderType
import dev.phoneagent.data.isFreeModelId
import dev.phoneagent.data.modelsUrlForBase
import dev.phoneagent.data.presetFor
import kotlinx.coroutines.launch

@Composable
fun ModelsScreen(vm: MainViewModel) {
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ProviderConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<ProviderConfig?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Провайдеры", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Ключи, модели и быстрый выбор",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = { editing = null; showEditor = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Добавить")
                }
            }
        }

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

        if (vm.settings.providers.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Пока нет провайдеров", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.size(5.dp))
                        Text(
                            "Введите API-ключ — приложение само загрузит список моделей. Поддерживаются OpenCode, OpenCode Go, OpenRouter, OpenAI, DeepSeek и свои OpenAI-совместимые серверы.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.size(14.dp))
                        FilledTonalButton(onClick = { editing = null; showEditor = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Подключить провайдера")
                        }
                    }
                }
            }
        }

        items(vm.settings.providers, key = { it.id }) { provider ->
            ProviderCard(
                provider = provider,
                isActive = vm.activeProvider?.id == provider.id,
                activeModelId = if (vm.activeProvider?.id == provider.id) vm.activeModel?.id else null,
                refreshing = vm.refreshingProviderId == provider.id,
                onSelectProvider = { vm.selectProviderDefault(provider.id) },
                onSelectModel = { model -> vm.selectModel(provider.id, model.id) },
                onRefresh = {
                    scope.launch {
                        vm.refreshProvider(provider.id).fold(
                            onSuccess = { message = "Модели «${provider.name}» обновлены: $it" },
                            onFailure = { message = "Ошибка: ${it.message}" }
                        )
                    }
                },
                onEdit = { editing = provider; showEditor = true },
                onDelete = { deleteTarget = provider }
            )
        }

    }

    if (showEditor) {
        ProviderEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onLoadModels = { draft -> vm.loadModels(draft) },
            onSave = {
                vm.upsertProvider(it)
                showEditor = false
                message = "Провайдер «${it.name}» сохранён, моделей: ${it.models.size}"
            }
        )
    }

    deleteTarget?.let { provider ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить провайдера?") },
            text = { Text("«${provider.name}» и сохранённый ключ будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteProvider(provider.id)
                    deleteTarget = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun ProviderCard(
    provider: ProviderConfig,
    isActive: Boolean,
    activeModelId: String?,
    refreshing: Boolean,
    onSelectProvider: () -> Unit,
    onSelectModel: (ModelInfo) -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProviderAvatar(provider.type)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            provider.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isActive) {
                            Spacer(Modifier.width(7.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    "активен",
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    Text(
                        "${provider.type.title} · " +
                            if (provider.apiKey.isBlank()) "без ключа" else "ключ сохранён",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Изменить",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Удалить",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.size(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${provider.models.size} моделей · ${provider.freeModelCount()} бесплатных",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                }
                TextButton(onClick = onRefresh, enabled = !refreshing) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Обновить")
                }
            }

            if (provider.models.isNotEmpty()) {
                Spacer(Modifier.size(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    provider.models.take(14).forEach { model ->
                        FilterChip(
                            selected = isActive && activeModelId == model.id,
                            onClick = { onSelectModel(model) },
                            label = {
                                Text(
                                    shortModelName(model.id, 20) + if (model.free) " · free" else "",
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
                if (provider.models.size > 14) {
                    Text(
                        "Ещё ${provider.models.size - 14} моделей — выберите в чате",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.size(6.dp))
            } else {
                Text(
                    "Нажмите «Обновить», чтобы загрузить список моделей.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.size(6.dp))
            }

            if (!isActive) {
                FilledTonalButton(
                    onClick = onSelectProvider,
                    enabled = provider.models.isNotEmpty()
                ) {
                    Text("Сделать активным")
                }
            }
        }
    }
}

@Composable
private fun ProviderEditorDialog(
    initial: ProviderConfig?,
    onDismiss: () -> Unit,
    onLoadModels: suspend (ProviderConfig) -> List<ModelInfo>,
    onSave: (ProviderConfig) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: ProviderType.OPENCODE) }
    var name by remember { mutableStateOf(initial?.name ?: ProviderType.OPENCODE.title) }
    var apiKey by remember { mutableStateOf(initial?.apiKey.orEmpty()) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: presetFor(ProviderType.OPENCODE).baseUrl) }
    var modelsUrl by remember { mutableStateOf(initial?.modelsUrl ?: presetFor(ProviderType.OPENCODE).modelsUrl) }
    var freeOnly by remember { mutableStateOf(initial?.freeOnly ?: false) }
    var manualModel by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fetched by remember { mutableStateOf<List<ModelInfo>?>(null) }

    val preset = presetFor(type)
    val editing = initial != null
    val scope = rememberCoroutineScope()

    fun buildDraft(): ProviderConfig? {
        if (preset.requiresKey && apiKey.isBlank()) {
            error = "Введите API-ключ"
            return null
        }
        val cleanBase = baseUrl.trim()
        if (cleanBase.isBlank()) {
            error = "Укажите Base URL"
            return null
        }
        val cleanModelsUrl = when (type) {
            ProviderType.CUSTOM -> modelsUrl.trim().ifBlank { modelsUrlForBase(cleanBase) }
            else -> preset.modelsUrl
        }
        return ProviderConfig(
            id = initial?.id ?: "",
            type = type,
            name = name.trim().ifBlank { type.title },
            apiKey = apiKey.trim(),
            baseUrl = cleanBase,
            modelsUrl = cleanModelsUrl,
            freeOnly = freeOnly,
            models = initial?.models.orEmpty()
        )
    }

    fun loadModels() {
        val draft = buildDraft() ?: return
        error = null
        loading = true
        scope.launch {
            runCatching { onLoadModels(draft) }
                .onSuccess { fetched = it }
                .onFailure { error = it.message ?: "Не удалось загрузить модели" }
            loading = false
        }
    }

    fun save() {
        val draft = buildDraft() ?: return
        val baseModels = fetched ?: initial?.models.orEmpty()
        if (baseModels.isEmpty() && manualModel.isBlank()) {
            error = null
            loading = true
            scope.launch {
                runCatching { onLoadModels(draft) }
                    .onSuccess { loaded ->
                        val models = if (freeOnly) loaded.filter { it.free } else loaded
                        if (models.isEmpty()) {
                            error = "Бесплатных моделей не найдено. Отключите фильтр и попробуйте снова."
                        } else {
                            onSave(draft.copy(models = models))
                        }
                    }
                    .onFailure { error = it.message ?: "Не удалось загрузить модели" }
                loading = false
            }
            return
        }
        val filtered = if (freeOnly) baseModels.filter { it.free } else baseModels
        val models = if (filtered.isNotEmpty()) {
            filtered
        } else {
            val id = manualModel.trim()
            listOf(ModelInfo(id = id, name = id, free = isFreeModelId(id)))
        }
        if (models.isEmpty()) {
            error = "Загрузите модели или укажите модель вручную"
            return
        }
        onSave(draft.copy(models = models))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (editing) "Провайдер" else "Новый провайдер")
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    "Выберите сервис",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PROVIDER_PRESETS.forEach { p ->
                        FilterChip(
                            selected = type == p.type,
                            enabled = !editing,
                            onClick = {
                                type = p.type
                                name = p.type.title
                                baseUrl = p.baseUrl
                                modelsUrl = p.modelsUrl
                                freeOnly = false
                                fetched = null
                                manualModel = ""
                                error = null
                            },
                            label = { Text(p.type.title) }
                        )
                    }
                }

                Text(
                    preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it; error = null },
                    label = { Text("API-ключ") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            when (type) {
                                ProviderType.OPENCODE, ProviderType.OPENCODE_GO -> "oc_sk_…"
                                ProviderType.OPENROUTER -> "sk-or-v1-…"
                                ProviderType.DEEPSEEK -> "sk-…"
                                else -> "API key"
                            }
                        )
                    },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Показать ключ"
                            )
                        }
                    }
                )

                if (type == ProviderType.CUSTOM) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it; error = null },
                        label = { Text("Base URL") },
                        placeholder = { Text("https://example.com/v1") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = modelsUrl,
                        onValueChange = { modelsUrl = it },
                        label = { Text("URL списка моделей (необязательно)") },
                        placeholder = { Text("https://example.com/v1/models") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = manualModel,
                        onValueChange = { manualModel = it },
                        label = { Text("Модель вручную (если /models недоступен)") },
                        placeholder = { Text("например, local-model") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                } else {
                    EndpointInfo(preset)
                }

                if (preset.supportsFreeFilter) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Только бесплатные модели", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "После изменения фильтра загрузите модели заново",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = freeOnly,
                            onCheckedChange = {
                                freeOnly = it
                                fetched = null
                                error = null
                            }
                        )
                    }
                    if (freeOnly && (type == ProviderType.OPENCODE || type == ProviderType.OPENCODE_GO)) {
                        Text(
                            "Free-модели OpenCode могут быть доступны только внутри клиента OpenCode. Если API вернёт 403, используйте модели Go/Console с балансом.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val visibleModels = fetched ?: initial?.models.orEmpty()
                if (visibleModels.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                if (fetched != null) {
                                    "Найдено ${visibleModels.size} моделей · ${visibleModels.count { it.free }} бесплатных"
                                } else {
                                    "Сейчас сохранено ${visibleModels.size} моделей"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.size(5.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                visibleModels.take(12).forEach { m ->
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            shortModelName(m.id, 22) + if (m.free) " · free" else "",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            style = MaterialTheme.typography.labelSmall
                                        )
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
                        Text("Загружаю модели…", style = MaterialTheme.typography.bodySmall)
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                OutlinedButton(
                    onClick = { loadModels() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Загрузить модели")
                }
            }
        },
        confirmButton = {
            Button(onClick = { save() }, enabled = !loading) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun EndpointInfo(preset: ProviderPreset) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(9.dp)) {
            Text(
                "Endpoint",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                preset.baseUrl + "/chat/completions",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Модели: ${preset.modelsUrl}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
