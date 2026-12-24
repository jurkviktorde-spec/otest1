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

private class UpdView(val brand: String, val vers: List<Triple<Int, String, Double>>, val jobs: List<HomeJob>, val rolls: List<RollRow>, val bugs: List<BugRow>, val wish: List<Wish>, val pic: Pic?, val latest: OsVer, val owners: Long, val pressed: List<Int>)
private class RollRow(val id: Int, val title: String, val done: Long, val total: Long, val state: Int, val t: Long, val kind: String, val bad: Boolean)
private class BugRow(val model: Int, val fault: Int, val name: String, val phones: Long, val where: String, val fixing: Boolean)

/** Обновления: что стоит на телефонах, что раздаётся, что пора починить. */
@Composable
fun Updates() {
    val nav = nav; val p = pal
    val v = live(Unit, 1) { e -> val w = e.w; val b = e.me!!; val by = HashMap<Int, Double>(); var n = 0.0
        for (m in w.models) if (m.brand == b.id) for (i in w.installs[m.id].orEmpty()) { val c = i.cnt.sum().toDouble(); by.merge(i.ver, c) { x, y -> x + y }; n += c }
        val bugs = w.models.filter { it.brand == b.id && it.bugs.isNotEmpty() }.flatMap { m -> m.bugs.filter { it.share > .01 }.map { m to w.bugs[it.bug] } }.groupBy { it.second.id }.map { (_, l) -> val g = l[0].second; val m = l.maxByOrNull { e.active(it.first.id) }!!.first; BugRow(m.id, g.fault, Catalog.faults[g.fault].name, l.sumOf { (x, _) -> Faults.stock(x, g.fault, w.t) }.toLong(), if (l.size > 1) "${l.size} ${Fmt.plural(l.size.toLong(), "модель", "модели", "моделей")}" else m.name, w.jobs.any { j -> j.upd?.fixes?.contains(g.id) == true } || w.rollouts.any { r -> r.state == 0 && g.id in r.fixes }) }.filter { it.phones > 50 }.sortedByDescending { it.phones }.take(4)
        UpdView(b.name, by.entries.sortedByDescending { w.vers[it.key].let { v -> v.major * 100 + v.minor } }.map { Triple(it.key, w.vers[it.key].shell, it.value / n.coerceAtLeast(1.0)) }, w.jobs.filter { it.brand == b.id && it.kind != "phone" }.map { HomeJob(it.id, it.title, it.start, it.end, false) }, w.rollouts.filter { it.brand == b.id && it.total > 1 }.asReversed().take(30).map { RollRow(it.id, it.title, Software.doneNow(it, w.t), it.total, it.state, it.start, it.kind, it.newBugs.isNotEmpty() && w.bugs[it.newBugs[0]].known) }, bugs, Press.wishes(e).take(2), w.models.filter { it.brand == b.id && it.onSale }.maxByOrNull { it.release }?.let { picOf(b, it) }, Software.latest(w, b.id), n.toLong(), emptyList()) }
    Page("Обновления", v?.brand, main = { MainButton("Выпустить обновление", ico = "update") { nav.go("compose") } }) {
        if (v == null) { item { Wait() }; return@Page }
        item { Row(pad.tap(scale = .985f) { nav.go("os", v.latest.id) }, verticalAlignment = Alignment.CenterVertically) { if (v.pic != null) Thumb(v.pic, 132.dp, face = true); Column(Modifier.padding(start = 18.dp)) { Txt("Последняя система", Ty.small, p.dim); Txt(v.latest.shell, Ty.big); val s = v.vers.firstOrNull { it.first == v.latest.id }?.third ?: 0.0; Txt("стоит на ${Fmt.pct(s, 0)} телефонов", c = p.dim); if (v.latest.press > 0) Txt("пресса ${v.latest.press} из 100", c = p.dim) } } }
        if (v.owners > 0) item { Column(pad.padding(top = 18.dp)) { ShareStrip(v.vers.take(6).mapIndexed { i, x -> Triple(x.second, x.third, p.series[i % p.series.size]) }) } }
        if (v.jobs.isNotEmpty()) item { Column(pad.padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { for (j in v.jobs) JobRow(j) { nav.go("rollout", j.id) } } }
        if (v.bugs.isNotEmpty()) item { Section("Пора починить"); for (g in v.bugs) Row(pad.tap(scale = .985f) { nav.go("fault", g.model, g.fault) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(faultIcon(Catalog.faults[g.fault]), c = p.bad); Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { Txt(g.name, Ty.head, lines = 1); Txt("${Fmt.short(g.phones)} телефонов, ${g.where}", Ty.small, p.dim, lines = 1) }; Txt(if (g.fixing) "Чиним" else "Исправить", Ty.small.copy(fontWeight = Ty.head.fontWeight), if (g.fixing) p.dim else p.accent) } }
        item { Section("Что ещё выпустить"); Column(pad) {
            Line("Новая версия системы", "Имя, новинки, новый облик", ico = "star", onClick = { nav.go("major") }); Rule(); Line("Обновление безопасности", "Свежая защита для всех", ico = "security", onClick = { nav.go("compose", s = "security") }); Rule(); Line("Облик системы", "Обои, иконки, цвет, часы", ico = "launcher", onClick = { nav.go("shell") }); Rule()
            Line("Приложения и функции", "У каждого своя версия", ico = "settings", onClick = { nav.go("module", -1) }); for (x in v.wish) { Rule(); Line(x.text, "Просят: ${Fmt.short(x.votes.toLong())}", ico = "bulb", onClick = { nav.go("compose", x.module) }) } } }
        if (v.rolls.isNotEmpty()) { item { Section("История выпусков") }; items(v.rolls.size, key = { v.rolls[it].id }) { i -> val r = v.rolls[i]; Column(pad.tap(scale = .985f) { nav.go("rollout", r.id) }.padding(vertical = 9.dp)) { Row { Txt(r.title, Ty.head, m = Modifier.weight(1f), lines = 2); Txt(when (r.state) { 0 -> "идёт"; 1 -> "пауза"; 3 -> "отозвано"; else -> whenText(r.t) }, Ty.small, if (r.state == 1 || r.state == 3) p.bad else p.dim, Modifier.padding(start = 8.dp)) }; Spacer(Modifier.height(7.dp)); Bar(r.done.toFloat() / r.total.coerceAtLeast(1), if (r.bad) p.bad else p.accent, h = 6.dp); Txt("${Fmt.short(r.done)} из ${Fmt.short(r.total)}", Ty.small, p.dim, Modifier.padding(top = 5.dp)) } } }
    }
}

private class CompView(val vers: IntArray, val models: List<Pair<Int, String>>, val oses: List<Pair<Int, String>>, val bugs: List<Pair<Int, Pair<Int, String>>>, val wishes: Set<Int>, val latest: String)
private val DraftUpd = androidx.compose.runtime.saveable.Saver<UpdateDraft, ByteArray>({ kotlinx.serialization.protobuf.ProtoBuf.encodeToByteArray(UpdateDraft.serializer(), it) }, { kotlinx.serialization.protobuf.ProtoBuf.decodeFromByteArray(UpdateDraft.serializer(), it) })
fun notesFor(mods: List<Int>, fixes: List<Pair<Int, String>>, seed: Int) = fixes.map { "Исправлено: ${Fmt.lower(it.second)}" } + mods.map { val n = Catalog.modules[it].notes; "${Catalog.modules[it].name}: ${Fmt.lower(n[Math.floorMod(seed + it, n.size)])}" }

/** Что улучшить, кому и как быстро. Одна кнопка «Выпустить». */
@Composable
fun Compose(module: Int, bug: Int, s: String) {
    val nav = nav; val p = pal; val sh = sheets; val sc = rememberCoroutineScope(); val seed = remember { (core.now() / 1000).toInt() }
    val v = live(Unit, 30) { e -> val w = e.w; val b = e.me!!; CompView(b.modVer, w.models.filter { it.brand == b.id && e.active(it.id) > 0 && Software.supported(it, w.t) }.sortedByDescending { it.release }.map { it.id to it.name }, w.models.filter { it.brand == b.id }.flatMap { m -> w.installs[m.id].orEmpty().filter { it.cnt.sum() > 0 }.map { it.ver } }.distinct().map { w.vers[it] }.sortedByDescending { it.major * 100 + it.minor }.map { it.id to it.shell }, w.models.filter { it.brand == b.id }.flatMap { m -> m.bugs.filter { it.share > .01 }.map { w.bugs[it.bug] } }.distinctBy { it.id }.map { it.id to (it.module to Catalog.faults[it.fault].name) }, Press.wishes(e).map { it.module }.toSet(), Software.latest(w, b.id).shell) }
    var d by rememberSaveable(stateSaver = DraftUpd) { mutableStateOf(UpdateDraft(kind = if (s == "security") "security" else "app", modules = if (s == "security") listOf(Catalog.moduleIdx.getValue("security")) else if (module >= 0) listOf(module) else emptyList(), tested = true, mode = 1)) }
    var own by rememberSaveable { mutableStateOf(false) }; var fnTab by rememberSaveable { mutableIntStateOf(if (module >= 22) 1 else 0) }; val sec = s == "security"
    val me = live("me", 60) { it.w.player }
    val picked = v?.bugs.orEmpty().filter { it.second.first in d.modules }; val t = d.target.copy(brand = me ?: -1)
    val cnt = live(t to "n", 5) { Software.count(it, t) } ?: 0L
    val notes = if (own) d.notes else (if (sec) listOf("Закрыты новые уязвимости", "Защита от поддельных приложений") else emptyList()) + notesFor(d.modules, picked.map { it.first to it.second.second }, seed)
    val full = d.copy(target = t, fixes = picked.map { it.first }, notes = notes, kind = if (sec) "security" else if (picked.isNotEmpty() && d.modules.size <= 2) "hot" else if (d.modules.size > 2) "feature" else if (d.modules.firstOrNull() ?: 0 >= 22) "fn" else "app")
    val risk = Software.risk(full)
    Page(if (sec) "Безопасность" else "Обновление", if (full.kind == "feature") "Выйдет как новая сборка после ${v?.latest ?: ""}" else null, main = { MainButton("Выпустить", ico = "update", enabled = v != null && d.modules.isNotEmpty() && cnt > 0) { sc.launch { val id = core.act { Studio.start(it, it.w.player, full).id }; nav.swap("rollout", id) } } }) {
        if (v == null) { item { Wait() }; return@Page }
        if (!sec) { item { Txt("Что улучшить", Ty.title, m = pad.padding(bottom = 10.dp)); Seg(listOf("Приложения", "Функции"), fnTab, pad) { fnTab = it }; Spacer(Modifier.height(12.dp)) }
            item(fnTab) { ModuleGrid(if (fnTab == 0) 0..21 else 22..Catalog.modules.lastIndex, d.modules, v.vers, v.bugs.map { it.second.first }.toSet(), v.wishes) { i -> d = d.copy(modules = if (i in d.modules) d.modules - i else d.modules + i) } } }
        item { Section("Кому"); val who = when { d.target.device.isNotEmpty() -> -1; d.target.beta -> 4; d.target.percent < 100 -> 5; d.target.model >= 0 -> 1; d.target.country >= 0 -> 2; d.target.ver >= 0 -> 3; else -> 0 }
            Chips(listOf("Всем", "Модель", "Страна", "Версия ОС", "Бета-тестеры", "Каждый десятый"), who) { k -> when (k) { 0 -> d = d.copy(target = Target()); 4 -> d = d.copy(target = Target(beta = true)); 5 -> d = d.copy(target = Target(percent = 10)); 1 -> sh.show { OneOf("Какая модель", v.models) { d = d.copy(target = Target(model = it)); sh.hide() } }; 2 -> sh.show { OneOf("Какая страна", Catalog.countries.sortedByDescending { it.active }.map { it.i to it.name }) { d = d.copy(target = Target(country = it)); sh.hide() } }; else -> sh.show { OneOf("Какая версия", v.oses) { d = d.copy(target = Target(ver = it)); sh.hide() } } } }
            Txt("${whoText(d.target, v.models, v.oses)}: ${Fmt.short(cnt)} ${Fmt.plural(if (cnt > 9999) 5 else cnt, "телефон", "телефона", "телефонов")}", Ty.head, m = pad.padding(top = 12.dp)) }
        item { Section("Как быстро"); Seg(listOf("Осторожно", "Обычно", "Всем сразу"), 2 - d.mode, pad) { d = d.copy(mode = 2 - it) }; Txt(listOf("Все увидят его за несколько минут. Ошибка тоже дойдёт до всех.", "Раздача идёт ровно, её можно остановить.", "Сначала 1%, потом 10%, 50% и все. Ошибку заметят вовремя.")[d.mode], Ty.small, p.dim, pad.padding(top = 8.dp)) }
        item { Column(pad.padding(top = 18.dp)) { Line("Проверить перед выпуском", if (d.tested) "Чуть дольше, зато надёжнее" else "Быстрее, но рискованно", ico = "check", end = { Toggle(d.tested, "Проверить перед выпуском") { d = d.copy(tested = it) } }); Rule(); Line("Ставить без спроса", "Быстро, но владельцы этого не любят", ico = "fastcharge", end = { Toggle(d.force, "Ставить без спроса") { d = d.copy(force = it) } })
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) { Txt("Риск ошибки", Ty.head, m = Modifier.weight(1f)); Txt(if (risk < .1) "низкий" else if (risk < .28) "заметный" else "высокий", Ty.head, if (risk < .1) p.good else if (risk < .28) p.warn else p.bad) }; Spacer(Modifier.height(8.dp)); Bar(risk.toFloat(), if (risk < .1) p.good else if (risk < .28) p.warn else p.bad) } }
        if (notes.isNotEmpty() || own) item { Row(pad.padding(top = 24.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Txt("Что нового", Ty.title, m = Modifier.weight(1f)); Txt(if (own) "Вернуть авто" else "Изменить", Ty.small, p.accent, Modifier.tap { if (own) own = false else { d = d.copy(notes = notes); own = true } }.padding(8.dp)) }
            if (own) Column(pad) { Field(d.notes.joinToString("\n"), "Список изменений", lines = 8, max = 600) { x -> d = d.copy(notes = x.split('\n')) } } else Column(pad) { for (x in notes) Row(Modifier.padding(vertical = 4.dp)) { Txt("•", c = p.accent); Txt(x, m = Modifier.padding(start = 10.dp)) } } }
    }
}
internal fun whoText(t: Target, m: List<Pair<Int, String>>, v: List<Pair<Int, String>>) = when { t.beta -> "Бета-тестеры"; t.percent < 100 -> "Каждый десятый"; t.model >= 0 -> m.firstOrNull { it.first == t.model }?.second ?: "Модель"; t.country >= 0 -> Catalog.countries[t.country].name; t.ver >= 0 -> v.firstOrNull { it.first == t.ver }?.second ?: "Версия"; else -> "Все телефоны марки" }

@Composable
fun ColumnScope.OneOf(title: String, l: List<Pair<Int, String>>, pick: (Int) -> Unit) { Txt(title, Ty.title); Spacer(Modifier.height(8.dp)); for ((i, n) in l) { Line(n, onClick = { pick(i) }); Rule() } }

/** Значки приложений и функций: синяя точка у выбранных, красная там, где есть ошибка. */
@Composable
fun ModuleGrid(r: IntRange, sel: List<Int>, vers: IntArray, bad: Set<Int>, wish: Set<Int>, onPick: (Int) -> Unit) {
    val p = pal; val per = if (LocalConfiguration.current.screenWidthDp > 560) 6 else if (LocalConfiguration.current.fontScale > 1.4f) 3 else 4
    Column(Modifier.padding(horizontal = 14.dp)) { for (row in r.toList().chunked(per)) Row(Modifier.fillMaxWidth()) { for (i in row) { val x = Catalog.modules[i]; val on = i in sel; val bg by animateColorAsState(if (on) p.accent else p.sheet, label = "m")
        Column(Modifier.weight(1f).tap(Sfx.TICK, label = x.name) { onPick(i) }.padding(horizontal = 3.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box { Box(Modifier.size(56.dp).background(bg, RoundedCornerShape(19.dp)), Alignment.Center) { Icon(x.id, c = if (on) p.onAccent else p.ink, s = 25.dp) }; if (i in bad || i in wish) Box(Modifier.align(Alignment.TopEnd).size(13.dp).background(p.bg, CircleShape).padding(2.dp).background(if (i in bad) p.bad else p.warn, CircleShape)) }; Txt(x.name, Ty.tiny, m = Modifier.padding(top = 5.dp), lines = 2, align = TextAlign.Center); Txt(Software.verText(vers[i]), Ty.tiny, p.faint, lines = 1) } }; repeat(per - row.size) { Spacer(Modifier.weight(1f)) } } }
}

/** Крупная версия: имя, на что упор, новинки. */
@Composable
fun Major(a: Int) {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope()
    class V(val next: String, val fresh: List<Pair<String, String>>, val support: Int, val n: Long, val look: ShellStyle, val pic: Pic?, val brand: String)
    val v = live(Unit, 60) { e -> val b = e.me!!; val l = Software.latest(e.w, b.id); V(Software.name(b, l.major + 1, 0), Software.fresh(e.w, b.id), b.support, Software.count(e, Target(brand = b.id)), b.look, e.w.models.filter { it.brand == b.id }.maxByOrNull { it.release }?.let { picOf(b, it) }, b.name) }
    var name by rememberSaveable { mutableStateOf("") }; var focus by rememberSaveable { mutableIntStateOf(3) }; var sel by rememberSaveable { mutableStateOf(listOf<String>()) }; var tested by rememberSaveable { mutableStateOf(true) }; var mode by rememberSaveable { mutableIntStateOf(2) }; var sup by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(v != null) { val x = v ?: return@LaunchedEffect; if (name.isEmpty()) { name = x.next; sel = x.fresh.take(3).map { it.first }; sup = x.support } }
    Page("Новая система", v?.brand, main = { MainButton("Собрать и выпустить", ico = "update", enabled = v != null && name.isNotBlank() && sel.isNotEmpty()) { sc.launch { val x = v!!; val mods = (sel.mapNotNull { f -> x.fresh.firstOrNull { it.first == f }?.second }.map { Catalog.moduleIdx.getValue(it) } + listOf("launcher", "settings", "perf").map { Catalog.moduleIdx.getValue(it) }).distinct()
        val id = core.act { e -> if (sup != e.me!!.support) Game.brandSupport(e, e.w.player, sup); Studio.start(e, e.w.player, UpdateDraft("major", "", mods, emptyList(), Target(brand = e.w.player), mode, tested, notes = sel, name = name.trim(), features = sel, focus = focus)).id }; nav.swap("rollout", id) } } }) {
        if (v == null) { item { Wait() }; return@Page }
        item { Row(pad, verticalAlignment = Alignment.CenterVertically) { if (v.pic != null) Thumb(v.pic, 150.dp, face = true); Column(Modifier.padding(start = 16.dp)) { Txt("Как назовём", Ty.small, p.dim, Modifier.padding(bottom = 6.dp)); Field(name, "Имя системы", max = 24) { name = it }; Txt("Получат до ${Fmt.short(v.n)} телефонов", Ty.small, p.dim, Modifier.padding(top = 8.dp)) } } }
        item { Section("На чём сделать упор"); Chips(listOf("Дизайн", "Скорость", "Батарея", "Стабильность", "Новинки"), focus) { focus = it } }
        item { Section("Новинки"); Txt("До пяти. Чем их больше, тем интереснее и тем тяжелее система старым телефонам.", Ty.small, p.dim, pad.padding(bottom = 10.dp)); FlowRow(pad, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for ((n, m) in v.fresh.take(16)) Chip(n, n in sel, ico = m) { sel = if (n in sel) sel - n else if (sel.size < 5) sel + n else sel.drop(1) + n } } }
        item { Section("Сколько лет обновлений обещаем"); Seg(listOf("2", "3", "4", "5", "7"), listOf(2, 3, 4, 5, 7).indexOf(sup), pad) { sup = listOf(2, 3, 4, 5, 7)[it] }; Section("Как быстро"); Seg(listOf("Осторожно", "Обычно", "Всем сразу"), 2 - mode, pad) { mode = 2 - it }
            Column(pad.padding(top = 14.dp)) { Line("Проверить перед выпуском", if (tested) "Надёжнее, но дольше" else "Быстрее, но рискованно", ico = "check", end = { Toggle(tested, "Проверить перед выпуском") { tested = it } }); Rule(); Line("Изменить облик", "Обои, иконки, цвет, часы", ico = "launcher", onClick = { nav.go("shell") }) } }
    }
}

private class RollView(val r: Rollout, val done: Long, val offered: Double, val now: DoubleArray, val shade: Map<Int, Float>, val curve: List<Pair<Double, Double>>, val faults: List<Pair<Int, Bug>>, val failed: Long, val model: Int, val shell: String, val complaints: Int)

/** Раздача: волна на карте, числа, сравнение до и после. */
@Composable
fun RolloutPage(id: Int) {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope(); val cam = remember { Camera() }
    var end by remember { mutableLongStateOf(0L) }
    val any = live(id, 1) { e -> val w = e.w; val j = w.jobs.firstOrNull { it.id == id }; if (j != null) return@live HomeJob(j.id, j.title, j.start, j.end, false)
        val r = w.rollouts.firstOrNull { it.id == id } ?: return@live w.rollouts.lastOrNull { end > 0 && it.brand == w.player && it.start >= end - 1500 }?.id ?: Unit
        val tot = DoubleArray(Catalog.nC); for ((m, n) in r.tot) { val a = e.activeByCountry(m); val s = a.sum().toDouble().coerceAtLeast(1.0); for (c in tot.indices) if (r.target.country < 0 || r.target.country == c) tot[c] += n * a[c] / s }
        val done = Software.doneNow(r, w.t); val k = if (r.done > 0) done.toDouble() / r.done else 0.0
        RollView(r, done, Software.offered(r, w.t), Software.snapshot(e, r), tot.indices.filter { tot[it] > 0 }.associateWith { ((if (r.ctry.isEmpty()) 0.0 else r.ctry[it] * k) / tot[it]).toFloat() }, (0 until r.curve.n).map { r.curve.day[it].toDouble() to r.curve.v[it].toDouble() } + (((w.t - r.start) / 1000).toDouble() to done.toDouble()), r.newBugs.map { w.bugs[it] }.filter { it.known }.map { it.fault to it }, r.failed, r.tot.maxByOrNull { it.value }?.key ?: -1, if (r.toVer >= 0) w.vers[r.toVer].shell else "", w.reviews.count { it.stars <= 2 && it.t > r.start && it.brand == r.brand && it.fault in r.newBugs.map { g -> w.bugs[g].fault } }) }
    if (any is HomeJob) end = any.end; LaunchedEffect(any) { if (any is Int && any != id) { core.sound.play(Sfx.WHOOSH); nav.swap("rollout", any) } }
    val v = any as? RollView; val r = v?.r
    fun run(f: (Engine, Rollout) -> Unit) { sc.launch { core.act { e -> e.w.rollouts.firstOrNull { it.id == id }?.let { f(e, it) } }; core.sound.play(Sfx.GOOD) } }
    Page(r?.title ?: (any as? HomeJob)?.title ?: "Обновление", if (r != null) when (r.state) { 0 -> if (v.offered < 1) "Раздаём" else "Предложено всем"; 1 -> "На паузе"; 3 -> "Отозвано"; else -> "Раздача завершена" } else "Собираем и проверяем", main = if (r == null) null else ({ when {
        v.faults.isNotEmpty() && v.model >= 0 && r.state != Software.ROLLED -> MainButton("Исправить", ico = "wrench") { nav.go("fault", v.model, v.faults[0].first) }
        r.state == Software.RUN && v.offered < 1 -> MainButton("Остановить раздачу", ico = "minus", c = p.raise, on = p.ink) { run { e, x -> Software.pause(e, x, "Остановлено тобой") } }
        r.state == Software.PAUSED -> MainButton("Продолжить раздачу", ico = "play") { run { e, x -> Software.resume(e, x) } }
        r.kind == "major" -> MainButton("Оценки прессы", ico = "star") { nav.go("osscores", r.toVer) }
        else -> MainButton("Готово") { nav.back() } } })) {
        if (any is HomeJob) { item { Column(pad.padding(top = 40.dp)) { BuildScene(any); Spacer(Modifier.height(20.dp)); JobRow(any) {}; Txt("Мир не ждёт: можно выйти, раздача начнётся сама.", Ty.small, p.dim, Modifier.padding(top = 10.dp)) } }; return@Page }
        if (v == null || r == null) { item { if (any is Unit && end == 0L) Empty("update", "Выпуск в архиве", "Эту раздачу мир уже забыл.") else Wait() }; return@Page }
        item { WorldMap(cam, Modifier.fillMaxWidth().height(230.dp), shade = v.shade, night = false) {} }
        item { Column(pad.padding(top = 14.dp)) { Count(v.done.toDouble(), Ty.giant) { Fmt.short(it) }; Txt("установили из ${Fmt.short(r.total)}", c = p.dim); Spacer(Modifier.height(12.dp)); Box { Bar(v.offered.toFloat(), p.accent.copy(alpha = .28f), h = 12.dp); if (r.total > 0) Canvas(Modifier.fillMaxWidth().height(12.dp)) { drawRoundRect(p.accent, size = Size(size.width * (v.done.toFloat() / r.total).coerceIn(.005f, 1f), size.height), cornerRadius = CornerRadius(size.height)) } }
            val off = (r.total * v.offered).toLong(); Facts(Fmt.short(off) to "получили", Fmt.short((off - v.done).coerceAtLeast(0)) to "отложили", Fmt.short(v.failed) to "сбои", m = Modifier.padding(top = 16.dp)) } }
        for ((f, g) in v.faults) item { Column(pad.padding(top = 18.dp).clip(RoundedCornerShape(24.dp)).background(p.bad.copy(alpha = .13f)).padding(18.dp)) { Txt("${Catalog.faults[f].name} после обновления", Ty.head); Txt(g.cause, m = Modifier.padding(top = 4.dp)); Txt("Телефонов со сбоями: ${Fmt.short(v.failed)}. Плохих отзывов: ${v.complaints}", Ty.small, p.dim, Modifier.padding(top = 4.dp)) } }
        if (v.curve.size > 2) item { Column(pad.padding(top = 24.dp)) { Txt("Как расходится", Ty.head); Chart(listOf(Ser("установили", p.accent, v.curve)), Plot.AREA, Modifier.padding(top = 8.dp), fmt = { Fmt.short(it) }, x = { Fmt.dur((it * 1000).toLong()) }) } }
        if (r.before.size >= 5 && r.done > 0) item { Section("До и после"); Column(pad) { val n = v.now; val b = r.before; BeforeAfter("Часов экрана", b[0], n[0], true); BeforeAfter("Фото", b[1], n[1], true); BeforeAfter("Плавность", b[2], n[2], true); BeforeAfter("Сбоев на 1000 в неделю", b[3], n[3], false); BeforeAfter("Довольны", b[4], n[4], true); if (b.size > 5) BeforeAfter("Нагрев", b[5], n[5], false) } }
        if (r.notes.isNotEmpty()) item { Section("Что в обновлении"); Column(pad) { for (x in r.notes) Row(Modifier.padding(vertical = 4.dp)) { Txt("•", c = p.accent); Txt(x, m = Modifier.padding(start = 10.dp)) } } }
        item { Column(pad.padding(top = 18.dp)) {
            if (r.state <= Software.PAUSED && v.offered < 1 && r.mode > 0) { Line("Раздать всем сразу", "Осталось ${Fmt.short((r.total * (1 - v.offered)).toLong())}", ico = "fastcharge", onClick = { run { e, x -> Software.resume(e, x, 0) } }); Rule() }
            if (r.state != Software.ROLLED) { Line("Отозвать обновление", "Телефоны вернутся на прежнюю версию", ico = "rollback", tint = p.bad, onClick = { run { e, x -> Software.rollback(e, x) } }); Rule() }
            if (r.toVer >= 0) { Line("Страница ${v.shell}", "Кто получил, как работает", ico = "chart", onClick = { nav.go("os", r.toVer) }); Rule() }; Line("Что пишут люди", "Отзывы после обновления", ico = "msg", onClick = { nav.go("reviews") }) }
            Column(pad) { Pro { KV("Режим", listOf("Всем сразу", "Обычно", "Осторожно: 1, 10, 50, 100%")[r.mode]); KV("Проверка", if (r.tested) "Пройдена" else "Пропущена"); KV("Установка", if (r.force) "Без спроса" else "По желанию"); if (r.stopped.isNotEmpty()) KV("Остановлено", r.stopped); for ((c, k) in v.shade.entries.sortedByDescending { it.value }.take(8)) KV(Catalog.countries[c].name, Fmt.pct(k.toDouble(), 0)); AutoRules() } } }
    }
}
@Composable
fun AutoRules() { val s = live("rules", 10) { it.w.settings } ?: return; Txt("Правила", Ty.head, m = Modifier.padding(top = 12.dp)); Line("Останавливать плохую раздачу самому", "Если сбоев больше ${Fmt.num(s.autoStopAt)}%", end = { Toggle(s.autoStop, "Останавливать плохую раздачу") { x -> core.go { Game.settings(it, it.w.settings.copy(autoStop = x)) } } }); if (s.autoStop) Chips(listOf("1%", "2%", "5%"), listOf(1.0, 2.0, 5.0).indexOf(s.autoStopAt), pad = 0.dp) { i -> core.go { Game.settings(it, it.w.settings.copy(autoStopAt = listOf(1.0, 2.0, 5.0)[i])) } }; Line("Сразу делать исправление", "Команда начнёт, как только поймёт причину", end = { Toggle(s.autoFixPatch, "Сразу делать исправление") { x -> core.go { Game.settings(it, it.w.settings.copy(autoFixPatch = x)) } } }) }

@Composable
fun BeforeAfter(n: String, a: Double, b: Double, up: Boolean) { val p = pal; val d = b - a; val good = d >= 0 == up; Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Txt(n, m = Modifier.weight(1f)); Txt(Fmt.num(a, 1), c = p.dim); Icon("next", Modifier.padding(horizontal = 6.dp), p.faint, 14.dp); Txt(Fmt.num(b, 1), Ty.head, if (abs(d) < .05) p.ink else if (good) p.good else p.bad, Modifier.widthIn(min = 50.dp), align = TextAlign.End) } }
/** Сборка обновления: кубики встают в стену, по ней бежит луч проверки. */
@Composable
private fun BuildScene(j: HomeJob) { val t = rememberNow(60); val k = ((t - j.start).toFloat() / (j.end - j.start).coerceAtLeast(1)).coerceIn(0f, 1f); val p = pal; Canvas(Modifier.fillMaxWidth().height(200.dp)) { val n = 9; val m = 5; val s = min(size.width / n, size.height / m); val x0 = (size.width - s * n) / 2; for (i in 0 until n * m) { val r = m - 1 - i / n; val c = i % n; val q = (k * n * m * 1.05f - i).coerceIn(0f, 1f); if (q > 0) drawRoundRect(p.series[(i * 7) % p.series.size].copy(alpha = q * .9f), Offset(x0 + c * s + s * .07f, r * s + s * .07f - (1 - q) * 60.dp.toPx()), Size(s * .86f, s * .86f), CornerRadius(s * .22f)) else drawRoundRect(p.line, Offset(x0 + c * s + s * .07f, r * s + s * .07f), Size(s * .86f, s * .86f), CornerRadius(s * .22f), style = Stroke(1.dp.toPx())) } } }

private class ModView(val ver: Int, val q: Double, val rating: Double, val users: Double, val crash: Double, val hist: List<Triple<Int, String, Long>>, val shares: List<Pair<String, Double>>, val bugs: List<String>, val off: Double, val vers: IntArray, val bad: Set<Int>, val wish: Set<Int>)
/** Отдельное приложение или функция. */
@Composable
fun ModulePage(i: Int) {
    val nav = nav; val p = pal
    val v = live(i, 10) { e -> val w = e.w; val b = e.me!!; val ms = w.models.filter { it.brand == b.id && e.active(it.id) > 0 }; val n = ms.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0); val bad = ms.flatMap { m -> m.bugs.filter { it.share > .01 }.map { w.bugs[it.bug] } }.distinctBy { it.id }; val wi = Press.wishes(e).map { it.module }.toSet()
        if (i < 0) return@live ModView(0, 0.0, 0.0, 0.0, 0.0, emptyList(), emptyList(), emptyList(), 0.0, b.modVer.copyOf(), bad.map { it.module }.toSet(), wi)
        val x = Catalog.modules[i]; val q = ms.sumOf { (b.modQ[i] * .55 + 30 + it.modQ[i] * 1.6) * e.active(it.id) } / n; val cr = ms.sumOf { m -> x.heals.sumOf { f -> m.fRate[Catalog.faultIdx.getValue(f)] } } * 7 / n * 1000
        val rs = w.rollouts.filter { it.brand == b.id && i in it.modules && it.state != Software.ROLLED }; var left = 1.0; val sh = ArrayList<Pair<String, Double>>(); var vv = b.modVer[i]; for (r in rs.asReversed().take(4)) { val k = min(left, r.done / n); sh += Software.verText(vv) to k; left -= k; vv-- }; if (left > .004) sh += (if (sh.isEmpty()) Software.verText(vv) else "${Software.verText(vv)} и старше") to left
        ModView(b.modVer[i], q.coerceIn(10.0, 99.0), (1.6 + q / 30 - cr / 400).coerceIn(1.2, 4.9), use(x.id), cr, rs.asReversed().take(12).map { Triple(it.id, it.title, it.start) }, sh, bad.filter { it.module == i }.map { it.cause }, ms.sumOf { m -> (m.fnOff.getOrElse(i) { 0f }) * e.active(m.id).toDouble() } / n, b.modVer.copyOf(), bad.map { it.module }.toSet(), wi) }
    if (i < 0) { Page("Приложения и функции", "Красная точка: есть ошибка. Жёлтая: просят люди") { if (v == null) item { Wait() } else { item { Txt("Приложения", Ty.title, m = pad.padding(bottom = 6.dp)); ModuleGrid(0..21, emptyList(), v.vers, v.bad, v.wish) { nav.go("module", it) } }; item { Section("Функции"); ModuleGrid(22..Catalog.modules.lastIndex, emptyList(), v.vers, v.bad, v.wish) { nav.go("module", it) } } } }; return }
    val x = Catalog.modules[i]
    Page(x.name, if (x.app) "Приложение" else "Функция системы", main = { MainButton("Обновить", ico = "update") { nav.go("compose", i) } }) {
        if (v == null) { item { Wait() }; return@Page }
        item { Row(pad, verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(96.dp).background(p.accent, RoundedCornerShape(30.dp)), Alignment.Center) { Icon(x.id, c = p.onAccent, s = 46.dp) }; Column(Modifier.padding(start = 18.dp)) { Txt("Версия ${Software.verText(v.ver)}", Ty.title); Row(verticalAlignment = Alignment.CenterVertically) { Stars(v.rating.toFloat()); Txt(Fmt.num(v.rating, 1), Ty.head, m = Modifier.padding(start = 8.dp)) }; Txt("${x.size + (v.ver - 10) * 2} МБ", Ty.small, p.dim) } } }
        item { Facts(Fmt.pct(v.users, 0) to "пользуются", Fmt.num(v.crash, 1) to "сбоев на 1000 в неделю", "${v.q.toInt()}" to "качество из 100", m = pad.padding(top = 22.dp)); if (v.off > .001) Txt("Выключено у ${Fmt.pct(v.off)} телефонов", Ty.small, p.warn, pad.padding(top = 8.dp)); Row(pad.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Txt("Доля пользователей", Ty.small, p.dim); Why("Сколько людей открывают приложение хотя бы раз в неделю. Прямых открытых данных по каждому стандартному приложению нет.", Src.GUESS) } }
        if (v.shares.isNotEmpty()) item { Section("Какие версии стоят"); Column(pad) { ShareStrip(v.shares.mapIndexed { k, s -> Triple(s.first, s.second, p.series[k % p.series.size]) }) } }
        if (v.bugs.isNotEmpty()) item { Section("Известные ошибки"); Column(pad) { for (b in v.bugs) Reason(b, false) } }
        item { Section("Что даёт обновление"); Column(pad) { for ((k, _) in x.effects) Reason(when (k) { "photo" -> "Фото становятся лучше"; "hours" -> "Телефон живёт дольше от батареи"; "smooth" -> "Всё открывается быстрее"; "heat" -> "Меньше греется"; "security" -> "Крепче защита"; else -> "Людям приятнее пользоваться" }, true); Txt("Лечит: " + x.heals.joinToString(", ") { Fmt.lower(Catalog.faults[Catalog.faultIdx.getValue(it)].name) }, Ty.small, p.dim, Modifier.padding(top = 6.dp)) } }
        if (v.hist.isNotEmpty()) item { Section("История"); Column(pad) { for ((id, t, w) in v.hist) { Line(t, whenText(w), onClick = { nav.go("rollout", id) }); Rule() } } }
    }
}
/** Как часто пользуются приложением: оценка, на экране помечена как оценка. */
private fun use(id: String) = when (id) { "phone", "messages", "launcher", "keyboard", "settings", "lock", "notif", "wifi", "modem", "sound" -> .97; "camera", "gallery", "browser" -> .93; "clock", "contacts", "weather", "store" -> .82; "calculator", "calendar", "files", "fingerprint", "gps", "bluetooth", "vibration" -> .64; "music", "notes", "wallet", "nfc", "face", "night", "imgproc" -> .48; "assistant", "health", "ai", "aod", "translate" -> .33; "recorder" -> .16; else -> .55 }

