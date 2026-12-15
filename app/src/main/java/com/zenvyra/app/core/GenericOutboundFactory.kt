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
 * Fallback outbounds for protocols where libXray share-link conversion may be absent:
 * SOCKS5, HTTP proxy, and WireGuard (including WARP-style endpoints).
 */
object GenericOutboundFactory {

    fun fromProfile(profile: ProxyProfile): JsonObject = when (profile.protocol) {
        ProxyProtocol.SOCKS -> socks(profile)
        ProxyProtocol.HTTP -> http(profile)
        ProxyProtocol.WIREGUARD -> wireguard(profile)
        else -> error("GenericOutboundFactory does not support ${profile.protocol}")
    }

    private fun socks(profile: ProxyProfile): JsonObject {
        val host = profile.server.trim()
        require(host.isNotEmpty()) { "SOCKS server address is empty" }
        val port = profile.port
        require(port in 1..65535) { "SOCKS port is invalid" }
        val user = profile.username?.ifBlank { null }
        val pass = profile.password?.ifBlank { null }
        return buildJsonObject {
            put("tag", "proxy")
            put("protocol", "socks")
            putJsonObject("settings") {
                putJsonArray("servers") {
                    add(
                        buildJsonObject {
                            put("address", host)
                            put("port", port)
                            if (user != null) put("user", user)
                            if (pass != null) put("pass", pass)
                        }
                    )
                }
            }
        }
    }

    private fun http(profile: ProxyProfile): JsonObject {
        val host = profile.server.trim()
        require(host.isNotEmpty()) { "HTTP proxy address is empty" }
        val port = profile.port
        require(port in 1..65535) { "HTTP proxy port is invalid" }
        val user = profile.username?.ifBlank { null }
        val pass = profile.password?.ifBlank { null }
        return buildJsonObject {
            put("tag", "proxy")
            put("protocol", "http")
            putJsonObject("settings") {
                putJsonArray("servers") {
                    add(
                        buildJsonObject {
                            put("address", host)
                            put("port", port)
                            if (user != null) {
                                putJsonArray("users") {
                                    add(
                                        buildJsonObject {
                                            put("user", user)
                                            if (pass != null) put("pass", pass)
                                        }
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    private fun wireguard(profile: ProxyProfile): JsonObject {
        val secret = profile.password?.trim().orEmpty()
        require(secret.isNotEmpty()) { "WireGuard secret key is missing" }
        val peerPublic = profile.publicKey?.trim().orEmpty()
        require(peerPublic.isNotEmpty()) { "WireGuard peer public key is missing" }
        val host = profile.server.trim()
        require(host.isNotEmpty()) { "WireGuard endpoint host is empty" }
        val port = profile.port
        require(port in 1..65535) { "WireGuard endpoint port is invalid" }
        val endpoint = if (':' in host && !host.startsWith("[")) host else "$host:$port"
        val addresses = (profile.wgLocalAddress ?: "172.16.0.2/32")
            .split(',', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val allowed = (profile.wgAllowedIps ?: "0.0.0.0/0")
            .split(',', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val mtu = profile.wgMtu?.takeIf { it in 576..1500 } ?: 1280
        return buildJsonObject {
            put("tag", "proxy")
            put("protocol", "wireguard")
            putJsonObject("settings") {
                put("secretKey", secret)
                putJsonArray("address") { addresses.forEach { add(JsonPrimitive(it)) } }
                put("mtu", mtu)
                profile.wgReserved?.ifBlank { null }?.let { reserved ->
                    // Accept "1,2,3" or base64-ish single token — Xray expects array of ints when numeric.
                    val parts = reserved.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val ints = parts.mapNotNull { it.toIntOrNull() }
                    if (ints.size == parts.size && ints.isNotEmpty()) {
                        putJsonArray("reserved") { ints.forEach { add(JsonPrimitive(it)) } }
                    }
                }
                putJsonArray("peers") {
                    add(
                        buildJsonObject {
                            put("publicKey", peerPublic)
                            put("endpoint", endpoint)
                            putJsonArray("allowedIPs") { allowed.forEach { add(JsonPrimitive(it)) } }
                        }
                    )
                }
            }
        }
    }
}
