@file:Suppress("ktlint")
@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package ru.smartsim.app.ui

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
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.drawText
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import ru.smartsim.app.art.*
import ru.smartsim.app.core
import ru.smartsim.app.sys.*
import ru.smartsim.sim.*
import kotlin.math.*
import androidx.compose.ui.graphics.Color
import ru.smartsim.sim.Target
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Job
import androidx.compose.foundation.Canvas

/** Свет на карте: город и сколько телефонов в нём какого состояния. */
class Glow(val lat: Double, val lon: Double, val n: Double, val bad: Float, val off: Float, val country: Int)
class Pin(val key: String, val lat: Double, val lon: Double, val state: Int)

/** Плоская карта: проекция Миллера, ширина мира равна 1. */
object Geo {
    fun x(lon: Double) = (lon + 180) / 360
    private fun my(lat: Double) = 1.25 * ln(tan(PI / 4 + .4 * Math.toRadians(lat)))
    private val top = my(80.0); private val low = my(-56.0)
    val h = (top - low) / (2 * PI)
    fun y(lat: Double) = (top - my(lat.coerceIn(-80.0, 83.0))) / (2 * PI)
    fun lat(y: Double) = Math.toDegrees((atan(exp((top - y * 2 * PI) / 1.25)) - PI / 4) / .4)
    fun lon(x: Double) = x * 360 - 180
    const val K = 4096f
    val paths: Map<String, Path> by lazy { Catalog.shapes.mapValues { (_, l) -> Path().apply { fillType = PathFillType.EvenOdd; for (r in l) { for (i in 0 until r.size / 2) { val a = (x(r[i * 2].toDouble()) * K).toFloat(); val b = (y(r[i * 2 + 1].toDouble()) * K).toFloat(); if (i == 0) moveTo(a, b) else lineTo(a, b) }; close() } } } }
    val land: Path by lazy { Path().apply { for (p in paths.values) addPath(p) } }
    fun country(lat: Double, lon: Double): Int {
        for ((code, l) in Catalog.shapes) for (r in l) { var inside = false; var j = r.size / 2 - 1; for (i in 0 until r.size / 2) { val yi = r[i * 2 + 1]; val yj = r[j * 2 + 1]; if (yi > lat != yj > lat && lon < (r[j * 2] - r[i * 2]) * (lat - yi) / (yj - yi) + r[i * 2]) inside = !inside; j = i }; if (inside) return Catalog.countryIdx[code] ?: -1 }
        return Catalog.countries.minByOrNull { c -> c.cities.minOf { hypot(it.lat - lat, it.lon - lon) } }?.takeIf { c -> c.cities.minOf { hypot(it.lat - lat, it.lon - lon) } < 6 }?.i ?: -1
    }
}

/** Где смотрим: центр в долях мира и увеличение. При увеличении 1 виден весь обитаемый мир от Калифорнии до Новой Зеландии. */
class Camera(z: Float = 1f, x: Float = .575f, y: Float = Geo.h.toFloat() / 2) {
    var z by mutableFloatStateOf(z); var x by mutableFloatStateOf(x); var y by mutableFloatStateOf(y); var w by mutableFloatStateOf(1f); var h by mutableFloatStateOf(1f)
    val fit get() = min(w * 1.18f, h / Geo.h.toFloat() * 1.15f)
    /** Насколько близко земля: не зависит от формы окна, по нему выбирается, что рисовать. */
    val near get() = z * fit / base
    private val base get() = max(w, h / Geo.h.toFloat() * .72f)
    fun clamp() {
        z = z.coerceIn(.85f, 900f * base / fit); val a = w / (fit * z) / 2; x = if (a >= .53f) .5f else x.coerceIn(a - .03f, 1.03f - a)
        val e = min(Geo.h.toFloat() / 2, h / (fit * z) / 2 * .8f); y = y.coerceIn(e, Geo.h.toFloat() - e)
    }
    fun at(lat: Double, lon: Double) = Offset(((Geo.x(lon) - x) * fit * z + w / 2).toFloat(), ((Geo.y(lat) - y) * fit * z + h / 2).toFloat())
    fun lat(o: Offset) = Geo.lat(y + (o.y - h / 2.0) / (fit * z)); fun lon(o: Offset) = Geo.lon(x + (o.x - w / 2.0) / (fit * z))
    /** Подлететь к месту; [to] в тех же единицах, что [near]. */
    suspend fun fly(lat: Double, lon: Double, to: Float, calm: Boolean) = move(Geo.x(lon).toFloat(), Geo.y(lat).toFloat(), to * base / fit, calm)
    suspend fun world(calm: Boolean) = move(.575f, Geo.h.toFloat() / 2, 1f, calm)
    private suspend fun move(x1: Float, y1: Float, to: Float, calm: Boolean) { val x0 = x; val y0 = y; val z0 = z; if (calm) { x = x1; y = y1; z = to; return }; Animatable(0f).animateTo(1f, tween(850, easing = FastOutSlowInEasing)) { val k = value; x = x0 + (x1 - x0) * k; y = y0 + (y1 - y0) * k; z = exp(ln(z0) + (ln(to) - ln(z0)) * k) } }
    companion object { val Keep = androidx.compose.runtime.saveable.listSaver<Camera, Float>({ listOf(it.z, it.x, it.y) }, { Camera(it[0], it[1], it[2]) }) }
}
fun seaOf(p: Pal) = if (p.dark) Color(0xFF0D1418) else Color(0xFFE3ECEE)
fun zoomOf(c: Country) = when { c.aggregate -> 2.6f; c.code in setOf("RU", "US", "CA", "AU", "BR", "CN") -> 3f; else -> 6.5f }

/**
 * Карта мира. glow показывает огни телефонов, shade красит страны (0..1), pins это отдельные телефоны на крупном масштабе.
 */
