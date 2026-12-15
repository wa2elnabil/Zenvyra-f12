package com.zenvyra.app.service

import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

object VpnContract {
    const val ACTION_CONNECT = "com.zenvyra.app.action.CONNECT"
    const val ACTION_BIND_STATUS = "com.zenvyra.app.action.BIND_STATUS"
    const val ACTION_RECHECK = "com.zenvyra.app.action.RECHECK"
    const val ACTION_DISCONNECT = "com.zenvyra.app.action.DISCONNECT"
    const val EXTRA_PROFILE = "profile"
    const val EXTRA_SETTINGS = "settings"

    const val NOTIFICATION_CHANNEL_ID = "vpn_connection"
    const val NOTIFICATION_ID = 0xAE71
}

internal object ServiceJson {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    inline fun <reified T> decode(value: String?): T? = runCatching {
        value?.let { json.decodeFromString<T>(it) }
    }.getOrNull()

    inline fun <reified T> encode(value: T): String = json.encodeToString(value)
}
