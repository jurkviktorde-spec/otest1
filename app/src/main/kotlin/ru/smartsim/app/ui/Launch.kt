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
import androidx.compose.ui.layout.ContentScale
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

/** Быстрая разработка: детали слетаются в корпус. */
@Composable
fun Dev(id: Int) {
    val nav = nav; val p = pal; val t = rememberNow(50)
    class V(val j: Job?, val pic: Pic?, val ready: Boolean)
    val v = live(id, 1) { e -> val j = e.w.jobs.firstOrNull { it.id == id }; val b = e.me!!; val r = e.w.ready.firstOrNull { it.id == id }; V(j, (j?.draft ?: r?.draft)?.let { Pic(it.spec, b.name, 0, b.look.wall, b.color) }, r != null) }
    var last by remember { mutableStateOf<V?>(null) }; if (v?.j != null) last = v
    LaunchedEffect(v?.ready) { if (v?.ready == true) { core.sound.play(Sfx.WIN); nav.swap("present", id) } }
    val j = v?.j ?: last?.j; val pic = v?.pic ?: last?.pic
    val k = if (j == null) 0f else ((t - j.start).toFloat() / (j.end - j.start).coerceAtLeast(1)).coerceIn(0f, 1f); val steps = listOf("Рисуем корпус", "Паяем плату", "Настраиваем камеру", "Заряжаем и разряжаем", "Ставим систему", "Роняем ещё разок"); val st = (k * steps.size).toInt().coerceAtMost(steps.lastIndex)
    LaunchedEffect(st) { core.sound.play(Sfx.TICK) }
    Page(j?.title ?: "Разработка", "Команда за работой", main = { MainButton("Подождать на главной") { nav.home() } }) {
        item {
            Canvas(Modifier.fillMaxWidth().height(400.dp).background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg)))) {
                if (pic == null) return@Canvas; val r = PhoneArt.fitRect(pic.spec, size, 30.dp.toPx()); val s = pic.spec; val u = r.width / s.w
                fun part(n: Int, f: (Float) -> Unit) { val q = ((k * 6 - n * .8f) / 1.2f).coerceIn(0f, 1f); if (q > 0) f(1 - (1 - q) * (1 - q) * (1 - q)) }
                val inner = mix(pic.body, Color.Black, .55f)
                part(0) { q -> drawRoundRect(inner.copy(alpha = q), r.topLeft, r.size, CornerRadius(s.corner * u)) }
                part(1) { q -> val x = r.left + 5 * u - (1 - q) * size.width; drawRoundRect(Color(0xFF1E6B52), Offset(x, r.top + 6 * u), Size(r.width - 10 * u, r.height * .32f), CornerRadius(4 * u)); for (i in 0..5) drawRoundRect(Color(0xFF14201D), Offset(x + (4 + (i % 3) * 19) * u, r.top + (10 + (i / 3) * 20) * u), Size((9 + i % 2 * 5) * u, 12 * u), CornerRadius(1.5f * u)); for (i in 0..7) drawLine(Color(0xFFD9B45B), Offset(x + 4 * u, r.top + (32 + i * 1.6f) * u), Offset(x + (16 + i * 5) * u, r.top + (32 + i * 1.6f) * u), .5f * u) }
                part(2) { q -> for (i in 0 until s.lenses.coerceAtMost(3)) { val c = Offset(r.left + 15 * u, r.top + (15 + i * 17) * u - (1 - q) * size.height); drawCircle(Color(0xFF0B0E12), 8 * u, c); drawCircle(Color(0xFF3B4B66), 5.5f * u, c); drawCircle(Color(0xFF0B0E12), 3 * u, c); drawCircle(Color.White.copy(alpha = .6f), 1 * u, c - Offset(2 * u, 2 * u)) } }
                part(3) { q -> val y = r.top + r.height * .42f + (1 - q) * size.height; drawRoundRect(Color(0xFF24282C), Offset(r.left + 9 * u, y), Size(r.width - 18 * u, r.height * .40f), CornerRadius(4 * u)); drawRoundRect(rgb(pic.accent), Offset(r.left + 13 * u, y + 5 * u), Size((r.width - 26 * u) * ((k * 6 - 3.4f) / 1.5f).coerceIn(.06f, 1f), 4 * u), CornerRadius(2 * u)) }
                part(4) { q -> val rr = Rect(r.left + (1 - q) * size.width, r.top, r.right + (1 - q) * size.width, r.bottom); with(PhoneArt) { front(s, pic.body, rr, pic.wall, rgb(pic.accent), face = k > .92f) } }
            }
            Column(pad.padding(top = 14.dp)) { AnimatedContent(steps[st], label = "s") { Txt(it, Ty.title) }; Spacer(Modifier.height(12.dp)); Bar(k, h = 10.dp); if (j != null) Txt("Ещё ${Fmt.dur((j.end - t).coerceAtLeast(0))}", c = p.dim, m = Modifier.padding(top = 10.dp)) }
        }
    }
}

