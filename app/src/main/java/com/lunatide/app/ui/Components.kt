package com.lunatide.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.lunatide.app.data.Track

val LocalCalm = compositionLocalOf { false }

fun time(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/** Gerak naik-turun saat diam. Mati di mode kalem. Dibaca di tahap layer, tidak recompose. */
@Composable
fun Modifier.bob(delayMs: Int = 0, distance: Float = 4f): Modifier {
    if (LocalCalm.current) return this
    val clock = LocalClock.current
    val phase = delayMs / 1000f
    return graphicsLayer { translationY = kotlin.math.sin((clock.value + phase) * 1.4f) * distance * density }
}

@Composable
fun SlantButton(
    text: String, modifier: Modifier = Modifier, selected: Boolean = true,
    enabled: Boolean = true, label: String = text, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) 0.9f else 1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "press",
    )
    Box(
        modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }.heightIn(min = 48.dp).clip(Slant())
            .background(if (selected) Foam else Blue)
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) Ink else Foam, style = MaterialTheme.typography.titleMedium) }
}

/** Semua pilihan tampil sebagai tombol, tanpa dropdown bawaan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(items: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (value, label) -> SlantButton(label, selected = value == current) { onPick(value) } }
    }
}

@Composable
fun Heading(text: String) = Text(
    text.uppercase(), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium,
)

@Composable
fun PageTitle(text: String) = Text(
    text.uppercase(), Modifier.enter(0).graphicsLayer { rotationZ = -3f }.padding(vertical = 12.dp),
    style = MaterialTheme.typography.displayLarge,
)

/** Sampul abstrak unik per lagu. */
@Composable
fun CoverArt(track: Track, modifier: Modifier) {
    if (track.artwork != null) {
        AsyncImage(track.artwork, null, modifier.clip(Slant(6f)).background(Deep), contentScale = ContentScale.Crop)
        return
    }
    val seed = track.seed
    Canvas(modifier.clip(Slant(6f))) {
        val top = Color.hsv(190f + (seed * 9 % 55), 0.85f, 0.95f)
        drawRect(Brush.linearGradient(listOf(top, Deep)))
        drawCircle(Foam, size.width * 0.3f, Offset(size.width * (0.35f + seed % 4 * 0.1f), size.height * 0.4f))
        rotate((seed * 11 % 30 - 15).toFloat()) {
            drawRect(Ink.copy(alpha = 0.82f), Offset(-size.width, size.height * 0.62f), Size(size.width * 3, size.height))
        }
    }
}

@Composable
fun TrackRow(
    track: Track, active: Boolean, modifier: Modifier = Modifier,
    onClick: () -> Unit, trailing: @Composable RowScope.() -> Unit,
) {
    val tint by animateColorAsState(if (active) Blue else Deep.copy(alpha = 0.8f), tween(260), label = "rowTint")
    Row(
        modifier.fillMaxWidth().springPress(onClick = onClick).clip(Slant()).background(tint)
            .padding(start = 18.dp, top = 6.dp, bottom = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(track, Modifier.size(46.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(
                if (track.uri == null) "${track.artist} · ${track.mood.label} · ${time(track.durationMs)}"
                else "${track.artist} · ${time(track.durationMs)}" + (track.sourceLabel?.let { " · $it" } ?: ""),
                color = if (active) Foam else Muted, maxLines = 1, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (active) EqBars(Modifier.padding(end = 4.dp))
        trailing()
    }
}

@Composable
fun IconTap(symbol: String, label: String, tint: Color = Foam, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = tint, style = MaterialTheme.typography.headlineMedium) }
}
