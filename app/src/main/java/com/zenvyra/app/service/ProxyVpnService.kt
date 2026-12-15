package com.zenvyra.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.RemoteCallbackList
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.zenvyra.app.MainActivity
import com.zenvyra.app.R
import com.zenvyra.app.core.CoreException
import com.zenvyra.app.core.CoreManager
import com.zenvyra.app.data.model.ConnectionState
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.VpnSettings
import com.zenvyra.app.data.model.VpnStatus
import com.zenvyra.app.data.net.ProxyTester
import com.zenvyra.app.data.net.ProxyCandidateSelector
import com.zenvyra.app.util.Format
import com.zenvyra.app.util.TunAddresses
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class ProxyVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val listeners = RemoteCallbackList<IVpnStateListener>()
    private val transitionMutex = Mutex()

    private lateinit var coreManager: CoreManager
    private var tunInterface: ParcelFileDescriptor? = null
    private var connectJob: Job? = null
    private var statsJob: Job? = null
    private var healthJob: Job? = null
    /** Bumped whenever a new health monitor starts so stale loops exit. */
    @Volatile private var healthGeneration: Long = 0L
    private var failoverIndex = 0
    private var lastSettings: VpnSettings = VpnSettings()
    private var lastProfile: ProxyProfile? = null

    @Volatile
    private var wantConnected = false

    @Volatile
    private var pendingReconnect = false
    /** True after a permanent config error (e.g. plaintext VLESS). Blocks auto-reconnect loops. */
    private var lastConfigFailure = false

    @Volatile
    private var exitIp: String? = null

    @Volatile
    private var exitCountry: String? = null

    @Volatile
    private var currentNetwork: Network? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var status = VpnStatus()

    private val binder = object : IVpnService.Stub() {
        override fun getStatus(): String = ServiceJson.encode(this@ProxyVpnService.status)

        override fun registerListener(listener: IVpnStateListener?) {
            if (listener == null) return
            listeners.register(listener)
            runCatching { listener.onStateChanged(ServiceJson.encode(this@ProxyVpnService.status)) }
        }

        override fun unregisterListener(listener: IVpnStateListener?) {
            if (listener == null) return
            listeners.unregister(listener)
        }
    }

    override fun onCreate() {
        super.onCreate()
        com.zenvyra.app.util.DiagLog.log(this, "service onCreate")
        coreManager = CoreManager(filesDir, log = { com.zenvyra.app.util.DiagLog.log(this, it) })
        createNotificationChannel()
        registerNetworkWatcher()
    }

    override fun onBind(intent: Intent?): IBinder? {
        // The system binds with VpnService.SERVICE_INTERFACE and expects the
        // framework's internal Callback binder. The UI uses a private action
        // for its typed status interface.
        return when (intent?.action) {
            VpnService.SERVICE_INTERFACE -> super.onBind(intent)
            VpnContract.ACTION_BIND_STATUS -> binder
            else -> null
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        com.zenvyra.app.util.DiagLog.log(this, "onStartCommand action=${intent?.action}")
        when (intent?.action) {
            VpnContract.ACTION_CONNECT -> handleConnectIntent(intent)
            VpnContract.ACTION_DISCONNECT -> {
                wantConnected = false
                lastConfigFailure = false
                pendingReconnect = false
                startForegroundCompat(
                    buildNotification(
                        title = "Disconnecting…",
                        text = status.profileName ?: getString(R.string.app_name),
                        ongoing = true
                    )
                )
                connectJob?.cancel()
                scope.launch {
                    transitionMutex.withLock { disconnectLocked(stopService = true) }
                }
            }
            VpnContract.ACTION_RECHECK -> handleRecheck()
            else -> {
                if (intent?.action == VpnService.SERVICE_INTERFACE && !status.isActive) {
                    // Started by Android's Always-on VPN: bring back the last connection.
                    val last = LastConnect.load(this)
                    if (last != null) {
                        com.zenvyra.app.util.DiagLog.log(this, "always-on start -> reconnecting last profile")
                        startConnect(last.first, last.second)
                    } else {
                        stopSelf()
                    }
                } else if (!status.isActive) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Notification action: re-rank saved candidates (when connected) or reconnect the last server. */
    private fun handleRecheck() {
        val saved = LastConnect.load(this)
        val profile = lastProfile ?: saved?.first
        if (profile == null) {
            if (!status.isActive) stopSelf()
            return
        }
        // Prefer live session settings only when this process still owns the same profile.
        // After process death, restore the matching settings from LastConnect (not defaults).
        val settings = when {
            lastProfile?.id == profile.id -> lastSettings
            saved != null && saved.first.id == profile.id -> saved.second
            saved != null -> saved.second
            else -> lastSettings
        }
        lastProfile = profile
        lastSettings = settings
        wantConnected = true
        startForegroundCompat(
            buildNotification(
                title = "Rechecking…",
                text = profile.name,
                ongoing = true
            )
        )
        connectJob?.cancel()
        connectJob = scope.launch {
            val target = if (status.state == ConnectionState.CONNECTED) {
                pickBestCandidate() ?: profile
            } else {
                profile
            }
            transitionMutex.withLock { connect(target, settings) }
        }
    }

    private fun handleConnectIntent(intent: Intent) {
        val profile = ServiceJson.decode<ProxyProfile>(intent.getStringExtra(VpnContract.EXTRA_PROFILE))
        val settings = ServiceJson.decode<VpnSettings>(intent.getStringExtra(VpnContract.EXTRA_SETTINGS))
            ?.normalized()
        if (profile == null || settings == null) {
            startForegroundCompat(
                buildNotification(
                    title = "Connection failed",
                    text = "Missing profile configuration",
                    ongoing = true
                )
            )
            publishStatus(
                VpnStatus(
                    state = ConnectionState.ERROR,
                    error = "Missing profile configuration"
                )
            )
            stopSelf()
            return
        }

        startConnect(profile, settings)
    }

    private fun startConnect(profile: ProxyProfile, settings: VpnSettings) {
        lastSettings = settings
        lastProfile = profile
        wantConnected = true
        lastConfigFailure = false
        LastConnect.save(this, profile, settings)
        // This must happen before any blocking work on Android 8+.
        startForegroundCompat(
            buildNotification(
                title = getString(R.string.notification_title_connecting),
                text = "${profile.name} • ${profile.protocol.displayName}",
                ongoing = true
            )
        )

        connectJob?.cancel()
        connectJob = scope.launch {
            val candidates = LastConnect.loadCandidates(this@ProxyVpnService)
                .ifEmpty { listOf(profile) }
                .distinctBy { it.id }
            var connectedAny = false
            for ((index, candidate) in candidates.withIndex()) {
                if (!wantConnected) break
                startForegroundCompat(
                    buildNotification(
                        title = if (index == 0) getString(R.string.notification_title_connecting) else "Trying another server",
                        text = "${candidate.name} • ${candidate.protocol.displayName}",
                        ongoing = true
                    )
                )
                val connected = transitionMutex.withLock { connect(candidate, settings, keepForegroundOnFailure = true) }
                if (connected) {
                    connectedAny = true
                    break
                }
                if (index < candidates.lastIndex && wantConnected) {
                    com.zenvyra.app.util.DiagLog.log(
                        this@ProxyVpnService,
                        "initial connect failed; trying candidate ${index + 2}/${candidates.size}: ${candidates[index + 1].name}"
                    )
                }
            }
            if (!connectedAny && wantConnected) {
                val holding = tunInterface != null && lastSettings.killSwitch
                val message = if (holding) {
                    "Couldn't connect. Internet is paused until you try again or stop."
                } else {
                    "Couldn't connect to this server."
                }
                publishStatus(
                    VpnStatus(
                        state = ConnectionState.ERROR,
                        profileId = lastProfile?.id,
                        profileName = lastProfile?.name,
                        error = message,
                        killSwitchHolding = holding
                    )
                )
                updateNotification(buildNotification(title = "Connection failed", text = message, ongoing = false), force = true)
                runCatching { ServiceCompat.stopForeground(this@ProxyVpnService, ServiceCompat.STOP_FOREGROUND_DETACH) }
            }
        }
    }

    private suspend fun connect(
        profile: ProxyProfile,
        settings: VpnSettings,
        keepForegroundOnFailure: Boolean = false
    ): Boolean {
        return try {
            // Switch / retry handoff: stop the old core but KEEP the TUN open as a
            // blackhole until the new interface is established. Closing the TUN first
            // is what creates the brief plain-network leak window when a server is down
            // and the user picks another one.
            if (status.isActive || tunInterface != null) {
                cleanupTransport(keepTun = true)
            }
            lastSettings = settings
            if (!hasInternet()) {
                pendingReconnect = true
                throw CoreException("No internet connection. Turn on Wi-Fi or mobile data and Zenvyra will connect automatically.")
            }
            pendingReconnect = false
            exitIp = null
            exitCountry = null
            publishStatus(
                VpnStatus(
                    state = ConnectionState.CONNECTING,
                    profileId = profile.id,
                    profileName = profile.name,
                    protocol = profile.protocol.displayName,
                    server = profile.endpoint
                )
            )

            // Build, structurally validate and ask Xray to construct the
            // config before installing a VPN interface. TUN stays held so apps
            // cannot use the plain network during this work.
            val prepared = coreManager.prepare(profile, settings) { fd -> protect(fd) }

            val builder = buildVpnInterface(profile, settings)
            val previousTun = tunInterface
            val pfd = builder.establish()
                ?: throw CoreException("Android refused to establish the TUN interface")
            tunInterface = pfd
            // New interface is live; drop the old handle if Android gave us a new one.
            if (previousTun != null && previousTun !== pfd) runCatching { previousTun.close() }
            updateUnderlyingNetwork()
            Log.i(
                TAG,
                "TUN created fd=${pfd.fd} mtu=${settings.mtu} " +
                    "ipv4=${TunAddresses.normalizeIpv4(settings.ipv4Address)} " +
                    "ipv6=${settings.ipv6Enabled} protocol=${profile.protocol.displayName} " +
                    "socks=127.0.0.1:${prepared.socksPort}"
            )

            // Required order: bridge first (with the raw fd + SOCKS port),
            // then the core, then wait for the listener before CONNECTED.
            coreManager.start(prepared, pfd.fd)

            // Keep the service's source of truth aligned with the profile that
            // actually reached CONNECTED (including automatic failover attempts).
            lastProfile = profile
            lastSettings = settings
            LastConnect.save(this, profile, settings)
            publishStatus(
                VpnStatus(
                    state = ConnectionState.CONNECTED,
                    profileId = profile.id,
                    profileName = profile.name,
                    protocol = profile.protocol.displayName,
                    server = profile.endpoint,
                    connectedSince = System.currentTimeMillis()
                )
            )
            lastConfigFailure = false
            pendingReconnect = false
            com.zenvyra.app.util.DiagLog.log(this, "connect OK")
            startStatsLoop()
            startExitProbe(profile.id, prepared.socksPort)
            startHealthMonitor(prepared.socksPort)
            true
        } catch (cancelled: CancellationException) {
            // Cancellation is not a user-facing failure; release unless still switching.
            cleanupTransport(keepTun = holdTunOnFailure())
            throw cancelled
        } catch (error: Throwable) {
            com.zenvyra.app.util.DiagLog.log(this, "connect FAILED: ${android.util.Log.getStackTraceString(error)}")
            val raw = error.message.orEmpty()
            val noInternet = raw.contains("No internet", ignoreCase = true)
            val configFail = raw.contains("without TLS", ignoreCase = true) ||
                raw.contains("prohibited", ignoreCase = true) ||
                raw.contains("no valid outbound", ignoreCase = true) ||
                raw.contains("failed to parse json", ignoreCase = true) ||
                raw.contains("failed to build outbound", ignoreCase = true)
            lastConfigFailure = configFail
            // Hold only for transient tunnel failures. Config errors must not
            // leave a pause that network callbacks keep retrying.
            val keepTun = holdTunOnFailure() && !noInternet && !configFail
            cleanupTransport(keepTun = keepTun)
            val message = when {
                configFail && raw.contains("without TLS", ignoreCase = true) ->
                    "This server has no encryption. Choose another server."
                configFail ->
                    "This server's settings are invalid. Choose another server."
                else -> raw.lineSequence().firstOrNull()?.take(140)
                    ?: "Couldn't connect to this server"
            }
            if (!keepForegroundOnFailure) {
                // Single attempt finished: surface status once.
                publishStatus(
                    VpnStatus(
                        state = ConnectionState.ERROR,
                        profileId = profile.id,
                        profileName = profile.name,
                        protocol = profile.protocol.displayName,
                        server = profile.endpoint,
                        error = if (keepTun) {
                            "Couldn't connect. Internet is paused until you try again or stop."
                        } else {
                            message
                        },
                        killSwitchHolding = keepTun && tunInterface != null
                    )
                )
                updateNotification(
                    buildNotification(
                        title = "Connection failed",
                        text = message,
                        ongoing = false
                    ),
                    force = true
                )
                runCatching {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                }
            }
            // Multi-candidate path: keep TUN held if configured; caller publishes once at end.
            false
        }
    }

    /** One request through the tunnel's own SOCKS port tells us where traffic really exits. */
    private fun startExitProbe(profileId: String, port: Int) {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ip = fetchExitIp(port) ?: return@launch
            exitIp = ip
            exitCountry = com.zenvyra.app.util.GeoIp.lookup(this@ProxyVpnService, ip)
            val current = status
            if (current.state == ConnectionState.CONNECTED && current.profileId == profileId) {
                publishStatus(current.copy(exitIp = exitIp, exitCountry = exitCountry))
            }
        }
    }

    private fun fetchExitIp(port: Int): String? {
        val proxy = java.net.Proxy(
            java.net.Proxy.Type.SOCKS,
            java.net.InetSocketAddress("127.0.0.1", port)
        )
        for (url in listOf("https://api.ipify.org", "https://checkip.amazonaws.com")) {
            try {
                val conn = java.net.URL(url).openConnection(proxy) as java.net.HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                val text = try {
                    conn.inputStream.bufferedReader().use { it.readText() }.trim()
                } finally {
                    conn.disconnect()
                }
                if (Regex("^[0-9a-fA-F:.]{3,45}$").matches(text)) return text
            } catch (_: Exception) {
                // try the next source
            }
        }
        return null
    }

    private fun hasInternet(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun updateUnderlyingNetwork() {
        if (tunInterface == null) return
        runCatching { setUnderlyingNetworks(currentNetwork?.let { arrayOf(it) }) }
    }

    /**
     * This process is excluded from its own VPN, so the default network seen
     * here is always the real Wi-Fi / mobile network.
     */
    private fun registerNetworkWatcher() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onNetworkAvailable(network)

            override fun onLost(network: Network) {
                // A callback for an old network can arrive after a replacement
                // network is already active. Only clear the currently selected
                // network, then tell Android to stop advertising the lost one
                // as the VPN's underlying transport.
                if (network == currentNetwork) {
                    currentNetwork = null
                    updateUnderlyingNetwork()
                    com.zenvyra.app.util.DiagLog.log(
                        this@ProxyVpnService,
                        "underlying network lost; waiting for replacement"
                    )
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun onNetworkAvailable(network: Network) {
        val previous = currentNetwork
        currentNetwork = network
        if (previous == network) return
        val profile = lastProfile ?: return
        if (!wantConnected) return
        val settings = lastSettings
        updateUnderlyingNetwork()
        // Establishing or tearing down the VPN makes Android fire network callbacks.
        // Reconnecting from ERROR / kill-switch hold caused:
        //   fail → pause → "network changed" → fail → pause (loop).
        // Only auto-reconnect when we were already CONNECTED, or when we were
        // waiting for internet (pendingReconnect). Never after a config rejection.
        if (lastConfigFailure) return
        if (status.state == ConnectionState.CONNECTING ||
            status.state == ConnectionState.DISCONNECTING
        ) {
            return
        }
        val shouldReconnect = pendingReconnect ||
            (settings.reconnectOnNetworkChange && status.state == ConnectionState.CONNECTED)
        if (!shouldReconnect) return
        com.zenvyra.app.util.DiagLog.log(this, "network changed -> reconnecting")
        connectJob?.cancel()
        connectJob = scope.launch {
            delay(1_500L)
            if (!wantConnected || lastConfigFailure) return@launch
            if (status.state != ConnectionState.CONNECTED && !pendingReconnect) return@launch
            val target = if (settings.qualityRecheckOnNetworkChange) {
                pickBestCandidate() ?: profile
            } else profile
            transitionMutex.withLock { connect(target, settings) }
        }
    }

    /**
     * Re-test saved candidates through their actual proxy protocols after a network change.
     * This correctly handles Hysteria2/QUIC and does not mistake an open TCP port for a
     * working proxy. Failed candidates are excluded; if all fail, caller reconnects the
     * existing profile rather than silently switching to an unverified one.
     */
    private suspend fun pickBestCandidate(): ProxyProfile? {
        val candidates = LastConnect.loadCandidates(this)
            .ifEmpty { listOfNotNull(lastProfile) }
        if (candidates.isEmpty()) return null
        return try {
            val shortlist = ProxyCandidateSelector.buildShortlist(candidates).ifEmpty { candidates.take(1) }
            val results = withContext(Dispatchers.IO) { ProxyTester().testHttp(shortlist) }
            shortlist.asSequence()
                .mapNotNull { profile -> results[profile.id]?.let { profile to it } }
                .minByOrNull { it.second }
                ?.first
                ?.also { winner ->
                    com.zenvyra.app.util.DiagLog.log(
                        this,
                        "network recheck: proxy-tested ${results.values.count { it != null }}/${shortlist.size}; selected ${winner.name}"
                    )
                }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            com.zenvyra.app.util.DiagLog.log(this, "network proxy recheck failed: ${error.message}")
            null
        }
    }

    private fun startHealthMonitor(socksPort: Int) {
        healthJob?.cancel()
        if (!lastSettings.autoFailover) return
        val generation = ++healthGeneration
        val monitoredProfileId = lastProfile?.id
        healthJob = scope.launch(Dispatchers.IO) {
            // First probe after the tunnel has had time to settle; then every 60s while healthy.
            delay(20_000L)
            var misses = 0
            while (
                isActive &&
                wantConnected &&
                generation == healthGeneration &&
                status.state == ConnectionState.CONNECTED &&
                lastProfile?.id == monitoredProfileId
            ) {
                // Exit-IP lookup is informational only. Failover requires a failed
                // protocol-level response test (ProxyTester), not a third-party IP API.
                val healthy = probeProxyHealth()
                if (healthy) {
                    misses = 0
                    if (status.state == ConnectionState.CONNECTED && status.error != null) {
                        publishStatus(status.copy(error = null))
                    }
                    // Refresh exit metadata opportunistically; failure does not count as a miss.
                    val ip = runCatching { fetchExitIp(socksPort) }.getOrNull()
                    if (ip != null && status.state == ConnectionState.CONNECTED) {
                        exitIp = ip
                        exitCountry = com.zenvyra.app.util.GeoIp.lookup(this@ProxyVpnService, ip)
                        publishStatus(status.copy(exitIp = exitIp, exitCountry = exitCountry))
                    }
                    delay(60_000L)
                } else {
                    misses++
                    if (misses >= 3) {
                        com.zenvyra.app.util.DiagLog.log(
                            this@ProxyVpnService,
                            "health: 3 proxy response tests failed -> scheduling failover"
                        )
                        // Run failover on a separate job so cancelling this monitor
                        // (startHealthMonitor from a successful reconnect) cannot
                        // cancel the failover work mid-flight.
                        scope.launch { attemptFailover() }
                        break
                    }
                    delay(8_000L)
                }
            }
        }
    }

    /**
     * Concurrent TCP reachability for failover shortlisting. Hysteria2 is excluded by callers.
     * Bounded parallelism keeps the VPN process responsive during failover.
     */
    private suspend fun concurrentTcpAlive(profiles: List<com.zenvyra.app.data.model.ProxyProfile>): Set<String> {
        if (profiles.isEmpty()) return emptySet()
        return withContext(Dispatchers.IO) {
            val gate = Semaphore(16)
            coroutineScope {
                profiles.map { profile ->
                    async {
                        gate.withPermit {
                            val ok = runCatching {
                                java.net.Socket().use { socket ->
                                    socket.soTimeout = 2_000
                                    socket.connect(
                                        java.net.InetSocketAddress(profile.server, profile.port),
                                        2_000
                                    )
                                }
                                true
                            }.getOrDefault(false)
                            if (ok) profile.id else null
                        }
                    }
                }.awaitAll().filterNotNull().toSet()
            }
        }
    }

    /**
     * Confirms the active server still answers through its real protocol path.
     * Exit-IP HTTP services are not used here — they can fail while the proxy works.
     */
    private suspend fun probeProxyHealth(): Boolean {
        val profile = lastProfile ?: return false
        return runCatching {
            val results = com.zenvyra.app.data.net.ProxyTester().testHttp(listOf(profile))
            results[profile.id] != null
        }.getOrDefault(false)
    }

    private suspend fun attemptFailover() {
        if (!lastSettings.autoFailover || !wantConnected) return
        val candidates = LastConnect.loadCandidates(this)
            .ifEmpty { listOfNotNull(lastProfile) }
        if (candidates.size <= 1) {
            // No alternate profile exists. Health-probe failures alone do not prove
            // that the active VPN interface or proxy process has stopped. Keep the
            // connected state (and therefore the correct Start/Stop control) while
            // surfacing a recoverable warning. The monitor will retry the probe.
            if (status.state == ConnectionState.CONNECTED) {
                publishStatus(
                    status.copy(
                        error = "Proxy health checks failed. The VPN tunnel is still active; checking again."
                    )
                )
            }
            return
        }
        val currentId = lastProfile?.id
        val alternates = candidates.filter { it.id != currentId }
        if (alternates.isEmpty()) return

        // Stage A: concurrent TCP pre-check (skip Hysteria2 — UDP/QUIC only).
        val tcpAlive = concurrentTcpAlive(alternates)
        val tcpPassed = alternates.filter {
            it.protocol == com.zenvyra.app.data.model.ProxyProtocol.HYSTERIA2 || it.id in tcpAlive
        }
        val pool = tcpPassed.ifEmpty { alternates }

        // Stage B: real proxy response test (generate_204 via each server's protocol).
        val ranked = try {
            val results = withContext(Dispatchers.IO) {
                com.zenvyra.app.data.net.ProxyTester().testHttp(pool.take(12))
            }
            pool.asSequence()
                .mapNotNull { p -> results[p.id]?.let { p to it } }
                .sortedBy { it.second }
                .map { it.first }
                .toList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        val ordered = ranked.ifEmpty { pool } + candidates.filter { it.id == currentId }
        for (profile in ordered) {
            if (!wantConnected) return
            if (profile.id == currentId) continue
            com.zenvyra.app.util.DiagLog.log(this, "failover -> ${profile.name}")
            publishStatus(
                status.copy(
                    state = ConnectionState.CONNECTING,
                    profileId = profile.id,
                    profileName = profile.name,
                    error = "Failing over…"
                )
            )
            transitionMutex.withLock {
                connect(profile, lastSettings)
            }
            if (status.state == ConnectionState.CONNECTED) {
                return
            }
        }
        val holding = tunInterface != null && lastSettings.killSwitch
        publishStatus(
            VpnStatus(
                state = ConnectionState.ERROR,
                profileId = lastProfile?.id,
                profileName = lastProfile?.name,
                error = if (holding) {
                    "Couldn't connect. Internet is paused until you try again or stop."
                } else {
                    "Couldn't connect to this server."
                },
                killSwitchHolding = holding
            )
        )
    }

    private fun buildVpnInterface(profile: ProxyProfile, settings: VpnSettings): Builder {
        val builder = Builder()
            .setSession(getString(R.string.vpn_session_name))
            .setMtu(settings.mtu.coerceIn(1280, 9000))
            .setBlocking(true)
            .addAddress(TunAddresses.normalizeIpv4(settings.ipv4Address), 32)
            .addRoute("0.0.0.0", 0)

        // Always capture the entire IPv6 address space. Never omit this route:
        // doing so would let IPv6 use the physical network outside the VPN.
        // When IPv6 forwarding is disabled, tun2socks receives no IPv6 tunnel
        // address and drops the captured packets instead of leaking them.
        // During server switch the previous TUN stays open (blackhole) until this
        // new interface is established, so IPv6 cannot fall through either.
        builder.addAddress(TunAddresses.IPV6_ADDRESS, 128)
        builder.addRoute("::", 0)

        // Android's resolver sends DNS to this address through the TUN. Xray
        // routes port-53 traffic to its DNS module in DoH mode; the configured
        // provider endpoint itself is supplied separately to Xray.
        builder.addDnsServer(TunAddresses.normalizeDns(settings.dns))
        builder.setConfigureIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        when (settings.perAppMode) {
            com.zenvyra.app.data.model.PerAppMode.ALLOW -> {
                val installed = settings.perAppPackages
                    .filter { it != packageName }
                    .count { addAllowedPackage(builder, it) }
                if (installed == 0) {
                    throw CoreException(
                        "Select at least one installed app for allow-list routing"
                    )
                }
            }
            com.zenvyra.app.data.model.PerAppMode.DISALLOW -> {
                builder.addDisallowedApplication(packageName)
                settings.perAppPackages
                    .filter { it != packageName }
                    .forEach { addDisallowedPackage(builder, it) }
            }
            com.zenvyra.app.data.model.PerAppMode.OFF -> {
                builder.addDisallowedApplication(packageName)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }
        return builder
    }

    private fun addAllowedPackage(builder: Builder, packageName: String): Boolean {
        return try {
            builder.addAllowedApplication(packageName)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            // App was uninstalled since it was selected.
            false
        }
    }

    private fun addDisallowedPackage(builder: Builder, packageName: String) {
        try {
            builder.addDisallowedApplication(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            // App was uninstalled since it was selected.
        }
    }

    private fun startStatsLoop() {
        statsJob?.cancel()
        statsJob = scope.launch {
            var previousUpload = 0L
            var previousDownload = 0L
            var previousNanos = System.nanoTime()
            var tick = 0L
            while (isActive && status.state == ConnectionState.CONNECTED) {
                delay(1_000L)
                val snapshot = coreManager.stats()
                val now = System.nanoTime()
                val seconds = ((now - previousNanos) / 1_000_000_000.0).coerceAtLeast(0.1)
                val uploadSpeed = ((snapshot.uploadBytes - previousUpload).coerceAtLeast(0L) / seconds).toLong()
                val downloadSpeed = ((snapshot.downloadBytes - previousDownload).coerceAtLeast(0L) / seconds).toLong()
                previousUpload = snapshot.uploadBytes
                previousDownload = snapshot.downloadBytes
                previousNanos = now
                val current = status
                if (current.state != ConnectionState.CONNECTED) break
                publishStatus(
                    current.copy(
                        uploadBytes = snapshot.uploadBytes,
                        downloadBytes = snapshot.downloadBytes,
                        uploadSpeed = uploadSpeed,
                        downloadSpeed = downloadSpeed,
                        exitIp = exitIp,
                        exitCountry = exitCountry
                    ),
                    updateNotification = tick % 5L == 0L
                )
                tick++
            }
        }
    }

    private suspend fun disconnectInternal(stopService: Boolean = true) {
        transitionMutex.withLock { disconnectLocked(stopService) }
    }

    private suspend fun disconnectLocked(stopService: Boolean) {
        if (status.state == ConnectionState.DISCONNECTED && tunInterface == null && !status.killSwitchHolding) {
            if (stopService) stopSelf()
            return
        }
        publishStatus(status.copy(state = ConnectionState.DISCONNECTING, killSwitchHolding = false))
        statsJob?.cancel()
        statsJob = null
        healthJob?.cancel()
        healthJob = null
        healthGeneration++ // invalidate any in-flight monitor loop
        // Explicit disconnect (user stop / wantConnected cleared) always releases the TUN.
        // Mid-switch with kill switch still holds only until connect() runs and clears it.
        val userStop = stopService || !wantConnected
        val keepTun = !userStop && lastSettings.killSwitch
        cleanupTransport(keepTun = keepTun)
        if (userStop || !keepTun) {
            if (tunInterface != null) {
                runCatching { tunInterface?.close() }
                tunInterface = null
            }
            publishStatus(VpnStatus(state = ConnectionState.DISCONNECTED))
            if (stopService) {
                destroyForeground()
                stopSelf()
            }
        } else {
            publishStatus(
                VpnStatus(
                    state = ConnectionState.DISCONNECTING,
                    profileId = lastProfile?.id,
                    profileName = lastProfile?.name,
                    killSwitchHolding = tunInterface != null
                )
            )
        }
    }

    /**
     * Stops the core and tun2socks. When [keepTun] is true (kill switch), the TUN
     * stays open with nobody reading it so traffic cannot leak to the plain network.
     * [connect] keeps the TUN (keepTun=true) during a switch so IPv4/IPv6 cannot use the plain network while the next interface is prepared.
     */
    private suspend fun cleanupTransport(keepTun: Boolean = false) {
        withTimeoutOrNull(8_000L) { runCatching { coreManager.stop() } }
        if (!keepTun) {
            runCatching { tunInterface?.close() }
            tunInterface = null
        }
    }

    /** Hold a blackhole TUN after failure only while the user still wants a tunnel and kill switch is on. */
    private fun holdTunOnFailure(): Boolean = wantConnected && lastSettings.killSwitch

    override fun onRevoke() {
        wantConnected = false
        pendingReconnect = false
        connectJob?.cancel()
        scope.launch { disconnectInternal() }
    }

    override fun onDestroy() {
        runCatching {
            networkCallback?.let { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(it) }
        }
        connectJob?.cancel()
        statsJob?.cancel()
        runBlocking {
            withTimeoutOrNull(4_000L) {
                runCatching { coreManager.stop() }
            }
        }
        runCatching { tunInterface?.close() }
        tunInterface = null
        listeners.kill()
        runCatching { destroyForeground() }
        scope.cancel()
        super.onDestroy()
    }

    private fun publishStatus(newStatus: VpnStatus, updateNotification: Boolean = false) {
        val previousState = status.state
        status = newStatus
        val payload = ServiceJson.encode(newStatus)
        val count = listeners.beginBroadcast()
        try {
            for (index in 0 until count) {
                runCatching { listeners.getBroadcastItem(index).onStateChanged(payload) }
            }
        } finally {
            listeners.finishBroadcast()
        }
        val stateChanged = previousState != newStatus.state
        if (stateChanged) {
            runCatching { com.zenvyra.app.tile.ToggleWidgetProvider.refresh(this) }
        }
        if (updateNotification || stateChanged) {
            val title = when (newStatus.state) {
                ConnectionState.CONNECTED -> getString(R.string.notification_title_connected)
                ConnectionState.CONNECTING -> getString(R.string.notification_title_connecting)
                ConnectionState.ERROR -> "Connection failed"
                else -> getString(R.string.app_name)
            }
            updateNotification(
                buildNotification(title, notificationText(newStatus), ongoing = newStatus.isActive),
                force = stateChanged
            )
        }
    }

    private fun notificationText(status: VpnStatus): String {
        val profile = status.profileName ?: getString(R.string.app_name)
        return when (status.state) {
            ConnectionState.CONNECTED -> buildString {
                append(profile)
                status.protocol?.let { append(" • ").append(it) }
                append('\n')
                append("↑ ").append(Format.speed(status.uploadSpeed))
                append("   ↓ ").append(Format.speed(status.downloadSpeed))
            }
            ConnectionState.ERROR -> status.error ?: "Unknown error"
            else -> "$profile • ${status.protocol ?: "VPN"}"
        }
    }

    private fun buildNotification(title: String, text: String, ongoing: Boolean): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ProxyVpnService::class.java).setAction(VpnContract.ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, VpnContract.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text.lineSequence().firstOrNull() ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(R.drawable.ic_notification, getString(R.string.notification_action_disconnect), disconnectIntent)
            .addAction(
                R.drawable.ic_notification,
                if (status.state == ConnectionState.CONNECTED) "Recheck" else "Connect",
                PendingIntent.getService(
                    this,
                    2,
                    Intent(this, ProxyVpnService::class.java).setAction(VpnContract.ACTION_RECHECK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, VpnContract.NOTIFICATION_ID, notification, type)
    }

    private fun updateNotification(notification: Notification, force: Boolean = false) {
        if (!force && !lastSettings.notificationUpdates) return
        val manager = ContextCompat.getSystemService(this, NotificationManager::class.java) ?: return
        manager.notify(VpnContract.NOTIFICATION_ID, notification)
    }

    private fun destroyForeground() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = ContextCompat.getSystemService(this, NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            VpnContract.NOTIFICATION_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "ZenvyraPipeline"
    }
}
