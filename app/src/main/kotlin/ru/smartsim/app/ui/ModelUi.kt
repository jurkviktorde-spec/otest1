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

val periods = listOf("1 час", "24 часа", "7 дней", "30 дней", "Год", "Всё время")
fun dayText(d: Double): String { val x = Season.date((d * DAY).toLong()); return "${x.dayOfMonth} ${Fmt.months[x.monthValue - 1].take(3)}" }
fun monthText(d: Double): String { val x = Season.date((d * DAY).toLong()); return "${Fmt.monthsNom[x.monthValue - 1].take(3)} ${x.year % 100}" }
fun clockText(t: Double): String { val z = java.time.Instant.ofEpochMilli(t.toLong()).atZone(java.time.ZoneId.systemDefault()); return "%d:%02d".format(z.hour, z.minute) }
fun whenText(t: Long): String {
    val z = java.time.ZoneId.systemDefault(); val a = java.time.Instant.ofEpochMilli(t).atZone(z); val n = java.time.Instant.ofEpochMilli(core.now()).atZone(z); val d = java.time.temporal.ChronoUnit.DAYS.between(a.toLocalDate(), n.toLocalDate()); val ago = core.now() - t
    return when { ago in 0 until MIN -> "только что"; ago in 0 until HOUR -> "${ago / MIN} мин назад"; d == 0L -> "сегодня в %d:%02d".format(a.hour, a.minute); d == 1L -> "вчера в %d:%02d".format(a.hour, a.minute); else -> "${a.dayOfMonth} ${Fmt.months[a.monthValue - 1]}" + if (a.year != n.year) " ${a.year}" else "" }
}

/** Точки продаж за период. key: all, b<марка>, m<модель>. */
fun salesPoints(e: Engine, key: String, per: Int): List<Pair<Double, Double>> {
    val w = e.w
    return when (per) {
        0 -> Stats.minutes(e, key).map { it.first.toDouble() to it.second }
        1 -> Stats.hourly(e, key, 24).map { it.first.toDouble() to it.second }
        else -> {
            val id = key.drop(1).toIntOrNull() ?: -1; val h = when { key == "all" -> w.hist["u"]; key[0] == 'b' -> w.hist["u:$id"]; else -> w.models[id].sales }
            val n = when (per) { 2 -> 7; 3 -> 30; 4 -> 365; else -> 100_000 }; val live = Stats.now(e); val today = when { key == "all" -> live.total; key[0] == 'b' -> live.brandDay[id]; else -> live.day[id] }
            val l = ArrayList<Pair<Double, Double>>(); if (h != null) for (i in 0 until h.n) if (h.day[i] > w.planDay - n) l += h.day[i].toDouble() to h.v[i].toDouble()
            l += w.planDay.toDouble() to today.toDouble(); l
        }
    }
}
fun perText(per: Int): (Double) -> String = if (per < 2) ::clockText else if (per < 4) ::dayText else ::monthText

data class ModelView(val id: Int, val name: String, val brandId: Int, val brand: String, val color: Long, val pics: List<Pic>, val mine: Boolean, val price: Double, val price0: Double, val onSale: Boolean, val press: Int, val stars: Double, val today: Long, val sold: Long, val active: Long, val stock: Long, val orders: Long, val auto: Boolean, val release: Long, val support: Long,
    val faulty: Double, val top: List<Pair<Int, Double>>, val good: List<String>, val bad: List<String>, val cost: Double, val revenue: Double, val profit: Double, val eval: Eval, val cmp: List<Double>, val adsLevel: Int, val src: String, val real: Boolean, val shell: String, val live: Live, val pressBy: List<PressScore>, val fav: Boolean, val countries: Int, val revision: Int, val by: Boolean, val preorders: Long, val limits: List<String>)

