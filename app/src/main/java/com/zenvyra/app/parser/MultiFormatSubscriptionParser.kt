package com.zenvyra.app.parser

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import com.zenvyra.app.util.Base64Codec
import com.zenvyra.app.util.TextCodec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Extra subscription body formats beyond newline / Base64 share-link lists:
 * SIP008 JSON, Clash Meta (Mihomo) YAML proxy lists, and raw Xray outbound JSON.
 */
class MultiFormatSubscriptionParser(
    private val linkParser: ShareLinkParser = ShareLinkParser()
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun tryParse(
        content: String,
        subscriptionId: String,
        now: Long = System.currentTimeMillis()
    ): SubscriptionParser.Result? {
        val cleaned = content.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return null

        when {
            looksLikeJson(cleaned) -> {
                parseSip008(cleaned, subscriptionId, now)?.let { return it }
                parseXrayJson(cleaned, subscriptionId, now)?.let { return it }
            }
            looksLikeClashYaml(cleaned) -> {
                parseClashYaml(cleaned, subscriptionId, now)?.let { return it }
            }
        }
        return null
    }

    private fun looksLikeJson(text: String): Boolean =
        text.startsWith("{") || text.startsWith("[")

    private fun looksLikeClashYaml(text: String): Boolean {
        val head = text.lineSequence().take(40).joinToString("\n").lowercase()
        return head.contains("proxies:") ||
            head.contains("proxy-groups:") ||
            (head.contains("type: ss") && head.contains("server:"))
    }

    // --- SIP008 (Shadowsocks online config) ---

    private fun parseSip008(
        text: String,
        subscriptionId: String,
        now: Long
    ): SubscriptionParser.Result? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val servers = root["servers"]?.jsonArray ?: return null
        if (servers.isEmpty()) return null
        val profiles = ArrayList<ProxyProfile>()
        var skipped = 0
        servers.forEach { el ->
            val obj = el as? JsonObject
            if (obj == null) {
                skipped++
                return@forEach
            }
            val host = obj.str("server") ?: obj.str("address")
            val port = obj.int("server_port") ?: obj.int("port")
            val method = obj.str("method") ?: obj.str("cipher")
            val password = obj.str("password")
            val name = obj.str("remarks") ?: obj.str("name") ?: "$host:$port"
            if (host.isNullOrBlank() || port == null || method.isNullOrBlank() || password.isNullOrBlank()) {
                skipped++
                return@forEach
            }
            val link = buildSsLink(method, password, host, port, name)
            val profile = linkParser.parse(link, subscriptionId, profiles.size, now)
            if (profile != null) profiles += profile else skipped++
        }
        if (profiles.isEmpty()) return null
        return SubscriptionParser.Result(profiles, skipped, wasBase64 = false)
    }

    // --- Xray outbound / config JSON ---

    private fun parseXrayJson(
        text: String,
        subscriptionId: String,
        now: Long
    ): SubscriptionParser.Result? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
        val outbounds = when (root) {
            is JsonObject -> {
                root["outbounds"]?.jsonArray
                    ?: if (root.str("protocol") != null) JsonArray(listOf(root)) else null
            }
            is JsonArray -> root
            else -> null
        } ?: return null

        val profiles = ArrayList<ProxyProfile>()
        var skipped = 0
        outbounds.forEach { el ->
            val obj = el as? JsonObject
            if (obj == null) {
                skipped++
                return@forEach
            }
            val protocol = obj.str("protocol")?.lowercase()
            if (protocol == null || protocol in SKIP_OUTBOUND_PROTOCOLS) {
                skipped++
                return@forEach
            }
            val profile = outboundToProfile(obj, subscriptionId, profiles.size, now)
            if (profile != null) profiles += profile else skipped++
        }
        if (profiles.isEmpty()) return null
        return SubscriptionParser.Result(profiles, skipped, wasBase64 = false)
    }

    private fun outboundToProfile(
        outbound: JsonObject,
        subscriptionId: String,
        sortOrder: Int,
        now: Long
    ): ProxyProfile? {
        val protocol = outbound.str("protocol")?.lowercase() ?: return null
        val tag = outbound.str("tag")
        val settings = outbound["settings"] as? JsonObject
        val stream = outbound["streamSettings"] as? JsonObject
        val network = stream?.str("network") ?: "tcp"
        val security = stream?.str("security") ?: "none"
        val tls = stream?.get("tlsSettings") as? JsonObject
        val reality = stream?.get("realitySettings") as? JsonObject
        val sni = tls?.str("serverName") ?: reality?.str("serverName")
        val fp = tls?.str("fingerprint") ?: reality?.str("fingerprint")
        val publicKey = reality?.str("publicKey")
        val shortId = reality?.str("shortId")
        val path = streamPath(stream, network)
        val hostHeader = streamHost(stream, network)

        return when (protocol) {
            "shadowsocks" -> {
                val server = settings?.get("servers")?.jsonArray?.firstOrNull()?.jsonObject
                    ?: return null
                val address = server.str("address") ?: return null
                val port = server.int("port") ?: return null
                val method = server.str("method") ?: return null
                val password = server.str("password") ?: return null
                val name = tag ?: "$address:$port"
                linkParser.parse(buildSsLink(method, password, address, port, name), subscriptionId, sortOrder, now)
            }
            "trojan" -> {
                val server = settings?.get("servers")?.jsonArray?.firstOrNull()?.jsonObject
                    ?: return null
                val address = server.str("address") ?: return null
                val port = server.int("port") ?: return null
                val password = server.str("password") ?: return null
                val name = tag ?: "$address:$port"
                val link = buildTrojanLink(password, address, port, network, security, sni, path, hostHeader, name)
                linkParser.parse(link, subscriptionId, sortOrder, now)
            }
            "vless" -> {
                val vnext = settings?.get("vnext")?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val address = vnext.str("address") ?: return null
                val port = vnext.int("port") ?: return null
                val user = vnext["users"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val uuid = user.str("id") ?: return null
                val flow = user.str("flow")
                val name = tag ?: "$address:$port"
                val link = buildVlessLink(
                    uuid, address, port, network, security, sni, path, hostHeader, fp, publicKey, shortId, flow, name
                )
                linkParser.parse(link, subscriptionId, sortOrder, now)
            }
            "vmess" -> {
                val vnext = settings?.get("vnext")?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val address = vnext.str("address") ?: return null
                val port = vnext.int("port") ?: return null
                val user = vnext["users"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val uuid = user.str("id") ?: return null
                val name = tag ?: "$address:$port"
                val link = buildVmessLink(uuid, address, port, network, security, sni, path, hostHeader, name)
                linkParser.parse(link, subscriptionId, sortOrder, now)
            }
            "hysteria", "hysteria2" -> {
                // Prefer share-link if present in tag-only configs; otherwise skip incomplete HY2 JSON.
                skippedPlaceholder()
                null
            }
            else -> null
        }
    }

    private fun skippedPlaceholder() = Unit

    // --- Clash Meta YAML (minimal proxies: list) ---

    private fun parseClashYaml(
        text: String,
        subscriptionId: String,
        now: Long
    ): SubscriptionParser.Result? {
        val blocks = extractClashProxyBlocks(text)
        if (blocks.isEmpty()) return null
        val profiles = ArrayList<ProxyProfile>()
        var skipped = 0
        for (block in blocks) {
            val map = parseSimpleYamlMap(block)
            val type = map["type"]?.lowercase()
            val name = map["name"] ?: map["server"] ?: "proxy"
            val server = map["server"]
            val port = map["port"]?.toIntOrNull()
            if (type.isNullOrBlank() || server.isNullOrBlank() || port == null) {
                skipped++
                continue
            }
            val link = when (type) {
                "ss", "shadowsocks" -> {
                    val method = map["cipher"] ?: map["method"]
                    val password = map["password"]
                    if (method.isNullOrBlank() || password.isNullOrBlank()) {
                        skipped++
                        null
                    } else buildSsLink(method, password, server, port, name)
                }
                "trojan" -> {
                    val password = map["password"]
                    if (password.isNullOrBlank()) {
                        skipped++
                        null
                    } else buildTrojanLink(
                        password = password,
                        host = server,
                        port = port,
                        network = map["network"] ?: "tcp",
                        security = "tls",
                        sni = map["sni"] ?: map["servername"],
                        path = map["path"],
                        hostHeader = map["host"],
                        name = name
                    )
                }
                "vless" -> {
                    val uuid = map["uuid"] ?: map["password"]
                    if (uuid.isNullOrBlank()) {
                        skipped++
                        null
                    } else buildVlessLink(
                        uuid = uuid,
                        host = server,
                        port = port,
                        network = map["network"] ?: "tcp",
                        security = map["tls"]?.let { if (it == "true") "tls" else it } ?: map["security"] ?: "none",
                        sni = map["servername"] ?: map["sni"],
                        path = map["path"] ?: map["ws-opts-path"],
                        hostHeader = map["host"] ?: map["ws-opts-host"],
                        fingerprint = map["client-fingerprint"] ?: map["fp"],
                        publicKey = map["public-key"] ?: map["reality-opts-public-key"],
                        shortId = map["short-id"] ?: map["reality-opts-short-id"],
                        flow = map["flow"],
                        name = name
                    )
                }
                "vmess" -> {
                    val uuid = map["uuid"]
                    if (uuid.isNullOrBlank()) {
                        skipped++
                        null
                    } else buildVmessLink(
                        uuid = uuid,
                        host = server,
                        port = port,
                        network = map["network"] ?: "tcp",
                        security = map["tls"]?.let { if (it == "true") "tls" else "none" } ?: "none",
                        sni = map["servername"] ?: map["sni"],
                        path = map["path"],
                        hostHeader = map["host"],
                        name = name
                    )
                }
                "hysteria2", "hy2" -> {
                    val password = map["password"] ?: map["auth"]
                    if (password.isNullOrBlank()) {
                        skipped++
                        null
                    } else buildHysteria2Link(password, server, port, map["sni"], name)
                }
                "socks", "socks5" -> {
                    val user = map["username"] ?: map["user"]
                    val password = map["password"].orEmpty()
                    val auth = if (!user.isNullOrBlank()) {
                        "${user}:${password}@"
                    } else ""
                    "socks://$auth$server:$port#$name"
                }
                "http", "https" -> {
                    val user = map["username"] ?: map["user"]
                    val password = map["password"].orEmpty()
                    val auth = if (!user.isNullOrBlank()) {
                        "${user}:${password}@"
                    } else ""
                    "http://$auth$server:$port#$name"
                }
                "wireguard" -> {
                    val secret = map["private-key"] ?: map["secretKey"] ?: map["secret-key"]
                    val peer = map["public-key"] ?: map["publicKey"]
                    if (secret.isNullOrBlank() || peer.isNullOrBlank()) {
                        skipped++
                        null
                    } else {
                        val address = map["ip"] ?: map["address"] ?: "172.16.0.2/32"
                        "wireguard://${secret}@${server}:${port}?publickey=${peer}&address=${address}#${name}"
                    }
                }
                else -> {
                    skipped++
                    null
                }
            } ?: continue
            val profile = linkParser.parse(link, subscriptionId, profiles.size, now)
            if (profile != null) profiles += profile else skipped++
        }
        if (profiles.isEmpty()) return null
        return SubscriptionParser.Result(profiles, skipped, wasBase64 = false)
    }

    /**
     * Splits a Clash document into individual proxy map text blocks under `proxies:`.
     */
    private fun extractClashProxyBlocks(text: String): List<String> {
        val lines = text.lineSequence().toList()
        val start = lines.indexOfFirst { it.trim() == "proxies:" || it.trim().startsWith("proxies:") }
        if (start < 0) {
            // Whole file may be a single proxy list without header
            if (lines.any { it.trimStart().startsWith("- ") && it.contains("type:") }) {
                return splitDashList(lines)
            }
            return emptyList()
        }
        val body = ArrayList<String>()
        for (i in (start + 1) until lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            // Next top-level key ends the proxies section
            if (!line.startsWith(" ") && !line.startsWith("\t") && trimmed.endsWith(":") && !trimmed.startsWith("-")) {
                break
            }
            body += line
        }
        return splitDashList(body)
    }

    private fun splitDashList(lines: List<String>): List<String> {
        val blocks = ArrayList<String>()
        val current = StringBuilder()
        for (line in lines) {
            val t = line.trimStart()
            if (t.startsWith("- ")) {
                if (current.isNotEmpty()) {
                    blocks += current.toString()
                    current.clear()
                }
                current.append(t.removePrefix("- ").trim()).append('\n')
            } else if (current.isNotEmpty()) {
                current.append(t).append('\n')
            }
        }
        if (current.isNotEmpty()) blocks += current.toString()
        return blocks
    }

    /** Flat `key: value` map; nested opts are ignored beyond dotted flatten of one level. */
    private fun parseSimpleYamlMap(block: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        var prefix = ""
        block.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.endsWith(":") && !line.contains(" ")) {
                prefix = line.removeSuffix(":").trim() + "-"
                return@forEach
            }
            val idx = line.indexOf(':')
            if (idx <= 0) return@forEach
            val key = line.substring(0, idx).trim()
            var value = line.substring(idx + 1).trim()
            if (value.startsWith('"') && value.endsWith('"') && value.length >= 2) {
                value = value.substring(1, value.length - 1)
            }
            if (value.startsWith("'") && value.endsWith("'") && value.length >= 2) {
                value = value.substring(1, value.length - 1)
            }
            map[key] = value
            if (prefix.isNotEmpty()) map[prefix + key] = value
        }
        return map
    }

    // --- link builders ---

    private fun buildSsLink(method: String, password: String, host: String, port: Int, name: String): String {
        val userInfo = Base64Codec.encodeUtf8("$method:$password").trimEnd('=')
        return "ss://$userInfo@$host:$port#${TextCodec.percentEncode(name)}"
    }

    private fun buildTrojanLink(
        password: String,
        host: String,
        port: Int,
        network: String,
        security: String,
        sni: String?,
        path: String?,
        hostHeader: String?,
        name: String
    ): String {
        val q = ArrayList<String>()
        q += "security=${security.ifBlank { "tls" }}"
        q += "type=${network.ifBlank { "tcp" }}"
        sni?.takeIf { it.isNotBlank() }?.let { q += "sni=${TextCodec.percentEncode(it)}" }
        path?.takeIf { it.isNotBlank() }?.let { q += "path=${TextCodec.percentEncode(it)}" }
        hostHeader?.takeIf { it.isNotBlank() }?.let { q += "host=${TextCodec.percentEncode(it)}" }
        return "trojan://${TextCodec.percentEncode(password)}@$host:$port?${q.joinToString("&")}#${TextCodec.percentEncode(name)}"
    }

    private fun buildVlessLink(
        uuid: String,
        host: String,
        port: Int,
        network: String,
        security: String,
        sni: String?,
        path: String?,
        hostHeader: String?,
        fingerprint: String?,
        publicKey: String?,
        shortId: String?,
        flow: String?,
        name: String
    ): String {
        val q = ArrayList<String>()
        q += "encryption=none"
        q += "type=${network.ifBlank { "tcp" }}"
        q += "security=${security.ifBlank { "none" }}"
        sni?.takeIf { it.isNotBlank() }?.let { q += "sni=${TextCodec.percentEncode(it)}" }
        path?.takeIf { it.isNotBlank() }?.let { q += "path=${TextCodec.percentEncode(it)}" }
        hostHeader?.takeIf { it.isNotBlank() }?.let { q += "host=${TextCodec.percentEncode(it)}" }
        fingerprint?.takeIf { it.isNotBlank() }?.let { q += "fp=${TextCodec.percentEncode(it)}" }
        publicKey?.takeIf { it.isNotBlank() }?.let { q += "pbk=${TextCodec.percentEncode(it)}" }
        shortId?.takeIf { it.isNotBlank() }?.let { q += "sid=${TextCodec.percentEncode(it)}" }
        flow?.takeIf { it.isNotBlank() }?.let { q += "flow=${TextCodec.percentEncode(it)}" }
        return "vless://$uuid@$host:$port?${q.joinToString("&")}#${TextCodec.percentEncode(name)}"
    }

    private fun buildVmessLink(
        uuid: String,
        host: String,
        port: Int,
        network: String,
        security: String,
        sni: String?,
        path: String?,
        hostHeader: String?,
        name: String
    ): String {
        val obj = buildString {
            append("{")
            append("\"v\":\"2\",")
            append("\"ps\":").append(jsonString(name)).append(',')
            append("\"add\":").append(jsonString(host)).append(',')
            append("\"port\":").append(port).append(',')
            append("\"id\":").append(jsonString(uuid)).append(',')
            append("\"aid\":\"0\",")
            append("\"scy\":\"auto\",")
            append("\"net\":").append(jsonString(network.ifBlank { "tcp" })).append(',')
            append("\"type\":\"none\",")
            append("\"host\":").append(jsonString(hostHeader.orEmpty())).append(',')
            append("\"path\":").append(jsonString(path.orEmpty())).append(',')
            append("\"tls\":").append(jsonString(if (security.contains("tls", true)) "tls" else "")).append(',')
            append("\"sni\":").append(jsonString(sni.orEmpty()))
            append("}")
        }
        return "vmess://${Base64Codec.encodeUtf8(obj)}"
    }

    private fun buildHysteria2Link(
        password: String,
        host: String,
        port: Int,
        sni: String?,
        name: String
    ): String {
        val q = ArrayList<String>()
        sni?.takeIf { it.isNotBlank() }?.let { q += "sni=${TextCodec.percentEncode(it)}" }
        val query = if (q.isEmpty()) "" else "?${q.joinToString("&")}"
        return "hysteria2://${TextCodec.percentEncode(password)}@$host:$port$query#${TextCodec.percentEncode(name)}"
    }

    private fun jsonString(value: String): String =
        "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

    private fun streamPath(stream: JsonObject?, network: String): String? {
        if (stream == null) return null
        val key = when (network.lowercase()) {
            "ws" -> "wsSettings"
            "httpupgrade" -> "httpupgradeSettings"
            "xhttp", "splithttp" -> "xhttpSettings"
            "grpc" -> "grpcSettings"
            else -> return null
        }
        val settings = stream[key] as? JsonObject ?: return null
        return settings.str("path") ?: settings.str("serviceName")
    }

    private fun streamHost(stream: JsonObject?, network: String): String? {
        if (stream == null) return null
        val key = when (network.lowercase()) {
            "ws" -> "wsSettings"
            "httpupgrade" -> "httpupgradeSettings"
            "xhttp", "splithttp" -> "xhttpSettings"
            else -> return null
        }
        val settings = stream[key] as? JsonObject ?: return null
        return settings.str("host")
            ?: (settings["headers"] as? JsonObject)?.str("Host")
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
            ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    companion object {
        private val SKIP_OUTBOUND_PROTOCOLS = setOf(
            "freedom", "blackhole", "dns", "block", "direct", "loopback", "dokodemo-door"
        )
    }
}
