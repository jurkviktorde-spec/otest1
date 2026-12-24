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

fun moduleIcon(i: Int) = if (i in Catalog.modules.indices) Catalog.modules[i].id else "update"
/** Просьба или отзыв: номер модуля меньше 0 значит «вообще». */
data class RevRow(val r: Review, val model: String, val pic: Pic, val shell: String)

/** Большая новость с нарисованной иллюстрацией. */
@Composable
fun NewsHero(n: News, pic: Pic?, m: Modifier = Modifier, big: Boolean = false, onClick: () -> Unit) {
    Column(m.fillMaxWidth().tap(scale = .985f, onClick = onClick)) {
        NewsArt(n, pic, Modifier.fillMaxWidth().height(if (big) 230.dp else 168.dp).clip(RoundedCornerShape(26.dp)))
        Txt("${News0.rubrics[News0.rubric(n.kind)]} · ${n.outlet.ifEmpty { "Лента" }} · ${whenText(n.t)}", Ty.small, pal.dim, Modifier.padding(top = 12.dp), 1); Txt(n.title, Ty.title, m = Modifier.padding(top = 3.dp)); Txt(n.text, c = pal.dim, m = Modifier.padding(top = 4.dp), lines = if (big) Int.MAX_VALUE else 2)
    }
}

/** Иллюстрация следует из рубрики: телефон, график, трещина, молния. */
@Composable
fun NewsArt(n: News, pic: Pic?, m: Modifier) {
    val p = pal; val a = p.series; val c = a[Math.floorMod(n.id * 7 + n.kind.hashCode(), a.size)]; val rub = News0.rubric(n.kind)
    Canvas(m.semantics { contentDescription = "Иллюстрация к новости" }) {
        val dark = mix(c, Color(0xFF0C1012), .62f); drawRect(Brush.linearGradient(listOf(mix(c, dark, .25f), dark), Offset.Zero, Offset(size.width, size.height)))
        val u = size.height / 100f; val h = n.id
        when (rub) {
            4 -> { val up = n.kind !in setOf("flop", "drop", "fall"); val q = Path(); for (i in 0..14) { val x = size.width * i / 14; val v = (if (up) i / 14f else 1 - i / 14f) * .55f + Rnd.u(h.toLong(), i.toLong()).toFloat() * .16f; val y = size.height * (.86f - v); if (i == 0) q.moveTo(x, y) else q.lineTo(x, y) }; val area = Path().apply { addPath(q); lineTo(size.width, size.height); lineTo(0f, size.height); close() }; drawPath(area, Color.White.copy(alpha = .12f)); drawPath(q, Color.White.copy(alpha = .85f), style = Stroke(2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            2 -> for (i in 0..5) drawArc(Color.White.copy(alpha = .10f + .05f * i), -90f + i * 24, 210f + i * 14, false, Offset(size.width * .72f - (62 - i * 9) * u, size.height * .5f - (62 - i * 9) * u), Size((124 - i * 18) * u, (124 - i * 18) * u), style = Stroke(3.2f * u, cap = StrokeCap.Round))
            5 -> { for (i in 0..8) { val x = size.width * (i + .3f) / 9; val hh = (22 + Math.floorMod(h * (i + 3) * 31, 46)) * u; drawRect(Color.Black.copy(alpha = .26f), Offset(x - size.width / 18, size.height - hh), Size(size.width / 9.6f, hh)) }; drawCircle(Color.White.copy(alpha = .20f), 24 * u, Offset(size.width * .8f, 34 * u)) }
            else -> for (i in 0..3) drawCircle(Color.White.copy(alpha = .05f), (36 + i * 26) * u, Offset(size.width * (if (h % 2 == 0) .72f else .3f), size.height * .55f))
        }
        if (pic != null) { val hh = size.height * 1.28f; val ww = hh * pic.spec.w / pic.spec.h; val cx = size.width * (if (rub == 3) .5f else if (h % 2 == 0) .72f else .30f); val r = Rect(cx - ww / 2, size.height * .14f, cx + ww / 2, size.height * .14f + hh); rotate(if (h % 2 == 0) 9f else -9f, r.center) { with(PhoneArt) { shadow(r, u * .8f); if (rub == 3 || h % 3 == 0) front(pic.spec, pic.body, r, pic.wall, rgb(pic.accent)) else back(pic.spec, pic.body, pic.brand, r) }; if (rub == 3) FaultFx.draw(this, if (n.kind == "badupdate") "badupd" else "crack", PhoneArt.screen(pic.spec, r), .3f, h) } }
        else icon(when (rub) { 1 -> "phone"; 2 -> "update"; 3 -> "wrench"; 4 -> "chart"; else -> when (n.kind) { "off_own", "off_foreign", "back_on" -> "off"; "lawsuit", "ban" -> "info"; "wipe" -> "wipe"; "lock" -> "lock"; "new_brand", "revive" -> "star"; "boss" -> "contacts"; else -> "globe" } }, Color.White, size.width * .22f - 26 * u, size.height / 2 - 26 * u, 52 * u, 1.1f)
    }
}

@Composable
fun ReviewRow(r: Review, model: String, pic: Pic?, m: Modifier = Modifier, onClick: () -> Unit) {
    val p = pal
    Column(m.fillMaxWidth().tap(scale = .985f, onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (pic != null) { Thumb(pic, 46.dp); Spacer(Modifier.width(11.dp)) }
            Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Stars(r.stars.toFloat(), s = 14.dp); if (r.was > 0) Txt("было ${r.was}", Ty.tiny, p.good, Modifier.padding(start = 8.dp)) }; Txt("${r.author} · ${Catalog.countries[r.country].name}", Ty.small, p.dim, lines = 1) }; Txt(whenText(r.t), Ty.tiny, p.faint) }
        Txt(r.text, m = Modifier.padding(top = 7.dp)); Txt("$model, у владельца ${Press.monthsText(r.months)}", Ty.small, p.faint, Modifier.padding(top = 4.dp))
        if (r.reply.isNotEmpty()) Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) { Icon("msg", c = p.accent, s = 15.dp); Txt("Ты: ${r.reply}", Ty.small, p.accent, Modifier.padding(start = 7.dp)) }
    }
}

