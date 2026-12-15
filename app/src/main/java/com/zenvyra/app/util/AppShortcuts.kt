package com.zenvyra.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.content.getSystemService
import com.zenvyra.app.MainActivity
import com.zenvyra.app.R

/**
 * Static launcher shortcuts: Connect, Disconnect, Diagnostics.
 * Published once at app start; Android shows them on long-press of the icon.
 */
object AppShortcuts {
    const val ACTION_CONNECT = "com.zenvyra.app.action.SHORTCUT_CONNECT"
    const val ACTION_DISCONNECT = "com.zenvyra.app.action.SHORTCUT_DISCONNECT"
    const val ACTION_DIAGNOSE = "com.zenvyra.app.action.SHORTCUT_DIAGNOSE"

    fun publish(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val sm = context.getSystemService<ShortcutManager>() ?: return
        val app = context.applicationContext
        fun intent(action: String) = Intent(app, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        val icon = runCatching {
            Icon.createWithResource(app, R.mipmap.ic_launcher)
        }.getOrElse {
            Icon.createWithResource(app, android.R.drawable.ic_lock_lock)
        }

        val shortcuts = listOf(
            ShortcutInfo.Builder(app, "connect")
                .setShortLabel("Connect")
                .setLongLabel("Connect VPN")
                .setIcon(icon)
                .setIntent(intent(ACTION_CONNECT))
                .build(),
            ShortcutInfo.Builder(app, "disconnect")
                .setShortLabel("Disconnect")
                .setLongLabel("Disconnect VPN")
                .setIcon(icon)
                .setIntent(intent(ACTION_DISCONNECT))
                .build(),
            ShortcutInfo.Builder(app, "diagnose")
                .setShortLabel("Diagnostics")
                .setLongLabel("Run connection diagnostics")
                .setIcon(icon)
                .setIntent(intent(ACTION_DIAGNOSE))
                .build()
        )
        runCatching { sm.dynamicShortcuts = shortcuts }
    }
}
