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

private val tabNames = listOf("Продажи", "Обновления", "Системы", "Надёжность", "Люди", "Бренд")

@Composable
fun StatsPage(a: Int) {
    var tab by rememberSaveable { mutableIntStateOf(a.coerceIn(0, 5)) }; val nav = nav
    Page("Статистика", actions = { IcoBtn("share", "Карточка с итогами") { nav.go("card") } }) {
        item { Chips(tabNames, tab) { tab = it }; Spacer(Modifier.height(18.dp)) }
        item(tab) { Column(Modifier.fillMaxWidth()) { when (tab) { 0 -> SalesTab(); 1 -> UpdatesTab(); 2 -> OsTab(); 3 -> HealthTab(); 4 -> PeopleTab(); else -> BrandTab() } } }
    }
}

private class SalesView(val me: Brand, val brandNow: Long, val worldNow: Long, val why: String, val share: List<Rk>, val rank: Int, val mine: Double, val shade: Map<Int, Float>, val places: List<Rk>, val top: List<Rk>, val pics: Map<Int, Pic>, val stock: List<Triple<Int, String, Long>>, val pre: Long)
@Composable
private fun SalesTab() {
    val nav = nav; val p = pal; val sh = sheets; var all by rememberSaveable { mutableStateOf(false) }; var per by rememberSaveable { mutableIntStateOf(1) }; val cam = remember { Camera() }
    val v = live(all, 2) { e -> val w = e.w; val b = e.me!!; val l = Stats.now(e); val ms = Stats.marketShare(e, 7); val col = p.series; val sc = Stats.shareByCountry(e, b.id); val mx = sc.max().coerceAtLeast(.001); val c = LongArray(Catalog.nC); for (r in w.plan) if (w.models[r.model].brand == b.id) for (i in c.indices) c[i] += r.plan[i]
        val top = w.models.filter { it.onSale && (all || it.brand == b.id) }.sortedByDescending { l.day[it.id] }.take(8)
        SalesView(b, l.brandDay[b.id], l.total, if (all) "Каждую секунду в мире покупают ${Fmt.num(l.perSec, 0)} ${Fmt.plural(l.perSec.toLong(), "телефон", "телефона", "телефонов")}." else Stats.why(e, b.id), ms.take(9).map { (i, s) -> val x = w.brands[i]; Rk(i, x.name, s, Fmt.pct(s), rgb(x.color), i == b.id) }, ms.indexOfFirst { it.first == b.id } + 1, ms.first { it.first == b.id }.second,
            sc.indices.associateWith { (sc[it] / mx).toFloat() }, c.indices.sortedByDescending { c[it] }.take(7).filter { c[it] > 0 }.map { Rk(it, Catalog.countries[it].name, c[it].toDouble(), "${Fmt.short(c[it])} · ${Fmt.pct(sc[it], 0)}") }, top.map { Rk(it.id, it.name, l.day[it.id].toDouble(), Fmt.short(l.day[it.id]), rgb(w.brands[it.brand].color), it.brand == b.id) }, top.associate { it.id to picOf(w.brands[it.brand], it) }, w.models.filter { it.brand == b.id && it.byPlayer && it.onSale }.map { Triple(it.id, it.name, it.stock) }, w.ready.filter { it.at > 0 && it.brand == b.id }.size.toLong()) }
    if (v == null) { Wait(); return }
    Column(pad) { Row(verticalAlignment = Alignment.CenterVertically) { Pulse(); Txt(if (all) "Во всём мире сегодня" else "${v.me.name} сегодня", c = p.dim, m = Modifier.padding(start = 8.dp).weight(1f)); Txt(if (all) "Моя марка" else "Весь мир", Ty.small, p.accent, Modifier.tap { all = !all }.padding(8.dp)) }; Running(if (all) v.worldNow else v.brandNow); Txt(v.why, Ty.head.copy(fontWeight = Ty.body.fontWeight), m = Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(16.dp)); Chips(periods, per) { per = it }
    val key = if (all) "all" else "b${v.me.id}"; val pts = live(key to per, 5) { salesPoints(it, key, per) }
    if (all && per == 5) { val hist = remember { Catalog.shipHistory.map { (q, m) -> q to m.getValue("total") } }; Column(pad.padding(top = 14.dp)) { Chart(listOf(Ser("млн за квартал", p.accent, hist.mapIndexed { i, x -> i.toDouble() to x.second })), Plot.BARS, fmt = { "${Fmt.num(it, 0)} млн" }, x = { hist[it.roundToInt().coerceIn(hist.indices)].first }); Row(verticalAlignment = Alignment.CenterVertically) { Txt("Рынок по кварталам до старта игры", Ty.small, p.dim); Why("Поставки смартфонов по публикациям IDC. Третьи кварталы 2025 и 2026 годов взяты из таблицы IDC от 26.11.2026, остальные кварталы сверены не построчно.", Src.GUESS) } } }
    else Chart(listOf(Ser("", p.accent, pts ?: emptyList())), if (per in 1..3) Plot.BARS else Plot.AREA, pad.padding(top = 14.dp), fmt = { Fmt.short(it) }, x = perText(per))
    Section("Доля рынка за неделю"); Column(pad) { Txt("Ты на ${v.rank}-м месте: ${Fmt.pct(v.mine)}", c = p.dim, m = Modifier.padding(bottom = 10.dp)); ShareStrip(v.share.map { Triple(it.name, it.v, it.color!!) }); Spacer(Modifier.height(10.dp)); Rank(v.share) { nav.go("stats2", it) } }
    Section("Где покупают ${v.me.name}"); WorldMap(cam, Modifier.fillMaxWidth().height(230.dp), shade = v.shade, night = false) { c -> if (c >= 0) sh.show { CountryStat(c) } }; Column(pad.padding(top = 10.dp)) { Txt("Нажми на страну, чтобы посмотреть её рынок", Ty.small, p.dim); Rank(v.places) { c -> sh.show { CountryStat(c) } } }
    Section(if (all) "Хиты мира сегодня" else "Твои хиты сегодня"); Column(pad) { Rank(v.top) { nav.go("model", it) } }
    if (v.stock.isNotEmpty()) { Section("Склады"); Column(pad) { for ((i, n, s) in v.stock) { Line(n, if (s <= 0) "Склад пуст" else "Готово к отправке: ${Fmt.short(s)}", ico = "factory", tint = if (s <= 0) p.bad else p.ink, onClick = { nav.go("sales", i) }) } } }
    Column(pad.padding(top = 18.dp)) { Line("Выручка и прибыль", "Квартальный отчёт и акции", ico = "money", onClick = { nav.go("money") }); Rule(); Line("Сравнить телефоны", "Рядом и на одном графике", ico = "compare", onClick = { nav.go("compare") }) }
}

private class CtryView(val shares: List<Rk>, val top: List<Rk>, val n: Long, val os: List<Pair<String, Double>>, val time: String, val shells: List<Pair<String, Double>>)
@Composable
fun ColumnScope.CountryStat(c: Int) {
    val nav = nav; val sh = sheets; val p = pal; val x = Catalog.countries[c]
    val v = live(c, 5) { e -> val w = e.w; val s = LongArray(w.brands.size); val m = ArrayList<Pair<Model, Long>>(); var tot = 0L; for (r in w.plan) { val n = r.plan[c]; if (n > 0) { s[w.models[r.model].brand] += n; tot += n; m += w.models[r.model] to n } }; val t = java.time.Instant.ofEpochMilli(w.t).atZone(x.zone)
        CtryView(s.indices.sortedByDescending { s[it] }.take(7).filter { s[it] > 0 }.map { Rk(it, w.brands[it].name, s[it].toDouble(), Fmt.pct(s[it].toDouble() / tot.coerceAtLeast(1)), rgb(w.brands[it].color), it == w.player) }, m.sortedByDescending { it.second }.take(5).map { (a, n) -> Rk(a.id, a.name, n.toDouble(), Fmt.short(n), rgb(w.brands[a.brand].color), a.brand == w.player) }, w.models.sumOf { e.activeC(it.id, c) }, Stats.osShare(e, c) { when (it.family) { "ios" -> "iOS"; "harmony" -> "HarmonyOS"; else -> "Android" } }, "%d:%02d".format(t.hour, t.minute), Stats.osShare(e, c) { shellName(it.shell) }.take(5)) }
    Txt(x.name, Ty.big); if (v == null) { Wait(); return }; Txt("Там сейчас ${v.time}. Работают ${Fmt.short(v.n)} телефонов", c = p.dim)
    Txt("Кого покупают сегодня", Ty.head, m = Modifier.padding(top = 18.dp, bottom = 4.dp)); Rank(v.shares) { sh.hide(); nav.go("stats2", it) }
    Txt("Самые продаваемые", Ty.head, m = Modifier.padding(top = 18.dp, bottom = 4.dp)); Rank(v.top) { sh.hide(); nav.go("model", it) }
    Txt("Системы", Ty.head, m = Modifier.padding(top = 18.dp, bottom = 10.dp)); ShareStrip(v.os.mapIndexed { i, o -> Triple(o.first, o.second, p.series[i % p.series.size]) }); Txt("Оболочки: " + v.shells.joinToString(", ") { "${it.first} ${Fmt.pct(it.second, 0)}" }, Ty.small, p.dim, Modifier.padding(top = 10.dp))
    Spacer(Modifier.height(16.dp)); MainButton("Телефоны на карте", ico = "globe") { sh.hide(); nav.go("control") }
}
fun shellName(s: String): String { val i = s.indexOfFirst { it.isDigit() }; return if (i > 0) s.substring(0, i).trim() else s }

private class UpdStat(val sum: Long, val rolls: List<Pair<Int, Triple<String, Double, Long>>>, val curves: List<Pair<String, List<Pair<Double, Double>>>>, val fail: Double, val failPrev: Double, val latest: List<Triple<String, Double, Int>>, val fresh: List<Rk>, val best: List<Pair<String, DoubleArray>>)
@Composable
private fun UpdatesTab() {
    val nav = nav; val p = pal
    val v = live(Unit, 3) { e -> val w = e.w; val b = e.me!!; val rs = w.rollouts.filter { it.brand == b.id && it.total > 1 }; val ms = w.models.filter { it.brand == b.id && e.active(it.id) > 0 }; val n = ms.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0)
        val by = HashMap<Int, Double>(); for (m in ms) for (i in w.installs[m.id].orEmpty()) by.merge(i.ver, i.cnt.sum().toDouble()) { x, y -> x + y }
        UpdStat(rs.sumOf { Software.doneNow(it, w.t) }, rs.asReversed().take(12).map { it.id to Triple(it.title, Software.doneNow(it, w.t).toDouble() / it.total, it.failed) }, rs.takeLast(4).map { r -> r.title to (0 until r.curve.n).map { r.curve.day[it] / 60.0 to r.curve.v[it] / r.total.toDouble() } }, ms.sumOf { Software.failRate(e, it) * e.active(it.id) } / n, 0.0, by.entries.sortedByDescending { it.value }.take(6).map { Triple(w.vers[it.key].shell, it.value / n, it.key) }, speed(e), rs.asReversed().filter { it.before.size >= 5 && it.done > it.total / 10 }.take(4).map { it.title to doubleArrayOf(it.before[3], Software.snapshot(e, it)[3]) }) }
    if (v == null) { Wait(); return }
    Column(pad) { Count(v.sum.toDouble(), Ty.giant) { Fmt.short(it) }; Txt("раз телефоны получили твои обновления", c = p.dim); Txt(if (v.rolls.isEmpty()) "Ты ещё ничего не выпускал. Начни с того, о чём просят люди." else "Сейчас у твоих телефонов ${Fmt.num(v.fail, 1)} сбоев на 1000 устройств в неделю.", Ty.head.copy(fontWeight = Ty.body.fontWeight), m = Modifier.padding(top = 8.dp)) }
    if (v.curves.any { it.second.size > 2 }) { Section("Как быстро ставят"); Chart(v.curves.filter { it.second.size > 2 }.mapIndexed { i, x -> Ser(x.first, p.series[i % p.series.size], x.second) }, Plot.LINE, pad, fmt = { Fmt.pct(it, 0) }, x = { Fmt.dur((it * MIN).toLong()) }) }
    Section("Что стоит на телефонах"); Column(pad) { ShareStrip(v.latest.mapIndexed { i, x -> Triple(x.first, x.second, p.series[i % p.series.size]) }); for ((n, s, i) in v.latest.take(4)) Line(n, "${Fmt.pct(s)} парка", onClick = { nav.go("os", i) }) }
    if (v.best.isNotEmpty()) { Section("Польза обновлений"); Column(pad) { Txt("Сбоев на 1000 устройств в неделю, до и после", Ty.small, p.dim); for ((n, x) in v.best) BeforeAfter(n, x[0], x[1], false) } }
    Section("Кто быстрее обновляет"); Column(pad) { Txt("Доля телефонов со свежей системой", Ty.small, p.dim); Rank(v.fresh) { nav.go("stats2", it) } }
    if (v.rolls.isNotEmpty()) { Section("Все выпуски"); Column(pad) { for ((i, x) in v.rolls) Line(x.first, "Поставили ${Fmt.pct(x.second, 0)}, сбоев ${Fmt.short(x.third)}", ico = "update", onClick = { nav.go("rollout", i) }) } }
    Column(pad.padding(top = 14.dp)) { Soft("Приложения и функции", Modifier.fillMaxWidth(), "settings") { nav.go("module", -1) } }
}
/** Марки по доле телефонов на последней крупной версии. */
private fun speed(e: Engine): List<Rk> = e.w.brands.filter { e.brandActive(it.id) > 1_000_000 || it.id == e.w.player }.map { b -> val l = Software.latest(e.w, b.id); var a = 0.0; var n = 0.0; for (m in e.w.models) if (m.brand == b.id) for (i in e.w.installs[m.id].orEmpty()) { val c = i.cnt.sum().toDouble(); n += c; if (e.w.vers[i.ver].major == l.major) a += c }; b to if (n > 0) a / n else 0.0 }.sortedByDescending { it.second }.let { l -> l.take(8) + l.filter { it.first.id == e.w.player && l.indexOf(it) >= 8 } }.map { (b, s) -> Rk(b.id, b.name, s, Fmt.pct(s, 0), rgb(b.color), b.id == e.w.player) }

