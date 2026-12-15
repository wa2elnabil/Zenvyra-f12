package com.zenvyra.app.data.net

import android.content.Context
import com.zenvyra.app.util.DeviceHwid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Turns the user's header text (`Name: Value` lines, or a JSON object) into a map.
 *
 * Placeholders (case-insensitive value):
 * - `{hwid}` / `$hwid` → stable app device id for X-HWID-style providers
 * - `{ua}` / `$ua` → default Zenvyra User-Agent
 */
object HeaderText {
    const val DEFAULT_USER_AGENT = "Zenvyra/1.1 (Android; subscription)"

    fun parse(text: String): Map<String, String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyMap()
        if (trimmed.startsWith("{")) {
            val obj = runCatching { Json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
            if (obj is JsonObject) {
                return obj.mapNotNull { (key, value) ->
                    (value as? JsonPrimitive)?.contentOrNull?.let { key.trim() to it.trim() }
                }.filter { it.first.isNotEmpty() }.toMap()
            }
        }
        return trimmed.lines().mapNotNull { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@mapNotNull null
            val index = clean.indexOf(':')
            if (index <= 0) return@mapNotNull null
            clean.substring(0, index).trim() to clean.substring(index + 1).trim()
        }.toMap()
    }

    /**
     * Parse headers and expand placeholders. When [ensureDefaults] is true, adds
     * User-Agent if the user did not set one (fetch layer may still set a fallback).
     */
    fun parseForFetch(
        text: String,
        context: Context?,
        ensureDefaults: Boolean = false
    ): Map<String, String> {
        val hwid = context?.let { DeviceHwid.get(it) } ?: "unknown"
        val expanded = parse(text).mapValues { (_, value) ->
            value
                .replace("{hwid}", hwid, ignoreCase = true)
                .replace("\$hwid", hwid, ignoreCase = true)
                .replace("{ua}", DEFAULT_USER_AGENT, ignoreCase = true)
                .replace("\$ua", DEFAULT_USER_AGENT, ignoreCase = true)
        }.toMutableMap()
        if (ensureDefaults) {
            val hasUa = expanded.keys.any { it.equals("User-Agent", ignoreCase = true) }
            if (!hasUa) expanded["User-Agent"] = DEFAULT_USER_AGENT
        }
        return expanded
    }
}
