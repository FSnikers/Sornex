package dev.phoneagent.ui

import dev.phoneagent.BuildConfig

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.app.Activity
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.automirrored.filled.ContactSupport
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.phoneagent.MainViewModel
import dev.phoneagent.accessibility.ScreenAgentService
import dev.phoneagent.data.DEFAULT_SYSTEM_PROMPT
import dev.phoneagent.data.AppLanguage
import dev.phoneagent.data.AppLocale
import dev.phoneagent.overlay.OverlayController
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: MainViewModel, onOpenServers: () -> Unit,
    onOpenMcp: () -> Unit) {
    val context = LocalContext.current
    val saved = vm.settings
    val appLanguage = AppLocale.selected(context)
    var showLanguage by remember { mutableStateOf(false) }
    var showSkills by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var contactsExpanded by remember { mutableStateOf(false) }
    var safetyExpanded by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var prompt by remember(saved.systemPrompt) { mutableStateOf(saved.systemPrompt) }
    var maxStepsText by remember(saved.maxSteps) { mutableStateOf(saved.maxSteps.toString()) }
    var maxOutputTokens by remember(saved.maxOutputTokens) { mutableFloatStateOf(saved.maxOutputTokens.toFloat()) }
    var temperature by remember(saved.temperature) { mutableFloatStateOf(saved.temperature.toFloat()) }
    var historyLimit by remember(saved.historyLimit) { mutableFloatStateOf(saved.historyLimit.toFloat()) }
    var overlayEnabled by remember { mutableStateOf(OverlayController.isEnabled(context)) }
    var overlayError by remember { mutableStateOf<String?>(null) }
    var screenControlEnabled by remember {
        mutableStateOf(BuildConfig.DEBUG && ScreenAgentService.isEnabled(context))
    }
    val settingsScrollState = rememberScrollState()
    LaunchedEffect(contactsExpanded) {
        if (contactsExpanded) {
            withFrameNanos { }
            settingsScrollState.animateScrollTo(settingsScrollState.maxValue)
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val overlayPreferences = context.getSharedPreferences("overlay_state", Context.MODE_PRIVATE)
        val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "enabled") overlayEnabled = OverlayController.isEnabled(context)
        }
        overlayPreferences.registerOnSharedPreferenceChangeListener(preferenceListener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayEnabled = OverlayController.isEnabled(context)
                if (BuildConfig.DEBUG) screenControlEnabled = ScreenAgentService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            overlayPreferences.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        }
    }

    fun startOverlay() {
        if (!OverlayController.canDraw(context)) {
            overlayError = tr("Разрешите показ поверх других приложений")
            return
        }
        val started = OverlayController.start(context)
        overlayEnabled = started
        overlayError = if (started) null else tr("Не удалось запустить ассистента")
    }
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (OverlayController.canDraw(context)) startOverlay()
        else overlayError = tr("Разрешение на показ поверх приложений не выдано")
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { startOverlay() }
    fun enableOverlay() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else startOverlay()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(settingsScrollState)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionTitle(tr("Подключения", "Connections"))
        SettingsGroup {
            SettingsRow(Icons.Default.Dns, tr("Серверы", "Servers"),
                tr("Профили SSH и локальная оболочка", "SSH profiles and local shell") +
                    " · ${vm.servers.size}", onClick = onOpenServers, trailing = { Chevron() })
            SettingsDivider()
            SettingsRow(Icons.Default.Hub, "MCP",
                tr("Подключённые инструменты", "Connected tools") + " · ${vm.mcpServers.size}",
                onClick = onOpenMcp, trailing = { Chevron() })
        }

        SectionTitle(tr("Возможности", "Features"))
        SettingsGroup {
            SettingsRow(Icons.Default.SmartToy, tr("Плавающий ассистент"),
                tr("Чат поверх других приложений"), trailing = {
                    Switch(checked = overlayEnabled, onCheckedChange = { enabled ->
                        overlayError = null
                        if (enabled) {
                            if (!OverlayController.canDraw(context)) {
                                runCatching { overlayPermissionLauncher.launch(
                                    OverlayController.permissionIntent(context)
                                ) }.onFailure { overlayError = tr("Не удалось открыть настройки разрешения") }
                            } else enableOverlay()
                        } else {
                            OverlayController.stop(context)
                            overlayEnabled = false
                        }
                    })
                })
            if (overlayError != null || !OverlayController.canDraw(context)) {
                TextButton(onClick = { runCatching { overlayPermissionLauncher.launch(
                    OverlayController.permissionIntent(context)
                ) }.onFailure { overlayError = tr("Не удалось открыть настройки разрешения") } }) {
                    Text(tr("Разрешить показ поверх приложений"))
                }
                overlayError?.let { Text(it, Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall) }
            }
            if (BuildConfig.DEBUG) {
                SettingsDivider()
                SettingsRow(Icons.Default.Visibility, tr("Управление экраном"),
                    if (screenControlEnabled) tr("Включено · текст и нажатия") else tr("Требуется доступность"),
                    onClick = { showAccessibilityDisclosure = true }, trailing = { Chevron() })
            }
            SettingsDivider()
            SettingsRow(Icons.Default.AutoAwesome, tr("Навыки агента"),
                tr("Включено: ${saved.skills.count { it.enabled }} из ${saved.skills.size}"),
                onClick = { showSkills = true }, trailing = { Chevron() })
            SettingsDivider()
            SettingsRow(Icons.Default.Language, tr("Язык приложения", "App language"), when (appLanguage) {
                AppLanguage.SYSTEM -> tr("Как в системе", "System default")
                AppLanguage.RUSSIAN -> tr("Русский")
                AppLanguage.ENGLISH -> "English"
            }, onClick = { showLanguage = true }, trailing = { Chevron() })
        }

        SectionTitle(tr("Безопасность"))
        SettingsGroup {
            SettingsRow(Icons.Default.Lock, tr("Данные и доступ"),
                tr("Данные хранятся на устройстве; копирование отключено",
                    "Data stays on device; backup is disabled"))
            SettingsDivider()
            SettingsRow(Icons.Default.Lock, tr("Конфиденциальность", "Privacy policy"),
                tr("Хранение данных и передача провайдерам ИИ",
                    "Storage and transfer to AI providers"),
                onClick = { showPrivacy = true }, trailing = { Chevron() })
            SettingsDivider()
            SettingsRow(Icons.Default.Warning, tr("Проверяйте действия агента"),
                if (safetyExpanded) tr("Агент может выполнять команды и управлять экраном. Не используйте его для ввода паролей или платежей.")
                else tr("Команды и управление телефоном могут изменить данные"),
                onClick = { safetyExpanded = !safetyExpanded }, trailing = {
                    Icon(if (safetyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                })
        }

        SectionTitle(tr("Дополнительно"))
        Surface(onClick = { advancedExpanded = !advancedExpanded },
            shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Tune, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(tr("Промпт и лимиты"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Icon(if (advancedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (advancedExpanded) tr("Свернуть") else tr("Развернуть"))
            }
        }
        if (advancedExpanded) {
            SettingsGroup {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Поведение агента"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Системный промпт задаёт общие правила, навыки добавляются отдельно."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = prompt,
                        onValueChange = { prompt = it; notice = null },
                        label = { Text(tr("Системный промпт")) },
                        modifier = Modifier.fillMaxWidth(), minLines = 8, maxLines = 18)
                    TextButton(onClick = { prompt = DEFAULT_SYSTEM_PROMPT; notice = null },
                        modifier = Modifier.align(Alignment.End)) { Text(tr("Сбросить к стандартному")) }
                    OutlinedTextField(value = maxStepsText,
                        onValueChange = { maxStepsText = it.filter(Char::isDigit).take(4); notice = null },
                        label = { Text(tr("Максимум шагов (1–1000)")) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    val tokens = maxOutputTokens.roundToInt()
                    Text(if (tokens == 0) tr("Токенов в ответе: без лимита")
                        else tr("Токенов в ответе: $tokens"))
                    Slider(value = maxOutputTokens,
                        onValueChange = { maxOutputTokens = it; notice = null },
                        valueRange = 0f..8192f, steps = 31)
                    Text(tr("Температура: ${String.format(Locale.US, "%.1f", temperature)}"))
                    Slider(value = temperature,
                        onValueChange = { temperature = it; notice = null },
                        valueRange = 0f..1.5f, steps = 14)
                    Text(tr("Сообщений в контексте: ${historyLimit.roundToInt()}"))
                    Slider(value = historyLimit,
                        onValueChange = { historyLimit = it; notice = null },
                        valueRange = 10f..200f, steps = 18)
                    Button(onClick = {
                        val steps = maxStepsText.toIntOrNull()?.coerceIn(1, 1000) ?: 50
                        maxStepsText = steps.toString()
                        vm.saveBehaviorSettings(prompt, steps, maxOutputTokens.roundToInt(),
                            temperature.toDouble(), historyLimit.roundToInt())
                        notice = tr("Настройки сохранены")
                    }, modifier = Modifier.fillMaxWidth()) { Text(tr("Сохранить")) }
                    notice?.let { Text(it, color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Text(tr("Sornex · версия 2.6", "Sornex · version 2.6"), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
        SettingsGroup {
            SettingsRow(Icons.AutoMirrored.Filled.ContactSupport, tr("Контакты", "Contacts"),
                tr("Telegram и почта", "Telegram and email"),
                onClick = { contactsExpanded = !contactsExpanded }, trailing = {
                    Icon(if (contactsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                })
            if (contactsExpanded) {
                SettingsDivider()
                SettingsRow(Icons.AutoMirrored.Filled.Send, "Telegram", "@FSnickers",
                    onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://t.me/FSnickers"))) }
                    }, trailing = { Chevron() })
                SettingsDivider()
                SettingsRow(Icons.Default.Email, tr("Электронная почта", "Email"),
                    "vladislaugood@gmail.com",
                    onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO,
                            Uri.parse("mailto:vladislaugood@gmail.com"))) }
                    }, trailing = { Chevron() })
            }
        }
        Spacer(Modifier.size(16.dp))
    }

    if (showSkills) SkillsSheet(vm, onDismiss = { showSkills = false })
    if (BuildConfig.DEBUG && showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            title = { Text(tr("Доступ к экрану", "Screen access")) },
            text = {
                Text(tr(
                    "Sornex получает доступ к тексту и элементам открытых приложений через службу доступности, чтобы отвечать о видимом экране и выполнять ваши команды. При отправке запроса из плавающего окна или работе с экраном эти данные могут быть переданы выбранному вами провайдеру ИИ. Агент также может нажимать кнопки, прокручивать и вводить текст. Доступ необязателен: его можно выключить в настройках Android.",
                    "Sornex can access text and controls in open apps through Accessibility to answer questions about the visible screen and carry out your commands. When you send a request from the floating assistant or ask it to work with the screen, this data may be sent to your selected AI provider. The agent can also tap, scroll, and type. This access is optional and can be turned off in Android settings."
                ))
            },
            confirmButton = {
                Button(onClick = {
                    showAccessibilityDisclosure = false
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }) { Text(tr("Продолжить", "Continue")) }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityDisclosure = false }) {
                    Text(tr("Не сейчас", "Not now"))
                }
            }
        )
    }
    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text(tr("Политика конфиденциальности", "Privacy policy")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val privacyText = if (BuildConfig.DEBUG) {
                        tr(
                            "Sornex хранит чаты, заметки, созданные файлы и настройки во внутреннем хранилище устройства. Резервное копирование приложения отключено. Ключи API, пароли SSH и токены MCP сохраняются в защищённых настройках Android, если они доступны; иначе используются приватные настройки приложения без дополнительного шифрования.\n\nКогда вы отправляете сообщение, его текст и выбранные вами вложения передаются напрямую выбранному провайдеру ИИ. При работе с экраном или плавающим помощником в запрос может попасть текст видимого экрана. SSH-команды и MCP-запросы отправляются на настроенные вами серверы.\n\nПриложение не обращается к серверу Sornex. Текущая сборка не содержит рекламы, покупок и аналитики.\n\nДанные на устройстве остаются до удаления вами чата, заметки или профиля либо очистки данных приложения. Обработка данных внешними провайдерами и серверами определяется их политиками. Вы можете выключить доступность и плавающий помощник в настройках. По вопросам конфиденциальности: vladislaugood@gmail.com.",
                            "Sornex stores chats, notes, generated files, and settings in the device's private storage. App backup is disabled. API keys, SSH passwords, and MCP tokens are saved in Android secure preferences when available; otherwise, the app uses private preferences without additional encryption.\n\nWhen you send a message, its text and the attachments you select go directly to your chosen AI provider. Screen text may be included when you use screen tools or the floating assistant. SSH commands and MCP requests go to the servers you configure.\n\nThe app does not contact a Sornex server. The current build has no ads, purchases, or analytics.\n\nOn-device data remains until you delete a chat, note, or profile, or clear the app's data. External providers and servers handle data under their own policies. You can disable Accessibility and the floating assistant in settings. For privacy inquiries: vladislaugood@gmail.com."
                        )
                    } else {
                        tr(
                            "Sornex хранит чаты, заметки, созданные файлы и настройки во внутреннем хранилище устройства. Резервное копирование отключено. Ключи API, пароли SSH и токены MCP сохраняются в защищённых настройках Android, если они доступны; иначе используются приватные настройки приложения.\n\nСообщения и выбранные вложения передаются напрямую настроенному вами провайдеру ИИ. SSH-команды и MCP-запросы отправляются на настроенные вами серверы. Для передачи данных в этой сборке требуются защищённые подключения. Плавающий помощник открывает чат поверх других приложений, но не читает и не управляет их экраном.\n\nПриложение не обращается к серверу Sornex и не содержит рекламы, покупок и аналитики. Локальные данные можно удалить в приложении или очистив его данные. Внешние сервисы обрабатывают полученные данные по своим правилам. По вопросам конфиденциальности: vladislaugood@gmail.com.",
                            "Sornex stores chats, notes, generated files, and settings in private device storage. App backup is disabled. API keys, SSH passwords, and MCP tokens use Android secure preferences when available, otherwise private app preferences.\n\nMessages and selected attachments go directly to the AI provider you configure. SSH commands and MCP requests go to servers you configure. This build requires secure connections for data transfer. The floating assistant opens chat over other apps but does not read or control their screens.\n\nThe app does not contact a Sornex server and has no ads, purchases, or analytics. You can delete local data in the app or clear app data. External services handle received data under their own policies. Privacy contact: vladislaugood@gmail.com."
                        )
                    }
                    Text(privacyText, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacy = false }) { Text(tr("Закрыть", "Close")) }
            }
        )
    }
    if (showLanguage) {
        AlertDialog(
            onDismissRequest = { showLanguage = false },
            title = { Text(tr("Язык приложения", "App language")) },
            text = {
                Column {
                    Text(tr("Меняет язык интерфейса и ответов агента.",
                        "Changes the app interface and agent replies."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(
                        AppLanguage.SYSTEM to tr("Как в системе", "System default"),
                        AppLanguage.RUSSIAN to tr("Русский"),
                        AppLanguage.ENGLISH to "English"
                    ).forEach { (value, label) ->
                        Row(Modifier.fillMaxWidth().clickable {
                            AppLocale.set(context, value)
                            showLanguage = false
                            (context as? Activity)?.recreate()
                        }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = appLanguage == value,
                                onClick = {
                                    AppLocale.set(context, value)
                                    showLanguage = false
                                    (context as? Activity)?.recreate()
                                })
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguage = false }) {
                Text(tr("Закрыть", "Close")) } }
        )
    }
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column { content() }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 2.dp))
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Chevron() {
    Icon(Icons.Default.ChevronRight, contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val modifier = if (onClick != null) Modifier.fillMaxWidth().clickable(onClick = onClick)
    else Modifier.fillMaxWidth()
    Row(modifier.padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}