class OsView(val v: OsVer, val name: String, val brand: String, val n: Long, val share: Double, val cats: List<Int>, val curve: List<Pair<Double, Double>>, val prev: OsVer?, val prevCurve: List<Pair<Double, Double>>, val got: List<Triple<Int, String, Double>>, val wait: List<Pair<Int, String>>, val none: List<Pair<Int, String>>, val fail: Double, val freeze: Double, val hours: Double, val smooth: Double, val bugs: List<Pair<String, Boolean>>, val stars: Double, val mine: Boolean)
fun osView(e: Engine, id: Int): OsView? {
    val w = e.w; val v = w.vers.getOrNull(id) ?: return null; val b = w.brands[v.brand]; val got = ArrayList<Triple<Int, String, Double>>(); val wait = ArrayList<Pair<Int, String>>(); val none = ArrayList<Pair<Int, String>>(); var n = 0.0; var tot = 0.0; val s = DoubleArray(5)
    for (m in w.models) { if (m.brand != v.brand) continue; val a = e.active(m.id).toDouble(); if (a <= 0) continue; tot += a; val l = w.installs[m.id].orEmpty(); val x = l.filter { it.ver == id }.sumOf { it.cnt.sum() }.toDouble(); val k = x / a
        if (x > 0) { got += Triple(m.id, m.name, k); n += x; val lv = Faults.live(e, m); s[0] += x * Software.failRate(e, m); s[1] += x * m.fRate[Catalog.faultIdx.getValue("freeze")] * 7 / a * 1000; s[2] += x * lv.hours; s[3] += x * lv.smooth; s[4] += x * m.stars } else if (l.any { it.cnt.sum() > 0 && Software.older(w.vers[it.ver], v) }) (if (Software.canGet(w, m, v)) wait else none) += m.id to m.name }
    fun curve(x: OsVer) = w.hist["v:${x.id}"]?.let { h -> (0 until h.n).map { (h.day[it] - x.t / DAY).toDouble() to h.v[it].toDouble() }.filter { it.first >= 0 } } ?: emptyList()
    val p = w.vers.filter { it.brand == v.brand && Software.older(it, v) }.maxByOrNull { it.major * 100 + it.minor }; val k = n.coerceAtLeast(1.0)
    return OsView(v, v.shell, b.name, n.toLong(), n / tot.coerceAtLeast(1.0), Press.osCats(e, v), curve(v) + listOf((w.t - v.t) / DAY.toDouble() to n), p, p?.let { curve(it) } ?: emptyList(), got.sortedByDescending { it.third }, wait, none, s[0] / k, s[1] / k, s[2] / k, s[3] / k, w.bugs.filter { it.brand == v.brand && it.source == v.shell && it.known }.map { g -> it2(g) to w.models.none { m -> m.brand == v.brand && m.bugs.any { it.bug == g.id && it.share > .01 } } }, s[4] / k, v.brand == w.player)
}
private fun it2(g: Bug) = "${Catalog.faults[g.fault].name}. ${g.cause}"

