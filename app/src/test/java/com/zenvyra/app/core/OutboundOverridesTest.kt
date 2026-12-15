package com.zenvyra.app.core

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OutboundOverridesTest {
    private val pin = "a".repeat(64)
    private val profile = ProxyProfile(
        id = "p1", subscriptionId = "s1", name = "TLS node",
        protocol = ProxyProtocol.VLESS, server = "example.com", port = 443,
        rawLink = "vless://example"
    )

    @Test
    fun certificatePinIsAppliedToTlsOutbound() {
        val outbound = buildJsonObject {
            put("protocol", "vless")
            put("streamSettings", buildJsonObject {
                put("security", "tls")
                put("tlsSettings", buildJsonObject { put("serverName", "example.com") })
            })
        }
        val result = OutboundOverrides.apply(outbound, profile.copy(customPinnedCert = pin))
        val pins = result["streamSettings"]!!.jsonObject["tlsSettings"]!!.jsonObject["pinnedPeerCertSha256"]!!.jsonArray
        assertEquals(pin, pins.single().jsonPrimitive.content)
    }

    @Test
    fun malformedCertificatePinIsRejected() {
        val outbound = buildJsonObject {
            put("protocol", "vless")
            put("streamSettings", buildJsonObject {
                put("security", "tls")
                put("tlsSettings", buildJsonObject { put("serverName", "example.com") })
            })
        }
        assertThrows(IllegalArgumentException::class.java) {
            OutboundOverrides.apply(outbound, profile.copy(customPinnedCert = "not-a-fingerprint"))
        }
    }

    @Test
    fun certificatePinIsRejectedForRealityOrNonTlsOutbound() {
        val reality = buildJsonObject {
            put("protocol", "vless")
            put("streamSettings", buildJsonObject {
                put("security", "reality")
                put("realitySettings", buildJsonObject { put("serverName", "example.com") })
            })
        }
        assertThrows(IllegalArgumentException::class.java) {
            OutboundOverrides.apply(reality, profile.copy(customPinnedCert = pin))
        }
        val plain = buildJsonObject { put("protocol", "vless") }
        assertThrows(IllegalArgumentException::class.java) {
            OutboundOverrides.apply(plain, profile.copy(customPinnedCert = pin))
        }
    }
}