private class OsStat(val fam: List<Pair<String, Double>>, val andr: List<Pair<String, Double>>, val ios: List<Pair<String, Double>>, val shells: List<Pair<String, Double>>, val vers: List<Triple<Int, String, Double>>, val hist: List<Pair<String, List<Pair<Double, Double>>>>, val fresh: Double, val old: Double, val sec: List<Rk>)
@Composable
private fun OsTab() {
    val nav = nav; val p = pal; val sh = sheets; var c by rememberSaveable { mutableIntStateOf(-1) }; var what by rememberSaveable { mutableIntStateOf(0) }
    val v = live(c, 5) { e -> val w = e.w; fun f(x: OsVer) = when (x.family) { "ios" -> "iOS"; "harmony" -> "HarmonyOS"; else -> "Android" }
        fun only(k: String) = Stats.osShare(e, c) { if (it.family == k) "${it.major}" else "" }.filter { it.first.isNotEmpty() }.let { l -> val s = l.sumOf { it.second }.coerceAtLeast(1e-9); l.map { (if (k == "ios") "iOS " else "Android ") + it.first to it.second / s } }
        val keys = w.hist.keys.filter { it.startsWith("os:") }.sortedByDescending { w.hist[it]!!.last() }.take(6)
        var fr = 0.0; var old = 0.0; var tot = 0.0; for (m in w.models) { val a = e.active(m.id).toDouble(); tot += a; fr += a * m.fresh; if (!Software.supported(m, w.t)) old += a }
        val sec = w.brands.filter { e.brandActive(it.id) > 3_000_000 || it.id == w.player }.map { b -> val ms = w.models.filter { it.brand == b.id }; val n = ms.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0); b to ms.sumOf { e.active(it.id) * it.fresh } / n }.sortedByDescending { it.second }.take(8)
        OsStat(Stats.osShare(e, c, ::f), only("android"), only("ios"), Stats.osShare(e, c) { shellName(it.shell) }, Stats.osShare(e, c) { "${it.id}" }.take(12).map { Triple(it.first.toInt(), w.vers[it.first.toInt()].shell, it.second) }, keys.map { k -> News0.osName(k) to w.hist[k]!!.let { h -> (0 until h.n).map { h.day[it].toDouble() to h.v[it].toDouble() } } }, fr / tot, old / tot, sec.map { (b, s) -> Rk(b.id, b.name, s, Fmt.pct(s, 0), rgb(b.color), b.id == w.player) }) }
    if (v == null) { Wait(); return }
    val names = listOf("Все", "Android", "iOS", "Оболочки"); val cur = when (what) { 1 -> v.andr; 2 -> v.ios; 3 -> v.shells; else -> v.fam }
    Column(pad) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) { Column(Modifier.weight(1f)) { Txt(Fmt.pct(cur.firstOrNull()?.second ?: 0.0), Ty.giant); Txt("${cur.firstOrNull()?.first ?: ""}, ${if (c < 0) "весь мир" else Catalog.countries[c].name}", c = p.dim) }; Soft(if (c < 0) "Страна" else "Весь мир", ico = "globe") { if (c >= 0) c = -1 else sh.show { OneOf("Какая страна", Catalog.countries.sortedByDescending { it.active }.map { it.i to it.name }) { c = it; sh.hide() } } } }; Spacer(Modifier.height(14.dp)); Seg(names, what) { what = it }; Spacer(Modifier.height(14.dp)); ShareStrip(cur.take(8).mapIndexed { i, x -> Triple(x.first, x.second, p.series[i % p.series.size]) }); Spacer(Modifier.height(10.dp)); Rank(cur.take(10).mapIndexed { i, x -> Rk(i, x.first, x.second, Fmt.pct(x.second), p.series[i % p.series.size]) }) }
    if (v.hist.any { it.second.size > 1 }) { Section("Как меняются версии"); Chart(v.hist.mapIndexed { i, x -> Ser(x.first, p.series[i % p.series.size], x.second) }, Plot.STACK, pad, fmt = { Fmt.short(it) }, x = ::dayText) }
    Section("Самые частые версии"); Column(pad) { for ((i, n, s) in v.vers) { Line(n, "${Fmt.pct(s)} телефонов", onClick = { nav.go("os", i) }); Rule() }; Spacer(Modifier.height(12.dp)); Soft("Сравнить две версии", Modifier.fillMaxWidth(), "compare") { nav.go("oscmp", v.vers.getOrNull(0)?.first ?: -1, v.vers.getOrNull(1)?.first ?: -1) } }
    Section("Безопасность"); Column(pad) { Facts(Fmt.pct(v.fresh, 0) to "телефонов со свежей защитой", Fmt.pct(v.old, 0) to "уже без поддержки"); Spacer(Modifier.height(12.dp)); Txt("Кто бережёт владельцев", Ty.head); Rank(v.sec) { nav.go("stats2", it) } }
}

