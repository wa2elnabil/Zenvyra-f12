package com.zenvyra.app.data.model

import android.net.Uri

sealed interface ImportRequest {
    data class ShareLink(val link: String) : ImportRequest
    data class SubscriptionUrl(val url: String, val name: String) : ImportRequest
}

/** What a pasted text turned out to be. */
sealed interface DetectedImport {
    /** One or more server share links (vless://, trojan://, ss://, hysteria2://). */
    data class Links(val links: List<String>) : DetectedImport

    /** An http(s) URL that serves many servers. */
    data class SubscriptionUrl(val url: String) : DetectedImport

    object Unknown : DetectedImport
}

object ImportRequests {

    /**
     * Single entry point for the Import dialog: decides whether the text is
     * server link(s) or a subscription URL.
     */
    fun detect(text: String): DetectedImport {
        val tokens = text.split(Regex("\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return DetectedImport.Unknown
        val links = tokens.filter { isShareLink(it) }
        if (links.isNotEmpty()) return DetectedImport.Links(links.distinct())
        if (tokens.size == 1) {
            val value = tokens[0]
            if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
                return DetectedImport.SubscriptionUrl(value)
            }
        }
        return DetectedImport.Unknown
    }

    private fun isShareLink(token: String): Boolean {
        val scheme = token.substringBefore("://", "").lowercase()
        if (scheme in shareSchemes && token.length > scheme.length + 5) return true
        if (scheme == "http" || scheme == "https") {
            val body = token.substringAfter("://")
            val hostPart = body.substringBefore('/')
            return '@' in hostPart && hostPart.substringAfter('@').count { it == ':' } >= 1
        }
        return false
    }

    private val shareSchemes = setOf(
        "vless", "vmess", "trojan", "ss", "hysteria2", "hy2",
        "socks", "socks5", "socks4", "wireguard", "wg", "warp"
    )

    /**
     * Clipboard / QR payload: a single share link or a single http(s) subscription URL.
     * Multi-line pastes are ignored here; use the Import dialog for those.
     */
    fun fromText(text: String?): ImportRequest? {
        val value = text?.trim() ?: return null
        if (value.length > 8000) return null
        if (value.any { it == '\n' || it == '\r' }) return null
        if (' ' in value) return null
        val scheme = value.substringBefore("://", "").lowercase()
        if (scheme in shareSchemes && value.length > scheme.length + 5) {
            return ImportRequest.ShareLink(value)
        }
        if (scheme == "http" || scheme == "https") {
            // http://user:pass@host:port is a proxy share link; path URLs are subscriptions.
            val body = value.substringAfter("://")
            val hostPart = body.substringBefore('/')
            if ('@' in hostPart && hostPart.substringAfter('@').count { it == ':' } >= 1) {
                return ImportRequest.ShareLink(value)
            }
            return ImportRequest.SubscriptionUrl(value, name = "")
        }
        return null
    }

    /** Links opened from outside the app (browser, chat, QR scanner). */
    fun fromUri(uri: Uri): ImportRequest? {
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme in shareSchemes) return ImportRequest.ShareLink(uri.toString())
        val url: String? = when (scheme) {
            "v2rayng", "clash", "clashmeta", "sing-box" -> uri.getQueryParameter("url")
            "hiddify" -> uri.toString().substringAfter("hiddify://import/", "")
                .substringBefore('#')
                .ifBlank { uri.getQueryParameter("url").orEmpty() }
            else -> null
        }
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return null
        val name = uri.getQueryParameter("name") ?: uri.fragment.orEmpty()
        return ImportRequest.SubscriptionUrl(clean, name)
    }
}
