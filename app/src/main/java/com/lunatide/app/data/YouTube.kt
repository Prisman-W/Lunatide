package com.lunatide.app.data

import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber YouTube Music lewat NewPipeExtractor (tidak resmi, memakai endpoint internal InnerTube).
 * Tidak ada izin dari Google dan bisa rusak kapan saja kalau YouTube berubah.
 */
object YouTube {
    private data class Cached(val url: String, val expiresAt: Long)

    private val streams = ConcurrentHashMap<String, Cached>()
    private const val STREAM_TTL_MS = 30 * 60 * 1000L
    private const val TRENDING_QUERY = "lagu populer indonesia"

    @Volatile private var ready = false

    @Synchronized
    private fun init() {
        if (ready) return
        NewPipe.init(HttpDownloader, Localization("id", "ID"))
        ready = true
    }

    fun trending(): List<Track> = search(TRENDING_QUERY)

    fun search(query: String): List<Track> {
        init()
        val handler = ServiceList.YouTube.searchQHFactory
            .fromQuery(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        val info = SearchInfo.getInfo(ServiceList.YouTube, handler)
        return info.relatedItems.mapNotNull { (it as? StreamInfoItem)?.toTrack() }.distinctBy { it.id }.take(25)
    }

    /** Alamat audio dibuat saat diputar karena alamat YouTube kedaluwarsa dalam beberapa jam. */
    fun streamUrl(videoId: String): String {
        val now = System.currentTimeMillis()
        streams[videoId]?.takeIf { it.expiresAt > now }?.let { return it.url }
        init()
        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl(videoId))
        val audio = info.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && !it.content.isNullOrEmpty() }
            .maxByOrNull { it.averageBitrate }
            ?: throw IOException("Tidak ada aliran audio untuk lagu ini")
        return audio.content.also { streams[videoId] = Cached(it, now + STREAM_TTL_MS) }
    }

    fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    private val idPattern = Regex("""[?&]v=([A-Za-z0-9_-]{11})""")

    fun videoId(url: String): String? = idPattern.find(url)?.groupValues?.get(1)

    private fun StreamInfoItem.toTrack(): Track? {
        val id = videoId(url) ?: return null
        if (name.isNullOrBlank()) return null
        val cover = thumbnails.maxByOrNull { it.height }?.url?.takeIf { it.startsWith("https://") }
        return Track(
            id = "yt:$id", title = name, mood = Mood.TENANG,
            artist = uploaderName?.removeSuffix(" - Topic")?.ifBlank { null } ?: "Artis YouTube",
            seed = id.hashCode() and 0x7fffffff, uri = "yt:$id",
            localDurationMs = duration.coerceAtLeast(0) * 1000, artwork = cover,
        )
    }

    /** Downloader sederhana untuk NewPipeExtractor, memakai HttpURLConnection. */
    private object HttpDownloader : Downloader() {
        override fun execute(request: Request): Response {
            val c = URL(request.url()).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 20_000
                c.requestMethod = request.httpMethod()
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")
                request.headers().forEach { (name, values) ->
                    values.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(name, v) else c.addRequestProperty(name, v) }
                }
                request.dataToSend()?.let { body ->
                    c.doOutput = true
                    c.outputStream.use { it.write(body) }
                }
                val code = c.responseCode
                if (code == 429) throw ReCaptchaException("YouTube meminta verifikasi (HTTP 429)", request.url())
                val stream = if (code >= 400) c.errorStream else c.inputStream
                val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
                val headers = c.headerFields.filterKeys { it != null }
                return Response(code, c.responseMessage ?: "", headers, text, c.url.toString())
            } finally {
                c.disconnect()
            }
        }
    }
}
