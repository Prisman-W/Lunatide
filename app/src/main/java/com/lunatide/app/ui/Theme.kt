package com.lunatide.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF020A2E)
val Deep = Color(0xFF06227A)
val Blue = Color(0xFF0B54E8)
val Cyan = Color(0xFF35E6FF)
val Foam = Color(0xFFEAFAFF)
val Hot = Color(0xFFFF3D6E)
val Muted = Color(0xFF9CC2F0)

/** Jajaran genjang: bentuk khas seluruh aplikasi. */
class Slant(private val cut: Float = 12f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = cut * density.density
        return Outline.Generic(Path().apply {
            moveTo(c, 0f); lineTo(size.width, 0f)
            lineTo(size.width - c, size.height); lineTo(0f, size.height); close()
        })
    }
}

private fun slanted(size: Int) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
    fontStyle = FontStyle.Italic, fontSize = size.sp,
)

@Composable
fun LunatideTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Cyan, onPrimary = Ink, secondary = Blue, background = Ink,
        onBackground = Foam, surface = Deep, onSurface = Foam, surfaceVariant = Deep,
        onSurfaceVariant = Muted, error = Hot,
    ),
    typography = Typography(
        displayLarge = slanted(44).copy(lineHeight = 46.sp),
        headlineMedium = slanted(24),
        titleMedium = slanted(17),
    ),
    content = content,
)
