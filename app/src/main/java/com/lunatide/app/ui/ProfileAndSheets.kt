package com.lunatide.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.lunatide.app.MainViewModel
import com.lunatide.app.data.*
import com.lunatide.app.playback.AudioSettings
import com.lunatide.app.playback.SleepMode
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import kotlin.math.roundToInt

private fun date(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

@Composable
fun ProfileScreen(vm: MainViewModel, profile: Profile, open: (Sheet) -> Unit, onIdle: () -> Unit) {
    val week = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
    val values = week.map { profile.dailySeconds[it.toString()] ?: 0 }
    val favorite = profile.playCounts.maxByOrNull { it.value }?.key?.let(vm::track)
    Page {
        item { PageTitle(profile.name) }
        item {
            val xp by animateIntAsState(profile.xp, tween(900), label = "xp")
            Text("Level ${profile.level} · ${profile.rank} · $xp XP")
        }
        item { Text("${profile.totalPlays} kali putar · ${profile.totalSeconds / 60} menit (30 hari)") }
        item { Text("Lagu favorit: ${favorite?.title ?: "belum ada"}") }
        item { Heading("7 hari terakhir") }
        item {
            Column {
                Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                    val slot = size.width / 7
                    val top = values.max().coerceAtLeast(60).toFloat()
                    values.forEachIndexed { i, v ->
                        val h = size.height * v / top
                        drawRect(if (i == 6) Foam else Cyan, Offset(i * slot + slot * 0.2f, size.height - h.coerceAtLeast(3f)),
                            Size(slot * 0.6f, h.coerceAtLeast(3f)))
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    week.forEachIndexed { i, day ->
                        Text("${day.dayOfMonth}\n${values[i] / 60}m", Modifier.weight(1f),
                            color = Muted, style = MaterialTheme.typography.labelSmall,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        item { Heading("Pencapaian") }
        val medals = achievements(profile)
        items(medals.size) { i ->
            val a = medals[i]
            Row(
                Modifier.fillMaxWidth().clip(Slant()).background(if (a.done) Blue else Deep.copy(alpha = 0.6f)).padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (a.done) "★" else "☆", color = if (a.done) Cyan else Muted, style = MaterialTheme.typography.headlineMedium)
                Column(Modifier.padding(start = 12.dp)) { Text(a.title, style = MaterialTheme.typography.titleMedium); Text(a.hint, color = Muted) }
            }
        }
        item { Heading("Pengaturan") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlantButton("Suara", selected = false) { open(Sheet.Sound) }
                SlantButton("☾ Timer", selected = false) { open(Sheet.Timer) }
                SlantButton("Bantuan", selected = false) { open(Sheet.Help) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(profile.calm, vm::setCalm); Text("  Mode kalem (animasi latar mati)")
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(profile.wifiOnly, vm::setWifiOnly); Text("  Musik online hanya lewat Wi-Fi (hemat kuota)")
            }
        }
        item { Text("Mode diam muncul setelah") }
        item { Choices(listOf(20 to "20 detik", 45 to "45 detik", 120 to "2 menit", 0 to "Tidak pernah"), profile.idleSeconds, vm::setIdle) }
        item { SlantButton("Coba mode diam", selected = false, onClick = onIdle) }
        item { Heading("Sesi") }
        item { Text(if (profile.guest) "Mode tamu. Data hilang setelah keluar." else "Berakhir: ${date(vm.sessionEnds)}") }
        items(profile.logins.size) { Text("Masuk ${date(profile.logins[it])}", color = Muted) }
        item {
            SlantButton("Kunci / keluar") {
                open(Sheet.Confirm(if (profile.guest) "Keluar? Data tamu akan hilang." else "Keluar dari sesi ini?", "Ya, keluar") { vm.logout() })
            }
        }
        if (!profile.guest) item {
            SlantButton("Hapus profil", selected = false) {
                open(Sheet.Confirm("Hapus profil beserta playlist, karya, dan levelnya? Tidak bisa dibatalkan.", "Ya, hapus") { vm.deleteProfile() })
            }
        }
    }
}

/** Panel bawah buatan sendiri untuk semua pilihan dan konfirmasi. */
@Composable
fun SheetHost(vm: MainViewModel, sheet: Sheet, open: (Sheet) -> Unit, close: () -> Unit) {
    val profile = vm.profile ?: return
    // Panel naik dengan pegas, latar gelap memudar masuk. Tombol tutup tetap terlihat di bawah.
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }.background(Ink.copy(alpha = 0.75f))
            .clickable(interactionSource = null, indication = null, onClick = close),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.88f).wrapContentHeight(Alignment.Bottom)
                .graphicsLayer { translationY = (1f - appear.value) * 160.dp.toPx() }
                .background(Deep).clickable(interactionSource = null, indication = null) {}
                .navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 20.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
            when (sheet) {
                Sheet.Timer -> {
                    val mode by AudioSettings.sleep.collectAsState()
                    var minutes by remember { mutableStateOf(15) }
                    var finish by remember { mutableStateOf(false) }
                    var fade by remember { mutableStateOf(true) }
                    Heading("Timer tidur bulan")
                    Text(timerLabel(), color = Cyan, style = MaterialTheme.typography.displayLarge)
                    Text("Durasi: %d jam %02d menit".format(minutes / 60, minutes % 60))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SlantButton("-5", selected = false) { minutes = (minutes - 5).coerceAtLeast(1) }
                        SlantButton("-1", selected = false) { minutes = (minutes - 1).coerceAtLeast(1) }
                        SlantButton("+1", selected = false) { minutes = (minutes + 1).coerceAtMost(1439) }
                        SlantButton("+5", selected = false) { minutes = (minutes + 5).coerceAtMost(1439) }
                    }
                    Choices(listOf(5 to "5 mnt", 15 to "15 mnt", 30 to "30 mnt", 60 to "1 jam", 120 to "2 jam"), minutes) { minutes = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(finish, { finish = it }); Text("  Selesaikan lagu yang sedang diputar")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(fade && !finish, { fade = it }, enabled = !finish); Text("  Suara mengecil pelan-pelan (20 detik)")
                    }
                    SlantButton("☾ Mulai timer") { vm.startSleep(minutes, finish, fade && !finish) }
                    SlantButton("Berhenti di akhir lagu ini", selected = false) { vm.sleepEndOfTrack() }
                    if (mode != SleepMode.Off) SlantButton("Matikan timer", selected = false) { vm.sleepOff() }
                }
                Sheet.Sound -> {
                    Heading("Suara")
                    Text("Volume aplikasi ${(vm.player.volume * 100).roundToInt()}%")
                    Slider(vm.player.volume, { vm.setVolume(it); vm.touch() })
                    Text("Kecepatan")
                    Choices(listOf(0.75f to "0,75x", 1f to "1x", 1.25f to "1,25x", 1.5f to "1,5x"), vm.player.speed, vm::setSpeed)
                    Text("Equalizer")
                    Choices(AudioSettings.eqNames.mapIndexed { i, n -> i to n }, profile.eqPreset, vm::setEq)
                }
                Sheet.Queue -> {
                    Heading("Antrean (${vm.player.queue.size})")
                    if (vm.player.queue.isEmpty()) Text("Antrean kosong.", color = Muted)
                    vm.player.queue.forEachIndexed { i, (_, title) ->
                        Row(
                            Modifier.fillMaxWidth().background(if (i == vm.player.index) Blue else Ink.copy(alpha = 0.4f))
                                .clickable { vm.jumpTo(i) }.padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}. $title", Modifier.weight(1f), maxLines = 1)
                            IconTap("▲", "Naikkan") { vm.moveQueue(i, i - 1) }
                            IconTap("▼", "Turunkan") { vm.moveQueue(i, i + 1) }
                            IconTap("✕", "Keluarkan") { vm.removeAt(i) }
                        }
                    }
                    SlantButton("Bersihkan antrean", selected = false) { vm.clearQueue() }
                }
                Sheet.Help -> {
                    Heading("Bantuan")
                    listOf(
                        "Geser visualizer ke kiri atau kanan untuk ganti lagu.",
                        "Ketuk bar pemutar untuk membuka layar penuh.",
                        "Tombol ⋮ membuka menu lengkap sebuah lagu.",
                        "Kontrol juga ada di notifikasi dan layar kunci.",
                    ).forEach { Text("◆ $it") }
                }
                is Sheet.TrackMenu -> {
                    val t = sheet.track
                    Heading(t.title)
                    SlantButton(if (t.id in profile.likes) "♥ Batal suka" else "♡ Suka") { vm.toggleLike(t.id) }
                    SlantButton("Putar berikutnya", selected = false) { vm.enqueue(t, true); close() }
                    SlantButton("Tambah ke antrean", selected = false) { vm.enqueue(t, false); close() }
                    Text("Playlist (ketuk untuk tambah atau lepas)")
                    profile.playlists.forEach { (name, ids) ->
                        SlantButton((if (t.id in ids) "✓ " else "+ ") + name, selected = t.id in ids) { vm.togglePlaylistTrack(name, t.id) }
                    }
                    if (profile.studio.any { it.id == t.id }) SlantButton("Hapus karya ini", selected = false) {
                        open(Sheet.Confirm("Hapus \"${t.title}\" dari Studio?", "Ya, hapus") { vm.deleteStudio(t.id) })
                    }
                }
                is Sheet.PickSongs -> {
                    Heading("Isi ${sheet.playlist}")
                    val ids = profile.playlists[sheet.playlist].orEmpty()
                    vm.allTracks().forEach { t ->
                        SlantButton((if (t.id in ids) "✓ " else "+ ") + t.title, Modifier.fillMaxWidth(), selected = t.id in ids) {
                            vm.togglePlaylistTrack(sheet.playlist, t.id)
                        }
                    }
                }
                is Sheet.Confirm -> {
                    Heading("Konfirmasi")
                    Text(sheet.text)
                    SlantButton(sheet.action, selected = false) { close(); sheet.onYes() }
                }
            }
            }
            SlantButton(if (sheet is Sheet.Confirm) "Batal" else "Tutup", Modifier.padding(vertical = 12.dp), onClick = close)
        }
    }
}