/** Страница версии системы. */
@Composable
fun OsPage(id: Int) {
    val nav = nav; val p = pal; val v = live(id, 5) { osView(it, id) }
    Page(v?.name ?: "", v?.brand, main = if (v != null) ({ if (v.mine) MainButton("Улучшить систему", ico = "update") { nav.go("compose") } else MainButton("Сравнить версии", ico = "compare") { nav.go("oscmp", id, v.prev?.id ?: -1) } }) else null) {
        if (v == null) { item { Wait() }; return@Page }
        item { Row(pad, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Count(v.n.toDouble(), Ty.giant) { Fmt.short(it) }; Txt("телефонов, ${Fmt.pct(v.share, 0)} парка марки", c = p.dim); Txt("Вышла ${whenText(v.v.t)}", Ty.small, p.dim, Modifier.padding(top = 4.dp)) }; val s = if (v.v.press > 0) v.v.press else v.cats.average().roundToInt(); Score(s, 84.dp) { nav.go("osscores", id) } } }
        if (v.curve.size > 1) item { Column(pad.padding(top = 20.dp)) { val end = v.curve.last().first; val l = listOf(Ser(v.name, p.accent, v.curve)) + if (v.prevCurve.size > 1) listOf(Ser(v.prev!!.shell, p.faint, v.prevCurve.filter { it.first <= max(end, 30.0) })) else emptyList(); Txt("Как быстро ставят", Ty.head); Chart(l, Plot.LINE, Modifier.padding(top = 8.dp), fmt = { Fmt.short(it) }, x = { "${it.toInt()} дн." }) } }
        item { Section("Качество"); Radar(Press.osCatNames, v.cats.map { it.toDouble() }, null, Modifier.fillMaxWidth().height(230.dp)); Facts(Fmt.num(v.fail, 1) to "сбоев на 1000 в неделю", Fmt.num(v.hours) to "часов экрана", "${v.smooth.toInt()}" to "плавность из 100", m = pad.padding(top = 10.dp))
            val top = v.cats.indices.maxByOrNull { v.cats[it] }!!; val low = v.cats.indices.minByOrNull { v.cats[it] }!!; Column(pad.padding(top = 12.dp)) { Reason("Больше всего нравится: ${Fmt.lower(Press.osCatNames[top])}", true); Reason("Меньше всего нравится: ${Fmt.lower(Press.osCatNames[low])}", false) } }
        if (v.v.items.isNotEmpty()) item { Section("Что нового"); Column(pad) { for (x in v.v.items) Row(Modifier.padding(vertical = 4.dp)) { Txt("•", c = p.accent); Txt(x, m = Modifier.padding(start = 10.dp)) } } }
        if (v.bugs.isNotEmpty()) item { Section("Ошибки"); Column(pad) { for ((t, f) in v.bugs) { Reason(t, f); Txt(if (f) "Исправлено" else "Ещё есть", Ty.small, p.dim, Modifier.padding(start = 29.dp)) } } }
        item { Section("Кто получил"); Column(pad) { for ((m, n, k) in v.got.take(12)) Row(Modifier.fillMaxWidth().tap(scale = .985f) { nav.go("model", m) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Txt(n, m = Modifier.weight(1f), lines = 1); Bar(k.toFloat(), m = Modifier.width(90.dp), h = 7.dp); Txt(Fmt.pct(k, 0), Ty.small, p.dim, Modifier.width(48.dp), align = TextAlign.End) }; if (v.got.isEmpty()) Txt("Пока никто", c = p.dim)
            if (v.wait.isNotEmpty()) { Txt("Ждут", Ty.head, m = Modifier.padding(top = 14.dp)); Txt(v.wait.take(12).joinToString(", ") { it.second }, c = p.dim) }; if (v.none.isNotEmpty()) { Txt("Остались без обновления", Ty.head, m = Modifier.padding(top = 14.dp)); Txt(v.none.take(16).joinToString(", ") { it.second } + if (v.none.size > 16) " и ещё ${v.none.size - 16}" else "", c = p.dim) } } }
        item { Column(pad.padding(top = 16.dp)) { Line("Сравнить с другой версией", ico = "compare", onClick = { nav.go("oscmp", id, v.prev?.id ?: -1) }); Rule(); Line("Оценки прессы", ico = "star", onClick = { nav.go("osscores", id) }) } }
    }
}

