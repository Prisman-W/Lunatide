package com.lunatide.app

import android.app.Application
import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lunatide.app.data.*
import com.lunatide.app.playback.*
import kotlinx.coroutines.*
import java.io.IOException
import java.time.LocalDate

data class PlayerUi(
    val trackId: String? = null,
    val title: String = "Pilih lagu",
    val artist: String = "Lunatide",
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    val volume: Float = 0.8f,
    val queue: List<Pair<String, String>> = emptyList(),
    val index: Int = 0,
    val error: Boolean = false,
)

data class OnlineState(val results: List<Track> = emptyList(), val loading: Boolean = false, val error: String? = null)

const val QUEST_SECONDS = 600

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val files = TrackFiles(app)
    private var controller: MediaController? = null
    private val controllerFuture = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()

    var profile by mutableStateOf<Profile?>(null); private set
    var profiles by mutableStateOf(store.profiles()); private set
    var player by mutableStateOf(PlayerUi()); private set
    var deviceTracks by mutableStateOf(emptyList<Track>()); private set
    var preparing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var sessionEnds by mutableStateOf(0L); private set
    var authBusy by mutableStateOf(false); private set
    var lastTouch = System.currentTimeMillis(); private set

    private val db = AppDb.get(app)
    private var saved by mutableStateOf<Map<String, Track>>(emptyMap())
    var online by mutableStateOf(OnlineState()); private set
    private var trending = emptyList<Track>()
    private var searchJob: Job? = null
    var playbackError by mutableStateOf(false); private set

    private var playJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            playbackError = false
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) countPlay(id)
        }

        override fun onPlayerError(error: PlaybackException) {
            playbackError = true
            message = "Lagu ini tidak bisa diputar. Cek koneksi lalu coba lagi"
        }
    }

    init {
        viewModelScope.launch {
            saved = runCatching { db.savedTracks().all() }.getOrDefault(emptyList()).associate { it.id to it.toTrack() }
        }
        restoreSession()
        controllerFuture.addListener({
            val c = runCatching { controllerFuture.get() }.getOrNull()
            if (c == null) message = "Pemutar gagal disiapkan"
            else {
                controller = c
                c.addListener(listener)
                if (profile == null) { c.stop(); c.clearMediaItems() }
                sync()
            }
        }, ContextCompat.getMainExecutor(app))
        viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                delay(100)
                sync()
                if (++ticks % 10 == 0) everySecond()
            }
        }
    }

    fun touch() { lastTouch = System.currentTimeMillis() }

    // ---- akun & sesi ----
    private fun restoreSession() {
        val s = store.session ?: return
        val p = profiles.firstOrNull { it.name == s.user }
        if (p != null && System.currentTimeMillis() < s.expiresAt) {
            sessionEnds = s.expiresAt
            apply(p)
        } else store.session = null
    }

    private fun apply(p: Profile) {
        profile = p
        AudioSettings.eqPreset.value = p.eqPreset
        touch()
    }

    fun register(name: String, pin: String, remember: Boolean) {
        val clean = name.trim()
        if (clean.isEmpty() || clean.equals("Tamu", true)) { message = "Pilih nama lain"; return }
        if (profiles.any { it.name.equals(clean, true) }) { message = "Nama sudah dipakai"; return }
        if (authBusy) return
        authBusy = true
        viewModelScope.launch {
            val salt = Pin.newSalt()
            val hash = withContext(Dispatchers.Default) { Pin.hash(pin, salt) }
            enter(Profile(clean, salt, hash), remember)
            authBusy = false
        }
    }

    fun login(name: String, pin: String, remember: Boolean) {
        val wait = (store.lockUntil - System.currentTimeMillis() + 999) / 1000
        if (wait > 0) { message = "Terkunci. Tunggu $wait detik"; return }
        val p = profiles.firstOrNull { it.name == name } ?: return
        if (authBusy) return
        authBusy = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { Pin.hash(pin, p.salt) } == p.pinHash
            if (ok) {
                store.failedTries = 0
                enter(p, remember)
            } else {
                val tries = store.failedTries + 1
                if (tries >= 5) {
                    store.failedTries = 0
                    store.lockUntil = System.currentTimeMillis() + 30_000
                    message = "5x salah. Terkunci 30 detik"
                } else {
                    store.failedTries = tries
                    message = "PIN salah. Sisa ${5 - tries} percobaan"
                }
            }
            authBusy = false
        }
    }

    fun guest() { sessionEnds = 0; apply(Profile("Tamu", guest = true)) }

    private fun enter(p: Profile, remember: Boolean) {
        val now = System.currentTimeMillis()
        val updated = p.copy(logins = (listOf(now) + p.logins).take(5))
        store.save(updated)
        profiles = store.profiles()
        sessionEnds = now + if (remember) 7 * 86_400_000L else 30 * 60_000L
        store.session = Session(updated.name, sessionEnds)
        apply(updated)
        message = "Selamat datang, ${updated.name}"
    }

    fun logout(reason: String = "Sesi diakhiri") {
        playJob?.cancel()
        preparing = false
        controller?.run { stop(); clearMediaItems() }
        AudioSettings.sleep.value = SleepMode.Off
        store.session = null
        profile = null
        deviceTracks = emptyList()
        player = PlayerUi()
        message = reason
    }

    fun deleteProfile() {
        val name = profile?.name ?: return
        logout("Profil dihapus")
        store.delete(name)
        profiles = store.profiles()
    }

    private fun update(change: (Profile) -> Profile) {
        val old = profile ?: return
        val new = change(old)
        if (new.level > old.level) message = "NAIK LEVEL ${new.level} · ${new.rank}"
        profile = new
        store.save(new)
        if (!new.guest) profiles = profiles.map { if (it.name == new.name) new else it }
    }

    // ---- pustaka ----
    fun allTracks(): List<Track> =
        (Catalog.songs + (profile?.studio ?: emptyList()) + deviceTracks + saved.values + online.results + trending)
            .distinctBy { it.id }

    /** Simpan data lagu online ke database supaya tetap bisa ditampilkan setelah aplikasi dibuka lagi. */
    private fun remember(track: Track?) {
        if (track == null || !track.isOnline || track.id in saved) return
        saved = saved + (track.id to track)
        viewModelScope.launch(Dispatchers.IO) { runCatching { db.savedTracks().upsert(SavedTrack.from(track)) } }
    }

    private fun blockedByWifiOnly(tracks: List<Track>): Boolean {
        if (profile?.wifiOnly != true || tracks.none { it.isOnline }) return false
        val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        if (!wifi) message = "Mode Wi-Fi saja aktif. Sambungkan Wi-Fi atau matikan di Profil"
        return !wifi
    }

    fun setWifiOnly(v: Boolean) = update { it.copy(wifiOnly = v) }

    /** Kosong = lagu tren. Pencarian ditunda 450 ms agar tidak mengirim permintaan di tiap huruf. */
    fun searchOnline(query: String) {
        searchJob?.cancel()
        val q = query.trim()
        searchJob = viewModelScope.launch {
            if (q.isNotEmpty()) delay(450)
            if (q.isEmpty() && trending.isNotEmpty()) { online = OnlineState(trending); return@launch }
            online = online.copy(loading = true, error = null)
            try {
                val (yt, au) = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val a = async { runCatching { if (q.isEmpty()) YouTube.trending() else YouTube.search(q) } }
                        val b = async { runCatching { if (q.isEmpty()) Audius.trending() else Audius.search(q) } }
                        a.await() to b.await()
                    }
                }
                // Gagal di satu sumber tidak menggagalkan yang lain; error hanya kalau keduanya gagal.
                if (yt.isFailure && au.isFailure) throw yt.exceptionOrNull() ?: IOException("Tidak bisa terhubung")
                val list = (yt.getOrDefault(emptyList()) + au.getOrDefault(emptyList())).distinctBy { it.id }
                if (q.isEmpty()) trending = list
                online = OnlineState(list)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                online = OnlineState(error = "Tidak bisa terhubung ke sumber musik online. Cek data atau Wi-Fi, lalu coba lagi.")
            }
        }
    }

    fun retry() {
        playbackError = false
        controller?.run { prepare(); play() }
    }
    fun track(id: String) = allTracks().firstOrNull { it.id == id }

    fun toggleLike(id: String) = update {
        if (id in it.likes) it.copy(likes = it.likes - id) else { remember(track(id)); it.copy(likes = it.likes + id, xp = it.xp + 5) }
    }

    fun createPlaylist(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || profile?.playlists?.containsKey(clean) != false) {
            message = "Isi nama yang belum dipakai"
            return false
        }
        update { it.copy(playlists = it.playlists + (clean to emptyList())) }
        return true
    }

    fun deletePlaylist(name: String) = update { it.copy(playlists = it.playlists - name) }

    fun togglePlaylistTrack(name: String, id: String) = update {
        val list = it.playlists[name] ?: return@update it
        if (id !in list) remember(track(id))
        it.copy(playlists = it.playlists + (name to if (id in list) list - id else list + id))
    }

    fun saveStudio(track: Track) {
        if (track.title.isBlank()) { message = "Beri judul lagumu"; return }
        val saved = track.copy(id = "u${System.currentTimeMillis()}", title = track.title.trim(), artist = "Studiomu")
        update { it.copy(studio = it.studio + saved, xp = it.xp + 25) }
        message = "Lagu tersimpan di Pustaka"
    }

    fun deleteStudio(id: String) {
        removeFromQueue(id)
        update { p ->
            p.copy(studio = p.studio.filterNot { it.id == id }, likes = p.likes - id,
                history = p.history - id, playlists = p.playlists.mapValues { it.value - id })
        }
    }

    fun scanDevice() = viewModelScope.launch {
        val found = runCatching { scanDeviceMusic(getApplication()) }.getOrNull()
        if (profile == null) return@launch
        if (found == null) message = "Gagal membaca musik perangkat"
        else {
            deviceTracks = found
            message = "${found.size} lagu ditemukan"
        }
    }

    // ---- pemutar ----
    private fun withItems(tracks: List<Track>, replace: Boolean, action: (MediaController, List<MediaItem>) -> Unit): Job {
        if (replace) playJob?.cancel()
        val owner = profile?.name
        val job = viewModelScope.launch {
            preparing = true
            try {
                val items = tracks.map { files.mediaItem(it) }
                val c = controller
                if (c == null) message = "Pemutar belum siap, coba lagi"
                else if (owner != null && profile?.name == owner) action(c, items)
            } catch (e: java.io.IOException) {
                message = "Penyimpanan penuh atau tidak bisa ditulis"
            } finally {
                if (!replace || playJob == coroutineContext[Job]) preparing = false
            }
        }
        if (replace) playJob = job
        return job
    }

    fun play(tracks: List<Track>, start: Int = 0) {
        if (tracks.isEmpty()) { message = "Daftar masih kosong"; return }
        if (blockedByWifiOnly(tracks)) return
        playbackError = false
        remember(tracks.getOrNull(start))
        withItems(tracks, true) { c, items ->
            c.setMediaItems(items, start, 0)
            c.prepare()
            c.play()
            countPlay(items[start].mediaId)
        }
    }

    fun enqueue(track: Track, next: Boolean) {
        if (blockedByWifiOnly(listOf(track))) return
        remember(track)
        enqueueNow(track, next)
    }

    private fun enqueueNow(track: Track, next: Boolean) = withItems(listOf(track), false) { c, items ->
        val at = if (next && c.mediaItemCount > 0) c.currentMediaItemIndex + 1 else c.mediaItemCount
        c.addMediaItem(at, items[0])
        c.prepare()
        message = if (next) "Diputar berikutnya" else "Masuk antrean"
    }

    private fun countPlay(id: String) = update {
        it.copy(history = (listOf(id) + (it.history - id)).take(12),
            playCounts = it.playCounts + (id to (it.playCounts[id] ?: 0) + 1), xp = it.xp + 10)
    }

    fun toggle() {
        val c = controller ?: return
        playbackError = false
        if (c.mediaItemCount == 0) play(Catalog.songs)
        else if (c.isPlaying) c.pause()
        else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
            c.prepare(); c.play()
        }
    }

    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun seek(fraction: Float) { controller?.let { if (it.duration > 0) it.seekTo((it.duration * fraction).toLong()) } }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun setRepeat(mode: Int) { controller?.repeatMode = mode }
    fun setSpeed(v: Float) { controller?.setPlaybackSpeed(v) }
    fun setVolume(v: Float) { controller?.volume = v }
    fun jumpTo(index: Int) { controller?.run { seekTo(index, 0); play() } }
    fun moveQueue(from: Int, to: Int) { controller?.run { if (to in 0 until mediaItemCount) moveMediaItem(from, to) } }
    fun removeAt(index: Int) { controller?.removeMediaItem(index) }
    fun clearQueue() { controller?.run { stop(); clearMediaItems() } }
    private fun removeFromQueue(id: String) {
        val c = controller ?: return
        for (i in c.mediaItemCount - 1 downTo 0) if (c.getMediaItemAt(i).mediaId == id) c.removeMediaItem(i)
    }

    fun setEq(preset: Int) {
        AudioSettings.eqPreset.value = preset
        update { it.copy(eqPreset = preset) }
    }

    fun startSleep(minutes: Int, finishSong: Boolean, fade: Boolean) {
        val m = minutes.coerceIn(1, 1439)
        AudioSettings.sleep.value = SleepMode.At(System.currentTimeMillis() + m * 60_000L, m, finishSong, fade)
        message = "Timer tidur $m menit aktif"
    }

    fun sleepEndOfTrack() { AudioSettings.sleep.value = SleepMode.EndOfTrack; message = "Berhenti di akhir lagu" }
    fun sleepOff() { AudioSettings.sleep.value = SleepMode.Off; message = "Timer mati" }

    fun setCalm(v: Boolean) = update { it.copy(calm = v) }
    fun setIdle(seconds: Int) = update { it.copy(idleSeconds = seconds) }

    /** Tingkat suara 0..1 untuk visualizer. File perangkat tidak dianalisis. */
    fun level(): Float {
        val c = controller ?: return 0f
        if (!c.isPlaying) return 0f
        val env = files.envelopes[c.currentMediaItem?.mediaId] ?: return 0.35f
        return env.getOrElse((c.currentPosition / 50).toInt()) { 0f }
    }

    // ---- misi harian ----
    fun todaySeconds() = profile?.dailySeconds?.get(LocalDate.now().toString()) ?: 0

    fun claimQuest() {
        val today = LocalDate.now().toString()
        if (todaySeconds() < QUEST_SECONDS || profile?.questClaimed == today) return
        update { it.copy(questClaimed = today, xp = it.xp + 50) }
        message = "Misi selesai: +50 XP"
    }

    private fun everySecond() {
        val p = profile ?: return
        if (!p.guest && System.currentTimeMillis() > sessionEnds) { logout("Sesi habis. Masuk lagi"); return }
        if (controller?.isPlaying == true) update {
            val today = LocalDate.now().toString()
            val total = (it.dailySeconds[today] ?: 0) + 1
            // simpan hanya 30 hari terakhir
            val daily = (it.dailySeconds + (today to total)).toSortedMap().entries.toList().takeLast(30)
                .associate { e -> e.key to e.value }
            it.copy(dailySeconds = daily, xp = it.xp + if (total % 30 == 0) 5 else 0)
        }
    }

    private fun sync() {
        val c = controller ?: return
        if (profile == null) return
        val meta = c.currentMediaItem?.mediaMetadata
        val queue = if (c.mediaItemCount == player.queue.size && player.queue.indices.all { c.getMediaItemAt(it).mediaId == player.queue[it].first }) player.queue
        else List(c.mediaItemCount) { c.getMediaItemAt(it).let { m -> m.mediaId to (m.mediaMetadata.title?.toString() ?: "Lagu") } }
        player = PlayerUi(
            trackId = c.currentMediaItem?.mediaId,
            title = meta?.title?.toString() ?: "Pilih lagu",
            artist = meta?.artist?.toString() ?: "Lunatide",
            playing = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0),
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            speed = c.playbackParameters.speed,
            volume = c.volume,
            queue = queue,
            index = c.currentMediaItemIndex,
            error = playbackError,
        )
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
    }
}
