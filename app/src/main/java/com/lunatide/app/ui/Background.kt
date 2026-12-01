package com.lunatide.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.sin
import kotlin.random.Random

/** Waktu animasi dalam detik. Berhenti di mode kalem. */
@Composable
fun animationSeconds(): State<Float> {
    val calm = LocalCalm.current
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        if (calm) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            seconds.floatValue += (now - last) / 1_000_000_000f
            last = now
        }
    }
    return seconds
}

/** Bulan, cincin, sinar miring, ombak, dan gelembung. */
@Composable
fun TideBackground(level: () -> Float) {
    val clock = animationSeconds()
    val bubbles = remember { List(36) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } }
    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val energy = level()
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Blue, Deep, Ink)))

        for (i in 0..1) {
            val x = w * (0.1f + i * 0.55f) + sin(t * 0.3f + i * 3) * w * 0.15f
            drawPath(Path().apply {
                moveTo(x + w * 0.25f, 0f); lineTo(x + w * 0.4f, 0f)
                lineTo(x + w * 0.1f, h); lineTo(x - w * 0.05f, h); close()
            }, Cyan.copy(alpha = 0.07f))
        }

        val moon = Offset(w * 0.8f, h * 0.15f)
        val radius = w * 0.14f * (1 + energy * 0.15f)
        drawCircle(Brush.radialGradient(listOf(Cyan.copy(alpha = 0.45f), Cyan.copy(alpha = 0f)), moon, radius * 2.4f), radius * 2.4f, moon)
        drawCircle(Foam.copy(alpha = 0.9f), radius, moon)
        for (k in 1..3) {
            val r = radius + k * w * 0.05f
            drawArc(
                Cyan.copy(alpha = 0.35f), t * 25 * (if (k % 2 == 0) -1 else 1), 230f, false,
                Offset(moon.x - r, moon.y - r), Size(r * 2, r * 2), style = Stroke(3f),
            )
        }

        for (k in 0..3) {
            val wave = Path().apply {
                moveTo(0f, h)
                var x = 0f
                while (x <= w + 30) {
                    lineTo(x, h * (0.68f + k * 0.08f) + sin(x * 0.008f + t * (1 + k * 0.4f) + k) * (18f + energy * 50f))
                    x += 30f
                }
                lineTo(w, h); close()
            }
            drawPath(wave, Cyan.copy(alpha = 0.04f + k * 0.015f))
        }

        bubbles.forEach { (bx, by, br) ->
            val y = ((by - t * (0.015f + br * 0.03f)) % 1f + 1f) % 1f
            drawCircle(Foam.copy(alpha = 0.35f), 3f + br * 11f, Offset(bx * w + sin(t + br * 20) * 14f, y * h), style = Stroke(2f))
        }
    }
}
