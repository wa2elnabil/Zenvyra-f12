package com.zenvyra.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class PerAppMode {
    OFF,
    ALLOW,
    DISALLOW
}

@Serializable
enum class ThemeMode {
    AMOLED,
    DARK,
    LIGHT,
    MEDIEVAL,
    SCI_FI,
    STEAMPUNK,
    CYBERPUNK
}

/** How domain/IP traffic is split between proxy, direct, and block. */
@Serializable
enum class RoutingMode {
    /** Everything through the proxy (except optional LAN bypass). */
    GLOBAL,
    /** Private/LAN ranges go direct; everything else through the proxy. */
    BYPASS_LAN,
    /** LAN + Chinese mainland (geoip:cn / geosite:cn) go direct. Needs geo assets. */
    BYPASS_LAN_CN,
    /** Block common ad domains (geosite:category-ads-all) then proxy the rest. Needs geosite. */
    BLOCK_ADS,
    /** User-defined domain/IP rules, then proxy. */
    CUSTOM
}

/** How the core resolves DNS for tunnel traffic. */
@Serializable
enum class DnsMode {
    /** Classic UDP/TCP DNS to an IP (e.g. 1.1.1.1). */
    PLAIN,
    /** DNS-over-HTTPS (e.g. https://1.1.1.1/dns-query). */
    DOH,
    /** DNS-over-TLS (e.g. tls://1.1.1.1). */
    DOT
}

@Serializable
data class VpnSettings(
    val dns: String = "1.1.1.1",
    /** Resolution mode for [dns]. Defaults to plain IP DNS. */
    val dnsMode: DnsMode = DnsMode.DOH,
    val mtu: Int = 1500,
    val ipv4Address: String = "10.255.0.2",
    val ipv6Enabled: Boolean = true,
    val perAppMode: PerAppMode = PerAppMode.OFF,
    val perAppPackages: List<String> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.AMOLED,
    val notificationUpdates: Boolean = true,
    /** Send private/LAN ranges directly instead of through the proxy. */
    val bypassLan: Boolean = false,
    /** After starting, push a real request through the proxy and fail loudly if it breaks. */
    val verifyOnConnect: Boolean = true,
    /** Profiles list sort: MANUAL, COUNTRY, PROTOCOL, TCP or LATENCY. */
    val profileSortMode: String = "COUNTRY",
    /** Rebuild the tunnel when the phone switches networks (Wi-Fi <-> mobile data). */
    val reconnectOnNetworkChange: Boolean = true,
    /**
     * On network change, test saved candidates through the real proxy path and reconnect
     * to the fastest successful candidate; TCP reachability alone is never sufficient.
     */
    val qualityRecheckOnNetworkChange: Boolean = true,
    /** Split the TLS hello into small pieces to get past DPI filters. */
    val tlsFragment: Boolean = false,
    /** Hours between automatic subscription refreshes; 0 = off. */
    val autoUpdateHours: Int = 0,
    /** Country filter (ISO code, "??" = unknown, "" = all) shared by Home and Profiles. */
    val profileFilterCountry: String = "",
    /** Protocol filter (ProxyProtocol name, "" = all) shared by Home and Profiles. */
    val profileFilterProtocol: String = "",
    /** Country Home connects to (ISO code). Empty means a random country is chosen. */
    val homeCountry: String = "",
    /** True while Home uses the default random-country policy; false after a manual country choice. */
    val homeCountryRandom: Boolean = homeCountry.isBlank(),
    /** When true, Home Connect measures eligible servers in [homeCountry] and ranks by proxy latency before connecting. Default false = connect to the selected/pinned server only. */
    val smartConnectEnabled: Boolean = false,
    val postUpdateTest: Boolean = false,
    val postUpdateRemoveDead: Boolean = false,
    val postUpdateSort: Boolean = false,
    val xrayLogLevel: String = "warning",
    val clipboardDetection: Boolean = true,
    /** When true, keep the VPN interface up and drop traffic if the tunnel fails while Zenvyra’s service is still running. Pair with Android Always-on VPN for reboot coverage. */
    val killSwitch: Boolean = true,
    /** While connected, probe exit path and fail over to the next-best candidate. */
    val autoFailover: Boolean = true,
    /** Expose a LAN SOCKS port so other devices can use this phone as a proxy. */
    val lanShare: Boolean = false,
    /** Port for [lanShare] SOCKS (bound on 0.0.0.0). */
    val lanSharePort: Int = 10808,
    /** Collapse identical servers across subscriptions on import/update. */
    val dedupeAcrossSubscriptions: Boolean = true,
    /** Password for the LAN SOCKS share (user is always "zenvyra"); generated when sharing is turned on. */
    val lanSharePassword: String = "",
    /** Explicit pin from Servers. When set, Connect and Smart Connect prefer this profile over ranking. */
    val pinnedProfileId: String = "",
    /** One-time “you’re connected” tip has been dismissed. */
    val hideFirstConnectTip: Boolean = false,
    /** Settings intro card dismissed for good. */
    val hideSettingsIntro: Boolean = false,
    /** Domain/IP routing preset applied inside Xray. */
    val routingMode: RoutingMode = RoutingMode.GLOBAL,
    /**
     * Custom rules when [routingMode] is CUSTOM (or always appended after presets).
     * One per line: `domain:example.com>direct`, `full:ads.example>block`,
     * `geosite:google>proxy`, `geoip:private>direct`, `ip:1.2.3.4/32>direct`.
     */
    val customRoutingRules: String = "",
    /** Prefer geo rules that need geoip.dat / geosite.dat when assets are present. */
    val useGeoAssets: Boolean = true,
    /**
     * Split DNS: resolve domestic (geosite:cn) via [domesticDns] in the clear,
     * everything else via the primary [dns]/[dnsMode] path (usually DoH).
     * Requires geosite.dat for accurate domain lists.
     */
    val splitDnsEnabled: Boolean = false,
    /** Plain DNS resolver used for domestic domains when [splitDnsEnabled] is on. */
    val domesticDns: String = "223.5.5.5",
    /**
     * Block well-known STUN / WebRTC discovery hosts through Xray routing.
     * Browsers may still use non-tunneled paths when the system allows; pair with
     * per-app VPN and IPv6 policy for stronger protection.
     */
    val blockWebRtcStun: Boolean = false,
    /** Warn in the UI when a selected server allows insecure TLS without a cert pin. */
    val warnInsecureTls: Boolean = true
) {
    fun normalized(): VpnSettings {
        val safeMtu = mtu.coerceIn(1280, 9000)
        // Xray has no DNS-over-TLS; older saved DOT settings are upgraded to DoH.
        val effectiveMode = if (dnsMode == DnsMode.DOT) DnsMode.DOH else dnsMode
        val safeDns = dns.trim().let { if (dnsMode == DnsMode.DOT) it.removePrefix("tls://") else it }
            .ifBlank { defaultDnsFor(effectiveMode) }
        val safeIp = ipv4Address.trim().ifBlank { "10.255.0.2" }
        val safeLanPort = lanSharePort.coerceIn(1024, 65535)
        return copy(
            mtu = safeMtu,
            dnsMode = effectiveMode,
            dns = safeDns,
            ipv4Address = safeIp,
            lanSharePort = safeLanPort,
            perAppPackages = perAppPackages.distinct()
        )
    }

    companion object {
        fun defaultDnsFor(mode: DnsMode): String = when (mode) {
            DnsMode.PLAIN -> "1.1.1.1"
            DnsMode.DOH -> "https://1.1.1.1/dns-query"
            DnsMode.DOT -> "https://1.1.1.1/dns-query"
        }
    }
}
