package com.zenvyra.app.data.repo

import com.zenvyra.app.data.model.VpnSettings
import com.zenvyra.app.data.store.AppStore
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** After a subscription update: test, optionally remove repeatedly unavailable nodes, optionally sort. */
class PostUpdatePipeline(
    private val store: AppStore,
    private val profiles: ProfileRepository
) {
    data class Summary(val tested: Int, val reachable: Int, val removed: Int)

    suspend fun run(
        subscriptionId: String,
        settings: VpnSettings,
        protectedProfileId: String?,
        onProgress: (String) -> Unit = {}
    ): Summary? {
        val targets = store.profiles.value.filter { it.subscriptionId == subscriptionId }
        if (targets.isEmpty()) return null
        // Sort-only path when latency testing is disabled.
        if (!settings.postUpdateTest) {
            if (settings.postUpdateSort) profiles.sortByLatency(subscriptionId)
            return if (settings.postUpdateSort) Summary(0, 0, 0) else null
        }

        val done = AtomicInteger(0)
        onProgress("Testing 0/${targets.size}…")
        // TCP reachability is not a valid health test for UDP/QUIC protocols
        // such as Hysteria2. Test every candidate through its actual proxy
        // outbound; this also avoids deleting working UDP-only nodes.
        val gate = Semaphore(8)
        coroutineScope {
            targets.map { profile ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val tcp = try {
                            profiles.testTcpDetailed(profile)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                        profiles.updateTcpLatency(profile.id, tcp?.connectMs, tcp?.dnsMs)
                        onProgress("Testing ${done.incrementAndGet()}/${targets.size}…")
                    }
                }
            }.awaitAll()
        }

        val testedBeforeHttp = store.profiles.value.filter { it.subscriptionId == subscriptionId }
        onProgress("Checking servers…")
        val http = try {
            profiles.testHttp(testedBeforeHttp)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyMap()
        }
        testedBeforeHttp.forEach { profile ->
            profiles.updateProxyLatency(profile.id, http[profile.id])
        }

        val tested = store.profiles.value.filter { it.subscriptionId == subscriptionId }
        val reachable = tested.count { it.lastHttpLatencyMs != null }
        var removed = 0
        // If nothing answered, the phone is probably offline: never wipe the list then.
        if (settings.postUpdateRemoveDead && reachable > 0) {
            val dead = store.profiles.value
                .filter {
                    it.subscriptionId == subscriptionId &&
                        it.lastProxyTestedAt != null &&
                        it.lastHttpLatencyMs == null &&
                        it.consecutiveProxyFailures >= 2 &&
                        it.id != protectedProfileId
                }
                .map { it.id }
                .toSet()
            if (dead.isNotEmpty()) {
                store.deleteProfiles(dead)
                removed = dead.size
            }
        }
        if (settings.postUpdateSort) profiles.sortByLatency(subscriptionId)
        return Summary(targets.size, reachable, removed)
    }
}