/** Две версии рядом. */
@Composable
fun OsCompare(a0: Int, b0: Int) {
    val p = pal; val sh = sheets; val nav = nav; var a by rememberSaveable { mutableIntStateOf(a0) }; var b by rememberSaveable { mutableIntStateOf(b0) }
    val l = live("l", 60) { e -> val cnt = HashMap<Int, Long>(); for ((_, x) in e.w.installs) for (i in x) cnt.merge(i.ver, i.cnt.sum()) { q, z -> q + z }; e.w.vers.filter { (cnt[it.id] ?: 0) > 0 }.sortedByDescending { cnt[it.id] }.map { it.id to it.shell } }
    LaunchedEffect(l != null) { val x = l ?: return@LaunchedEffect; if (a < 0) a = x[0].first; if (b < 0 || b == a) b = x.first { it.first != a }.first }
    val v = live(a to b, 10) { e -> if (a < 0 || b < 0) null else osView(e, a)?.let { x -> osView(e, b)?.let { y -> x to y } } }
    Page("Сравнение систем", main = { MainButton("Поменять местами", ico = "swap") { val t = a; a = b; b = t } }) {
        if (v == null) { item { Wait() }; return@Page }; val (x, y) = v
        item { Row(pad, Arrangement.spacedBy(10.dp)) { for ((k, z) in listOf(x, y).withIndex()) Column(Modifier.weight(1f).tap { sh.show { OneOf("Какая версия", l.orEmpty()) { if (k == 0) a = it else b = it; sh.hide() } } }.clip(RoundedCornerShape(24.dp)).background(if (k == 0) p.accent.copy(alpha = .14f) else p.raise).padding(16.dp)) { Txt(z.name, Ty.title); Txt(z.brand, Ty.small, p.dim); Txt("Сменить", Ty.small, p.accent, Modifier.padding(top = 6.dp)) } } }
        item { Radar(Press.osCatNames, x.cats.map { it.toDouble() }, y.cats.map { it.toDouble() }, Modifier.fillMaxWidth().height(260.dp).padding(top = 14.dp)) }
        item { Column(pad) { Versus("Телефонов", x.n.toDouble(), y.n.toDouble(), true) { Fmt.short(it) }; Versus("Сбоев на 1000 в неделю", x.fail, y.fail, false) { Fmt.num(it, 1) }; Versus("Зависаний на 1000", x.freeze, y.freeze, false) { Fmt.num(it, 1) }; Versus("Часов экрана", x.hours, y.hours, true) { Fmt.num(it, 1) }; Versus("Плавность", x.smooth, y.smooth, true) { Fmt.num(it, 0) }; for (i in Press.osCatNames.indices) Versus(Press.osCatNames[i], x.cats[i].toDouble(), y.cats[i].toDouble(), true) { Fmt.num(it, 0) } } }
    }
}
@Composable
fun Versus(n: String, a: Double, b: Double, up: Boolean, f: (Double) -> String) { val p = pal; val eq = f(a) == f(b); val w = a > b == up; Column(Modifier.padding(vertical = 9.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Txt(f(a), Ty.head, if (!eq && w) p.good else p.ink, Modifier.weight(1f)); Txt(n, Ty.small, p.dim, align = TextAlign.Center); Txt(f(b), Ty.head, if (!eq && !w) p.good else p.ink, Modifier.weight(1f), align = TextAlign.End) }; val s = (a + b).coerceAtLeast(1e-9); Row(Modifier.fillMaxWidth().padding(top = 5.dp).height(5.dp), Arrangement.spacedBy(3.dp)) { Box(Modifier.weight((a / s).toFloat().coerceIn(.02f, .98f)).fillMaxHeight().background(p.accent, CircleShape)); Box(Modifier.weight((b / s).toFloat().coerceIn(.02f, .98f)).fillMaxHeight().background(p.faint, CircleShape)) } } }

