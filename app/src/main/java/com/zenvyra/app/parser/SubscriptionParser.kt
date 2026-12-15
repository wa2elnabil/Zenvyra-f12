package com.zenvyra.app.parser

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.util.Base64Codec

class SubscriptionParser(
    private val linkParser: ShareLinkParser = ShareLinkParser(),
    private val multiFormat: MultiFormatSubscriptionParser = MultiFormatSubscriptionParser(linkParser)
) {
    data class Result(
        val profiles: List<ProxyProfile>,
        val skippedLines: Int,
        val wasBase64: Boolean
    )

    /**
     * Accepts:
     * - newline / Base64 share-link lists
     * - SIP008 JSON
     * - Clash Meta (Mihomo) YAML `proxies:` lists
     * - raw Xray outbound JSON or full config `outbounds`
     *
     * Empty lines, comments and unsupported schemes are skipped.
     */
    fun parse(
        content: String,
        subscriptionId: String,
        now: Long = System.currentTimeMillis()
    ): Result {
        val cleaned = content.removePrefix("﻿").trim()
        require(cleaned.isNotEmpty()) { "Subscription is empty" }

        multiFormat.tryParse(cleaned, subscriptionId, now)?.let { return it }

        val wasBase64 = !cleaned.contains("://") && Base64Codec.looksLikeBase64(cleaned)
        val text = if (wasBase64) {
            Base64Codec.decodeUtf8(cleaned) ?: throw IllegalArgumentException("Invalid Base64 subscription")
        } else {
            cleaned
        }

        // Nested Base64 often wraps share links; try multi-format again after decode.
        if (wasBase64) {
            multiFormat.tryParse(text, subscriptionId, now)?.let { return it.copy(wasBase64 = true) }
        }

        val seenLinks = HashSet<String>()
        val profiles = ArrayList<ProxyProfile>()
        var skipped = 0
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                if (line.startsWith("#") || line.startsWith("//") || line.startsWith(";")) {
                    return@forEach
                }
                val profile = linkParser.parse(
                    rawLink = line,
                    subscriptionId = subscriptionId,
                    sortOrder = profiles.size,
                    now = now
                )
                if (profile == null) {
                    skipped++
                } else if (seenLinks.add(profile.rawLink)) {
                    profiles += profile.copy(sortOrder = profiles.size)
                } else {
                    skipped++
                }
            }

        return Result(profiles = profiles, skippedLines = skipped, wasBase64 = wasBase64)
    }
}