private class RevView(val list: List<RevRow>, val stars: Double, val hist: List<Double>, val good: List<Triple<String, Double, Int>>, val bad: List<Triple<String, Double, Int>>, val wishes: List<Wish>, val name: String, val mine: Boolean)

@Composable
fun Reviews(model: Int) {
    val nav = nav; val p = pal; val sh = sheets; var kind by rememberSaveable { mutableIntStateOf(0) }
    val v = live(model to kind, 2) { e -> val w = e.w; val b = if (model >= 0) w.brands[w.models[model].brand] else e.me!!; val all = w.reviews.filter { it.brand == b.id && (model < 0 || it.model == model) }; val l = all.filter { when (kind) { 1 -> it.module < 0 && it.ver < 0; 2 -> it.ver >= 0; 3 -> it.module >= 0; 4 -> it.stars <= 2; 5 -> it.fault >= 0; else -> true } }.sortedByDescending { it.t }.take(80); val (g, bd) = Game.topics(e, b.id, model)
        val ms = w.models.filter { it.brand == b.id && (model < 0 || it.id == model) && e.active(it.id) > 0 }; val n = ms.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0)
        RevView(l.map { RevRow(it, w.models[it.model].name, picOf(b, w.models[it.model]), if (it.ver >= 0) w.vers[it.ver].shell else "") }, ms.sumOf { it.stars * e.active(it.id) } / n, List(5) { s -> all.count { it.stars == 5 - s } / all.size.coerceAtLeast(1).toDouble() }, g, bd, if (b.id == w.player) Press.wishes(e) else emptyList(), if (model >= 0) w.models[model].name else b.name, b.id == w.player) }
    Page("Отзывы", v?.name, main = if (v?.wishes?.isNotEmpty() == true) ({ MainButton("Чего хотят люди", ico = "bulb") { nav.go("wishes") } }) else null) {
        if (v == null) { item { Wait() }; return@Page }
        item { Row(pad, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.width(132.dp)) { Txt(Fmt.num(v.stars, 1), Ty.giant); Stars(v.stars.toFloat(), s = 18.dp) }; Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { v.hist.forEachIndexed { i, x -> Row(verticalAlignment = Alignment.CenterVertically) { Txt("${5 - i}", Ty.tiny, p.dim, Modifier.width(14.dp)); Bar(x.toFloat(), Color(0xFFF2A81D), h = 7.dp) } } } } }
        item { Column(pad.padding(top = 22.dp)) {
            if (v.good.isNotEmpty()) { Txt("За что хвалят", Ty.head); for ((n, x, _) in v.good.filter { it.second > .02 }) Topic(n, x, p.good) }
            if (v.bad.isNotEmpty()) { Txt("На что жалуются", Ty.head, m = Modifier.padding(top = 18.dp)); for ((n, x, f) in v.bad) Topic(n, x, p.bad, if (v.mine) "Исправить" else null) { if (f >= 0) nav.go("fault", f / 100, f % 100) else nav.go("compose", Catalog.modules.firstOrNull { it.name == n }?.i ?: -1) } }
        } }
        item { Spacer(Modifier.height(18.dp)); Chips(listOf("Все", "Телефон", "Система", "Приложения", "Недовольные", "Сломалось"), kind) { kind = it }; Spacer(Modifier.height(8.dp)) }
        if (v.list.isEmpty()) item { Empty("msg", "Пока тихо", "Отзывы появятся, когда люди поживут с телефоном.") }
        items(v.list.size, key = { v.list[it].r.id }) { i -> val x = v.list[i]; Column(pad.animateItem()) { ReviewRow(x.r, if (x.shell.isNotEmpty()) "${x.model}, ${x.shell}" else x.model, x.pic, Modifier.padding(vertical = 14.dp)) { sh.show { ReviewSheet(x, v.mine) } }; Rule() } }
    }
}
@Composable
private fun Topic(n: String, x: Double, c: Color, fix: String? = null, onFix: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Txt(n, m = Modifier.weight(1f), lines = 1); Bar(x.toFloat(), c, Modifier.width(76.dp), 7.dp); Txt(Fmt.pct(x, 0), Ty.small, pal.dim, Modifier.width(46.dp), align = TextAlign.End); if (fix != null) Txt(fix, Ty.small.copy(fontWeight = Ty.head.fontWeight), pal.accent, Modifier.tap(onClick = onFix).padding(8.dp), 1) }

