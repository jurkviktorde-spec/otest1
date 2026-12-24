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
import androidx.compose.ui.graphics.layer.drawLayer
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

private class BrandView(val b: Brand, val n: Long, val rank: Int, val share: Double, val sup: Int, val goals: Int, val pics: List<Pic>)

/** Моя марка: облик, помощники, обещания и переключение на другую. */
@Composable
fun BrandPage() {
    val nav = nav; val p = pal; val sh = sheets; val sc = rememberCoroutineScope()
    val v = live(Unit, 3) { e -> val b = e.me!!; val s = Stats.marketShare(e, 7); BrandView(b, e.brandActive(b.id), s.indexOfFirst { it.first == b.id } + 1, s.first { it.first == b.id }.second, b.support, e.w.goals.count { it.done > 0 }, e.w.models.filter { it.brand == b.id && !it.old }.sortedByDescending { it.release }.take(5).map { picOf(b, it) }) }
    val helpers = live("help", 5) { it.me!!.helpers } ?: 0
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) sc.launch { val path = withContext(Dispatchers.IO) { saveLogo(u) }; if (path != null) core.act { it.me!!.logo = path } else say("Не получилось открыть картинку") } }
    Page("Мой бренд", main = { MainButton("Сменить марку", ico = "swap") { nav.go("brands") } }) {
        if (v == null) { item { Wait() }; return@Page }; val b = v.b
        item { Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg))).padding(vertical = 14.dp), Alignment.Center) { Row(horizontalArrangement = Arrangement.spacedBy((-26).dp), verticalAlignment = Alignment.Bottom) { for ((i, x) in v.pics.withIndex()) Thumb(x, (if (x.spec.w > 100) 96 else 150 + 14 * (2 - abs(i - 2))).dp) } }
            Column(pad.padding(top = 10.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Mark(b.logo, 44.dp); Txt(b.name, Ty.brand, p.accent) }; Txt("${b.shell}, с ${b.founded} года", c = p.dim); Facts(Fmt.short(v.n) to "людей", "${v.rank}-е" to "место в мире", "${b.rep.toInt()}" to "репутация", m = Modifier.padding(top = 18.dp)) } }
        item { Section("Помощники"); Column(pad) { Txt("Кому включено «Решай сам», тот ведёт свою часть без тебя. Любое решение можно изменить.", Ty.small, p.dim, Modifier.padding(bottom = 6.dp)); for (k in Help.names.indices) { Line(Help.names[k], Help.notes[k], ico = listOf("phone", "update", "factory", "money")[k], end = { Toggle(helpers shr k and 1 == 1, Help.names[k]) { on -> core.go { Game.helper(it, k, on) } } }); if (k < 3) Rule() } } }
        item { Section("Обещаем обновления"); val l = listOf(2, 3, 4, 5, 7); Seg(l.map { "$it ${Fmt.plural(it.toLong(), "год", "года", "лет")}" }, l.indexOf(v.sup), pad) { i -> core.go { Game.brandSupport(it, it.w.player, l[i]) } }; Txt("Долгая поддержка поднимает доверие, но дороже обходится.", Ty.small, p.dim, pad.padding(top = 8.dp)) }
        item { Column(pad.padding(top = 20.dp)) {
            Line("Заводы", b.factories.joinToString(", ") { it.name }.take(60), ico = "factory", onClick = { nav.go("factories") }); Rule(); Line("Деньги", "Их всегда ∞, но отчёт честный", ico = "money", onClick = { nav.go("money") }); Rule(); Line("Цели", "Достигнуто ${v.goals}", ico = "flag", onClick = { nav.go("goals") }); Rule(); Line("Музей", "Все твои телефоны, рекорды и награды", ico = "trophy", onClick = { nav.go("museum") }); Rule()
            Line("Облик системы", "Обои, иконки, цвет, часы", ico = "launcher", onClick = { nav.go("shell") }); Rule(); Line("Цвет и эмблема", if (b.logo.isEmpty()) "Можно взять картинку из галереи" else "Своя картинка", ico = "gallery", onClick = { sh.show { ColorSheet(b) { pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) } } }) } }
    }
}
private val brandColors = listOf(0x1B4FD8L, 0x5B5BD6L, 0x8E3FC4L, 0xD6336CL, 0xD92D20L, 0xE8590CL, 0xB7791FL, 0x2B8A3EL, 0x0C8599L, 0x1D6B5CL, 0x343A40L)
@Composable
private fun ColumnScope.ColorSheet(b: Brand, pick: () -> Unit) { val sh = sheets; var c by remember { mutableLongStateOf(b.color) }; Txt("Цвет марки", Ty.title); Txt("Он окрашивает кнопки, карту и графики.", Ty.small, pal.dim, Modifier.padding(bottom = 12.dp)); FlowRow { for (x in (brandColors + b.color).distinct()) Box(Modifier.size(56.dp).tap(Sfx.TICK, label = "Цвет") { c = x; core.go { it.me!!.color = x } }.padding(4.dp).border(3.dp, if (c == x) pal.ink else Color.Transparent, CircleShape).padding(6.dp).background(rgb(x), CircleShape)) }; Spacer(Modifier.height(16.dp)); Soft(if (b.logo.isEmpty()) "Выбрать свою эмблему" else "Другая эмблема", Modifier.fillMaxWidth(), "gallery") { sh.hide(); pick() }; if (b.logo.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Soft("Убрать эмблему", Modifier.fillMaxWidth(), "close") { core.go { it.me!!.logo = "" }; sh.hide() } } }
private fun saveLogo(u: android.net.Uri): String? = runCatching {
    val src = android.graphics.ImageDecoder.createSource(core.app.contentResolver, u); val b = android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ -> d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE; val k = 320f / max(info.size.width, info.size.height); if (k < 1) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1)) }
    val f = java.io.File(core.app.filesDir, "logo_${System.currentTimeMillis()}.png"); f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; f.path }.getOrNull()

