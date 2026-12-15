package com.zenvyra.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.zenvyra.app.service.LastConnect
import com.zenvyra.app.data.model.PerAppMode
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.VpnSettings
import com.zenvyra.app.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import com.zenvyra.app.data.model.ConnectionState
import com.zenvyra.app.data.model.ProfileFilter
import com.zenvyra.app.util.Countries
import com.zenvyra.app.data.model.DetectedImport
import com.zenvyra.app.data.model.ImportRequest
import com.zenvyra.app.data.model.ImportRequests
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.zenvyra.app.ui.vm.SmartConnectHelper
import com.zenvyra.app.ui.vm.CountryHelper
import com.zenvyra.app.ui.vm.PostUpdateHelper
import com.zenvyra.app.ui.diagnose.DiagnoseReport
import com.zenvyra.app.ui.diagnose.DiagnoseRunner

class AppViewModel(private val container: AppContainer) : ViewModel() {
    private val store = container.store
    val lastConnectedProfileId: StateFlow<String?> = store.lastConnectedProfileId
    private val smartHelper = SmartConnectHelper(store, container.profileRepository)
    private val countryHelper = CountryHelper(store, container.appContext)
    private val diagnoseRunner = DiagnoseRunner(
        container.appContext,
        container.vpnController,
        httpProbe = { profile ->
            val ms = runCatching {
                container.profileRepository.testHttp(listOf(profile))[profile.id]
            }.getOrNull()
            ms to com.zenvyra.app.data.net.ProxyTester.lastErrors[profile.id]
        }
    )


