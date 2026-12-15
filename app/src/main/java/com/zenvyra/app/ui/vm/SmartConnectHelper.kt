package com.zenvyra.app.ui.vm

import com.zenvyra.app.data.model.ProfileFilter
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.data.model.ProxyProtocol
import com.zenvyra.app.data.repo.ProfileRepository
import com.zenvyra.app.data.net.ProxyCandidateSelector
import com.zenvyra.app.data.store.AppStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * Country-based "pick the fastest server" logic used by Home.
 * Home only selects a country; this helper measures candidates and selects the winner.
 */
class SmartConnectHelper(
    private val store: AppStore,
    private val profileRepository: ProfileRepository
) {
    companion object {
        const val TCP_FRESH_MS = 3 * 60 * 1000L
        /** Bounded concurrency so large catalogues do not starve the UI process. */
        const val TCP_CONCURRENCY = 16
        const val FLUSH_EVERY = 40
        const val HTTP_BATCH = 5
        /** Cap TCP screening per Smart Connect run; response tests still use the shortlist. */
        const val TCP_SCREEN_CAP = 120
    }

    private val _progress = MutableStateFlow<String?>(null)
    val progress: StateFlow<String?> = _progress.asStateFlow()

    fun clearProgress() {
        _progress.value = null
    }

    /** Rank only by a successful proxy-path measurement; TCP is screening data, not a winner metric. */
    fun rankByLatency(profiles: List<ProxyProfile>): List<ProxyProfile> =
        profiles.sortedWith(
            compareBy<ProxyProfile> { it.lastHttpLatencyMs ?: Long.MAX_VALUE }
                .thenBy { it.name.lowercase() }
        )

    /**
     * Picks the best server of [country] (empty = all) from FRESH measurements:
     *  1. TCP-check every server whose TCP number is older than [TCP_FRESH_MS]
     *     (or all of them when [force]) with high concurrency.
     *  2. ALWAYS re-measure a protocol-balanced shortlist through the real proxy path.
     *     Every Hysteria2 server is included because TCP cannot judge QUIC/UDP; each TCP
     *     protocol gets its own best candidates and previous proxy leaders.
     *  3. Winner = lowest fresh proxy latency. TCP-only results never qualify as a winner.
     */
    suspend fun findBest(country: String, force: Boolean): ProxyProfile? {
        val candidates = store.profiles.value.filter { ProfileFilter.matches(it, country, "") }
        if (candidates.isEmpty()) return null

        // ---- Stage 1: cheap TCP sweep ----
        val now = System.currentTimeMillis()
        val tcpTargetsRaw = candidates.filter {
            it.protocol != ProxyProtocol.HYSTERIA2 &&
                (force || it.lastTcpTestedAt == null || now - it.lastTcpTestedAt > TCP_FRESH_MS)
        }
        // Prefer untested servers, then older results; cap so 1000+ catalogues stay responsive.
        val tcpTargets = tcpTargetsRaw
            .sortedWith(
                compareBy<ProxyProfile> { it.lastTcpTestedAt ?: 0L }
                    .thenBy { it.name.lowercase() }
            )
            .take(TCP_SCREEN_CAP)
        if (tcpTargets.isNotEmpty()) {
            val done = AtomicInteger(0)
            val buffer = ConcurrentLinkedQueue<Pair<String, Pair<Long?, Long?>>>()
            fun flush() {
                val batch = HashMap<String, Pair<Long?, Long?>>()
                while (true) {
                    val item = buffer.poll() ?: break
                    batch[item.first] = item.second
                }
                profileRepository.updateTcpBatch(batch)
            }
            _progress.value = "TCP check… 0/${tcpTargets.size}"
            val gate = Semaphore(TCP_CONCURRENCY)
            try {
                coroutineScope {
                    tcpTargets.map { profile ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val m = profileRepository.testTcpDetailed(profile)
                                buffer.add(profile.id to (m.connectMs to m.dnsMs))
                                val finished = done.incrementAndGet()
                                if (finished % FLUSH_EVERY == 0) flush()
                                _progress.value = "TCP check… $finished/${tcpTargets.size}"
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                flush()
            }
        }

        // ---- Stage 2: proxy response via generate_204 (ProxyTester TARGET_URL) ----
        val afterTcp = store.profiles.value.associateBy { it.id }
        val current = candidates.mapNotNull { afterTcp[it.id] }
        val shortlist = ProxyCandidateSelector.buildShortlist(current)
        if (shortlist.isEmpty()) return null

        var measured = 0
        for (batch in shortlist.chunked(HTTP_BATCH)) {
            _progress.value = "Proxy response (generate_204)… $measured/${shortlist.size}"
            val http = try {
                withContext(Dispatchers.IO) { profileRepository.testHttp(batch) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyMap()
            }
            batch.forEach { profileRepository.updateProxyLatency(it.id, http[it.id]) }
            measured += batch.size
        }

        val afterHttp = store.profiles.value.associateBy { it.id }
        val working = shortlist.mapNotNull { afterHttp[it.id] }.filter { it.lastHttpLatencyMs != null }
        if (working.isNotEmpty()) return rankByLatency(working).firstOrNull()

        // TCP reachability does not prove the proxy works end-to-end.
        return null
    }

    /**
     * Failover order after Smart Connect: freshly response-tested servers by latency first,
     * then untested servers in saved order. TCP-only results are not treated as successes.
     */
    fun orderedCandidates(): List<ProxyProfile> {
        val settings = store.settings.value
        val candidates = store.profiles.value
            .filter { ProfileFilter.matches(it, settings.homeCountry, "") }
        // Preserve the saved candidate order for failover when no fresh proxy test exists.
        return rankByLatency(candidates.filter { it.lastHttpLatencyMs != null }) +
            candidates.filter { it.lastHttpLatencyMs == null }
    }
}