fun modelView(e: Engine, id: Int): ModelView? {
    val w = e.w; val m = w.models.getOrNull(id) ?: return null; val b = w.brands[m.brand]; val live = Stats.now(e); val a = e.active(id).toDouble().coerceAtLeast(1.0); val ev = e.eval(m); val (g, n) = Press.reasons(e, m)
    val c = Press.compare(e, m); val own = ev.cats
    return ModelView(id, m.name, b.id, b.name, b.color, m.spec.colors.indices.map { picOf(b, m, it) }.ifEmpty { listOf(picOf(b, m)) }, m.brand == w.player, m.price, m.price0, m.onSale, m.press, m.stars, live.day[id], Stats.soldTotal(e, m, live), e.active(id), m.stock - (live.day[id] - (w.plan.firstOrNull { it.model == id }?.done?.sum() ?: 0)), m.orders, e.autoMake(b), m.release, m.support,
        Stats.faultyShare(e, m), (0 until NF).map { it to Faults.stock(m, it, w.t) / a }.sortedByDescending { it.second * (3 + Catalog.faults[it.first].severity) }.take(4), g, n, e.costOf(m), m.revenue, m.profit, ev, List(6) { (own[it] - c[it]).coerceIn(5.0, 100.0) }, Game.adsLevel(m), m.src, m.real, w.vers[Software.latest(w, b.id).id].shell, Faults.live(e, m), m.pressBy.toList(), w.own["model$id"]?.fav == true, m.countries.size, m.revision, m.byPlayer, m.preorders,
        listOf(Lim.CHARGE to "Заряд до 80%", Lim.NO5G to "Без 5G", Lim.SAVE to "Экономия", Lim.LOCK to "Блокировка", Lim.FN_OFF to "Часть функций выключена", Lim.CAM to "Камера выключена").filter { m.limits[it.first] > .02f }.map { "${it.second}: ${Fmt.pct(m.limits[it.first].toDouble(), 0)}" })
}

@Composable
fun ModelPage(id: Int) {
    val v = live(id, 1) { modelView(it, id) ?: Unit } as? ModelView; val nav = nav; val sh = sheets; val p = pal
    var col by rememberSaveable { mutableIntStateOf(0) }; var tab by rememberSaveable { mutableIntStateOf(0) }
    Page(v?.name ?: "", v?.let { if (it.mine) "Твоя модель" else it.brand }, actions = {
        if (v != null) { IcoBtn("star", if (v.fav) "Убрать из избранного" else "В избранное", c = if (v.fav) Color(0xFFF2A81D) else p.ink) { core.go { Control.own(it, "model$id").let { o -> o.fav = !o.fav } } }; IcoBtn("compare", "Сравнить") { nav.go("compare", id) } }
    }, main = v?.let { { if (it.mine && it.onSale) MainButton("Цена, реклама, тираж", ico = "money") { nav.go("sales", id) } else if (it.mine) MainButton("Вернуть в продажу", ico = "play") { core.go { e -> Game.resume(e, e.w.models[id]) } } else MainButton("Сделать лучше", ico = "plus") { nav.go("make", id) } } }) {
        if (v == null) { item { Wait() }; return@Page }
        item {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg)))) { Turntable(v.pics[col.coerceIn(v.pics.indices)], Modifier.fillMaxWidth().height(350.dp).fly("phone$id")) }
            Row(Modifier.fillMaxWidth(), Arrangement.Center) { v.pics.forEachIndexed { i, x -> Box(Modifier.size(44.dp).tap(Sfx.TICK, label = "Цвет ${i + 1}") { col = i }.padding(7.dp).border(2.dp, if (i == col) p.ink else Color.Transparent, CircleShape).padding(4.dp).background(x.body, CircleShape).border(1.dp, p.line, CircleShape)) } }
        }
        item {
            Row(pad.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt(Fmt.price(v.price), Ty.big); Txt(if (v.price < v.price0 * .97) "на старте ${Fmt.price(v.price0)}" else if (v.onSale) "в продаже" else "снят с продажи", Ty.small, p.dim) }
                if (v.press > 0) Score(v.press, 74.dp) { sh.show { PressSheet(v) } }
            }
            Row(pad.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Stars(v.stars.toFloat(), s = 18.dp); Spacer(Modifier.width(9.dp)); Txt("${Fmt.num(v.stars, 1)} от покупателей", Ty.body, p.dim); Spacer(Modifier.weight(1f)); if (v.revision > 1) Tag("Ревизия ${v.revision}") }
            if (v.limits.isNotEmpty()) FlowRow(pad.padding(top = 10.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { for (x in v.limits) Tag(x, p.warn) }
            Facts(Fmt.short(v.sold) to "продано", Fmt.short(v.active) to "работают сейчас", (if (v.onSale) Fmt.grouped(v.today) else "—") to "сегодня", m = pad.padding(top = 22.dp))
            if (v.mine && v.onSale && !v.auto) Txt(if (v.stock <= 0) "Склад пуст, покупатели уходят" else "На складе ${Fmt.short(v.stock.coerceAtLeast(0))}" + if (v.orders > 0) ", ещё ${Fmt.short(v.orders)} в производстве" else "", Ty.small, if (v.stock <= 0) p.bad else p.dim, pad.padding(top = 8.dp))
        }
        item { Seg(listOf("Продажи", "Надёжность", "Телефон"), tab, pad.padding(top = 26.dp, bottom = 16.dp)) { tab = it } }
        when (tab) {
            0 -> item { ModelSales(id, v) }
            1 -> item { ModelHealth(v) }
            else -> item { ModelSpec(v) }
        }
        item {
            Column(pad.padding(top = 18.dp)) {
                Line("Отзывы", "За что хвалят и на что жалуются", ico = "msg", onClick = { nav.go("reviews", id) }); Rule()
                Line("Где эти телефоны", "Карта, города и отдельные владельцы", ico = "globe", onClick = { nav.go("control", v.brandId, id) }); Rule()
                Line("Взять в руки", "Живой экран с приложениями", ico = "phone", onClick = { nav.go("hand", s = "demo.$id") })
                if (v.mine) { Rule(); Line("Взять за основу", "Следующая версия, Pro или Lite", ico = "plus", onClick = { nav.go("make", id) }) }
            }
        }
    }
}