    val uiState: StateFlow<UiState> = combine(
        store.profiles,
        store.subscriptions,
        store.selectedProfileId,
        container.vpnController.status,
        store.settings
    ) { profiles, subscriptions, selectedId, vpnStatus, settings ->
        UiState(
            profiles = profiles,
            subscriptions = subscriptions,
            selectedProfile = profiles.firstOrNull { it.id == selectedId },
            vpnStatus = vpnStatus,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UiState(
            profiles = store.profiles.value,
            subscriptions = store.subscriptions.value,
            selectedProfile = store.selectedProfile(),
            vpnStatus = container.vpnController.status.value,
            settings = store.settings.value
        )
    )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _refreshingIds = MutableStateFlow<Set<String>>(emptySet())
    val refreshingIds: StateFlow<Set<String>> = _refreshingIds.asStateFlow()

    private val _subscriptionPreview = MutableStateFlow<com.zenvyra.app.data.repo.SubscriptionRepository.RefreshPreview?>(null)
    val subscriptionPreview: StateFlow<com.zenvyra.app.data.repo.SubscriptionRepository.RefreshPreview?> = _subscriptionPreview.asStateFlow()

    private val _testingIds = MutableStateFlow<Set<String>>(emptySet())
    val testingIds: StateFlow<Set<String>> = _testingIds.asStateFlow()

    private var bulkTestJob: Job? = null
    private var testGeneration = 0
    private val individualTestJobs = mutableSetOf<Job>()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    fun selectProfile(profileId: String) {
        if (uiState.value.vpnStatus.isActive) {
            emit("Disconnect before switching servers", isError = true)
            return
        }
        store.selectProfile(profileId)
    }

    /**
     * Tapping a node in Profiles: select it, and if the VPN is already up on a
     * different node, switch the tunnel over to this one (disconnect, then reconnect).
     */
    fun chooseProfile(profileId: String) {
        val profile = store.profiles.value.firstOrNull { it.id == profileId } ?: return
        val status = container.vpnController.status.value
        // Manual selection and Smart Connect are mutually exclusive. Persist both
        // changes together so the UI immediately reflects the manual override.
        store.updateSettings(
            store.settings.value.copy(
                pinnedProfileId = profileId,
                smartConnectEnabled = false
            )
        )
        smartJob?.cancel()
        _smartProgress.value = null
        findJob?.cancel()
        _findingProgress.value = null
        store.selectProfile(profileId)
        // Already on this server and the tunnel is up — nothing to do.
        if (status.isActive && status.profileId == profileId) return
        // Live tunnel or kill-switch hold: fully stop, wait until the TUN is gone,
        // then start the chosen server. A hot switch left the previous core half
        // torn down and produced "no valid outbound" config failures for VLESS.
        if (status.isActive || status.killSwitchHolding) {
            LastConnect.saveCandidates(container.appContext, listOf(profile))
            viewModelScope.launch { reconnectToSelectedServer(reason = "switch") }
        }
    }

    fun connect() {
        val state = uiState.value
        com.zenvyra.app.util.DiagLog.log(container.appContext, "vm.connect profile=${state.selectedProfile?.name}")
        val profile = state.selectedProfile
        if (profile == null) {
            emit("Import a subscription or share link first", isError = true, sticky = true)
            return
        }
        if (state.settings.perAppMode == PerAppMode.ALLOW && state.settings.perAppPackages.isEmpty()) {
            emit("Select at least one app for allow-list routing", isError = true)
            return
        }
        LastConnect.saveCandidates(container.appContext, listOf(profile))
        container.vpnController.connect(profile, state.settings)
    }

    fun disconnect() {
        smartJob?.cancel()
        _smartProgress.value = null
        findJob?.cancel()
        _findingProgress.value = null
        smartHelper.clearProgress()
        container.vpnController.disconnect()
    }

    private var smartJob: Job? = null
    /** Serializes country/random reconnects so rapid taps cannot stack. */
    private var switchJob: Job? = null
    private var findJob: Job? = null
    private val _findingProgress = MutableStateFlow<String?>(null)
    val findingProgress: StateFlow<String?> = _findingProgress.asStateFlow()

    fun setHomeCountry(country: String) {
        smartJob?.cancel()
        _smartProgress.value = null
        smartHelper.clearProgress()
        findJob?.cancel()
        _findingProgress.value = null
        // Cancel any in-flight country/random switch so rapid taps do not stack reconnects.
        switchJob?.cancel()
        val randomMode = country.isBlank()
        store.updateSettings(
            store.settings.value.copy(
                homeCountry = if (randomMode) "" else country,
                homeCountryRandom = randomMode,
                pinnedProfileId = ""
            )
        )
        val status = container.vpnController.status.value
        val shouldReconnect = status.isActive || status.killSwitchHolding ||
            status.state == ConnectionState.CONNECTING ||
            status.state == ConnectionState.DISCONNECTING
        if (randomMode) {
            if (store.profiles.value.isEmpty()) {
                emit("Random country unavailable: import servers first.")
                return
            }
            chooseRandomCountryAndServer(
                store.profiles.value,
                announce = !shouldReconnect,
                allowWhileConnected = true,
                forceNewDraw = true
            )
            if (shouldReconnect) {
                switchJob = viewModelScope.launch { reconnectToSelectedServer(reason = "random") }
            }
            return
        }
        val candidates = store.profiles.value.filter { ProfileFilter.matches(it, country, "") }
        val selected = candidates.randomOrNull()
        if (selected == null) {
            emit("No servers are available in ${Countries.displayName(country)}. Your country choice is saved; import servers for this country.", isError = true)
            return
        }
        store.selectProfile(selected.id)
        if (shouldReconnect) {
            switchJob = viewModelScope.launch { reconnectToSelectedServer(reason = "country") }
        } else {
            emit("Country set to ${Countries.displayName(country)}")
        }
    }

    /**
     * Disconnect the current tunnel (if any), then connect the currently selected profile.
     * Emits a single status message so country/random selection does not stack toasts.
     */
    private suspend fun reconnectToSelectedServer(reason: String = "switch") {
        val profile = store.selectedProfile() ?: return
        val countryLabel = store.settings.value.homeCountry
            .takeIf { it.isNotBlank() }
            ?.let { Countries.displayName(it) }
        val latest = store.selectedProfile() ?: profile
        if (latest.rawLink.isBlank()) {
            emit("This server link is incomplete. Update the subscription and try again.", isError = true)
            return
        }
        // Do NOT call disconnect() first. That closed the TUN and opened a
        // plain-network window (IPv4 and IPv6). connect() in the service keeps
        // the existing TUN as a blackhole until the new interface is up.
        LastConnect.saveCandidates(container.appContext, listOf(latest))
        com.zenvyra.app.util.DiagLog.log(
            container.appContext,
            "reconnect target=${latest.name} id=${latest.id} reason=$reason candidates=[${latest.id}]"
        )
        container.vpnController.connect(latest, store.settings.value)
        val message = when (reason) {
            "random" -> buildString {
                append("Random")
                if (countryLabel != null) append(" · $countryLabel")
                append(" · reconnecting to ${latest.name}")
            }
            "country" -> buildString {
                if (countryLabel != null) append("$countryLabel · ")
                append("reconnecting to ${latest.name}")
            }
            else -> "Reconnecting to ${latest.name}"
        }
        emit(message)
    }

    fun setSmartConnectEnabled(enabled: Boolean) {
        if (!enabled) {
            smartJob?.cancel()
            _smartProgress.value = null
            smartHelper.clearProgress()
        }
        store.updateSettings(store.settings.value.copy(smartConnectEnabled = enabled))
        emit(if (enabled) "Smart Connect enabled. The next Home connection will test and rank servers first." else "Smart Connect disabled. Home will use your selected server.")
    }

    fun autoSelectBest(force: Boolean) {
        if (container.vpnController.status.value.isActive || smartJob?.isActive == true || pipelineBusy) return
        val settings = store.settings.value
        val pinned = settings.pinnedProfileId
        if (!force && pinned.isNotEmpty() && store.profiles.value.any { it.id == pinned }) return
        if (settings.homeCountryRandom) {
            if (force || settings.homeCountry.isBlank()) chooseRandomCountryAndServer(store.profiles.value)
            else pickServerInCountry(settings.homeCountry)
        } else {
            pickServerInCountry(settings.homeCountry)
        }
    }

    /** In ordinary mode, select a random node strictly within the requested country. */
    private fun pickServerInCountry(country: String) {
        val candidates = store.profiles.value.filter { ProfileFilter.matches(it, country, "") }
        if (candidates.isEmpty()) {
            if (country.isNotBlank()) emit("No servers are available in ${Countries.displayName(country)}.", isError = true)
            return
        }
        if (!container.vpnController.status.value.isActive) store.selectProfile(candidates.random().id)
    }

    /**
     * Random-country policy: pick a country (and one server in it) when [homeCountry] is empty,
     * or reuse the resolved country unless [forceNewDraw] is true (user tapped Random).
     */
    private fun chooseRandomCountryAndServer(
        imported: List<ProxyProfile>,
        announce: Boolean = false,
        allowWhileConnected: Boolean = false,
        forceNewDraw: Boolean = false
    ) {
        if (imported.isEmpty()) return
        if (container.vpnController.status.value.isActive && !allowWhileConnected) return
        val settings = store.settings.value
        if (!settings.homeCountryRandom) {
            pickServerInCountry(settings.homeCountry)
            return
        }
        // Keep the previously resolved random country across reconnects, imports,
        // and background country-detection updates — unless the user explicitly
        // asked for a new Random draw.
        if (!forceNewDraw && settings.homeCountry.isNotBlank()) {
            pickServerInCountry(settings.homeCountry)
            return
        }
        val codes = imported.mapNotNull { Countries.codeFor(it) }.distinct()
        val country = codes.randomOrNull().orEmpty()
        val pool = if (country.isNotEmpty()) imported.filter { Countries.codeFor(it) == country } else imported
        val selected = pool.randomOrNull() ?: return
        store.updateSettings(settings.copy(homeCountry = country, pinnedProfileId = ""))
        store.selectProfile(selected.id)
        if (announce) {
            emit(
                if (country.isNotBlank()) "Random country: ${Countries.displayName(country)} · ${selected.name}"
                else "Random server selected: ${selected.name}"
            )
        }
    }

    private val _smartProgress = MutableStateFlow<String?>(null)
    val smartProgress: StateFlow<String?> = _smartProgress.asStateFlow()

    fun clearPinned() {
        store.updateSettings(store.settings.value.copy(pinnedProfileId = ""))
        autoSelectBest(force = true)
    }

    fun setProfileFilter(country: String, protocol: String) {
        store.updateSettings(
            store.settings.value.copy(profileFilterCountry = country, profileFilterProtocol = protocol)
        )
    }

    /**
     * Opt-in Smart Connect: TCP-screen a bounded set of eligible servers, run response
     * tests on a shortlist, then connect in measured order. Country filter is hard.
     */
    fun smartConnect() {
        if (container.vpnController.status.value.isActive) return
        val beforeSelection = store.settings.value
        if (beforeSelection.homeCountryRandom && beforeSelection.homeCountry.isBlank()) {
            chooseRandomCountryAndServer(store.profiles.value)
        }
        val settings = store.settings.value
        val country = settings.homeCountry
        val eligible = store.profiles.value.filter { ProfileFilter.matches(it, country, "") }
        if (eligible.isEmpty()) {
            val message = if (country.isBlank()) "No servers have been imported yet." else "No servers are available in ${Countries.displayName(country)}. Smart Connect will not switch countries."
            emit(message, isError = true)
            return
        }
        smartJob?.cancel()
        smartJob = viewModelScope.launch {
            _smartProgress.value = "Preparing Smart Connect…"
            val progressCollector = launch {
                smartHelper.progress.collectLatest { progress ->
                    if (progress != null) _smartProgress.value = progress
                }
            }
            try {
                val testStartedAt = System.currentTimeMillis()
                val winner = smartHelper.findBest(country, force = true)
                val refreshed = store.profiles.value.filter { ProfileFilter.matches(it, country, "") }
                // Only measurements produced by this Smart Connect run may decide its order.
                val ordered = refreshed
                    .filter { it.lastProxyTestedAt != null && it.lastProxyTestedAt >= testStartedAt && it.lastHttpLatencyMs != null }
                    .sortedBy { it.lastHttpLatencyMs }
                if (ordered.isEmpty() || winner == null) {
                    emit("No server completed a successful response test in ${country.takeIf { it.isNotBlank() }?.let(Countries::displayName) ?: "the available countries"}. A TCP check alone is not enough for Smart Connect.", isError = true)
                    return@launch
                }
                val best = winner.takeIf { candidate -> ordered.any { it.id == candidate.id } }
                    ?: ordered.first()
                store.updateSettings(store.settings.value.copy(pinnedProfileId = ""))
                store.selectProfile(best.id)
                LastConnect.saveCandidates(container.appContext, ordered)
                emit("Smart Connect selected ${best.name}. Trying the next tested server if connection setup fails.")
                container.vpnController.connect(best, store.settings.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                emit(error.message ?: "Smart Connect failed", isError = true)
            } finally {
                progressCollector.cancel()
                _smartProgress.value = null
                smartHelper.clearProgress()
            }
        }
    }

    fun connectHome() {
        val settings = store.settings.value
        val pinned = store.profiles.value.firstOrNull { it.id == settings.pinnedProfileId }
        // An explicit server choice always wins, even when Smart Connect is enabled.
        if (pinned == null && settings.smartConnectEnabled) {
            smartConnect()
            return
        }
        // Random is a selection policy, not a per-connection reroll. Once a
        // country has been resolved, keep using it across disconnect/reconnect.
        if (pinned == null && settings.homeCountryRandom && settings.homeCountry.isBlank()) {
            chooseRandomCountryAndServer(store.profiles.value)
        }
        val currentSettings = store.settings.value
        var selected = pinned ?: store.selectedProfile()
        if (pinned == null && !currentSettings.homeCountryRandom && currentSettings.homeCountry.isNotBlank() &&
            (selected == null || !ProfileFilter.matches(selected, currentSettings.homeCountry, ""))) {
            selected = store.profiles.value
                .filter { ProfileFilter.matches(it, currentSettings.homeCountry, "") }
                .randomOrNull()
            if (selected != null) store.selectProfile(selected.id)
        }
        if (selected == null) {
            val message = if (!currentSettings.homeCountryRandom && currentSettings.homeCountry.isNotBlank())
                "No servers are available in ${Countries.displayName(currentSettings.homeCountry)}. Choose another country or import servers for this one."
            else "No server is selected. Import servers first."
            emit(message, isError = true)
            return
        }
        LastConnect.saveCandidates(container.appContext, listOf(selected))
        container.vpnController.connect(selected, currentSettings)
    }


    fun refreshVpnState() {
        container.vpnController.refresh()
    }

    fun importSubscription(remark: String, url: String, headers: String = "") {
        if (url.isBlank()) {
            emit("Subscription URL is required", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                container.subscriptionRepository.addSubscription(remark, url, headers)
            }.onSuccess { result ->
                if (store.settings.value.homeCountryRandom) chooseRandomCountryAndServer(result.profiles)
                else if (store.settings.value.homeCountry.isNotBlank()) pickServerInCountry(store.settings.value.homeCountry)
                val country = store.settings.value.homeCountry
                val countryLabel = country.takeIf { it.isNotEmpty() }?.let { Countries.displayName(it) }
                emit(
                    "Imported ${result.profiles.size} server${if (result.profiles.size == 1) "" else "s"}" +
                        (countryLabel?.let { " · country set to $it" } ?: "") +
                        if (result.skippedLines > 0) " • ${result.skippedLines} skipped" else ""
                )
                // No bulk test / no full auto-rank on import.
            }.onFailure { error ->
                emit(error.message ?: "Could not import subscription", isError = true)
            }
            _isBusy.value = false
        }
    }

    fun prepareSubscriptionRefresh(subscriptionId: String) {
        if (subscriptionId in _refreshingIds.value) return
        viewModelScope.launch {
            _refreshingIds.update { it + subscriptionId }
            try {
                _subscriptionPreview.value = container.subscriptionRepository.prepareRefresh(subscriptionId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                emit(error.message ?: "Could not preview subscription update", isError = true)
            } finally {
                _refreshingIds.update { it - subscriptionId }
            }
        }
    }

    fun dismissSubscriptionPreview() {
        _subscriptionPreview.value = null
    }

    fun applySubscriptionPreview() {
        val preview = _subscriptionPreview.value ?: return
        _subscriptionPreview.value = null
        viewModelScope.launch {
            runCatching { container.subscriptionRepository.applyRefresh(preview) }
                .onSuccess { result ->
                    emit("Updated ${result.profiles.size} servers")
                    runPostUpdate(result.subscription.id)
                }
                .onFailure { error -> emit(error.message ?: "Could not apply subscription update", isError = true) }
        }
    }

    fun refreshSubscription(subscriptionId: String) = prepareSubscriptionRefresh(subscriptionId)

    fun refreshAllSubscriptions() {
        val candidates = store.subscriptions.value.filter { !it.isManual && it.url.isNotBlank() }
        if (candidates.isEmpty()) {
            emit("No URL subscriptions to update")
            return
        }
        if (candidates.size > 1) {
            emit("Review updates one subscription at a time to avoid removing servers unexpectedly")
            return
        }
        prepareSubscriptionRefresh(candidates.single().id)
    }

    fun editSubscription(subscriptionId: String, remark: String, url: String, headers: String) {
        container.subscriptionRepository.editSubscription(subscriptionId, remark, url, headers)
        emit("Subscription saved")
    }

    private var pipelineBusy = false

    private fun runPostUpdate(subscriptionId: String) {
        val settings = store.settings.value
        if (!settings.postUpdateTest) return
        pipelineBusy = true
        viewModelScope.launch {
            try {
                val helper = PostUpdateHelper(
                    store,
                    container.postUpdatePipeline,
                    container.vpnController,
                    _findingProgress
                )
                val message = helper.run(subscriptionId)
                if (message != null) emit(message)
            } finally {
                _findingProgress.value = null
                pipelineBusy = false
            }
            autoSelectBest(force = false)
        }
    }

    // ---- clipboard + deep links ----
    private val _clipboardLink = MutableStateFlow<String?>(null)
    val clipboardLink: StateFlow<String?> = _clipboardLink.asStateFlow()
    private var dismissedClipboard: String? = null

    fun checkClipboard(text: String?) {
        if (!store.settings.value.clipboardDetection) {
            _clipboardLink.value = null
            return
        }
        val request = ImportRequests.fromText(text) ?: run {
            _clipboardLink.value = null
            return
        }
        val payload = when (request) {
            is ImportRequest.ShareLink -> request.link
            is ImportRequest.SubscriptionUrl -> request.url
        }
        _clipboardLink.value = payload.takeIf { it != dismissedClipboard }
    }

    fun dismissClipboard() {
        dismissedClipboard = _clipboardLink.value
        _clipboardLink.value = null
    }

    fun importClipboard() {
        val payload = _clipboardLink.value ?: return
        dismissClipboard()
        when (val request = ImportRequests.fromText(payload)) {
            is ImportRequest.ShareLink -> importManualLink(request.link)
            is ImportRequest.SubscriptionUrl -> importSubscription(request.name.ifBlank { "Subscription" }, request.url, "")
            null -> emit("Clipboard content is not a server link or subscription URL.", isError = true)
        }
    }

    /** Apply text produced by the QR scanner (camera or gallery). */
    fun importFromQrPayload(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) {
            emit("No data found in that QR code.", isError = true)
            return
        }
        when (val request = ImportRequests.fromText(text) ?: ImportRequests.fromUri(android.net.Uri.parse(text))) {
            is ImportRequest.ShareLink -> importManualLink(request.link)
            is ImportRequest.SubscriptionUrl -> importSubscription(
                request.name.ifBlank { "Subscription" },
                request.url,
                ""
            )
            null -> {
                // Multi-link QR: try dialog-style detect
                when (val detected = ImportRequests.detect(text)) {
                    is com.zenvyra.app.data.model.DetectedImport.Links ->
                        importManualLink(detected.links.joinToString("\n"))
                    is com.zenvyra.app.data.model.DetectedImport.SubscriptionUrl ->
                        importSubscription("Subscription", detected.url, "")
                    else -> emit("QR code is not a supported server link or subscription URL.", isError = true)
                }
            }
        }
    }

    val pendingImport: StateFlow<ImportRequest?> = container.pendingImport

    fun dismissPendingImport() {
        container.pendingImport.value = null
    }

    fun confirmPendingImport() {
        val request = container.pendingImport.value ?: return
        container.pendingImport.value = null
        when (request) {
            is ImportRequest.ShareLink -> importManualLink(request.link)
            is ImportRequest.SubscriptionUrl -> importSubscription(request.name, request.url, "")
        }
    }

    fun deleteSubscription(subscriptionId: String) {
        container.subscriptionRepository.deleteSubscription(subscriptionId)
        emit("Subscription removed")
    }

    /** Single entry point of the Import dialog: server link(s) or a subscription URL. */
    fun importAuto(text: String, name: String, headers: String) {
        when (val detected = ImportRequests.detect(text)) {
            is DetectedImport.SubscriptionUrl -> importSubscription(name, detected.url, headers)
            is DetectedImport.Links -> importLinks(detected.links)
            DetectedImport.Unknown -> {
                val body = text.trim()
                val multi = body.startsWith("{") || body.startsWith("[") ||
                    body.contains("proxies:") || (!body.contains("://") && body.length > 32)
                if (!multi) {
                    emit("Paste a server link, subscription URL, Clash YAML, SIP008, or Xray JSON.", isError = true)
                    return
                }
                viewModelScope.launch {
                    _isBusy.value = true
                    try {
                        val result = withContext(Dispatchers.IO) {
                            container.subscriptionRepository.importDocumentContent(
                                body,
                                name.ifBlank { "Imported list" }
                            )
                        }
                        emit(
                            "Imported ${result.profiles.size} server${if (result.profiles.size == 1) "" else "s"}" +
                                if (result.skippedLines > 0) " · ${result.skippedLines} skipped" else ""
                        )
                        if (store.settings.value.homeCountryRandom) chooseRandomCountryAndServer(store.profiles.value)
                        else pickServerInCountry(store.settings.value.homeCountry)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Throwable) {
                        emit(error.message ?: "Could not import that document", isError = true)
                    } finally {
                        _isBusy.value = false
                    }
                }
            }
        }
    }

    private fun importLinks(links: List<String>) {
        if (links.size == 1) {
            importManualLink(links.first())
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            var imported = 0
            var failed = 0
            links.forEach { link ->
                runCatching { container.subscriptionRepository.importManualLink(link) }
                    .onSuccess { imported++ }
                    .onFailure { failed++ }
            }
            _isBusy.value = false
            emit(
                if (imported > 0) {
                    "Imported $imported server${if (imported == 1) "" else "s"}" +
                        if (failed > 0) " • $failed unsupported" else ""
                } else {
                    "None of the links could be imported"
                },
                isError = imported == 0
            )
            if (imported > 0) {
                if (store.settings.value.homeCountryRandom) chooseRandomCountryAndServer(store.profiles.value)
                else pickServerInCountry(store.settings.value.homeCountry)
            }
        }
    }

    fun importManualLink(link: String) {
        if (link.isBlank()) {
            emit("Paste a share link first", isError = true)
            return
        }
        viewModelScope.launch {
            runCatching {
                container.subscriptionRepository.importManualLink(link)
            }.onSuccess { profile ->
                store.selectProfile(profile.id)
                store.updateSettings(store.settings.value.copy(pinnedProfileId = profile.id))
                emit("Imported ${profile.name}")
                // No automatic test on import — user runs TCP / response tests explicitly.
            }.onFailure { error ->
                emit(error.message ?: "Unsupported share link", isError = true)
            }
        }
    }

    fun deleteProfile(profileId: String) {
        container.profileRepository.delete(profileId)
        emit("Server removed")
    }

    fun moveProfile(profileId: String, up: Boolean) {
        container.profileRepository.move(profileId, up)
    }

    private fun runSingleTest(profile: ProxyProfile, block: suspend () -> String) {
        if (profile.id in _testingIds.value) return
        val job = viewModelScope.launch {
            _testingIds.update { it + profile.id }
            try {
                emit(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                emit("Test failed: ${error.message}", isError = true)
            } finally {
                _testingIds.update { it - profile.id }
            }
        }
        individualTestJobs += job
        job.invokeOnCompletion { individualTestJobs.remove(job) }
    }

    fun testTcpOne(profile: ProxyProfile) = runSingleTest(profile) {
        val tcp = withContext(Dispatchers.IO) { container.profileRepository.testTcpDetailed(profile) }
        container.profileRepository.updateTcpLatency(profile.id, tcp.connectMs, tcp.dnsMs)
        if (profile.protocol == com.zenvyra.app.data.model.ProxyProtocol.HYSTERIA2) {
            "${profile.name}: TCP screening not applicable (Hysteria2 uses QUIC/UDP)"
        } else {
            "${profile.name}: DNS ${tcp.dnsMs?.let { "$it ms" } ?: "failed"} • TCP ${tcp.connectMs?.let { "$it ms" } ?: "timeout"}"
        }
    }

    fun testHttpOne(profile: ProxyProfile) = runSingleTest(profile) {
        val ms = withContext(Dispatchers.IO) { container.profileRepository.testHttp(listOf(profile))[profile.id] }
        container.profileRepository.updateProxyLatency(profile.id, ms)
        if (ms != null) {
            "${profile.name}: response time $ms ms"
        } else {
            "${profile.name}: response test failed: ${com.zenvyra.app.data.net.ProxyTester.lastErrors[profile.id] ?: "timeout"}"
        }
    }

    fun testLatency(profile: ProxyProfile) {
        if (profile.id in _testingIds.value) return
        val job = viewModelScope.launch {
            _testingIds.update { it + profile.id }
            try {
                val result = try {
                    withContext(Dispatchers.IO) {
                        container.profileRepository.testProfile(profile)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                emit(
                    if (result == null) {
                        "Latency test failed for ${profile.name}"
                    } else {
                        "${profile.name}: DNS ${result.dnsMs?.let { "$it ms" } ?: "N/A"}, " +
                            "TCP ${if (profile.protocol == com.zenvyra.app.data.model.ProxyProtocol.HYSTERIA2) "N/A" else result.tcpMs?.let { "$it ms" } ?: "timeout"}, " +
                            "proxy ${result.httpMs?.let { "$it ms" }
                                ?: ("failed: " + (com.zenvyra.app.data.net.ProxyTester
                                    .lastErrors[profile.id] ?: "timeout"))}"
                    },
                    isError = result == null || result.httpMs == null
                )
            } finally {
                _testingIds.update { it - profile.id }
            }
        }
        individualTestJobs += job
        job.invokeOnCompletion { individualTestJobs.remove(job) }
    }

    fun testAllProfiles() {
        val profiles = uiState.value.profiles
        if (profiles.isEmpty()) {
            emit("No servers to test", isError = true)
            return
        }
        val groups = profiles.map { it.subscriptionId }.distinct()
        testProfiles(profiles, sortSubscriptionIds = groups)
    }

    fun saveConnectionTweaks(
        profile: ProxyProfile,
        name: String,
        sni: String,
        host: String,
        path: String,
        pinnedCert: String
    ) {
        val appliesNextConnection =
            uiState.value.vpnStatus.isActive && uiState.value.selectedProfile?.id == profile.id
        store.updateProfile(
            profile.copy(
                name = name.trim().ifEmpty { profile.name },
                customSni = sni.trim().ifEmpty { null },
                customHost = host.trim().ifEmpty { null },
                customPath = path.trim().ifEmpty { null },
                customPinnedCert = pinnedCert.trim().ifEmpty { null }
            )
        )
        emit(
            if (appliesNextConnection) {
                "Saved. Changes apply the next time you connect."
            } else {
                "Saved changes to ${profile.name}"
            }
        )
    }

    init {
        viewModelScope.launch { countryHelper.watchAndDetect() }
    }

    init {
        // Only promote a profile after the VPN service confirms CONNECTED.
        // Failed attempts, cancellations and merely selected profiles do not move.
        viewModelScope.launch {
            container.vpnController.status
                .filter { it.state == ConnectionState.CONNECTED }
                .map { it.profileId }
                .filter { it != null }
                .map { it!! }
                .distinctUntilChanged()
                .collect { profileId -> store.setLastConnectedProfile(profileId) }
        }
    }

    init {
        // After countries resolve: only pick a node if nothing is selected. Never bulk-test.
        viewModelScope.launch {
            store.profiles
                .map { list -> list.map { it.id }.toSet() to list.count { it.countryCode == null } }
                .distinctUntilChanged()
                .filter { it.first.isNotEmpty() && it.second == 0 }
                .collectLatest {
                    delay(600)
                    if (container.vpnController.status.value.isActive) return@collectLatest
                    if (store.settings.value.pinnedProfileId.isNotBlank()) return@collectLatest
                    if (store.settings.value.homeCountryRandom) chooseRandomCountryAndServer(store.profiles.value)
                    else if (store.settings.value.homeCountry.isNotBlank()) pickServerInCountry(store.settings.value.homeCountry)
                }
        }
    }

    private val _countryCheckProgress = MutableStateFlow<String?>(null)
    val countryCheckProgress: StateFlow<String?> = _countryCheckProgress.asStateFlow()
    private var countryCheckJob: Job? = null

    fun redetectCountries() {
        if (countryCheckJob?.isActive == true) return
        val totalServers = store.profiles.value.size
        if (totalServers == 0) {
            emit("No servers to check", isError = true)
            return
        }
        countryCheckJob = viewModelScope.launch {
            _countryCheckProgress.value = "Checking countries online · 0/$totalServers"
            val summary = runCatching {
                countryHelper.redetectOnline { done, total ->
                    _countryCheckProgress.value = "Checking countries online · $done of $total"
                }
            }.getOrElse { error ->
                _countryCheckProgress.value = null
                emit(error.message ?: "Online country check failed", isError = true)
                return@launch
            }
            val unchanged = summary.checked - summary.changed
            val message = if (summary.found == 0) {
                "Online check failed · 0 of ${summary.checked} servers got a country"
            } else {
                "Online check done · ${summary.changed} changed · $unchanged unchanged" +
                    if (summary.failed > 0) " · ${summary.failed} failed" else ""
            }
            _countryCheckProgress.value = message
            emit(message, isError = summary.found == 0, sticky = true)
        }
    }

    fun runSubscriptionPipelineNow() {
        com.zenvyra.app.work.SubscriptionScheduler.runOnceNow(container.appContext)
        emit("Subscription update started in the background")
    }

    fun updateCountryDatabase() {
        emit("Downloading the country database…")
        viewModelScope.launch {
            val message = runCatching { countryHelper.updateDatabase() }
                .getOrElse { it.message ?: "Could not update the country database" }
            val failed = message.startsWith("Could not")
            emit(message, isError = failed)
        }
    }

    private val geoAssets = com.zenvyra.app.data.geo.GeoAssetManager(
        container.appContext
    )

    fun computeGeoAssetSummary(): String {
        val s = geoAssets.status()
        return if (s.ready) {
            "Ready · geoip ${s.geoipBytes / 1024} KB · geosite ${s.geositeBytes / 1024} KB"
        } else {
            "Not downloaded · required for China bypass and ad block"
        }
    }

    fun downloadGeoAssets() {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val status = withContext(Dispatchers.IO) { geoAssets.downloadLatest() }
                emit(
                    if (status.ready) "GeoIP / Geosite files updated. Reconnect to apply."
                    else "Download finished but files look incomplete."
                )
                _geoAssetSummary.value = computeGeoAssetSummary()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                emit(error.message ?: "Could not download geo files", isError = true)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteGeoAssets() {
        geoAssets.deleteAssets()
        _geoAssetSummary.value = computeGeoAssetSummary()
        emit("Geo files removed")
    }

    private val _geoAssetSummary = MutableStateFlow("Checking geo files…")
    val geoAssetSummary: StateFlow<String> = _geoAssetSummary.asStateFlow()

    init {
        _geoAssetSummary.value = runCatching { computeGeoAssetSummary() }.getOrDefault("Geo files unavailable")
    }


    fun retestTcp(profiles: List<ProxyProfile>) {
        if (profiles.isEmpty()) return emit("No servers to test", isError = true)
        testProfiles(profiles, emptyList(), doTcp = true, doHttp = false)
    }

    fun retestLatency(profiles: List<ProxyProfile>) {
        if (profiles.isEmpty()) return emit("No servers to test", isError = true)
        testProfiles(profiles, emptyList(), doTcp = false, doHttp = true)
    }

    fun removeProfiles(ids: Set<String>) {
        val state = uiState.value
        // Never delete the node the live tunnel is using.
        val protectedId = state.selectedProfile?.id.takeIf { state.vpnStatus.isActive }
        val toRemove = ids - setOfNotNull(protectedId)
        if (toRemove.isEmpty()) return emit("Nothing to remove", isError = true)
        container.profileRepository.deleteMany(toRemove)
        emit("Removed ${toRemove.size} server(s)")
    }

    fun testSubscription(subscriptionId: String) {
        val profiles = uiState.value.profiles.filter { it.subscriptionId == subscriptionId }
        if (profiles.isEmpty()) {
            emit("No servers in this subscription", isError = true)
            return
        }
        testProfiles(profiles, sortSubscriptionIds = listOf(subscriptionId))
    }

    /**
     * TCP tests run eight-at-a-time directly from the UI process. The real
     * Proxy latency test uses a temporary Xray instance through libXray (batches of
     * five); Zenvyra's own UID is excluded from the VPN, so these sockets do
     * not enter the tunnel.
     */
    private fun testProfiles(
        profiles: List<ProxyProfile>,
        sortSubscriptionIds: List<String>,
        doTcp: Boolean = true,
        doHttp: Boolean = true
    ) {
        val generation = ++testGeneration
        bulkTestJob?.cancel()
        individualTestJobs.toList().forEach { it.cancel() }
        individualTestJobs.clear()
        bulkTestJob = viewModelScope.launch {
            _testingIds.value = profiles.map { it.id }.toSet()
            try {
                val semaphore = Semaphore(8)
                if (doTcp) coroutineScope {
                    profiles.map { profile ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val tcp = try {
                                    container.profileRepository.testTcpDetailed(profile)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                }
                                container.profileRepository.updateTcpLatency(
                                    profile.id,
                                    tcp?.connectMs,
                                    tcp?.dnsMs
                                )
                                // Clear this profile's testing indicator as soon as TCP finishes
                                // when HTTP is not also requested.
                                if (!doHttp && testGeneration == generation) {
                                    _testingIds.update { it - profile.id }
                                }
                            }
                        }
                    }.awaitAll()
                }

                if (!isActive) return@launch
                if (doHttp) {
                    // Process in batches of 5 so UI can clear testing spinners and
                    // progress advances instead of staying frozen until the end.
                    for (batch in profiles.chunked(5)) {
                        if (!isActive) return@launch
                        val httpResults = try {
                            container.profileRepository.testHttp(batch)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            emptyMap()
                        }
                        batch.forEach { profile ->
                            container.profileRepository.updateProxyLatency(
                                profile.id,
                                httpResults[profile.id]
                            )
                        }
                        if (testGeneration == generation) {
                            _testingIds.update { current -> current - batch.map { it.id }.toSet() }
                        }
                    }
                }
                if (doTcp && doHttp) {
                    sortSubscriptionIds.forEach { container.profileRepository.sortByLatency(it) }
                }
                emit(
                    when {
                        doTcp && doHttp -> "Response test finished for ${profiles.size} server(s)"
                        doTcp -> "TCP check finished for ${profiles.size} server(s)"
                        else -> "Response test finished for ${profiles.size} server(s)"
                    }
                )
            } finally {
                if (testGeneration == generation) {
                    _testingIds.value = emptySet()
                }
            }
        }
    }

    fun cancelTests() {
        testGeneration++
        bulkTestJob?.cancel()
        bulkTestJob = null
        individualTestJobs.toList().forEach { it.cancel() }
        individualTestJobs.clear()
        _testingIds.value = emptySet()
    }

    fun exportBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val out = container.appContext.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Cannot open the file")
                    out.use { it.write(store.exportBackup().toByteArray()) }
                }
            }
            emit(
                if (result.isSuccess) "Backup saved" else "Backup failed: ${result.exceptionOrNull()?.message}",
                isError = result.isFailure
            )
        }
    }

    fun importBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = container.appContext.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Cannot open the file")
                    store.restoreBackup(text)
                }
            }
            emit(
                if (result.isSuccess) "Backup restored" else "Restore failed: ${result.exceptionOrNull()?.message}",
                isError = result.isFailure
            )
        }
    }

    // ---- diagnose ----
    private val _diagnoseReport = MutableStateFlow<DiagnoseReport?>(null)
    val diagnoseReport: StateFlow<DiagnoseReport?> = _diagnoseReport.asStateFlow()
    private val _diagnoseRunning = MutableStateFlow(false)
    val diagnoseRunning: StateFlow<Boolean> = _diagnoseRunning.asStateFlow()
    private var diagnoseJob: Job? = null

    fun runDiagnose() {
        if (_diagnoseRunning.value) return
        diagnoseJob?.cancel()
        diagnoseJob = viewModelScope.launch {
            _diagnoseRunning.value = true
            try {
                diagnoseRunner.run(
                    profile = store.selectedProfile(),
                    settings = store.settings.value,
                    onUpdate = { _diagnoseReport.value = it }
                )
            } finally {
                _diagnoseRunning.value = false
            }
        }
    }

    fun updateSettings(settings: VpnSettings) {
        store.updateSettings(settings)
    }

    fun setPerAppPackages(packages: List<String>) {
        store.updateSettings(store.settings.value.copy(perAppPackages = packages))
    }

    fun togglePerAppPackage(packageName: String) {
        val current = store.settings.value.perAppPackages.toMutableList()
        if (!current.remove(packageName)) current += packageName
        setPerAppPackages(current)
    }

    fun setPerAppMode(mode: PerAppMode) {
        store.updateSettings(store.settings.value.copy(perAppMode = mode))
    }

    fun resetSettings() {
        store.updateSettings(VpnSettings())
        emit("Tunnel settings reset")
    }

    /**
     * Cancels server tests and background ranking. Safe to call on tab changes.
     * Does not disconnect the VPN.
     */
    fun onTabChanged(route: String) {
        if (route != "profiles") {
            cancelTests()
        }
        // Leaving Home drops an in-flight Smart Connect search so progress cannot
        // keep running against a screen the user is no longer watching.
        if (route != "home") {
            smartJob?.cancel()
            _smartProgress.value = null
            findJob?.cancel()
            _findingProgress.value = null
            smartHelper.clearProgress()
        }
    }

    private var lastEmitKey: String? = null
    private var lastEmitAtMs: Long = 0L

    private fun emit(message: String, isError: Boolean = false, sticky: Boolean = false) {
        val text = message.trim()
        if (text.isEmpty()) return
        val stickyFinal = sticky || (
            isError && (
                text.contains("blocked", ignoreCase = true) ||
                    text.contains("kill switch", ignoreCase = true)
            )
        )
        val now = android.os.SystemClock.elapsedRealtime()
        val key = "$isError|$stickyFinal|$text"
        // Drop near-duplicate toasts (e.g. random country + reconnect pair).
        if (key == lastEmitKey && now - lastEmitAtMs < 1_800L) return
        lastEmitKey = key
        lastEmitAtMs = now
        _events.tryEmit(UiEvent(text, isError, stickyFinal))
    }
}


class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppViewModel::class.java)) {
            return AppViewModel(container) as T
        }
        throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}

