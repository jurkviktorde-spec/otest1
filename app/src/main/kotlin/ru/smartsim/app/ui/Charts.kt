package ru.smartsim.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.smartsim.app.core
import ru.smartsim.app.sys.Sfx
import ru.smartsim.sim.Fmt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Ряд для графика. x может быть временем, днём или возрастом. */
class Ser(val name: String, val color: Color, val pts: List<Pair<Double, Double>>)
enum class Plot { LINE, AREA, STACK, BARS }

/** Интерактивный график: рисуется при появлении, по нему можно вести пальцем. */
@Composable
fun Chart(l: List<Ser>, kind: Plot, m: Modifier = Modifier, h: Dp = 190.dp, zero: Boolean = true, fmt: (Double) -> String, x: (Double) -> String) {
    val p = pal; val calm = LocalCalm.current; val data = l.filter { it.pts.isNotEmpty() }
    val n = data.maxOfOrNull { it.pts.size } ?: 0
    if (n < 2) { Box(m.fillMaxWidth().height(h), Alignment.Center) { Txt("Данные копятся. Загляни чуть позже.", Ty.small, p.faint) }; return }
    val k = remember { Animatable(if (calm) 1f else 0f) }; LaunchedEffect(Unit) { k.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    var pick by remember { mutableIntStateOf(-1) }
    val base = data.maxBy { it.pts.size }.pts; val i = if (pick in base.indices) pick else base.lastIndex; val cur by rememberUpdatedState(base.size)
    val x0 = base.first().first; val x1 = base.last().first; val span = max(1e-9, x1 - x0)
    fun at(s: Ser, i: Int): Double { val t = base[i].first; return s.pts.lastOrNull { it.first <= t + 1e-6 }?.second ?: 0.0 }
    val tops = if (kind == Plot.STACK) base.indices.maxOf { j -> data.sumOf { s -> at(s, j) } } else data.maxOf { s -> s.pts.maxOf { it.second } }
    val low = if (zero || kind != Plot.LINE) min(0.0, data.minOf { s -> s.pts.minOf { it.second } }) else data.minOf { s -> s.pts.minOf { it.second } }.let { it - (tops - it) * .12 }
    val top = if (tops - low < 1e-12) low + 1 else low + (tops - low) * 1.06
    Column(m.fillMaxWidth()) {
        Legend(data.map { Triple(it.name, it.color, if (base[i].first > it.pts.last().first + span * .02 && kind == Plot.LINE) "" else fmt(at(it, i))) }, x(base[i].first))
        Canvas(
            Modifier.fillMaxWidth().height(h).semantics { contentDescription = "График. " + data.joinToString { "${it.name}: ${fmt(at(it, i))}" } }.pointerInput(Unit) {
                awaitEachGesture {
                    val d = awaitFirstDown(requireUnconsumed = false); val sx = d.position; var on = false
                    fun set(px: Float) { val j = ((px / size.width) * (cur - 1)).roundToInt().coerceIn(0, cur - 1); if (j != pick) { pick = j; core.sound.play(Sfx.TICK) } }
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; val dx = c.position - sx; if (!on && abs(dx.x) > viewConfiguration.touchSlop && abs(dx.x) > abs(dx.y)) on = true; if (on) { set(c.position.x); c.consume() } }
                    if (!on) set(sx.x) else pick = -1
                }
            },
        ) {
            val w = size.width; val hh = size.height; val padB = 4.dp.toPx(); val padT = 8.dp.toPx()
            fun px(t: Double) = ((t - x0) / span * w).toFloat()
            fun py(v: Double) = (hh - padB - (v - low) / (top - low) * (hh - padB - padT)).toFloat()
            for (g in 0..2) { val y = padT + (hh - padB - padT) * g / 2f; drawLine(p.line, Offset(0f, y), Offset(w, y), 1.dp.toPx(), pathEffect = if (g == 2) null else PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))) }
            when (kind) {
                Plot.BARS -> { val bw = w / base.size; val gap = min(3.dp.toPx(), bw * .28f); for (j in base.indices) { val v = at(data[0], j); val y = py(low + (v - low) * k.value); val z = py(0.0); drawRoundRect(data[0].color.copy(alpha = if (pick < 0 || pick == j) 1f else .42f), Offset(j * bw + gap / 2, min(y, z)), Size(bw - gap, max(1.dp.toPx(), abs(z - y))), CornerRadius(min(5.dp.toPx(), bw * .3f))) } }
                Plot.STACK -> clipRect(right = w * k.value) { val acc = DoubleArray(base.size); for (s in data) { val q = Path(); for (j in base.indices) { val y = py(acc[j]); if (j == 0) q.moveTo(px(base[j].first), y) else q.lineTo(px(base[j].first), y) }; for (j in base.indices.reversed()) { acc[j] += at(s, j); q.lineTo(px(base[j].first), py(acc[j])) }; q.close(); drawPath(q, s.color); drawPath(q, p.bg.copy(alpha = .55f), style = Stroke(1.dp.toPx())) } }
                else -> clipRect(right = w * k.value + 4.dp.toPx()) { for (s in data) { val q = Path(); s.pts.forEachIndexed { j, (t, v) -> if (j == 0) q.moveTo(px(t), py(v)) else { val (a, b) = s.pts[j - 1]; val mx = (px(a) + px(t)) / 2; if (s.pts.size < 90) q.cubicTo(mx, py(b), mx, py(v), px(t), py(v)) else q.lineTo(px(t), py(v)) } }
                    if (kind == Plot.AREA || data.size == 1) { val f = Path().apply { addPath(q); lineTo(px(s.pts.last().first), hh); lineTo(px(s.pts.first().first), hh); close() }; drawPath(f, Brush.verticalGradient(listOf(s.color.copy(alpha = .30f), s.color.copy(alpha = 0f)))) }
                    drawPath(q, s.color, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
            }
            if (kind != Plot.BARS && k.value >= .99f) { val xx = px(base[i].first).coerceIn(5.dp.toPx(), w - 5.dp.toPx()); if (pick >= 0) drawLine(p.ink.copy(alpha = .35f), Offset(xx, 0f), Offset(xx, hh), 1.2.dp.toPx()); if (kind != Plot.STACK) for (s in data) if (base[i].first <= s.pts.last().first + span * .02) { val o = Offset(xx, py(at(s, i))); drawCircle(p.bg, 6.dp.toPx(), o); drawCircle(s.color, 4.dp.toPx(), o) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), Arrangement.SpaceBetween) { Txt(x(x0), Ty.tiny, p.faint); if (span > 0) Txt(x(base[base.size / 2].first), Ty.tiny, p.faint); Txt(x(x1), Ty.tiny, p.faint) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(l: List<Triple<String, Color, String>>, at: String) = FlowRow(Modifier.fillMaxWidth().heightIn(min = 30.dp).padding(bottom = 8.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(3.dp)) {
    Txt(at, Ty.small, pal.dim)
    for ((a, c, v) in l) Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).background(c, CircleShape)); Spacer(Modifier.width(6.dp)); if (a.isNotEmpty()) Txt("$a ", Ty.small, pal.dim, lines = 1); Txt(v, Ty.small.copy(fontWeight = Ty.head.fontWeight), lines = 1) }
}

/** Доли одной полосой. */
@Composable
fun ShareStrip(l: List<Triple<String, Double, Color>>, m: Modifier = Modifier, h: Dp = 34.dp) {
    val calm = LocalCalm.current; val k = remember { Animatable(if (calm) 1f else 0f) }; LaunchedEffect(Unit) { k.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }; val rest = pal.raise
    Canvas(m.fillMaxWidth().height(h).semantics { contentDescription = l.joinToString { "${it.first} ${Fmt.pct(it.second)}" } }) {
        val r = CornerRadius(11.dp.toPx()); val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), r)) }
        drawContext.canvas.save(); drawContext.canvas.clipPath(clip); drawRect(rest); var x = 0f
        for ((_, v, c) in l) { val w = (size.width * v).toFloat() * k.value; drawRect(c, Offset(x, 0f), Size(max(0f, w - 1.5.dp.toPx()), size.height)); x += w }
        drawContext.canvas.restore()
    }
}