@Composable
fun Score(s: Int, d: Dp, m: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val p = pal; val c = if (s >= 85) p.good else if (s >= 70) p.accent else if (s >= 55) p.warn else p.bad; val calm = LocalCalm.current; val k = remember { Animatable(if (calm) 1f else 0f) }; LaunchedEffect(s) { k.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Box(m.size(d).then(if (onClick != null) Modifier.tap(label = "Оценка прессы $s", onClick = onClick) else Modifier), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val w = size.width * .085f; val a = Offset(w / 2, w / 2); val z = Size(size.width - w, size.height - w); drawArc(p.raise, 135f, 270f, false, a, z, style = Stroke(w, cap = StrokeCap.Round)); drawArc(c, 135f, 270f * s / 100 * k.value, false, a, z, style = Stroke(w, cap = StrokeCap.Round)) }
        Txt("${(s * k.value).roundToInt()}", Ty.big.copy(fontSize = Ty.big.fontSize * (d.value / 84f)), lines = 1)
    }
}

@Composable
private fun ColumnScope.PressSheet(v: ModelView) {
    Txt("Пресса: ${v.press} из 100", Ty.title); Spacer(Modifier.height(10.dp))
    for (x in v.good.take(3)) Reason(x, true); for (x in v.bad.take(3)) Reason(x, false)
    if (v.pressBy.isNotEmpty()) Spacer(Modifier.height(12.dp))
    for (x in v.pressBy) Row(Modifier.padding(vertical = 8.dp)) { Txt("${x.score}", Ty.title, m = Modifier.width(48.dp)); Column(Modifier.weight(1f)) { Txt(x.outlet, Ty.head); Txt("«${x.quote}»", Ty.small, pal.dim) } }
    if (v.pressBy.isEmpty()) Txt("Балл посчитан из характеристик, цены и соседей по полке. Отдельных обзоров у этой модели нет: она вышла до начала игры.", Ty.small, pal.dim, Modifier.padding(top = 10.dp))
}
@Composable fun Reason(t: String, good: Boolean) = Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Icon(if (good) "check" else "minus", c = if (good) pal.good else pal.bad, s = 19.dp, w = 2.4f); Spacer(Modifier.width(10.dp)); Txt(t) }

@Composable
private fun ModelSales(id: Int, v: ModelView) {
    var per by rememberSaveable { mutableIntStateOf(if (v.mine) 1 else 3) }; val p = pal; val nav = nav
    val pts = live(id to per, 5) { salesPoints(it, "m$id", per) }
    Chips(periods, per) { per = it }
    Chart(listOf(Ser("", p.accent, pts ?: emptyList())), if (per in 1..3) Plot.BARS else Plot.AREA, pad.padding(top = 14.dp), fmt = { Fmt.short(it) }, x = perText(per))
    if (v.mine) Column(pad.padding(top = 20.dp)) {
        Facts(Fmt.money(v.revenue) to "выручка", Fmt.money(v.profit) to "прибыль", Fmt.price(v.price * .85 - v.cost) to "с телефона")
        val rows = live(id, 30) { e -> val cs = LongArray(Catalog.nC); for (r in e.w.plan) if (r.model == id) for (c in cs.indices) cs[c] += r.plan[c]; cs.indices.sortedByDescending { cs[it] }.take(5).filter { cs[it] > 0 }.map { Rk(it, Catalog.countries[it].name, cs[it].toDouble(), Fmt.short(cs[it])) } }
        if (!rows.isNullOrEmpty()) { Txt("Где покупают сегодня", Ty.head, m = Modifier.padding(top = 24.dp, bottom = 4.dp)); Rank(rows) }
        val col = live(id, 60) { e -> val s = e.w.models[id]; val n = s.spec.colors.size; List(n) { i -> i to (0 until 400).count { k -> (Rnd.u(e.w.seed, id.toLong(), k.toLong(), 5) * n).toInt() == i } / 400.0 } }
        if (col != null && col.size > 1) { Txt("Какие цвета берут", Ty.head, m = Modifier.padding(top = 22.dp, bottom = 10.dp)); ShareStrip(col.map { (i, x) -> Triple("Цвет ${i + 1}", x, v.pics[i.coerceIn(v.pics.indices)].body) }) }
    }
    Column(pad) { Soft("Сравнить запуски на одном графике", Modifier.padding(top = 16.dp).fillMaxWidth(), "compare") { nav.go("compare", id) } }
}