private class HealthView(val h: Stats.Health, val top: List<Triple<Int, Long, Int>>, val surv: List<Pair<String, List<Pair<Double, Double>>>>, val rel: List<Rk>, val weak: Double, val defects: List<Triple<Int, String, String>>, val curve: List<Pair<Double, Double>>, val name: String)
@Composable
private fun HealthTab() {
    val nav = nav; val p = pal; var all by rememberSaveable { mutableStateOf(false) }
    val v = live(all, 2) { e -> val w = e.w; val b = e.me!!; val h = Stats.health(e, { all || it.brand == b.id }); val ms = w.models.filter { (all || it.brand == b.id) && e.active(it.id) > 0 }
        val top = h.byFault.indices.sortedByDescending { h.byFault[it] * (2 + Catalog.faults[it].severity) }.take(6).filter { h.byFault[it] > 0 }.map { f -> Triple(f, h.byFault[f], ms.maxByOrNull { Faults.stock(it, f, w.t) }?.id ?: -1) }
        val an = ms.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0)
        HealthView(h, top, ms.filter { !it.old && w.t - it.release > 500 * DAY }.sortedByDescending { e.active(it.id) }.take(4).map { m -> m.name to Stats.survival(e, m).groupBy { (it.first * 4).toInt() }.map { (k, l) -> k / 4.0 to l.map { it.second }.average() }.sortedBy { it.first } }.filter { it.second.size > 2 }, w.brands.filter { e.brandActive(it.id) > 3_000_000 || it.id == b.id }.map { x -> val l = w.models.filter { it.brand == x.id && !it.old }; val n = l.sumOf { e.active(it.id).toDouble() }; x to if (n > 0) 1 - l.sumOf { e.active(it.id) * Stats.faultyShare(e, it) } / n else 0.0 }.filter { it.second > 0 }.sortedByDescending { it.second }.take(8).map { (x, s) -> Rk(x.id, x.name, s, Fmt.pct(s), rgb(x.color), x.id == b.id) }, ms.sumOf { e.active(it.id) * Stats.badBatteryShare(e, it) } / an, w.defects.filter { it.known && it.fixed < .97 && (all || w.models[it.model].brand == b.id) }.takeLast(5).map { Triple(it.model * 100 + it.fault, "${w.models[it.model].name}: ${Fmt.lower(Catalog.faults[it.fault].name)}", "${it.factory}, поставщик ${it.supplier}. Исправлено ${Fmt.pct(it.fixed, 0)}") }, w.hist["bad:${b.id}"]?.let { s -> (0 until s.n).map { s.day[it].toDouble() to 1.0 - s.v[it] } } ?: emptyList(), b.name) }
    if (v == null) { Wait(); return }; val h = v.h
    Column(pad) { Row { Column(Modifier.weight(1f)) { Txt(Fmt.pct(h.work.toDouble() / h.total.coerceAtLeast(1)), Ty.giant); Txt(if (all) "телефонов мира исправны" else "телефонов ${v.name} исправны", c = p.dim) }; Txt(if (all) "Моя марка" else "Весь мир", Ty.small, p.accent, Modifier.tap { all = !all }.padding(8.dp)) }; Spacer(Modifier.height(14.dp)); HealthStrip(h.work, h.faulty, h.off, h = 22.dp); Facts(Fmt.short(h.frozen) to "зависли или в перезагрузке", Fmt.short(h.repair) to "в ремонте", Fmt.short(h.dead) to "вышли из строя", m = Modifier.padding(top = 16.dp)) }
    Section("Частые причины"); for ((f, n, m) in v.top) FaultRow(f, n.toDouble() / h.total.coerceAtLeast(1), n, !all, pad) { if (m >= 0) nav.go("fault", m, f) }
    if (!all && v.curve.size > 2) { Section("Доля исправных по дням"); Chart(listOf(Ser("", p.good, v.curve)), Plot.LINE, pad, zero = false, fmt = { Fmt.pct(it) }, x = ::dayText) }
    if (v.surv.isNotEmpty()) { Section("Сколько доживает"); Chart(v.surv.mapIndexed { i, x -> Ser(x.first, p.series[i % p.series.size], x.second) }, Plot.LINE, pad, zero = false, fmt = { Fmt.pct(it, 1) }, x = { "${Fmt.num(it, 1)} г." }) }
    Section("Батареи"); Column(pad) { Txt("${Fmt.pct(v.weak, 0)} телефонов пора менять батарею", Ty.title); Txt("В ней осталось меньше 80% от новой.", c = p.dim); Spacer(Modifier.height(10.dp)); Bar(v.weak.toFloat(), p.warn, h = 12.dp) }
    if (v.defects.isNotEmpty()) { Section("Проблемные партии"); Column(pad) { for ((k, a, b) in v.defects) Line(a, b, ico = "factory", tint = p.bad, onClick = { nav.go("fault", k / 100, k % 100) }) } }
    Section("Надёжность марок"); Column(pad) { Txt("Доля исправных среди телефонов последних лет", Ty.small, p.dim); Rank(v.rel) { nav.go("stats2", it) } }
}

