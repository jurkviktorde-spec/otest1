package ru.smartsim.app.art

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import ru.smartsim.app.R
import ru.smartsim.app.core
import ru.smartsim.app.ui.mix
import ru.smartsim.sim.Cutout
import ru.smartsim.sim.Form
import ru.smartsim.sim.PhoneSpec
import ru.smartsim.sim.Texture
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

fun rgb(v: Long) = Color(0xFF000000 or (v and 0xFFFFFF))

/** Телефон рисуется по его настоящим миллиметрам: пропорции, скругления, камеры и цвет берутся из характеристик. */
object PhoneArt {
    private val face: Typeface? by lazy { runCatching { ResourcesCompat.getFont(core.app, R.font.unbounded) }.getOrNull() }
    private fun rr(r: Rect, c: Float) = Path().apply { addRoundRect(RoundRect(r, CornerRadius(c))) }
    private fun Color.up(k: Float) = mix(this, Color.White, k)
    private fun Color.down(k: Float) = mix(this, Color.Black, k)
    private fun DrawScope.rrect(c: Brush, r: Rect, rad: Float) = drawRoundRect(c, r.topLeft, r.size, CornerRadius(rad))
    private fun DrawScope.rrect(c: Color, r: Rect, rad: Float) = drawRoundRect(c, r.topLeft, r.size, CornerRadius(rad))
    private fun DrawScope.edge(c: Brush, r: Rect, rad: Float, w: Float) = drawRoundRect(c, r.topLeft, r.size, CornerRadius(rad), style = Stroke(w))

    /** Прямоугольник телефона внутри области с правильными пропорциями. */
    fun fitRect(s: PhoneSpec, area: Size, pad: Float = 0f): Rect {
        val k = min((area.width - pad * 2) / s.w, (area.height - pad * 2) / s.h); val w = s.w * k; val h = s.h * k
        return Rect(Offset((area.width - w) / 2, (area.height - h) / 2), Size(w, h))
    }

