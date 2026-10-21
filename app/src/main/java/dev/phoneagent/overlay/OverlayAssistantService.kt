package dev.phoneagent.overlay

import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.phoneagent.MainActivity
import dev.phoneagent.R
import dev.phoneagent.accessibility.ScreenAgentService
import dev.phoneagent.agent.AgentEngine
import dev.phoneagent.agent.AgentEvent
import dev.phoneagent.data.ApiMessage
import dev.phoneagent.data.ChatEntry
import dev.phoneagent.data.AppLocale
import dev.phoneagent.ui.tr
import dev.phoneagent.data.ChatSession
import dev.phoneagent.data.ChatStore
import dev.phoneagent.data.DEFAULT_CHAT_TITLE
import dev.phoneagent.data.ProviderType
import dev.phoneagent.data.SettingsStore
import dev.phoneagent.ui.shortModelName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

class OverlayAssistantService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var chatStore: ChatStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var root: LinearLayout? = null
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var input: EditText? = null
    private var output: TextView? = null
    private var status: TextView? = null
    private var quickRow: LinearLayout? = null
    private var sendButton: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    private val history = mutableListOf<ApiMessage>()
    private var entries = mutableListOf<ChatEntry>()
    private var currentSession: ChatSession? = null
    private var sessionId = UUID.randomUUID().toString()
    private var job: Job? = null
    private var runId = 0L
    private var expanded = false
    private var running = false
    private var controlsVisible = true
    private var panelWidthDp = 340

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Locale.setDefault(Locale.forLanguageTag(AppLocale.languageTag(this)))
        chatStore = ChatStore(this)
        createChannel()
        if (!Settings.canDrawOverlays(this)) {
            OverlayController.setEnabled(this, false)
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        OverlayController.setEnabled(this, false)
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayAssistantService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_agent)
            .setContentTitle(tr("Ассистент активен"))
            .setContentText(tr("Нажмите на плавающую кнопку, чтобы дать команду"))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, tr("Остановить"), stopIntent)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                tr("Плавающий ассистент"),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun showOverlay() {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val surface = if (night) Color.parseColor("#1C212B") else Color.WHITE
        val onSurface = if (night) Color.parseColor("#F2F4F7") else Color.parseColor("#111827")
        val onSurfaceVariant = if (night) Color.parseColor("#98A2B3") else Color.parseColor("#667085")
        val primary = if (night) Color.parseColor("#7C93FF") else Color.parseColor("#4D6BFE")
        val fieldBackground = if (night) Color.parseColor("#252C38") else Color.parseColor("#F3F5F8")
        val outline = if (night) Color.parseColor("#2A3140") else Color.parseColor("#E4E7EC")

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(surface, dp(22)).apply {
                setStroke(dp(1), outline)
            }
            elevation = dp(16).toFloat()
            visibility = View.GONE
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(primary, dp(16))
        }
        val avatar = TextView(this).apply {
            text = "AI"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(primary)
            typeface = Typeface.DEFAULT_BOLD
            background = oval(Color.WHITE)
        }
        header.addView(avatar, LinearLayout.LayoutParams(dp(32), dp(32)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), 0, 0, 0)
        }
        titles.addView(TextView(this).apply {
            text = tr("AI Ассистент")
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        titles.addView(TextView(this).apply {
            text = tr("Экран, MCP и телефон")
            textSize = 10f
            setTextColor(Color.argb(210, 255, 255, 255))
        })
        header.addView(
            titles,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val menu = TextView(this).apply {
            setText("⋯")
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { showOverlayMenu() }
        }
        header.addView(menu)
        val collapse = TextView(this).apply {
            setText("—")
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(6), 0, dp(6), 0)
            setOnClickListener { collapsePanel() }
        }
        header.addView(collapse)
        panelView.addView(header)

        status = TextView(this).apply {
            text = tr("Готов")
            textSize = 10f
            setTextColor(onSurfaceVariant)
            setPadding(dp(4), dp(7), dp(4), dp(2))
        }
        panelView.addView(status)

        val scroll = ScrollView(this)
        val outputView = TextView(this).apply {
            text = tr("Готов помочь. Напишите команду.")
            textSize = 13f
            setTextColor(onSurface)
            setTextIsSelectable(true)
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        scroll.addView(outputView)
        panelView.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(180)
            )
        )

        val quickRowView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        quickRowView.addView(quickChip(tr("Что на экране?"), fieldBackground, onSurface) {
            submit(tr("Кратко опиши, что сейчас на экране, и предложи следующее действие."))
        })
        quickRowView.addView(quickChip(tr("Назад"), fieldBackground, onSurface) {
            quickScreenAction("back")
        })
        quickRowView.addView(quickChip(tr("Домой"), fieldBackground, onSurface) {
            quickScreenAction("home")
        })
        panelView.addView(
            quickRowView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        )

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        val inputView = EditText(this).apply {
            hint = tr("Команда…")
            setHintTextColor(onSurfaceVariant)
            setTextColor(onSurface)
            textSize = 14f
            maxLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = rounded(fieldBackground, dp(14))
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        inputRow.addView(
            inputView,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val sendView = TextView(this).apply {
            text = "→"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = oval(primary)
            contentDescription = tr("Отправить")
            isClickable = true
            setOnClickListener { if (running) cancelAgent() else submit() }
        }
        inputRow.addView(
            sendView,
            LinearLayout.LayoutParams(dp(44), dp(44)).apply { leftMargin = dp(8) }
        )
        panelView.addView(
            inputRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        )

        val bubbleView = TextView(this).apply {
            text = "AI"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            background = oval(primary)
            elevation = dp(12).toFloat()
            contentDescription = tr("Открыть ассистента")
            isClickable = true
        }
        bubbleView.setOnClickListener { expandPanel() }
        bubbleView.setOnTouchListener(DragListener())
        container.addView(panelView)
        container.addView(bubbleView, LinearLayout.LayoutParams(dp(58), dp(58)))

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(16)
            y = dp(120)
        }

        root = container
        panel = panelView
        bubble = bubbleView
        input = inputView
        output = outputView
        quickRow = quickRowView
        sendButton = sendView
        params = layoutParams
        windowManager.addView(container, layoutParams)
    }

    private fun quickChip(label: String, background: Int, textColor: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            setText(label)
            textSize = 11f
            setTextColor(textColor)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6))
            this.background = rounded(background, dp(14))
            isClickable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(6) }
        }

    private fun expandPanel() {
        if (expanded) return
        expanded = true
        bubble?.visibility = View.GONE
        panel?.visibility = View.VISIBLE
        applyPanelWidth()
        input?.requestFocus()
        input?.postDelayed({
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }, 150)
    }

    private fun collapsePanel() {
        if (!expanded) return
        expanded = false
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        input?.clearFocus()
        imm.hideSoftInputFromWindow(root?.windowToken, 0)
        panel?.visibility = View.GONE
        bubble?.visibility = View.VISIBLE
        params?.let {
            it.width = WindowManager.LayoutParams.WRAP_CONTENT
            it.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            it.softInputMode = 0
            windowManager.updateViewLayout(root, it)
        }
    }

    private fun applyPanelWidth() {
        val width = min(dp(panelWidthDp), resources.displayMetrics.widthPixels - dp(24))
        params?.let {
            it.width = width
            it.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            it.softInputMode =
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            if (root != null) windowManager.updateViewLayout(root, it)
        }
    }

    private fun showOverlayMenu() {
        val settings = SettingsStore(this).loadSettings()
        val model = settings.activeModel()
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions.add(tr("Модель: ${model?.let { shortModelName(it.id, 24) } ?: tr("не выбрана")}",
            "Model: ${model?.let { shortModelName(it.id, 24) } ?: tr("не выбрана")}") to { showModelDialog() })
        actions.add(tr("Чаты") to { showChatsDialog() })
        actions.add(tr("Новый диалог") to { newDialog() })
        actions.add(tr("Размер окна: ${panelWidthDp}dp", "Window size: ${panelWidthDp}dp")
            to { cycleWindowSize() })
        actions.add(
            (if (controlsVisible) tr("Скрыть управление") else tr("Показать управление")) to { toggleControls() }
        )
        if (running) {
            actions.add(tr("Остановить команду") to { cancelAgent() })
        }
        actions.add(tr("Закрыть ассистента") to { stopSelf() })
        showActionDialog(tr("Ассистент"), actions)
    }

    private fun showActionDialog(title: String, actions: List<Pair<String, () -> Unit>>) {
        if (actions.isEmpty()) return
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
                actions[which].second()
            }
            .setNegativeButton(tr("Отмена"), null)
            .create()
        dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        dialog.show()
    }

    private fun showModelDialog() {
        val store = SettingsStore(this)
        val settings = store.loadSettings()
        val choices = settings.providers.flatMap { provider ->
            provider.models.map { model ->
                "${provider.name} · ${model.id}" to (provider.id to model.id)
            }
        }
        if (choices.isEmpty()) {
            showActionDialog(tr("Модель"), listOf(tr("Нет моделей. Добавьте провайдера в приложении.") to {}))
            return
        }
        val actions = choices.take(120).map { (label, ids) ->
            label to {
                val updated = settings.copy(
                    selectedProviderId = ids.first,
                    selectedModelId = ids.second
                ).normalized()
                store.saveSettings(updated)
                setStatus(tr("Модель: ${updated.activeModel()?.id ?: ids.second}",
                    "Model: ${updated.activeModel()?.id ?: ids.second}"))
                append(tr("\n\nМодель: ${updated.activeModel()?.id ?: ids.second}",
                    "\n\nModel: ${updated.activeModel()?.id ?: ids.second}"))
            }
        }
        showActionDialog(tr("Модель"), actions)
    }

    private fun showChatsDialog() {
        val sessions = runCatching { chatStore.loadAll() }.getOrElse { emptyList() }
        if (sessions.isEmpty()) {
            showActionDialog(tr("Чаты"), listOf(tr("Пока нет сохранённых чатов.") to {}))
            return
        }
        val actions = sessions.take(80).map { session ->
            "${session.title}${if (session.archived) tr(" · архив") else ""}" to { loadChatSession(session) }
        }
        showActionDialog(tr("Чаты"), actions)
    }

    private fun newDialog() {
        if (running) cancelAgent()
        currentSession = null
        entries = mutableListOf()
        history.clear()
        sessionId = UUID.randomUUID().toString()
        output?.text = tr("Новый диалог. Напишите команду.")
        setStatus(tr("Готов"))
    }

    private fun loadChatSession(session: ChatSession) {
        if (running) cancelAgent()
        currentSession = session
        entries = session.entries.toMutableList()
        history.clear()
        history.addAll(session.history)
        sessionId = UUID.randomUUID().toString()
        output?.text = sessionPreview(session)
        setStatus(tr("Чат: ${session.title}", "Chat: ${session.title}"))
    }

    private fun sessionPreview(session: ChatSession): String {
        if (session.entries.isEmpty()) {
            return tr("Чат «${session.title}» загружен. Напишите команду.",
                "Chat ${session.title} loaded. Enter a command.")
        }
        val builder = StringBuilder(tr("Чат: ${session.title}\n", "Chat: ${session.title}\n"))
        session.entries.takeLast(6).forEach { entry ->
            builder.append("\n")
            when (entry) {
                is ChatEntry.User -> builder.append(tr("Вы: ")).append(entry.text)
                is ChatEntry.Assistant -> builder.append(entry.text)
                is ChatEntry.File -> builder.append(tr("Файл: ")).append(entry.name)
                is ChatEntry.Tool -> builder
                    .append("[")
                    .append(entry.name)
                    .append("] ")
                    .append(entry.result ?: tr("выполняется"))

                is ChatEntry.Error -> builder.append(tr("Ошибка: ")).append(entry.message)
            }
            if (builder.length > 3500) return builder.take(3500).toString()
        }
        return builder.toString()
    }

    private fun cycleWindowSize() {
        val sizes = listOf(300, 340, 420)
        val index = sizes.indexOf(panelWidthDp).coerceAtLeast(0)
        panelWidthDp = sizes[(index + 1) % sizes.size]
        if (expanded) applyPanelWidth()
        setStatus(tr("Ширина окна: ${panelWidthDp}dp", "Window width: ${panelWidthDp}dp"))
    }

    private fun toggleControls() {
        controlsVisible = !controlsVisible
        val visibility = if (controlsVisible) View.VISIBLE else View.GONE
        quickRow?.visibility = visibility
        status?.visibility = visibility
    }

    private fun ensureSession(text: String) {
        if (currentSession != null) return
        val now = System.currentTimeMillis()
        currentSession = ChatSession(
            id = UUID.randomUUID().toString(),
            title = makeTitle(text),
            createdAt = now,
            updatedAt = now
        )
        entries = mutableListOf()
        history.clear()
        sessionId = UUID.randomUUID().toString()
    }

    private fun persistSession() {
        val base = currentSession ?: return
        val updated = base.copy(
            updatedAt = System.currentTimeMillis(),
            entries = entries.toList(),
            history = history.toList()
        )
        currentSession = updated
        runCatching { chatStore.save(updated) }
    }

    private fun makeTitle(text: String): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return DEFAULT_CHAT_TITLE
        return if (clean.length <= 44) clean else clean.take(43) + "…"
    }

    private fun quickScreenAction(action: String) {
        val service = ScreenAgentService.instance
        if (service == null) {
            append(tr("\n\nУправление экраном выключено. Включите «AI Agent: управление экраном» в настройках доступности.",
                "\n\nScreen control is off. Enable AI Agent in Accessibility settings."))
            return
        }
        append("\n\n${service.globalAction(action)}")
    }

    private fun submit(forcedText: String? = null) {
        if (running) return
        val text = forcedText?.trim() ?: input?.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        if (forcedText == null) input?.setText("")

        ensureSession(text)
        entries.add(ChatEntry.User(text))
        persistSession()
        append(tr("\n\nВы: $text", "\n\nYou: $text"))
        setStatus(tr("Думаю…"))

        val store = SettingsStore(applicationContext)
        val settings = store.loadSettings()
        val provider = settings.activeProvider()
        val model = settings.activeModel()
        if (provider == null || model == null) {
            append(tr("\nНет активной модели. Настройте провайдера в приложении.",
                "\nNo active model. Set up a provider in the app."))
            setStatus(tr("Модель не выбрана"))
            return
        }
        if (provider.type != ProviderType.CUSTOM && provider.apiKey.isBlank()) {
            append(tr("\nУкажите API-ключ в приложении.", "\nEnter an API key in the app."))
            setStatus(tr("Нет API-ключа"))
            return
        }

        val screenContext = ScreenAgentService.instance
            ?.let { service -> runCatching { service.dumpScreen() }.getOrNull() }
            ?.take(7000)

        running = true
        setSending(true)
        val token = ++runId
        job = scope.launch {
            try {
                AgentEngine(applicationContext, store).send(
                    userText = text,
                    history = history,
                    settings = settings,
                    provider = provider,
                    model = model,
                    sessionId = sessionId,
                    extraContext = screenContext
                ) events@{ event ->
                    if (token != runId) return@events
                    when (event) {
                        is AgentEvent.AssistantText -> {
                            entries.add(ChatEntry.Assistant(event.text))
                            append("\n\n${event.text}")
                        }

                        is AgentEvent.ToolStarted -> {
                            entries.add(ChatEntry.Tool(event.name, event.args))
                            append("\n\n· ${event.name}…")
                        }

                        is AgentEvent.ToolFinished -> {
                            val index = entries.indexOfLast {
                                it is ChatEntry.Tool && it.name == event.name && it.result == null
                            }
                            if (index >= 0) {
                                val current = entries[index] as ChatEntry.Tool
                                entries[index] = current.copy(result = event.result)
                            }
                            val short = if (event.result.length > 900) {
                                event.result.take(900) + "…"
                            } else {
                                event.result
                            }
                            append("\n  " + short.replace("\n", "\n  "))
                        }
                    }
                    persistSession()
                }
                if (token == runId) setStatus(tr("Готов"))
            } catch (e: CancellationException) {
                if (token == runId) {
                    finishPendingTools()
                    persistSession()
                    setStatus(tr("Готов"))
                }
            } catch (t: Throwable) {
                if (token == runId) {
                    entries.add(ChatEntry.Error(t.message ?: t.javaClass.simpleName))
                    persistSession()
                    append(tr("\n\nОшибка: ${t.message ?: t.javaClass.simpleName}",
                        "\n\nError: ${t.message ?: t.javaClass.simpleName}"))
                    setStatus(tr("Ошибка"))
                }
            } finally {
                if (token == runId) {
                    running = false
                    job = null
                    setSending(false)
                    persistSession()
                }
            }
        }
    }

    private fun cancelAgent() {
        if (!running) return
        runId++
        finishPendingTools()
        persistSession()
        running = false
        setSending(false)
        setStatus(tr("Готов"))
        job?.cancel()
        job = null
    }

    private fun finishPendingTools() {
        entries.indices.forEach { index ->
            val entry = entries[index]
            if (entry is ChatEntry.Tool && entry.result == null) {
                entries[index] = entry.copy(result = tr("Прервано"))
            }
        }
    }

    private fun append(text: String) {
        val view = output ?: return
        view.append(text)
        if (view.length() > 40_000) {
            view.text = view.text.takeLast(30_000)
        }
        (view.parent as? ScrollView)?.post {
            (view.parent as? ScrollView)?.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun setStatus(text: String) {
        status?.text = text
    }

    private fun setSending(sending: Boolean) {
        sendButton?.text = if (sending) "■" else "→"
        sendButton?.isEnabled = true
        sendButton?.isClickable = true
        sendButton?.alpha = 1f
        sendButton?.contentDescription = if (sending) tr("Остановить") else tr("Отправить")
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun oval(color: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private inner class DragListener : View.OnTouchListener {
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params?.x ?: 0
                    startY = params?.y ?: 0
                    moved = false
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) moved = true
                    if (moved) {
                        val metrics = resources.displayMetrics
                        params?.let {
                            it.x = (startX - dx.toInt())
                                .coerceIn(dp(8), metrics.widthPixels - dp(72))
                            it.y = (startY + dy.toInt())
                                .coerceIn(dp(40), metrics.heightPixels - dp(140))
                            windowManager.updateViewLayout(root, it)
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) view.performClick()
                    return true
                }
            }
            return false
        }
    }

    companion object {
        const val ACTION_STOP = "dev.phoneagent.overlay.STOP"
        private const val CHANNEL_ID = "overlay_assistant"
        private const val NOTIFICATION_ID = 4102
    }
}
