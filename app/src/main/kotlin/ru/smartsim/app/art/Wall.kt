package ru.smartsim.app.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import ru.smartsim.app.ui.mix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Обои оболочек: восемь своих рисунков, каждый окрашивается в цвет оболочки. */
object Wall {
    val names = listOf("Лепестки", "Волны", "Дюны", "Кольца", "Сияние", "Мозаика", "Планета", "Ткань")
    private fun hue(c: Color, d: Float): Color { val h = FloatArray(3); android.graphics.Color.colorToHSV(android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), h); h[0] = (h[0] + d + 360) % 360; h[1] = (h[1] * .9f + .12f).coerceIn(.18f, .9f); return Color(android.graphics.Color.HSVToColor(h)) }

    /** Лёгкая тень сверху: часы читаются и на светлых обоях. */
    private fun DrawScope.dusk(r: Rect, a: Float) = drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1020).copy(alpha = a), Color(0xFF0B1020).copy(alpha = a * .8f), Color.Transparent), r.top, r.top + r.height * .5f), r.topLeft, r.size)

    fun draw(g: DrawScope, r: Rect, k: Int, c: Color) = with(g) {
        val a = hue(c, 0f); val b = hue(c, 42f); val d = hue(c, -38f); val w = r.width; val h = r.height; val deep = mix(a, Color(0xFF07090F), .72f)
        fun p(x: Float, y: Float) = Offset(r.left + w * x, r.top + h * y)
        fun grad(x: Color, y: Color) = drawRect(Brush.verticalGradient(listOf(x, y), r.top, r.bottom), r.topLeft, r.size)
        when (Math.floorMod(k, 8)) {
            0 -> { grad(deep, mix(a, Color.Black, .35f)); for (i in 0 until 9) rotate(i * 40f + 12, p(.5f, .62f)) { val o = p(.5f, .62f); val q = Path().apply { moveTo(o.x, o.y); cubicTo(o.x - w * .36f, o.y - h * .16f, o.x - w * .20f, o.y - h * .42f, o.x, o.y - h * .44f); cubicTo(o.x + w * .20f, o.y - h * .42f, o.x + w * .36f, o.y - h * .16f, o.x, o.y); close() }; drawPath(q, Brush.linearGradient(listOf(mix(if (i % 2 == 0) a else b, Color.White, .25f).copy(alpha = .62f), d.copy(alpha = .30f)), o, Offset(o.x, o.y - h * .44f))) } }
            1 -> { grad(mix(d, Color.White, .35f), mix(a, Color.White, .1f)); for (i in 0..5) { val y0 = .34f + i * .125f; val q = Path().apply { moveTo(r.left, r.bottom); lineTo(r.left, r.top + h * y0); var x = 0f; while (x <= 1.001f) { lineTo(r.left + w * x, r.top + h * (y0 + .055f * sin(x * 5f + i * 1.25f) + .02f * sin(x * 11f + i))); x += .04f }; lineTo(r.right, r.bottom); close() }; drawPath(q, Brush.verticalGradient(listOf(mix(a, if (i % 2 == 0) b else Color.Black, .12f + i * .13f), mix(a, Color.Black, .18f + i * .12f)), r.top + h * (y0 - .06f), r.bottom)) } }
            2 -> { grad(mix(b, Color(0xFFFFE1C4), .55f), mix(a, Color(0xFFFFB88C), .35f)); drawCircle(Color.White.copy(alpha = .75f), w * .13f, p(.68f, .30f)); for (i in 0..3) { val y = .50f + i * .13f; val q = Path().apply { moveTo(r.left, r.top + h * (y + .07f)); cubicTo(r.left + w * .28f, r.top + h * (y - .10f + .05f * i), r.left + w * .55f, r.top + h * (y + .14f), r.right, r.top + h * (y - .04f + .03f * i)); lineTo(r.right, r.bottom); lineTo(r.left, r.bottom); close() }; drawPath(q, Brush.linearGradient(listOf(mix(a, Color.White, .22f - .06f * i), mix(d, Color.Black, .22f + .15f * i)), p(0f, y), p(1f, 1f))) } }
            3 -> { grad(Color(0xFFF1F3F6), mix(a, Color.White, .72f)); for (i in 7 downTo 0) drawCircle(Brush.linearGradient(listOf(mix(if (i % 2 == 0) a else b, Color.White, .06f * i), mix(d, Color.White, .10f * i)), p(.1f, .2f), p(.9f, .9f)), w * (.10f + .115f * i), p(.5f, .60f), alpha = .82f); dusk(r, .30f) }
            4 -> { drawRect(deep, r.topLeft, r.size); for ((i, q) in listOf(Triple(.2f, .25f, a), Triple(.85f, .42f, b), Triple(.35f, .72f, d), Triple(.8f, .95f, a)).withIndex()) drawRect(Brush.radialGradient(listOf(mix(q.third, Color.White, .22f).copy(alpha = .85f), Color.Transparent), p(q.first, q.second), w * (.75f + .1f * i)), r.topLeft, r.size) }
            5 -> { drawRect(mix(a, Color.White, .8f), r.topLeft, r.size); val n = 5; val s = w / n; var y = 0; while (y * s < h + s) { for (x in 0 until n) { val o = Offset(r.left + x * s, r.top + y * s); val col = listOf(mix(a, Color.White, .12f), mix(a, Color.Black, .30f), mix(d, Color.White, .45f), mix(a, Color(0xFF10151C), .62f), mix(a, Color.White, .55f))[(x * 3 + y * 7) % 5]; when ((x * 5 + y * 3) % 4) { 0 -> drawArc(col, 0f, 90f, true, o - Offset(s, s), Size(s * 2, s * 2)); 1 -> drawCircle(col, s / 2, o + Offset(s / 2, s / 2)); 2 -> drawRect(col, o, Size(s, s)); else -> drawArc(col, 180f, 90f, true, o, Size(s * 2, s * 2)) } }; y++ }; dusk(r, .42f) }
            6 -> { grad(Color(0xFF070912), mix(d, Color.Black, .74f)); for (i in 0..60) drawCircle(Color.White.copy(alpha = .15f + .5f * ((i * 37) % 10) / 10f), w * .0022f * (1 + i % 3), p(((i * 73) % 100) / 100f, ((i * 41) % 100) / 100f)); val o = p(.5f, .98f); drawCircle(Brush.radialGradient(listOf(a.copy(alpha = .55f), Color.Transparent), o, w * .95f), w * .95f, o); drawCircle(Brush.linearGradient(listOf(mix(b, Color.White, .35f), a, deep), p(.2f, .60f), p(.8f, 1f)), w * .72f, o) }
            else -> { grad(mix(a, Color.Black, .12f), mix(d, Color.Black, .42f)); for (i in 0..13) { val q = Path(); var t = 0f; while (t <= 1.001f) { val x = r.left + w * (i / 13f * 1.4f - .2f + .10f * sin(t * PI.toFloat() * 2 + i * .32f)); val y = r.top + h * t; if (t == 0f) q.moveTo(x, y) else q.lineTo(x, y); t += .04f }; drawPath(q, mix(if (i % 3 == 0) b else a, Color.White, .3f).copy(alpha = .16f + .10f * cos(i * 1.1f)), style = Stroke(w * .06f)) } }
        }
    }
}
