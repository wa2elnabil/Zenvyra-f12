package com.zenvyra.app.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenvyra.app.data.model.ProfileCleanup
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.util.Countries
import com.zenvyra.app.data.model.Subscription
import com.zenvyra.app.ui.components.EmptyState
import com.zenvyra.app.ui.components.LocalAppSnackbar
import com.zenvyra.app.ui.components.LatencyChip
import com.zenvyra.app.ui.components.ProtocolBadge
import com.zenvyra.app.ui.components.ScreenHeader
import com.zenvyra.app.ui.components.ThemeArtwork
import com.zenvyra.app.ui.components.protocolColor
import com.zenvyra.app.util.Format

@Suppress("UNUSED_PARAMETER")
@Composable
fun ProfilesScreen(
    profiles: List<ProxyProfile>,
    subscriptions: List<Subscription>,
    selectedProfileId: String?,
    lastConnectedProfileId: String?,
    testingIds: Set<String>,
    onSelect: (String) -> Unit,
    onTestTcp: (ProxyProfile) -> Unit,
    onTestHttp: (ProxyProfile) -> Unit,
    onTestAll: () -> Unit,
    onTestSubscription: (String) -> Unit,
    onCancelTests: () -> Unit,
    onDelete: (String) -> Unit,
    onMove: (String, Boolean) -> Unit,
    isBusy: Boolean,
    onImport: (String, String, String) -> Unit,
    onRemoveProfiles: (Set<String>) -> Unit,
    onRetestTcp: (List<ProxyProfile>) -> Unit,
    onRetestLatency: (List<ProxyProfile>) -> Unit,
    filterCountry: String,
    filterProtocol: String,
    onFilterChange: (String, String) -> Unit,
    sortModeName: String,
    onSortModeChange: (String) -> Unit,
    onSaveTweaks: (ProxyProfile, String, String, String, String, String) -> Unit,
    onRedetectCountries: () -> Unit,
    countryCheckProgress: String? = null,
    homeCountry: String = "",
    isVpnActive: Boolean = false,
    onScanQr: () -> Unit = {}
) {
    val sortMode = remember(sortModeName) {
        runCatching { SortMode.valueOf(sortModeName) }.getOrDefault(SortMode.MANUAL)
    }
    var editing by remember { mutableStateOf<ProxyProfile?>(null) }
    var collapsedCsv by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val collapsedIds = remember(collapsedCsv) { collapsedCsv.split(',').filter { it.isNotEmpty() }.toSet() }
    var showMenu by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<Pair<String, Set<String>>?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    val visible = remember(profiles, filterCountry, filterProtocol) {
        profiles.filter { profile ->
            com.zenvyra.app.data.model.ProfileFilter.matches(profile, filterCountry, filterProtocol)
        }
    }
    val canReorder = sortMode == SortMode.MANUAL && filterCountry.isEmpty() && filterProtocol.isEmpty()

    var pendingDelete by remember { mutableStateOf<ProxyProfile?>(null) }
    var pendingSwitch by remember { mutableStateOf<ProxyProfile?>(null) }
    var collapseApplied by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    val selected = profiles.firstOrNull { it.id == selectedProfileId }
    val activeCountry = homeCountry.takeIf { it.length == 2 }
        ?: selected?.let { Countries.codeFor(it) }

    // Country sort groups by country and starts collapsed except the active country.
    val groups = remember(visible, subscriptions, sortMode, lastConnectedProfileId, activeCountry) {
        fun elevate(list: List<ProxyProfile>): List<ProxyProfile> {
            if (sortMode != SortMode.MANUAL || lastConnectedProfileId == null) return list
            val first = list.firstOrNull { it.id == lastConnectedProfileId } ?: return list
            return listOf(first) + list.filterNot { it.id == lastConnectedProfileId }
        }
        if (sortMode == SortMode.COUNTRY) {
            visible.groupBy { Countries.codeFor(it) ?: "ZZ" }
                .map { (code, group) ->
                    val title = if (code == "ZZ") "Unknown country"
                    else "${Countries.flag(code)} ${Countries.displayName(code)}"
                    Group(
                        subscription = Subscription(id = "country-$code", remark = title, url = ""),
                        profiles = elevate(sortProfiles(group, sortMode))
                    )
                }
                .sortedWith(
                    compareBy<Group> { it.subscription.id == "country-ZZ" }
                        .thenBy { it.subscription.remark }
                )
        } else {
            val subscriptionById = subscriptions.associateBy { it.id }
            visible.groupBy { it.subscriptionId }
                .map { (subscriptionId, group) ->
                    Group(
                        subscription = subscriptionById[subscriptionId]
                            ?: Subscription(
                                id = subscriptionId,
                                remark = if (subscriptionId == "manual") "Manual imports" else "Servers",
                                url = ""
                            ),
                        profiles = elevate(sortProfiles(group, sortMode))
                    )
                }
                .sortedWith(
                    compareBy<Group> {
                        if (sortMode == SortMode.MANUAL && lastConnectedProfileId != null &&
                            it.profiles.any { profile -> profile.id == lastConnectedProfileId }
                        ) 0 else 1
                    }.thenBy { it.subscription.createdAt }
                )
        }
    }

    // Country groups: collapse all when disconnected; while connected keep only the
    // active country expanded. Switching country collapses the previous group.
    LaunchedEffect(sortMode, isVpnActive, activeCountry, groups.map { it.subscription.id }) {
        if (sortMode != SortMode.COUNTRY || groups.isEmpty()) return@LaunchedEffect
        val keep = if (isVpnActive) activeCountry?.let { "country-$it" } else null
        collapsedCsv = groups.map { it.subscription.id }
            .filter { it != keep }
            .joinToString(",")
        collapseApplied = true
    }


    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            ) {
                ThemeArtwork(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = 0.62f }
                )
                Column {
                    ScreenHeader(
                        title = "Servers",
                        subtitle = if (visible.size == profiles.size) "${profiles.size} server${if (profiles.size == 1) "" else "s"} · ${groups.size} group${if (groups.size == 1) "" else "s"}" else "${visible.size} of ${profiles.size} match",
                        actions = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                    if (testingIds.isNotEmpty()) {
                                    TextButton(onClick = onCancelTests) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cancel")
                                    }
                                } else {
                                    TextButton(
                                        onClick = { onRetestTcp(visible.ifEmpty { profiles }) },
                                        enabled = profiles.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("TCP check")
                                    }
                                    TextButton(
                                        onClick = { onRetestLatency(visible.ifEmpty { profiles }) },
                                        enabled = profiles.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Response test")
                                    }
                                }
                                Box {
                                    IconButton(onClick = { showMenu = true }, enabled = profiles.isNotEmpty()) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Server maintenance options")
                                    }
                                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Re-check countries online") },
                                            onClick = { showMenu = false; onRedetectCountries() }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Remove invalid servers") },
                                            onClick = {
                                                showMenu = false
                                                pendingRemoval = "invalid" to ProfileCleanup.invalidIds(visible)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Remove duplicate servers") },
                                            onClick = {
                                                showMenu = false
                                                pendingRemoval = "duplicate" to ProfileCleanup.duplicateIds(visible)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Remove servers marked unavailable") },
                                            onClick = {
                                                showMenu = false
                                                pendingRemoval = "unavailable" to ProfileCleanup.unavailableIds(visible)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )

                    countryCheckProgress?.let { StatusBanner(it) }

                    if (testingIds.isNotEmpty()) {
                        StatusBanner(
                            text = "Testing ${testingIds.size} server${if (testingIds.size == 1) "" else "s"}…",
                            action = { TextButton(onClick = onCancelTests) { Text("Cancel") } }
                        )
                    }

                    if (profiles.isNotEmpty()) {
                        com.zenvyra.app.ui.components.FilterBar(
                            profiles = profiles,
                            country = filterCountry,
                            protocol = filterProtocol,
                            onCountry = { onFilterChange(it, filterProtocol) },
                            onProtocol = { onFilterChange(filterCountry, it) },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SortMode.values().forEach { mode ->
                                FilterChip(
                                    selected = sortMode == mode,
                                    onClick = { onSortModeChange(mode.name) },
                                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }
                    }

                }
            }

            if (profiles.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.AddLink,
                    title = "No servers",
                    description = "Import a subscription URL or a VLESS, VMess, Trojan, Shadowsocks, or Hysteria2 link.",
                    actionLabel = "Import",
                    onAction = { showImportDialog = true }
                )
            } else if (visible.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.AddLink,
                    title = "No matches",
                    description = "No servers match these filters. Clear a filter or import more servers.",
                    actionLabel = "Clear filters",
                    onAction = { onFilterChange("", "") }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { group ->
                        item(key = "header-${group.subscription.id}") {
                            GroupHeader(
                                subscription = group.subscription,
                                count = group.profiles.size,
                                testing = group.profiles.any { it.id in testingIds },
                                collapsed = group.subscription.id in collapsedIds,
                                onToggle = {
                                    val id = group.subscription.id
                                    collapsedCsv = (if (id in collapsedIds) collapsedIds - id else collapsedIds + id)
                                        .joinToString(",")
                                }
                            )
                        }
                        items(
                            if (group.subscription.id in collapsedIds) emptyList<ProxyProfile>() else group.profiles,
                            key = { it.id }
                        ) { profile ->
                            ProfileRow(
                                profile = profile,
                                selected = profile.id == selectedProfileId,
                                testing = profile.id in testingIds,
                                canReorder = canReorder,
                                onSelect = {
                                    if (isVpnActive && profile.id != selectedProfileId) pendingSwitch = profile
                                    else onSelect(profile.id)
                                },
                                onTestTcp = { onTestTcp(profile) },
                                onTestHttp = { onTestHttp(profile) },
                                onEdit = { editing = profile },
                                onDelete = { pendingDelete = profile },
                                onMove = { up -> onMove(profile.id, up) }
                            )
                        }
                        item(key = "spacer-${group.subscription.id}") {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showImportDialog = true },
            icon = { Icon(Icons.Rounded.AddLink, contentDescription = null) },
            text = { Text("Import") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showImportDialog) {
        com.zenvyra.app.ui.components.ImportDialog(
            busy = isBusy,
            onDismiss = { showImportDialog = false },
            onImport = { text, name, headers ->
                onImport(text, name, headers)
                showImportDialog = false
            },
            onScanQr = {
                showImportDialog = false
                onScanQr()
            }
        )
    }

    editing?.let { profile ->
        EditTweaksDialog(
            profile = profile,
            onDismiss = { editing = null },
            onSave = { name, sni, host, path, pin ->
                onSaveTweaks(profile, name, sni, host, path, pin)
                editing = null
            }
        )
    }

    pendingSwitch?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingSwitch = null },
            title = { Text("Switch server?") },
            text = { Text("Disconnect and connect to ${profile.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    onSelect(profile.id)
                    pendingSwitch = null
                }) { Text("Switch") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSwitch = null }) { Text("Cancel") }
            }
        )
    }

    pendingRemoval?.let { (kind, ids) ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = {
                val label = when (kind) {
                    "invalid" -> "invalid servers"
                    "duplicate" -> "duplicate servers"
                    "unavailable" -> "servers marked unavailable"
                    else -> "servers"
                }
                Text(if (ids.isEmpty()) "Nothing to remove" else "Remove $label?")
            },
            text = {
                Text(
                    if (ids.isEmpty()) {
                        if (kind == "unavailable") "No unavailable servers found. Run a TCP check or a response test first."
                        else "No matching servers found."
                    } else "${ids.size} servers will be permanently removed. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (ids.isNotEmpty()) onRemoveProfiles(ids)
                    pendingRemoval = null
                }) { Text(if (ids.isEmpty()) "OK" else "Remove") }
            },
            dismissButton = {
                if (ids.isNotEmpty()) {
                    TextButton(onClick = { pendingRemoval = null }) { Text("Cancel") }
                }
            }
        )
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete server?") },
            text = { Text("${profile.name} will be removed. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(profile.id)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GroupHeader(
    subscription: Subscription,
    count: Int,
    testing: Boolean,
    collapsed: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.ArrowDropDown,
            contentDescription = if (collapsed) "Expand" else "Collapse",
            modifier = Modifier
                .size(24.dp)
                .rotate(if (collapsed) -90f else 0f)
        )
        Column(Modifier.weight(1f)) {
            Text(
                subscription.remark,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                when {
                    subscription.id.startsWith("country-") -> "$count server${if (count == 1) "" else "s"}"
                    subscription.isManual -> "Imported directly"
                    else -> "Updated ${Format.relativeTime(subscription.updatedAt)}"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (testing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            Spacer(Modifier.width(8.dp))
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape
        ) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun MetricStatusLine(label: String, value: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(42.dp)
        )
        Surface(
            color = tint.copy(alpha = 0.13f),
            contentColor = tint,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                value,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ProfileRow(
    profile: ProxyProfile,
    selected: Boolean,
    testing: Boolean,
    canReorder: Boolean,
    onSelect: () -> Unit,
    onTestTcp: () -> Unit,
    onTestHttp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Boolean) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val snackbarHostState = LocalAppSnackbar.current
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val accent = protocolColor(profile.protocol)
    var dragOffset by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var rowHeight by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(1) }
    var menuOpen by remember { mutableStateOf(false) }
    val spacingPx = with(density) { 8.dp.toPx() }
    val detectedCountry = profile.countryCode?.takeIf { it.length == 2 }
    val advertisedCountry = remember(profile.name) { Countries.codeOf(profile.name) }
    val countryCode = detectedCountry ?: advertisedCountry
    val flag = countryCode?.let { Countries.flag(it) } ?: "🌐"
    val countryName = countryCode?.let { Countries.displayName(it) }
    val countryMismatch = detectedCountry != null && advertisedCountry != null && detectedCountry != advertisedCountry
    val tcpStatus = when {
        profile.protocol == com.zenvyra.app.data.model.ProxyProtocol.HYSTERIA2 -> "N/A · UDP"
        profile.lastTcpLatencyMs != null -> "${profile.lastTcpLatencyMs} ms"
        profile.lastTcpTestedAt != null -> "Failed"
        else -> "Not tested"
    }
    val proxyStatus = when {
        profile.lastHttpLatencyMs != null -> "${profile.lastHttpLatencyMs} ms"
        profile.lastProxyTestedAt != null -> "Failed"
        else -> "Not tested"
    }
    val tcpColor = when {
        profile.lastTcpLatencyMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
        profile.lastTcpLatencyMs < 200 -> com.zenvyra.app.ui.theme.ConnectedGreen
        profile.lastTcpLatencyMs <= 800 -> com.zenvyra.app.ui.theme.WarningAmber
        else -> com.zenvyra.app.ui.theme.DangerRed
    }
    val proxyColor = when {
        profile.lastHttpLatencyMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
        profile.lastHttpLatencyMs < 200 -> com.zenvyra.app.ui.theme.ConnectedGreen
        profile.lastHttpLatencyMs <= 800 -> com.zenvyra.app.ui.theme.WarningAmber
        else -> com.zenvyra.app.ui.theme.DangerRed
    }

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(18.dp),
        color = if (selected)
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        else
            MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = if (selected) 4.dp else 1.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { rowHeight = it.height.coerceAtLeast(1) }
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffset
                val scale = if (dragging) 1.02f else 1f
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(canReorder) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        if (canReorder) {
                            dragging = true
                            dragOffset = 0f
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                            )
                        } else {
                            scope.launch {
                                snackbarHostState?.showSnackbar(
                                    "Clear the filters and use Manual sorting to reorder"
                                )
                            }
                        }
                    },
                    onDrag = { change, amount ->
                        if (dragging) {
                            change.consume()
                            dragOffset += amount.y
                            val step = rowHeight + spacingPx
                            while (dragOffset > step) {
                                onMove(false)
                                dragOffset -= step
                            }
                            while (dragOffset < -step) {
                                onMove(true)
                                dragOffset += step
                            }
                        }
                    },
                    onDragEnd = {
                        dragging = false
                        dragOffset = 0f
                    },
                    onDragCancel = {
                        dragging = false
                        dragOffset = 0f
                    }
                )
            }
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Country flag and location metadata.
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(flag, style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    buildString {
                        if (countryName != null) append(countryName)
                        if (countryMismatch) append(" (name says ${Countries.displayName(advertisedCountry!!)})")
                        if (countryName != null || countryMismatch) append("  ·  ")
                        append(profile.protocol.displayName)
                        if (profile.endpoint.isNotBlank()) append("  ·  ").append(profile.endpoint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    MetricStatusLine("TCP", tcpStatus, tcpColor)
                    MetricStatusLine("Response", proxyStatus, proxyColor)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProtocolBadge(profile.protocol, small = true)
                    if (testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RowAction(
                    icon = Icons.Rounded.NetworkCheck,
                    description = "TCP check",
                    onClick = onTestTcp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("TCP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RowAction(
                    icon = Icons.Rounded.Speed,
                    description = "Response test",
                    onClick = onTestHttp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Resp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(4.dp))
            // Selection is distinct from an active VPN connection.
            if (selected) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "Selected",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            } else {
                Surface(
                    onClick = onSelect,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "Select",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("TCP check · test server reachability") },
                        onClick = { menuOpen = false; onTestTcp() }
                    )
                    DropdownMenuItem(
                        text = { Text("Response test · measure how fast this server answers") },
                        onClick = { menuOpen = false; onTestHttp() }
                    )
                    DropdownMenuItem(
                        text = { Text("Share server link") },
                        onClick = {
                            menuOpen = false
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, profile.rawLink)
                            }
                            context.startActivity(
                                android.content.Intent.createChooser(send, "Share ${profile.name}")
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit server details") },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete server") },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun RowAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current
) {
    IconButton(onClick = onClick, modifier = Modifier.size(30.dp)) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SelectionDot(selected: Boolean, accent: Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 5.dp else 1.5.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .background(if (selected) Color.Transparent else Color.Transparent)
    )
}

private data class Group(
    val subscription: Subscription,
    val profiles: List<ProxyProfile>
)

private enum class SortMode(val label: String) {
    MANUAL("Manual"),
    COUNTRY("Country"),
    PROTOCOL("Protocol"),
    TCP("TCP response"),
    LATENCY("Response time")
}

private fun sortProfiles(list: List<ProxyProfile>, mode: SortMode): List<ProxyProfile> = when (mode) {
    SortMode.MANUAL -> list.sortedBy { it.sortOrder }
    SortMode.COUNTRY -> list.sortedWith(
        compareBy<ProxyProfile>(
            { Countries.countryOf(it) == Countries.UNKNOWN },
            { Countries.countryOf(it) },
            { it.name.lowercase() }
        )
    )
    SortMode.PROTOCOL -> list.sortedWith(
        compareBy<ProxyProfile>(
            { it.protocol.displayName },
            { it.lastHttpLatencyMs ?: Long.MAX_VALUE }
        )
    )
    SortMode.TCP -> list.sortedWith(
        compareBy<ProxyProfile> { it.lastTcpLatencyMs ?: Long.MAX_VALUE }.thenBy { it.sortOrder }
    )
    SortMode.LATENCY -> list.sortedWith(
        compareBy<ProxyProfile>(
            { it.lastHttpLatencyMs ?: Long.MAX_VALUE },
            { it.lastTcpLatencyMs ?: Long.MAX_VALUE }
        )
    )
}

@Composable
private fun EditTweaksDialog(
    profile: ProxyProfile,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(profile.name) }
    var sni by remember { mutableStateOf(profile.customSni.orEmpty()) }
    var host by remember { mutableStateOf(profile.customHost.orEmpty()) }
    var path by remember { mutableStateOf(profile.customPath.orEmpty()) }
    var pin by remember { mutableStateOf(profile.customPinnedCert.orEmpty()) }
    var fetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit server") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
            ) {
                Text(
                    "Override how this server presents itself. Leave blank to use the link's values. " +
                        "Changes apply on the next connection.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (profile.allowInsecure && pin.isBlank()) {
                    Text(
                        "This server link allows insecure TLS (certificate not verified). " +
                            "Prefer Fetch from server + Save to pin the certificate SHA-256 instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sni, onValueChange = { sni = it }, singleLine = true,
                    label = { Text("SNI (TLS server name)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = host, onValueChange = { host = it }, singleLine = true,
                    label = { Text("Host header / HTTP injection host") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = path, onValueChange = { path = it }, singleLine = true,
                    label = { Text("Path") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it },
                    label = { Text("TLS certificate pin (SHA-256; TLS only)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Pinning is enforced only for TLS servers. It is not applicable to REALITY or servers without TLS; those configurations will be rejected if a pin is entered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = !fetching,
                        onClick = {
                            fetching = true
                            fetchError = null
                            scope.launch {
                                val result = runCatching {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.zenvyra.app.core.CertFingerprint.fetch(
                                            profile.server,
                                            profile.port,
                                            sni.ifBlank { profile.sni.orEmpty() }
                                        )
                                    }
                                }
                                result.onSuccess { pin = it }
                                result.onFailure { fetchError = it.message ?: "Could not read the certificate" }
                                fetching = false
                            }
                        }
                    ) { Text(if (fetching) "Fetching…" else "Fetch from server") }
                }
                Text(
                    fetchError ?: "Trusts only this certificate instead of the normal check. " +
                        "Use it when the SNI doesn't match the server's certificate; it replaces the old " +
                        "'allow insecure' option, which Xray no longer supports. Fetch it over a network you trust.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (fetchError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, sni, host, path, pin) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


@Composable
private fun StatusBanner(
    text: String,
    action: (@Composable () -> Unit)? = null
) {
    val mode = com.zenvyra.app.ui.theme.LocalZenvyraThemeMode.current
    val shape = if (mode == com.zenvyra.app.data.model.ThemeMode.STEAMPUNK) {
        androidx.compose.foundation.shape.CutCornerShape(10.dp)
    } else {
        RoundedCornerShape(14.dp)
    }
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            action?.invoke()
        }
    }
}