@Composable
fun WorldMap(cam: Camera, m: Modifier = Modifier, glow: List<Glow> = emptyList(), shade: Map<Int, Float> = emptyMap(), pins: List<Pin> = emptyList(), sel: Int = -1, labels: Boolean = false, night: Boolean = true, at: Long = core.now(), onPin: (String) -> Unit = {}, onCountry: (Int) -> Unit) {
    val p = pal; val calm = LocalCalm.current; val sea = seaOf(p); val land = if (p.dark) Color(0xFF22303A).copy(red = .11f) else Color(0xFFFBFCFB); val edge = if (p.dark) Color(0xFF33434B) else Color(0xFFC9D5D8)
    val lamp = if (p.dark) Color(0xFFFFE2A6) else p.accent; val tw = if (calm || glow.isEmpty()) 0f else rememberInfiniteTransition(label = "tw").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "tw").value
    val dots = remember(glow) { glow.flatMapIndexed { i, g -> val n = (3 + 22 * sqrt(g.n / 6e7)).toInt().coerceIn(3, 46); List(n) { k -> val a = Rnd.u(i.toLong(), k.toLong(), 1) * 6.283; val r = Rnd.u(i.toLong(), k.toLong(), 2).pow(1.7) * (1.2 + sqrt(g.n / 6e7) * 2.2); val u = Rnd.u(i.toLong(), k.toLong(), 3); val la = g.lat + sin(a) * r * .7; val lo = g.lon + cos(a) * r; val st = if (u < g.off) 2 else if (u < g.off + g.bad) 1 else 0; floatArrayOf(la.toFloat(), lo.toFloat(), st.toFloat(), Rnd.u(i.toLong(), k.toLong(), 4).toFloat()) } } }
    val far = cam.near < 2.6f; val scale = cam.fit * cam.z / androidx.compose.ui.platform.LocalDensity.current.density; val step = (ln(scale) * 8).toInt()
    val spots = remember(glow, step, far) { if (far) spotsOf(glow, exp(step / 8f)) else emptyList() }; val trouble = remember(glow, labels) { if (labels) troubleOf(glow) else emptyMap() }
    val pen = androidx.compose.ui.text.rememberTextMeasurer(80); val tag = Ty.tiny.copy(fontWeight = Ty.head.fontWeight)
    val tags = remember(glow, labels, tag) { if (!labels) emptyList() else glow.groupBy { it.country }.map { (c, l) -> c to l.sumOf { it.n } }.sortedByDescending { it.second + if (it.first in trouble) 1e12 else 0.0 }.take(30).map { (c, n) -> Tag(c, pen.measure(Fmt.short(n), tag), pen.measure("${Catalog.countries[c].name} ${Fmt.short(n)}", tag), c in trouble) } }
    val pinsNow by rememberUpdatedState(pins); val nightPath = if (night) nightArea(at / (10 * MIN)) else null
    Canvas(m.onSizeChanged { cam.w = it.width.toFloat(); cam.h = it.height.toFloat() }.clipToBounds().semantics { contentDescription = "Карта мира с телефонами" }.pointerInput(Unit) { mapGestures({ night || cam.z > 1.15f }) { c, pan, zoom -> val k = cam.fit * cam.z; val fx = cam.x + (c.x - cam.w / 2) / k; val fy = cam.y + (c.y - cam.h / 2) / k; cam.z *= zoom; cam.clamp(); val k2 = cam.fit * cam.z; cam.x = fx - (c.x - cam.w / 2) / k2 - pan.x / k2; cam.y = fy - (c.y - cam.h / 2) / k2 - pan.y / k2; cam.clamp() } }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { cam.x += (it.x - cam.w / 2) / (cam.fit * cam.z) / 2; cam.y += (it.y - cam.h / 2) / (cam.fit * cam.z) / 2; cam.z *= 2.2f; cam.clamp() }) { o -> val hit = pinsNow.minByOrNull { (cam.at(it.lat, it.lon) - o).getDistance() }?.takeIf { (cam.at(it.lat, it.lon) - o).getDistance() < 30.dp.toPx() }; if (hit != null) onPin(hit.key) else onCountry(Geo.country(cam.lat(o), cam.lon(o))) } }) {
        drawRect(sea)
        val s = cam.fit * cam.z / Geo.K; val ox = size.width / 2 - cam.x * cam.fit * cam.z; val oy = size.height / 2 - cam.y * cam.fit * cam.z
        withTransform({ translate(ox, oy); scale(s, s, Offset.Zero) }) {
            if (shade.isEmpty()) drawPath(Geo.land, land) else for ((code, q) in Geo.paths) { val k = shade[Catalog.countryIdx[code] ?: -1]; drawPath(q, if (k == null) land else mix(land, p.accent, .06f + .94f * k.coerceIn(0f, 1f))) }
            for ((c, k) in trouble) Geo.paths[Catalog.countries[c].code]?.let { drawPath(it, p.warn.copy(alpha = k)) }
            if (sel >= 0) Geo.paths[Catalog.countries[sel].code]?.let { drawPath(it, p.accent.copy(alpha = .20f)); drawPath(it, p.accent, style = Stroke(1.6.dp.toPx() / s)) }
            drawPath(Geo.land, edge, style = Stroke(.7.dp.toPx() / s))
            if (nightPath != null) drawPath(nightPath, (if (p.dark) Color.Black else Color(0xFF33506B)).copy(alpha = if (p.dark) .26f else .11f))
        }
        val zoomIn = sqrt(cam.near).coerceIn(1f, 3.2f)
        if (far) {
            // Издалека города собраны в кружки, которые не налезают друг на друга; жёлтая доля с проблемой, серая отключена
            for (q in spots) { val o = cam.at(q.lat, q.lon); val rr = q.r * density; if (o.x < -rr || o.y < -rr || o.x > size.width + rr || o.y > size.height + rr) continue
                drawCircle(Brush.radialGradient(listOf(lamp.copy(alpha = .30f + .10f * sin(tw + q.r)), Color.Transparent), o, rr * 2.1f), rr * 2.1f, o); drawCircle(lamp, rr, o)
                val b = Offset(rr, rr); if (rr > 2.5f * density) { drawArc(p.warn, -90f, 360 * q.bad, true, o - b, Size(rr * 2, rr * 2)); drawArc(p.faint, -90f + 360 * q.bad, 360 * q.off, true, o - b, Size(rr * 2, rr * 2)) } }
        } else if (cam.near < 60) {
            for (g in glow) { val o = cam.at(g.lat, g.lon); if (o.x < -80 || o.y < -80 || o.x > size.width + 80 || o.y > size.height + 80) continue; val r = (5 + 15 * sqrt(g.n / 6e7).toFloat()).coerceAtMost(26f).dp.toPx() * zoomIn * .62f; val c = mix(lamp, p.bad, (g.bad * 1.6f).coerceAtMost(.75f)); drawCircle(Brush.radialGradient(listOf(c.copy(alpha = .50f * (1 - g.off)), Color.Transparent), o, r), r, o) }
            for (d in dots) { val o = cam.at(d[0].toDouble(), d[1].toDouble()); if (o.x < 0 || o.y < 0 || o.x > size.width || o.y > size.height) continue; val f = .72f + .28f * sin(tw + d[3] * 6.28f); val r = (.85f + .5f * d[3]).dp.toPx() * zoomIn.coerceAtMost(2.2f); if (d[2] == 2f) drawCircle(p.faint, r, o, style = Stroke(.8.dp.toPx())) else drawCircle(if (d[2] == 1f) p.warn else lamp.copy(alpha = f), r * if (d[2] == 1f) 1.25f else 1f, o) }
        } else for (g in glow) { val o = cam.at(g.lat, g.lon); val r = .22f / 360 * cam.fit * cam.z; if (o.x > -r && o.y > -r && o.x < size.width + r && o.y < size.height + r) { for (i in 0..11) { val a = i * .5236f + g.lat.toFloat(); drawLine(edge, o, o + Offset(cos(a) * r, sin(a) * r), 1.2.dp.toPx()) }; for (i in 1..5) drawCircle(edge, r * i / 5, o, style = Stroke(1.dp.toPx())) } }
        val ph = if (cam.near > 200) 30.dp.toPx() else 21.dp.toPx()
        for (q in pins) { val o = cam.at(q.lat, q.lon); if (o.x < -40 || o.y < -40 || o.x > size.width + 40 || o.y > size.height + 40) continue; val c = if (q.state == 2) p.faint else if (q.state == 1) p.warn else p.good; val w = ph * .5f; drawCircle(c.copy(alpha = .20f), ph * .8f, o); drawRoundRect(if (q.state == 2) Color(0xFF15181A) else c, o - Offset(w / 2, ph / 2), Size(w, ph), CornerRadius(w * .28f)); drawRoundRect(Color.White, o - Offset(w / 2, ph / 2), Size(w, ph), CornerRadius(w * .28f), style = Stroke(1.6.dp.toPx())) }
        if (labels && cam.near < 8) {
            // Подписи от крупных стран к мелким; та, что задела бы соседнюю, ждёт приближения
            val busy = ArrayList<Rect>()
            for (t in if (cam.near < 1.3f) tags.take(10) else tags) { val c = Catalog.countries[t.country]; val o = cam.at(c.lat, c.lon); if (o.x < 0 || o.y < 0 || o.x > size.width || o.y > size.height) continue
                val l = if (cam.near > 1.3f) t.long else t.short; val a = 6.dp.toPx(); val q = Rect(o - Offset(l.size.width / 2f + a, l.size.height / 2f + a / 3), Size(l.size.width + 2 * a, l.size.height + a * .66f)).let { it.translate(-min(0f, it.left - 4), 0f) }.let { it.translate(min(0f, size.width - 4 - it.right), 0f) }
                if (busy.any { it.overlaps(q.inflate(3.dp.toPx())) }) continue; busy += q
                drawRoundRect(if (t.warn) p.warn else p.sheet.copy(alpha = .93f), q.topLeft, q.size, CornerRadius(q.height / 2)); drawText(l, if (t.warn) (if (p.dark) p.bg else Color.White) else p.ink, q.topLeft + Offset(a, a / 3)) }
        }
    }
}

