package com.zenvyra.app.util

import android.content.Context
import android.provider.Settings
import java.security.MessageDigest
import java.util.UUID

/**
 * Stable device token for subscription providers that require an X-HWID-style header.
 * Derived from ANDROID_ID (or a persisted random id) — not a hardware serial.
 */
object DeviceHwid {
    private const val PREF = "zenvyra_device"
    private const val KEY = "hwid"

    fun get(context: Context): String {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.takeIf { it.length >= 16 }?.let { return it }

        val androidId = runCatching {
            Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()

        val seed = if (androidId.isNotEmpty() && androidId != "9774d56d682e549c") {
            "zenvyra|$androidId"
        } else {
            "zenvyra|${UUID.randomUUID()}"
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hwid = digest.take(16).joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY, hwid).apply()
        return hwid
    }
}
