package com.zenvyra.app.parser

/**
 * Cleans share links before parse/convert without inventing credentials.
 *
 * Handles BOM, zero-width characters, mixed line endings, lowercase schemes,
 * and whitespace inside VMess Base64 payloads (common in pasted subscriptions).
 */
object ShareLinkNormalizer {

    private val ZERO_WIDTH = Regex("[\u200B\u200C\u200D\uFEFF\u00A0]")

    /**
     * Returns a single cleaned share link, or null if [raw] is empty or not a
     * single supported link (multi-line lists belong to [SubscriptionParser]).
     */
    fun forParse(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        s = ZERO_WIDTH.replace(s, "")
        s = s.replace("\r\n", "\n").replace('\r', '\n').trim()
        if ('\n' in s) {
            val lines = s.lineSequence()
                .map { ZERO_WIDTH.replace(it, "").trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toList()
            // One physical link may be wrapped; only accept a single scheme line.
            if (lines.size != 1) return null
            s = lines[0]
        }
        val schemeEnd = s.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = s.substring(0, schemeEnd).lowercase()
        val rest = s.substring(schemeEnd + 3)
        if (rest.isBlank()) return null
        return when (scheme) {
            "vmess" -> "vmess://${normalizeVmessBody(rest)}"
            "vless", "trojan", "ss", "hysteria2", "hy2",
            "socks", "socks5", "socks4", "http", "https",
            "wireguard", "wg", "warp" -> {
                // Remarks after '#' may contain spaces; leave them alone.
                "$scheme://$rest".trim()
            }
            else -> null
        }
    }

    /** Form used by the native converter; never invents fields. */
    fun forConvert(raw: String): String = forParse(raw) ?: raw.trim().let { ZERO_WIDTH.replace(it, "") }

    private fun normalizeVmessBody(rest: String): String {
        val hash = rest.indexOf('#')
        val body = if (hash >= 0) rest.substring(0, hash) else rest
        val frag = if (hash >= 0) rest.substring(hash) else ""
        // Base64 payload must not contain whitespace or the decoder fails.
        val compact = body.filter { !it.isWhitespace() }
        return compact + frag
    }
}