@Composable
private fun ModelHealth(v: ModelView) {
    val nav = nav; val p = pal; val sv = live(v.id, 60) { e -> Stats.survival(e, e.w.models[v.id]).filter { it.first >= 0 } }
    Column(pad) {
        Row(verticalAlignment = Alignment.CenterVertically) { Txt(Fmt.pct(1 - v.faulty), Ty.giant, if (v.faulty < .12) p.good else if (v.faulty < .2) p.warn else p.bad); Spacer(Modifier.width(12.dp)); Txt("телефонов работают без нареканий", Ty.body, p.dim, Modifier.weight(1f)) }
        Txt("Что случается чаще", Ty.head, m = Modifier.padding(top = 20.dp, bottom = 2.dp))
    }
    for ((f, s) in v.top) if (s > 0) FaultRow(f, s, (s * v.active).toLong(), v.mine, pad) { nav.go("fault", v.id, f) }
    if (sv != null && sv.size > 3) Column(pad.padding(top = 18.dp)) { Txt("Сколько доживает", Ty.head, m = Modifier.padding(bottom = 6.dp)); Chart(listOf(Ser("ещё в строю", p.accent, sv.groupBy { (it.first * 4).toInt() }.map { (k, l) -> k / 4.0 to l.map { it.second }.average() }.sortedBy { it.first })), Plot.LINE, h = 140.dp, fmt = { Fmt.pct(it, 0) }, x = { "${Fmt.num(it, 1)} г." }) }
}

@Composable
fun FaultRow(f: Int, share: Double, n: Long, fix: Boolean, m: Modifier = Modifier, onClick: () -> Unit) {
    val i = Catalog.faults[f]; val p = pal
    Row(m.fillMaxWidth().tap(scale = .985f, onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background((if (i.severity >= 7) p.bad else p.warn).copy(alpha = .15f), RoundedCornerShape(14.dp)), Alignment.Center) { Icon(faultIcon(i), c = if (i.severity >= 7) p.bad else p.warn, s = 22.dp) }
        Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Txt(i.name, Ty.head, lines = 1); Txt("${Fmt.short(n)} · ${Fmt.pct(share)} телефонов", Ty.small, p.dim, lines = 1) }
        Txt(if (fix) "Исправить" else "Почему", Ty.head.copy(fontSize = Ty.small.fontSize), p.accent)
    }
}
fun faultIcon(f: FaultInfo) = when (f.fx) { "freeze", "slow" -> "perf"; "crash" -> "launcher"; "reboot", "bootloop" -> "reboot"; "drain", "batjump", "swell", "nocharge", "slowchg" -> "batprotect"; "hot" -> "thermal"; "nonet" -> "modem"; "nowifi" -> "wifi"; "nobt" -> "bluetooth"; "nocam" -> "camera"; "nofinger" -> "fingerprint"; "nosound" -> "sound"; "nonotif" -> "bell"; "full" -> "files"; "nonfc" -> "nfc"; "nogps" -> "gps"; "water" -> "drop"; "crack", "line", "burn", "pixels" -> "phone"; "dead" -> "chip"; "hinge" -> "bend"; else -> "wrench" }

