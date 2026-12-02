package com.lunatide.app.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * Semua animasi berbagi SATU jam (satu loop frame), dibaca hanya di tahap gambar atau graphicsLayer.
 * Jadi animasi tidak memicu recomposition dan tetap ringan di HP low-end.
 */
private val StillClock = mutableFloatStateOf(0f)
val LocalClock = staticCompositionLocalOf<State<Float>> { StillClock }

/** True di HP RAM kecil, Android lama, atau saat penghemat baterai: gerak dikurangi dan jam jadi 20 fps. */
val LocalLite = staticCompositionLocalOf { false }

fun isLiteDevice(context: Context): Boolean {
    val am = context.getSystemService(ActivityManager::class.java)
    val pm = context.getSystemService(PowerManager::class.java)
    return am?.isLowRamDevice == true || (am?.memoryClass ?: 256) <= 128 ||
        Build.VERSION.SDK_INT < 28 || pm?.isPowerSaveMode == true
}

@Composable
fun ProvideMotion(calm: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lite = remember { isLiteDevice(context) }
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm, lite) {
        if (calm) return@LaunchedEffect
        val step = if (lite) 1f / 20f else 0f
        var last = withFrameNanos { it }
        var acc = 0f
        while (true) withFrameNanos { now ->
            acc += (now - last) / 1_000_000_000f
            last = now
            if (acc >= step) { clock.floatValue += acc; acc = 0f }
        }
    }
    CompositionLocalProvider(LocalLite provides lite, LocalClock provides clock, LocalCalm provides calm, content = content)
}

@Composable
fun animationSeconds(): State<Float> = LocalClock.current

/** Masuk bertahap sekali per item (6 teratas saja). Dimatikan di mode kalem dan HP low-end. */
@Composable
fun Modifier.enter(index: Int = 0): Modifier {
    if (LocalCalm.current || LocalLite.current || index > 7) return this
    val v = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * 45L)
        v.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = v.value
        translationY = (1f - v.value) * 28.dp.toPx()
    }
}

/** Ketuk dengan pantulan pegas. Nilai skala dibaca di tahap layer, jadi tidak recompose tiap frame. */
@Composable
fun Modifier.springPress(enabled: Boolean = true, role: Role? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) 0.93f else 1f,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "press",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clickable(source, null, enabled = enabled, role = role, onClick = onClick)
}

/** Tiga batang equalizer kecil untuk lagu yang aktif. */
@Composable
fun EqBars(modifier: Modifier = Modifier, color: Color = Cyan) {
    val clock = LocalClock.current
    Canvas(modifier.size(22.dp, 18.dp)) {
        val t = clock.value
        val w = size.width / 5f
        for (i in 0..2) {
            val h = size.height * (0.3f + 0.7f * abs(sin(t * (3.1f + i * 1.3f) + i)))
            drawRect(color, Offset(i * 2f * w, size.height - h), Size(w, h))
        }
    }
}