/** Премьера системы: оценки приходят по одной. */
@Composable
fun OsScores(id: Int) {
    val nav = nav; val p = pal; class V(val v: OsVer, val l: List<Pair<String, Int>>, val cats: List<Int>, val prev: OsVer?, val pic: Pic?)
    val v = live(id, 1) { e -> e.w.vers.getOrNull(id)?.let { x -> V(x, Press.osPressList(e, x), Press.osCats(e, x), e.w.vers.filter { it.brand == x.brand && it.minor == 0 && it.major < x.major }.maxByOrNull { it.major }, e.w.models.filter { it.brand == x.brand }.maxByOrNull { it.release }?.let { picOf(e.w.brands[x.brand], it) }) } }
    val t = rememberNow(500); val n = if (v == null) 0 else if (v.v.start || v.v.press > 0) v.l.size else (((t - v.v.t - 9000) / 2600).toInt() + 1).coerceIn(0, v.l.size)
    LaunchedEffect(n) { if (n > 0 && v?.v?.start == false && t - v.v.t < 60_000) core.sound.play(if (n == v.l.size) Sfx.WIN else Sfx.SCORE) }
    Page("Оценки системы", v?.v?.shell, main = { MainButton("Страница системы", ico = "chart") { nav.swap("os", id) } }) {
        if (v == null) { item { Wait() }; return@Page }; val done = n >= v.l.size
        item { Row(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { if (v.pic != null) Thumb(v.pic, 190.dp, face = true); if (n > 0) Score(if (done && v.v.press > 0) v.v.press else v.l.take(n).map { it.second }.average().roundToInt(), 130.dp) else Box(Modifier.size(130.dp), Alignment.Center) { Wait() } } }
        if (done) item { Column(pad) { v.cats.forEachIndexed { i, x -> Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Txt(Press.osCatNames[i], m = Modifier.width(132.dp), lines = 1); Bar(x / 100f, m = Modifier.weight(1f)); Txt("$x", Ty.head, m = Modifier.width(44.dp), align = TextAlign.End) } }; v.prev?.let { q -> if (q.press > 0) Txt("Прошлая версия ${q.shell} получила ${q.press}", Ty.small, p.dim, Modifier.padding(top = 8.dp)) } } }
        items(n) { i -> val (o, s) = v.l[i]; Row(pad.padding(vertical = 10.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) { Txt(o, Ty.head, m = Modifier.weight(1f)); Txt("$s", Ty.big, if (s >= 80) p.good else if (s >= 60) p.ink else p.bad) } }
        if (!v.v.start && !done) item { Txt("Обозреватели ещё пишут. Можно выйти: оценки придут уведомлением.", Ty.small, p.dim, pad.padding(top = 10.dp)) }
        item { Column(pad.padding(top = 14.dp)) { Line("Отзывы владельцев", "На флагмане и на старом телефоне мнение разное", ico = "msg", onClick = { nav.go("reviews") }) } }
    }
}
