@file:Suppress("ktlint")
@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package ru.smartsim.app.art

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import ru.smartsim.app.art.*
import ru.smartsim.app.core
import ru.smartsim.app.ui.icon
import ru.smartsim.app.sys.*
import ru.smartsim.sim.*
import kotlin.math.*
import androidx.compose.ui.graphics.Color
import ru.smartsim.sim.Target
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Job
import androidx.compose.foundation.Canvas

/** Как поломка выглядит на экране. k бежит от 0 до 1 по кругу, seed делает трещину у каждого телефона своей. */
object FaultFx {
    fun draw(g: DrawScope, fx: String, r: Rect, k: Float, seed: Int) = with(g) {
        val u = r.width / 70f; fun n(i: Int) = Rnd.u(seed.toLong(), i.toLong()).toFloat()
        when (fx) {
            "crack" -> { val o = Offset(r.left + r.width * (.18f + .64f * n(1)), r.top + r.height * (.12f + .6f * n(2))); clipRect(r.left, r.top, r.right, r.bottom) { for (i in 0 until 11) { val a = i / 11f * 6.283f + n(10 + i) * .5f; var q = o; val p = Path().apply { moveTo(o.x, o.y) }; val len = r.height * (.18f + .5f * n(30 + i)); for (s in 1..5) { val t = a + (n(50 + i * 7 + s) - .5f) * .7f; q = Offset(q.x + cos(t) * len / 5, q.y + sin(t) * len / 5); p.lineTo(q.x, q.y); if (s == 3 && i % 2 == 0) { val e = Offset(q.x + cos(t + .9f) * len / 6, q.y + sin(t + .9f) * len / 6); p.lineTo(e.x, e.y); p.moveTo(q.x, q.y) } }; drawPath(p, Color.Black.copy(alpha = .45f), style = Stroke(.9f * u)); drawPath(p, Color.White.copy(alpha = .78f), style = Stroke(.38f * u)) }; for (c in 1..3) drawCircle(Color.White.copy(alpha = .32f), c * 3.6f * u, o, style = Stroke(.35f * u)) } }
            "line" -> { val x = r.left + r.width * (.25f + .55f * n(3)); drawRect(Color(0xFF38FF7A).copy(alpha = .9f), Offset(x, r.top), Size(.8f * u, r.height)); drawRect(Color(0xFF38FF7A).copy(alpha = .22f), Offset(x - 1.2f * u, r.top), Size(3.2f * u, r.height)) }
            "burn" -> for (i in 0..3) drawRoundRect(Color(0xFF6B4A2E).copy(alpha = .30f), Offset(r.left + r.width * (.09f + .23f * i), r.bottom - 15 * u), Size(11 * u, 11 * u), CornerRadius(3 * u))
            "pixels" -> for (i in 0..9) drawRect(if (i % 3 == 0) Color(0xFFFF3FA8) else Color.Black, Offset(r.left + r.width * n(20 + i), r.top + r.height * n(40 + i)), Size(1.1f * u, 1.1f * u))
            "freeze", "slow" -> { drawRect(Color.Black.copy(alpha = .16f), r.topLeft, r.size); val o = r.center; for (i in 0..7) { val a = i / 8f * 6.283f; val on = ((k * 8).toInt() + 8 - i) % 8; drawCircle(Color.White.copy(alpha = if (fx == "freeze") .55f else 1f - on * .11f), 1.3f * u, o + Offset(cos(a) * 6 * u, sin(a) * 6 * u)) } }
            "crash" -> dialog(r, u, "Приложение закрыто", "Оно перестало отвечать")
            "badupd" -> dialog(r, u, "Ошибка обновления", "Не удалось запустить систему")
            "reboot", "bootloop" -> { drawRect(Color(0xFF050607), r.topLeft, r.size); drawArc(Color.White, k * 360 * 2, 100f, false, r.center - Offset(6 * u, 6 * u), Size(12 * u, 12 * u), style = Stroke(1.3f * u, cap = StrokeCap.Round)) }
            "hot" -> { drawRect(Brush.radialGradient(listOf(Color(0xFFFF5A2A).copy(alpha = .50f), Color.Transparent), r.center + Offset(0f, -r.height * .1f), r.width * .9f), r.topLeft, r.size); badge(r, u, "thermal", Color(0xFFFF6A3D)) }
            "drain", "batjump", "swell", "nocharge", "slowchg" -> { val v = if (fx == "batjump") (if (k < .5f) .2f else .01f) else (1 - k * .85f); val b = Rect(r.center - Offset(12 * u, 6 * u), Size(24 * u, 12 * u)); drawRoundRect(Color.Black.copy(alpha = .45f), b.topLeft - Offset(5 * u, 6 * u), Size(36 * u, 24 * u), CornerRadius(6 * u)); drawRoundRect(Color.White, b.topLeft, b.size, CornerRadius(2.6f * u), style = Stroke(1.2f * u)); drawRoundRect(Color.White, Offset(b.right + .8f * u, b.center.y - 2 * u), Size(1.6f * u, 4 * u), CornerRadius(u)); drawRoundRect(if (v < .3f) Color(0xFFFF5B45) else Color(0xFF4CD3A0), b.topLeft + Offset(1.6f * u, 1.6f * u), Size((b.width - 3.2f * u) * v, b.height - 3.2f * u), CornerRadius(1.4f * u)) }
            "water" -> { drawRect(Color(0xFF9FD3E8).copy(alpha = .28f), r.topLeft, r.size); for (i in 0..18) { val c = Offset(r.left + r.width * n(60 + i), r.top + r.height * n(80 + i)); drawCircle(Color.White.copy(alpha = .30f), (1 + 3 * n(100 + i)) * u, c); drawCircle(Color.White.copy(alpha = .8f), .5f * u, c - Offset(.8f * u, .8f * u)) } }
            "ghost" -> for (i in 0..2) { val t = (k + i / 3f) % 1f; drawCircle(Color.White.copy(alpha = .6f * (1 - t)), 8 * u * t, Offset(r.left + r.width * n(110 + i + (k * 3).toInt()), r.top + r.height * n(120 + i + (k * 3).toInt()))) }
            "dead" -> Unit
            "nonet" -> badge(r, u, "no5g", Color.White); "nowifi" -> badge(r, u, "wifi", Color.White, true); "nobt" -> badge(r, u, "bluetooth", Color.White, true); "nocam" -> badge(r, u, "camera", Color.White, true); "nofinger" -> badge(r, u, "fingerprint", Color(0xFFFF8370), true)
            "nosound" -> badge(r, u, "sound", Color.White, true); "nonotif" -> badge(r, u, "bell", Color.White, true); "full" -> badge(r, u, "files", Color(0xFFFFC15A)); "nonfc" -> badge(r, u, "nfc", Color.White, true); "nogps" -> badge(r, u, "gps", Color.White, true); "nobutton" -> badge(r, u, "off", Color.White, true); "hinge" -> badge(r, u, "bend", Color.White)
        }
    }
    private fun DrawScope.badge(r: Rect, u: Float, ico: String, c: Color, cross: Boolean = false) { drawCircle(Color.Black.copy(alpha = .50f), 13 * u, r.center); run { icon(ico, c, r.center.x - 8 * u, r.center.y - 8 * u, 16 * u, 1.6f) }; if (cross) drawLine(Color(0xFFFF6A5A), r.center - Offset(8 * u, 8 * u), r.center + Offset(8 * u, 8 * u), 1.5f * u, StrokeCap.Round) }
    private fun DrawScope.dialog(r: Rect, u: Float, a: String, b: String) {
        drawRect(Color.Black.copy(alpha = .35f), r.topLeft, r.size); val q = Rect(r.left + 5 * u, r.center.y - 13 * u, r.right - 5 * u, r.center.y + 13 * u); drawRoundRect(Color(0xFFF7F8F8), q.topLeft, q.size, CornerRadius(5 * u))
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = androidx.core.content.res.ResourcesCompat.getFont(core.app, ru.smartsim.app.R.font.onest); textSize = 4.6f * u; color = 0xFF12191B.toInt(); isFakeBoldText = true }
        val c = drawContext.canvas.nativeCanvas; c.drawText(a, q.left + 4.5f * u, q.top + 9 * u, p); p.isFakeBoldText = false; p.textSize = 3.7f * u; p.color = 0xFF5A676C.toInt(); c.drawText(b, q.left + 4.5f * u, q.top + 15 * u, p); p.color = 0xFF2F6FE4.toInt(); p.textSize = 4f * u; p.isFakeBoldText = true; c.drawText("Закрыть", q.right - 20 * u, q.bottom - 4 * u, p)
    }
}