@Composable
private fun ModelSpec(v: ModelView) {
    val e = v.eval; val s = v.pics[0].spec; val p = pal; val l = v.live
    Column(pad) {
        Radar(Press.catNames, e.cats.toList(), v.cmp, Modifier.fillMaxWidth().height(250.dp)); Txt("Пунктир: средний телефон за эти деньги", Ty.small, p.faint, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(14.dp))
        Plain("autobright", if (s.nits >= 2500) "Экран яркий даже на солнце" else if (s.nits >= 1200) "Экран хорошо виден на улице" else "Экран тусклый на солнце", "${Fmt.num(s.diag.toDouble())}″, ${s.hz} Гц")
        Plain("batprotect", if (l.hours >= 14) "Хватает на два дня" else if (l.hours >= 9) "Спокойно доживает до вечера" else "К вечеру просит зарядку", "${Fmt.num(l.hours)} ч экрана")
        Plain("camera", if (l.photo >= 85) "Снимает отлично и ночью" else if (l.photo >= 65) "Хорошие фото днём" else "Камера для документов", "${l.photo.toInt()} из 100")
        Plain("perf", if (l.smooth >= 88) "Летает в любых играх" else if (l.smooth >= 70) "Быстрый в обычных делах" else "Иногда задумывается", "${l.smooth.toInt()} из 100")
        Plain("thermal", if (l.heat >= 75) "Заметно греется" else if (l.heat >= 55) "Тёплый под нагрузкой" else "Почти не греется", "")
        Plain("update", if (v.support > core.now()) "Обновления до ${Season.date(v.support).let { "${Fmt.monthsNom[it.monthValue - 1]} ${it.year}" }}" else "Обновления закончились", v.shell)
        Pro { SpecTable(s, e, if (v.mine) v.cost else null); if (v.real) Row(verticalAlignment = Alignment.CenterVertically) { Txt(if (v.src == "sim") "Модель придумана симуляцией" else "Откуда характеристики", Ty.small, p.dim); Why(if (v.src == "sim") "Эту модель выпустил ИИ конкурента внутри игры." else "Дата, цена и основные характеристики собраны по открытым источникам: Wikipedia, новости и страницы анонсов. Построчно с сайтом производителя не сверялись.", if (v.src == "sim") Src.SIM else Src.GUESS) } }
    }
}
@Composable fun Plain(ico: String, t: String, sub: String) = Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Icon(ico, c = pal.accent, s = 22.dp); Spacer(Modifier.width(14.dp)); Txt(t, m = Modifier.weight(1f)); if (sub.isNotEmpty()) Txt(sub, Ty.small, pal.dim, Modifier.padding(start = 8.dp)) }

/** «Для профи»: сложное спрятано, выбор запоминается. */
@Composable
fun Pro(m: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val on = core.prefs.pro; val r by animateFloatAsState(if (on) 180f else 0f, label = "pro")
    Column(m.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().tap { core.prefs.pro = !on }.clip(RoundedCornerShape(16.dp)).background(pal.raise).padding(16.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) { Txt("Для профи", Ty.head, m = Modifier.weight(1f)); Icon("down", Modifier.rotate(r), pal.dim, 19.dp) }
        AnimatedVisibility(on) { Column(Modifier.padding(top = 10.dp), content = content) }
    }
}

@Composable
fun KV(a: String, b: String) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { Txt(a, Ty.small, pal.dim, Modifier.weight(.42f)); Txt(b, Ty.small, m = Modifier.weight(.58f)) }

fun specRows(s: PhoneSpec, e: Eval): List<Pair<String, String>> = listOf(
    "Чип" to "${s.chipInfo.name}, ${s.chipInfo.nm} нм", "Память" to "${s.ram} ГБ ${s.comp(s.mem).name}", "Накопитель" to "${s.storage} ГБ ${s.comp(s.store).name}", "Экран" to "${s.comp(s.display).name} ${Fmt.num(s.diag.toDouble())}″, ${s.resText}, ${s.hz} Гц, ${s.nits} нит",
    "Камера" to "${s.mainMp} Мп, ${s.comp(s.sensor).name}, 1/${Fmt.num(s.mainInv.toDouble(), 2)}″" + (if (s.uwMp > 0) " + широкая ${s.uwMp} Мп" else "") + (if (s.teleMp > 0) " + зум ${Fmt.num(s.teleX.toDouble())}x ${s.teleMp} Мп" else "") + (if (s.tele2X > 0) " + зум ${Fmt.num(s.tele2X.toDouble())}x" else ""), "Фронтальная" to "${s.frontMp} Мп, ${Fmt.lower(s.cutout.title)}",
    "Батарея" to "${Fmt.grouped(s.mah.toLong())} мА·ч, ${Fmt.lower(s.comp(s.battery).name)}", "Зарядка" to "${s.watt} Вт" + if (s.wireless > 0) ", беспроводная ${s.wireless} Вт" else "", "Охлаждение" to s.comp(s.cool).name, "Связь" to "${s.comp(s.modem).name}, ${s.comp(s.wifi).name}" + if (s.nfc) ", NFC" else ", без NFC", "Сканер" to s.comp(s.finger).name, "Звук и вибрация" to "${s.comp(s.speaker).name}, ${Fmt.lower(s.comp(s.haptic).name)}",
    "Корпус" to "${s.comp(s.frame).name}, ${Fmt.lower(s.comp(s.back).name)}, ${s.comp(s.glass).name}" + if (s.hinge.isNotEmpty()) ", ${Fmt.lower(s.comp(s.hinge).name)}" else "", "Размер" to "${Fmt.num(s.h.toDouble())} × ${Fmt.num(s.w.toDouble())} × ${Fmt.num(s.d.toDouble())} мм, ${e.weight} г", "Защита" to if (s.ip > 0) "IP${s.ip}" else "нет", "AnTuTu 11" to "${Fmt.short(e.antutu * 1000)} баллов", "Geekbench 6" to "${e.single} / ${e.multi}", "Прочность" to "${e.strength.toInt()} из 100", "Ремонтопригодность" to "${e.repair.toInt()} из 100",
)
@Composable
fun SpecTable(s: PhoneSpec, e: Eval, cost: Double?) {
    for ((a, b) in specRows(s, e)) KV(a, b)
    if (cost != null) CostTable(e, cost)
}
@Composable
fun CostTable(e: Eval, cost: Double) {
    Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Txt("Себестоимость ${Fmt.price(cost)}", Ty.head); Why("Цены деталей собраны по публичным разборам себестоимости и умножены на текущий индекс цен памяти. Это оценка.", Src.GUESS) }
    val g = e.parts.groupBy { it.group }.map { it.key to it.value.sumOf { x -> x.cost } }.sortedByDescending { it.second }
    for (x in g) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Txt(x.first, Ty.small, pal.dim, Modifier.width(104.dp)); Bar((x.second / g[0].second).toFloat(), m = Modifier.weight(1f), h = 6.dp); Txt("$" + Fmt.num(x.second, 1), Ty.small, m = Modifier.width(58.dp), align = TextAlign.End) }
}

