package com.zenvyra.app.parser

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import com.zenvyra.app.util.Base64Codec
import com.zenvyra.app.util.TextCodec
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Parses the share-link schemes supported by the app into a unified model.
 *
 * The parser deliberately avoids [java.net.URI] because many providers emit
 * links with unescaped characters, underscores in hostnames, or missing
 * padding in Base64 user-info. It is intentionally strict about required
 * credentials so a malformed node cannot silently become a direct connection.
 */
class ShareLinkParser {

    fun parse(
        rawLink: String,
        subscriptionId: String,
        sortOrder: Int = 0,
        now: Long = System.currentTimeMillis()
    ): ProxyProfile? {
        val link = ShareLinkNormalizer.forParse(rawLink) ?: return null
        val schemeEnd = link.indexOf("://")
        if (schemeEnd <= 0) return null
        val protocol = ProxyProtocol.fromScheme(link.substring(0, schemeEnd)) ?: return null
        val rest = link.substring(schemeEnd + 3)

        return when (protocol) {
            ProxyProtocol.SHADOWSOCKS -> parseShadowsocks(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.TROJAN -> parseTrojan(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.VLESS -> parseVless(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.VMESS -> parseVmess(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.HYSTERIA2 -> parseHysteria2(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.SOCKS -> parseSocks(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.HTTP -> parseHttpProxy(link, rest, subscriptionId, sortOrder, now)
            ProxyProtocol.WIREGUARD -> parseWireGuard(link, rest, subscriptionId, sortOrder, now)
        }
    }

    private fun parseShadowsocks(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        val queryIndex = withoutFragment.indexOf('?')
        val body = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val query = parseQuery(if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else "")
        if (body.isBlank()) return null

        var method: String? = null
        var password: String? = null
        var hostPort: String

        val at = body.lastIndexOf('@')
        if (at > 0) {
            val userInfo = TextCodec.percentDecode(body.substring(0, at))
            val credentials = if (':' in userInfo) {
                userInfo
            } else {
                Base64Codec.decodeUtf8(userInfo)
            } ?: return null
            val separator = credentials.indexOf(':')
            if (separator <= 0) return null
            method = credentials.substring(0, separator)
            password = credentials.substring(separator + 1)
            hostPort = body.substring(at + 1)
        } else {
            // Legacy ss://Base64(method:password@host:port)
            val decoded = Base64Codec.decodeUtf8(TextCodec.percentDecode(body)) ?: return null
            val decodedAt = decoded.lastIndexOf('@')
            if (decodedAt <= 0) return null
            val credentials = decoded.substring(0, decodedAt)
            val separator = credentials.indexOf(':')
            if (separator <= 0) return null
            method = credentials.substring(0, separator)
            password = credentials.substring(separator + 1)
            hostPort = decoded.substring(decodedAt + 1)
        }

        val authority = parseAuthority(hostPort, defaultPort = 8388) ?: return null
        if (method.isNullOrBlank() || password.isNullOrEmpty()) return null
        if (!isValidHost(authority.host)) return null

        val plugin = query["plugin"]?.takeIf { it.isNotBlank() }
        val pluginParts = plugin?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val pluginName = pluginParts.firstOrNull()
        val pluginOptions = pluginParts.drop(1)
            .mapNotNull { option ->
                val idx = option.indexOf('=')
                if (idx <= 0) null else option.substring(0, idx) to option.substring(idx + 1)
            }
            .toMap()
        val obfsMode = when {
            pluginName == null -> null
            pluginName.startsWith("obfs", ignoreCase = true) -> pluginOptions["obfs"] ?: "http"
            pluginName.startsWith("v2ray-plugin", ignoreCase = true) -> pluginName
            else -> pluginName
        }

        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "SS ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.SHADOWSOCKS,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            method = method,
            password = password,
            security = "none",
            network = "tcp",
            host = pluginOptions["obfs-host"] ?: pluginOptions["host"],
            obfs = obfsMode,
            plugin = plugin,
            sortOrder = sortOrder,
            addedAt = now
        )
    }

    private fun parseTrojan(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        val queryIndex = withoutFragment.indexOf('?')
        val authorityPart = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val query = parseQuery(if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else "")
        val at = authorityPart.lastIndexOf('@')
        if (at <= 0) return null
        val password = TextCodec.percentDecode(authorityPart.substring(0, at))
        if (password.isEmpty()) return null
        val authority = parseAuthority(authorityPart.substring(at + 1), defaultPort = 443) ?: return null
        if (!isValidHost(authority.host)) return null
        val security = query["security"]?.ifBlank { null } ?: "tls"
        val network = query["type"]?.ifBlank { null } ?: "tcp"
        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "Trojan ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.TROJAN,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            password = password,
            security = security,
            sni = query["sni"] ?: query["peer"] ?: if (security == "tls") authority.host else null,
            network = network,
            path = query["path"] ?: query["servicename"],
            host = query["host"] ?: query["obfsparam"],
            alpn = query["alpn"],
            fingerprint = query["fp"],
            allowInsecure = queryBool(query, "allowinsecure") || queryBool(query, "insecure"),
            sortOrder = sortOrder,
            addedAt = now
        )
    }


    /**
     * VMess share links are Base64-encoded JSON (standard or URL-safe).
     * Fields follow the common v2rayN / Clash Meta convention.
     */
    private fun parseVmess(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val payload = rest.substringBefore('#').trim()
        val decoded = Base64Codec.decode(payload)?.toString(Charsets.UTF_8)?.trim().orEmpty()
        if (decoded.isEmpty() || !decoded.startsWith("{")) return null
        val json = runCatching {
            kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
                .parseToJsonElement(decoded)
                .jsonObject
        }.getOrNull() ?: return null

        fun str(key: String): String? =
            (json[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()?.ifBlank { null }

        fun intPort(key: String): Int? {
            val el = json[key] ?: return null
            return when (el) {
                is kotlinx.serialization.json.JsonPrimitive ->
                    el.content.trim().toIntOrNull() ?: el.intOrNull
                else -> null
            }
        }

        val add = str("add") ?: return null
        val port = intPort("port") ?: return null
        if (port !in 1..65535) return null
        val id = str("id") ?: return null
        val network = (str("net") ?: "tcp").lowercase()
        val tls = (str("tls") ?: "").lowercase()
        val security = when {
            tls == "tls" || tls == "1" || tls == "true" -> "tls"
            tls == "reality" -> "reality"
            else -> "none"
        }
        val name = str("ps") ?: fragmentOf(rawLink.substringAfter("://", "")) ?: "VMess $add:$port"
        val path = str("path") ?: str("serviceName")
        val host = str("host")
        val sni = str("sni") ?: str("peer") ?: if (security == "tls") (host ?: add) else null
        val scy = str("scy") ?: str("security") ?: "auto"
        val aid = str("aid") ?: "0"

        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = name,
            protocol = ProxyProtocol.VMESS,
            server = add,
            port = port,
            rawLink = rawLink,
            uuid = id,
            password = aid, // alterId kept for diagnostics; modern VMess uses 0
            method = scy,
            security = security,
            sni = sni,
            network = network,
            path = path,
            host = host,
            alpn = str("alpn"),
            fingerprint = str("fp"),
            publicKey = str("pbk"),
            shortId = str("sid"),
            allowInsecure = str("allowInsecure")?.equals("true", true) == true ||
                str("insecure")?.equals("1", true) == true,
            sortOrder = sortOrder,
            addedAt = now
        )
    }

    private fun parseVless(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        val queryIndex = withoutFragment.indexOf('?')
        val authorityPart = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val query = parseQuery(if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else "")
        val at = authorityPart.lastIndexOf('@')
        if (at <= 0) return null
        val uuid = TextCodec.percentDecode(authorityPart.substring(0, at))
        if (uuid.isBlank()) return null
        val authority = parseAuthority(authorityPart.substring(at + 1), defaultPort = 443) ?: return null
        if (!isValidHost(authority.host)) return null
        val security = query["security"]?.ifBlank { null } ?: "none"
        val network = query["type"]?.ifBlank { null } ?: "tcp"
        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "VLESS ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.VLESS,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            uuid = uuid,
            security = security,
            sni = query["sni"] ?: query["host"] ?: if (security.equals("none", true)) null else authority.host,
            network = network,
            path = query["path"] ?: query["servicename"],
            host = query["host"],
            alpn = query["alpn"],
            fingerprint = query["fp"],
            publicKey = query["pbk"],
            shortId = query["sid"],
            flow = query["flow"],
            allowInsecure = query["allowinsecure"]?.toBooleanStrictOrNull() == true ||
                query["insecure"]?.toBooleanStrictOrNull() == true,
            encryption = query["encryption"] ?: "none",
            packetEncoding = query["packetencoding"] ?: query["packetEncoding"],
            xhttpMode = query["mode"],
            spiderX = query["spx"] ?: query["spiderx"],
            serviceName = query["servicename"] ?: query["serviceName"],
            sortOrder = sortOrder,
            addedAt = now
        )
    }

    private fun parseHysteria2(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        val queryIndex = withoutFragment.indexOf('?')
        val authorityPart = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val query = parseQuery(if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else "")
        val at = authorityPart.lastIndexOf('@')
        val hasAuth = at >= 0
        val auth = if (hasAuth) TextCodec.percentDecode(authorityPart.substring(0, at)) else ""
        val hostPart = if (hasAuth) authorityPart.substring(at + 1) else authorityPart
        val authority = parseAuthority(hostPart, defaultPort = 443) ?: return null
        if (!isValidHost(authority.host)) return null
        val obfs = query["obfs"]?.takeIf { it.isNotBlank() && !it.equals("none", true) }
        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "Hysteria2 ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.HYSTERIA2,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            password = auth.ifBlank { null },
            security = "tls",
            sni = query["sni"] ?: authority.host,
            network = "quic",
            alpn = query["alpn"],
            fingerprint = query["pinsha256"] ?: query["fp"],
            allowInsecure = queryBool(query, "insecure") || queryBool(query, "allowInsecure"),
            obfs = obfs,
            obfsPassword = query["obfs-password"],
            upMbps = parseBandwidthMbps(query["up"]),
            downMbps = parseBandwidthMbps(query["down"]),
            sortOrder = sortOrder,
            addedAt = now
        )
    }


    /**
     * socks:// and socks5://user:pass@host:port or socks://host:port
     */
    private fun parseSocks(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        val queryIndex = withoutFragment.indexOf('?')
        val authorityPart = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val query = parseQuery(if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else "")
        val at = authorityPart.lastIndexOf('@')
        val user: String?
        val pass: String?
        val hostPart: String
        if (at > 0) {
            val userInfo = TextCodec.percentDecode(authorityPart.substring(0, at))
            val sep = userInfo.indexOf(':')
            if (sep >= 0) {
                user = userInfo.substring(0, sep).ifBlank { null }
                pass = userInfo.substring(sep + 1).ifBlank { null }
            } else {
                user = userInfo.ifBlank { null }
                pass = null
            }
            hostPart = authorityPart.substring(at + 1)
        } else {
            user = query["user"] ?: query["username"]
            pass = query["pass"] ?: query["password"]
            hostPart = authorityPart
        }
        val authority = parseAuthority(hostPart, defaultPort = 1080) ?: return null
        if (!isValidHost(authority.host)) return null
        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "SOCKS ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.SOCKS,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            username = user,
            password = pass,
            method = query["version"] ?: "5",
            sortOrder = sortOrder,
            addedAt = now
        )
    }

    /**
     * HTTP proxy share link: http://user:pass@host:port#name
     * Only valid when authority has a host:port (not a path-only URL).
     */
    private fun parseHttpProxy(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        // Subscription URLs often look like https://provider/sub/xxx — reject path-only bodies.
        val beforeQuery = withoutFragment.substringBefore('?')
        if ('/' in beforeQuery.trim().trimStart('/').substringAfter('@', beforeQuery)) {
            // host/path without userinfo is almost never an HTTP proxy endpoint in share form
            val afterAt = if ('@' in beforeQuery) beforeQuery.substringAfter('@') else beforeQuery
            if ('/' in afterAt) return null
        }
        val queryIndex = withoutFragment.indexOf('?')
        val authorityPart = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val at = authorityPart.lastIndexOf('@')
        val user: String?
        val pass: String?
        val hostPart: String
        if (at > 0) {
            val userInfo = TextCodec.percentDecode(authorityPart.substring(0, at))
            val sep = userInfo.indexOf(':')
            if (sep >= 0) {
                user = userInfo.substring(0, sep).ifBlank { null }
                pass = userInfo.substring(sep + 1).ifBlank { null }
            } else {
                user = userInfo.ifBlank { null }
                pass = null
            }
            hostPart = authorityPart.substring(at + 1)
        } else {
            user = null
            pass = null
            hostPart = authorityPart
        }
        val authority = parseAuthority(hostPart, defaultPort = 8080) ?: return null
        if (!isValidHost(authority.host)) return null
        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "HTTP ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.HTTP,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            username = user,
            password = pass,
            sortOrder = sortOrder,
            addedAt = now
        )
    }

    /**
     * wireguard://secret@host:port?publickey=...&address=...&allowedip=...&mtu=1280
     * warp:// is treated as WireGuard with Cloudflare-style defaults when endpoint omitted.
     */
    private fun parseWireGuard(
        rawLink: String,
        rest: String,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val fragment = fragmentOf(rest)
        val withoutFragment = stripFragment(rest)
        val queryIndex = withoutFragment.indexOf('?')
        val authorityPart = if (queryIndex >= 0) withoutFragment.substring(0, queryIndex) else withoutFragment
        val query = parseQuery(if (queryIndex >= 0) withoutFragment.substring(queryIndex + 1) else "")
        val at = authorityPart.lastIndexOf('@')
        val secret: String
        val hostPart: String
        if (at > 0) {
            secret = TextCodec.percentDecode(authorityPart.substring(0, at))
            hostPart = authorityPart.substring(at + 1)
        } else {
            secret = query["secretkey"] ?: query["privatekey"] ?: query["secret"] ?: return null
            hostPart = authorityPart.ifBlank {
                query["endpoint"] ?: "engage.cloudflareclient.com:2408"
            }
        }
        if (secret.isBlank()) return null
        val authority = parseAuthority(
            hostPart.ifBlank { query["endpoint"] ?: "engage.cloudflareclient.com:2408" },
            defaultPort = 2408
        ) ?: return null
        val peerPublic = query["publickey"] ?: query["peerpublickey"] ?: query["pbk"] ?: return null
        return ProxyProfile(
            id = TextCodec.stableProfileId(subscriptionId, rawLink),
            subscriptionId = subscriptionId,
            name = fragment ?: "WireGuard ${authority.host}:${authority.port}",
            protocol = ProxyProtocol.WIREGUARD,
            server = authority.host,
            port = authority.port,
            rawLink = rawLink,
            password = secret,
            publicKey = peerPublic,
            wgLocalAddress = query["address"] ?: query["ip"] ?: "172.16.0.2/32",
            wgAllowedIps = query["allowedip"] ?: query["allowedips"] ?: "0.0.0.0/0,::/0",
            wgReserved = query["reserved"],
            wgMtu = query["mtu"]?.toIntOrNull(),
            sortOrder = sortOrder,
            addedAt = now
        )
    }

    private fun parseAuthority(value: String, defaultPort: Int): Authority? {
        var hostPort = value
        val slash = hostPort.indexOf('/')
        if (slash >= 0) hostPort = hostPort.substring(0, slash)
        hostPort = hostPort.trim()
        if (hostPort.isEmpty()) return null

        if (hostPort.startsWith("[")) {
            val close = hostPort.indexOf(']')
            if (close <= 1) return null
            val host = hostPort.substring(1, close)
            val port = when {
                close + 1 >= hostPort.length -> defaultPort
                hostPort[close + 1] == ':' -> hostPort.substring(close + 2).toIntOrNull() ?: return null
                else -> return null
            }
            if (port !in 1..65535) return null
            return Authority(null, host, port)
        }

        val colon = hostPort.lastIndexOf(':')
        if (colon < 0) {
            return Authority(null, hostPort, defaultPort)
        }
        // A bare IPv6 address without brackets contains multiple colons; treat it as host only.
        if (hostPort.indexOf(':') != colon) {
            return Authority(null, hostPort, defaultPort)
        }
        val host = hostPort.substring(0, colon)
        val port = hostPort.substring(colon + 1).toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return Authority(null, host, port)
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        // Providers sometimes use "&amp;" or stray whitespace around pairs.
        val cleaned = raw.replace("&amp;", "&").trim()
        cleaned.split('&').forEach { pair ->
            val part = pair.trim()
            if (part.isBlank()) return@forEach
            val equals = part.indexOf('=')
            val rawKey = if (equals >= 0) part.substring(0, equals) else part
            val rawValue = if (equals >= 0) part.substring(equals + 1) else ""
            val key = TextCodec.percentDecode(rawKey.trim()).trim().lowercase()
            // Keep original case for values; only trim edges.
            val value = TextCodec.percentDecode(rawValue.trim().replace('+', ' ')).trim()
            if (key.isNotEmpty() && key !in result) result[key] = value
        }
        return result
    }

    private fun fragmentOf(rest: String): String? {
        val hash = rest.indexOf('#')
        if (hash < 0 || hash == rest.lastIndex) return null
        return TextCodec.percentDecode(rest.substring(hash + 1)).trim().ifBlank { null }
    }

    private fun stripFragment(rest: String): String {
        val hash = rest.indexOf('#')
        return if (hash >= 0) rest.substring(0, hash) else rest
    }

    private fun isValidHost(host: String): Boolean {
        if (host.isBlank() || host.length > 255) return false
        if (host.contains('/') || host.contains(' ') || host.contains('#')) return false
        return true
    }

    private fun queryBool(query: Map<String, String>, key: String): Boolean {
        return when (query[key]?.lowercase()) {
            "1", "true", "yes", "on" -> true
            else -> false
        }
    }

    private fun parseBandwidthMbps(value: String?): Int? {
        if (value.isNullOrBlank()) return null
        val match = Regex("""^(\d+(?:\.\d+)?)\s*(mbps|mb/s|mbit|kbps|kb/s)?$""", RegexOption.IGNORE_CASE)
            .find(value.trim()) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()
        val mbps = if (unit.startsWith("k")) number / 1024.0 else number
        return mbps.toInt().takeIf { it > 0 }
    }

    private data class Authority(val userInfo: String?, val host: String, val port: Int)
}
