package com.lunatide.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.lunatide.app.MainViewModel
import com.lunatide.app.playback.AudioSettings
import com.lunatide.app.playback.SleepMode
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun timerLabel(): String {
    val mode by AudioSettings.sleep.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(mode) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    return when (val m = mode) {
        SleepMode.Off -> "Mati"
        SleepMode.EndOfTrack -> "Akhir lagu"
        is SleepMode.At -> time((m.deadline - now + 999).coerceAtLeast(0))
    }
}

@Composable
fun MiniPlayer(vm: MainViewModel, onExpand: () -> Unit) {
    val p = vm.player
    Column(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.95f))) {
        LinearProgressIndicator(
            { if (p.durationMs > 0) p.positionMs.toFloat() / p.durationMs else 0f },
            Modifier.fillMaxWidth().height(3.dp),
        )
        Row(
            Modifier.testTag("miniplayer").clickable(onClick = onExpand).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpinningDisc(p.playing, Modifier.size(44.dp))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(if (vm.preparing) "Menyiapkan audio..." else p.title, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(p.artist, color = Muted, maxLines = 1, style = MaterialTheme.typography.bodySmall)
            }
            IconTap(if (p.playing) "❚❚" else "▶", if (p.playing) "Jeda" else "Putar") { vm.toggle() }
            IconTap("»", "Lagu berikutnya") { vm.next() }
        }
    }
}

@Composable
private fun SpinningDisc(playing: Boolean, modifier: Modifier) {
    val clock = animationSeconds()
    Canvas(modifier) {
        rotate(clock.value * if (playing) 140f else 25f) {
            drawCircle(Brush.sweepGradient(listOf(Cyan, Deep, Foam, Blue, Cyan)))
        }
        drawCircle(Ink, size.minDimension * 0.12f)
    }
}

/** Bulan di tengah: bayangannya bergeser mengikuti progres lagu. Cincin batang bergetar mengikuti tingkat suara. */
@Composable
private fun Visualizer(vm: MainViewModel, modifier: Modifier) {
    val clock = animationSeconds()
    val lite = LocalLite.current
    val count = if (lite) 36 else 72
    Canvas(modifier) {
        val t = clock.value
        val level = vm.level()
        val p = vm.player
        val progress = if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
        val base = size.minDimension * 0.28f
        for (i in 0 until count) {
            val wobble = abs(sin(i * 0.7f + t * 3) * sin(i * 0.23f - t * 2))
            val length = base * (0.08f + wobble * (0.12f + level * 0.55f))
            rotate(i * (360f / count) + t * 15f) {
                drawLine(if (i % 3 == 0) Foam else Cyan, Offset(center.x, center.y - base - 12),
                    Offset(center.x, center.y - base - 12 - length), strokeWidth = if (lite) 10f else 7f)
            }
        }
        val radius = base * (1 + level * 0.08f)
        drawCircle(Brush.radialGradient(listOf(Cyan.copy(alpha = 0.35f), Cyan.copy(alpha = 0f)), center, radius * 1.9f), radius * 1.9f, center)
        drawCircle(Foam, radius)
        // Fase bulan: bayangan menyapu dari kiri ke kanan selama lagu berjalan.
        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, radius)) }
        val shift = (progress * 2f - 1f) * radius * 2.05f * -1f
        clipPath(circle) { drawCircle(Blue, radius * 1.02f, Offset(center.x + shift, center.y)) }
    }
}

/** Layar penuh. Geser piringan ke kiri/kanan untuk ganti lagu. */
@Composable
fun NowPlayingScreen(vm: MainViewModel, open: (Sheet) -> Unit, onClose: () -> Unit) {
    val p = vm.player
    val current = p.trackId?.let(vm::track)
    var dragging by remember { mutableStateOf<Float?>(null) }
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Deep, Ink)))
            .clickable(interactionSource = null, indication = null) {}
            .systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SlantButton("▼ Tutup", selected = false, onClick = onClose)
            SlantButton("? Bantuan", selected = false) { open(Sheet.Help) }
        }
        Visualizer(
            vm,
            Modifier.fillMaxWidth().aspectRatio(1f).widthIn(max = 380.dp).pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -120) vm.next() else if (total > 120) vm.previous() },
                ) { _, amount -> total += amount }
            },
        )
        AnimatedContent(
            p.title to p.artist,
            transitionSpec = { (slideInVertically { it / 3 } + fadeIn(tween(200))) togetherWith (slideOutVertically { -it / 3 } + fadeOut(tween(120))) },
            label = "title",
        ) { (title, artist) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
                Text(artist, color = Muted)
            }
        }
        Slider(
            dragging ?: if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f,
            { dragging = it; vm.touch() },
            onValueChangeFinished = { dragging?.let(vm::seek); dragging = null },
            enabled = p.durationMs > 0,
            colors = SliderDefaults.colors(thumbColor = Foam, activeTrackColor = Cyan, inactiveTrackColor = Blue),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time(p.positionMs)); Text(time(p.durationMs))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconTap("⤮", if (p.shuffle) "Acak aktif" else "Acak mati", if (p.shuffle) Cyan else Muted) { vm.toggleShuffle() }
            IconTap("«", "Sebelumnya") { vm.previous() }
            SlantButton(if (p.playing) "❚❚" else "▶", label = if (p.playing) "Jeda" else "Putar") { vm.toggle() }
            IconTap("»", "Berikutnya") { vm.next() }
            IconTap(if (p.repeat == Player.REPEAT_MODE_ONE) "↻¹" else "↻", "Mode ulang",
                if (p.repeat == Player.REPEAT_MODE_OFF) Muted else Cyan) {
                // urutan: mati, antrean, satu lagu
                val (next, text) = when (p.repeat) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL to "Ulang antrean"
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE to "Ulang satu lagu"
                    else -> Player.REPEAT_MODE_OFF to "Ulang mati"
                }
                vm.setRepeat(next)
                vm.message = text
            }
        }
        if (p.error) SlantButton("↻ Coba lagi") { vm.retry() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SlantButton("☾ ${timerLabel()}", selected = false) { open(Sheet.Timer) }
            SlantButton("Suara", selected = false) { open(Sheet.Sound) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SlantButton("Antrean", selected = false) { open(Sheet.Queue) }
            if (current != null) SlantButton("⋮ Menu lagu", selected = false) { open(Sheet.TrackMenu(current)) }
        }
    }
}