/** Город или несколько соседних городов одним кружком. */
private class Spot(var lat: Double, var lon: Double, var n: Double, var bad: Float, var off: Float, val r: Float)
private class Tag(val country: Int, val short: androidx.compose.ui.text.TextLayoutResult, val long: androidx.compose.ui.text.TextLayoutResult, val warn: Boolean)

/** Крупные города забирают себе соседей, которых закрыли бы. [scale] это ширина мира в dp. */
private fun spotsOf(l: List<Glow>, scale: Float): List<Spot> {
    val out = ArrayList<Spot>(); val top = l.maxOfOrNull { it.n } ?: return out
    for (g in l.sortedByDescending { it.n }) {
        val r = (1.6f + 7.4f * sqrt(g.n / top).toFloat()) * (scale / 480f).pow(.35f); val x = Geo.x(g.lon); val y = Geo.y(g.lat)
        val q = out.firstOrNull { hypot(Geo.x(it.lon) - x, Geo.y(it.lat) - y) * scale < it.r + r + .8f }
        if (q == null) out += Spot(g.lat, g.lon, g.n, g.bad, g.off, r) else { val n = q.n + g.n; q.bad = ((q.bad * q.n + g.bad * g.n) / n).toFloat(); q.off = ((q.off * q.n + g.off * g.n) / n).toFloat(); q.n = n }
    }
    return out
}