@Composable
private fun ColumnScope.ReviewSheet(x: RevRow, mine: Boolean) {
    val r = x.r; val sh = sheets; val nav = nav; val p = pal
    Row(verticalAlignment = Alignment.CenterVertically) { ReviewScene(x); Spacer(Modifier.width(16.dp)); Column { Stars(r.stars.toFloat(), s = 18.dp); Txt(r.author, Ty.title); Txt("${Catalog.countries[r.country].name}, ${x.model}", Ty.small, p.dim) } }
    Txt(r.text, Ty.head, m = Modifier.padding(vertical = 14.dp)); if (r.fault >= 0) Txt("Причина: ${Fmt.lower(Catalog.faults[r.fault].name)}", Ty.small, p.dim, Modifier.padding(bottom = 10.dp))
    if (mine && r.reply.isEmpty()) { for ((t, k) in Game.replies) { if (k == 0 && r.stars < 3) continue; if (k == 1 && r.stars > 3) continue; if (k == 2 && r.fault < 0) continue; Soft(t, Modifier.fillMaxWidth().padding(bottom = 8.dp), if (k == 2) "swap" else "msg") { core.go { e -> Game.reply(e, r.id, k) }; core.sound.play(Sfx.GOOD); sh.hide() } } } else if (r.reply.isNotEmpty()) Txt("Ты: ${r.reply}", c = p.accent, m = Modifier.padding(bottom = 10.dp))
    if (r.device.isNotEmpty()) MainButton("Открыть этот телефон", ico = "phone") { sh.hide(); nav.go("device", s = r.device) }
    if (r.fault >= 0 && mine) { Spacer(Modifier.height(8.dp)); Soft("Разобраться с поломкой", Modifier.fillMaxWidth(), "wrench") { sh.hide(); nav.go("fault", r.model, r.fault) } }
}
/** Фото к отзыву: телефон с той самой проблемой. */
@Composable
private fun ReviewScene(x: RevRow) = Canvas(Modifier.size(92.dp, 124.dp).clip(RoundedCornerShape(20.dp)).background(pal.stage)) { val r = PhoneArt.fitRect(x.pic.spec, size, 9.dp.toPx()); with(PhoneArt) { front(x.pic.spec, x.pic.body, r, x.pic.wall, rgb(x.pic.accent)) }; if (x.r.fault >= 0) FaultFx.draw(this, Catalog.faults[x.r.fault].fx, PhoneArt.screen(x.pic.spec, r), .3f, x.r.id) }

