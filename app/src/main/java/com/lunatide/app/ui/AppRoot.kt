package com.lunatide.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunatide.app.MainViewModel
import com.lunatide.app.data.Track
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class Tab(val label: String, val icon: String) {
    HOME("Beranda", "◆"), SEARCH("Cari", "⌕"), LIBRARY("Pustaka", "▤"),
    FORTUNE("Ramalan", "✦"), STUDIO("Studio", "♫"), PROFILE("Profil", "☾"),
}

sealed interface Sheet {
    data object Timer : Sheet
    data object Sound : Sheet
    data object Queue : Sheet
    data object Help : Sheet
    data class TrackMenu(val track: Track) : Sheet
    data class PickSongs(val playlist: String) : Sheet
    data class Confirm(val text: String, val action: String, val onYes: () -> Unit) : Sheet
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun AppRoot(vm: MainViewModel) {
    val profile = vm.profile
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var playlist by rememberSaveable { mutableStateOf<String?>(null) }
    var nowOpen by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var idle by remember { mutableStateOf(false) }

    LaunchedEffect(profile?.name) {
        if (profile == null) { tab = Tab.HOME; playlist = null; nowOpen = false; sheet = null; idle = false }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            val limit = vm.profile?.idleSeconds ?: 0
            if (limit > 0 && System.currentTimeMillis() - vm.lastTouch > limit * 1000L) idle = true
        }
    }

    CompositionLocalProvider(LocalCalm provides (profile?.calm == true)) {
        Box(
            Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) { awaitPointerEvent(PointerEventPass.Initial); vm.touch() }
                }
            },
        ) {
            TideBackground(vm::level)
            Surface(color = androidx.compose.ui.graphics.Color.Transparent, contentColor = Foam) {
                if (profile == null) LoginScreen(vm)
                else Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                    AnimatedContent(
                        tab, Modifier.weight(1f),
                        transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() },
                        label = "tab",
                    ) { current ->
                        val open: (Sheet) -> Unit = { sheet = it }
                        when (current) {
                            Tab.HOME -> HomeScreen(vm, profile, open)
                            Tab.SEARCH -> SearchScreen(vm, profile, open)
                            Tab.LIBRARY -> LibraryScreen(vm, profile, playlist, { playlist = it }, open)
                            Tab.FORTUNE -> FortuneScreen(vm)
                            Tab.STUDIO -> StudioScreen(vm, profile, open)
                            Tab.PROFILE -> ProfileScreen(vm, profile, open) { idle = true }
                        }
                    }
                    MiniPlayer(vm) { nowOpen = true }
                    Row(Modifier.fillMaxWidth().background(Ink).padding(4.dp)) {
                        Tab.entries.forEach { item ->
                            Column(
                                Modifier.weight(1f).heightIn(min = 52.dp).testTag("tab-${item.name}")
                                    .background(if (tab == item) Foam else Ink, Slant(6f))
                                    .clickable { tab = item; playlist = null },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                val color = if (tab == item) Ink else Foam
                                Text(item.icon, color = color)
                                Text(item.label, color = color, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Clip)
                            }
                        }
                    }
                }

                // urutan BackHandler: yang terakhir aktif menang
                BackHandler(playlist != null && tab == Tab.LIBRARY) { playlist = null }
                AnimatedVisibility(
                    nowOpen && profile != null,
                    enter = slideInVertically { it }, exit = slideOutVertically { it },
                ) { NowPlayingScreen(vm, { sheet = it }) { nowOpen = false } }
                BackHandler(nowOpen) { nowOpen = false }

                if (profile != null) sheet?.let { current -> SheetHost(vm, current, { sheet = it }) { sheet = null } }
                BackHandler(sheet != null) { sheet = null }

                if (idle && profile != null) IdleScreen(vm) { idle = false; vm.touch() }
                BackHandler(idle) { idle = false; vm.touch() }
            }

            vm.message?.let { text ->
                LaunchedEffect(text) { delay(2600); vm.message = null }
                Text(
                    text, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp)
                        .background(Foam, Slant()).padding(horizontal = 24.dp, vertical = 12.dp),
                    color = Ink, style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun IdleScreen(vm: MainViewModel, onWake: () -> Unit) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(1000) } }
    Column(
        Modifier.fillMaxSize().background(Ink.copy(alpha = 0.88f)).clickable(onClick = onWake),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        MoonPhase(Modifier.size(150.dp).bob(distance = 10f))
        Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), Modifier.bob(500, 7f), fontSize = 76.sp,
            style = MaterialTheme.typography.displayLarge)
        Text(if (vm.player.playing) "♪ ${vm.player.title}" else "Laut sedang tenang")
        Text("Sentuh untuk kembali", color = Muted)
    }
}
