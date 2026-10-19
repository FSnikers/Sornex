package dev.phoneagent.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat

object OverlayController {
    private const val PREFS = "overlay_state"
    private const val KEY_ENABLED = "enabled"

    fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun start(context: Context): Boolean {
        if (!canDraw(context)) return false
        val intent = Intent(context, OverlayAssistantService::class.java)
        ContextCompat.startForegroundService(context, intent)
        setEnabled(context, true)
        return true
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, OverlayAssistantService::class.java))
        setEnabled(context, false)
    }

    fun permissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}
