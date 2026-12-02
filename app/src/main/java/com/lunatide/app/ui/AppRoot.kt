package com.lunatide.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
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

    ProvideMotion(profile?.calm == true) {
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
                    val lite = LocalLite.current
                    AnimatedContent(
                        tab, Modifier.weight(1f),
                        transitionSpec = {
                            if (lite) fadeIn(tween(160)) togetherWith fadeOut(tween(100))
                            else {
                                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 5 * dir } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(160)) { -it / 6 * dir } + fadeOut(tween(110)))
                            }
                        },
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
                    TabBar(tab) { tab = it; playlist = null }
                }

                // urutan BackHandler: yang terakhir aktif menang
                BackHandler(playlist != null && tab == Tab.LIBRARY) { playlist = null }
                AnimatedVisibility(
                    nowOpen && profile != null,
                    enter = slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
                ) { NowPlayingScreen(vm, { sheet = it }) { nowOpen = false } }
                BackHandler(nowOpen) { nowOpen = false }

                if (profile != null) sheet?.let { current -> SheetHost(vm, current, { sheet = it }) { sheet = null } }
                BackHandler(sheet != null) { sheet = null }

                if (idle && profile != null) IdleScreen(vm) { idle = false; vm.touch() }
                BackHandler(idle) { idle = false; vm.touch() }
            }

            vm.message?.let { text ->
                LaunchedEffect(text) { delay(2600); vm.message = null }
                val pop = remember(text) { Animatable(0f) }
                LaunchedEffect(text) { pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 500f)) }
                Text(
                    text, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp)
                        .graphicsLayer { alpha = pop.value.coerceIn(0f, 1f); translationY = (pop.value - 1f) * 90.dp.toPx() }
                        .background(Foam, Slant()).padding(horizontal = 24.dp, vertical = 12.dp),
                    color = Ink, style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** Bar tab: penanda jajaran genjang meluncur dengan pegas, ikon tab aktif membesar. */
@Composable
private fun TabBar(current: Tab, onPick: (Tab) -> Unit) {
    val count = Tab.entries.size
    var width by remember { mutableIntStateOf(0) }
    val position = animateFloatAsState(
        current.ordinal.toFloat(), spring(dampingRatio = 0.62f, stiffness = 420f), label = "tabPosition",
    )
    Box(Modifier.fillMaxWidth().background(Ink).padding(4.dp)) {
        Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }) {
            Box(
                Modifier.fillMaxWidth(1f / count).height(56.dp)
                    .graphicsLayer { translationX = position.value * (width / count.toFloat()) }
                    .background(Foam, Slant(6f)),
            )
            Row(Modifier.fillMaxWidth()) {
                Tab.entries.forEach { item ->
                    val selected = current == item
                    val lift = animateFloatAsState(
                        if (selected) 1.3f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "tabLift",
                    )
                    Column(
                        Modifier.weight(1f).height(56.dp).testTag("tab-${item.name}")
                            .clickable(interactionSource = null, indication = null) { onPick(item) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val color = if (selected) Ink else Foam
                        Text(item.icon, color = color, modifier = Modifier.graphicsLayer { scaleX = lift.value; scaleY = lift.value })
                        Text(item.label, color = color, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Clip)
                    }
                }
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
