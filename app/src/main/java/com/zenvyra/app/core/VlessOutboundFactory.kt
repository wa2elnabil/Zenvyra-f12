package com.zenvyra.app.core

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Builds a minimal VLESS outbound when libXray's share-link converter fails.
 * Covers plain TCP and XHTTP (with or without TLS), which some subscription
 * links use with security=none.
 */
object VlessOutboundFactory {

    fun fromProfile(profile: ProxyProfile): JsonObject {
        require(profile.protocol == ProxyProtocol.VLESS) {
            "VlessOutboundFactory only supports VLESS"
        }
        val uuid = profile.uuid?.trim().orEmpty()
        require(uuid.isNotEmpty()) { "VLESS server is missing a UUID" }
        val host = profile.server.trim()
        require(host.isNotEmpty()) { "VLESS server address is empty" }
        val port = profile.port
        require(port in 1..65535) { "VLESS port is invalid" }

        val network = (profile.network ?: "tcp").lowercase()
        val security = (profile.security ?: "none").lowercase()
        // Xray refuses VLESS with security=none to a public address. Fail early
        // with a clear message instead of a reconnect loop.
        if (security == "none" || security.isBlank()) {
            if (!isPrivateOrLocalHost(host)) {
                error(
                    "vless without TLS or other encryption is prohibited unless the server address is a private IP or domain"
                )
            }
        }
        val path = profile.path?.ifBlank { null } ?: "/"
        val hostHeader = profile.host?.ifBlank { null }
        val sni = profile.sni?.ifBlank { null } ?: hostHeader ?: host
        val flow = profile.flow?.ifBlank { null }

        return buildJsonObject {
            put("tag", "proxy")
            put("protocol", "vless")
            putJsonObject("settings") {
                putJsonArray("vnext") {
                    add(
                        buildJsonObject {
                            put("address", host)
                            put("port", port)
                            putJsonArray("users") {
                                add(
                                    buildJsonObject {
                                        put("id", uuid)
                                        put("encryption", profile.encryption?.ifBlank { null } ?: "none")
                                        if (flow != null) put("flow", flow)
                                    }
                                )
                            }
                        }
                    )
                }
            }
            putJsonObject("streamSettings") {
                put("network", network)
                put("security", security)
                profile.packetEncoding?.ifBlank { null }?.let { put("packetEncoding", it) }
                when (network) {
                    "xhttp", "splithttp" -> {
                        val key = if (network == "splithttp") "splithttpSettings" else "xhttpSettings"
                        putJsonObject(key) {
                            put("path", path)
                            put("mode", profile.xhttpMode?.ifBlank { null } ?: "auto")
                            if (hostHeader != null) put("host", hostHeader)
                        }
                    }
                    "ws" -> putJsonObject("wsSettings") {
                        put("path", path)
                        if (hostHeader != null) {
                            putJsonObject("headers") { put("Host", hostHeader) }
                        }
                    }
                    "httpupgrade" -> putJsonObject("httpupgradeSettings") {
                        put("path", path)
                        if (hostHeader != null) put("host", hostHeader)
                    }
                    "grpc" -> putJsonObject("grpcSettings") {
                        put(
                            "serviceName",
                            (profile.serviceName?.ifBlank { null } ?: path).trimStart('/')
                        )
                    }
                    else -> {
                        // tcp / raw — no extra settings required
                    }
                }
                when (security) {
                    "tls" -> putJsonObject("tlsSettings") {
                        put("serverName", sni)
                        put("allowInsecure", profile.allowInsecure)
                        profile.fingerprint?.ifBlank { null }?.let { put("fingerprint", it) }
                        profile.alpn?.ifBlank { null }?.let { alpn ->
                            putJsonArray("alpn") {
                                alpn.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                                    .forEach { add(JsonPrimitive(it)) }
                            }
                        }
                    }
                    "reality" -> putJsonObject("realitySettings") {
                        put("serverName", sni)
                        profile.spiderX?.ifBlank { null }?.let { put("spiderX", it) }
                        profile.publicKey?.ifBlank { null }?.let { put("publicKey", it) }
                        profile.shortId?.ifBlank { null }?.let { put("shortId", it) }
                        profile.fingerprint?.ifBlank { null }?.let { put("fingerprint", it) }
                    }
                }
            }
        }
    }

    private fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h == "localhost" || h.endsWith(".local")) return true
        if (h.startsWith("10.") || h.startsWith("192.168.") || h.startsWith("127.")) return true
        if (h.startsWith("172.")) {
            val second = h.split(".").getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }
        return false
    }
}