/** Цена, реклама, тираж и конец продаж на одном экране. */
@Composable
fun Sell(id: Int) {
    val v = live(id, 1) { modelView(it, id) ?: Unit } as? ModelView; val nav = nav; val p = pal; val sh = sheets
    if (v == null) { Page("") { item { Wait() } }; return }
    var price by remember { mutableDoubleStateOf(v.price) }; var ads by remember { mutableIntStateOf(v.adsLevel) }; var run by remember { mutableIntStateOf(2) }
    val lo = max(39.0, v.cost * .7); val hi = max(v.price0 * 1.5, v.cost * 3); val runs = listOf(50_000L, 200_000L, 500_000L, 1_000_000L, 3_000_000L, 10_000_000L)
    fun snap(x: Double) = if (x < 300) (x / 10).roundToInt() * 10.0 - 1 else (x / 25).roundToInt() * 25.0 - 1
    val cap = live(id, 30) { e -> e.w.brands[e.w.models[id].brand].factories.sumOf { it.perDay * it.lines } } ?: 1
    Page("Продажи", v.name, main = { MainButton("Готово", ico = "check") { val ch = price != v.price || ads != v.adsLevel; if (ch) core.go { e -> val m = e.w.models[id]; if (price != m.price) Game.price(e, m, price); if (ads != Game.adsLevel(m)) Game.ads(e, m, ads) }; nav.back() } }) {
        item {
            Row(pad.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt("Цена", Ty.small, p.dim); Txt(Fmt.price(price), Ty.giant); val pr = price * .85 - v.cost; Txt(if (pr >= 0) "${Fmt.price(pr)} с каждого телефона до налогов" else "Минус ${Fmt.price(-pr)} с каждого телефона", Ty.small, if (pr >= 0) p.good else p.bad) }; Thumb(v.pics[0], 130.dp, Modifier.fly("phone$id")) }
            SliderBar(((price - lo) / (hi - lo)).toFloat(), Modifier.padding(horizontal = 8.dp, vertical = 8.dp), "Цена") { price = snap(lo + (hi - lo) * it).coerceAtLeast(29.0) }
            Txt(when { price > v.eval.recommended * 1.35 -> "Дорого для такого набора. Купят в основном поклонники марки."; price < v.eval.recommended * .8 -> "Очень выгодная цена. Продажи вырастут, прибыли почти не будет."; else -> "Честная цена для такого телефона." }, Ty.small, p.dim, pad)
            Section("Реклама"); Seg(listOf("Нет", "Немного", "Много", "Везде"), ads, pad) { ads = it }
            Txt(listOf("О телефоне узнают только из обзоров.", "Интернет и витрины.", "Телевизор, блогеры, остановки.", "На каждом столбе. Дорого и громко.")[ads], Ty.small, p.dim, pad.padding(top = 8.dp))
            Section("Допечатать тираж"); if (v.auto) Txt("Сейчас этим занимается директор по производству. Можно добавить и вручную.", Ty.small, p.dim, pad.padding(bottom = 10.dp))
            Chips(runs.map { Fmt.short(it) }, run) { run = it }
            Column(pad.padding(top = 12.dp)) { Soft("Заказать ${Fmt.short(runs[run])}", Modifier.fillMaxWidth(), "factory") { core.go { e -> Game.reprint(e, e.w.models[id], runs[run]) }; say("Заказ принят. Завод отгрузит его примерно за ${Fmt.dur((runs[run].toDouble() / cap * DAY).toLong().coerceAtLeast(HOUR))}") } }
            Column(pad.padding(top = 26.dp)) {
                Line("Продлить поддержку на год", "Сейчас до ${Season.date(v.support).let { "${it.dayOfMonth} ${Fmt.months[it.monthValue - 1]} ${it.year}" }}", ico = "update", onClick = { core.go { e -> Game.support(e, e.w.models[id]) }; say("Поддержка продлена") }); Rule()
                Line("Снять с продажи", "Проданные телефоны останутся у людей", ico = "off", tint = p.bad, onClick = { sh.show { Txt("Снять ${v.name} с продажи?", Ty.title); Txt("Остатки уйдут со скидкой партнёрам. Вернуть модель можно в любой момент.", c = p.dim, m = Modifier.padding(vertical = 10.dp)); MainButton("Снять с продажи", c = p.bad, on = Color.White) { core.go { e -> Game.stop(e, e.w.models[id]) }; sh.hide(); nav.back() } } })
            }
        }
    }
}

