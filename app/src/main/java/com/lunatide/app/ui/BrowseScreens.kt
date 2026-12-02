package com.lunatide.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lunatide.app.MainViewModel
import com.lunatide.app.QUEST_SECONDS
import com.lunatide.app.data.*
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun Page(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
)

/** Baris lagu standar: ketuk untuk memutar, tombol ⋮ untuk menu lengkap. */
fun androidx.compose.foundation.lazy.LazyListScope.trackList(
    vm: MainViewModel, tracks: List<Track>, section: String, open: (Sheet) -> Unit,
) {
    if (tracks.isEmpty()) item(key = "$section-empty") { Text("Masih kosong.", color = Muted) }
    items(tracks.size, key = { "$section-${tracks[it].id}" }) { i ->
        val track = tracks[i]
        TrackRow(track, vm.player.trackId == track.id, Modifier.enter(i), onClick = { vm.play(tracks, i) }) {
            IconTap("⋮", "Menu ${track.title}") { open(Sheet.TrackMenu(track)) }
        }
    }
}

@Composable
fun HomeScreen(vm: MainViewModel, profile: Profile, open: (Sheet) -> Unit) {
    val hour = LocalTime.now().hour
    val greeting = when { hour < 11 -> "Selamat pagi"; hour < 15 -> "Selamat siang"; hour < 18 -> "Selamat sore"; else -> "Selamat malam" }
    val history = profile.history.mapNotNull(vm::track).take(5)
    val today = vm.todaySeconds()
    val claimed = profile.questClaimed == LocalDate.now().toString()
    Page {
        item { PageTitle("$greeting,\n${profile.name}") }
        item {
            Text("Level ${profile.level} · ${profile.rank}")
            LinearProgressIndicator({ profile.xp % 100 / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp).height(10.dp))
        }
        item {
            Column(Modifier.fillMaxWidth().enter(1).clip(Slant()).background(Deep).padding(horizontal = 22.dp, vertical = 14.dp)) {
                Text("MISI HARIAN", color = Cyan, style = MaterialTheme.typography.titleMedium)
                Text("Dengarkan 10 menit hari ini (${time(today.coerceAtMost(QUEST_SECONDS) * 1000L)} / 10:00)")
                LinearProgressIndicator({ (today / QUEST_SECONDS.toFloat()).coerceAtMost(1f) }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                SlantButton(if (claimed) "Sudah diklaim" else "Klaim +50 XP", enabled = !claimed && today >= QUEST_SECONDS,
                    selected = !claimed && today >= QUEST_SECONDS) { vm.claimQuest() }
            }
        }
        item { SlantButton(if (vm.preparing) "Menyiapkan..." else "▶ Putar semua") { vm.play(Catalog.songs) } }
        item { Heading("Rilisan malam") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(Catalog.songs, key = { it.id }) { track ->
                    val index = Catalog.songs.indexOf(track)
                    Column(Modifier.width(140.dp).enter(index + 2).bob(index * 300).springPress { vm.play(Catalog.songs, index) }) {
                        CoverArt(track, Modifier.size(140.dp))
                        Text(track.title, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                        Text(track.mood.label, color = Muted)
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            item { Heading("Terakhir diputar") }
            trackList(vm, history, "history", open)
        }
    }
}

@Composable
fun SearchScreen(vm: MainViewModel, profile: Profile, open: (Sheet) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableStateOf<Mood?>(null) }
    var sort by rememberSaveable { mutableStateOf("asli") }
    LaunchedEffect(query) { vm.searchOnline(query) }
    val local = vm.allTracks().filter { !it.isOnline }
        .filter { (it.title + " " + it.artist).contains(query.trim(), true) }
        .filter { mood == null || (it.uri == null && it.mood == mood) }
        .let { list ->
            when (sort) {
                "judul" -> list.sortedBy { it.title.lowercase() }
                "populer" -> list.sortedByDescending { profile.playCounts[it.id] ?: 0 }
                else -> list
            }
        }
    Page {
        item { PageTitle("Cari") }
        item {
            OutlinedTextField(query, { query = it; vm.touch() }, Modifier.fillMaxWidth(),
                label = { Text("Judul atau artis") }, singleLine = true)
        }
        item { Heading(if (query.isBlank()) "Sedang tren online" else "Hasil online") }
        if (vm.online.loading) item(key = "online-loading") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { repeat(3) { SkeletonRow(it) } }
        }
        vm.online.error?.let { error ->
            item(key = "online-error") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(error, color = Hot)
                    SlantButton("↻ Coba lagi") { vm.searchOnline(query) }
                }
            }
        }
        if (vm.online.error == null && !vm.online.loading && vm.online.results.isNotEmpty()) trackList(vm, vm.online.results, "online", open)
        else if (vm.online.error == null && !vm.online.loading) item(key = "online-empty") { Text("Tidak ada hasil online.", color = Muted) }
        item(key = "online-credit") {
            Text("Musik online dari YouTube Music (tidak resmi) dan Audius. Hak cipta milik para pemiliknya. Memutar online memakai kuota internet.",
                color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        item { Heading("Koleksimu") }
        item { Choices(listOf<Pair<Mood?, String>>(null to "Semua") + Mood.entries.map { it to it.label }, mood) { mood = it } }
        item { Choices(listOf("asli" to "Asli", "judul" to "Judul", "populer" to "Terpopuler"), sort) { sort = it } }
        item { Heading("${local.size} lagu") }
        trackList(vm, local, "search", open)
    }
}

/** Kerangka pemuatan: kotak berdenyut mengikuti jam bersama. */
@Composable
private fun SkeletonRow(index: Int) {
    val clock = animationSeconds()
    Box(
        Modifier.fillMaxWidth().height(58.dp).graphicsLayer { alpha = 0.35f + 0.25f * kotlin.math.sin(clock.value * 4f + index) }
            .clip(Slant()).background(Deep),
    )
}
