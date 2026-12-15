package com.zenvyra.app.ui

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.Subscription
import com.zenvyra.app.data.model.VpnSettings
import com.zenvyra.app.data.model.VpnStatus

data class UiState(
    val profiles: List<ProxyProfile> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val selectedProfile: ProxyProfile? = null,
    val vpnStatus: VpnStatus = VpnStatus(),
    val settings: VpnSettings = VpnSettings()
)

data class UiEvent(
    val message: String,
    val isError: Boolean = false,
    /** Stays until the user dismisses (X). Use only for decisions that need attention. */
    val sticky: Boolean = false
)