/** Страны, где доля сломанных и отключённых заметно выше, чем в среднем по миру: номер страны и яркость подсветки. */
fun troubleOf(l: List<Glow>): Map<Int, Float> {
    val all = l.sumOf { it.n }; if (all <= 0) return emptyMap(); val mean = l.sumOf { it.n * (it.bad + it.off) } / all
    return l.groupBy { it.country }.mapValues { (_, g) -> val n = g.sumOf { it.n }; g.sumOf { it.n * (it.bad + it.off) } / n to n }.filter { it.value.first > mean * 1.15 + .01 && it.value.second > all / 2000 }
        .toList().sortedByDescending { it.second.first }.take(6).associate { (c, x) -> c to (.25 + (x.first / mean - 1) * .25).coerceAtMost(.6).toFloat() }
}

/** Щипок двигает карту всегда, один палец только когда [free]: иначе карта внутри списка мешала бы его листать. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.mapGestures(free: () -> Boolean, move: (Offset, Offset, Float) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false); var far = Offset.Zero; var own = false
    do {
        val e = awaitPointerEvent(); val many = e.changes.count { it.pressed } > 1; val pan = e.calculatePan(); val zoom = e.calculateZoom()
        if (e.changes.any { it.isConsumed } && !own) break
        far += pan
        if (!own && (many || free() && far.getDistance() > viewConfiguration.touchSlop)) own = true
        if (own && (many || free())) { move(e.calculateCentroid(useCurrent = false).takeIf { it != Offset.Unspecified } ?: Offset.Zero, pan, zoom); e.changes.forEach { if (it.positionChanged()) it.consume() } }
    } while (e.changes.any { it.pressed })
}

/** Ночная сторона Земли: солнце стоит над своей долготой в полдень. */
@Composable
private fun nightArea(k: Long): Path = remember(k) {
    val t = java.time.Instant.ofEpochMilli(k * 10 * MIN).atZone(java.time.ZoneOffset.UTC); val dec = -23.44 * cos(2 * PI * (t.dayOfYear + 10) / 365.25); val sun = 180 - (t.hour + t.minute / 60.0) * 15; val north = dec < 0
    Path().apply { for (i in 0..270) { val lon = -540.0 + i * 4; val la = Math.toDegrees(atan(-cos(Math.toRadians(lon - sun)) / tan(Math.toRadians(if (abs(dec) < .3) .3 else dec)))); val x = (Geo.x(lon) * Geo.K).toFloat(); val y = (Geo.y(la) * Geo.K).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; val e = if (north) -3 * Geo.K else 4 * Geo.K; lineTo(2 * Geo.K, e); lineTo(-Geo.K, e); close() }
}

/** Огни городов для выбранной группы телефонов. */
fun glowOf(e: Engine, t: Target): List<Glow> {
    val nC = Catalog.nC; val n = DoubleArray(nC); val off = DoubleArray(nC); val bad = DoubleArray(nC)
    for (m in e.w.models) { if (t.brand >= 0 && t.brand != m.brand || t.model >= 0 && t.model != m.id) continue; if (e.active(m.id) <= 0) continue; val a = e.activeByCountry(m.id); val f = Stats.faultyShare(e, m); for (c in 0 until nC) if (a[c] > 0) { val x = a[c] * Software.share(e, m, t, c); if (x <= 0) continue; n[c] += x; off[c] += x * m.offAt(c); bad[c] += x * if (t.faulty) 1.0 else f } }
    return Catalog.countries.flatMap { c -> val k = n[c.i]; if (k < 1) emptyList() else { val s = c.cities.sumOf { it.w }; c.cities.map { Glow(it.lat, it.lon, k * it.w / s, (bad[c.i] / k).toFloat(), (off[c.i] / k).toFloat(), c.i) } } }
}

private val quick = listOf("off" to "off", "reboot" to "reboot", "update" to "update", "charge" to "charge")
fun actIcon(k: String) = when (k) { "on" -> "play"; "wipe" -> "wipe"; "fnoff" -> "minus"; "fnon" -> "plus"; "restore" -> "undo"; "save" -> "powersave"; "unlock" -> "lock"; else -> k }.let { if (Ico.has(it)) it else "gear" }

/** Все телефоны мира: карта, выбор группы и действия. */
@Composable
fun ControlMap(brand0: Int, model0: Int) {
    val nav = nav; val p = pal; val sh = sheets; val sc = rememberCoroutineScope(); val calm = LocalCalm.current; val undo = LocalUndo.current
    val me = live("me", 60) { it.w.player to it.w.settings.allBrands }
    var t by rememberSaveable(stateSaver = TargetSaver) { mutableStateOf(Target(brand = brand0, model = model0)) }; var ready by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(me) { val x = me; if (x != null && !ready) { if (brand0 < 0) t = t.copy(brand = x.first); ready = true } }
    val cam = rememberSaveable(saver = Camera.Keep) { Camera() }
    class V(val n: Long, val off: Long, val bad: Long, val title: String, val offed: Int)
    val v = live(t, 2) { e -> val h = Stats.health(e, { (t.brand < 0 || it.brand == t.brand) && (t.model < 0 || it.id == t.model) }); val n = Software.count(e, t); val k = if (h.total > 0) n.toDouble() / h.total else 0.0; V(n, (h.off * k).toLong(), if (t.faulty) n else (h.faulty * k).toLong(), Control.title(e, t), e.w.offed.count { it.active && it.kind == "off" }) }
    val glow = live(t to "g", 3) { glowOf(it, t) } ?: emptyList()
    var pins by remember { mutableStateOf<List<Pin>>(emptyList()) }; val deep = cam.near > 26; var low by remember { mutableIntStateOf(0) }; val cell = Triple((cam.x * 240).toInt(), (cam.y * 240).toInt(), (ln(cam.near) * 1.5).toInt())
    LaunchedEffect(deep, cell, t, v?.off) { if (!deep) { pins = emptyList(); return@LaunchedEffect }; delay(180); val la = Geo.lat(cam.y.toDouble()); val lo = Geo.lon(cam.x.toDouble()); val c = Geo.country(la, lo); if (c < 0) return@LaunchedEffect; pins = core.read { e -> Devices.around(e, t, c, 90, 5L).map { Pin(it.key, it.lat, it.lon, if (it.off) 2 else if (it.faults.isNotEmpty()) 1 else 0) } } }
    fun run(kind: String, module: Int = -1, text: String = "") { sc.launch { val id = core.act { Control.act(it, Act(kind, t, module, text)) }; core.sound.play(if (kind == "off") Sfx.OFF else if (kind == "reboot") Sfx.BOOT else Sfx.GOOD); if (id >= 0) undo.show(id, "${Control.kind(kind).done}: ${Fmt.short(v?.n ?: 0)}") } }
    fun ask(kind: String, module: Int = -1, text: String = "") { if (kind == "update") { nav.go("compose", -1, -1, "all"); return }; sh.show { ActSheet(t, kind, module, text) { run(kind, module, text); sh.hide() } } }
    val land = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    Box(Modifier.fillMaxSize().background(seaOf(p))) {
        // Карта занимает место над панелью, поэтому мир виден целиком
        WorldMap(cam, Modifier.fillMaxSize().padding(end = if (land) 380.dp else 0.dp, bottom = if (land) 0.dp else with(androidx.compose.ui.platform.LocalDensity.current) { (low - 24).coerceAtLeast(0).toDp() }), glow, pins = pins, sel = t.country, labels = true, onPin = { nav.go("device", s = it) }) { c -> if (c < 0) { if (t.country >= 0) t = t.copy(country = -1) } else { t = t.copy(country = c); if (cam.near < zoomOf(Catalog.countries[c]) * .7f) sc.launch { val q = Catalog.countries[c]; cam.fly(q.lat, q.lon, zoomOf(q), calm) } } }
        Column(Modifier.statusBarsPadding().fillMaxWidth()) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) { IcoBtn("back", "Назад", bg = p.sheet) { nav.back() }; Spacer(Modifier.weight(1f)); if ((v?.offed ?: 0) > 0) Row(Modifier.tap { nav.go("offed") }.clip(CircleShape).background(p.bad).padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Icon("off", c = if (p.dark) p.bg else Color.White, s = 16.dp); Txt("Отключено мной", Ty.small, if (p.dark) p.bg else Color.White, Modifier.padding(start = 7.dp)) }; IcoBtn("search", "Найти телефон", Modifier.padding(start = 6.dp), bg = p.sheet) { nav.go("search", 2) }; if (cam.z > 1.4f) IcoBtn("globe", "Весь мир", Modifier.padding(start = 6.dp), bg = p.sheet) { sc.launch { t = t.copy(country = -1); cam.world(calm) } } }
            if (deep) Txt(if (pins.isEmpty()) "Ищем телефоны рядом" else "Нажми на телефон, чтобы открыть его", Ty.small, p.dim, Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).background(p.sheet.copy(alpha = .9f)).padding(14.dp, 7.dp))
        }
        // Где проблем заметно больше обычного: нажатие подлетает к стране
        val hard = remember(glow) { troubleOf(glow).keys.toList() }
        if (hard.isNotEmpty() && cam.near < 1.3f && t.country < 0 && !land) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = with(androidx.compose.ui.platform.LocalDensity.current) { low.toDp() } + 6.dp).fillMaxWidth()) {
            Txt("Проблем больше обычного", Ty.small, p.dim, Modifier.padding(start = 24.dp, bottom = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) { for (c in hard) { val q = Catalog.countries[c]; val l = glow.filter { it.country == c }; val bad = l.sumOf { it.n * (it.bad + it.off) } / l.sumOf { it.n }
                Row(Modifier.tap { t = t.copy(country = c); sc.launch { cam.fly(q.lat, q.lon, zoomOf(q), calm) } }.clip(CircleShape).background(p.sheet).padding(14.dp, 9.dp)) { Txt(q.name, Ty.small); Txt(Fmt.pct(bad), Ty.small.copy(fontWeight = Ty.head.fontWeight), p.warn, Modifier.padding(start = 7.dp)) } } }
        }
        Column(Modifier.align(if (land) Alignment.BottomEnd else Alignment.BottomCenter).widthIn(max = if (land) 380.dp else 620.dp).onSizeChanged { low = it.height }.padding(10.dp).navigationBarsPadding().clip(RoundedCornerShape(30.dp)).background(p.sheet).padding(18.dp, 16.dp)) {
            Row(Modifier.fillMaxWidth().tap(scale = .985f) { sh.show { TargetSheet(t, me?.second != false) { t = it } } }, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(v?.title ?: "Все телефоны", Ty.head, p.accent, lines = 2); Count((v?.n ?: 0L).toDouble(), Ty.big) { Fmt.short(it) } }; Column(horizontalAlignment = Alignment.End) { Txt("${Fmt.short(v?.bad ?: 0)} с проблемой", Ty.small, p.warn); if ((v?.off ?: 0) > 0) Txt("${Fmt.short(v?.off ?: 0)} отключены", Ty.small, p.dim); Txt("Изменить группу", Ty.small, p.accent, Modifier.padding(top = 4.dp)) } }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.SpaceBetween) { val l = if ((v?.off ?: 0) > 0) listOf("on" to "on") + quick.drop(1) else quick; for ((k, i) in l) Column(Modifier.weight(1f).tap(label = Control.kind(k).title) { ask(k) }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(52.dp).background(if (k == "off") p.bad.copy(alpha = .15f) else p.raise, CircleShape), Alignment.Center) { Icon(actIcon(i), c = if (k == "off") p.bad else p.ink) }; Txt(when (k) { "off" -> "Отключить"; "on" -> "Включить"; "reboot" -> "Рестарт"; "update" -> "Обновить"; else -> "Заряд 80%" }, Ty.tiny, m = Modifier.padding(top = 5.dp), lines = 1) } }
            MainButton("Все действия", ico = "launcher") { sh.show { ActsSheet { k -> if (k == "msg") sh.show { MsgSheet { txt -> ask("msg", -1, txt) } } else if (k == "fnoff" || k == "fnon") sh.show { FnSheet { i -> ask(k, i) } } else ask(k) } } }
        }
    }
}
private val TargetSaver = androidx.compose.runtime.saveable.Saver<Target, ByteArray>({ kotlinx.serialization.protobuf.ProtoBuf.encodeToByteArray(Target.serializer(), it) }, { kotlinx.serialization.protobuf.ProtoBuf.decodeFromByteArray(Target.serializer(), it) })

