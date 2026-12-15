package com.zenvyra.app.data.net

import android.content.Context
import com.zenvyra.app.util.GeoIp
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.util.Calendar
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Downloads the current month's DB-IP Lite country CSV and rebuilds the local lookup file.
 * Attribution: IP geolocation by DB-IP (https://db-ip.com), CC BY 4.0.
 */
object CountryDatabaseUpdater {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun update(context: Context): String {
        val bytes = downloadLatest()
        val bin = buildBin(bytes)
        val out = GeoIp.databaseFile(context)
        val tmp = File(out.parentFile, out.name + ".tmp")
        tmp.writeBytes(bin)
        if (!tmp.renameTo(out)) {
            out.writeBytes(bin)
            tmp.delete()
        }
        GeoIp.invalidate()
        return "Country database updated"
    }

    private fun downloadLatest(): ByteArray {
        val cal = Calendar.getInstance()
        val months = (0..2).map {
            val c = cal.clone() as Calendar
            c.add(Calendar.MONTH, -it)
            "%04d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
        }
        var lastError: Exception? = null
        for (month in months) {
            val url = "https://download.db-ip.com/free/dbip-country-lite-$month.csv.gz"
            try {
                val request = Request.Builder().url(url).header("Accept", "*/*").get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.bytes() ?: return@use
                    if (body.size > 50_000) return body
                }
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("Could not download the country database")
    }

    private fun buildBin(gzipped: ByteArray): ByteArray {
        data class Row(val start: Long, val end: Long, val cc: String)
        val rows = ArrayList<Row>(400_000)
        GZIPInputStream(gzipped.inputStream()).use { gzip ->
            BufferedReader(InputStreamReader(gzip, Charsets.UTF_8)).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank() || line[0] == '#') continue
                    val parts = line.split(',')
                    if (parts.size < 3) continue
                    val start = ipv4ToLong(parts[0].trim()) ?: continue
                    val end = ipv4ToLong(parts[1].trim()) ?: continue
                    val cc = parts[2].trim().uppercase()
                    if (cc.length != 2) continue
                    rows.add(Row(start, end, cc))
                }
            }
        }
        if (rows.isEmpty()) throw IllegalStateException("Country database file was empty")
        rows.sortBy { it.start }

        val codes = ArrayList<String>()
        codes.add("")
        val index = HashMap<String, Int>()
        index[""] = 0
        fun idx(cc: String): Int {
            val existing = index[cc]
            if (existing != null) return existing
            val next = codes.size
            if (next >= 256) return 0
            codes.add(cc)
            index[cc] = next
            return next
        }

        val records = ArrayList<Pair<Long, Int>>(rows.size + 8)
        var cursor = 0L
        for (row in rows) {
            if (row.start > cursor && (records.isEmpty() || records.last().second != 0)) {
                records.add(cursor to 0)
            }
            val i = idx(row.cc)
            if (records.isEmpty() || records.last().second != i) {
                records.add(row.start to i)
            }
            cursor = row.end + 1
        }
        if (cursor <= 0xFFFFFFFFL) records.add(cursor to 0)

        val out = ByteBuffer.allocate(4 + 512 + records.size * 5)
        out.putInt(records.size)
        val table = ByteArray(512) { '?'.code.toByte() }
        for (i in codes.indices) {
            val label = (codes[i].ifEmpty { "??" }).padEnd(2, '?').take(2)
            table[i * 2] = label[0].code.toByte()
            table[i * 2 + 1] = label[1].code.toByte()
        }
        out.put(table)
        for ((start, _) in records) out.putInt(start.toInt())
        for ((_, i) in records) out.put(i.toByte())
        return out.array()
    }

    private fun ipv4ToLong(text: String): Long? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            val n = part.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            value = value * 256 + n
        }
        return value
    }
}
