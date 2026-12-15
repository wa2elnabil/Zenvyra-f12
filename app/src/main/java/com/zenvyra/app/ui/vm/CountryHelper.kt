package com.zenvyra.app.ui.vm

import android.content.Context
import com.zenvyra.app.data.net.CountryDatabaseUpdater
import com.zenvyra.app.data.net.CountryResolver
import com.zenvyra.app.data.store.AppStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * After import, countries come from the local IP database.
 * An explicit re-check uses RIPE Stat. The database file itself is updated separately.
 */
data class CountryCheckResult(
    val checked: Int,
    val found: Int,
    val changed: Int,
    val failed: Int
)

class CountryHelper(
    private val store: AppStore,
    private val appContext: Context
) {
    suspend fun watchAndDetect() {
        store.profiles
            .map { list -> list.count { it.countryCode == null } }
            .distinctUntilChanged()
            .filter { it > 0 }
            .collectLatest {
                delay(800)
                detectPending()
            }
    }

    suspend fun detectPending() {
        val pending = store.profiles.value.filter { it.countryCode == null }
        if (pending.isEmpty()) return
        val result = runCatching {
            CountryResolver(appContext).resolve(pending)
        }.getOrNull() ?: return
        store.setCountries(result)
    }

    /**
     * User asked to re-check. This is the only path that talks to an online geo service.
     * Returns checked servers, countries found, servers whose country changed, and lookups that failed.
     */
    suspend fun redetectOnline(onProgress: (done: Int, total: Int) -> Unit): CountryCheckResult {
        val profiles = store.profiles.value
        if (profiles.isEmpty()) return CountryCheckResult(0, 0, 0, 0)
        val before = profiles.associate { it.id to it.countryCode?.takeIf { code -> code.length == 2 } }
        val result = CountryResolver(appContext).resolveOnline(profiles, onProgress)
        store.setCountries(result)
        var found = 0
        var changed = 0
        var failed = 0
        for (profile in profiles) {
            val next = result[profile.id].orEmpty().takeIf { it.length == 2 }
            if (next == null) failed++ else found++
            if (next != before[profile.id]) changed++
        }
        return CountryCheckResult(profiles.size, found, changed, failed)
    }

    suspend fun updateDatabase(): String = withContext(Dispatchers.IO) {
        CountryDatabaseUpdater.update(appContext)
    }
}
