package com.zenvyra.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.zenvyra.app.BuildConfig
import com.zenvyra.app.data.model.PerAppMode
import com.zenvyra.app.data.model.ThemeMode
import com.zenvyra.app.data.model.DnsMode
import com.zenvyra.app.data.model.RoutingMode
import com.zenvyra.app.data.model.VpnSettings
import com.zenvyra.app.ui.components.ScreenHeader
import com.zenvyra.app.ui.components.SectionCard
import com.zenvyra.app.ui.theme.ElectricCyan

@Composable
fun SettingsScreen(
    settings: VpnSettings,
    onUpdate: (VpnSettings) -> Unit,
    onManageApps: () -> Unit,
    onReset: () -> Unit,
    onExportBackup: (android.net.Uri) -> Unit,
    onImportBackup: (android.net.Uri) -> Unit,
    onOpenLogs: () -> Unit,
    subscriptionCount: Int = 0,
    subscriptionUpdatedAt: Long = 0L,
    onOpenSubscriptions: () -> Unit = {},
    onOpenDiagnose: () -> Unit = {},
    onUpdateCountryDatabase: () -> Unit = {},
    geoAssetSummary: String = "Not downloaded",
    onDownloadGeoAssets: () -> Unit = {},
    onDeleteGeoAssets: () -> Unit = {},
    onRunSubscriptionPipeline: () -> Unit = {}
) {
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportBackup(uri) }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportBackup(uri) }
    var showDnsDialog by remember { mutableStateOf(false) }
    var showDomesticDnsDialog by remember { mutableStateOf(false) }
    var showDnsModeDialog by remember { mutableStateOf(false) }
    var showMtuDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var showRoutingDialog by remember { mutableStateOf(false) }
    var showCustomRulesDialog by remember { mutableStateOf(false) }
    var customRulesDraft by remember { mutableStateOf(settings.customRoutingRules) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = "Settings", subtitle = "Simple controls for how Zenvyra connects")
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 4.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!settings.hideSettingsIntro) {
            item {
                SectionCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingIcon(Icons.Rounded.Info)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("New to these settings?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(3.dp))
                            Text("Defaults are fine. Change something only if you need to.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.IconButton(
                            onClick = { onUpdate(settings.copy(hideSettingsIntro = true)) }
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                        }
                    }
                }
            }
            }
            item {
                SectionLabel("YOUR SERVERS", "Subscriptions, and what happens after they update.")
                SectionCard {
                    Surface(
                        onClick = onOpenSubscriptions,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingIcon(Icons.Rounded.CloudDownload)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Subscriptions",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (subscriptionCount == 0) "Import a list of servers"
                                    else buildString {
                                        append(subscriptionCount)
                                        append(if (subscriptionCount == 1) " subscription" else " subscriptions")
                                        if (subscriptionUpdatedAt > 0L) {
                                            append(" · updated ")
                                            append(com.zenvyra.app.util.Format.relativeTime(subscriptionUpdatedAt))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Check your providers for updated server lists.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Off", 6 to "6 h", 12 to "12 h", 24 to "24 h").forEach { (hours, label) ->
                            FilterChip(
                                selected = settings.autoUpdateHours == hours,
                                onClick = { onUpdate(settings.copy(autoUpdateHours = hours)) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SettingSwitch(
                        icon = Icons.Rounded.Speed,
                        title = "Test servers after refresh",
                        subtitle = "Optional. Runs only after a subscription refresh, not on first import. Large lists can take several minutes.",
                        checked = settings.postUpdateTest,
                        onCheckedChange = { onUpdate(settings.copy(postUpdateTest = it)) }
                    )
                    if (settings.postUpdateTest) {
                        SettingDivider()
                        SettingSwitch(
                            icon = Icons.Rounded.NetworkCheck,
                            title = "Remove repeatedly unavailable servers",
                            subtitle = "Removes a server only after two failed checks at least 30 minutes apart. The connected server is protected.",
                            checked = settings.postUpdateRemoveDead,
                            onCheckedChange = { onUpdate(settings.copy(postUpdateRemoveDead = it)) }
                        )
                        SettingDivider()
                        SettingSwitch(
                            icon = Icons.Rounded.Speed,
                            title = "Sort by response time",
                            subtitle = "Sorts by response time, not download speed.",
                            checked = settings.postUpdateSort,
                            onCheckedChange = { onUpdate(settings.copy(postUpdateSort = it)) }
                        )
                    }

                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.Refresh,
                        title = "Update subscriptions now",
                        subtitle = "Fetch → test → prune → sort for every URL subscription (uses saved headers)",
                        onClick = onRunSubscriptionPipeline
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.CloudDownload,
                        title = "Update country database",
                        subtitle = "Downloads this month’s DB-IP Lite map (CC BY 4.0, db-ip.com). Everyday detection uses this file. Only “Re-check countries online” uses the internet.",
                        onClick = onUpdateCountryDatabase
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Language,
                        title = "Detect links in the clipboard",
                        subtitle = "Offers to import a copied server link when you open Zenvyra.",
                        checked = settings.clipboardDetection,
                        onCheckedChange = { onUpdate(settings.copy(clipboardDetection = it)) }
                    )
                }
            }

            item {
                SectionLabel("CONNECTION", "DNS, tunnel behaviour, and what happens when the network changes.")
                SectionCard {
                    SettingRow(
                        icon = Icons.Rounded.Dns,
                        title = "DNS protection",
                        subtitle = when (settings.dnsMode) {
                            DnsMode.PLAIN -> "Selected resolver • DNS is not encrypted to the resolver"
                            DnsMode.DOH -> "DNS-over-HTTPS • port-53 lookups use your selected provider"
                            DnsMode.DOT -> "Migrated to DNS-over-HTTPS"
                        },
                        onClick = { showDnsModeDialog = true }
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.Dns,
                        title = "DNS provider",
                        subtitle = settings.dns,
                        onClick = { showDnsDialog = true }
                    )

                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Dns,
                        title = "Split DNS (domestic direct)",
                        subtitle = if (settings.splitDnsEnabled) {
                            "geosite:cn uses ${settings.domesticDns}; other domains use your DoH/DNS setting. Needs Geo files."
                        } else {
                            "Off — all DNS uses the primary resolver. Enable for China direct + DoH abroad."
                        },
                        checked = settings.splitDnsEnabled,
                        onCheckedChange = { onUpdate(settings.copy(splitDnsEnabled = it)) }
                    )
                    if (settings.splitDnsEnabled) {
                        SettingDivider()
                        SettingRow(
                            icon = Icons.Rounded.Dns,
                            title = "Domestic DNS",
                            subtitle = settings.domesticDns,
                            onClick = { showDomesticDnsDialog = true }
                        )
                    }
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Security,
                        title = "Block WebRTC STUN hosts",
                        subtitle = "Blocks common STUN domains used for WebRTC discovery. Not a full browser WebRTC kill switch.",
                        checked = settings.blockWebRtcStun,
                        onCheckedChange = { onUpdate(settings.copy(blockWebRtcStun = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Lock,
                        title = "Warn on insecure TLS links",
                        subtitle = "Highlight servers that skip certificate verification without a SHA-256 pin.",
                        checked = settings.warnInsecureTls,
                        onCheckedChange = { onUpdate(settings.copy(warnInsecureTls = it)) }
                    )

                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.AltRoute,
                        title = "Traffic routing",
                        subtitle = when (settings.routingMode) {
                            RoutingMode.GLOBAL -> "All traffic through the proxy"
                            RoutingMode.BYPASS_LAN -> "LAN / private ranges go direct"
                            RoutingMode.BYPASS_LAN_CN -> "LAN + China (geo) go direct · needs geo files"
                            RoutingMode.BLOCK_ADS -> "Block ads (geosite) · needs geo files"
                            RoutingMode.CUSTOM -> "Custom domain / IP rules"
                        },
                        onClick = { showRoutingDialog = true }
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.CloudDownload,
                        title = "GeoIP / Geosite files",
                        subtitle = geoAssetSummary,
                        onClick = onDownloadGeoAssets
                    )
                    if (settings.routingMode == RoutingMode.CUSTOM || settings.customRoutingRules.isNotBlank()) {
                        SettingDivider()
                        SettingRow(
                            icon = Icons.Rounded.Info,
                            title = "Custom routing rules",
                            subtitle = if (settings.customRoutingRules.isBlank()) {
                                "None · domain:example.com>direct"
                            } else {
                                "${settings.customRoutingRules.lineSequence().count { it.trim().isNotEmpty() && !it.trim().startsWith("#") }} rule(s)"
                            },
                            onClick = {
                                customRulesDraft = settings.customRoutingRules
                                showCustomRulesDialog = true
                            }
                        )
                    }

                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        title = if (showAdvanced) "Hide advanced connection options" else "Advanced connection options",
                        subtitle = if (showAdvanced) "Tap to collapse" else "MTU, IPv6, network change, failover, kill switch, and more",
                        onClick = { showAdvanced = !showAdvanced }
                    )
                    if (showAdvanced) {
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.Speed,
                        title = "Packet size (MTU)",
                        subtitle = "${settings.mtu} bytes · keep the default unless you have connection issues",
                        onClick = { showMtuDialog = true }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.NetworkCheck,
                        title = "Route IPv6 through VPN",
                        subtitle = if (settings.ipv6Enabled) {
                            "IPv6 is captured by the VPN and sent through the tunnel. If the proxy path cannot carry IPv6, IPv6 connections may fail."
                        } else {
                            "IPv6 is captured by the VPN interface and dropped rather than intentionally sent over the normal network. This is a routing policy, not a device-wide leak test."
                        },
                        checked = settings.ipv6Enabled,
                        onCheckedChange = { onUpdate(settings.copy(ipv6Enabled = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Show speeds in the notification",
                        subtitle = "Shows live upload and download speeds in the VPN notification.",
                        checked = settings.notificationUpdates,
                        onCheckedChange = { onUpdate(settings.copy(notificationUpdates = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.NetworkCheck,
                        title = "Reconnect on network change",
                        subtitle = "Reconnects when you switch between Wi-Fi and mobile data.",
                        checked = settings.reconnectOnNetworkChange,
                        onCheckedChange = { onUpdate(settings.copy(reconnectOnNetworkChange = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Speed,
                        title = "Re-test servers after network change",
                        subtitle = if (settings.reconnectOnNetworkChange) {
                            "Tests a balanced set of saved servers through the proxy, including Hysteria2, then reconnects to the fastest successful result. If none pass, keeps the current server."
                        } else {
                            "Takes effect only when Reconnect on network change is enabled. Uses real response tests, including Hysteria2."
                        },
                        checked = settings.qualityRecheckOnNetworkChange,
                        onCheckedChange = { onUpdate(settings.copy(qualityRecheckOnNetworkChange = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Refresh,
                        title = "Automatically switch if a server fails",
                        subtitle = "Tries another server if the current one stops working.",
                        checked = settings.autoFailover,
                        onCheckedChange = { onUpdate(settings.copy(autoFailover = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Security,
                        title = "Kill switch",
                        subtitle = "If a server fails, pause internet so traffic cannot leak. Starting or switching a server always clears the pause first. For protection after reboot, also use Android Always-on VPN below.",
                        checked = settings.killSwitch,
                        onCheckedChange = { onUpdate(settings.copy(killSwitch = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Language,
                        title = "Share this connection with nearby devices",
                        subtitle = if (settings.lanShare && settings.lanSharePassword.isNotBlank()) {
                            "Port ${settings.lanSharePort} • user: zenvyra • password: ••••••••"
                        } else {
                            "Lets devices on the same Wi-Fi use this phone as a proxy. Enable only when needed."
                        },
                        checked = settings.lanShare,
                        onCheckedChange = { on ->
                            onUpdate(
                                settings.copy(
                                    lanShare = on,
                                    lanSharePassword = if (on && settings.lanSharePassword.isBlank()) {
                                        java.util.UUID.randomUUID().toString().replace("-", "").take(16)
                                    } else {
                                        settings.lanSharePassword
                                    }
                                )
                            )
                        }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Apps,
                        title = "Remove duplicate servers on update",
                        subtitle = "Keep one copy when a server appears in multiple subscriptions.",
                        checked = settings.dedupeAcrossSubscriptions,
                        onCheckedChange = { onUpdate(settings.copy(dedupeAcrossSubscriptions = it)) }
                    )
                    SettingDivider()
                    SettingSwitch(
                        icon = Icons.Rounded.Speed,
                        title = "Try a different connection handshake",
                        subtitle = "May help on restricted networks, but can reduce speed or compatibility. Applies only to supported TLS/REALITY servers.",
                        checked = settings.tlsFragment,
                        onCheckedChange = { onUpdate(settings.copy(tlsFragment = it)) }
                    )
                    } // advanced connection
                }
            }

            item {
                SectionLabel("WHICH APPS USE THE VPN?", "Choose which apps use the VPN.")
                SectionCard {
                    Text(
                        "Included apps use the VPN. Excluded apps use your normal connection. Zenvyra itself stays outside the tunnel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PerAppMode.values().forEach { mode ->
                            FilterChip(
                                selected = settings.perAppMode == mode,
                                onClick = { onUpdate(settings.copy(perAppMode = mode)) },
                                label = {
                                    Text(
                                        when (mode) {
                                            PerAppMode.OFF -> "All apps"
                                            PerAppMode.ALLOW -> "Only selected"
                                            PerAppMode.DISALLOW -> "All except"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when (settings.perAppMode) {
                            PerAppMode.OFF -> "All apps use the VPN."
                            PerAppMode.ALLOW -> "Only selected apps use the VPN; all others use your normal connection."
                            PerAppMode.DISALLOW -> "All apps use the VPN except the ones you select."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingRow(
                        icon = Icons.Rounded.Apps,
                        title = "Choose apps",
                        subtitle = when (settings.perAppMode) {
                            PerAppMode.OFF -> "Not used"
                            else -> "${settings.perAppPackages.size} selected"
                        },
                        onClick = onManageApps
                    )
                }
            }

            item {
                SectionLabel("LOOK & FEEL", "Seven distinct visual worlds. Choose your atmosphere.")
                SectionCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text(
                        when (settings.themeMode) {
                            ThemeMode.AMOLED -> "Obsidian black, electric violet, luminous cyan and precision circuitry."
                            ThemeMode.DARK -> "Midnight navy, aurora gradients and a refined high-contrast interface."
                            ThemeMode.LIGHT -> "Pearl surfaces, crisp ink, sapphire accents and airy geometric detail."
                            ThemeMode.MEDIEVAL -> "Illuminated-manuscript gold, parchment, heraldic crests and castle motifs."
                            ThemeMode.SCI_FI -> "Starship command deck: holographic cyan, tactical grids and instrument panels."
                            ThemeMode.STEAMPUNK -> "Antique brass, oxidized copper, leather-toned panels and mechanical gears."
                            ThemeMode.CYBERPUNK -> "Neon magenta, toxic teal, rain-lit city geometry and glitch-inspired accents."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.values().forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdate(settings.copy(themeMode = mode)) },
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.AMOLED -> "AMOLED"
                                            ThemeMode.DARK -> "Dark"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.MEDIEVAL -> "Medieval"
                                            ThemeMode.SCI_FI -> "Sci-Fi"
                                            ThemeMode.STEAMPUNK -> "Steampunk"
                                            ThemeMode.CYBERPUNK -> "Cyberpunk"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }
            }

            item {
                SectionLabel("ABOUT ZENVYRA", "Version and software details.")
                SectionCard {
                    InfoRow(Icons.Rounded.Info, "Zenvyra", BuildConfig.VERSION_NAME)
                    SettingDivider()
                    InfoRow(Icons.Rounded.Security, "Xray-core", BuildConfig.XRAY_VERSION)
                    SettingDivider()
                    InfoRow(Icons.Rounded.Language, "IP geolocation", "IP data by DB-IP.com (CC BY 4.0)")
                    SettingDivider()
                    InfoRow(Icons.Rounded.Language, "Licenses", "Open source components")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Servers and settings stay on this device. Usage and expiry appear only when your provider supplies them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                val sysCtx = androidx.compose.ui.platform.LocalContext.current
                SectionLabel("BACKUP & HELP", "Back up settings or collect troubleshooting logs.")
                SectionCard {
                    SettingRow(
                        icon = Icons.Rounded.Language,
                        title = "Export backup",
                        subtitle = "Includes servers, subscriptions, settings, and private server links. Keep the file secure.",
                        onClick = { exportLauncher.launch("zenvyra-backup.json") }
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.CloudDownload,
                        title = "Restore backup",
                        subtitle = "Replaces your current servers, subscriptions, and settings with the backup.",
                        onClick = { importLauncher.launch(arrayOf("*/*")) }
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.NetworkCheck,
                        title = "Diagnose",
                        subtitle = "Tests your internet, DNS, and proxy connection.",
                        onClick = onOpenDiagnose
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.Info,
                        title = "Logs",
                        subtitle = "View technical events to help troubleshoot connection problems.",
                        onClick = onOpenLogs
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Rounded.Lock,
                        title = "Android lockdown (strongest protection)",
                        subtitle = "In Android VPN settings, select Zenvyra, enable Always-on VPN, then enable Block connections without VPN. Android enforces this even if Zenvyra is stopped.",
                        onClick = {
                            runCatching {
                                sysCtx.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    )
                }
            }

            item {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                Surface(
                    onClick = {
                        val text = com.zenvyra.app.util.DiagLog.read(ctx)
                            .takeLast(60_000).ifBlank { "(log is empty)" }
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, text)
                        }
                        ctx.startActivity(
                            android.content.Intent.createChooser(send, "Share diagnostic log")
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Share diagnostic log",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            item {
                Surface(
                    onClick = { showResetDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    contentColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Reset tunnel settings",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }

    if (showDnsDialog) {
        val hint = when (settings.dnsMode) {
            DnsMode.PLAIN -> "Enter a DNS resolver IP address, for example 1.1.1.1 or 8.8.8.8. Queries are carried by the VPN but are not encrypted between the VPN exit and the resolver."
            DnsMode.DOH -> "Enter an HTTPS DNS endpoint, for example https://1.1.1.1/dns-query. Traditional port-53 lookups are redirected to this provider through the proxy tunnel. Apps with built-in DoH/DoT may use their own resolver."
            DnsMode.DOT -> "DNS-over-TLS is not supported by this build. Use encrypted DNS over HTTPS instead."
        }
        EditValueDialog(
            title = "DNS server",
            description = hint,
            initial = settings.dns,
            keyboardType = KeyboardType.Uri,
            onDismiss = { showDnsDialog = false },
            onConfirm = {
                onUpdate(settings.copy(dns = it.trim()))
                showDnsDialog = false
            }
        )
    }

    if (showDnsModeDialog) {
        AlertDialog(
            onDismissRequest = { showDnsModeDialog = false },
            title = { Text("DNS mode") },
            text = {
                Column {
                    Text(
                        "Zenvyra captures traditional DNS (port 53) in its VPN interface. With DNS-over-HTTPS, those lookups go to your selected resolver through the proxy tunnel. Apps using their own DoH/DoT over HTTPS or TLS may use a separate resolver. Your chosen resolver can still see the domains you look up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        Triple(DnsMode.DOH, "Encrypted DNS", "Recommended for most people. Website lookups are sent through an encrypted HTTPS connection."),
                        Triple(DnsMode.PLAIN, "Standard DNS", "DNS stays inside the VPN tunnel, but is unencrypted between the VPN exit and the resolver.")
                    ).forEach { (mode, label, explanation) ->
                        Column {
                            TextButton(
                                onClick = {
                                    val dns = if (mode == settings.dnsMode) settings.dns else VpnSettings.defaultDnsFor(mode)
                                    onUpdate(settings.copy(dnsMode = mode, dns = dns))
                                    showDnsModeDialog = false
                                }
                            ) { Text(if (settings.dnsMode == mode) "✓ $label" else label) }
                            Text(explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDnsModeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMtuDialog) {
        EditValueDialog(
            title = "MTU",
            description = "MTU sets the maximum packet size. Keep the default (1500) unless some sites or apps fail to load.",
            initial = settings.mtu.toString(),
            keyboardType = KeyboardType.Number,
            onDismiss = { showMtuDialog = false },
            onConfirm = {
                val mtu = it.toIntOrNull()?.coerceIn(1280, 9000)
                if (mtu != null) onUpdate(settings.copy(mtu = mtu))
                showMtuDialog = false
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset tunnel settings?") },
            text = { Text("Connection and appearance settings return to defaults. Your servers are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    onReset()
                    showResetDialog = false
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRoutingDialog) {
        AlertDialog(
            onDismissRequest = { showRoutingDialog = false },
            title = { Text("Traffic routing") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        RoutingMode.GLOBAL to "Global — everything through the proxy",
                        RoutingMode.BYPASS_LAN to "Bypass LAN — private ranges direct",
                        RoutingMode.BYPASS_LAN_CN to "Bypass LAN + China — needs GeoIP/Geosite files",
                        RoutingMode.BLOCK_ADS to "Block ads — geosite:category-ads-all (needs Geosite)",
                        RoutingMode.CUSTOM to "Custom rules only (plus optional LAN if enabled in rules)"
                    ).forEach { (mode, label) ->
                        Text(
                            text = label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdate(settings.copy(routingMode = mode))
                                    showRoutingDialog = false
                                }
                                .padding(vertical = 10.dp),
                            color = if (settings.routingMode == mode) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        "Reconnect for routing changes to apply. China / ads modes need downloaded geo files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showRoutingDialog = false }) { Text("Close") }
            }
        )
    }
    if (showCustomRulesDialog) {
        AlertDialog(
            onDismissRequest = { showCustomRulesDialog = false },
            title = { Text("Custom routing rules") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "One rule per line: domain:example.com>direct · full:ads.x>block · geoip:private>direct · ip:10.0.0.0/8>direct · geosite:google>proxy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customRulesDraft,
                        onValueChange = { customRulesDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 6,
                        maxLines = 12,
                        label = { Text("Rules") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdate(settings.copy(customRoutingRules = customRulesDraft))
                    showCustomRulesDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRulesDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDomesticDnsDialog) {
        EditValueDialog(
            title = "Domestic DNS",
            description = "Plain DNS used for geosite:cn when Split DNS is on (e.g. 223.5.5.5 or 114.114.114.114).",
            initial = settings.domesticDns,
            keyboardType = KeyboardType.Uri,
            onDismiss = { showDomesticDnsDialog = false },
            onConfirm = {
                onUpdate(settings.copy(domesticDns = it.trim().ifBlank { "223.5.5.5" }))
                showDomesticDnsDialog = false
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String, description: String? = null) {
    Column(Modifier.padding(start = 2.dp, top = 18.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Surface(modifier = Modifier.size(width = 4.dp, height = 18.dp), color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(4.dp)) { }
            Text(text.lowercase().replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.05.sp), color = MaterialTheme.colorScheme.onBackground, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        if (!description.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun SettingSwitch(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Clip
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingIcon(icon: ImageVector) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ElectricCyan.copy(alpha = 0.12f),
        contentColor = ElectricCyan
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(9.dp))
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingIcon(icon)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingDivider() {
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(start = 48.dp, top = 2.dp, bottom = 2.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun EditValueDialog(
    title: String,
    description: String,
    initial: String,
    keyboardType: KeyboardType,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}