@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package ru.smartsim.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ru.smartsim.app.R
import ru.smartsim.app.core

@Immutable
class Pal(
    val dark: Boolean, val bg: Color, val sheet: Color, val raise: Color, val ink: Color, val dim: Color, val faint: Color, val line: Color,
    val accent: Color, val onAccent: Color, val good: Color, val warn: Color, val bad: Color, val stage: Color, val series: List<Color>,
)

private val lightSeries = listOf(0xFF2F6FE4, 0xFFE8743B, 0xFF19A37B, 0xFF9B5DE5, 0xFFD9A514, 0xFF13A8C2, 0xFFE0527A, 0xFF6B7A80).map { Color(it) }
private val darkSeries = listOf(0xFF6FA3FF, 0xFFFF9A66, 0xFF4CD3A5, 0xFFBE92FF, 0xFFF2C94C, 0xFF4FD0E6, 0xFFFF86A6, 0xFF9AAAB0).map { Color(it) }

fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return if (x > y) x / y else y / x }
fun mix(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, a.alpha + (b.alpha - a.alpha) * k)

/** Фирменный цвет подгоняется, пока не станет хорошо виден на фоне темы. */
fun fit(c: Color, bg: Color, need: Float = 4.6f): Color {
    val to = if (bg.luminance() > 0.4f) Color(0xFF0A1416) else Color.White
    var x = c; var k = 0f
    while (contrast(x, bg) < need && k < 0.95f) { k += 0.06f; x = mix(c, to, k) }
    return x
}

fun pal(dark: Boolean, brand: Color): Pal {
    val bg = if (dark) Color(0xFF0B1012) else Color(0xFFEFF2F2)
    val a = fit(brand, bg)
    return Pal(
        dark, bg, if (dark) Color(0xFF141B1E) else Color.White, if (dark) Color(0xFF1E272B) else Color(0xFFE3E8E8),
        if (dark) Color(0xFFEEF3F4) else Color(0xFF0F191C), if (dark) Color(0xFFA3B2B8) else Color(0xFF526066), if (dark) Color(0xFF74848A) else Color(0xFF616F75), if (dark) Color(0x1FFFFFFF) else Color(0x17101C20),
        a, if (contrast(a, Color.White) >= 3.0f) Color.White else Color(0xFF0A1416),
        if (dark) Color(0xFF4CD3A0) else Color(0xFF0F7A53), if (dark) Color(0xFFF3B95A) else Color(0xFF965D00), if (dark) Color(0xFFFF8370) else Color(0xFFC93A28),
        if (dark) mix(bg, a, 0.20f) else mix(bg, a, 0.17f), if (dark) darkSeries else lightSeries,
    )
}

val LocalPal = compositionLocalOf { pal(false, Color(0xFF2B5BD7)) }
val LocalCalm = staticCompositionLocalOf { false }
val pal: Pal @Composable get() = LocalPal.current

private fun onest(w: Int) = Font(R.font.onest, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Onest = FontFamily(onest(400), onest(500), onest(600), onest(700), onest(800))
private fun wide(w: Int) = Font(R.font.unbounded, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
/** Широкий шрифт только для имён брендов и крупных заголовков. */
val Wide = FontFamily(wide(500), wide(700))

object Ty {
    private const val NUM = "tnum"
    val giant = TextStyle(fontFamily = Onest, fontWeight = FontWeight(700), fontSize = 46.sp, lineHeight = 48.sp, letterSpacing = (-0.035).em, fontFeatureSettings = NUM)
    val big = TextStyle(fontFamily = Onest, fontWeight = FontWeight(700), fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.025).em, fontFeatureSettings = NUM)
    val title = TextStyle(fontFamily = Onest, fontWeight = FontWeight(700), fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-0.015).em, fontFeatureSettings = NUM)
    val head = TextStyle(fontFamily = Onest, fontWeight = FontWeight(600), fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.005).em, fontFeatureSettings = NUM)
    val body = TextStyle(fontFamily = Onest, fontWeight = FontWeight(400), fontSize = 15.sp, lineHeight = 21.sp, fontFeatureSettings = NUM)
    val small = TextStyle(fontFamily = Onest, fontWeight = FontWeight(400), fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = NUM)
    val tiny = TextStyle(fontFamily = Onest, fontWeight = FontWeight(500), fontSize = 11.5.sp, lineHeight = 15.sp, fontFeatureSettings = NUM)
    val brand = TextStyle(fontFamily = Wide, fontWeight = FontWeight(700), fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.01).em)
}

@Composable
fun Look(brand: Color, content: @Composable () -> Unit) {
    val dark = when (core.prefs.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val calm = core.prefs.calm
    val b by animateColorAsState(brand, tween(if (calm) 0 else 600), label = "brand")
    val p = remember(dark, b) { pal(dark, b) }
    CompositionLocalProvider(LocalPal provides p, LocalCalm provides calm, LocalTextSelectionColors provides TextSelectionColors(p.accent, p.accent.copy(alpha = 0.3f)), content = content)
}
