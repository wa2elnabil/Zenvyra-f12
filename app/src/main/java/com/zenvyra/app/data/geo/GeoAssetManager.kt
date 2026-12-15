package com.zenvyra.app.data.geo

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Manages Xray `geoip.dat` / `geosite.dat` under the app files directory.
 * Files are not shipped in the APK (too large); users download them on demand.
 * Source: Loyalsoldier/v2ray-rules-dat (community-maintained, widely mirrored).
 */
class GeoAssetManager(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    data class Status(
        val geoipReady: Boolean,
        val geositeReady: Boolean,
        val geoipBytes: Long,
        val geositeBytes: Long,
        val dir: File
    ) {
        val ready: Boolean get() = geoipReady && geositeReady
    }

    fun assetDir(): File = File(context.applicationContext.filesDir, "xray-assets").also { it.mkdirs() }

    fun geoipFile(): File = File(assetDir(), "geoip.dat")
    fun geositeFile(): File = File(assetDir(), "geosite.dat")

    fun status(): Status {
        val ip = geoipFile()
        val site = geositeFile()
        return Status(
            geoipReady = ip.isFile && ip.length() > 100_000,
            geositeReady = site.isFile && site.length() > 100_000,
            geoipBytes = ip.length().coerceAtLeast(0),
            geositeBytes = site.length().coerceAtLeast(0),
            dir = assetDir()
        )
    }

    /**
     * Ensures dat files exist for modes that need them. Returns false if missing
     * and download was not requested (caller should fall back to CIDR-only rules).
     */
    fun hasRequiredAssets(): Boolean = status().ready

    /** If the APK was built with scripts/fetch-geo-dat.sh, copy bundled files once. */
    fun copyFromApkAssetsIfPresent() {
        val st = status()
        if (st.ready) return
        runCatching {
            context.applicationContext.assets.open("xray-assets/geoip.dat").use { input ->
                geoipFile().outputStream().use { input.copyTo(it) }
            }
            context.applicationContext.assets.open("xray-assets/geosite.dat").use { input ->
                geositeFile().outputStream().use { input.copyTo(it) }
            }
        }
    }

    suspend fun downloadLatest(): Status = withContext(Dispatchers.IO) {
        copyFromApkAssetsIfPresent()
        if (status().ready) return@withContext status()
        val dir = assetDir()
        downloadTo(GEOIP_URL, File(dir, "geoip.dat.tmp"), geoipFile())
        downloadTo(GEOSITE_URL, File(dir, "geosite.dat.tmp"), geositeFile())
        status()
    }

    fun deleteAssets() {
        geoipFile().delete()
        geositeFile().delete()
    }

    private fun downloadTo(url: String, tmp: File, dest: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Zenvyra/1.1 (Android; geo-assets)")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Download failed (${response.code}) for $url")
            }
            val body = response.body ?: throw IllegalStateException("Empty body for $url")
            tmp.outputStream().use { out ->
                body.byteStream().use { input -> input.copyTo(out) }
            }
        }
        if (tmp.length() < 100_000) {
            tmp.delete()
            throw IllegalStateException("Downloaded file too small for $url")
        }
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        // Loyalsoldier rules-dat — stable release assets used by many clients.
        const val GEOIP_URL =
            "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geoip.dat"
        const val GEOSITE_URL =
            "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geosite.dat"
    }
}