/** Просьбы людей. Любую можно взять в обновление одним нажатием. */
@Composable
fun Wishes() {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope(); val l = live(Unit, 3) { Press.wishes(it) }
    Page("Чего хотят люди", "Собрано из отзывов", main = if (!l.isNullOrEmpty()) ({ MainButton("Взять главное в обновление", ico = "update") { nav.go("compose", l[0].module) } }) else null) {
        if (l == null) item { Wait() } else if (l.isEmpty()) item { Empty("heart", "Все просьбы выполнены", "Новые появятся в отзывах.") }
        else items(l.size, key = { l[it].module }) { i -> val x = l[i]; Column(pad.animateItem()) { Row(Modifier.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(moduleIcon(x.module), c = p.accent, s = 26.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Txt(x.text, Ty.head); Txt("Просят: ${Fmt.short(x.votes.toLong())}", Ty.small, p.dim); Bar((x.votes / l[0].votes).toFloat(), m = Modifier.padding(top = 6.dp), h = 5.dp) }; Spacer(Modifier.width(10.dp)); Soft("Взять") { nav.go("compose", x.module) } }; Rule() } }
    }
}

private class NewsRow(val n: News, val pic: Pic?)
@Composable
fun NewsPage() {
    val nav = nav; val p = pal; var rub by rememberSaveable { mutableIntStateOf(0) }; var mine by rememberSaveable { mutableStateOf(false) }
    val l = live(rub to mine, 5) { e -> val w = e.w; w.news.asReversed().filter { (rub == 0 || News0.rubric(it.kind) == rub) && (!mine || it.brand == w.player) }.take(90).map { NewsRow(it, w.models.getOrNull(it.model)?.let { m -> picOf(w.brands[m.brand], m) }) } }
    Page("Новости", actions = { IcoBtn("heart", if (mine) "Показать все" else "Только о моей марке", c = if (mine) p.accent else p.ink) { mine = !mine } }) {
        item { Chips(News0.rubrics, rub) { rub = it }; Spacer(Modifier.height(16.dp)) }
        if (l == null) { item { Wait() }; return@Page }
        if (l.isEmpty()) { item { Empty("news", "Здесь пока пусто", "Мир молодой. Новости появляются, когда что-то происходит.") }; return@Page }
        val top = l.take(12).firstOrNull { it.n.big } ?: l[0]
        item("top") { NewsHero(top.n, top.pic, pad, true) { nav.go("article", top.n.id) }; Spacer(Modifier.height(12.dp)) }
        val rest = l.filter { it !== top }
        items(rest.size, key = { rest[it].n.id }) { i -> val x = rest[i]; Row(pad.tap(scale = .985f) { nav.go("article", x.n.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt("${News0.rubrics[News0.rubric(x.n.kind)]} · ${whenText(x.n.t)}", Ty.tiny, p.dim); Txt(x.n.title, Ty.head, lines = 3); Txt(x.n.text, Ty.small, p.dim, lines = 2) }; Spacer(Modifier.width(14.dp)); NewsArt(x.n, x.pic, Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))) } }
    }
}

private class ArticleView(val n: News, val pic: Pic?, val brand: String, val model: String, val pts: List<Pair<Double, Double>>, val ev: Int, val mine: Boolean)
@Composable
fun Article(id: Int) {
    val nav = nav; val p = pal
    val v = live(id, 30) { e -> val w = e.w; val n = w.news.firstOrNull { it.id == id } ?: return@live Unit; val m = w.models.getOrNull(n.model); ArticleView(n, m?.let { picOf(w.brands[it.brand], it) }, w.brands.getOrNull(n.brand)?.name ?: "", m?.name ?: "", if (m != null) salesPoints(e, "m${m.id}", 3) else if (n.brand >= 0) salesPoints(e, "b${n.brand}", 3) else salesPoints(e, "all", 3), w.events.firstOrNull { it.id == n.event }?.id ?: -1, n.brand == w.player) }
    val x = v as? ArticleView
    Page("", main = x?.let { a -> { if (a.ev >= 0 && a.mine) MainButton("Что будем делать", ico = "flag") { nav.go("event", a.ev) } else if (a.n.model >= 0) MainButton("Открыть ${a.model}", ico = "phone") { nav.go("model", a.n.model) } else if (News0.rubric(a.n.kind) == 2) MainButton("Системы и версии", ico = "update") { nav.go("stats", 2) } else MainButton("Рынок сейчас", ico = "chart") { nav.go("stats", 0) } } }) {
        if (x == null) { item { if (v is Unit) Empty("news", "Новость ушла в архив", "Лента хранит последние события.") else Wait() }; return@Page }
        item { NewsArt(x.n, x.pic, Modifier.fillMaxWidth().height(280.dp)); Column(pad.padding(top = 20.dp)) { Txt("${News0.rubrics[News0.rubric(x.n.kind)]} · ${x.n.outlet.ifEmpty { "Лента" }} · ${whenText(x.n.t)}", Ty.small, p.dim); Txt(x.n.title, Ty.big, m = Modifier.padding(top = 8.dp)); Txt(x.n.text, Ty.head.copy(fontWeight = Ty.body.fontWeight), m = Modifier.padding(top = 14.dp)) } }
        if (x.pts.size > 1) item { Column(pad.padding(top = 26.dp)) { Txt("Продажи ${x.model.ifEmpty { x.brand.ifEmpty { "в мире" } }} за 30 дней", Ty.head); Chart(listOf(Ser("", p.accent, x.pts)), Plot.AREA, Modifier.padding(top = 8.dp), fmt = { Fmt.short(it) }, x = ::dayText) } }
    }
}

