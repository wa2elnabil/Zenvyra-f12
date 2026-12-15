package com.zenvyra.app.tile

import android.content.Context
import android.net.VpnService
import com.zenvyra.app.ZenvyraApp

object QuickConnect {
    /**
     * Connects or disconnects without opening the app.
     * Returns false when the app UI must open (VPN permission or no profile yet).
     */
    fun toggle(context: Context): Boolean {
        val app = context.applicationContext as? ZenvyraApp ?: return false
        val container = runCatching { app.container }.getOrNull() ?: return false
        if (container.vpnController.status.value.isActive) {
            container.vpnController.disconnect()
            return true
        }
        val profile = container.store.selectedProfile() ?: return false
        if (VpnService.prepare(context) != null) return false
        container.vpnController.connect(profile, container.store.settings.value)
        return true
    }
}
