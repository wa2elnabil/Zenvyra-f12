package com.zenvyra.app.data.net

import android.content.Context
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.util.GeoIp
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Country lookup for imported servers.
 *
 * Everyday detection uses the local IPv4 database (bundled, or the file the user downloaded).
 * [resolveOnline] is only for an explicit re-check and asks RIPE NCC Stat, an internet-registry
 * service, for the current country of each address.
 */
class CountryResolver(private val context: Context) {
    private val ipv4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    suspend fun resolve(profiles: List<ProxyProfile>): Map<String, String> =
        resolve(profiles, online = false)

    suspend fun resolveOnline(
        profiles: List<ProxyProfile>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Map<String, String> = resolve(profiles, online = true, onProgress = onProgress)

    private suspend fun resolve(
        profiles: List<ProxyProfile>,
        online: Boolean,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Map<String, String> =
        withContext(Dispatchers.IO) {
            val hosts = profiles.map { it.server.trim() }.filter { it.isNotEmpty() }.distinct()
            val total = hosts.size
            val done = java.util.concurrent.atomic.AtomicInteger(0)
            onProgress(0, total)
            val gate = Semaphore(if (online) 4 else 32)
            val byHost: Map<String, String?> = coroutineScope {
                hosts.map { host ->
                    async {
                        gate.withPermit {
                            val answer = host to countryForHost(host, online)
                            onProgress(done.incrementAndGet(), total)
                            answer
                        }
                    }
                }.awaitAll().toMap()
            }
            profiles.associate { it.id to (byHost[it.server.trim()] ?: "") }
        }

    private fun countryForHost(host: String, online: Boolean): String? {
        val addresses = resolveIpv4(host)
        if (addresses.isEmpty()) return null
        val countries = addresses.mapNotNull { ip ->
            if (online) ripeCountry(ip) else GeoIp.lookup(context, ip)
        }.toSet()
        return countries.singleOrNull()
    }

    private fun resolveIpv4(host: String): List<String> {
        if (ipv4.matches(host)) return listOf(host)
        return runCatching {
            InetAddress.getAllByName(host)
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
                .distinct()
        }.getOrNull().orEmpty()
    }

    /** RIPE NCC Stat — a regional internet registry, not a startup geo API. */
    private fun ripeCountry(ip: String): String? {
        cache[ip]?.let { return it }
        val code = runCatching {
            val request = Request.Builder()
                .url("https://stat.ripe.net/data/maxmind-geo-lite/data.json?resource=$ip")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isEmpty()) return@use null
                val locations = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONArray("located_resources")
                    ?.optJSONObject(0)
                    ?.optJSONArray("locations")
                    ?: return@use null
                var best: String? = null
                var bestCover = -1.0
                for (i in 0 until locations.length()) {
                    val item = locations.optJSONObject(i) ?: continue
                    val country = item.optString("country").uppercase()
                    if (!country.matches(Regex("^[A-Z]{2}$"))) continue
                    val cover = item.optDouble("covered_percentage", 0.0)
                    if (cover >= bestCover) {
                        bestCover = cover
                        best = country
                    }
                }
                best
            }
        }.getOrNull()
        if (code != null) cache[ip] = code
        return code
    }

    private companion object {
        private val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
        private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()
    }
}
