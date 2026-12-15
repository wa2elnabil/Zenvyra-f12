package com.zenvyra.app.ui.diagnose

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.zenvyra.app.data.model.ConnectionState
import com.zenvyra.app.core.CertFingerprint
import com.zenvyra.app.data.model.DnsMode
import com.zenvyra.app.data.model.PerAppMode
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.VpnSettings
import com.zenvyra.app.data.net.LatencyTester
import com.zenvyra.app.service.VpnController
import com.zenvyra.app.util.GeoIp
import com.zenvyra.app.util.TunAddresses
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL

/**
 * One-tap diagnostics: network, DNS, server reachability, TLS, proxy, exit IP, DNS path.
 *
 * Zenvyra itself is excluded from its own VPN, so direct requests made here never travel
 * through the tunnel. Anything about the tunnel (exit IP, health) therefore comes from the
 * VPN service, which probes through the tunnel's own SOCKS port.
 */
/** Live probes + configuration audits. Config notes are not packet-capture leak proofs. */
class DiagnoseRunner(
    private val context: Context,
    private val vpnController: VpnController,
    /** Real protocol-level test of a profile (latency in ms, or an error message). */
    private val httpProbe: suspend (ProxyProfile) -> Pair<Long?, String?>
) {
    private val latencyTester = LatencyTester()

    suspend fun run(
        profile: ProxyProfile?,
        settings: VpnSettings,
        onUpdate: (DiagnoseReport) -> Unit
    ): DiagnoseReport {
        val vpn = vpnController.status.value
        var report = DiagnoseReport(
            checks = listOf(
                // Stage 1 — Network
                DiagnoseCheck("network", "Stage 1 · Network connectivity"),
                DiagnoseCheck("dns", "Stage 1 · Phone DNS availability"),
                // Stage 2 — Server
                DiagnoseCheck("server", "Stage 2 · Server reachability"),
                DiagnoseCheck("tls", "Stage 2 · TLS certificate presentation"),
                // Stage 3 — Tunnel
                DiagnoseCheck("proxy", "Stage 3 · Proxy response"),
                DiagnoseCheck("exit", "Stage 3 · Exit IP"),
                // Stage 4 — Policy / leak posture
                DiagnoseCheck("ipv6", "Stage 4 · IPv6 routing policy"),
                DiagnoseCheck("kill-switch", "Stage 4 · Kill-switch configuration"),
                DiagnoseCheck("leak", "Stage 4 · DNS routing policy"),
                DiagnoseCheck("route", "Stage 4 · Active route policy")
            ),
            dnsMode = settings.dnsMode.name,
            profileName = profile?.name ?: vpn.profileName,
            profileEndpoint = profile?.endpoint ?: vpn.server,
            connected = vpn.state == ConnectionState.CONNECTED,
            appVersion = runCatching { com.zenvyra.app.BuildConfig.VERSION_NAME }.getOrNull(),
            xrayVersion = runCatching { com.zenvyra.app.BuildConfig.XRAY_VERSION }.getOrNull(),
            recentErrors = listOfNotNull(vpn.error).filter { it.isNotBlank() }
        )
        onUpdate(report)

        report = step(report, "network", onUpdate) { checkNetwork() }
        report = step(report, "dns", onUpdate) { checkDns(settings) }
        report = step(report, "server", onUpdate) {
            if (profile == null) CheckResult(CheckStatus.SKIPPED, "No server selected")
            else checkServer(profile)
        }
        report = step(report, "tls", onUpdate) {
            if (profile == null) CheckResult(CheckStatus.SKIPPED, "No server selected")
            else checkTls(profile)
        }
        report = step(report, "proxy", onUpdate) {
            if (profile == null) CheckResult(CheckStatus.SKIPPED, "No server selected")
            else checkProxy(profile)
        }
        var exit: ExitInfo? = null
        report = step(report, "exit", onUpdate) {
            val info = checkExit()
            exit = info
            info.result
        }
        // Set after step(): assigning inside the step lambda would be overwritten by its return value.
        report = report.copy(exitIp = exit?.ip, exitCountry = exit?.country)
        onUpdate(report)
        report = step(report, "ipv6", onUpdate) { checkIpv6Protection(settings) }
        report = step(report, "kill-switch", onUpdate) { checkKillSwitch(settings) }
        report = step(report, "leak", onUpdate) { checkDnsPath(settings) }
        val routeLabel = routePolicyLabel(settings)
        report = step(report, "route", onUpdate) {
            CheckResult(CheckStatus.PASS, routeLabel)
        }

        val samples = if (profile != null) sampleProxyLatency(profile) else emptyList()
        return report.copy(
            finishedAt = System.currentTimeMillis(),
            activeRoute = routeLabel,
            latencySamplesMs = samples
        ).also { onUpdate(it) }
    }

    private data class CheckResult(val status: CheckStatus, val detail: String)

    private suspend fun step(
        report: DiagnoseReport,
        id: String,
        onUpdate: (DiagnoseReport) -> Unit,
        block: suspend () -> CheckResult
    ): DiagnoseReport {
        var next = report.withCheck(id) { it.copy(status = CheckStatus.RUNNING, detail = "Running…") }
        onUpdate(next)
        val result = runCatching { block() }.getOrElse {
            CheckResult(CheckStatus.FAIL, it.message ?: "Unexpected error")
        }
        next = next.withCheck(id) { it.copy(status = result.status, detail = result.detail) }
        onUpdate(next)
        return next
    }

    private fun DiagnoseReport.withCheck(id: String, transform: (DiagnoseCheck) -> DiagnoseCheck): DiagnoseReport =
        copy(checks = checks.map { if (it.id == id) transform(it) else it })

    private fun checkNetwork(): CheckResult {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
            ?: return CheckResult(CheckStatus.FAIL, "No active network")
        val caps = cm.getNetworkCapabilities(network)
            ?: return CheckResult(CheckStatus.FAIL, "No network capabilities")
        val transports = buildList {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi‑Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
        }
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return CheckResult(
            if (validated) CheckStatus.PASS else CheckStatus.WARN,
            "Transports: ${transports.ifEmpty { listOf("unknown") }.joinToString(", ")}" +
                if (!validated) " • not validated" else ""
        )
    }

    /** The app resolves server names with the phone's normal DNS (outside the tunnel). */
    private suspend fun checkDns(settings: VpnSettings): CheckResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val addrs = runCatching { InetAddress.getAllByName("one.one.one.one") }.getOrNull()
        val ms = System.currentTimeMillis() - start
        val tunnelDns = if (settings.dnsMode == DnsMode.PLAIN) {
            "plain → ${settings.dns}"
        } else {
            "DoH → ${settings.dns}"
        }
        if (addrs.isNullOrEmpty()) {
            CheckResult(CheckStatus.FAIL, "Phone system DNS could not resolve one.one.one.one. This does not test the VPN resolver. Configured tunnel DNS: $tunnelDns")
        } else {
            CheckResult(
                CheckStatus.PASS,
                "Phone system DNS resolved one.one.one.one in $ms ms. This does not test the VPN resolver. Configured tunnel DNS: $tunnelDns"
            )
        }
    }

    private suspend fun checkServer(profile: ProxyProfile): CheckResult = withContext(Dispatchers.IO) {
        val ms = latencyTester.measure(profile.server, profile.port, timeoutMs = 3_000)
        if (ms == null) {
            CheckResult(CheckStatus.FAIL, "TCP connect to ${profile.server}:${profile.port} timed out")
        } else {
            CheckResult(CheckStatus.PASS, "TCP ${profile.server}:${profile.port} in $ms ms")
        }
    }

    private suspend fun checkTls(profile: ProxyProfile): CheckResult = withContext(Dispatchers.IO) {
        val security = profile.security?.lowercase()
        when {
            security == "reality" -> CheckResult(
                CheckStatus.SKIPPED,
                "REALITY borrows another site's TLS identity; there is no certificate to check"
            )
            security != "tls" -> CheckResult(
                CheckStatus.SKIPPED,
                "This server doesn't use TLS (security=${security ?: "none"})"
            )
            else -> {
                val sni = profile.customSni ?: profile.sni
                runCatching { CertFingerprint.probe(profile.server, profile.port, sni) }.fold(
                    onSuccess = { info ->
                        val expired = info.notAfterMillis < System.currentTimeMillis()
                        CheckResult(
                            CheckStatus.WARN,
                            "${info.protocol} in ${info.millis} ms • ${info.subject}" +
                                (if (expired) " • certificate expired" else "") +
                                " • sha256 ${info.sha256.take(16)}… • certificate was inspected without CA-chain or hostname validation; this is not proof of server identity."
                        )
                    },
                    onFailure = {
                        CheckResult(
                            CheckStatus.FAIL,
                            "Could not complete a TLS handshake to ${profile.server}:${profile.port}: ${it.message ?: it.javaClass.simpleName}"
                        )
                    }
                )
            }
        }
    }

    private suspend fun checkProxy(profile: ProxyProfile): CheckResult {
        val vpn = vpnController.status.value
        return when (vpn.state) {
            ConnectionState.CONNECTED -> if (vpn.profileId == profile.id || vpn.profileId == null) {
                CheckResult(
                    CheckStatus.PASS,
                    "Tunnel is up via ${vpn.profileName ?: profile.name}" +
                        if (vpn.exitIp == null) " (exit probe still pending)" else ""
                )
            } else {
                CheckResult(
                    CheckStatus.WARN,
                    "Connected through ${vpn.profileName ?: "another server"}, not the selected one"
                )
            }
            ConnectionState.CONNECTING, ConnectionState.DISCONNECTING -> CheckResult(
                CheckStatus.WARN,
                "Tunnel is ${vpn.state.name.lowercase()}"
            )
            ConnectionState.ERROR -> CheckResult(CheckStatus.FAIL, vpn.error ?: "Tunnel error")
            else -> {
                // Not connected: still exercise the real protocol path with a temporary core.
                val (ms, error) = httpProbe(profile)
                if (ms != null) {
                    CheckResult(CheckStatus.PASS, "Not connected; the core reached the internet through this server in $ms ms")
                } else {
                    CheckResult(
                        CheckStatus.FAIL,
                        "The core could not reach the internet through this server: ${error ?: "timeout"}"
                    )
                }
            }
        }
    }

    private data class ExitInfo(val result: CheckResult, val ip: String?, val country: String?)

    private fun countryName(code: String?): String? =
        code?.let { com.zenvyra.app.util.Countries.displayName(it) }

    private suspend fun checkExit(): ExitInfo = withContext(Dispatchers.IO) {
        val vpn = vpnController.status.value
        if (vpn.state == ConnectionState.CONNECTED) {
            // Measured by the VPN service through the tunnel itself.
            val ip = vpn.exitIp
            return@withContext if (ip != null) {
                ExitInfo(
                    CheckResult(CheckStatus.PASS, "Traffic exits at $ip" + (countryName(vpn.exitCountry)?.let { " ($it)" } ?: "")),
                    ip,
                    countryName(vpn.exitCountry)
                )
            } else {
                ExitInfo(CheckResult(CheckStatus.WARN, "Tunnel is up but the exit probe has not answered yet"), null, null)
            }
        }
        val ipv4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        val ipv6 = Regex("""^[0-9a-fA-F:]{2,45}$""")
        for (url in listOf("https://api.ipify.org", "https://checkip.amazonaws.com")) {
            val ip = runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    conn.inputStream.bufferedReader().readText().trim()
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()?.takeIf { ipv4.matches(it) || (it.count { c -> c == ':' } >= 2 && ipv6.matches(it)) }
            if (ip != null) {
                val country = if (ipv4.matches(ip)) countryName(GeoIp.lookup(context, ip)) else null
                return@withContext ExitInfo(
                    CheckResult(CheckStatus.PASS, "VPN is off; your direct IP is $ip" + (country?.let { " ($it)" } ?: "")),
                    ip,
                    country
                )
            }
        }
        ExitInfo(CheckResult(CheckStatus.FAIL, "Could not determine the public IP"), null, null)
    }

    /**
     * Audits the configured IPv6 TUN policy. This is not a live packet-level
     * leak test and therefore must never be reported as a security PASS.
     */
    private fun checkIpv6Protection(settings: VpnSettings): CheckResult {
        if (vpnController.status.value.state != ConnectionState.CONNECTED) {
            return CheckResult(CheckStatus.SKIPPED, "Connect first to inspect the active VPN routing policy")
        }
        val policy = if (settings.ipv6Enabled) {
            "The VPN captures ::/0 and tun2socks is configured to forward IPv6 through the tunnel."
        } else {
            "The VPN still captures ::/0, but tun2socks has no IPv6 tunnel address and drops captured IPv6 packets."
        }
        return if (settings.perAppMode == PerAppMode.OFF) {
            CheckResult(CheckStatus.WARN, "$policy This is a configuration audit only. It does not send IPv6 test traffic or prove that no packet can escape through every device/OEM path.")
        } else {
            CheckResult(CheckStatus.WARN, "$policy Per-app routing excludes some apps from this VPN. This is a configuration audit only, not a live leak test.")
        }
    }

    /** The app cannot read Android's user-controlled Always-on/lockdown state. */
    private fun checkKillSwitch(settings: VpnSettings): CheckResult {
        if (!settings.killSwitch) {
            return CheckResult(CheckStatus.WARN, "Zenvyra's app-level fallback is off. Android system lockdown may still protect traffic, but its state cannot be verified here.")
        }
        return CheckResult(
            CheckStatus.WARN,
            "App-level TUN retention is enabled for failures while the service remains alive. Android Always-on VPN + Block connections without VPN must be enabled manually; Android does not expose a reliable public API for Zenvyra to verify that state."
        )
    }

    /**
     * Describes where ordinary DNS queries go. Zenvyra is outside the tunnel,
     * so this reports the configured DNS path rather than claiming a live leak test.
     */
    private fun checkDnsPath(settings: VpnSettings): CheckResult {
        if (vpnController.status.value.state != ConnectionState.CONNECTED) {
            return CheckResult(CheckStatus.SKIPPED, "Connect first to describe the tunnel's DNS path")
        }
        val path = if (settings.dnsMode == DnsMode.PLAIN) {
            "Traditional DNS requests from apps routed through Zenvyra are sent through the tunnel to the configured plain resolver ${settings.dns}; the DNS query is not encrypted between the VPN exit and that resolver."
        } else {
            "Traditional DNS requests from apps routed through Zenvyra are intercepted by the core and resolved over DoH (${settings.dns}) through the server."
        }
        val notes = buildList {
            if (settings.perAppMode != PerAppMode.OFF) add("Apps excluded by per-app routing use their normal network and DNS.")
            if (!settings.killSwitch) add("App kill switch is off; traffic may use the normal network if the tunnel drops. Enable Android Always-on VPN and Block connections without VPN for stronger protection.")
            add("Apps using their own DoH/DoT over HTTPS/TLS may use a resolver different from this setting.")
        }
        return CheckResult(
            CheckStatus.WARN,
            (listOf(path) + notes + "This is a configuration description, not a live DNS leak test.").joinToString(" ")
        )
    }

    private fun routePolicyLabel(settings: VpnSettings): String {
        val mode = settings.routingMode.name
        val parts = mutableListOf<String>()
        parts += when (settings.routingMode) {
            com.zenvyra.app.data.model.RoutingMode.GLOBAL -> "default→proxy"
            com.zenvyra.app.data.model.RoutingMode.BYPASS_LAN -> "LAN→direct, else→proxy"
            com.zenvyra.app.data.model.RoutingMode.BYPASS_LAN_CN -> "LAN/CN→direct, else→proxy"
            com.zenvyra.app.data.model.RoutingMode.BLOCK_ADS -> "ads→block, else→proxy"
            com.zenvyra.app.data.model.RoutingMode.CUSTOM -> "custom rules, else→proxy"
        }
        if (settings.blockWebRtcStun) parts += "STUN→block"
        if (settings.splitDnsEnabled) parts += "split-DNS"
        return parts.joinToString(" · ")
    }

    private suspend fun sampleProxyLatency(profile: ProxyProfile): List<Long> =
        withContext(Dispatchers.IO) {
            val out = ArrayList<Long>(3)
            repeat(3) {
                val (ms, _) = runCatching { httpProbe(profile) }.getOrDefault(null to null)
                if (ms != null && ms > 0) out += ms
            }
            out
        }

}