private class PeopleView(val n: Long, val sat: Double, val loyal: Double, val from: List<Triple<Int, String, Double>>, val to: List<Triple<Int, String, Double>>, val cols: Map<Int, Color>, val hist: List<Pair<Double, Double>>, val satH: List<Pair<Double, Double>>, val why: Pair<String, String>, val d: Double, val name: String)
@Composable
private fun PeopleTab() {
    val nav = nav; val p = pal
    val v = live(Unit, 3) { e -> val w = e.w; val b = e.me!!; fun ser(k: String) = w.hist[k]?.let { h -> (0 until h.n).map { h.day[it].toDouble() to h.v[it].toDouble() } } ?: emptyList()
        val a = ser("a:${b.id}"); val (g, bd) = Game.topics(e, b.id)
        fun fl(l: List<Flow>, k: (Flow) -> Int) = l.groupBy(k).map { (i, x) -> Triple(i, w.brands[i].name, x.sumOf { it.n }) }.sortedByDescending { it.third }.take(5)
        PeopleView(e.brandActive(b.id), e.brandSat(b.id), b.loyalty, fl(w.flows.filter { it.to == b.id && it.from != b.id }) { it.from }, fl(w.flows.filter { it.from == b.id && it.to != b.id }) { it.to }, w.brands.associate { it.id to rgb(it.color) }, a, ser("sat:${b.id}"), (g.firstOrNull()?.first ?: "цена") to (bd.firstOrNull()?.first ?: "цена"), if (a.size > 7) a.last().second - a[a.size - 8].second else 0.0, b.name) }
    if (v == null) { Wait(); return }
    Column(pad) { Count(v.n.toDouble(), Ty.giant) { Fmt.short(it) }; Txt("людей ходят с ${v.name}", c = p.dim); if (abs(v.d) > 1) Txt("За неделю их стало ${if (v.d > 0) "больше" else "меньше"} на ${Fmt.short(abs(v.d).toLong())}", Ty.head.copy(fontWeight = Ty.body.fontWeight), m = Modifier.padding(top = 8.dp)); Facts("${v.sat.toInt()} из 100" to "довольны телефоном", Fmt.pct(v.loyal / 100, 0) to "купят ту же марку снова", m = Modifier.padding(top = 18.dp)) }
    if (v.from.isNotEmpty() || v.to.isNotEmpty()) { Section("Кто пришёл и кто ушёл за месяц"); FlowPic(v.from, v.to, v.cols, v.name, pad); Column(pad.padding(top = 12.dp)) { Txt("Приходят за: ${Fmt.lower(v.why.first)}. Уходят из-за: ${Fmt.lower(v.why.second)}.", c = p.dim) } }
    else { Section("Кто пришёл и кто ушёл"); Txt("Первые переходы между марками появятся завтра, когда мир проживёт сутки.", c = p.dim, m = pad) }
    if (v.hist.size > 2) { Section("Сколько людей с тобой"); Chart(listOf(Ser("", p.accent, v.hist)), Plot.AREA, pad, zero = false, fmt = { Fmt.short(it) }, x = ::dayText); Section("Довольство по дням"); Chart(listOf(Ser("", p.good, v.satH)), Plot.LINE, pad, zero = false, fmt = { Fmt.num(it, 1) }, x = ::dayText) }
    Column(pad.padding(top = 18.dp)) { Line("Отзывы", "За что хвалят и на что жалуются", ico = "msg", onClick = { nav.go("reviews") }); Rule(); Line("Чего хотят люди", ico = "bulb", onClick = { nav.go("wishes") }) }
}
/** Потоки покупателей: слева откуда пришли, справа куда ушли. */
@Composable
private fun FlowPic(a: List<Triple<Int, String, Double>>, b: List<Triple<Int, String, Double>>, c: Map<Int, Color>, name: String, m: Modifier) {
    val p = pal; val calm = LocalCalm.current; val k = remember { Animatable(if (calm) 1f else 0f) }; LaunchedEffect(Unit) { k.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }; val h = (max(a.size, b.size) * 58).coerceAtLeast(120).dp
    Box(m.fillMaxWidth().height(h)) {
        Canvas(Modifier.fillMaxSize()) { val mx = max(a.sumOf { it.third }, b.sumOf { it.third }).coerceAtLeast(1.0); val hh = size.height; val mid = 14.dp.toPx(); val full = hh * .8f; val ax = size.width * .30f; val bx = size.width * .70f
            fun side(l: List<Triple<Int, String, Double>>, left: Boolean) { var y0 = (hh - (l.sumOf { it.third } / mx * full).toFloat()) / 2; l.forEachIndexed { i, x -> val t = (x.third / mx * full).toFloat().coerceAtLeast(2f); val t1 = t.coerceAtMost(hh / l.size * .8f); val y1 = hh * (i + .5f) / l.size - t1 / 2; val c0 = center.x + if (left) -mid else mid; val x1 = if (left) ax else bx; val e = c0 + (x1 - c0) * k.value; val q = Path().apply { moveTo(c0, y0); cubicTo((c0 + e) / 2, y0, (c0 + e) / 2, y1, e, y1); lineTo(e, y1 + t1); cubicTo((c0 + e) / 2, y1 + t1, (c0 + e) / 2, y0 + t, c0, y0 + t); close() }; drawPath(q, (c[x.first] ?: p.accent).copy(alpha = .62f)); y0 += t } }
            side(a, true); side(b, false); drawRoundRect(p.accent, Offset(center.x - mid, hh * .08f), Size(mid * 2, hh * .84f), CornerRadius(mid)) }
        Column(Modifier.fillMaxHeight().fillMaxWidth(.29f), Arrangement.SpaceAround) { for (x in a) Column { Txt(x.second, Ty.small, lines = 1); Txt("+${Fmt.short(x.third.toLong())}", Ty.head, p.good, lines = 1) } }
        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.28f), Arrangement.SpaceAround, Alignment.End) { for (x in b) Column(horizontalAlignment = Alignment.End) { Txt(x.second, Ty.small, lines = 1); Txt("−${Fmt.short(x.third.toLong())}", Ty.head, p.bad, lines = 1) } }
    }
}