private class FacView(val l: List<Factory>, val today: Long, val cap: Long, val stock: List<Triple<Int, String, Long>>, val auto: Boolean, val rej: Double, val dram: Double, val nand: Double, val flags: List<String>, val hist: List<Pair<Double, Double>>)
@Composable
fun Factories() {
    val nav = nav; val p = pal; val sh = sheets
    val v = live(Unit, 3) { e -> val b = e.me!!; val w = e.w; val cap = b.factories.sumOf { it.perDay * it.lines }; FacView(b.factories.toList(), Stats.now(e).brandDay[b.id], cap, w.models.filter { it.brand == b.id && it.onSale }.sortedBy { it.stock }.take(10).map { Triple(it.id, it.name, it.stock) }, e.autoMake(b), b.factories.sumOf { it.defect * it.perDay * it.lines } / cap.coerceAtLeast(1), w.dram, w.nand, w.defects.filter { w.models[it.model].brand == b.id && !it.stopped && it.known }.map { "${it.factory}: ${Fmt.lower(it.cause)}" }, w.hist["dram"]?.let { h -> (0 until h.n).map { h.day[it].toDouble() to h.v[it].toDouble() } } ?: emptyList()) }
    Page("Заводы", main = { MainButton("Добавить завод", ico = "plus") { sh.show { FactoryPick(v?.l.orEmpty().map { it.name }.toSet()) } } }) {
        if (v == null) { item { Wait() }; return@Page }
        item { FactoryArt(v.l.sumOf { it.lines }, Modifier.fillMaxWidth().height(200.dp)); Column(pad.padding(top = 14.dp)) { Txt(Fmt.short(v.cap), Ty.giant); Txt("телефонов в сутки могут собрать заводы", c = p.dim); val k = v.today.toDouble() / v.cap.coerceAtLeast(1); Txt(if (k > .9) "Заводы заняты почти полностью" else "Запас мощности ${Fmt.pct(1 - k.coerceAtMost(1.0), 0)}", Ty.small, if (k > .9) p.warn else p.good, Modifier.padding(top = 6.dp)) } }
        item { Section("Кто собирает"); Column(pad) { v.l.forEachIndexed { i, f -> Line(f.name, "${if (f.own) "Свой" else "Контрактный"}, ${f.lines} ${Fmt.plural(f.lines.toLong(), "линия", "линии", "линий")}, брак ${Fmt.num(f.defect)}%, ${Fmt.short(f.perDay * f.lines)} в сутки", ico = "factory", end = { Soft("Ещё линия") { core.go { Game.line(it, it.w.player, i) }; core.sound.play(Sfx.GOOD); say("Линия запущена. Она обошлась в $45 млн.") } }); if (i < v.l.lastIndex) Rule() } } }
        if (v.flags.isNotEmpty()) item { Section("Брак на линии"); Column(pad) { for (x in v.flags) Reason(x, false) } }
        item { Section("Склады"); Column(pad) { Txt(if (v.auto) "Тиражом занимается директор по производству" else "Допечатывай тираж сам", Ty.small, p.dim); for ((i, n, s) in v.stock) Line(n, if (s <= 0) "Пусто" else Fmt.short(s), onClick = { nav.go("sales", i) }) } }
        item { Section("Цены деталей"); Column(pad) { Txt("Память сейчас стоит в ${Fmt.num(v.dram)} раза дороже обычного, накопители в ${Fmt.num(v.nand)} раза.", c = p.dim); if (v.hist.size > 2) Chart(listOf(Ser("", p.warn, v.hist)), Plot.LINE, Modifier.padding(top = 10.dp), h = 140.dp, fmt = { "×${Fmt.num(it, 2)}" }, x = ::dayText) } }
    }
}
@Composable
private fun ColumnScope.FactoryPick(have: Set<String>) { val sh = sheets; Txt("Новый завод", Ty.title); fun add(n: String) { core.go { Game.factory(it, it.w.player, n) }; core.sound.play(Sfx.WIN); say("$n начинает работу"); sh.hide() }; val own = generateSequence(1) { it + 1 }.map { if (it == 1) "Свой завод" else "Свой завод $it" }.first { it !in have }; Line(own, "Меньше брака, но дороже построить", ico = "factory", onClick = { add(own) }); for (x in Game.contractors) if (x !in have) { Rule(); Line(x, "Контрактный: 110 тыс. телефонов в сутки", ico = "swap", onClick = { add(x) }) } }
/** Конвейер: телефоны едут по ленте, роботы ставят детали. */
@Composable
private fun FactoryArt(lines: Int, m: Modifier) { val p = pal; val calm = LocalCalm.current; val k = if (calm) .3f else rememberInfiniteTransition(label = "f").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "f").value
    Canvas(m.background(p.stage)) { val n = min(3, max(1, lines)); val u = size.height / 200f; for (l in 0 until n) { val y = size.height * (l + 1f) / n - 22 * u; drawRoundRect(p.faint, Offset(0f, y), Size(size.width, 7 * u), CornerRadius(3 * u)); val step = 74 * u; var i = 0; while (i * step < size.width + step) { val x = i * step - step + ((k + l * .37f) % 1f) * step; val hh = (if (n == 1) 62 else 34) * u; drawRoundRect(p.series[(i + l * 2) % 3], Offset(x, y - hh), Size(hh * .48f, hh), CornerRadius(hh * .1f)); drawCircle(Color.Black.copy(alpha = .4f), hh * .07f, Offset(x + hh * .13f, y - hh * .86f)); i++ }
        for (r in 0..2) { val x = size.width * (r + .5f) / 3; val a = sin(k * 6.283f + r + l); val top = y - (if (n == 1) 150 else 62) * u; val j = Offset(x + a * 16 * u, top + 26 * u); drawLine(p.dim, Offset(x, top), j, 6 * u, StrokeCap.Round); drawLine(p.accent, j, Offset(x + a * 6 * u, y - (if (n == 1) 74 else 42) * u + a * 5 * u), 5 * u, StrokeCap.Round); drawCircle(p.dim, 5 * u, j) } } } }