data class FaultView(val model: ModelView, val share: Double, val n: Long, val perK: Double, val causes: List<Cause>, val plans: List<FixPlan>, val bugs: List<Bug>, val defects: List<Pair<Defect, Double>>, val factors: List<Pair<String, Double>>, val norm: Double, val byCountry: List<Pair<Int, Double>>, val busy: Boolean, val free: Boolean, val samples: List<String>)

/** Причина поломки простыми словами и решение одной кнопкой. */
@Composable
fun FaultPage(id: Int, f: Int) {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope(); val i = Catalog.faults[f]
    val v = live(id to f, 3) { e -> val m = e.w.models[id]; val a = e.active(id).toDouble().coerceAtLeast(1.0); val n = Faults.stock(m, f, e.w.t); val c = e.activeByCountry(id)
        FaultView(modelView(e, id)!!, n / a, n.toLong(), m.fRate[f] / a * 365250, Faults.causes(e, m, f), Doctor.plans(e, m, f), m.bugs.map { e.w.bugs[it.bug] }.filter { it.fault == f }, e.defectsOf(id).filter { it.fault == f && it.fixed < .97 }.map { it to e.defectShare(it) }, Faults.factors(e, m, f, Faults.ages(e, m, e.w.t), e.osMix(m).weight), i.base,
            c.indices.filter { c[it] > 1000 }.map { it to n * c[it] / a }.sortedByDescending { it.second }.take(4), e.w.jobs.any { it.upd?.kind == "hot" && it.brand == m.brand } || e.w.rollouts.any { it.brand == m.brand && it.kind == "hot" && it.state == 0 && it.target.model in intArrayOf(-1, id) }, (m.free[f] ?: 0) > e.w.t, emptyList()) }
    var found by rememberSaveable { mutableStateOf(false) }; var look by remember { mutableStateOf(false) }
    val best = v?.plans?.firstOrNull()
    fun fix(x: FixPlan) { sc.launch { val t = core.act { Doctor.run(it, x) }; core.sound.play(Sfx.GOOD); say(t) } }
    Page(i.name, v?.model?.name, main = when { v == null -> null
        !v.model.mine -> ({ MainButton("Открыть модель") { nav.go("model", id) } })
        !found -> ({ MainButton(if (look) "Ищем причину" else "Найти причину", ico = "search", enabled = !look) { look = true; sc.launch { delay(if (core.prefs.calm) 100 else 1500); core.sound.play(Sfx.GOOD); found = true; look = false } } })
        v.busy || v.free && i.hw -> ({ MainButton("Уже исправляем", enabled = false) {} })
        best != null -> ({ MainButton("Исправить", ico = "wrench") { fix(best) } })
        else -> null }) {
        if (v == null) { item { Wait() }; return@Page }
        item {
            Box(Modifier.fillMaxWidth().height(260.dp).background(p.stage), Alignment.Center) { FaultScene(v.model.pics[0], i, look) }
            Column(pad.padding(top = 18.dp)) {
                Count(v.n.toDouble(), Ty.giant) { Fmt.short(it) }; Txt("телефонов прямо сейчас · ${Fmt.pct(v.share, 2)} всех ${v.model.name}", c = p.dim)
                Txt(i.symptom, Ty.head, m = Modifier.padding(top = 12.dp)); val k = v.perK / v.norm.coerceAtLeast(.01)
                Txt(if (k > 1.4) "Это в ${Fmt.num(k, 1)} раза чаще, чем обычно у телефонов" else if (k < .75) "Это реже, чем обычно у телефонов" else "Обычная частота для телефонов", Ty.small, if (k > 1.4) p.bad else p.dim, Modifier.padding(top = 3.dp))
            }
        }
        if (found || !v.model.mine) {
            item { Section("Причина"); for (c in v.causes.take(4)) Column(pad.padding(vertical = 8.dp)) { Row { Txt(c.text, m = Modifier.weight(1f)); Spacer(Modifier.width(10.dp)); Txt(Fmt.pct(c.share, 0), Ty.head) }; Spacer(Modifier.height(6.dp)); Bar(c.share.toFloat(), if (c.kind == "bug" || c.kind == "defect") p.bad else p.warn, h = 6.dp) } }
            if (v.model.mine) item { Section("Что можно сделать"); Column(pad) { v.plans.forEachIndexed { n, x -> Line(x.title, x.text, ico = when (x.kind) { "hot" -> "update"; "undo" -> "rollback"; "reboot" -> "reboot"; "save" -> "powersave"; "charge" -> "batprotect"; "recall" -> "factory"; "repair" -> "wrench"; else -> "chip" }, tint = if (n == 0) p.accent else p.ink, onClick = { fix(x) }, end = { if (n == 0) Tag("Советуем") }); if (n < v.plans.lastIndex) Rule() } } }
        }
        item {
            Column(pad) {
                Soft("Посмотреть больные телефоны", Modifier.fillMaxWidth().padding(top = 18.dp), "globe") { nav.go("control", v.model.brandId, id) }
                Pro {
                    KV("Поломок на 1000 в год", Fmt.num(v.perK, 1)); KV("Обычно у телефонов", Fmt.num(v.norm, 1)); KV("Длится в среднем", Fmt.dur((i.hours * HOUR).toLong()))
                    for (b in v.bugs) KV("Ошибка №${b.id}", "${Catalog.modules[b.module].name}: ${b.cause}. Источник: ${b.source}")
                    for ((d, s) in v.defects) { KV("Партия №${d.id}", "${d.factory}, поставщик ${d.supplier}"); KV("Даты сборки", "${dayText(d.from.toDouble() / DAY)} – ${dayText(d.to.toDouble() / DAY)}"); KV("Доля в парке", Fmt.pct(s)); KV("Исправлено", Fmt.pct(d.fixed, 0)) }
                    Txt("Во сколько раз влияет", Ty.head, m = Modifier.padding(top = 10.dp)); for ((a, k) in v.factors.sortedByDescending { it.second }) KV(a, "×${Fmt.num(k, 2)}")
                    Txt("По странам", Ty.head, m = Modifier.padding(top = 10.dp)); for ((c, x) in v.byCountry) KV(Catalog.countries[c].name, Fmt.short(x))
                }
            }
        }
    }
}

