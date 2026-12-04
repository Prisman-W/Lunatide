package com.lunatide.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.Equalizer
import androidx.annotation.OptIn
import android.net.Uri
import android.util.Log
import com.lunatide.app.data.Audius
import com.lunatide.app.data.YouTube
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.lunatide.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var equalizer: Equalizer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        // Alamat googlevideo hanya mau dibuka dengan User-Agent yang cocok dengan klien yang membuatnya (parameter "c").
        val sources = ResolvingDataSource.Factory(
            DefaultDataSource.Factory(this, DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)),
        ) { spec ->
            var out = spec
            // Lagu online hanya membawa ID. Alamat asli dibuka di sini (thread pemuat, boleh memblokir), saat lagu dimainkan.
            val began = System.currentTimeMillis()
            try {
                when (spec.uri.scheme) {
                    LAZY_YT -> out = out.withUri(Uri.parse(YouTube.streamUrl(spec.uri.schemeSpecificPart)))
                    LAZY_AUDIUS -> out = out.withUri(Uri.parse(Audius.streamUrl(spec.uri.schemeSpecificPart)))
                }
                if (spec.uri.scheme == LAZY_YT || spec.uri.scheme == LAZY_AUDIUS) {
                    Log.i("LunatideStream", "ok ${spec.uri.scheme} ${spec.uri.schemeSpecificPart} ${System.currentTimeMillis() - began}ms")
                }
            } catch (e: Exception) {
                Log.w("LunatideStream", "gagal ${spec.uri.scheme} ${spec.uri.schemeSpecificPart}: $e")
                throw java.io.IOException("Tidak bisa membuka audio online: ${e.message}", e)
            }
            if (out.uri.host?.endsWith("googlevideo.com") == true) {
                out = out.withRequestHeaders(out.httpRequestHeaders + ("User-Agent" to youtubeUserAgent(out.uri.getQueryParameter("c"))))
            }
            out
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(sources))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        val audioId = Util.generateAudioSessionIdV21(this)
        player.audioSessionId = audioId
        equalizer = runCatching { Equalizer(0, audioId).apply { enabled = true } }.getOrNull()

        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    AudioSettings.sleep.value = SleepMode.Off
                }
            }
        })

        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    // Terima file cache sendiri, MediaStore, stream https, dan ID lagu online yang dibuka saat diputar.
                    val cache = "file://" + cacheDir.absolutePath
                    val resolved = mediaItems.mapNotNull { item ->
                        val uri = item.requestMetadata.mediaUri ?: return@mapNotNull null
                        val text = uri.toString()
                        val allowed = (text.startsWith(cache) && ".." !in text) || text.startsWith("content://media/") || text.startsWith("https://") ||
                            text.startsWith("$LAZY_YT:") || text.startsWith("$LAZY_AUDIUS:")
                        if (allowed) item.buildUpon().setUri(uri).build() else null
                    }.toMutableList()
                    return Futures.immediateFuture(resolved)
                }
            })
            .build()

        scope.launch {
            AudioSettings.sleep.collectLatest { mode ->
                player.pauseAtEndOfMediaItems = mode is SleepMode.EndOfTrack
                if (mode is SleepMode.At) {
                    val fadeMs = if (mode.fade && !mode.finishSong) 20_000L else 0L
                    delay((mode.deadline - fadeMs - System.currentTimeMillis()).coerceAtLeast(0))
                    if (mode.finishSong) {
                        // Selesaikan lagu: berhenti otomatis di akhir lagu ini.
                        AudioSettings.sleep.value = SleepMode.EndOfTrack
                    } else {
                        val original = player.volume
                        try {
                            if (fadeMs > 0 && player.isPlaying) {
                                for (step in 1..40) {
                                    player.volume = original * (1 - step / 40f)
                                    delay(fadeMs / 40)
                                }
                            }
                            player.pause()
                            AudioSettings.sleep.value = SleepMode.Off
                        } finally {
                            player.volume = original
                        }
                    }
                }
            }
        }
        scope.launch { AudioSettings.eqPreset.collectLatest(::applyEq) }
    }

    private fun applyEq(preset: Int) {
        val eq = equalizer ?: return
        val (low, mid, high) = AudioSettings.eqGains.getOrElse(preset) { AudioSettings.eqGains[0] }
        val range = eq.bandLevelRange
        for (band in 0 until eq.numberOfBands) {
            val hz = eq.getCenterFreq(band.toShort()) / 1000
            val gain = if (hz < 300) low else if (hz < 3000) mid else high
            eq.setBandLevel(band.toShort(), (gain * 100).coerceIn(range[0].toInt(), range[1].toInt()).toShort())
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player ?: return stopSelf()
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        equalizer?.release()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

const val LAZY_YT = "lunatide-yt"
const val LAZY_AUDIUS = "lunatide-audius"

private fun youtubeUserAgent(client: String?) = when (client) {
    "ANDROID" -> "com.google.android.youtube/19.44.38 (Linux; U; Android 14) gzip"
    "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    "IOS" -> "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"
    else -> "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
}
