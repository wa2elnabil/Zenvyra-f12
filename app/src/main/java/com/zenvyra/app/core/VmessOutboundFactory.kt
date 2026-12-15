package com.zenvyra.app.core

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Builds a VMess outbound when libXray share-link conversion fails. */
object VmessOutboundFactory {

    fun fromProfile(profile: ProxyProfile): kotlinx.serialization.json.JsonObject {
        require(profile.protocol == ProxyProtocol.VMESS) { "VmessOutboundFactory only supports VMess" }
        val uuid = profile.uuid?.trim().orEmpty()
        require(uuid.isNotEmpty()) { "VMess server is missing a UUID" }
        val host = profile.server.trim()
        require(host.isNotEmpty()) { "VMess server address is empty" }
        val port = profile.port
        require(port in 1..65535) { "VMess port is invalid" }

        val network = (profile.network ?: "tcp").lowercase()
        val security = (profile.security ?: "none").lowercase()
        val path = profile.path?.ifBlank { null } ?: "/"
        val hostHeader = profile.host?.ifBlank { null }
        val sni = profile.sni?.ifBlank { null } ?: hostHeader ?: host
        val scy = profile.method?.ifBlank { null } ?: "auto"
        val alterId = profile.password?.toIntOrNull() ?: 0

        return buildJsonObject {
            put("tag", "proxy")
            put("protocol", "vmess")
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
                                        put("alterId", alterId)
                                        put("security", scy)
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
                when (network) {
                    "ws" -> putJsonObject("wsSettings") {
                        put("path", path)
                        if (hostHeader != null) {
                            putJsonObject("headers") { put("Host", hostHeader) }
                        }
                    }
                    "xhttp", "splithttp" -> {
                        val key = if (network == "splithttp") "splithttpSettings" else "xhttpSettings"
                        putJsonObject(key) {
                            put("path", path)
                            put("mode", "auto")
                            if (hostHeader != null) put("host", hostHeader)
                        }
                    }
                    "httpupgrade" -> putJsonObject("httpupgradeSettings") {
                        put("path", path)
                        if (hostHeader != null) put("host", hostHeader)
                    }
                    "h2", "http" -> putJsonObject("httpSettings") {
                        putJsonArray("host") {
                            if (hostHeader != null) add(JsonPrimitive(hostHeader))
                        }
                        put("path", path)
                    }
                    "grpc" -> putJsonObject("grpcSettings") {
                        put("serviceName", path.trimStart('/'))
                    }
                    "kcp", "mkcp" -> putJsonObject("kcpSettings") {
                        put("header", buildJsonObject { put("type", "none") })
                    }
                }
                if (security == "tls") {
                    putJsonObject("tlsSettings") {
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
                }
            }
        }
    }
}
