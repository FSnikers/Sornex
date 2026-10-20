package dev.phoneagent.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale
import dev.phoneagent.MainViewModel
import dev.phoneagent.accessibility.ScreenAgentService
import dev.phoneagent.data.DEFAULT_SYSTEM_PROMPT
import dev.phoneagent.overlay.OverlayController
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val saved = vm.settings
    val context = LocalContext.current

    var prompt by remember(saved.systemPrompt) { mutableStateOf(saved.systemPrompt) }
    var maxStepsText by remember(saved.maxSteps) { mutableStateOf(saved.maxSteps.toString()) }
    var maxOutputTokens by remember(saved.maxOutputTokens) {
        mutableFloatStateOf(saved.maxOutputTokens.toFloat())
    }
    var temperature by remember(saved.temperature) {
        mutableFloatStateOf(saved.temperature.toFloat())
    }
    var historyLimit by remember(saved.historyLimit) {
        mutableFloatStateOf(saved.historyLimit.toFloat())
    }
    var notice by remember { mutableStateOf<String?>(null) }
    var advancedExpanded by remember { mutableStateOf(false) }

    var overlayEnabled by remember { mutableStateOf(OverlayController.isEnabled(context)) }
    var overlayError by remember { mutableStateOf<String?>(null) }
    var screenControlEnabled by remember { mutableStateOf(ScreenAgentService.isEnabled(context)) }

    fun startOverlay() {
        if (!OverlayController.canDraw(context)) {
            overlayError = "Разрешите «Поверх других приложений»"
            return
        }
        val started = OverlayController.start(context)
        overlayEnabled = started
        overlayError = if (started) null else "Не удалось запустить ассистента"
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (OverlayController.canDraw(context)) {
            startOverlay()
        } else {
            overlayError = "Разрешение «Поверх других приложений» не выдано"
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        startOverlay()
    }

    fun enableOverlay() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startOverlay()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "ИИ может выполнять команды на серверах и телефоне, управлять экраном и отправлять файлы. Используйте отдельного пользователя с ограниченными правами и проверяйте опасные действия.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.SmartToy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Плавающий ассистент", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Команды поверх других приложений",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = overlayEnabled,
                        onCheckedChange = { enabled ->
                            overlayError = null
                            if (enabled) {
                                if (!OverlayController.canDraw(context)) {
                                    runCatching {
                                        overlayPermissionLauncher.launch(
                                            OverlayController.permissionIntent(context)
                                        )
                                    }.onFailure {
                                        overlayError = "Не удалось открыть настройки разрешения"
                                    }
                                } else {
                                    enableOverlay()
                                }
                            } else {
                                OverlayController.stop(context)
                                overlayEnabled = false
                            }
                        }
                    )
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    "Плавающая кнопка AI открывает компактный чат. Нужны разрешения «Поверх других приложений» и на уведомления. Команды выполняются с текущей моделью и сохранёнными профилями.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!OverlayController.canDraw(context)) {
                    TextButton(onClick = {
                        runCatching {
                            overlayPermissionLauncher.launch(
                                OverlayController.permissionIntent(context)
                            )
                        }.onFailure {
                            overlayError = "Не удалось открыть настройки разрешения"
                        }
                    }) {
                        Text("Выдать разрешение")
                    }
                }
                overlayError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Управление экраном", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "AccessibilityService · текст и нажатия",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (screenControlEnabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (screenControlEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            if (screenControlEnabled) "Включено" else "Выключено",
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    "Агент сможет читать текст на экране и выполнять нажатия, свайпы и ввод по вашей команде. Не включайте на экранах с паролями и банковскими данными.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }) {
                        Text("Настройки доступности")
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = {
                        screenControlEnabled = ScreenAgentService.isEnabled(context)
                    }) {
                        Text("Обновить статус")
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Данные и безопасность", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.size(4.dp))
                    Text(
                        "API-ключи, SSH-пароли и приватные ключи хранятся в EncryptedSharedPreferences. Резервное копирование отключено. Сгенерированные файлы лежат в приватной папке приложения.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { advancedExpanded = !advancedExpanded }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Дополнительно",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    if (advancedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (advancedExpanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (advancedExpanded) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Лимиты и ответы ИИ", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "По умолчанию агент делает до 50 шагов. Токены ограничивают длину ответа, контекст — сколько последних сообщений отправлять модели. Температура влияет на вариативность.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it; notice = null },
                        label = { Text("Системный промпт") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 8,
                        maxLines = 18
                    )
                    TextButton(
                        onClick = {
                            prompt = DEFAULT_SYSTEM_PROMPT
                            notice = null
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Сбросить к стандартному")
                    }

                    OutlinedTextField(
                        value = maxStepsText,
                        onValueChange = {
                            maxStepsText = it.filter { ch -> ch.isDigit() }.take(4)
                            notice = null
                        },
                        label = { Text("Максимум шагов (1–1000)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )

                    val tokens = maxOutputTokens.roundToInt()
                    Text(
                        if (tokens == 0) "Токенов в ответе: без лимита"
                        else "Токенов в ответе: $tokens",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = maxOutputTokens,
                        onValueChange = { maxOutputTokens = it; notice = null },
                        valueRange = 0f..8192f,
                        steps = 31
                    )

                    Text(
                        "Температура: ${String.format(Locale.US, "%.1f", temperature)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = temperature,
                        onValueChange = { temperature = it; notice = null },
                        valueRange = 0f..1.5f,
                        steps = 14
                    )

                    Text(
                        "Сообщений в контексте: ${historyLimit.roundToInt()}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = historyLimit,
                        onValueChange = { historyLimit = it; notice = null },
                        valueRange = 10f..200f,
                        steps = 18
                    )

                    Button(
                        onClick = {
                            val steps = maxStepsText.toIntOrNull()?.coerceIn(1, 1000) ?: 50
                            maxStepsText = steps.toString()
                            vm.saveBehaviorSettings(
                                systemPrompt = prompt,
                                maxSteps = steps,
                                maxOutputTokens = maxOutputTokens.roundToInt(),
                                temperature = temperature.toDouble(),
                                historyLimit = historyLimit.roundToInt()
                            )
                            notice = "Настройки сохранены"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Сохранить")
                    }
                    notice?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        Text(
            "AI Server Agent · версия 2.4",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
        )
    }
}