/** Телефон с видимой поломкой и лучом диагностики. */
@Composable
private fun FaultScene(pic: Pic, f: FaultInfo, scan: Boolean) {
    val calm = LocalCalm.current; val k = if (calm) .4f else rememberInfiniteTransition(label = "f").animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "k").value; val a = pal.accent
    Canvas(Modifier.fillMaxSize().padding(vertical = 14.dp)) {
        val r = PhoneArt.fitRect(pic.spec, size, 6.dp.toPx()); val rear = f.id == "backglass" || f.id == "cam_hw"
        with(PhoneArt) { if (rear) back(pic.spec, pic.body, pic.brand, r) else front(pic.spec, pic.body, r, pic.wall, rgb(pic.accent), on = f.fx != "dead", face = f.fx != "bootloop") }
        val sc = if (rear) r else PhoneArt.screen(pic.spec, r); FaultFx.draw(this, f.fx.takeIf { it != "none" } ?: if (rear) "crack" else "", sc, k, 7)
        if (scan) { val y = r.top + r.height * k; drawRect(Brush.verticalGradient(listOf(Color.Transparent, a.copy(alpha = .55f)), y - 60, y), Offset(r.left - 14, y - 60), Size(r.width + 28, 60f)); drawLine(a, Offset(r.left - 14, y), Offset(r.right + 14, y), 3.dp.toPx()) }
    }
}
