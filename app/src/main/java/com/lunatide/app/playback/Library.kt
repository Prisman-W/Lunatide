package com.lunatide.app.playback

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.lunatide.app.audio.Synth
import com.lunatide.app.data.Audius
import com.lunatide.app.data.Mood
import com.lunatide.app.data.Track
import com.lunatide.app.data.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class TrackFiles(private val context: Context) {
    private val lock = Mutex()
    val envelopes = ConcurrentHashMap<String, FloatArray>()

    suspend fun mediaItem(track: Track): MediaItem {
        val raw = track.uri
        val uri = when {
            raw == null -> Uri.fromFile(wav(track))
            // Alamat asli dibuka nanti oleh pemutar, hanya untuk lagu yang benar-benar dimainkan (lihat PlaybackService).
            track.isOnline -> Uri.parse(
                if (raw.startsWith("yt:")) "$LAZY_YT:${raw.removePrefix("yt:")}" else "$LAZY_AUDIUS:${raw.removePrefix("audius:")}",
            )
            else -> Uri.parse(raw)
        }
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                    .setArtworkUri(track.artwork?.let(Uri::parse)).build(),
            )
            .build()
    }

    private suspend fun wav(track: Track): File = withContext(Dispatchers.Default) {
        lock.withLock {
            val key = listOf(track.style, track.bpm, track.root, track.seed, track.bars).hashCode()
            val audio = File(context.cacheDir, "lt1_$key.wav")
            val env = File(context.cacheDir, "lt1_$key.env")
            if (audio.exists() && env.exists()) {
                envelopes[track.id] = env.readBytes().map { (it.toInt() and 255) / 255f }.toFloatArray()
            } else {
                val samples = Synth.render(track)
                val levels = Synth.envelope(samples)
                Synth.writeWav(samples, audio)
                env.writeBytes(ByteArray(levels.size) { (levels[it] * 255).toInt().toByte() })
                envelopes[track.id] = levels
            }
            audio
        }
    }
}

suspend fun scanDeviceMusic(context: Context): List<Track> = withContext(Dispatchers.IO) {
    val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val columns = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION,
    )
    val found = mutableListOf<Track>()
    context.contentResolver.query(
        base, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, MediaStore.Audio.Media.TITLE,
    )?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            found += Track(
                id = "local$id", title = c.getString(1) ?: "Tanpa judul", mood = Mood.TENANG,
                artist = c.getString(2) ?: "Tidak diketahui",
                uri = ContentUris.withAppendedId(base, id).toString(), localDurationMs = c.getLong(3),
            )
        }
    }
    found
}