/** Короткий прогноз перед действием. */
@Composable
private fun ColumnScope.ActSheet(t: Target, kind: String, module: Int, text: String, go: () -> Unit) {
    val f = live(listOf(t, kind, module), 60) { Control.forecast(it, Act(kind, t, module, text)) }; val k = Control.kind(kind); val p = pal
    Txt(k.title, Ty.title); Spacer(Modifier.height(12.dp)); if (f == null) { Wait(); return }
    for (x in f.lines) Row(Modifier.padding(vertical = 6.dp)) { Icon(if (k.harm >= 3) "sos" else "check", c = if (k.harm >= 3) p.bad else p.accent, s = 19.dp); Txt(x, m = Modifier.padding(start = 11.dp)) }
    Txt("После нажатия будет 10 секунд, чтобы отменить.", Ty.small, p.dim, Modifier.padding(vertical = 12.dp)); MainButton(k.title, enabled = f.phones > 0, c = if (k.harm >= 3) p.bad else p.accent, on = if (k.harm >= 3) Color.White else p.onAccent) { go() }
}
@Composable
private fun ColumnScope.ActsSheet(pick: (String) -> Unit) { Txt("Что сделать", Ty.title); Spacer(Modifier.height(6.dp)); for (k in Control.kinds) Line(k.title, ico = actIcon(k.id), tint = if (k.harm >= 3) pal.bad else pal.ink, onClick = { pick(k.id) }) }
@Composable
private fun ColumnScope.MsgSheet(go: (String) -> Unit) { var s by remember { mutableStateOf("") }; Txt("Сообщение на экран", Ty.title); Spacer(Modifier.height(12.dp)); Field(s, "Привет от производителя!", lines = 3, max = 120) { s = it }; Spacer(Modifier.height(10.dp)); for (x in listOf("Обновитесь: мы починили батарею", "Спасибо, что вы с нами", "Не заряжайте телефон ночью")) Chip(x, s == x, Modifier.padding(bottom = 6.dp)) { s = x }; Spacer(Modifier.height(8.dp)); MainButton("Дальше", enabled = s.isNotBlank()) { go(s.trim()) } }
@Composable
fun ColumnScope.FnSheet(go: (Int) -> Unit) { Txt("Какая функция", Ty.title); Spacer(Modifier.height(10.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { for (x in Catalog.modules) Chip(x.name, false, ico = x.id) { go(x.i) } } }

/** Выбор группы телефонов. */
@Composable
private fun ColumnScope.TargetSheet(t0: Target, all: Boolean, set: (Target) -> Unit) {
    var t by remember { mutableStateOf(t0) }; val sh = sheets; val sc = rememberCoroutineScope(); fun put(x: Target) { t = x; set(x) }
    class O(val brands: List<Pair<Int, String>>, val models: List<Pair<Int, String>>, val vers: List<Pair<Int, String>>, val groups: List<Saved>, val me: Int, val title: String)
    val o = live(t, 30) { e -> val w = e.w; O(w.brands.filter { e.brandActive(it.id) > 0 && (all || it.id == w.player) }.sortedByDescending { e.brandActive(it.id) }.map { it.id to it.name }, w.models.filter { t.brand >= 0 && it.brand == t.brand && e.active(it.id) > 0 }.sortedByDescending { it.release }.take(40).map { it.id to it.name }, w.models.filter { (t.model < 0 || it.id == t.model) && t.brand >= 0 && it.brand == t.brand }.flatMap { m -> w.installs[m.id].orEmpty().filter { it.cnt.sum() > 0 }.map { it.ver } }.distinct().map { w.vers[it] }.sortedByDescending { it.major * 100 + it.minor }.take(12).map { it.id to it.shell }, w.groups.toList(), w.player, Control.title(e, t)) }
    Txt("Чьи телефоны", Ty.title); if (o == null) { Wait(); return }
    @Composable fun <T> row(title: String, l: List<Pair<T, String>>, cur: T, f: (T) -> Unit) { Txt(title, Ty.head, m = Modifier.padding(top = 16.dp, bottom = 8.dp)); Chips(l.map { it.second }, l.indexOfFirst { it.first == cur }, pad = 0.dp) { f(l[it].first) } }
    if (o.groups.isNotEmpty()) row("Сохранённые", o.groups.map { it.target to it.name }, t) { put(it) }
    row("Марка", (if (all) listOf(-1 to "Все марки") else emptyList()) + o.brands, t.brand) { put(Target(brand = it, country = t.country)) }
    if (o.models.isNotEmpty()) row("Модель", listOf(-1 to "Все модели") + o.models, t.model) { put(t.copy(model = it, ver = -1)) }
    row("Состояние", listOf(0 to "Любое", 1 to "С проблемами", 2 to "Слабая батарея"), if (t.faulty) 1 else if (t.badBattery) 2 else 0) { put(t.copy(faulty = it == 1, badBattery = it == 2)) }
    row("Возраст", listOf(0.0 to 0.0, 0.0 to 1.0, 1.0 to 2.0, 2.0 to 3.0, 3.0 to 0.0).map { it to when { it.first == 0.0 && it.second == 0.0 -> "Любой"; it.second == 1.0 -> "До года"; it.second == 0.0 -> "Старше 3 лет"; else -> "${it.first.toInt()}–${it.second.toInt()} года" } }, t.minAge to t.maxAge) { put(t.copy(minAge = it.first, maxAge = it.second)) }
    if (o.vers.isNotEmpty()) row("Версия системы", listOf(-1 to "Любая") + o.vers, t.ver) { put(t.copy(ver = it)) }
    row("Страна", listOf(-1 to "Весь мир") + Catalog.countries.sortedByDescending { it.active }.map { it.i to it.name }, t.country) { put(t.copy(country = it)) }
    Spacer(Modifier.height(18.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Soft(if (o.groups.any { it.target == t }) "Забыть группу" else "Запомнить группу", ico = "star") { core.go { e -> val g = e.w.groups; if (!g.removeAll { it.target == t }) { g += Saved(Control.title(e, t), t); if (g.size > 20) g.removeAt(0) } } }; MainButton("Готово", Modifier.weight(1f)) { sh.hide() } }
}

/** «Отключено мной»: список и возврат одной кнопкой. */
@Composable
fun OffedPage() {
    val p = pal; val sc = rememberCoroutineScope(); val undo = LocalUndo.current; val l = live(Unit, 2) { e -> e.w.offed.filter { it.kind != "on" && it.kind != "restore" }.asReversed().toList() }; val any = l?.any { it.active && it.kind == "off" } == true
    fun back(t: Target, k: String, n: Long) = sc.launch { val id = core.act { Control.act(it, Act(k, t)) }; core.sound.play(Sfx.BOOT); undo.show(id, "Включено: ${Fmt.short(n)}") }
    Page("Отключено мной", main = if (any) ({ MainButton("Включить всё обратно", ico = "off") { back(Target(), "on", l!!.filter { it.active && it.kind == "off" }.sumOf { it.count }) } }) else null) {
        if (l == null) item { Wait() } else if (l.isEmpty()) item { Empty("off", "Ничего не отключено", "Все телефоны мира работают сами по себе.") }
        else items(l.size, key = { l[it].id }) { i -> val x = l[i]; Column(pad) { Line(x.title, "${Control.kind(x.kind).done}: ${Fmt.short(x.count)}, ${whenText(x.t)}", ico = actIcon(x.kind), tint = if (x.active && x.kind == "off") p.bad else p.dim, end = { if (x.active && x.kind == "off") Soft("Включить") { back(x.target, "on", x.count) } else if (x.active && x.kind in setOf("lock", "charge", "no5g", "save", "fnoff")) Soft("Вернуть") { back(x.target, "restore", x.count) } else if (x.kind == "off") Txt("включены", Ty.small, p.dim) }); Rule() } }
    }
}

class DevView(val d: Device, val pic: Pic, val name: String, val brand: String, val shell: String, val sat: Int, val fav: Boolean, val log: List<LogLine>, val ram: Int, val storage: Int, val mah: Int, val limits: List<Int>, val stale: Boolean, val hot: Boolean, val note: String, val mods: List<Pair<Int, Int>>)
fun devView(e: Engine, key: String): DevView? { val d = Devices.byKey(e, key) ?: return null; val m = e.w.models[d.model]; val b = e.w.brands[m.brand]; val o = e.w.own[key]; val v = Devices.verOf(e, d); val last = Software.latest(e.w, m.brand)
    return DevView(d, picOf(b, m, d.color), m.name, b.name, e.w.vers[v].shell, d.sat, o?.fav == true, Devices.history(e, d), m.spec.ram, m.spec.storage, m.spec.mah, o?.limits?.toList() ?: emptyList(), Software.canGet(e.w, m, last) && Software.older(e.w.vers[v], last), d.temp >= 42, o?.message ?: "", b.modVer.indices.map { it to b.modVer[it] }) }

/** Один телефон: владелец, состояние, история и все действия. */
@Composable
fun DevicePage(key: String) {
    val nav = nav; val p = pal; val sh = sheets; val sc = rememberCoroutineScope(); val v0 = live(key, 1) { devView(it, key) ?: Unit }; val v = v0 as? DevView; val t = Target(device = key)
    fun act(k: String, module: Int = -1, text: String = "") { sc.launch { core.act { Control.act(it, Act(k, t, module, text)) }; core.sound.play(if (k == "off") Sfx.OFF else if (k == "reboot" || k == "on") Sfx.BOOT else Sfx.GOOD); say(Control.kinds.firstOrNull { it.id == k }?.done ?: "Телефон вернулся из ремонта") } }
    Page(v?.name ?: "Телефон", v?.let { "${it.d.owner}, ${it.d.city}" }, actions = { if (v != null) IcoBtn("star", if (v.fav) "Не следить" else "Следить", c = if (v.fav) Color(0xFFF2A81D) else p.ink) { core.go { Control.act(it, Act("fav", t)) } } }, main = if (v != null) ({ MainButton("Взять в руки", ico = "phone") { nav.go("hand", s = key) } }) else null) {
        if (v == null) { item { if (v0 is Unit) Empty("phone", "Телефона больше нет", "Он отслужил своё.") else Wait() }; return@Page }
        val d = v.d
        item { Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg))).padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(150.dp).height(270.dp).tap(Sfx.OPEN, label = "Взять в руки") { nav.go("hand", s = key) }, Alignment.Center) { DeviceFace(v, Modifier.fillMaxSize()) }; Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Tag(if (d.off) "Отключён" else if (d.locked) "Заблокирован" else if (d.rebooting) "Перезагружается" else if (d.faults.isNotEmpty()) "Есть проблема" else "Работает", if (d.off || d.locked) p.dim else if (d.faults.isNotEmpty()) p.warn else p.good); Column { Txt("${d.charge}%", Ty.big, if (d.charge < 15) p.bad else p.ink); Txt("заряд", Ty.small, p.dim) }; Column { Txt("${d.temp}°", Ty.title, if (v.hot) p.bad else p.ink); Txt("температура", Ty.small, p.dim) }; Column { Txt("${v.sat} из 100", Ty.title); Txt("доволен владелец", Ty.small, p.dim) } } } }
        if (d.faults.isNotEmpty()) item { Section("Что случилось"); for (f in d.faults) Row(pad.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(faultIcon(Catalog.faults[f]), c = p.warn); Column(Modifier.weight(1f).padding(start = 13.dp)) { Txt(Catalog.faults[f].name, Ty.head); Txt(Catalog.faults[f].symptom, Ty.small, p.dim) }; Soft(if (Catalog.faults[f].hw) "Починить" else "Рестарт") { act(if (Catalog.faults[f].hw) "repair" else "reboot") } } }
        item { Section("Действия"); FlowRow(pad, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            if (d.off) Chip("Включить", true, ico = "off") { act("on") } else Chip("Отключить", false, ico = "off") { act("off") }; Chip("Перезагрузить", false, ico = "reboot") { act("reboot") }; Chip(if (d.locked) "Разблокировать" else "Заблокировать", d.locked, ico = "lock") { act(if (d.locked) "unlock" else "lock") }; if (v.stale) Chip("Обновить", false, ico = "update") { act("update") }; Chip("Откатить", false, ico = "rollback") { act("rollback") }
            Chip("Заряд до 80%", Lim.CHARGE in v.limits, ico = "charge") { act("charge") }; Chip("Без 5G", Lim.NO5G in v.limits, ico = "no5g") { act("no5g") }; Chip("Экономия", Lim.SAVE in v.limits, ico = "powersave") { act("save") }; Chip("Сообщение", false, ico = "msg") { sh.show { MsgSheet { x -> act("msg", -1, x); sh.hide() } } }; Chip("Функции", v.limits.any { it >= 100 }, ico = "settings") { sh.show { FnSheet { i -> act(if (100 + i in v.limits) "fnon" else "fnoff", i); sh.hide() } } }; Chip("Сбросить", false, ico = "wipe") { act("wipe") }; if (v.limits.isNotEmpty() || d.locked) Chip("Вернуть как было", false, ico = "undo") { act("restore") } } }
        item { Section("О телефоне"); Column(pad) { KV("Номер", d.serial); KV("Куплен", "${whenText(d.bought)}, ${Press.monthsText(d.months)} назад".replace("несколько дней назад", "совсем новый")); KV("Система", v.shell + if (v.stale) ", есть обновление" else ""); KV("Батарея", "${d.health}% от новой, ${Fmt.grouped(v.mah * d.health.toLong() / 100)} мА·ч"); KV("Циклы зарядки", "${d.cycles}"); KV("Память", "${Fmt.num(v.storage * d.used, 0)} из ${v.storage} ГБ занято, ${v.ram} ГБ оперативной"); if (d.second) KV("Владелец", "Уже второй"); if (v.limits.any { it >= 100 }) KV("Выключено", v.limits.filter { it >= 100 }.joinToString(", ") { Catalog.modules[it - 100].name })
            Pro { Txt("Версии приложений", Ty.head); for ((i, x) in v.mods.take(22)) KV(Catalog.modules[i].name, Software.verText(x)) } } }
        item { Section("История") }
        items(v.log.size) { i -> val x = v.log[i]; Row(pad.height(IntrinsicSize.Min)) { Box(Modifier.width(18.dp).fillMaxHeight(), Alignment.TopCenter) { Box(Modifier.width(2.dp).fillMaxHeight().background(p.line)); Box(Modifier.padding(top = 6.dp).size(10.dp).background(if (i == 0) p.accent else p.faint, CircleShape)) }; Column(Modifier.padding(start = 12.dp, bottom = 16.dp)) { Txt(x.text); Txt(whenText(x.t), Ty.small, p.dim) } } }
        item { Column(pad) { Line("Страница модели", v.name, ico = "phones", onClick = { nav.go("model", d.model) }) } }
    }
}

/** Экран конкретного телефона, как его видит владелец. */
@Composable
fun DeviceFace(v: DevView, m: Modifier) {
    val calm = LocalCalm.current; val k = if (calm) .35f else rememberInfiniteTransition(label = "d").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "k").value; val d = v.d; val seed = d.n.toInt()
    Canvas(m) { val r = PhoneArt.fitRect(v.pic.spec, size, 6.dp.toPx()); val dead = d.off || d.faults.any { Catalog.faults[it].fx == "dead" }
        with(PhoneArt) { front(v.pic.spec, v.pic.body, r, v.pic.wall, rgb(v.pic.accent), on = !dead && !d.rebooting) }; val s = PhoneArt.screen(v.pic.spec, r); if (d.rebooting) FaultFx.draw(this, "reboot", s, k, seed) else if (!d.off) for (f in d.faults) FaultFx.draw(this, Catalog.faults[f].fx, s, k, seed); if (d.locked && !d.off) { drawRect(Color.Black.copy(alpha = .5f), s.topLeft, s.size); icon("lock", Color.White, s.center.x - s.width * .16f, s.center.y - s.width * .16f, s.width * .32f) } }
}