    fun DrawScope.shadow(r: Rect, k: Float) {
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(66, 0, 0, 0); maskFilter = android.graphics.BlurMaskFilter((3.6f * k).coerceAtLeast(.5f), android.graphics.BlurMaskFilter.Blur.NORMAL) }
        drawContext.canvas.nativeCanvas.drawRoundRect(r.left + .4f * k, r.top + 3f * k, r.right - .4f * k, r.bottom + 2.6f * k, 11f * k, 11f * k, p)
    }

    private fun frameColor(s: PhoneSpec, body: Color) = when (s.frame) { "st" -> mix(body, Color(0xFFD9DCDF), 0.75f); "ti" -> mix(body, Color(0xFF9D978F), 0.72f); "pl" -> body.down(0.12f); else -> mix(body, Color(0xFFB9BEC3), 0.35f) }

    private fun DrawScope.frame(s: PhoneSpec, r: Rect, c: Color, k: Float, rad: Float) {
        // кнопки выступают из рамки
        val bx = if (s.leftButtons) r.left - 0.55f * k else r.right - 0.45f * k
        rrect(c.down(0.28f), Rect(bx, r.top + r.height * .20f, bx + 1f * k, r.top + r.height * .20f + 17 * k), 0.5f * k)
        rrect(c.down(0.28f), Rect(bx, r.top + r.height * .345f, bx + 1f * k, r.top + r.height * .345f + 10 * k), 0.5f * k)
        rrect(Brush.horizontalGradient(listOf(c.down(.32f), c.up(.45f), c.down(.05f), c.up(.10f), c.down(.05f), c.up(.38f), c.down(.38f)), r.left, r.right), r, rad)
        if (s.form == Form.RUGGED) {
            val g = Color(0xFF17191A)
            for ((x, y) in listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom)) { val p = Path().apply { addRoundRect(RoundRect(Rect(Offset(x - 13 * k, y - 17 * k), Size(26 * k, 34 * k)), CornerRadius(7 * k))) }; clipPath(rr(Rect(r.left - 1.2f * k, r.top - 1.2f * k, r.right + 1.2f * k, r.bottom + 1.2f * k), rad + 1.2f * k)) { drawPath(p, g); drawPath(p, Color.White.copy(alpha = .10f), style = Stroke(.5f * k)) } }
        }
        // просветы антенн
        for (y in listOf(r.top + 13 * k, r.bottom - 13 * k)) { drawRect(c.down(.45f).copy(alpha = .5f), Offset(r.left, y), Size(1.1f * k, 1.1f * k)); drawRect(c.down(.45f).copy(alpha = .5f), Offset(r.right - 1.1f * k, y), Size(1.1f * k, 1.1f * k)) }
    }

    private fun DrawScope.surface(s: PhoneSpec, r: Rect, body: Color, k: Float, rad: Float) {
        val path = rr(r, rad); val light = body.luminance() > 0.45f
        clipPath(path) {
            drawRect(Brush.linearGradient(listOf(body.up(if (light) .30f else .17f), body, body.down(if (light) .09f else .22f)), r.topLeft, Offset(r.right, r.bottom)), r.topLeft, r.size)
            when (s.texture) {
                Texture.LEATHER -> { val d = body.down(.22f).copy(alpha = .32f); val u = body.up(.3f).copy(alpha = .20f); val st = 1.7f * k; var y = r.top; var row = 0
                    if (k > 1.1f) while (y < r.bottom) { var x = r.left + (row % 2) * st / 2; while (x < r.right) { val j = ((row * 31 + (x * 7).toInt()) % 5) * .07f * k; drawCircle(d, .52f * k, Offset(x + j, y + j)); drawCircle(u, .3f * k, Offset(x + j - .25f * k, y + j - .25f * k)); x += st }; y += st * .82f; row++ } }
                Texture.LINES -> { var x = r.left - r.height; while (x < r.right) { drawLine(Color.White.copy(alpha = .07f), Offset(x, r.bottom), Offset(x + r.height, r.top), .35f * k); x += 2.4f * k } }
                Texture.MARBLE -> for (i in 0..6) { val p = Path(); var x = r.left - 5 * k; var y = r.top + r.height * (.05f + .15f * i); p.moveTo(x, y); for (j in 0..5) { val nx = x + r.width / 4.6f; val ny = y + sin(i * 2.1f + j * 1.7f) * 9 * k + 4 * k; p.quadraticTo(x + 6 * k, y + cos(i + j * 2.3f) * 8 * k, nx, ny); x = nx; y = ny }; drawPath(p, (if (light) Color(0xFF5B6166) else Color.White).copy(alpha = .10f + .04f * (i % 3)), style = Stroke((.3f + .35f * (i % 3)) * k, cap = StrokeCap.Round)) }
                Texture.CLEAR -> { val c = body.down(.30f).copy(alpha = .5f)
                    drawRoundRect(c, Offset(r.left + r.width * .13f, r.top + r.height * .40f), Size(r.width * .74f, r.height * .40f), CornerRadius(4 * k), style = Stroke(.6f * k)); drawCircle(c, r.width * .21f, Offset(r.center.x, r.top + r.height * .56f), style = Stroke(.9f * k)); drawCircle(c, r.width * .165f, Offset(r.center.x, r.top + r.height * .56f), style = Stroke(.45f * k))
                    for (i in 0..5) drawLine(c, Offset(r.left + r.width * (.18f + .12f * i), r.top + r.height * .84f), Offset(r.left + r.width * (.18f + .12f * i), r.top + r.height * .93f), .6f * k); for (i in 0..3) drawCircle(c, .9f * k, Offset(r.left + (if (i % 2 == 0) 5f else s.w - 7f) * k, r.top + r.height * (if (i < 2) .37f else .95f))) }
                else -> Unit
            }
            // блик: у глянца резкая полоса, у матового стекла мягкое пятно
            val gloss = s.texture == Texture.GLOSS || s.texture == Texture.MARBLE || s.back == "bce"
            if (gloss) { val p = Path().apply { moveTo(r.left + r.width * .52f, r.top); lineTo(r.right, r.top); lineTo(r.right, r.top + r.height * .10f); lineTo(r.left, r.top + r.height * .72f); lineTo(r.left, r.top + r.height * .42f); close() }; drawPath(p, Brush.linearGradient(listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .05f)), Offset(r.right, r.top), Offset(r.left, r.top + r.height * .6f))) }
            else if (s.back != "ble") drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = if (light) .34f else .17f), Color.Transparent), Offset(r.left + r.width * .70f, r.top + r.height * .20f), r.width * 1.05f), r.topLeft, r.size)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (light) .06f else .17f)), r.top + r.height * .55f, r.bottom), r.topLeft, r.size)
        }
        edge(Brush.linearGradient(listOf(Color.White.copy(alpha = .55f), Color.White.copy(alpha = .04f), Color.Black.copy(alpha = .20f)), r.topLeft, Offset(r.right, r.bottom)), r, rad, .45f * k)
    }

    private fun DrawScope.lens(x: Float, y: Float, d: Float, k: Float, ring: Color, tele: Boolean = false) {
        val o = Offset(x, y); val r = d / 2
        drawCircle(Color.Black.copy(alpha = .20f), r + .55f * k, o + Offset(.2f * k, .8f * k))
        drawCircle(Brush.linearGradient(listOf(ring.up(.55f), ring.down(.15f), ring.up(.25f), ring.down(.35f)), o - Offset(r, r), o + Offset(r, r)), r, o)
        drawCircle(Color(0xFF07090B), r * .87f, o)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1E2A3C), Color(0xFF0A0D13)), o, r * .8f), r * .72f, o)
        drawCircle(Color(0xFF39424F).copy(alpha = .75f), r * .72f, o, style = Stroke(max(.28f * k, .4f)))
        if (tele) drawRoundRect(Color(0xFF12202F), o - Offset(r * .34f, r * .34f), Size(r * .68f, r * .68f), CornerRadius(r * .12f)) else drawCircle(Color(0xFF05070A), r * .40f, o)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF5C7BFF).copy(alpha = .75f), Color(0xFF8A4DFF).copy(alpha = .22f), Color.Transparent), o - Offset(r * .18f, r * .20f), r * .52f), r * .52f, o - Offset(r * .18f, r * .20f))
        drawCircle(Color(0xFF3FD0B4).copy(alpha = .30f), r * .13f, o + Offset(r * .26f, r * .28f))
        drawCircle(Color.White.copy(alpha = .85f), r * .085f, o - Offset(r * .28f, r * .32f))
    }
    private fun DrawScope.flash(x: Float, y: Float, k: Float, d: Float = 4.2f) { drawCircle(Color(0xFFCFCBC0), d / 2 * k, Offset(x, y)); drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFBEA), Color(0xFFEBD9A0)), Offset(x, y), d / 2 * k), d * .40f * k, Offset(x, y)) }
    private fun DrawScope.island(r: Rect, rad: Float, c: Color, k: Float) {
        rrect(Color.Black.copy(alpha = .16f), Rect(r.left - .3f * k, r.top + .5f * k, r.right + .5f * k, r.bottom + 1.1f * k), rad)
        rrect(Brush.linearGradient(listOf(c.up(.16f), c, c.down(.14f)), r.topLeft, r.bottomRight), r, rad)
        edge(Brush.linearGradient(listOf(Color.White.copy(alpha = .50f), Color.White.copy(alpha = .06f), Color.Black.copy(alpha = .25f)), r.topLeft, r.bottomRight), r, rad, .5f * k)
    }

    /** Блок камер по коду из данных. Ширина панели [r] нужна, чтобы планка Pixel тянулась от края до края. */
    private fun DrawScope.cameras(s: PhoneSpec, r: Rect, body: Color, ring: Color, k: Float) {
        val big = (11.2f + 4.6f * (1 - ((s.mainInv - .98f) / 3f).coerceIn(0f, 1f))) * k * if (r.width < 66 * k) .92f else 1f
        val sm = big * .86f; val gap = 2.1f * k; val x0 = r.left + 5.2f * k; val y0 = r.top + 5.2f * k
        val n = s.cam.filter { it.isDigit() }.take(1).toIntOrNull() ?: s.lenses
        val tele = s.teleX >= 3f; val glass = Color(0xFF0D0F11); val tint = if (body.luminance() > .5f) body.down(.07f) else body.up(.09f)
        fun col(cx: Float, cy: Float, cnt: Int, d: Float = big) { for (i in 0 until cnt) lens(cx, cy + i * (d + gap), if (i == 0 && cnt > 1 && s.uwMp > 0) d * .97f else d, k, ring, tele && i == cnt - 1 && cnt > 2) }
        when (s.cam) {
            "v1" -> { lens(x0 + big / 2, y0 + big / 2, big, k, ring); flash(x0 + big + 5 * k, y0 + big / 2, k) }
            "v2", "v3" -> { col(x0 + big / 2, y0 + big / 2, n); flash(x0 + big + 5.4f * k, y0 + big / 2, k) }
            "v4" -> { col(x0 + big / 2, y0 + big / 2, 3); val x = x0 + big + gap + sm * .40f; flash(x, y0 + 3.2f * k, k); drawCircle(Color(0xFF111315), 2f * k, Offset(x, y0 + 10.5f * k)); lens(x + .4f * k, y0 + big * 1.5f + gap, sm * .72f, k, ring, true) }
            "v3p", "v3px" -> { val rc = Rect(x0 - 1.4f * k, y0 - 1.4f * k, x0 + sm * .86f + 1.4f * k, y0 + n * (sm * .86f + gap * .5f) + 6 * k); island(rc, 5f * k, glass, k); for (i in 0 until n) lens(rc.center.x, y0 + sm * .43f + i * (sm * .86f + gap * .5f), sm * .84f, k, ring); flash(rc.center.x, rc.bottom - 3.6f * k, k, 3f) }
            "vp2" -> { val rc = Rect(x0 - 1.6f * k, y0 - 1.6f * k, x0 + big + 1.6f * k, y0 + 2 * big + gap + 1.6f * k); island(rc, rc.width / 2, tint, k); col(rc.center.x, y0 + big / 2, 2); flash(rc.right + 4.6f * k, rc.center.y, k) }
            "sq2", "sq3", "sq4" -> {
                val w = big * 2 + gap * 3.1f; val own = s.chipInfo.maker == "Apple"; val rc = Rect(x0 - 2 * k, y0 - 2 * k, x0 - 2 * k + w, y0 - 2 * k + w); island(rc, w * .27f, if (own || s.texture == Texture.LEATHER) tint else glass, k)
                val a = rc.left + gap + big / 2; val b = rc.right - gap - big / 2; val t = rc.top + gap + big / 2; val d = rc.bottom - gap - big / 2
                when { n == 2 && own && s.chip >= "a15" -> { lens(a, t, big, k, ring); lens(b, d, big, k, ring); flash(b, t, k) }
                    n == 2 -> { lens(a, t, big, k, ring); lens(a, d, big, k, ring); flash(b, rc.center.y, k) }
                    n == 3 -> { lens(a, t, big, k, ring); lens(a, d, big, k, ring); lens(b, if (own) rc.center.y else t, big, k, ring, tele); if (own) { flash(b, rc.top + 4 * k, k, 3.6f); drawCircle(Color(0xFF0B0D0F), 1.9f * k, Offset(b, rc.bottom - 4 * k)) } else flash(b, d, k) }
                    else -> { lens(a, t, big, k, ring); lens(b, t, sm, k, ring); lens(a, d, sm, k, ring); lens(b, d, sm, k, ring, tele); flash(rc.center.x, rc.center.y, k, 2.6f) } }
            }
            "c1", "c2", "c3", "c4", "c2b", "c3L", "c4L" -> {
                val left = s.cam.endsWith("L"); val dd = min(big * 2 + gap * 5.4f, r.width * .66f); val c = Offset(if (left) r.left + dd / 2 + 4.6f * k else r.center.x, r.top + dd / 2 + 6 * k)
                drawCircle(Color.Black.copy(alpha = .20f), dd / 2 + .3f * k, c + Offset(.2f * k, 1.2f * k)); drawCircle(Brush.linearGradient(listOf(ring.up(.5f), ring.down(.2f), ring.up(.3f), ring.down(.3f)), c - Offset(dd / 2, dd / 2), c + Offset(dd / 2, dd / 2)), dd / 2, c)
                drawCircle(Brush.linearGradient(listOf(Color(0xFF24282C), Color(0xFF0B0D0F)), c - Offset(dd / 2, dd / 2), c + Offset(dd / 2, dd / 2)), dd / 2 - 1.3f * k, c)
                val q = dd * .205f; val m = min(sm * .92f, dd * .345f)
                when (n) { 1 -> { lens(c.x, c.y, dd * .56f, k, ring); flash(c.x + dd * .37f, c.y, k, 3f) }
                    2 -> { lens(c.x, c.y - q, m * 1.12f, k, ring); lens(c.x, c.y + q, m, k, ring); flash(c.x + dd * .30f, c.y, k, 3.2f) }
                    3 -> { lens(c.x - q, c.y - q * .75f, m * 1.05f, k, ring); lens(c.x + q, c.y - q * .75f, m, k, ring); lens(c.x, c.y + q * 1.02f, m, k, ring, tele); flash(c.x + dd * .31f, c.y + dd * .19f, k, 3f) }
                    else -> { lens(c.x - q, c.y - q, m, k, ring); lens(c.x + q, c.y - q, m, k, ring); lens(c.x - q, c.y + q, m, k, ring, tele); lens(c.x + q, c.y + q, m, k, ring); flash(c.x, c.y, k, 2.6f) } }
            }
            "pl1", "pl2", "pl3", "pl2v" -> {
                if (s.cam == "pl2v") { val rc = Rect(x0 - 2 * k, y0 - 2 * k, min(r.right - 4 * k, x0 + big * 2.7f), y0 + big * 2 + gap * 2); island(rc, 7 * k, tint, k); for (i in 0..1) { val y = rc.top + rc.height * (.28f + .44f * i); rrect(glass, Rect(rc.left + 2 * k, y - big * .47f, rc.right - 6.4f * k, y + big * .47f), big * .47f); lens(rc.left + 2 * k + big * .5f, y, big * .86f, k, ring); if (i == 0) lens(rc.left + 2 * k + big * 1.5f, y, big * .7f, k, ring, tele) }; flash(rc.right - 3.4f * k, rc.center.y, k, 3f) }
                else { val hh = if (s.cam == "pl1") big + 5 * k else big * 2 + gap * 2.7f; val rc = Rect(r.left + 1.6f * k, r.top + 1.6f * k, r.right - 1.6f * k, r.top + 1.6f * k + hh); island(rc, min(hh / 2, 12.5f * k), tint, k); val a = rc.left + gap + big / 2 + .8f * k
                    if (s.cam == "pl1") lens(a, rc.center.y, big, k, ring) else { lens(a, rc.top + gap + big / 2, big, k, ring); lens(a, rc.bottom - gap - big / 2, big, k, ring); if (n == 3) lens(a + big * .93f, rc.center.y, big, k, ring, tele) }
                    flash(rc.right - 7 * k, rc.top + hh * .27f, k, 4.6f); if (hh > 24 * k) { drawCircle(Color(0xFF0B0D0F), 2.1f * k, Offset(rc.right - 7 * k, rc.bottom - hh * .24f)) } }
            }
            "bar1", "bar2", "bar3" -> { val hh = big + 2.2f * k; val y = r.top + 15 * k; val rc = Rect(r.left - .8f * k, y, r.right + .8f * k, y + hh); island(rc, 1.2f * k, mix(body, Color(0xFF9FA4A8), .45f), k); val g = Rect(r.left + 9 * k, y + 1.1f * k, r.right - 17 * k, y + hh - 1.1f * k); rrect(glass, g, g.height / 2); for (i in 0 until n) lens(g.left + g.height / 2 + i * (g.width - g.height) / max(1, n - 1).toFloat().let { if (n == 2) 1.25f else it }, g.center.y, g.height * .88f, k, ring, tele && i == n - 1); flash(r.right - 9 * k, g.center.y, k) }
            "pill2", "pill3" -> { val hh = big + 3 * k; val w = r.width * .84f; val rc = Rect(r.center.x - w / 2, r.top + 10 * k, r.center.x + w / 2, r.top + 10 * k + hh); island(rc, hh / 2, mix(body, Color(0xFFB4B8BB), .4f), k); val g = Rect(rc.left + 1.4f * k, rc.top + 1.4f * k, rc.right - 11 * k, rc.bottom - 1.4f * k); rrect(glass, g, g.height / 2); for (i in 0 until n) lens(g.left + g.height / 2 + i * (g.width - g.height) / max(1, n - 1), g.center.y, g.height * .9f, k, ring, tele && i == n - 1); flash(rc.right - 6 * k, rc.center.y, k, 3.8f) }
            "h2", "h3" -> { for (i in 0 until n) lens(x0 + big / 2 + i * (big + gap), y0 + big / 2, big, k, ring); flash(x0 + n * (big + gap) + 2.4f * k, y0 + big / 2, k, 3.4f) }
            "tri3" -> { val w = big * 2 + gap * 5.4f; val l = r.left + 4 * k; val t = r.top + 4 * k; val p = Path().apply { val c = 6 * k; moveTo(l + w / 2 - c * .6f, t + c * .55f); quadraticTo(l + w / 2, t - c * .25f, l + w / 2 + c * .6f, t + c * .55f); lineTo(l + w - c * .3f, t + w * .80f); quadraticTo(l + w + c * .1f, t + w * .97f, l + w - c, t + w * .97f); lineTo(l + c, t + w * .97f); quadraticTo(l - c * .1f, t + w * .97f, l + c * .3f, t + w * .80f); close() }
                drawPath(p, Brush.linearGradient(listOf(Color(0xFF2A2E32), glass), Offset(l, t), Offset(l + w, t + w))); drawPath(p, ring.up(.3f).copy(alpha = .7f), style = Stroke(.7f * k)); lens(l + w / 2, t + w * .34f, sm * .86f, k, ring); lens(l + w * .30f, t + w * .72f, big * .92f, k, ring); lens(l + w * .72f, t + w * .72f, sm * .84f, k, ring, tele) }
            "gl2", "gl3" -> { val g = Color(0xFFF7FBFF); if (n == 2) { lens(x0 + big / 2, y0 + big / 2, big, k, ring); lens(x0 + big * 1.5f + gap, y0 + big / 2, big, k, ring) } else { lens(x0 + big / 2, y0 + big / 2, big, k, ring); lens(x0 + big / 2, y0 + big * 1.5f + gap, big, k, ring); lens(x0 + big * 1.6f + gap, y0 + big * .7f, big * .9f, k, ring, true) }; flash(x0 + big * 2.6f, y0 + big * .4f, k, 3.4f)
                val c = Offset(r.center.x, r.top + r.height * .55f); drawArc(g, 200f, 118f, false, c - Offset(18 * k, 18 * k), Size(36 * k, 36 * k), style = Stroke(1.2f * k, cap = StrokeCap.Round)); drawArc(g, 20f, 96f, false, c - Offset(18 * k, 18 * k), Size(36 * k, 36 * k), style = Stroke(1.2f * k, cap = StrokeCap.Round)); drawLine(g, Offset(r.right - 13 * k, r.top + 14 * k), Offset(r.right - 13 * k, r.top + 34 * k), 1.2f * k, StrokeCap.Round); drawLine(g, Offset(c.x, r.bottom - 22 * k), Offset(c.x, r.bottom - 12 * k), 1.2f * k, StrokeCap.Round) }
            else -> { col(x0 + big / 2, y0 + big / 2, n.coerceIn(1, 3)); flash(x0 + big + 5.4f * k, y0 + big / 2, k) }
        }
    }

    private fun DrawScope.word(name: String, r: Rect, body: Color, k: Float, label: Int) {
        if (label == 0 || name.isBlank() || k < .55f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 4.1f * k; textAlign = Paint.Align.CENTER; letterSpacing = .03f; color = (if (body.luminance() > .42f) body.down(.42f) else body.up(.50f)).copy(alpha = .85f).toArgb() }
        val w = p.measureText(name); if (w > r.width * .62f) p.textSize *= r.width * .62f / w
        val y = if (label == 2) r.center.y else r.bottom - r.height * .13f
        drawContext.canvas.nativeCanvas.drawText(name, r.center.x, y, p)
    }

    fun DrawScope.back(s: PhoneSpec, body: Color, name: String, r: Rect, shade: Boolean = true) {
        val k = r.width / s.w; val rad = s.corner * k * if (s.form == Form.RUGGED) .75f else 1f; val fc = frameColor(s, body); val ring = when (s.frame) { "ti" -> Color(0xFFA49D94); "st", "al" -> mix(body, Color(0xFFC9CDD1), .55f); else -> mix(body, Color(0xFF8D9398), .5f) }
        if (shade) shadow(r, k)
        frame(s, r, fc, k, rad)
        val inset = (if (s.form == Form.RUGGED) 3.2f else .95f) * k; val b = r.deflate(inset); val br = rad - inset * .8f
        when (s.form) {
            Form.FLIP -> {
                val m = r.center.y; val top = Rect(b.left, b.top, b.right, m - .7f * k); val bot = Rect(b.left, m + .7f * k, b.right, b.bottom)
                surface(s, top, Color(0xFF0D0F12), k, br * .8f)
                // внешний экран с часами
                val sc = top.deflate(1.4f * k); clipPath(rr(sc, br * .7f)) { Wall.draw(this, sc, 1, mix(body, Color(0xFF5D7BFF), .4f)) }
                cameras(s, top, Color(0xFF101214), ring, k)
                clock(sc, k, 9f, Offset(sc.right - 17 * k, sc.bottom - 12 * k))
                surface(s, bot, body, k, br * .8f); word(name, bot, body, k, s.label); hinge(r, m, true, fc, k)
            }
            Form.BOOK, Form.TRI -> {
                val n = if (s.form == Form.TRI) 3 else 2; val w = b.width / n
                for (i in 0 until n) { val q = Rect(b.left + i * w + (if (i > 0) .6f * k else 0f), b.top, b.left + (i + 1) * w - (if (i < n - 1) .6f * k else 0f), b.bottom)
                    if (i == n - 1) { surface(s, q, Color(0xFF0D0F12), k, br * .7f); val sc = q.deflate(1.3f * k); clipPath(rr(sc, br * .6f)) { Wall.draw(this, sc, 2, mix(body, Color(0xFF5D7BFF), .4f)) }; clock(sc, k, 13f, Offset(sc.center.x, sc.top + 26 * k)); drawCircle(Color.Black, 1.8f * k, Offset(sc.center.x, sc.top + 4 * k)) }
                    else { surface(s, q, body, k, br * .7f); if (i == 0) cameras(s, q, body, ring, k); if (i == n - 2) word(name, q, body, k, s.label) }
                    if (i > 0) hinge(r, b.left + i * w, false, fc, k) }
            }
            else -> { surface(s, b, body, k, br); cameras(s, b, body, ring, k); if (s.texture == Texture.CLEAR) word(name, Rect(b.left, b.top, b.right, b.bottom + b.height * .095f), body, k, 1) else word(name, b, body, k, s.label)
                if (s.form == Form.RUGGED) for (i in 0..2) drawLine(body.down(.4f), Offset(b.center.x - (14 - i * 3) * k, b.top + b.height * .60f + i * 4 * k), Offset(b.center.x + (14 - i * 3) * k, b.top + b.height * .60f + i * 4 * k), 1f * k, StrokeCap.Round) }
        }
    }
    private fun DrawScope.hinge(r: Rect, at: Float, horizontal: Boolean, c: Color, k: Float) {
        val q = if (horizontal) Rect(r.left, at - 1.1f * k, r.right, at + 1.1f * k) else Rect(at - 1.1f * k, r.top, at + 1.1f * k, r.bottom)
        drawRect(if (horizontal) Brush.verticalGradient(listOf(c.down(.5f), c.up(.45f), c.down(.5f)), q.top, q.bottom) else Brush.horizontalGradient(listOf(c.down(.5f), c.up(.45f), c.down(.5f)), q.left, q.right), q.topLeft, q.size)
    }
    fun DrawScope.clock(r: Rect, k: Float, size: Float, at: Offset, text: String = now()) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size * k; textAlign = Paint.Align.CENTER; color = android.graphics.Color.WHITE; setShadowLayer(1.2f * k, 0f, .4f * k, 0x55000000) }
        val w = p.measureText(text); if (w > r.width * .8f) p.textSize *= r.width * .8f / w
        drawContext.canvas.nativeCanvas.drawText(text, at.x, at.y, p)
    }
    private fun now(): String { val t = java.time.Instant.ofEpochMilli(ru.smartsim.app.core.now()).atZone(java.time.ZoneId.systemDefault()); return "%d:%02d".format(t.hour, t.minute) }

    /** Экранная область внутри корпуса. */
    fun screen(s: PhoneSpec, r: Rect): Rect { val k = r.width / s.w; val m = (.9f + s.bezel + if (s.form == Form.RUGGED) 3f else 0f) * k; return Rect(r.left + m, r.top + m + (if (s.bezel > 2.4f) 1.2f * k else 0f), r.right - m, r.bottom - m - (if (s.bezel > 2.2f) 2.2f * k else 0f)) }
    fun screenCorner(s: PhoneSpec, r: Rect) = (s.corner - s.bezel * .8f).coerceAtLeast(2.5f) * r.width / s.w * .92f

    fun DrawScope.front(s: PhoneSpec, body: Color, r: Rect, wall: Int, accent: Color, shade: Boolean = true, on: Boolean = true, face: Boolean = true, content: (DrawScope.(Rect) -> Unit)? = null) {
        val k = r.width / s.w; val rad = s.corner * k * if (s.form == Form.RUGGED) .75f else 1f
        if (shade) shadow(r, k)
        frame(s, r, frameColor(s, body), k, rad)
        val g = r.deflate(.85f * k + if (s.form == Form.RUGGED) 2.4f * k else 0f); rrect(Color(0xFF050607), g, rad - .8f * k)
        val sc = screen(s, r); val sr = screenCorner(s, r)
        clipPath(rr(sc, sr)) {
            if (on) { Wall.draw(this, sc, wall, accent); if (content != null) content(sc) else if (face) { clock(sc, k, 15f, Offset(sc.center.x, sc.top + sc.height * .23f)); drawRoundRect(Color.White.copy(alpha = .8f), Offset(sc.center.x - 11 * k, sc.bottom - 2.6f * k), Size(22 * k, .9f * k), CornerRadius(k)) } }
            else drawRect(Brush.linearGradient(listOf(Color(0xFF15181B), Color(0xFF08090A)), sc.topLeft, sc.bottomRight), sc.topLeft, sc.size)
        }
        cutout(s, sc, k)
        if (s.form == Form.FLIP) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .22f), Color.White.copy(alpha = .10f), Color.Transparent), r.center.y - 2 * k, r.center.y + 2 * k), Offset(sc.left, r.center.y - 2 * k), Size(sc.width, 4 * k))
        if (s.form == Form.BOOK || s.form == Form.TRI) for (i in 1 until if (s.form == Form.TRI) 3 else 2) { val x = sc.left + sc.width * i / (if (s.form == Form.TRI) 3 else 2); drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .20f), Color.White.copy(alpha = .10f), Color.Transparent), x - 2 * k, x + 2 * k), Offset(x - 2 * k, sc.top), Size(4 * k, sc.height)) }
        glare(r, g, rad, k)
    }
    /** Отражение на стекле. */
    fun DrawScope.glare(r: Rect, g: Rect, rad: Float, k: Float) = clipPath(rr(g, rad - .8f * k)) {
        val p = Path().apply { moveTo(r.left + r.width * .62f, r.top); lineTo(r.right, r.top); lineTo(r.right, r.top + r.height * .34f); close() }
        drawPath(p, Brush.linearGradient(listOf(Color.White.copy(alpha = .13f), Color.White.copy(alpha = .02f)), Offset(r.right, r.top), Offset(r.left + r.width * .7f, r.top + r.height * .25f)))
    }
    fun DrawScope.cutout(s: PhoneSpec, sc: Rect, k: Float) {
        val b = Color(0xFF020303); val c = sc.center.x
        fun dot(x: Float, y: Float) { drawCircle(b, 2f * k, Offset(x, y)); drawCircle(Color(0xFF1B2740), .95f * k, Offset(x, y)); drawCircle(Color.White.copy(alpha = .4f), .25f * k, Offset(x - .4f * k, y - .4f * k)) }
        when (s.cutout) {
            Cutout.HOLE -> dot(if (s.form == Form.BOOK || s.form == Form.TRI) sc.right - sc.width / 4 else c, sc.top + 4.6f * k)
            Cutout.ISLAND -> { drawRoundRect(b, Offset(c - 10.2f * k, sc.top + 2.5f * k), Size(20.4f * k, 5.8f * k), CornerRadius(3 * k)); drawCircle(Color(0xFF16213A), 1.3f * k, Offset(c + 6.7f * k, sc.top + 5.4f * k)) }
            Cutout.NOTCH -> { val p = Path().apply { val w = 13.6f * k; val h = 5f * k; moveTo(c - w - 1.6f * k, sc.top - k); quadraticTo(c - w, sc.top, c - w, sc.top + 1.6f * k); lineTo(c - w, sc.top + h - 2.4f * k); quadraticTo(c - w, sc.top + h, c - w + 2.6f * k, sc.top + h); lineTo(c + w - 2.6f * k, sc.top + h); quadraticTo(c + w, sc.top + h, c + w, sc.top + h - 2.4f * k); lineTo(c + w, sc.top + 1.6f * k); quadraticTo(c + w, sc.top, c + w + 1.6f * k, sc.top - k); close() }; drawPath(p, b); drawCircle(Color(0xFF16213A), 1.1f * k, Offset(c + 8 * k, sc.top + 2.6f * k)) }
            Cutout.DROP -> { val p = Path().apply { moveTo(c - 7 * k, sc.top - k); quadraticTo(c - 3.6f * k, sc.top, c - 3 * k, sc.top + 3 * k); quadraticTo(c - 1.8f * k, sc.top + 6 * k, c, sc.top + 6 * k); quadraticTo(c + 1.8f * k, sc.top + 6 * k, c + 3 * k, sc.top + 3 * k); quadraticTo(c + 3.6f * k, sc.top, c + 7 * k, sc.top - k); close() }; drawPath(p, b); drawCircle(Color(0xFF1B2740), .9f * k, Offset(c, sc.top + 3 * k)) }
            Cutout.UNDER -> drawCircle(Color.Black.copy(alpha = .10f), 1.9f * k, Offset(c, sc.top + 4.6f * k))
        }
    }

    /** Вид сбоку: толщина и выступ камеры в настоящем масштабе. */
    fun DrawScope.side(s: PhoneSpec, body: Color, r: Rect) {
        val k = r.height / s.h; val d = s.d * k; val c = frameColor(s, body); val x = r.center.x - d / 2; val q = Rect(x, r.top, x + d, r.bottom)
        for (i in 0..5) rrect(Color.Black.copy(alpha = .035f), Rect(q.left - i * k * .7f, q.top + 2 * k, q.right + i * k * .7f, q.bottom + i * k), d / 2)
        val bump = (1.1f + 2.4f * (1 - ((s.mainInv - .98f) / 2.2f).coerceIn(0f, 1f))) * k
        rrect(Brush.horizontalGradient(listOf(Color(0xFF2A2E32), Color(0xFF0B0D0F)), q.right, q.right + bump), Rect(q.right - k, q.top + 7 * k, q.right + bump, q.top + 7 * k + 30 * k), 1.4f * k)
        rrect(Brush.horizontalGradient(listOf(Color(0xFF0A0B0C), c.down(.15f), c.up(.5f), c, c.down(.2f), body.down(.1f)), q.left, q.right), q, min(d * .42f, 3.4f * k))
        for ((a, l) in listOf(.22f to 18f, .36f to 11f)) { val y = q.top + q.height * a; rrect(c.down(.45f), Rect(q.center.x - d * .17f, y, q.center.x + d * .17f, y + l * k), d * .17f); rrect(Brush.horizontalGradient(listOf(c.up(.4f), c.down(.1f)), q.center.x - d * .12f, q.center.x + d * .12f), Rect(q.center.x - d * .12f, y + .5f * k, q.center.x + d * .12f, y + l * k - .5f * k), d * .12f) }
        for (y in listOf(q.top + 13 * k, q.bottom - 13 * k)) drawRect(c.down(.5f).copy(alpha = .5f), Offset(q.left, y), Size(d, 1.1f * k))
        if (s.form.fold) drawLine(Color.Black.copy(alpha = .55f), Offset(q.center.x, q.top + 2 * k), Offset(q.center.x, q.bottom - 2 * k), .5f * k)
    }
}
