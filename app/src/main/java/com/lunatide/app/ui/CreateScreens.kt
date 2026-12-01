package com.lunatide.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lunatide.app.MainViewModel
import com.lunatide.app.data.*
import kotlin.math.roundToInt
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    vm: MainViewModel, profile: Profile, openName: String?,
    onOpen: (String?) -> Unit, open: (Sheet) -> Unit,
) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.scanDevice()
        else vm.message = "Izin ditolak. Aktifkan lewat Pengaturan aplikasi."
    }
    var newName by rememberSaveable { mutableStateOf("") }
    val list = openName?.let { profile.playlists[it] }

    Page {
        if (openName != null && list != null) {
            val tracks = list.mapNotNull(vm::track)
            item { SlantButton("◀ Pustaka", selected = false) { onOpen(null) } }
            item { PageTitle(openName) }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlantButton("▶ Putar") { vm.play(tracks) }
                    SlantButton("+ Isi lagu", selected = false) { open(Sheet.PickSongs(openName)) }
                    SlantButton("Hapus", selected = false) {
                        open(Sheet.Confirm("Hapus playlist \"$openName\"?", "Ya, hapus") { vm.deletePlaylist(openName); onOpen(null) })
                    }
                }
            }
            trackList(vm, tracks, "playlist", open)
        } else {
            item { PageTitle("Pustaka") }
            item { Heading("Playlist") }
            item { Choices(profile.playlists.map { (name, ids) -> name to "$name · ${ids.count { vm.track(it) != null }}" }, "") { onOpen(it) } }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newName, { newName = it.take(24); vm.touch() }, Modifier.weight(1f),
                        label = { Text("Playlist baru") }, singleLine = true)
                    SlantButton("Buat") { if (vm.createPlaylist(newName)) { onOpen(newName.trim()); newName = "" } }
                }
            }
            item { Heading("Disukai ♥") }
            trackList(vm, profile.likes.mapNotNull(vm::track), "likes", open)
            item { Heading("Musik di perangkat") }
            item {
                SlantButton("Pindai perangkat") {
                    if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) vm.scanDevice()
                    else ask.launch(permission)
                }
            }
            trackList(vm, vm.deviceTracks, "device", open)
        }
    }
}

@Composable
fun FortuneScreen(vm: MainViewModel) {
    var deck by remember { mutableStateOf(Mood.entries.shuffled().take(3)) }
    var picked by remember { mutableStateOf<Int?>(null) }
    Page {
        item { PageTitle("Ramalan\nNada") }
        item { Text("Pilih satu kartu untuk menyusun antrean.") }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                deck.forEachIndexed { i, mood ->
                    val flip by animateFloatAsState(if (picked == i) 180f else 0f, tween(700), label = "flip")
                    Box(
                        Modifier.weight(1f).height(190.dp).bob(i * 450, 8f)
                            .graphicsLayer { rotationY = flip; cameraDistance = 14 * density }
                            .background(if (flip > 90) Foam else Blue).border(3.dp, Foam)
                            .clickable(enabled = picked == null) {
                                picked = i
                                vm.play(Catalog.songs.filter { it.mood == mood })
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (flip > 90) Text(
                            "${mood.card}\n\n${mood.label}", Modifier.graphicsLayer { rotationY = 180f }.padding(6.dp),
                            color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                        ) else Text(listOf("I", "II", "III")[i], style = MaterialTheme.typography.displayLarge)
                    }
                }
            }
        }
        item { SlantButton("Kocok ulang", selected = false) { deck = Mood.entries.shuffled().take(3); picked = null } }
    }
}

/** Studio: rakit lagu sendiri dari parameter synth. */
@Composable
fun StudioScreen(vm: MainViewModel, profile: Profile, open: (Sheet) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableStateOf(Mood.TENANG) }
    var style by rememberSaveable { mutableStateOf(Style.LOFI) }
    var bpm by rememberSaveable { mutableStateOf(95f) }
    var root by rememberSaveable { mutableStateOf(55) }
    var bars by rememberSaveable { mutableStateOf(24) }
    var seed by rememberSaveable { mutableStateOf(7) }
    fun draft() = Track("preview", title.ifBlank { "Pratinjau" }, mood, style, bpm.roundToInt(), root, seed, bars, "Studiomu")

    Page {
        item { PageTitle("Studio") }
        item {
            OutlinedTextField(title, { title = it.take(30); vm.touch() }, Modifier.fillMaxWidth(),
                label = { Text("Judul lagumu") }, singleLine = true)
        }
        item { CoverArt(draft(), Modifier.size(150.dp).bob()) }
        item { Heading("Gaya") }
        item { Choices(Style.entries.map { it to it.label }, style) { style = it } }
        item { Heading("Mood") }
        item { Choices(Mood.entries.map { it to it.label }, mood) { mood = it } }
        item { Heading("Tempo ${bpm.roundToInt()} BPM") }
        item { Slider(bpm, { bpm = it }, valueRange = 60f..160f) }
        item { Heading("Nada dasar") }
        item { Choices(listOf(48 to "C", 50 to "D", 52 to "E", 53 to "F", 55 to "G", 57 to "A"), root) { root = it } }
        item { Heading("Panjang") }
        item { Choices(listOf(16 to "Pendek", 24 to "Sedang", 40 to "Panjang"), bars) { bars = it } }
        item { SlantButton("⚄ Acak melodi (#$seed)", selected = false) { seed = Random.nextInt(1, 100_000) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlantButton(if (vm.preparing) "Merakit..." else "▶ Dengar", enabled = !vm.preparing) { vm.play(listOf(draft())) }
                SlantButton("Simpan", selected = false) { vm.saveStudio(draft().copy(title = title)) }
            }
        }
        item { Heading("Karyaku") }
        trackList(vm, profile.studio, "studio", open)
    }
}
