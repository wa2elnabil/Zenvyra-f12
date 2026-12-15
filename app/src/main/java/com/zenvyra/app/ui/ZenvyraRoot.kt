package com.zenvyra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.zenvyra.app.ui.theme.LocalZenvyraThemeMode
import com.zenvyra.app.data.model.ThemeMode
import com.zenvyra.app.ui.components.LocalAppSnackbar
import com.zenvyra.app.ui.components.ScreenBackground
import com.zenvyra.app.ui.components.ThemedSnackbarHost
import com.zenvyra.app.ui.components.ThemeArtwork
import com.zenvyra.app.ui.home.HomeScreen
import com.zenvyra.app.ui.qr.QrScanScreen
import com.zenvyra.app.ui.profiles.ProfilesScreen
import com.zenvyra.app.ui.settings.PerAppScreen
import com.zenvyra.app.ui.settings.SettingsScreen
import com.zenvyra.app.ui.diagnose.DiagnoseScreen

private data class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val destinations = listOf(
    Destination("home", "Home", Icons.Rounded.Home),
    Destination("profiles", "Servers", Icons.Rounded.Dns),
    Destination("settings", "Settings", Icons.Rounded.Settings)
)

@Composable
fun ZenvyraRoot(viewModel: AppViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val refreshingIds by viewModel.refreshingIds.collectAsStateWithLifecycle()
    val subscriptionPreview by viewModel.subscriptionPreview.collectAsStateWithLifecycle()
    val testingIds by viewModel.testingIds.collectAsStateWithLifecycle()
    val lastConnectedProfileId by viewModel.lastConnectedProfileId.collectAsStateWithLifecycle()
    val smartProgress by viewModel.smartProgress.collectAsStateWithLifecycle()
    val findingProgress by viewModel.findingProgress.collectAsStateWithLifecycle()
    val countryCheckProgress by viewModel.countryCheckProgress.collectAsStateWithLifecycle()
    val clipboardLink by viewModel.clipboardLink.collectAsStateWithLifecycle()
    val geoAssetSummary by viewModel.geoAssetSummary.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    var showQrScan by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    pendingImport?.let { request ->
        com.zenvyra.app.ui.components.ImportConfirmDialog(
            request = request,
            onConfirm = viewModel::confirmPendingImport,
            onDismiss = viewModel::dismissPendingImport
        )
    }
    val goTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    var snackbarIsError by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            snackbarIsError = event.isError
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = event.message,
                withDismissAction = true,
                duration = when {
                    event.sticky -> SnackbarDuration.Indefinite
                    event.isError -> SnackbarDuration.Long
                    else -> SnackbarDuration.Short
                }
            )
        }
    }
    LaunchedEffect(currentRoute) {
        val route = currentRoute ?: return@LaunchedEffect
        viewModel.onTabChanged(route)
    }

    CompositionLocalProvider(LocalAppSnackbar provides snackbarHostState) {
    ScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                ThemedSnackbarHost(
                    hostState = snackbarHostState,
                    isError = snackbarIsError
                )
            },
            bottomBar = {
                if (currentRoute in destinations.map { it.route }) {
                    val navMode = LocalZenvyraThemeMode.current
                    val navElev = when (navMode) {
                        ThemeMode.STEAMPUNK -> 16.dp
                        ThemeMode.SCI_FI, ThemeMode.CYBERPUNK, ThemeMode.AMOLED -> 0.dp
                        else -> 12.dp
                    }
                    val navBorderW = when (navMode) {
                        ThemeMode.STEAMPUNK -> 2.dp
                        ThemeMode.CYBERPUNK, ThemeMode.SCI_FI -> 1.5.dp
                        ThemeMode.MEDIEVAL -> 1.5.dp
                        else -> 1.dp
                    }
                    androidx.compose.material3.Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = androidx.compose.foundation.BorderStroke(
                            navBorderW,
                            MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (navMode == ThemeMode.CYBERPUNK) 0.9f else 0.65f
                            )
                        ),
                        shadowElevation = navElev
                    ) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp
                        ) {
                            destinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { if (!selected) goTab(destination.route) },
                                icon = {
                                    Icon(destination.icon, contentDescription = destination.label)
                                },
                                label = { Text(destination.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                ThemeArtwork(Modifier.fillMaxSize())
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    modifier = Modifier.fillMaxSize()
                ) {
                composable("home") {
                    HomeScreen(
                        state = state,
                        isBusy = isBusy,
                        onDisconnect = viewModel::disconnect,
                        smartProgress = smartProgress,
                        onSmartConnect = viewModel::connectHome,
                        onSmartConnectToggle = viewModel::setSmartConnectEnabled,
                        onClearPinned = viewModel::clearPinned,
                        onCountryChange = viewModel::setHomeCountry,
                        findingProgress = findingProgress,
                        testingIds = testingIds,
                        onCancelTests = viewModel::cancelTests,
                        clipboardLink = clipboardLink,
                        onImportClipboard = viewModel::importClipboard,
                        onDismissClipboard = viewModel::dismissClipboard,
                        onImport = viewModel::importAuto,
                        onOpenServers = { goTab("profiles") },
                        onOpenDiagnose = { navController.navigate("diagnose") },
                        onDismissConnectTip = {
                            viewModel.updateSettings(state.settings.copy(hideFirstConnectTip = true))
                        },
                        onScanQr = { showQrScan = true }
                    )
                }
                composable("profiles") {
                    ProfilesScreen(
                        profiles = state.profiles,
                        subscriptions = state.subscriptions,
                        selectedProfileId = state.selectedProfile?.id,
                        lastConnectedProfileId = lastConnectedProfileId,
                        testingIds = testingIds,
                        onSelect = viewModel::chooseProfile,
                        onTestTcp = viewModel::testTcpOne,
                        onTestHttp = viewModel::testHttpOne,
                        onTestAll = viewModel::testAllProfiles,
                        onTestSubscription = viewModel::testSubscription,
                        onCancelTests = viewModel::cancelTests,
                        onDelete = viewModel::deleteProfile,
                        onMove = viewModel::moveProfile,
                        isBusy = isBusy,
                        onImport = viewModel::importAuto,
                        onScanQr = { showQrScan = true },
                        onRemoveProfiles = viewModel::removeProfiles,
                        onRetestTcp = viewModel::retestTcp,
                        onRetestLatency = viewModel::retestLatency,
                        filterCountry = state.settings.profileFilterCountry,
                        filterProtocol = state.settings.profileFilterProtocol,
                        onFilterChange = viewModel::setProfileFilter,
                        sortModeName = state.settings.profileSortMode,
                        onSortModeChange = { viewModel.updateSettings(state.settings.copy(profileSortMode = it)) },
                        onSaveTweaks = viewModel::saveConnectionTweaks,
                        onRedetectCountries = viewModel::redetectCountries,
                        countryCheckProgress = countryCheckProgress,
                        homeCountry = state.settings.homeCountry,
                        isVpnActive = state.vpnStatus.isActive || state.vpnStatus.killSwitchHolding
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        settings = state.settings,
                        onUpdate = viewModel::updateSettings,
                        onManageApps = { navController.navigate("perapp") },
                        onReset = viewModel::resetSettings,
                        onExportBackup = viewModel::exportBackup,
                        onImportBackup = viewModel::importBackup,
                        onOpenLogs = { navController.navigate("logs") },
                        subscriptionCount = state.subscriptions.size,
                        subscriptionUpdatedAt = state.subscriptions.maxOfOrNull { it.updatedAt } ?: 0L,
                        onOpenSubscriptions = { navController.navigate("subscriptions") },
                        onOpenDiagnose = { navController.navigate("diagnose") },
                        onUpdateCountryDatabase = viewModel::updateCountryDatabase,
                        geoAssetSummary = geoAssetSummary,
                        onDownloadGeoAssets = viewModel::downloadGeoAssets,
                        onDeleteGeoAssets = viewModel::deleteGeoAssets,
                        onRunSubscriptionPipeline = viewModel::runSubscriptionPipelineNow
                    )
                }
                composable("subscriptions") {
                    com.zenvyra.app.ui.subscriptions.SubscriptionsScreen(
                        subscriptions = state.subscriptions,
                        profiles = state.profiles,
                        refreshingIds = refreshingIds,
                        isBusy = isBusy,
                        onImport = viewModel::importAuto,
                        onEdit = viewModel::editSubscription,
                        onRefresh = viewModel::prepareSubscriptionRefresh,
                        onRefreshAll = viewModel::refreshAllSubscriptions,
                        onDelete = viewModel::deleteSubscription,
                        preview = subscriptionPreview,
                        onApplyPreview = viewModel::applySubscriptionPreview,
                        onDismissPreview = viewModel::dismissSubscriptionPreview,
                        onBack = { navController.navigateUp() }
                    )
                }
                composable("logs") {
                    com.zenvyra.app.ui.logs.LogScreen(
                        coreLogLevel = state.settings.xrayLogLevel,
                        onCoreLogLevelChange = {
                            viewModel.updateSettings(state.settings.copy(xrayLogLevel = it))
                        },
                        onBack = { navController.navigateUp() }
                    )
                }
                composable("diagnose") {
                    val report by viewModel.diagnoseReport.collectAsStateWithLifecycle()
                    val running by viewModel.diagnoseRunning.collectAsStateWithLifecycle()
                    DiagnoseScreen(
                        report = report,
                        running = running,
                        onRun = viewModel::runDiagnose,
                        onBack = { navController.navigateUp() }
                    )
                }
                composable("perapp") {
                    PerAppScreen(
                        settings = state.settings,
                        onToggle = viewModel::togglePerAppPackage,
                        onClear = { viewModel.setPerAppPackages(emptyList()) },
                        onBack = { navController.navigateUp() }
                    )
                }
                }
            }
        }
    }
    }

    if (showQrScan) {
        QrScanScreen(
            onResult = { payload ->
                showQrScan = false
                viewModel.importFromQrPayload(payload)
            },
            onDismiss = { showQrScan = false }
        )
    }
}
