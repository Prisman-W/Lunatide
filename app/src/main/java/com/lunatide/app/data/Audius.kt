package com.lunatide.app.data

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Klien Audius (https://audius.co): musik independen, API gratis tanpa kunci.
 * Syarat: sebut nama artis dan kirim app_name.
 */
object Audius {
    private const val APP = "Lunatide"
    private const val DISCOVERY = "https://api.audius.co"

    @Volatile private var host: String? = null

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Server dipilih acak dari daftar resmi; dipilih ulang kalau gagal. */
    private fun host(refresh: Boolean = false): String {
        if (!refresh) host?.let { return it }
        val picked = runCatching {
            val data = JSONObject(get(DISCOVERY)).getJSONArray("data")
            (0 until data.length()).map { data.getString(it) }.filter { it.startsWith("https://") }.randomOrNull()
        }.getOrNull()
        return (picked ?: DISCOVERY).trimEnd('/').also { host = it }
    }

    private fun api(path: String): String {
        var h = host()
        for (attempt in 0..1) {
            try {
                return get("$h/v1/$path")
            } catch (e: IOException) {
                if (attempt == 1) throw e
                h = host(refresh = true)
            }
        }
        throw IOException("Tidak bisa terhubung")
    }

    fun trending(): List<Track> = parse(api("tracks/trending?limit=25&app_name=$APP"))

    fun search(query: String): List<Track> =
        parse(api("tracks/search?query=${URLEncoder.encode(query, "UTF-8")}&limit=25&app_name=$APP"))

    /** Alamat stream dibuat saat diputar, supaya lagu tersimpan tetap jalan walau server berganti. */
    fun streamUrl(id: String): String = "${host()}/v1/tracks/$id/stream?app_name=$APP"

    fun parse(body: String): List<Track> {
        val data = JSONObject(body).getJSONArray("data")
        return (0 until data.length()).mapNotNull { i ->
            val t = data.optJSONObject(i) ?: return@mapNotNull null
            val id = t.optString("id")
            val title = t.optString("title")
            val gated = t.has("stream_conditions") && !t.isNull("stream_conditions")
            if (id.isEmpty() || title.isEmpty() || gated || !t.optBoolean("is_streamable", true)) return@mapNotNull null
            val art = t.optJSONObject("artwork")
            val cover = listOf("480x480", "150x150").firstNotNullOfOrNull { size ->
                art?.optString(size)?.takeIf { it.startsWith("https://") }
            }
            Track(
                id = "au:$id", title = title, mood = Mood.TENANG,
                artist = t.optJSONObject("user")?.optString("name")?.ifEmpty { null } ?: "Artis Audius",
                seed = id.hashCode() and 0x7fffffff, uri = "audius:$id",
                localDurationMs = t.optLong("duration") * 1000, artwork = cover,
            )
        }
    }
}