private class BrandStat(val b: Brand, val place: Int, val rep: List<Pair<Double, Double>>, val shr: List<Pair<Double, Double>>, val log: List<Triple<Long, String, Int>>, val sold: Long, val best: Pair<String, Int>?, val hit: Pair<String, Long>?)
@Composable
private fun BrandTab() {
    val nav = nav; val p = pal
    val v = live(Unit, 5) { e -> val w = e.w; val b = e.me!!; fun ser(k: String) = w.hist[k]?.let { h -> (0 until h.n).map { h.day[it].toDouble() to h.v[it].toDouble() } } ?: emptyList()
        val ms = w.models.filter { it.brand == b.id && !it.old }; val l = Stats.now(e)
        BrandStat(b, w.brands.filter { !it.exited }.sortedByDescending { it.rep }.indexOfFirst { it.id == b.id } + 1, ser("rep:${b.id}"), ser("sh:${b.id}"), (w.news.filter { it.brand == b.id && it.big }.map { Triple(it.t, it.title, it.id) } + ms.filter { it.release <= w.t }.map { Triple(it.release, "Вышел ${it.name}", -1 - it.id) }).sortedByDescending { it.first }.take(18), b.money[9].toLong(), ms.filter { it.press > 0 }.maxByOrNull { it.press }?.let { it.name to it.press }, ms.map { it.name to Stats.soldTotal(e, it, l) }.maxByOrNull { it.second }) }
    if (v == null) { Wait(); return }; val b = v.b
    Column(pad) { Txt("${b.rep.toInt()}", Ty.giant); Txt("репутация из 100, ${v.place}-е место среди марок", c = p.dim); Facts("${b.trust.toInt()}" to "доверие людей", "$" + Fmt.num(b.shares, 0) to "цена акции", if (b.record > 0) Fmt.short(b.record) to "рекорд за день" else "—" to "рекорд за день", m = Modifier.padding(top = 18.dp)) }
    if (v.rep.size > 2) { Section("Репутация"); Chart(listOf(Ser("", p.accent, v.rep)), Plot.LINE, pad, zero = false, fmt = { Fmt.num(it, 1) }, x = ::dayText); Section("Акции"); Chart(listOf(Ser("", if (v.shr.last().second >= v.shr.first().second) p.good else p.bad, v.shr)), Plot.AREA, pad, zero = false, fmt = { "$" + Fmt.num(it, 1) }, x = ::dayText) }
    Section("Рекорды"); Column(pad) { v.best?.let { Line(it.first, "Лучшая оценка прессы: ${it.second}", ico = "trophy") }; v.hit?.let { if (it.second > 0) Line(it.first, "Самый продаваемый: ${Fmt.short(it.second)}", ico = "chart") }; Spacer(Modifier.height(10.dp)); Soft("Карточка с итогами", Modifier.fillMaxWidth(), "share") { nav.go("card") } }
    Section("История компании"); for ((t, s, id) in v.log) Row(pad.height(IntrinsicSize.Min).tap(scale = .99f) { if (id >= 0) nav.go("article", id) else nav.go("model", -1 - id) }) { Box(Modifier.width(16.dp).fillMaxHeight(), Alignment.TopCenter) { Box(Modifier.width(2.dp).fillMaxHeight().background(p.line)); Box(Modifier.padding(top = 6.dp).size(10.dp).background(if (id >= 0) p.accent else p.faint, CircleShape)) }; Column(Modifier.padding(start = 14.dp, bottom = 16.dp)) { Txt(s); Txt(whenText(t), Ty.small, p.dim) } }
}

