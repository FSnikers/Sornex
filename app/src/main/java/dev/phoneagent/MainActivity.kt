package dev.phoneagent

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import dev.phoneagent.ui.NotesScreen
import dev.phoneagent.ui.PhoneAgentTheme
import dev.phoneagent.ui.ServersScreen
import dev.phoneagent.ui.SettingsScreen
import dev.phoneagent.ui.tr
import dev.phoneagent.data.AppLocale
import dev.phoneagent.overlay.OverlayController
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (OverlayController.isEnabled(this) && OverlayController.canDraw(this)) {
            runCatching { OverlayController.start(this) }
        }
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
    var chatSwipeTarget by remember { mutableStateOf<Int?>(null) }
    var settingsPage by rememberSaveable { mutableStateOf<String?>(null) }
    var showModelPicker by rememberSaveable { mutableStateOf(false) }
    val pagerState = rememberPagerState(initialPage = tab, pageCount = { 4 })
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val drawerSwipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val highlightedTab = chatSwipeTarget ?: if (pagerState.isScrollInProgress) pagerState.targetPage else tab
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

    LaunchedEffect(tab) {
        if (pagerState.currentPage != tab) pagerState.animateScrollToPage(tab)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collectLatest { tab = it }
    }

    BackHandler(drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(!drawerState.isOpen && settingsPage != null) { settingsPage = null }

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
        modifier = if (tab == 0 && drawerState.isClosed && !keyboardVisible) {
            Modifier.pointerInput(drawerSwipeThreshold) {
                var swipeDistance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { swipeDistance = 0f; chatSwipeTarget = null },
                    onHorizontalDrag = { change, dragAmount ->
                        swipeDistance += dragAmount
                        chatSwipeTarget = if (swipeDistance < -drawerSwipeThreshold) 1 else null
                        change.consume()
                    },
                    onDragCancel = { chatSwipeTarget = null },
                    onDragEnd = {
                        chatSwipeTarget = null
                        when {
                            swipeDistance > drawerSwipeThreshold ->
                                scope.launch { drawerState.open() }
                            swipeDistance < -drawerSwipeThreshold -> tab = 1
                        }
                    }
                )
            }
        } else Modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (settingsPage != null) {
                SimpleHeader(
                    title = when (settingsPage) {
                        "servers" -> tr("Серверы", "Servers")
                        "mcp" -> "MCP"
                        else -> tr("Настройки", "Settings")
                    },
                    onBack = { settingsPage = null }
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
                            selected = highlightedTab == 0,
                            onClick = { tab = 0; settingsPage = null },
                            icon = Icons.Outlined.ChatBubbleOutline,
                            selectedIcon = Icons.Filled.ChatBubble,
                            label = tr("Чат", "Chat")
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = highlightedTab == 1,
                            onClick = { tab = 1; settingsPage = null },
                            icon = Icons.Outlined.Description,
                            selectedIcon = Icons.Filled.Description,
                            label = tr("Заметки", "Notes")
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = highlightedTab == 2,
                            onClick = { tab = 2; settingsPage = null },
                            icon = Icons.Outlined.Inventory2,
                            selectedIcon = Icons.Filled.Inventory2,
                            label = tr("Модели", "Models")
                        )
                        AppNavItem(
                            modifier = Modifier.weight(1f),
                            selected = highlightedTab == 3,
                            onClick = { tab = 3; settingsPage = null },
                            icon = Icons.Outlined.Settings,
                            selectedIcon = Icons.Filled.Settings,
                            label = tr("Настройки", "Settings")
                        )
                    }
                }
            }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (tab == 3 && settingsPage != null) {
                when (settingsPage) {
                    "servers" -> ServersScreen(vm)
                    "mcp" -> McpScreen(vm)
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = tab != 0 && !keyboardVisible && drawerState.isClosed
                ) { page ->
                    when (page) {
                        0 -> Column(Modifier.fillMaxSize()) {
                            ChatTopBar(
                                vm = vm,
                                onOpenDrawer = { scope.launch { drawerState.open() } }
                            )
                            ChatScreen(
                                vm = vm,
                                onOpenModels = { tab = 2 },
                                onPickModel = { showModelPicker = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        1 -> NotesScreen(vm, onInsert = { note ->
                            vm.addNoteToChat(note)
                            tab = 0
                        })
                        2 -> ModelsScreen(vm, onPickModel = { showModelPicker = true })
                        else -> SettingsScreen(vm,
                            onOpenServers = { settingsPage = "servers" },
                            onOpenMcp = { settingsPage = "mcp" })
                    }
                }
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
                tab = 2
                settingsPage = null
            }
        )
    }
}

@Composable
private fun SimpleHeader(title: String, onBack: (() -> Unit)? = null) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            Row(Modifier.fillMaxWidth().statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Назад", "Back"))
                    }
                }
                Text(title, modifier = Modifier.padding(start = if (onBack == null) 8.dp else 0.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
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
            .padding(vertical = 4.dp),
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
