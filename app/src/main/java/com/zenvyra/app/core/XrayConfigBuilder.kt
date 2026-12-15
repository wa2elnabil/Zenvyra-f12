package com.zenvyra.app.core

import com.zenvyra.app.data.model.DnsMode
import com.zenvyra.app.data.model.RoutingMode
import com.zenvyra.app.data.model.ProxyProfile
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URI

/**
 * Builds a complete Xray configuration around the protocol outbound emitted by
 * libXray's share-link converter.
 *
 * The SOCKS inbound is intentionally bound to loopback and accepts UDP so that
 * hev-socks5-tunnel can relay both TCP and QUIC-based Hysteria2 traffic.
 */
class XrayConfigBuilder {

    private companion object {
        const val FRAGMENT_TAG = "zenvyra-fragment"
        const val DNS_TAG = "zenvyra-dns"
        const val LAN_TAG = "lan-socks-in"
        val LAN_CIDRS = listOf(
            "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8",
            "169.254.0.0/16", "100.64.0.0/10", "fc00::/7", "fe80::/10"
        )
    }

    fun build(
        profile: ProxyProfile,
        socksPort: Int,
        dns: String,
        convertedOutbounds: List<JsonObject>,
        bypassLan: Boolean = false,
        fragment: Boolean = false,
        logLevel: String = "warning",
        logPath: String? = null,
        dnsMode: DnsMode = DnsMode.PLAIN,
        lanShare: Boolean = false,
        lanSharePort: Int = 10808,
        lanSharePassword: String = "",
        routingMode: RoutingMode = RoutingMode.GLOBAL,
        customRoutingRules: String = "",
        geoAssetsReady: Boolean = false,
        splitDnsEnabled: Boolean = false,
        domesticDns: String = "223.5.5.5",
        blockWebRtcStun: Boolean = false
    ): String {
        require(socksPort in 1..65535) { "Invalid SOCKS port" }
        require(convertedOutbounds.isNotEmpty()) { "No Xray outbound was generated" }

        val outbounds = normalizedOutbounds(convertedOutbounds).let { list ->
            if (fragment) list.map { withFragmentDialer(it) } else list
        }
        val usedOutboundTags = outbounds.mapNotNull { it.tagOrNull() }.toSet()
        val proxyTag = outbounds.firstOrNull()?.tagOrNull()?.takeIf { it.isNotBlank() } ?: "proxy"
        val directTag = uniqueTag("direct", usedOutboundTags)
        val blockTag = uniqueTag("block", usedOutboundTags + directTag)

        val fragmentOutbounds = if (fragment) {
            listOf(buildJsonObject {
                put("tag", FRAGMENT_TAG)
                put("protocol", "freedom")
                putJsonObject("settings") {
                    putJsonObject("fragment") {
                        put("packets", "tlshello")
                        put("length", "100-200")
                        put("interval", "10-20")
                    }
                }
            })
        } else {
            emptyList()
        }

        // Encrypted DNS only matters if apps' port-53 queries actually reach Xray's DNS module.
        val interceptDns = dnsMode != DnsMode.PLAIN
        val dnsOutbounds = if (interceptDns) {
            listOf(buildJsonObject {
                put("tag", DNS_TAG)
                put("protocol", "dns")
                put("settings", buildJsonObject { })
            })
        } else {
            emptyList()
        }

        val allOutbounds = outbounds + fragmentOutbounds + dnsOutbounds + listOf(
            buildJsonObject {
                put("tag", directTag)
                put("protocol", "freedom")
                put("settings", buildJsonObject { })
            },
            buildJsonObject {
                put("tag", blockTag)
                put("protocol", "blackhole")
                put("settings", buildJsonObject { })
            }
        )

        val root = buildJsonObject {
            putJsonObject("log") {
                put("loglevel", logLevel)
                if (logPath != null) {
                    put("access", "none")
                    put("error", logPath)
                }
            }
            putJsonObject("dns") {
                put("queryStrategy", "UseIP")
                putJsonArray("servers") {
                    if (splitDnsEnabled && geoAssetsReady) {
                        // Domestic domains → plain resolver (not through DoH).
                        add(
                            buildJsonObject {
                                put("address", domesticDns.trim().ifBlank { "223.5.5.5" })
                                put("domains", buildJsonArray {
                                    add(JsonPrimitive("geosite:cn"))
                                })
                                put("expectIPs", buildJsonArray {
                                    add(JsonPrimitive("geoip:cn"))
                                })
                            }
                        )
                    }
                    add(dnsServerEntry(dns, dnsMode))
                }
            }
            putJsonArray("inbounds") {
                add(buildJsonObject {
                    put("tag", "socks-in")
                    put("listen", "127.0.0.1")
                    put("port", socksPort)
                    put("protocol", "socks")
                    putJsonObject("settings") {
                        put("auth", "noauth")
                        put("udp", true)
                    }
                    putJsonObject("sniffing") {
                        put("enabled", true)
                        put("destOverride", buildJsonArray {
                            add(kotlinx.serialization.json.JsonPrimitive("http"))
                            add(kotlinx.serialization.json.JsonPrimitive("tls"))
                            add(kotlinx.serialization.json.JsonPrimitive("quic"))
                        })
                    }
                })
                // LAN share is never exposed without password auth. Blank password = inbound omitted.
                if (lanShare && lanSharePassword.isNotBlank()) {
                    add(buildJsonObject {
                        put("tag", LAN_TAG)
                        put("listen", "0.0.0.0")
                        put("port", lanSharePort)
                        put("protocol", "socks")
                        putJsonObject("settings") {
                            put("auth", "password")
                            putJsonArray("accounts") {
                                add(buildJsonObject {
                                    put("user", "zenvyra")
                                    put("pass", lanSharePassword)
                                })
                            }
                            put("udp", false)
                        }
                        putJsonObject("sniffing") {
                            put("enabled", true)
                            put("destOverride", buildJsonArray {
                                add(kotlinx.serialization.json.JsonPrimitive("http"))
                                add(kotlinx.serialization.json.JsonPrimitive("tls"))
                            })
                        }
                    })
                }
            }
            put("outbounds", JsonArray(allOutbounds))
            putJsonObject("routing") {
                val useGeo = geoAssetsReady && routingMode in setOf(
                    RoutingMode.BYPASS_LAN_CN,
                    RoutingMode.BLOCK_ADS,
                    RoutingMode.CUSTOM
                )
                put("domainStrategy", if (useGeo) "IPIfNonMatch" else "AsIs")
                put("rules", JsonArray(buildList {
                    // LAN-share clients must never reach this phone's own network.
                    if (lanShare && lanSharePassword.isNotBlank()) add(lanClientBlockRule(blockTag))
                    if (interceptDns) add(dnsRule())
                    addAll(
                        routingRules(
                            mode = routingMode,
                            bypassLan = bypassLan,
                            customRules = customRoutingRules,
                            geoAssetsReady = geoAssetsReady,
                            directTag = directTag,
                            blockTag = blockTag,
                            proxyTag = proxyTag,
                            blockWebRtcStun = blockWebRtcStun
                        )
                    )
                }))
            }
        }
        return root.toString()
    }


