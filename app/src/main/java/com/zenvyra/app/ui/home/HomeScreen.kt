package com.zenvyra.app.ui.home

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zenvyra.app.ui.components.LocalAppSnackbar
import kotlinx.coroutines.launch
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvyra.app.data.model.ConnectionState
import com.zenvyra.app.ui.UiState
import com.zenvyra.app.ui.components.EmptyState
import com.zenvyra.app.ui.components.ScreenHeader
import com.zenvyra.app.ui.components.SectionCard
import com.zenvyra.app.ui.components.StatTile
import com.zenvyra.app.ui.components.StatusPill
import com.zenvyra.app.ui.components.RadarPowerButton
import com.zenvyra.app.ui.theme.ConnectedGreen
import com.zenvyra.app.ui.theme.WarningAmber
import com.zenvyra.app.ui.theme.DangerRed
import com.zenvyra.app.ui.theme.DangerRed
import com.zenvyra.app.ui.theme.ElectricCyan
import com.zenvyra.app.ui.theme.ElectricIndigo
import com.zenvyra.app.util.Format
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    isBusy: Boolean,
    onDisconnect: () -> Unit,
    smartProgress: String?,
    onSmartConnect: () -> Unit,
    onSmartConnectToggle: (Boolean) -> Unit,
    onClearPinned: () -> Unit,
    onCountryChange: (String) -> Unit,
    findingProgress: String?,
    testingIds: Set<String> = emptySet(),
    onCancelTests: () -> Unit = {},
    clipboardLink: String?,
    onImportClipboard: () -> Unit,
    onDismissClipboard: () -> Unit,
    /** Imports server links or a subscription with optional request headers. */
    onImport: (String, String, String) -> Unit,
    onOpenServers: () -> Unit = {},
    onOpenDiagnose: () -> Unit = {},
    onDismissConnectTip: () -> Unit = {},
    onScanQr: () -> Unit = {}
) {
    var showImport by remember { mutableStateOf(false) }
    var pendingCountrySwitch by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val snackbarHostState = LocalAppSnackbar.current
    val scope = rememberCoroutineScope()
    val vpn = state.vpnStatus
    val connected = vpn.state == ConnectionState.CONNECTED
    val blocked = vpn.killSwitchHolding
    val selected = state.selectedProfile
    val secureTransport = selected != null && (
        selected.security.equals("tls", true) ||
            selected.security.equals("reality", true) ||
            selected.protocol == com.zenvyra.app.data.model.ProxyProtocol.SHADOWSOCKS ||
            selected.protocol == com.zenvyra.app.data.model.ProxyProtocol.HYSTERIA2 ||
            (selected.protocol == com.zenvyra.app.data.model.ProxyProtocol.VLESS &&
                !selected.security.equals("none", true)) ||
            (selected.protocol == com.zenvyra.app.data.model.ProxyProtocol.VMESS &&
                !selected.security.equals("none", true))
    )
    // Strong: kill switch on + encrypted transport
    // Moderate: kill switch on, plain / security=none transport
    // Weak: connected with kill switch off
    val protectionLabel = when {
        !connected -> null
        !state.settings.killSwitch -> "Weak protection"
        secureTransport -> "Strong protection"
        else -> "Moderate protection"
    }
    val protectionDetail = when {
        !connected -> null
        !state.settings.killSwitch -> "Kill switch off · traffic may leak if the tunnel drops"
        secureTransport -> "Kill switch on · encrypted path"
        else -> "Kill switch on · no TLS on this server"
    }
    val transitioning = vpn.isTransitioning
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(connected, vpn.connectedSince) {
        while (connected) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            afterPermission?.invoke()
        } else {
            scope.launch {
                snackbarHostState?.showSnackbar("VPN permission is required")
            }
        }
        afterPermission = null
    }

    fun ensurePermissionThen(action: () -> Unit) {
        val prepareIntent = VpnService.prepare(context)
        com.zenvyra.app.util.DiagLog.log(
            context,
            "VpnService.prepare -> ${if (prepareIntent == null) "granted" else "needs permission"}"
        )
        if (prepareIntent != null) {
            afterPermission = action
            permissionLauncher.launch(prepareIntent)
        } else {
            action()
        }
    }

    val testingOrConnecting = smartProgress != null || findingProgress != null
    val backgroundProgress = smartProgress ?: findingProgress
    val pinned = state.profiles.firstOrNull { it.id == state.settings.pinnedProfileId }

    fun requestConnectionChange() {
        com.zenvyra.app.util.DiagLog.log(
            context,
            "button tap: transitioning=$transitioning connected=$connected testing=$testingOrConnecting"
        )
        when {
            // Stop search or an active tunnel. Never treat a failed/paused state as
            // "stop" — one tap must start the selected server.
            testingOrConnecting || connected -> onDisconnect()
            transitioning -> Unit
            else -> ensurePermissionThen(onSmartConnect)
        }
    }

    Column(Modifier.fillMaxSize()) {
    ScreenHeader(
        title = "Zenvyra",
        subtitle = "Privacy that moves with you.",
        leading = {
            Image(
                painter = painterResource(com.zenvyra.app.R.drawable.zenvyra_mark),
                contentDescription = "Zenvyra logo",
                modifier = Modifier.size(42.dp)
            )
        }
    )



    LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 4.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.profiles.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Bolt,
                    title = "No servers yet",
                    description = "Import a subscription URL or server link. Supports VLESS, VMess, Trojan, Shadowsocks, and Hysteria2.",
                )
            }
            item {
                Surface(
                    onClick = { showImport = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Import servers", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        } else {
            item {
                val activeProgress = smartProgress ?: findingProgress
                val sessionMs = if (connected && vpn.connectedSince > 0L) now - vpn.connectedSince else 0L
                SectionCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RadarPowerButton(
                            isConnected = connected,
                            isConnecting = activeProgress != null || transitioning,
                            enabled = !isBusy,
                            onToggle = ::requestConnectionChange,
                            diameter = 176.dp
                        )

                        Spacer(Modifier.height(8.dp))

                        // Status, clock, and context sit under the power control so
                        // decorative rings never cover the label.
                        Surface(
                            color = when {
                                connected -> ConnectedGreen.copy(alpha = 0.16f)
                                activeProgress != null || transitioning -> ElectricCyan.copy(alpha = 0.14f)
                                blocked -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
                                vpn.state == ConnectionState.ERROR -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            contentColor = when {
                                connected -> ConnectedGreen
                                activeProgress != null || transitioning -> ElectricCyan
                                blocked -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = when {
                                    activeProgress != null && connected.not() &&
                                        (smartProgress != null) -> "Connecting…"
                                    activeProgress != null -> "Searching servers…"
                                    connected -> (protectionLabel ?: "Connected")
                                    vpn.state == ConnectionState.DISCONNECTING -> "Disconnecting…"
                                    vpn.state == ConnectionState.CONNECTING -> "Connecting…"
                                    blocked -> "Internet paused — tap to try again"
                                    vpn.state == ConnectionState.ERROR -> "Not connected"
                                    else -> "Not connected"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = if (connected) Format.duration(sessionMs) else "00:00:00",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        val killBlocked = !vpn.error.isNullOrBlank() &&
                            (vpn.error!!.contains("blocked", ignoreCase = true) ||
                                vpn.error!!.contains("kill switch", ignoreCase = true))
                        val trustCode = state.selectedProfile?.let { com.zenvyra.app.util.Countries.codeFor(it) }
                            ?: state.settings.homeCountry.takeIf { it.length == 2 }
                        val trustFlag = trustCode?.let { com.zenvyra.app.util.Countries.flag(it) }.orEmpty()
                        val trustCountry = trustCode?.let { com.zenvyra.app.util.Countries.displayName(it) }
                        if (connected && !killBlocked) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = listOfNotNull(
                                    protectionLabel ?: "Connected",
                                    listOf(trustFlag, trustCountry).filter { !it.isNullOrBlank() }.joinToString(" ").ifBlank { null }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when (protectionLabel) {
                                    "Strong protection" -> ConnectedGreen
                                    "Moderate protection" -> WarningAmber
                                    "Weak protection" -> DangerRed
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.Center
                            )
                            protectionDetail?.let { detail ->
                                Text(
                                    detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        } else if (blocked) {
                            androidx.compose.material3.TextButton(onClick = onDisconnect) {
                                Text("Use normal internet")
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        val selectedServer = state.selectedProfile
                        val locationLabel = when {
                            selectedServer != null -> listOfNotNull(
                                trustCountry,
                                selectedServer.name
                                    .replace(Regex("^[\\p{So}\\p{Sk}\\s|·•]+"), "")
                                    .replace(Regex("\\s*\\|\\s*"), " · ")
                                    .trim()
                                    .ifBlank { selectedServer.name }
                            ).joinToString(" · ")
                            pinned != null -> pinned.name
                            else -> "No server selected"
                        }
                        val locationDetail = when {
                            selectedServer != null -> listOfNotNull(
                                selectedServer.server,
                                selectedServer.protocol.displayName,
                                selectedServer.lastHttpLatencyMs?.let { "${it} ms" }
                            ).joinToString(" · ")
                            state.settings.homeCountryRandom -> "Random country"
                            trustCountry != null -> trustCountry
                            else -> "Choose a country below"
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (connected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth().heightIn(min = 52.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (trustFlag.isNotEmpty() && selectedServer != null) {
                                            "$trustFlag $locationLabel"
                                        } else {
                                            locationLabel
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        locationDetail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (pinned != null && !connected && !transitioning && activeProgress == null) {
                            androidx.compose.material3.TextButton(
                                onClick = onClearPinned,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("Clear pinned server") }
                        }
                    }
                }
            }


            item {
                val insecureSelected = state.settings.warnInsecureTls &&
                    selected != null &&
                    selected.allowInsecure &&
                    selected.customPinnedCert.isNullOrBlank()
                if (insecureSelected) {
                    Text(
                        "Selected server allows insecure TLS. Open Servers → Edit → Fetch certificate pin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
            }

            if (clipboardLink != null) {
                item {
                    SectionCard {
                        Text("Import from clipboard", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Import this server link?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.TextButton(onClick = onImportClipboard) { Text("Import") }
                            androidx.compose.material3.TextButton(onClick = onDismissClipboard) { Text("Dismiss") }
                        }
                    }
                }
            }


            if (connected && !state.settings.hideFirstConnectTip) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Connected. Stays on this server until you disconnect.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            androidx.compose.material3.IconButton(onClick = onDismissConnectTip) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                            }
                        }
                    }
                }
            }

            item {
                SectionCard {
                    Text("Country", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Country or Random",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    val switchInProgress = transitioning ||
                        vpn.state == ConnectionState.CONNECTING ||
                        vpn.state == ConnectionState.DISCONNECTING ||
                        smartProgress != null ||
                        findingProgress != null
                    val needsCountryConfirm = connected || blocked || switchInProgress
                    com.zenvyra.app.ui.components.CountryPicker(
                        profiles = state.profiles,
                        country = state.settings.homeCountry,
                        randomMode = state.settings.homeCountryRandom,
                        // Disable only while a confirmed switch is already running.
                        randomEnabled = !switchInProgress,
                        onCountry = { code ->
                            if (needsCountryConfirm || connected || blocked) {
                                pendingCountrySwitch = code
                            } else {
                                onCountryChange(code)
                            }
                        }
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Smart Connect", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (state.settings.smartConnectEnabled)
                                    "Tests a few servers, then connects to the fastest."
                                else
                                    "Off. Connects to the server above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.settings.smartConnectEnabled,
                            onCheckedChange = onSmartConnectToggle
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(
                        icon = Icons.Rounded.ArrowUpward,
                        label = "Upload",
                        value = Format.speed(vpn.uploadSpeed),
                        detail = Format.bytes(vpn.uploadBytes),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.ArrowDownward,
                        label = "Download",
                        value = Format.speed(vpn.downloadSpeed),
                        detail = Format.bytes(vpn.downloadBytes),
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Server-search and background-test feedback stays anchored below the dashboard content.
    AnimatedVisibility(visible = testingIds.isNotEmpty() || backgroundProgress != null) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            tonalElevation = 5.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (backgroundProgress != null) "Finding a fast server" else "Testing servers",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        backgroundProgress ?: "${testingIds.size} left",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (backgroundProgress == null) {
                    androidx.compose.material3.TextButton(onClick = onCancelTests) { Text("Stop") }
                }
            }
        }
    }
    }

    pendingCountrySwitch?.let { code ->
        val target = if (code.isBlank()) {
            "a random country"
        } else {
            com.zenvyra.app.util.Countries.displayName(code)
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingCountrySwitch = null },
            title = { Text("Switch server?") },
            text = { Text("Switch and connect using $target?") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    onCountryChange(code)
                    pendingCountrySwitch = null
                }) { Text("Switch") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingCountrySwitch = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showImport) {
        com.zenvyra.app.ui.components.ImportDialog(
            busy = isBusy,
            onDismiss = { showImport = false },
            onImport = { text, name, headers ->
                onImport(text, name, headers)
                showImport = false
            },
            onScanQr = {
                showImport = false
                onScanQr()
            }
        )
    }
}

@Composable
private fun ErrorBanner(message: String) {
    AnimatedVisibility(visible = true) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