class PresentView(val r: Ready, val pic: Pic, val feats: List<Pair<String, Double>>, val combo: String)

/** Презентация: выбрать фишки и тон, потом сцена с залом. */
@Composable
fun Present(id: Int) {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope(); val calm = LocalCalm.current
    val v = live(id, 30) { e -> val r = e.w.ready.firstOrNull { it.id == id }; if (r == null) Unit else PresentView(r, Pic(r.draft.spec, e.me!!.name, 0, e.me!!.look.wall, e.me!!.color), Studio.features(e, r.draft).sortedByDescending { it.second }, r.combo) }
    var keep by remember { mutableStateOf<PresentView?>(null) }; if (v is PresentView) keep = v; val x = keep
    var tone by rememberSaveable { mutableIntStateOf(2) }; var sel by rememberSaveable { mutableStateOf(listOf<String>()) }; var show by rememberSaveable { mutableStateOf(false) }; var clap by rememberSaveable { mutableIntStateOf(0) }; var date by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(x != null) { if (x != null && sel.isEmpty()) sel = x.feats.take(3).map { it.first } }
    if (x == null) { Page("Презентация") { item { if (v is Unit) Empty("phone", "Телефон уже показали", "Он в магазинах. Загляни на его страницу.") else Wait() } }; return }
    if (x.r.at > 0 && !show) { Page(x.r.draft.name, main = { MainButton("Начать продажи сейчас") { sc.launch { val m = core.act { e -> e.w.ready.firstOrNull { it.id == id }?.let { Studio.launch(e, it, it.draft.highlights, it.draft.tone).id } ?: -1 }; if (m >= 0) nav.swap("scores", m) else nav.home() } } }) { item { Box(Modifier.fillMaxWidth().height(360.dp), Alignment.Center) { Thumb(x.pic, 330.dp) }; Column(pad) { Txt("Старт продаж ${dayText(x.r.at.toDouble() / DAY)}", Ty.title); Txt("Телефон уже показали. Люди записываются в очередь, магазины готовят витрины.", c = p.dim, m = Modifier.padding(top = 6.dp)) } } }; return }
    if (show) { StageShow(x, sel, clap, tone) { sc.launch { val m = core.act { e -> e.w.ready.firstOrNull { it.id == id }?.let { Studio.announce(e, it, sel, tone, listOf(0, 7, 30)[date])?.id ?: -2 } ?: -1 }; if (m >= 0) nav.swap("scores", m) else { if (m == -2) say("Старт продаж назначен"); nav.home() } } }; return }
    Page("Презентация", x.r.draft.name, main = { MainButton("На сцену", ico = "play", enabled = sel.size in 3..5) { sc.launch { clap = core.read { e -> Studio.applause(e, x.r.draft.copy(highlights = sel, tone = tone)) }; show = true } } }) {
        item { Box(Modifier.fillMaxWidth().height(250.dp).background(p.stage), Alignment.Center) { Thumb(x.pic, if (x.pic.spec.w > 100) 170.dp else 226.dp) } }
        if (x.combo.isNotEmpty()) item { Row(pad.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) { Icon("bulb", c = p.accent); Spacer(Modifier.width(10.dp)); Txt("Новый рецепт в заметках: «${x.combo}»", Ty.head) } }
        item { Section("О чём расскажем"); Txt("Выбери от трёх до пяти. Зал любит то, чего нет у других за эти деньги.", Ty.small, p.dim, pad.padding(bottom = 10.dp)); FlowRow(pad, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for ((n, k) in x.feats) Chip(n, n in sel, ico = if (k > 5) "star" else null) { sel = if (n in sel) sel - n else if (sel.size < 5) sel + n else sel.drop(1) + n } } }
        item { Section("Как говорим"); Seg(Studio.tones, tone, pad) { tone = it } }
        item { Section("Старт продаж"); Seg(listOf("Сразу", "Через неделю", "Через месяц"), date, pad) { date = it }; Txt(listOf("Телефон появится в магазинах после презентации.", "Интерес успеет подрасти, очереди будут длиннее.", "Больше предзаказов, но конкуренты могут успеть раньше.")[date], Ty.small, p.dim, pad.padding(top = 8.dp)) }
    }
}

