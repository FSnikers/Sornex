package dev.phoneagent

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.phoneagent.ui.ChatDrawer
import dev.phoneagent.ui.ChatScreen
import dev.phoneagent.ui.ChatTopBar
import dev.phoneagent.ui.McpScreen
import dev.phoneagent.ui.ModelPickerSheet
import dev.phoneagent.ui.ModelsScreen
import dev.phoneagent.ui.PhoneAgentTheme
import dev.phoneagent.ui.ServersScreen
import dev.phoneagent.ui.SettingsScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        )
        setContent {
            PhoneAgentTheme {
                MainScreen()
            }
        }
    }
}

@Composable
private fun MainScreen(vm: MainViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showModelPicker by rememberSaveable { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.reloadSessionsFromDisk()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ChatDrawer(
                vm = vm,
                onClose = { scope.launch { drawerState.close() } },
                onOpenModelPicker = {
                    scope.launch { drawerState.close() }
                    showModelPicker = true
                }
            )
        }
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            when (tab) {
                0 -> ChatTopBar(
                    vm = vm,
                    onPickModel = { showModelPicker = true },
                    onClear = vm::clearChat,
                    onOpenDrawer = { scope.launch { drawerState.open() } }
                )

                else -> SimpleHeader(
                    when (tab) {
                        3 -> "MCP-серверы"
                        1 -> "Модели"
                        2 -> "Серверы"
                        else -> "Настройки"
                    }
                )
            }
        },
        bottomBar = {
            if (!keyboardVisible) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(vertical = 4.dp)
                    ) {
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            icon = Icons.Outlined.ChatBubbleOutline,
                            selectedIcon = Icons.Filled.ChatBubble,
                            label = "Чат"
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            icon = Icons.Outlined.AutoAwesome,
                            selectedIcon = Icons.Filled.AutoAwesome,
                            label = "Модели"
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            icon = Icons.Outlined.Dns,
                            selectedIcon = Icons.Filled.Dns,
                            label = "Серверы"
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = tab == 3,
                            onClick = { tab = 3 },
                            icon = Icons.Outlined.Extension,
                            selectedIcon = Icons.Filled.Extension,
                            label = "MCP"
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = tab == 4,
                            onClick = { tab = 4 },
                            icon = Icons.Outlined.Settings,
                            selectedIcon = Icons.Filled.Settings,
                            label = "Настройки"
                        )
                    }
                }
            }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> ChatScreen(
                    vm = vm,
                    onOpenModels = { tab = 1 },
                    onPickModel = { showModelPicker = true }
                )

                1 -> ModelsScreen(vm)
                2 -> ServersScreen(vm)
                3 -> McpScreen(vm)
                else -> SettingsScreen(vm)
            }
        }
    }
    }

    if (showModelPicker) {
        ModelPickerSheet(
            vm = vm,
            onDismiss = { showModelPicker = false },
            onOpenModels = {
                showModelPicker = false
                tab = 1
            }
        )
    }
}

@Composable
private fun SimpleHeader(title: String) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Text(
            title,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AppNavItem(
    modifier: Modifier,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    selectedIcon: ImageVector,
    label: String
) {
    val color = if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .then(
                    if (selected) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    else Modifier
                )
                .padding(horizontal = 14.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = if (selected) selectedIcon else icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.size(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}