/** Рейтинг: имя, полоса, значение. */
@Composable
fun Rank(l: List<Rk>, m: Modifier = Modifier, onPick: ((Int) -> Unit)? = null) = Column(m.fillMaxWidth()) {
    val top = l.maxOfOrNull { it.v } ?: 1.0
    l.forEachIndexed { i, r -> Column(Modifier.fillMaxWidth().then(if (onPick != null) Modifier.tap(scale = .985f) { onPick(r.id) } else Modifier).padding(vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (r.place) Txt("${i + 1}", Ty.small, pal.faint, Modifier.width(24.dp)); Txt(r.name, if (r.me) Ty.head else Ty.body, m = Modifier.weight(1f), lines = 1); if (r.d != null) { Delta(r.d); Spacer(Modifier.width(10.dp)) }; Txt(r.text, Ty.head, lines = 1) }
        Spacer(Modifier.height(5.dp)); Bar((r.v / max(1e-12, top)).toFloat(), r.color ?: pal.accent, h = 6.dp)
    } }
}
class Rk(val id: Int, val name: String, val v: Double, val text: String, val color: Color? = null, val me: Boolean = false, val d: Double? = null, val place: Boolean = true)

@Composable
fun Spark(v: List<Double>, c: Color, m: Modifier = Modifier) = Canvas(m) {
    if (v.size < 2) return@Canvas; val a = v.min(); val b = v.max(); val q = Path()
    v.forEachIndexed { i, x -> val px = size.width * i / (v.size - 1); val py = size.height * (.92f - .84f * ((x - a) / max(1e-9, b - a)).toFloat()); if (i == 0) q.moveTo(px, py) else q.lineTo(px, py) }
    drawPath(q, c, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Шесть граней телефона: своя фигура против средней по цене. */
@Composable
fun Radar(names: List<String>, a: List<Double>, b: List<Double>?, m: Modifier = Modifier, ca: Color = pal.accent, cb: Color = pal.faint) {
    val p = pal; val calm = LocalCalm.current; val k = remember { Animatable(if (calm) 1f else 0f) }; LaunchedEffect(Unit) { k.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val face = remember { androidx.core.content.res.ResourcesCompat.getFont(core.app, ru.smartsim.app.R.font.onest) }
    val d = p.dim
    Canvas(m.semantics { contentDescription = names.indices.joinToString { "${names[it]} ${a[it].toInt()}" } }) {
        val o = Offset(size.width / 2, size.height / 2); val r = min(size.width * .32f, size.height * .38f); val n = names.size
        fun pt(i: Int, v: Double): Offset { val t = -Math.PI / 2 + 2 * Math.PI * i / n; return Offset(o.x + (Math.cos(t) * r * v / 100).toFloat(), o.y + (Math.sin(t) * r * v / 100).toFloat()) }
        fun poly(f: (Int) -> Double) = Path().apply { for (i in 0 until n) { val q = pt(i, f(i)); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
        for (g in 1..4) drawPath(poly { g * 25.0 }, p.line, style = Stroke(1.dp.toPx())); for (i in 0 until n) drawLine(p.line, o, pt(i, 100.0), 1.dp.toPx())
        if (b != null) drawPath(poly { b[it] * k.value }, cb, style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
        val q = poly { a[it] * k.value }; drawPath(q, ca.copy(alpha = .22f)); drawPath(q, ca, style = Stroke(2.4.dp.toPx(), join = StrokeJoin.Round)); for (i in 0 until n) drawCircle(ca, 3.4.dp.toPx(), pt(i, a[i] * k.value))
        val t = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = 12.dp.toPx() * fontScale.coerceAtMost(1.2f); color = android.graphics.Color.argb(255, (d.red * 255).toInt(), (d.green * 255).toInt(), (d.blue * 255).toInt()) }
        for (i in 0 until n) { val e = pt(i, 116.0); t.textAlign = if (abs(e.x - o.x) < r * .2f) android.graphics.Paint.Align.CENTER else if (e.x > o.x) android.graphics.Paint.Align.LEFT else android.graphics.Paint.Align.RIGHT; val s = "${names[i].substringBefore(' ')} ${a[i].toInt()}"; drawContext.canvas.nativeCanvas.drawText(s, e.x, e.y + t.textSize * (if (e.y > o.y + r * .9f) .9f else if (e.y < o.y - r * .9f) 0f else .35f), t) }
    }
}