/** Сцена: свет, телефон, фишки по очереди и зал, который хлопает. */
@Composable
private fun StageShow(x: PresentView, sel: List<String>, clap: Int, tone: Int, done: () -> Unit) {
    val calm = LocalCalm.current; val t = remember { Animatable(0f) }; val total = sel.size + 2f; var end by remember { mutableStateOf(false) }; val a = rgb(x.pic.accent); val good = x.feats.toMap()
    LaunchedEffect(Unit) { core.sound.play(Sfx.WHOOSH); launch { t.animateTo(total, tween(if (calm) 400 else (total * 1500).toInt(), easing = LinearEasing)) }; for (i in sel.indices) { delay(if (calm) 60 else 1500); core.sound.play(if ((good[sel[i]] ?: 0.0) > 3) Sfx.CLAP else Sfx.TICK) }; delay(if (calm) 60 else 1600); core.sound.play(if (clap >= 60) Sfx.WIN else Sfx.POP); end = true }
    androidx.activity.compose.BackHandler { end = true }
    val i = (t.value - 1).toInt().coerceIn(-1, sel.lastIndex); val pulse = if (calm) 0f else rememberInfiniteTransition(label = "c").animateFloat(0f, 6.283f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "c").value
    Box(Modifier.fillMaxSize().background(Color(0xFF07090B)).tap(null, scale = 1f) { end = true }) {
        Canvas(Modifier.fillMaxSize()) {
            val f = size.height * .70f
            for (k in -1..1) { val top = Offset(center.x + k * size.width * .42f, 0f); val q = Path().apply { moveTo(top.x - 14, 0f); lineTo(top.x + 14, 0f); lineTo(center.x + size.width * .34f, f); lineTo(center.x - size.width * .34f, f); close() }; drawPath(q, Brush.verticalGradient(listOf(mix(a, Color.White, .4f).copy(alpha = .30f), a.copy(alpha = .03f)), 0f, f)) }
            drawOval(Brush.radialGradient(listOf(mix(a, Color.White, .3f).copy(alpha = .55f), Color.Transparent), Offset(center.x, f), size.width * .46f), Offset(center.x - size.width * .46f, f - 26.dp.toPx()), Size(size.width * .92f, 52.dp.toPx()))
            val rise = (t.value).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) }; val turn = cos(t.value * 1.15f); val r0 = PhoneArt.fitRect(x.pic.spec, Size(size.width * .8f, size.height * .42f)); val hh = r0.height; val r = Rect(center.x - r0.width / 2, f - hh * rise, center.x + r0.width / 2, f - hh * rise + hh)
            clipRect(0f, 0f, size.width, f + 4.dp.toPx()) { withTransform({ scale(kotlin.math.abs(turn).coerceAtLeast(.12f), 1f, Offset(center.x, f)) }) { with(PhoneArt) { if (turn > 0) back(x.pic.spec, x.pic.body, x.pic.brand, r) else front(x.pic.spec, x.pic.body, r, x.pic.wall, a) } } }
            // Зал: головы и руки, чем лучше приём, тем выше руки
            val hype = (clap / 100f) * if (i >= 0) 1f else .25f
            for (row in 0..3) { val y = size.height * (.80f + row * .062f); val n = 9 + row; val g = size.width / n; val c = mix(Color(0xFF1A2126), Color(0xFF050607), row / 4f); for (k in -1..n) { val cx = g * (k + if (row % 2 == 0) .5f else 0f); val s = g * .24f; val u = Rnd.u(9L, row.toLong(), k.toLong()).toFloat(); val jump = sin(pulse + u * 6.28f) * 4.dp.toPx() * hype; drawCircle(c, s, Offset(cx, y + jump)); drawRoundRect(c, Offset(cx - s * 1.5f, y + s * .9f + jump), Size(s * 3f, size.height * .12f), CornerRadius(s * 1.2f))
                if (u < hype * 1.05f) { val up = y - s * (1.2f + 1.3f * hype) + jump; drawLine(c, Offset(cx - s * 1.3f, y + s * 1.2f + jump), Offset(cx - s * (.35f + .3f * kotlin.math.abs(sin(pulse))), up), s * .5f, StrokeCap.Round); drawLine(c, Offset(cx + s * 1.3f, y + s * 1.2f + jump), Offset(cx + s * (.35f + .3f * kotlin.math.abs(sin(pulse))), up), s * .5f, StrokeCap.Round) }
                if (!calm && u > .93f && sin(pulse * 1.0f + u * 60) > .97f) drawCircle(Color.White.copy(alpha = .8f), s * .9f, Offset(cx, y - s)) } }
        }
        Column(Modifier.statusBarsPadding().padding(top = 34.dp).fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(x.pic.brand, Ty.brand, Color.White.copy(alpha = .7f)); AnimatedContent(if (end) x.r.draft.name else if (i < 0) x.r.draft.name else sel[i], transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith fadeOut() }, label = "f") { Txt(it, Ty.big, Color.White, Modifier.padding(top = 8.dp), align = TextAlign.Center) }
        }
        AnimatedVisibility(end, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it }) {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF207090B), Color(0xFF07090B)))).padding(24.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(50.dp)); Txt(if (clap >= 80) "Зал встал" else if (clap >= 62) "Долгие аплодисменты" else if (clap >= 45) "Вежливо похлопали" else "В зале тишина", Ty.big, Color.White, align = TextAlign.Center)
                Txt("Приём $clap из 100. ${if (clap >= 62) "Предзаказов будет много." else if (clap >= 45) "Присматриваются к цене." else "Телефону придётся убеждать обзорами."}", Ty.body, Color.White.copy(alpha = .75f), Modifier.padding(top = 6.dp, bottom = 20.dp), align = TextAlign.Center); MainButton("Начать продажи", c = Color.White, on = Color(0xFF0B0E10)) { done() }
            }
        }
    }
}

