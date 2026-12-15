package com.zenvyra.app.core

import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XrayConfigBuilderTest {
    private val builder = XrayConfigBuilder()
    private val profile = ProxyProfile(
        id = "p1",
        subscriptionId = "s1",
        name = "Node",
        protocol = ProxyProtocol.VLESS,
        server = "example.com",
        port = 443,
        rawLink = "vless://uuid@example.com:443"
    )

    @Test
    fun buildsSocksInboundAndAuxiliaryOutbounds() {
        val outbound = buildJsonObject {
            put("tag", "node")
            put("protocol", "vless")
            put("settings", buildJsonObject { })
        }
        val config = builder.build(profile, 2081, "1.1.1.1", listOf(outbound))
        val root = Json.parseToJsonElement(config).jsonObject

        val inbound = root["inbounds"]!!.jsonArray.single().jsonObject
        assertEquals("socks", inbound["protocol"]!!.jsonPrimitive.content)
        assertEquals(2081, inbound["port"]!!.jsonPrimitive.content.toInt())
        assertEquals("127.0.0.1", inbound["listen"]!!.jsonPrimitive.content)

        val outbounds = root["outbounds"]!!.jsonArray.map { it.jsonObject }
        assertEquals(3, outbounds.size)
        val tags = outbounds.map { it["tag"]!!.jsonPrimitive.content }
        assertTrue("node" in tags)
        assertTrue("direct" in tags)
        assertTrue("block" in tags)
        assertTrue(tags.contains("node"))
    }

    @Test
    fun renamesReservedOutboundTagCollisions() {
        val outbound = buildJsonObject {
            put("tag", "direct")
            put("protocol", "vless")
        }
        val config = builder.build(profile, 2081, "1.1.1.1", listOf(outbound))
        val root = Json.parseToJsonElement(config).jsonObject
        val tags = root["outbounds"]!!.jsonArray.map {
            it.jsonObject["tag"]!!.jsonPrimitive.content
        }
        assertTrue("direct" in tags)
        assertTrue("direct-2" in tags)
    }

    @Test
    fun bypassLanAddsDirectRuleOnlyWhenEnabled() {
        val outbound = buildJsonObject {
            put("tag", "node")
            put("protocol", "vless")
        }
        fun rules(bypass: Boolean) = Json.parseToJsonElement(
            builder.build(profile, 2081, "1.1.1.1", listOf(outbound), bypassLan = bypass)
        ).jsonObject["routing"]!!.jsonObject["rules"]!!.jsonArray

        assertEquals(0, rules(false).size)
        val rule = rules(true).single().jsonObject
        assertEquals("direct", rule["outboundTag"]!!.jsonPrimitive.content)
        assertTrue(rule["ip"]!!.jsonArray.any { it.jsonPrimitive.content == "192.168.0.0/16" })
    }

    @Test
    fun dnsModeDoHEmitsHttpsAddressObject() {
        val entry = builder.dnsServerEntry("1.1.1.1", com.zenvyra.app.data.model.DnsMode.DOH)
        val obj = entry.jsonObject
        assertEquals("https://1.1.1.1/dns-query", obj["address"]!!.jsonPrimitive.content)
    }

    @Test
    fun dnsModeDoTIsRejectedInsteadOfSilentlyDowngraded() {
        val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            builder.dnsServerEntry("tls://1.1.1.1", com.zenvyra.app.data.model.DnsMode.DOT)
        }
        assertTrue(error.message!!.contains("not supported"))
    }

    @Test
    fun dohRejectsPlainHttpAndMalformedEndpoints() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            builder.dnsServerEntry("http://dns.example/dns-query", com.zenvyra.app.data.model.DnsMode.DOH)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            builder.dnsServerEntry("https:///dns-query", com.zenvyra.app.data.model.DnsMode.DOH)
        }
    }

    @Test
    fun dnsModePlainEmitsIpPrimitive() {
        val entry = builder.dnsServerEntry("8.8.8.8", com.zenvyra.app.data.model.DnsMode.PLAIN)
        assertEquals("8.8.8.8", entry.jsonPrimitive.content)
    }

    private fun vlessOutbound() = buildJsonObject {
        put("tag", "node")
        put("protocol", "vless")
        put("settings", buildJsonObject { })
    }

    private fun tagsOf(config: String): List<String> =
        Json.parseToJsonElement(config).jsonObject["outbounds"]!!.jsonArray
            .map { it.jsonObject["tag"]!!.jsonPrimitive.content }

    @Test
    fun dohModeInterceptsPortFiftyThreeWithDnsOutbound() {
        val config = builder.build(
            profile, 2081, "https://1.1.1.1/dns-query", listOf(vlessOutbound()),
            dnsMode = com.zenvyra.app.data.model.DnsMode.DOH
        )
        assertTrue("zenvyra-dns" in tagsOf(config))
        val rules = Json.parseToJsonElement(config).jsonObject["routing"]!!
            .jsonObject["rules"]!!.jsonArray.map { it.jsonObject }
        assertTrue(rules.any {
            it["port"]?.jsonPrimitive?.content == "53" &&
                it["outboundTag"]!!.jsonPrimitive.content == "zenvyra-dns"
        })
    }

    @Test
    fun dohDnsRequestsAreInterceptedAndDefaultTrafficUsesProxyOutbound() {
        val config = builder.build(
            profile, 2081, "https://dns.example.net/dns-query", listOf(vlessOutbound()),
            dnsMode = com.zenvyra.app.data.model.DnsMode.DOH
        )
        val root = Json.parseToJsonElement(config).jsonObject
        val outbounds = root["outbounds"]!!.jsonArray.map { it.jsonObject }
        // Xray sends DNS-over-HTTPS requests through the first (proxy) outbound
        // unless an explicit routing rule overrides it.
        assertEquals("node", outbounds.first()["tag"]!!.jsonPrimitive.content)
        val dnsEntry = root["dns"]!!.jsonObject["servers"]!!.jsonArray.single().jsonObject
        assertEquals("https://dns.example.net/dns-query", dnsEntry["address"]!!.jsonPrimitive.content)
        val rules = root["routing"]!!.jsonObject["rules"]!!.jsonArray.map { it.jsonObject }
        assertTrue(rules.any {
            it["port"]?.jsonPrimitive?.content == "53" &&
                it["outboundTag"]!!.jsonPrimitive.content == "zenvyra-dns"
        })
    }

    @Test
    fun plainModeDoesNotInterceptDns() {
        val config = builder.build(profile, 2081, "1.1.1.1", listOf(vlessOutbound()))
        assertTrue("zenvyra-dns" !in tagsOf(config))
    }

    @Test
    fun lanShareIsOnlyAddedWithPasswordAndBlocksLanClients() {
        val without = builder.build(
            profile, 2081, "1.1.1.1", listOf(vlessOutbound()),
            lanShare = true, lanSharePassword = ""
        )
        assertEquals(1, Json.parseToJsonElement(without).jsonObject["inbounds"]!!.jsonArray.size)

        val with = builder.build(
            profile, 2081, "1.1.1.1", listOf(vlessOutbound()),
            lanShare = true, lanSharePort = 10808, lanSharePassword = "secret"
        )
        val root = Json.parseToJsonElement(with).jsonObject
        val inbounds = root["inbounds"]!!.jsonArray.map { it.jsonObject }
        assertEquals(2, inbounds.size)
        val lan = inbounds.first { it["tag"]!!.jsonPrimitive.content == "lan-socks-in" }
        assertEquals("password", lan["settings"]!!.jsonObject["auth"]!!.jsonPrimitive.content)
        val rules = root["routing"]!!.jsonObject["rules"]!!.jsonArray.map { it.jsonObject }
        assertTrue(rules.any { it["inboundTag"]?.jsonArray?.any { t -> t.jsonPrimitive.content == "lan-socks-in" } == true })
    }
}