private class EventView(val ev: Event, val pic: Pic?, val hints: List<String>, val mine: Boolean, val place: String)
@Composable
fun EventPage(id: Int) {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope()
    val v = live(id, 5) { e -> val x = e.w.events.firstOrNull { it.id == id } ?: return@live Unit; EventView(x, e.w.models.getOrNull(x.model)?.let { picOf(e.w.brands[it.brand], it) }, x.effects.map { f -> f.split(',').map { Events.hint(it) }.filter { it.isNotEmpty() }.distinct().joinToString(", ") }, x.brand == e.w.player, Catalog.countries.getOrNull(x.country)?.name ?: "") } ; val x = v as? EventView
    Page(if (x?.ev?.chosen ?: -1 >= 0) "Решение принято" else "Нужно решение", x?.place?.ifEmpty { null }) {
        if (x == null) { item { if (v is Unit) Empty("flag", "Всё уже позади", "Эта история завершилась.") else Wait() }; return@Page }
        item { NewsArt(News(x.ev.id, x.ev.t, if (x.pic != null) "defect" else "event", "", ""), x.pic, Modifier.fillMaxWidth().height(230.dp)); Column(pad.padding(top = 18.dp)) { Txt(x.ev.title, Ty.big); Txt(x.ev.text, Ty.head.copy(fontWeight = Ty.body.fontWeight), m = Modifier.padding(top = 10.dp)) } }
        if (x.ev.chosen >= 0) item { Column(pad.padding(top = 22.dp)) { Tag(x.ev.options[x.ev.chosen]); Txt(x.ev.outcome.ifEmpty { x.ev.results[x.ev.chosen] }, Ty.head, m = Modifier.padding(top = 10.dp)) } }
        else if (x.mine) { item { Txt("Если не решить, помощники выберут самый бережный вариант через ${Fmt.dur((x.ev.decideBy - core.now()).coerceAtLeast(0))}.", Ty.small, p.dim, pad.padding(top = 16.dp)) }
            items(x.ev.options.size) { i -> Row(pad.padding(top = 10.dp).tap(Sfx.GOOD) { sc.launch { core.act { e -> Events.choose(e, id, i) } } }.clip(RoundedCornerShape(24.dp)).background(p.sheet).padding(18.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(x.ev.options[i], Ty.head); if (x.hints[i].isNotEmpty()) Txt(x.hints[i], Ty.small, p.dim) }; Icon("next", c = p.accent, s = 20.dp) } } }
    }
}

@Composable
fun Notices() {
    val nav = nav; val p = pal; val l = live(Unit, 5) { it.w.notices.toList().asReversed() }; val seen = remember { mutableLongStateOf(0) }
    LaunchedEffect(Unit) { seen.longValue = core.read { it.w.noticed }; core.go { it.w.noticed = it.w.t } }
    Page("Уведомления", actions = { IcoBtn("gear", "Настроить") { nav.go("settings") } }) {
        if (l == null) item { Wait() } else if (l.isEmpty()) item { Empty("bell", "Всё спокойно", "Здесь появятся рекорды, проблемы и ответы мира на твои решения.") }
        else items(l.size, key = { l[it].id }) { i -> val n = l[i]; Column(pad) { Line(n.title.removePrefix("🔴 "), "${n.text} ${Fmt.cap(whenText(n.t))}.", ico = noticeIcon(n.kind), tint = if (n.level >= 3) p.bad else if (n.t > seen.longValue) p.accent else p.dim, onClick = if (n.action.isEmpty()) null else ({ follow(nav, n.action, n.arg) })); Rule() } }
    }
}