@Composable
fun GoalsPage() {
    val p = pal; val l = live(Unit, 3) { e -> e.w.goals.map { it.copy2() to (if (it.done > 0) 1.0 else Goals.progress(e, it)) } }
    Page("Цели", "По желанию, ничего не запрещают") {
        if (l == null) { item { Wait() }; return@Page }; val s = l.sortedWith(compareByDescending<Pair<Goal, Double>> { it.first.on && it.first.done == 0L }.thenBy { it.first.done > 0 }.thenByDescending { it.second })
        items(s.size, key = { s[it].first.id }) { i -> val (g, k) = s[i]; Row(pad.animateItem().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(50.dp), Alignment.Center) { val a = if (g.done > 0) p.good else p.accent; val r = p.raise; Canvas(Modifier.fillMaxSize()) { drawArc(r, 0f, 360f, false, style = Stroke(4.dp.toPx()), topLeft = Offset(2.dp.toPx(), 2.dp.toPx()), size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx())); drawArc(a, -90f, 360f * k.toFloat(), false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round), topLeft = Offset(2.dp.toPx(), 2.dp.toPx()), size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx())) }; Icon(if (g.done > 0) "check" else "flag", c = a, s = 20.dp) }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Txt(g.title, Ty.head); Txt(if (g.done > 0) "Достигнуто ${whenText(g.done)}" else if (k >= 1) "${g.text}. Уже есть: включи, чтобы засчитать" else g.text, Ty.small, p.dim) }; if (g.done == 0L) Toggle(g.on, g.title) { x -> core.go { e -> e.w.goals.first { it.id == g.id }.on = x; Goals.check(e) } } else Icon("trophy", c = Color(0xFFF2A81D)) } }
    }
}
private fun Goal.copy2() = Goal(id, title, text, done, on, a, b, x)