    /**
     * Builds the Xray DNS server entry for plain DNS or DoH. Legacy DoT is rejected after settings migration.
     * Accepts a resolver hostname/IP for plain DNS or an HTTPS endpoint for DoH.
     */
    fun dnsServerEntry(dns: String, mode: DnsMode): JsonElement {
        val trimmed = dns.trim().ifBlank {
            when (mode) {
                DnsMode.PLAIN -> "1.1.1.1"
                DnsMode.DOH -> "https://1.1.1.1/dns-query"
                DnsMode.DOT -> "tls://1.1.1.1"
            }
        }
        return when (mode) {
            DnsMode.PLAIN -> {
                require(!trimmed.contains("://") && !trimmed.any(Char::isWhitespace)) {
                    "Standard DNS requires a resolver hostname or IP address, not a URL"
                }
                JsonPrimitive(trimmed)
            }
            DnsMode.DOH -> {
                val address = if (trimmed.startsWith("https://", ignoreCase = true)) {
                    trimmed
                } else {
                    require(!trimmed.contains("://")) {
                        "DNS-over-HTTPS requires an https:// endpoint"
                    }
                    "https://$trimmed/dns-query"
                }
                val uri = runCatching { URI(address) }.getOrElse {
                    throw IllegalArgumentException("Invalid DNS-over-HTTPS endpoint", it)
                }
                require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                    "DNS-over-HTTPS endpoint must be a valid HTTPS URL with a host"
                }
                require(uri.userInfo == null && uri.fragment == null) {
                    "DNS-over-HTTPS endpoint must not contain credentials or a fragment"
                }
                buildJsonObject { put("address", uri.toASCIIString()) }
            }
            // Retained only to deserialize older settings. normalized() migrates
            // saved DOT values to DoH; new configurations must never silently downgrade.
            DnsMode.DOT -> throw IllegalArgumentException(
                "DNS-over-TLS is not supported by this Xray build; select DNS-over-HTTPS"
            )
        }
    }

    /**
     * Minimal config used by the real-latency tester. libXray's `pingBatch`
     * only reads `outbounds`; no inbound or TUN is created.
     */
    fun buildOutboundsOnly(convertedOutbounds: List<JsonObject>): String {
        require(convertedOutbounds.isNotEmpty()) { "No Xray outbound was generated" }
        return buildJsonObject {
            put("outbounds", JsonArray(normalizedOutbounds(convertedOutbounds)))
        }.toString()
    }

    private fun normalizedOutbounds(convertedOutbounds: List<JsonObject>): List<JsonObject> {
        val usedTags = convertedOutbounds.mapNotNull { it.tagOrNull() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        var proxyIndex = 0
        return convertedOutbounds.map { outbound ->
            val tag = outbound.tagOrNull()
                ?: run {
                    var candidate = if (proxyIndex == 0) "proxy" else "proxy-${proxyIndex + 1}"
                    while (candidate in usedTags) candidate += "-x"
                    usedTags += candidate
                    candidate
                }
            proxyIndex++
            JsonObject(outbound + ("tag" to JsonPrimitive(tag)))
        }
    }

    private fun dnsRule(): JsonObject = buildJsonObject {
        put("type", "field")
        put("port", "53")
        put("outboundTag", DNS_TAG)
    }

    private fun lanClientBlockRule(blockTag: String): JsonObject = buildJsonObject {
        put("type", "field")
        put("inboundTag", buildJsonArray { add(JsonPrimitive(LAN_TAG)) })
        put("ip", buildJsonArray { LAN_CIDRS.forEach { add(JsonPrimitive(it)) } })
        put("outboundTag", blockTag)
    }

    /** Routes the proxy's TLS handshake through a fragmenting freedom outbound. */
    private fun withFragmentDialer(outbound: JsonObject): JsonObject {
        val stream = outbound["streamSettings"] as? JsonObject ?: return outbound
        val security = (stream["security"] as? JsonPrimitive)?.contentOrNull
        if (security != "tls" && security != "reality") return outbound
        val sockopt = stream["sockopt"] as? JsonObject ?: JsonObject(emptyMap())
        val newSockopt = JsonObject(sockopt + ("dialerProxy" to JsonPrimitive(FRAGMENT_TAG)))
        val newStream = JsonObject(stream + ("sockopt" to newSockopt))
        return JsonObject(outbound + ("streamSettings" to newStream))
    }

    /** Private ranges as explicit CIDRs, so no geoip.dat is needed. */

    private fun routingRules(
        mode: RoutingMode,
        bypassLan: Boolean,
        customRules: String,
        geoAssetsReady: Boolean,
        directTag: String,
        blockTag: String,
        proxyTag: String,
        blockWebRtcStun: Boolean = false
    ): List<JsonObject> {
        val rules = ArrayList<JsonObject>()
        val lanNeeded = bypassLan || mode == RoutingMode.BYPASS_LAN || mode == RoutingMode.BYPASS_LAN_CN
        if (lanNeeded) {
            rules += lanRule(directTag)
            if (geoAssetsReady) {
                rules += geoIpRule("private", directTag)
            }
        }
        when (mode) {
            RoutingMode.GLOBAL, RoutingMode.BYPASS_LAN -> Unit
            RoutingMode.BYPASS_LAN_CN -> {
                if (geoAssetsReady) {
                    rules += geoSiteRule("cn", directTag)
                    rules += geoIpRule("cn", directTag)
                }
            }
            RoutingMode.BLOCK_ADS -> {
                if (geoAssetsReady) {
                    rules += geoSiteRule("category-ads-all", blockTag)
                }
            }
            RoutingMode.CUSTOM -> Unit
        }
        rules += parseCustomRules(customRules, directTag, blockTag, proxyTag)
        if (blockWebRtcStun) {
            rules += domainRule(
                listOf(
                    "domain:stun.l.google.com",
                    "domain:stun1.l.google.com",
                    "domain:stun2.l.google.com",
                    "domain:stun3.l.google.com",
                    "domain:stun4.l.google.com",
                    "domain:global.stun.twilio.com",
                    "domain:stun.cloudflare.com",
                    "domain:stun.services.mozilla.com"
                ),
                blockTag
            )
        }
        return rules
    }

    private fun parseCustomRules(
        text: String,
        directTag: String,
        blockTag: String,
        proxyTag: String
    ): List<JsonObject> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<JsonObject>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split('>', limit = 2).map { it.trim() }
            if (parts.size != 2) return@forEach
            val matcher = parts[0]
            val target = when (parts[1].lowercase()) {
                "direct", "freedom" -> directTag
                "block", "blackhole", "reject" -> blockTag
                "proxy" -> proxyTag
                else -> return@forEach
            }
            when {
                matcher.startsWith("domain:", true) ->
                    out += domainRule(listOf("domain:" + matcher.substringAfter(':')), target)
                matcher.startsWith("full:", true) ->
                    out += domainRule(listOf("full:" + matcher.substringAfter(':')), target)
                matcher.startsWith("regexp:", true) ->
                    out += domainRule(listOf("regexp:" + matcher.substringAfter(':')), target)
                matcher.startsWith("geosite:", true) ->
                    out += domainRule(listOf("geosite:" + matcher.substringAfter(':')), target)
                matcher.startsWith("geoip:", true) ->
                    out += geoIpRule(matcher.substringAfter(':'), target)
                matcher.startsWith("ip:", true) ->
                    out += ipRule(listOf(matcher.substringAfter(':')), target)
                else ->
                    out += domainRule(listOf("domain:$matcher"), target)
            }
        }
        return out
    }

    private fun domainRule(domains: List<String>, outboundTag: String): JsonObject = buildJsonObject {
        put("type", "field")
        put("domain", buildJsonArray { domains.forEach { add(JsonPrimitive(it)) } })
        put("outboundTag", outboundTag)
    }

    private fun geoSiteRule(code: String, outboundTag: String): JsonObject =
        domainRule(listOf("geosite:$code"), outboundTag)

    private fun geoIpRule(code: String, outboundTag: String): JsonObject = buildJsonObject {
        put("type", "field")
        put("ip", buildJsonArray { add(JsonPrimitive("geoip:$code")) })
        put("outboundTag", outboundTag)
    }

    private fun ipRule(cidrs: List<String>, outboundTag: String): JsonObject = buildJsonObject {
        put("type", "field")
        put("ip", buildJsonArray { cidrs.forEach { add(JsonPrimitive(it)) } })
        put("outboundTag", outboundTag)
    }

    private fun lanRule(directTag: String): JsonObject = buildJsonObject {
        put("type", "field")
        put("ip", buildJsonArray {
            LAN_CIDRS.forEach { add(JsonPrimitive(it)) }
        })
        put("outboundTag", directTag)
    }

    private fun JsonObject.tagOrNull(): String? =
        (this["tag"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun uniqueTag(base: String, existing: Set<String>): String {
        if (base !in existing) return base
        var index = 2
        while ("$base-$index" in existing) index++
        return "$base-$index"
    }
}
