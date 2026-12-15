package com.zenvyra.app.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

/** Deep-link into system VPN settings so the user can enable Always-on + lockdown. */
object AlwaysOnVpn {
    fun openSystemVpnSettings(context: Context) {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= 24) {
                add(Intent(Settings.ACTION_VPN_SETTINGS))
            }
            add(Intent("android.net.vpn.SETTINGS"))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                return
            }
        }
    }
}
