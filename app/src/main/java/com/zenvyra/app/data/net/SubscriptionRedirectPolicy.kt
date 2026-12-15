package com.zenvyra.app.data.net

/**
 * Pure redirect rules for subscription downloads.
 * HTTPS→HTTP is blocked; cross-host redirects drop sensitive and custom headers.
 */
object SubscriptionRedirectPolicy {
    private val SENSITIVE = setOf(
        "authorization", "proxy-authorization", "cookie", "set-cookie",
        "x-api-key", "x-auth-token", "token"
    )
    private val SAFE_CROSS_HOST = setOf("user-agent", "accept", "accept-language")

    fun allowRedirect(priorIsHttps: Boolean, nextIsHttps: Boolean): Boolean {
        if (priorIsHttps && !nextIsHttps) return false
        return true
    }

    fun shouldStripHeaderOnHostChange(headerName: String): Boolean {
        val lower = headerName.lowercase()
        return lower in SENSITIVE || lower !in SAFE_CROSS_HOST
    }
}