/** Оценки прессы приходят одна за другой, рядом живой старт продаж. */
@Composable
fun Scores(id: Int) {
    val nav = nav; val p = pal; class V(val m: ModelView, val list: List<PressScore>, val pre: Long, val total: Int, val rank: Int, val family: List<Triple<Int, String, Int>>)
    val v = live(id, 1) { e -> modelView(e, id)?.let { m -> V(m, e.w.models[id].pressBy.toList(), e.w.models[id].preorders, 7, e.w.models.filter { it.brand == m.brandId && it.press > 0 && !it.old }.count { it.press > m.press } + 1, e.w.models.filter { it.brand == m.brandId && it.release == m.release && it.id != id && it.byPlayer }.map { Triple(it.id, it.name, it.press) }) } }
    LaunchedEffect(v?.list?.size) { if ((v?.list?.size ?: 0) > 0) core.sound.play(if (v!!.list.size == v.total) (if (v.m.press >= 75) Sfx.WIN else Sfx.GOOD) else Sfx.SCORE) }
    Page("Старт продаж", v?.m?.name, main = { MainButton("На главный экран") { nav.home() } }) {
        if (v == null) { item { Wait() }; return@Page }
        item { Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg))).padding(20.dp), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Thumb(v.m.pics[0], if (v.m.pics[0].spec.w > 100) 150.dp else 220.dp); Column(horizontalAlignment = Alignment.CenterHorizontally) { val s = if (v.list.isEmpty()) 0 else if (v.m.press > 0) v.m.press else v.list.map { it.score }.average().roundToInt(); if (s > 0) Score(s, 130.dp) else Box(Modifier.size(130.dp), Alignment.Center) { Wait() }; Txt(if (v.list.size < v.total) "Обзоры: ${v.list.size} из ${v.total}" else if (s >= 85) "Пресса в восторге" else if (s >= 75) "Советуют покупать" else if (s >= 62) "Хорош, но не для всех" else "Советуют подождать", Ty.small, p.dim, Modifier.padding(top = 6.dp).widthIn(max = 150.dp), align = TextAlign.Center) } } }
        item { Column(pad.padding(top = 10.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Pulse(); Spacer(Modifier.width(8.dp)); Txt("Продано с начала", Ty.small, p.dim) }; Running(v.m.sold); if (v.pre > 0) Txt("Из них ${Fmt.short(v.pre)} ждали с предзаказа", Ty.small, p.dim) } }
        items(v.list.size, key = { v.list[it].outlet }) { i -> val s = v.list[i]; Row(pad.padding(vertical = 9.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) { Txt("${s.score}", Ty.big, if (s.score >= 80) p.good else if (s.score >= 60) p.ink else p.bad, Modifier.width(66.dp)); Column(Modifier.weight(1f)) { Txt(s.outlet, Ty.head); Txt("«${s.quote}»", Ty.small, p.dim) } } }
        if (v.list.size >= v.total) item { Section("Что понравилось и что нет"); Column(pad) { for (x in v.m.good.take(3)) Reason(x, true); for (x in v.m.bad.take(3)) Reason(x, false); if (v.rank == 1 && v.m.press > 0) Txt("Лучшая оценка в истории марки", Ty.head, p.accent, Modifier.padding(top = 10.dp)) } }
        if (v.family.isNotEmpty()) item { Section("Вместе с ним вышли"); Column(pad) { for ((i, n, s) in v.family) Line(n, if (s > 0) "Пресса $s" else "Обзоры ещё пишут", ico = "phone", onClick = { nav.go("model", i) }) } }
        item { Column(pad.padding(top = 12.dp)) { Line("Страница телефона", "Продажи, поломки и отзывы", ico = "chart", onClick = { nav.go("model", id) }) } }
    }
}
