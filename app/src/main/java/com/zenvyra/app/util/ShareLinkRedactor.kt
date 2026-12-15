package com.zenvyra.app.util

/**
 * Strips credentials from share links before they are written to diagnostic logs.
 */
object ShareLinkRedactor {
    private val LINK = Regex(
        """(?i)\b((?:vless|vmess|trojan|ss|ssr|hysteria2?|hy2)://)[^\s"'<>]+"""
    )

    fun redact(message: String): String =
        LINK.replace(message) { m -> m.groupValues[1] + "[redacted]" }
}