/** Чужая марка: кто она, что продаёт, как идут дела. */
@Composable
fun RivalPage(id: Int) {
    val nav = nav; val p = pal; class V(val l: BrandLine?, val b: Brand, val share: Double, val pts: List<Pair<Double, Double>>, val ms: List<Triple<Int, String, Pic>>, val sat: Double, val rel: Double, val mine: Boolean)
    val v = live(id, 5) { e -> val w = e.w; val b = w.brands[id]; val l = Stats.now(e); val ms = w.models.filter { it.brand == id && it.onSale }.sortedByDescending { l.day[it.id] }; val h = Stats.health(e, { it.brand == id }); V(null, b, Stats.marketShare(e, 7).first { it.first == id }.second, salesPoints(e, "b$id", 1), ms.take(24).map { Triple(it.id, "${it.name}\n${Fmt.price(it.price)}", picOf(b, it)) }, e.brandSat(id), h.work.toDouble() / h.total.coerceAtLeast(1), id == w.player) }
    Page(v?.b?.name ?: "", v?.b?.style?.let { Fmt.cap(it) }, main = if (v == null) null else if (v.mine) ({ MainButton("Мой бренд") { nav.go("brand") } }) else ({ MainButton("Его телефоны на карте", ico = "globe") { nav.go("control", id) } })) {
        if (v == null) { item { Wait() }; return@Page }; val b = v.b
        item { Column(pad) { Txt(Fmt.pct(v.share), Ty.giant); Txt("мировых продаж за неделю", c = p.dim); Facts("${b.rep.toInt()}" to "репутация", "${v.sat.toInt()}" to "довольство", Fmt.pct(v.rel, 0) to "исправны", m = Modifier.padding(top = 16.dp)); Chart(listOf(Ser("", rgb(b.color), v.pts)), Plot.BARS, Modifier.padding(top = 18.dp), h = 150.dp, fmt = { Fmt.short(it) }, x = ::clockText); Txt("Продажи за 24 часа. Конёк марки: ${Fmt.lower(b.strength)}.", Ty.small, p.dim) } }
        item { Section("Что продаёт") }
        items((v.ms.size + 2) / 3) { r -> Row(Modifier.padding(horizontal = 12.dp).padding(bottom = 16.dp)) { for (k in 0..2) { val x = v.ms.getOrNull(r * 3 + k); if (x == null) Spacer(Modifier.weight(1f)) else Column(Modifier.weight(1f).tap(Sfx.OPEN) { nav.go("model", x.first) }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.height(140.dp), Alignment.Center) { Thumb(x.third, if (x.third.spec.w > 100) 84.dp else 138.dp, Modifier.fly("phone${x.first}")) }; Txt(x.second.substringBefore('\n'), Ty.small, lines = 2, align = TextAlign.Center); Txt(x.second.substringAfter('\n'), Ty.tiny, p.dim) } } } }
    }
}
