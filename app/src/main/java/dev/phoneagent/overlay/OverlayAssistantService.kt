package dev.phoneagent.overlay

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
import dev.phoneagent.data.ProviderType
import dev.phoneagent.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

class OverlayAssistantService : Service() {

    private lateinit var windowManager: WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var root: LinearLayout? = null
    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var input: EditText? = null
    private var output: TextView? = null
    private var status: TextView? = null
    private var sendButton: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    private val history = mutableListOf<ApiMessage>()
    private val sessionId = UUID.randomUUID().toString()
    private var expanded = false
    private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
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
            .setContentTitle("Ассистент активен")
            .setContentText("Нажмите на плавающую кнопку, чтобы дать команду")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Остановить", stopIntent)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Плавающий ассистент",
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
        val purple = Color.parseColor("#7C5CFC")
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
            background = gradient(dp(16), primary, purple)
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
            text = "AI Ассистент"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        titles.addView(TextView(this).apply {
            text = "Экран, серверы и телефон"
            textSize = 10f
            setTextColor(Color.argb(210, 255, 255, 255))
        })
        header.addView(
            titles,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val collapse = TextView(this).apply {
            text = "—"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { collapsePanel() }
        }
        header.addView(collapse)
        panelView.addView(header)

        status = TextView(this).apply {
            text = "Готов"
            textSize = 10f
            setTextColor(onSurfaceVariant)
            setPadding(dp(4), dp(7), dp(4), dp(2))
        }
        panelView.addView(status)

        val scroll = ScrollView(this)
        val outputView = TextView(this).apply {
            text = "Готов помочь. Напишите команду."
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

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        quickRow.addView(quickChip("Что на экране?", fieldBackground, onSurface) {
            submit("Кратко опиши, что сейчас на экране, и предложи следующее действие.")
        })
        quickRow.addView(quickChip("Назад", fieldBackground, onSurface) {
            quickScreenAction("back")
        })
        quickRow.addView(quickChip("Домой", fieldBackground, onSurface) {
            quickScreenAction("home")
        })
        panelView.addView(
            quickRow,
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
            hint = "Команда…"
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
            contentDescription = "Отправить"
            isClickable = true
            setOnClickListener { submit() }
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
            background = gradientOval(primary, purple)
            elevation = dp(12).toFloat()
            contentDescription = "Открыть ассистента"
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
        sendButton = sendView
        params = layoutParams
        windowManager.addView(container, layoutParams)
    }

    private fun quickChip(label: String, background: Int, textColor: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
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
        val width = min(dp(340), resources.displayMetrics.widthPixels - dp(24))
        params?.let {
            it.width = width
            it.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            it.softInputMode =
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            windowManager.updateViewLayout(root, it)
        }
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

    private fun quickScreenAction(action: String) {
        val service = ScreenAgentService.instance
        if (service == null) {
            append("\n\nУправление экраном выключено. Включите «AI Agent: управление экраном» в настройках доступности.")
            return
        }
        append("\n\n${service.globalAction(action)}")
    }

    private fun submit(forcedText: String? = null) {
        if (running) return
        val text = forcedText?.trim() ?: input?.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        if (forcedText == null) input?.setText("")
        append("\n\nВы: $text")
        setStatus("Думаю…")

        val store = SettingsStore(applicationContext)
        val settings = store.loadSettings()
        val provider = settings.activeProvider()
        val model = settings.activeModel()
        if (provider == null || model == null) {
            append("\nНет активной модели. Настройте провайдера в приложении.")
            setStatus("Модель не выбрана")
            return
        }
        if (provider.type != ProviderType.CUSTOM && provider.apiKey.isBlank()) {
            append("\nУкажите API-ключ в приложении.")
            setStatus("Нет API-ключа")
            return
        }

        running = true
        setSending(true)
        scope.launch {
            try {
                AgentEngine(applicationContext, store).send(
                    userText = text,
                    history = history,
                    settings = settings,
                    provider = provider,
                    model = model,
                    sessionId = sessionId
                ) { event ->
                    when (event) {
                        is AgentEvent.AssistantText ->
                            append("\n\n${event.text}")

                        is AgentEvent.ToolStarted ->
                            append("\n\n· ${event.name}…")

                        is AgentEvent.ToolFinished -> {
                            val result = event.result
                            val short = if (result.length > 900) result.take(900) + "…" else result
                            append("\n  " + short.replace("\n", "\n  "))
                        }
                    }
                }
                setStatus("Готов")
            } catch (e: CancellationException) {
                append("\n\nОстановлено.")
                setStatus("Остановлено")
            } catch (t: Throwable) {
                append("\n\nОшибка: ${t.message ?: t.javaClass.simpleName}")
                setStatus("Ошибка")
            } finally {
                running = false
                setSending(false)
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
        sendButton?.isEnabled = !sending
        sendButton?.isClickable = !sending
        sendButton?.alpha = if (sending) 0.5f else 1f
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

    private fun gradient(radius: Int, start: Int, end: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(start, end)).apply {
            cornerRadius = radius.toFloat()
        }

    private fun gradientOval(start: Int, end: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(start, end)).apply {
            shape = GradientDrawable.OVAL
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
