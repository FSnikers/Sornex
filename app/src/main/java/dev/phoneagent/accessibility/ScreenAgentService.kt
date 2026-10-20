package dev.phoneagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import kotlin.coroutines.resume

class ScreenAgentService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun dumpScreen(): String {
        val root = foregroundRoot()
            ?: return "Нет активного окна или нет доступа к содержимому экрана."
        val lines = mutableListOf<String>()
        lines.add("package=${root.packageName}")
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var visited = 0
        while (queue.isNotEmpty() && lines.size < 180 && visited < 600) {
            val (node, depth) = queue.removeFirst()
            visited++
            if (node.isVisibleToUser) {
                val text = when {
                    node.isPassword -> "•••"
                    else -> node.text?.toString()
                        ?: node.contentDescription?.toString()
                        ?: node.hintText?.toString()
                }?.trim()?.replace(Regex("\\s+"), " ")?.take(220)

                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val id = node.viewIdResourceName?.substringAfterLast('/')?.let { "#$it" } ?: ""
                val flags = buildString {
                    if (node.isEditable) append(" editable")
                    if (node.isClickable) append(" clickable")
                    if (node.isFocused) append(" focused")
                    if (node.isScrollable) append(" scrollable")
                }
                if (!text.isNullOrBlank() || node.isEditable) {
                    lines.add(
                        "${"  ".repeat(depth.coerceAtMost(8))}- ${node.className?.toString()?.substringAfterLast('.')}" +
                            " \"${text.orEmpty()}\" $id" +
                            " [${bounds.left},${bounds.top}][${bounds.right},${bounds.bottom}]$flags"
                    )
                }
            }
            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                queue.add(child to depth + 1)
            }
        }
        if (lines.size <= 1) {
            return "На экране не найден текст. Возможно, приложение рисует интерфейс без accessibility-узлов."
        }
        return lines.joinToString("\n").take(14_000)
    }

    fun clickText(query: String): String {
        val needle = query.trim()
        if (needle.isEmpty()) return "Пустой текст для поиска"
        val root = foregroundRoot()
            ?: return "Нет активного окна"
        val matches = findNodes(root, needle)
        if (matches.isEmpty()) return "Не найден элемент с текстом «$needle»"
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            repeat(6) {
                val target = current ?: return@repeat
                if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return "Нажат элемент «$needle»"
                }
                current = target.parent
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return "Нажат элемент «$needle»"
            }
        }
        return "Элемент «$needle» найден, но нажать его не удалось"
    }

    fun tap(x: Float, y: Float): String {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        return if (dispatchGesture(gesture, null, null)) {
            "Нажатие ($x, $y) отправлено"
        } else {
            "Не удалось отправить нажатие"
        }
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): String {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(80, 3000)))
            .build()
        return if (dispatchGesture(gesture, null, null)) {
            "Свайп ($x1, $y1) → ($x2, $y2) отправлен"
        } else {
            "Не удалось отправить свайп"
        }
    }

    fun typeText(text: String): String {
        val root = foregroundRoot()
            ?: return "Нет активного окна"
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var fallback: AccessibilityNodeInfo? = null
        var visited = 0
        while (queue.isNotEmpty() && visited < 500) {
            val node = queue.removeFirst()
            visited++
            if (node.isEditable && node.isVisibleToUser) {
                if (node.isFocused) return setText(node, text)
                if (fallback == null) fallback = node
            }
            for (i in 0 until node.childCount) {
                runCatching { node.getChild(i) }.getOrNull()?.let { queue.add(it) }
            }
        }
        fallback?.let { return setText(it, text) }
        return "Не найдено поле ввода на экране"
    }

    private fun setText(node: AccessibilityNodeInfo, text: String): String {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            "Текст введён"
        } else {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                "Текст введён"
            } else {
                "Не удалось ввести текст"
            }
        }
    }

    fun globalAction(action: String): String {
        val id = when (action.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "recent" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> return "Неизвестное действие: $action (back/home/recents/notifications)"
        }
        return if (performGlobalAction(id)) {
            "Глобальное действие «$action» выполнено"
        } else {
            "Не удалось выполнить «$action»"
        }
    }

    suspend fun screenshot(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { continuation ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                ContextCompat.getMainExecutor(this@ScreenAgentService),
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val path = runCatching {
                            val bitmap = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer,
                                screenshot.colorSpace
                            )?.copy(Bitmap.Config.ARGB_8888, false)
                            screenshot.hardwareBuffer.close()
                            if (bitmap == null) return@runCatching null
                            val dir = File(cacheDir, "screenshots").apply { mkdirs() }
                            val file = File(dir, "screen_${System.currentTimeMillis()}.png")
                            FileOutputStream(file).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                            bitmap.recycle()
                            file.absolutePath
                        }.getOrNull()
                        if (continuation.isActive) continuation.resume(path)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                }
            )
        }
    }

    private fun foregroundRoot(): AccessibilityNodeInfo? {
        val ownPackage = packageName
        val appWindow = runCatching { windows }.getOrNull()
            .orEmpty()
            .firstOrNull { info ->
                info.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    runCatching { info.root?.packageName }.getOrNull() != ownPackage
            }
        return appWindow?.root ?: runCatching { rootInActiveWindow }.getOrNull()
    }

    private fun findNodes(root: AccessibilityNodeInfo, query: String): List<AccessibilityNodeInfo> {
        val needle = query.lowercase()
        val result = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && result.size < 12 && visited < 600) {
            val node = queue.removeFirst()
            visited++
            val text = buildString {
                node.text?.let { append(it).append(' ') }
                node.contentDescription?.let { append(it).append(' ') }
                node.hintText?.let { append(it) }
            }.lowercase()
            if (text.contains(needle)) result.add(node)
            for (i in 0 until node.childCount) {
                runCatching { node.getChild(i) }.getOrNull()?.let { queue.add(it) }
            }
        }
        return result
    }

    companion object {
        @Volatile
        var instance: ScreenAgentService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
            return manager.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
            ).any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                serviceInfo.packageName == context.packageName &&
                    serviceInfo.name.endsWith("ScreenAgentService")
            }
        }
    }
}