private class MusItem(val id: Int, val name: String, val pic: Pic, val t: Long, val press: Int, val sold: Long, val award: String)
@Composable
fun Museum() {
    val nav = nav; val p = pal; var all by rememberSaveable { mutableStateOf(false) }
    val v = live(all, 10) { e -> val w = e.w; val l = Stats.now(e); val ms = w.models.filter { if (all) !it.old && it.brand == w.player else it.byPlayer }.sortedByDescending { it.release }; val s = ms.associate { it.id to Stats.soldTotal(e, it, l) }; val bp = ms.maxByOrNull { it.press }?.id; val bs = ms.maxByOrNull { s[it.id]!! }?.id; val bl = ms.filter { e.active(it.id) > 10_000 }.maxByOrNull { it.sat }?.id
        ms.map { MusItem(it.id, it.name, picOf(w.brands[it.brand], it), it.release, it.press, s[it.id]!!, when (it.id) { bp -> if (it.press > 0) "Лучшая пресса" else ""; bs -> "Самый народный"; bl -> "Любимец владельцев"; else -> if (it.press >= 85) "Выбор прессы" else "" }) } to w.goals.filter { it.done > 0 }.map { it.title } }
    Page("Музей", main = if (v?.first?.isEmpty() == true) ({ MainButton("Создать первый экспонат", ico = "plus") { nav.go("make") } }) else null) {
        item { Seg(listOf("Созданы мной", "Вся марка"), if (all) 1 else 0, pad) { all = it == 1 }; Spacer(Modifier.height(18.dp)) }
        if (v == null) { item { Wait() }; return@Page }; val (l, g) = v
        if (l.isEmpty()) item { Empty("trophy", "Залы пока пусты", "Здесь навсегда останется каждый телефон, который ты выпустишь.") }
        items((l.size + 1) / 2) { r -> Row(Modifier.padding(horizontal = 14.dp)) { for (k in 0..1) { val x = l.getOrNull(r * 2 + k); if (x == null) Spacer(Modifier.weight(1f)) else Column(Modifier.weight(1f).tap(Sfx.OPEN) { nav.go("model", x.id) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { val spot = p.stage; Box(Modifier.fillMaxWidth().height(216.dp), Alignment.BottomCenter) { Canvas(Modifier.matchParentSize()) { val q = Path().apply { moveTo(size.width * .42f, 0f); lineTo(size.width * .58f, 0f); lineTo(size.width, size.height * .9f); lineTo(0f, size.height * .9f); close() }; drawPath(q, Brush.verticalGradient(listOf(spot, spot.copy(alpha = .3f)))); drawOval(spot, Offset(size.width * .06f, size.height * .84f), Size(size.width * .88f, size.height * .14f)) }; Thumb(x.pic, if (x.pic.spec.w > 100) 122.dp else 184.dp, Modifier.padding(bottom = 16.dp).fly("phone${x.id}")) }
            Txt(x.name, Ty.head, lines = 2, align = TextAlign.Center); Txt("${Season.date(x.t).year}, продано ${Fmt.short(x.sold)}", Ty.small, p.dim, align = TextAlign.Center); if (x.award.isNotEmpty()) Tag(x.award, Color(0xFFC98A12), Modifier.padding(top = 5.dp)); Spacer(Modifier.height(18.dp)) } } } }
        if (g.isNotEmpty()) item { Section("Награды"); Column(pad) { for (x in g) Line(x, ico = "trophy", tint = Color(0xFFC98A12)) } }
    }
}

private val moneyRows = listOf("Выручка" to 1, "Детали и сборка" to -1, "Разработка" to -1, "Реклама" to -1, "Гарантия и ремонт" to -1, "Сервисы" to 1, "Налоги" to -1, "Логистика и зарплаты" to -1, "Потери и штрафы" to -1)
@Composable
fun MoneyPage() {
    val p = pal; var per by rememberSaveable { mutableIntStateOf(1) }; val n = listOf(1, 7, 30, 91, 365)
    class V(val rows: List<Double>, val profit: Double, val rev: Double, val share: Double, val pts: List<Pair<Double, Double>>, val units: Double)
    val v = live(per, 5) { e -> val b = e.me!!; val a = b.money; val d = b.days; val z = if (d.isEmpty()) DoubleArray(10) else d[max(0, d.size - n[per].coerceAtMost(d.size))]; val r = List(9) { a[it] - z[it] }; fun g(x: DoubleArray) = x[0] - x[1] - x[2] - x[3] - x[4] + x[5] - x[6] - x[7] - x[8]
        V(r, g(a) - g(z), r[0] + r[5], b.shares, e.w.hist["sh:${b.id}"]?.let { h -> (0 until h.n).map { h.day[it].toDouble() to h.v[it].toDouble() } } ?: emptyList(), a[9] - z[9]) }
    Page("Деньги", "На счету ∞") {
        item { Row(pad, verticalAlignment = Alignment.CenterVertically) { Txt("∞", Ty.giant.copy(fontSize = Ty.giant.fontSize * 1.7f), p.accent); Txt("Тратить можно на что угодно. Отчёт нужен только для интереса.", c = p.dim, m = Modifier.padding(start = 18.dp)) }; Spacer(Modifier.height(14.dp)); Chips(listOf("День", "Неделя", "Месяц", "Квартал", "Год"), per) { per = it } }
        if (v == null) { item { Wait() }; return@Page }
        item { Column(pad.padding(top = 20.dp)) { Txt(if (v.profit >= 0) "Прибыль" else "Убыток", c = p.dim); Count(abs(v.profit), Ty.giant, if (v.profit >= 0) p.good else p.bad) { Fmt.money(it) }; Txt("С продажи ${Fmt.short(v.units.toLong())} телефонов", Ty.small, p.dim); Spacer(Modifier.height(14.dp)); val mx = v.rows.maxOf { abs(it) }.coerceAtLeast(1.0); for ((i, r) in moneyRows.withIndex()) Column(Modifier.padding(vertical = 7.dp)) { Row { Txt(r.first, m = Modifier.weight(1f)); Txt((if (abs(v.rows[i]) < 1) "" else if (r.second < 0) "−" else "+") + Fmt.money(abs(v.rows[i])), Ty.head) }; Spacer(Modifier.height(6.dp)); Bar((abs(v.rows[i]) / mx).toFloat(), if (r.second > 0) p.good else p.warn, h = 6.dp) } } }
        item { Section("Акции"); Column(pad) { Txt("$" + Fmt.num(v.share, 1), Ty.big); if (v.pts.size > 2) Chart(listOf(Ser("", p.accent, v.pts)), Plot.AREA, zero = false, fmt = { "$" + Fmt.num(it, 1) }, x = ::dayText) else Txt("График появится через пару дней", Ty.small, p.dim) } }
    }
}

/** Итоги красивой карточкой: её можно отправить картинкой. */
@Composable
fun CardPage() {
    val p = pal; val sc = rememberCoroutineScope(); val per = listOf("день" to 1, "неделю" to 7, "месяц" to 30, "год" to 365); var k by rememberSaveable { mutableIntStateOf(1) }; val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    class V(val name: String, val sold: Double, val profit: Double, val place: Int, val share: Double, val stars: Double, val hit: String, val pic: Pic?, val pts: List<Double>, val color: Color, val date: String)
    val v = live(k, 10) { e -> val w = e.w; val b = e.me!!; val n = per[k].second; val (_, pr, _) = News0.quarter(b, n); val pt = salesPoints(e, "b${b.id}", 4).takeLast(n); val ms = Stats.marketShare(e, n); val l = Stats.now(e); val hit = w.models.filter { it.brand == b.id }.maxByOrNull { m -> l.day[m.id] + (0 until m.sales.n).sumOf { if (m.sales.day[it] > w.planDay - n) m.sales.v[it].toDouble() else 0.0 } }; val act = w.models.filter { it.brand == b.id }; val a = act.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0)
        V(b.name, pt.sumOf { it.second }, pr, ms.indexOfFirst { it.first == b.id } + 1, ms.first { it.first == b.id }.second, act.sumOf { it.stars * e.active(it.id) } / a, hit?.name ?: "", hit?.let { picOf(b, it) }, pt.map { it.second }, rgb(b.color), Season.date(w.t).let { "${it.dayOfMonth} ${Fmt.months[it.monthValue - 1]} ${it.year}" }) }
    Page("Итоги", main = { MainButton("Поделиться", ico = "share", enabled = v != null) { sc.launch { var wait = 0; while (layer.size.width == 0 && wait++ < 30) withFrameNanos { }; if (layer.size.width == 0) { say("Карточка ещё рисуется, нажми ещё раз"); return@launch }; val b = layer.toImageBitmap().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false); share(b) } } }) {
        item { Seg(per.map { "За " + it.first }, k, pad) { k = it }; Spacer(Modifier.height(18.dp)) }
        if (v == null) { item { Wait() }; return@Page }
        item { val w = Color.White; Box(pad.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp)).background(Brush.linearGradient(listOf(mix(v.color, Color.White, .08f), mix(v.color, Color(0xFF07090C), .68f)))).padding(26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Txt(v.name, Ty.brand, w, Modifier.weight(1f)); Txt("За ${per[k].first}", Ty.small, w.copy(alpha = .8f)) }
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Txt(Fmt.short(v.sold.toLong()), Ty.giant, w, lines = 1); Txt("телефонов продано", c = w.copy(alpha = .8f)); Spacer(Modifier.height(16.dp)); Txt("${v.place}-е место", Ty.title, w); Txt("${Fmt.pct(v.share)} мирового рынка", Ty.small, w.copy(alpha = .8f)); Spacer(Modifier.height(12.dp)); Txt((if (v.profit < 0) "−" else "") + Fmt.money(abs(v.profit)), Ty.title, w); Txt(if (v.profit >= 0) "прибыль" else "убыток", Ty.small, w.copy(alpha = .8f)) }; if (v.pic != null) Thumb(v.pic, if (v.pic.spec.w > 100) 130.dp else 214.dp) }
            if (v.pts.size > 1) Spark(v.pts, w, Modifier.fillMaxWidth().height(58.dp).padding(top = 12.dp)); Txt("Хит: ${v.hit}", Ty.head, w, Modifier.padding(top = 14.dp)); Row(verticalAlignment = Alignment.CenterVertically) { Stars(v.stars.toFloat(), c = w); Txt("${Fmt.num(v.stars, 1)} от покупателей", Ty.small, w.copy(alpha = .8f), Modifier.padding(start = 8.dp)) }; Txt("Симулятор производителя смартфонов, ${v.date}", Ty.tiny, w.copy(alpha = .6f), Modifier.padding(top = 18.dp)) } } }
    }
}
private suspend fun share(b: android.graphics.Bitmap) {
    val u = withContext(Dispatchers.IO) { val d = java.io.File(core.app.cacheDir, "share").apply { mkdirs() }; val f = java.io.File(d, "itogi.png"); f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; androidx.core.content.FileProvider.getUriForFile(core.app, "ru.smartsim.app.files", f) }
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png").putExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); i.clipData = android.content.ClipData.newRawUri("", u)
    runCatching { core.app.startActivity(android.content.Intent.createChooser(i, "Поделиться").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { say("На телефоне нет приложения, которое примет картинку") }
}
