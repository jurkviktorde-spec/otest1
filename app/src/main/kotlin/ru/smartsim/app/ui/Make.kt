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

private val pb = kotlinx.serialization.protobuf.ProtoBuf
private val DraftSaver = androidx.compose.runtime.saveable.Saver<MutableState<Draft>, ByteArray>({ pb.encodeToByteArray(Draft.serializer(), it.value) }, { mutableStateOf(pb.decodeFromByteArray(Draft.serializer(), it)) })

data class MakeBase(val brand: Brand, val dram: Double, val nand: Double, val base: Model?, val basePic: Pic?, val name: String, val lines: List<String>)

private val bodyColors = listOf(0x1C1E21L, 0xF4F3EFL, 0x9AA6ABL, 0x24426BL, 0x5B8FC9L, 0x2F6B57L, 0x9CC5A7L, 0x6B4FA3L, 0xC9B6E6L, 0xE2B7C4L, 0xC43B4EL, 0xE8743BL, 0xF0C24BL, 0xC7AE8BL, 0x7A5A45L, 0xB8C4CCL)
private val camNames = listOf("v2" to "Столбик", "v3" to "Три в ряд", "v3p" to "Капсула", "sq3" to "Квадрат", "sq4" to "Квадрат, 4 глаза", "c3" to "Круг", "pill3" to "Поясок", "bar3" to "Полоса", "pl3" to "Плато", "h3" to "В строчку", "tri3" to "Треугольник", "gl2" to "Огоньки")

/** Сначала идея и цена, потом большой телефон, который можно менять, потом испытания и план продаж. */
@Composable
fun Make(from: Int, extra: Int) {
    val nav = nav; val sc = rememberCoroutineScope()
    val b = live(from, 60) { e -> val w = e.w; val me = e.me!!; val m = w.models.getOrNull(from); val own = w.models.filter { it.brand == me.id && !it.old }
        val next = m?.takeIf { it.brand == me.id }?.let { nextName(it.name) } ?: "${me.name} ${if (me.custom) "" else "Neo "}${own.count { it.byPlayer } + 1}".replace("  ", " ")
        MakeBase(me, w.dram, w.nand, m, m?.let { picOf(w.brands[it.brand], it) }, next, own.map { it.line }.distinct()) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    val ds = rememberSaveable(saver = DraftSaver) { mutableStateOf(Draft()) }; var d by ds
    LaunchedEffect(b != null) { val x = b ?: return@LaunchedEffect; if (step == 0 && x.base != null && d.name.isEmpty()) { d = Draft(name = x.name, spec = Evaluator.autofix(x.base.spec.copy(weight = 0)), price = x.base.price0, base = x.base.id, line = if (x.base.brand == x.brand.id) x.base.line else ""); step = 1 } }
    androidx.activity.compose.BackHandler(step > (if (from >= 0) 1 else 0)) { step-- }
    if (b == null) { Page("Новый телефон") { item { Wait() } }; return }
    AnimatedContent(step, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "step") { s ->
        when (s) {
            0 -> IdeaStep(b, d, { d = it }) { idea, price -> sc.launch { val spec = core.read { e -> Studio.auto(e.w, idea, price) }; d = d.copy(name = d.name.ifEmpty { b.name }, spec = spec, price = price, idea = idea, attention = listOf(3, 3, 3, 3, 3)); core.sound.play(Sfx.WHOOSH); step = 1 } }
            1 -> Constructor(b, d, { step = if (from >= 0) { nav.back(); 1 } else 0 }, { d = it }) { step = 2 }
            2 -> Trials(b, d, { d = it }, { step = 1 }) { step = 3 }
            else -> PlanStep(b, d, { d = it }, { step = 2 }) { sc.launch { val id = core.act { e -> Studio.start(e, e.w.player, d).id }; nav.swap("dev", id) } }
        }
    }
}

/** Следующее имя: число в названии вырастает на единицу. */
fun nextName(n: String): String { val m = Regex("\\d+").findAll(n).lastOrNull() ?: return "$n 2"; return n.replaceRange(m.range, (m.value.toLong() + 1).toString()) }

@Composable
private fun IdeaStep(b: MakeBase, d: Draft, set: (Draft) -> Unit, go: (Int, Double) -> Unit) {
    val nav = nav; val p = pal; val sh = sheets; var idea by rememberSaveable { mutableIntStateOf(0) }; var price by rememberSaveable { mutableDoubleStateOf(Studio.ideas[0].price) }
    val shots = live("ideas", 600) { e -> Studio.ideas.indices.map { i -> Pic(Studio.auto(e.w, i, Studio.ideas[i].price), e.me!!.name, 0, i, e.me!!.color) } }
    Page("Новый телефон", "Выбери идею и цену", main = { MainButton("Собрать за меня", ico = "bulb") { go(idea, price) } }) {
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(Studio.ideas.size) { i -> val x = Studio.ideas[i]; val on = i == idea; val bg by animateColorAsState(if (on) p.accent else p.sheet, label = "i"); val ink = if (on) p.onAccent else p.ink
                    Column(Modifier.width(158.dp).tap(Sfx.TICK) { idea = i; price = x.price }.clip(RoundedCornerShape(26.dp)).background(bg).padding(16.dp)) {
                        Box(Modifier.fillMaxWidth().height(168.dp), Alignment.Center) { shots?.get(i)?.let { Thumb(it, if (it.spec.w > 100) 104.dp else 162.dp) } }
                        Txt(x.name, Ty.head, ink, Modifier.padding(top = 12.dp), 1); Txt(x.note, Ty.small, ink.copy(alpha = .72f), Modifier.heightIn(min = 38.dp), 2)
                    } }
            }
        }
        item {
            Column(pad.padding(top = 28.dp)) { Txt("Цена в магазине", Ty.small, p.dim); Count(price, Ty.giant) { Fmt.price(it) } }
            SliderBar((ln(price / 79) / ln(2199.0 / 79)).toFloat(), Modifier.padding(horizontal = 8.dp), "Цена") { price = Evaluator.nice(79 * (2199.0 / 79).pow(it.toDouble())) }
            Txt(when { price < 170 -> "Доступный: важны батарея и крепкий корпус"; price < 420 -> "Средний: самые большие продажи в мире"; price < 850 -> "Почти флагман: ждут хорошую камеру"; else -> "Премиум: покупают за материалы, камеру и имя" }, Ty.small, p.dim, pad)
        }
        item { Column(pad.padding(top = 22.dp)) {
            Line("Взять за основу готовый телефон", "Любая модель мира, своя или чужая", ico = "phones", onClick = { nav.go("search", 1) }); Rule()
            if (b.brand.combos.isNotEmpty()) Line("Заметки: удачные рецепты", "Открыто ${b.brand.combos.size} из ${Studio.ideas.size}", ico = "notes", onClick = { sh.show { Notes(b.brand.combos) } })
        } }
    }
}

@Composable
private fun Notes(l: List<String>) { Txt("Удачные рецепты", Ty.title); Txt("Когда внимание команды совпало с характером телефона", Ty.small, pal.dim); for (x in Studio.ideas) if (x.comboName in l) Column(Modifier.padding(top = 14.dp)) { Txt("${x.comboName}: ${Fmt.lower(x.name)}", Ty.head); Txt(Studio.areas.mapIndexed { i, a -> "$a ${x.combo[i]}" }.joinToString(", "), Ty.small, pal.dim) } }

private val tabs = listOf("Форма" to "phone", "Цвет" to "drop", "Камера" to "camera", "Экран" to "autobright", "Чип" to "chip", "Батарея" to "charge", "Корпус" to "security", "Связь" to "wifi")

@Composable
private fun Constructor(b: MakeBase, d: Draft, back: () -> Unit, set: (Draft) -> Unit, next: () -> Unit) {
    val p = pal; val s = d.spec; var tab by rememberSaveable { mutableIntStateOf(0) }; val sh = sheets; var side by remember { mutableIntStateOf(0) }
    val undo = remember { mutableStateListOf<PhoneSpec>() }
    val ev = remember(s, b) { Evaluator.eval(s, 1 + (b.dram - 1) * Engine.BOM_MEM, 1 + (b.nand - 1) * Engine.BOM_MEM, issues = true) }
    // С чем сравнивать прогнозы: расчёт до последнего выбора. Движение ползунка считается одним выбором.
    var was by remember { mutableStateOf<Eval?>(null) }; var touched by remember { mutableLongStateOf(0L) }
    fun mark() { val t = android.os.SystemClock.uptimeMillis(); if (was == null || t - touched > 500) was = ev; touched = t }
    fun put(x: PhoneSpec) { mark(); undo += s; if (undo.size > 40) undo.removeAt(0); set(d.copy(spec = x)) }
    val bad = ev.issues.firstOrNull(); val pic = Pic(s, b.brand.name, 0, b.brand.look.wall, b.brand.color)
    val land = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    @Composable fun Stage(m: Modifier) = Box(m.background(Brush.verticalGradient(listOf(p.stage, p.stage, p.bg)))) {
        key(side) { Turntable(pic, Modifier.fillMaxSize().statusBarsPadding().padding(top = 48.dp, bottom = 10.dp), start = side * 90f) }
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) { IcoBtn("back", "Назад") { back() }; Column(Modifier.weight(1f)) { Txt(d.name, Ty.head, lines = 1); Txt("Проведи по телефону, чтобы повернуть", Ty.tiny, p.dim, lines = 1) }; if (undo.isNotEmpty()) IcoBtn("undo", "Вернуть как было") { mark(); set(d.copy(spec = undo.removeAt(undo.lastIndex))) }; IcoBtn("flip", "Повернуть") { side = if (side == 2) 0 else 2 } }
        // Подписи стоят по бокам от телефона, поэтому очень крупный шрифт здесь ограничен
        val dn = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(dn.density, dn.fontScale.coerceAtMost(1.05f))) {
            val w = was ?: ev; val gain = ev.weight - w.weight
            Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, top = 40.dp), Arrangement.spacedBy(7.dp)) {
                Num(Fmt.num(ev.hours), "ч экрана", delta(ev.hours - w.hours, .05) { "${Fmt.num(it)} ч" }, ev.hours > w.hours)
                Num("${ev.photo.toInt()}", "фото", delta((ev.photo.toInt() - w.photo.toInt()).toDouble(), .5) { "${it.toInt()}" }, ev.photo > w.photo)
                Num(Fmt.short(ev.antutu * 1000), "AnTuTu", delta((ev.antutu - w.antutu) * 1000.0, 500.0) { Fmt.short(it.toLong()) }, ev.antutu > w.antutu)
            }
            Column(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp, top = 40.dp), Arrangement.spacedBy(7.dp), Alignment.End) {
                Num(Fmt.price(ev.cost), "себестоимость", delta(ev.cost - w.cost, .5) { Fmt.price(it) }, ev.cost < w.cost, end = true)
                Num(Fmt.price(d.price * .85 - ev.cost), "с телефона", delta(w.cost - ev.cost, .5) { Fmt.price(it) }, ev.cost < w.cost, if (d.price * .85 > ev.cost) p.good else p.bad, true)
                Num("${ev.weight} г", if (ev.heat > 75) "горячий" else if (ev.heat > 55) "тёплый" else "прохладный", delta(gain.toDouble(), .5) { "${it.toInt()} г" }, gain < 0, if (ev.heat > 75) p.bad else p.ink, true)
            }
        }
    }
    @Composable fun Panel0(m: Modifier) = Column(m) {
        AnimatedVisibility(bad != null) { bad?.let { x -> Row(pad.padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background((if (x.fatal) p.bad else p.warn).copy(alpha = .14f)).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) { Txt(x.text, Ty.small, m = Modifier.weight(1f)); Spacer(Modifier.width(10.dp)); Txt(x.fixLabel, Ty.small.copy(fontWeight = Ty.head.fontWeight), p.accent, Modifier.weight(.8f).tap(Sfx.GOOD) { put(x.fix) }.padding(6.dp), align = TextAlign.End) } } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) { tabs.forEachIndexed { i, (t, ico) -> val on = i == tab; val bg by animateColorAsState(if (on) p.accent else p.raise, label = "tab")
            Column(Modifier.weight(1f).tap(Sfx.TICK, label = t) { tab = i }.padding(horizontal = 1.dp, vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(38.dp).background(bg, CircleShape), Alignment.Center) { Icon(ico, c = if (on) p.onAccent else p.ink, s = 20.dp) }; Spacer(Modifier.height(4.dp)); Fit(t, Ty.tiny, c = if (on) p.accent else p.dim, align = TextAlign.Center) } } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) { item(tab) { Column { Parts(tab, s, b, ev, ::put); if (tab == 0) FitWho(ev, d.price) } } }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp).navigationBarsPadding(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Soft("Итоги", ico = "chart") { sh.show { Forecast(d, ev) } }
            MainButton(if (bad?.fatal == true) "Исправить и дальше" else "Испытать прототип", Modifier.weight(1f)) { if (bad?.fatal == true) put(Evaluator.autofix(s)); next() }
        }
    }
    if (land) Row(Modifier.fillMaxSize().background(p.bg)) { Stage(Modifier.weight(.9f).fillMaxHeight()); Panel0(Modifier.weight(1f).fillMaxHeight().statusBarsPadding()) }
    else Column(Modifier.fillMaxSize().background(p.bg)) { Stage(Modifier.fillMaxWidth().weight(1.05f)); Panel0(Modifier.fillMaxWidth().weight(1f)) }
}
/** «+3 ч» или «−$12»; пусто, если выбор ничего не изменил. */
private fun delta(x: Double, least: Double, text: (Double) -> String) = if (abs(x) < least) "" else (if (x > 0) "+" else "−") + text(abs(x))
/** Прогноз у телефона: число, подпись и что дал последний выбор. Место под разницу есть всегда, поэтому числа не прыгают. */
@Composable private fun Num(a: String, b: String, d: String, better: Boolean, c: Color = pal.ink, end: Boolean = false) = Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
    Txt(a, Ty.head, c, lines = 1); Txt(b, Ty.tiny, pal.dim, lines = 1)
    Box(Modifier.height(18.dp), Alignment.Center) { if (d.isNotEmpty()) Txt(d, Ty.tiny.copy(fontWeight = Ty.head.fontWeight), if (better) pal.good else pal.bad, lines = 1) }
}

@Composable
private fun FitWho(e: Eval, price: Double) {
    val k = e.seg.indices.sortedByDescending { e.seg[it] - Segments.price[it] * price / 60 }.take(3)
    Txt("Понравится: " + k.joinToString(", ") { Fmt.lower(Segments.names[it]) }, Ty.small, pal.dim, pad.padding(top = 16.dp))
}

@Composable
private fun ColumnScope.Forecast(d: Draft, e: Eval) {
    Txt("Что получится", Ty.title); Spacer(Modifier.height(10.dp))
    Radar(Press.catNames, e.cats.toList(), null, Modifier.fillMaxWidth().height(220.dp))
    Facts(Fmt.price(e.recommended) to "советуем цену", "${e.strength.toInt()} из 100" to "прочность", "${e.repair.toInt()} из 100" to "ремонт")
    Spacer(Modifier.height(10.dp)); Txt("Прогнозы посчитаны по деталям. Живые отзывы и продажи покажет рынок.", Ty.small, pal.dim)
    Pro { SpecTable(d.spec, e, e.cost) }
}

/** Ряд вариантов одной детали. */
@Composable
private fun <T> Pick(title: String, l: List<Pair<T, String>>, cur: T?, note: String = "", dot: ((Int) -> Color?)? = null, onPick: (T) -> Unit) {
    Row(pad.padding(top = 14.dp, bottom = 7.dp), verticalAlignment = Alignment.Bottom) { Txt(title, Ty.head); if (note.isNotEmpty()) Txt(note, Ty.small, pal.dim, Modifier.padding(start = 10.dp), 1) }
    Chips(l.map { it.second }, l.indexOfFirst { it.first == cur }, dot = dot) { onPick(l[it].first) }
}
/** Компоненты с производителем, годом и ценой. */
@Composable
private fun Comps(title: String, kind: String, cur: String, year: Int, filter: (Comp) -> Boolean = { true }, onPick: (Comp) -> Unit) {
    val l = remember(kind, year) { Catalog.comps.filter { it.kind == kind && it.year <= year && filter(it) }.sortedBy { it.price } }; val p = pal
    Txt(title, Ty.head, m = pad.padding(top = 14.dp, bottom = 7.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(l.size) { i -> val c = l[i]; Card(c.name, "${c.vendor}, ${c.year}", c.note, if (kind == "ram") "$${Fmt.num(c.price)}/ГБ" else "$${Fmt.num(c.price)}", c.id == cur) { onPick(c) } } }
}
@Composable
private fun Card(t: String, sub: String, note: String, price: String, on: Boolean, onClick: () -> Unit) {
    val p = pal; val bg by animateColorAsState(if (on) p.accent else p.sheet, label = "c"); val ink = if (on) p.onAccent else p.ink
    Column(Modifier.width(196.dp).tap(Sfx.TICK, onClick = onClick).clip(RoundedCornerShape(20.dp)).background(bg).padding(14.dp, 12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Txt(t, Ty.small.copy(fontWeight = Ty.head.fontWeight), ink, Modifier.weight(1f), 1); Txt(price, Ty.small, ink.copy(alpha = .8f), Modifier.padding(start = 6.dp), 1) }; Txt(sub, Ty.tiny, ink.copy(alpha = .62f), lines = 1); Txt(note, Ty.small, ink.copy(alpha = .82f), Modifier.padding(top = 5.dp).heightIn(min = 38.dp), 2) }
}
@Composable
private fun Slide(title: String, value: String, k: Float, onChange: (Float) -> Unit) { Row(pad.padding(top = 14.dp)) { Txt(title, Ty.head, m = Modifier.weight(1f)); Txt(value, Ty.head, pal.accent) }; SliderBar(k, Modifier.padding(horizontal = 8.dp), title, onChange = onChange) }

@Composable
private fun Parts(tab: Int, s: PhoneSpec, b: MakeBase, e: Eval, put: (PhoneSpec) -> Unit) {
    val now = core.now(); val year = Season.date(now).year; val p = pal
    fun r1(x: Float) = (x * 10).roundToInt() / 10f
    when (tab) {
        0 -> {
            Pick("Форма", Form.entries.map { it to it.title }, s.form) { f -> put(shape(s, f)) }
            val dg = if (s.form == Form.TRI) 9f..10.5f else if (s.form == Form.BOOK) 7.4f..8.6f else if (s.form == Form.COMPACT) 5.2f..6.2f else 5.8f..7.2f
            Slide("Диагональ", "${Fmt.num(s.diag.toDouble())}″", (s.diag - dg.start) / (dg.endInclusive - dg.start)) { val n = r1(dg.start + it * (dg.endInclusive - dg.start)); if (n != s.diag) { val z = n / s.diag; put(s.copy(diag = n, h = r1(s.h * z), w = r1(s.w * z))) } }
            val th = if (s.form == Form.RUGGED) 10f..22f else if (s.form.fold) 3.6f..9f else 5.4f..12f
            Slide("Толщина", "${Fmt.num(s.d.toDouble())} мм", (s.d - th.start) / (th.endInclusive - th.start)) { val n = r1(th.start + it * (th.endInclusive - th.start)); if (n != s.d) put(s.copy(d = n)) }
            Slide("Скругление углов", if (s.corner < 6) "строгие" else if (s.corner < 11) "мягкие" else "круглые", (s.corner - 2) / 16) { put(s.copy(corner = r1(2 + it * 16))) }
            Slide("Пропорции", if (s.h / s.w > 2.2) "вытянутый" else if (s.h / s.w < 1.9) "широкий" else "обычный", ((s.h / s.w - (if (s.form == Form.BOOK) 1f else if (s.form == Form.TRI) .65f else 1.75f)) / .6f).coerceIn(0f, 1f)) { val z = (if (s.form == Form.BOOK) 1f else if (s.form == Form.TRI) .65f else 1.75f) + it * .6f; val a = s.h * s.w; put(s.copy(h = r1(sqrt(a * z)), w = r1(sqrt(a / z)))) }
        }
        1 -> {
            Txt("Цвета", Ty.head, m = pad.padding(top = 14.dp)); Txt("До пяти штук. Первый показан на сцене.", Ty.small, p.dim, pad.padding(bottom = 6.dp))
            FlowRow(pad, Arrangement.spacedBy(2.dp)) { for (c in (bodyColors + s.colors).distinct()) { val on = c in s.colors; Box(Modifier.size(50.dp).tap(Sfx.TICK, label = if (on) "Цвет выбран" else "Добавить цвет") { put(if (on) (if (s.colors.first() != c) s.copy(colors = listOf(c) + (s.colors - c)) else if (s.colors.size > 1) s.copy(colors = s.colors - c) else s) else s.copy(colors = (listOf(c) + s.colors).take(5))) }.padding(5.dp).border(2.5.dp, if (s.colors.first() == c) p.accent else if (on) p.ink else Color.Transparent, CircleShape).padding(5.dp).background(rgb(c), CircleShape).border(1.dp, p.line, CircleShape)) } }
            Pick("Фактура", Texture.entries.map { it to it.title }, s.texture) { put(s.copy(texture = it, back = if (it == Texture.LEATHER) "ble" else if (s.back == "ble") "bgl" else s.back)) }
            Pick("Надпись", listOf(0 to "Без надписи", 1 to "Внизу", 2 to "Крупно"), s.label) { put(s.copy(label = it)) }
            Comps("Спинка", "back", s.back, year) { put(s.copy(back = it.id, texture = if (it.id == "ble") Texture.LEATHER else if (s.texture == Texture.LEATHER) Texture.MATTE else s.texture)) }
        }
        2 -> {
            Comps("Главная камера", "sensor", s.sensor, year) { put(s.copy(sensor = it.id, mainMp = it.a.toInt(), mainInv = it.b.toFloat())) }
            Pick("Широкая камера", listOf(0, 8, 13, 50).map { it to if (it == 0) "Нет" else "$it Мп" }, s.uwMp) { put(s.copy(uwMp = it)) }
            Pick("Зум", listOf(0f to "Нет", 2f to "2x", 3f to "3x", 3.5f to "3,5x", 5f to "5x", 10f to "3x и 10x"), if (s.tele2X > 0) 10f else s.teleX) { put(if (it == 0f) s.copy(teleMp = 0, teleX = 0f, tele2X = 0f) else if (it == 10f) s.copy(teleMp = 50, teleX = 3f, tele2X = 10f) else s.copy(teleMp = max(50, s.teleMp), teleX = it, tele2X = 0f)) }
            Pick("Фронтальная", listOf(8, 16, 32, 50).map { it to "$it Мп" }, s.frontMp) { put(s.copy(frontMp = it)) }
            Pick("Блок камер", camNames, s.cam) { put(s.copy(cam = it)) }
        }
        3 -> {
            Comps("Экран", "display", s.display, year, { !s.form.fold || !it.id.startsWith("lcd") }) { put(s.copy(display = it.id, nits = it.a.toInt(), finger = if (it.id.startsWith("lcd") && s.finger != "fface") "fside" else s.finger)) }
            Pick("Частота", listOf(60, 90, 120, 144, 165).map { it to "$it Гц" }, s.hz) { put(s.copy(hz = it)) }
            Pick("Чёткость", listOf("H" to "HD+", "F" to "Full HD+", "K" to "1.5K", "Q" to "Quad HD+"), s.res) { put(s.copy(res = it)) }
            Pick("Вырез", Cutout.entries.map { it to it.title }, s.cutout) { put(s.copy(cutout = it)) }
            Slide("Рамки вокруг экрана", "${Fmt.num(s.bezel.toDouble())} мм", (s.bezel - 1f) / 4f) { put(s.copy(bezel = r1(1f + it * 4))) }
            Comps("Стекло", "glass", s.glass, year, { it.id == "utg" == s.form.fold }) { put(s.copy(glass = it.id)) }
        }
        4 -> {
            val chips = remember(now / DAY) { Catalog.chips.filter { it.date <= now && it.date > now - 1500 * DAY }.sortedByDescending { it.antutu } }
            Txt("Чип", Ty.head, m = pad.padding(top = 14.dp, bottom = 7.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), state = rememberLazyListState(chips.indexOfFirst { it.id == s.chip }.coerceAtLeast(0))) { items(chips.size) { i -> val c = chips[i]; Card(c.name, "${c.maker}, ${Season.date(c.date).year}, ${c.nm} нм", "${Fmt.short(c.antutu * 1000)} AnTuTu, " + if (c.heat > 7) "горячий" else if (c.heat > 5) "тёплый" else "прохладный", "$${Fmt.num(c.price)}", c.id == s.chip) { put(s.copy(chip = c.id, modem = if (!c.g5) "m4g" else if (s.modem == "m4g") (if (c.maker == "MediaTek") "mtk5" else "x35") else s.modem)) } } }
            Pick("Память", listOf(4, 6, 8, 12, 16, 24).map { it to "$it ГБ" }, s.ram, "цены ×${Fmt.num(b.dram)} к обычным") { put(s.copy(ram = it)) }
            Pick("Накопитель", listOf(64, 128, 256, 512, 1024, 2048).map { it to if (it >= 1024) "${it / 1024} ТБ" else "$it ГБ" }, s.storage) { put(s.copy(storage = it)) }
            Comps("Охлаждение", "cooling", s.cool, year) { put(s.copy(cool = it.id)) }
            Comps("Тип памяти", "ram", s.mem, year) { put(s.copy(mem = it.id)) }; Comps("Тип накопителя", "storage", s.store, year) { put(s.copy(store = it.id)) }
        }
        5 -> {
            Slide("Ёмкость", "${Fmt.grouped(s.mah.toLong())} мА·ч", (s.mah - 2500) / 9500f) { put(s.copy(mah = ((2500 + it * 9500) / 100).roundToInt() * 100)) }
            Txt("Хватит на ${Fmt.num(e.hours)} часов экрана", Ty.small, p.dim, pad)
            Comps("Аккумулятор", "battery", s.battery, year) { put(s.copy(battery = it.id)) }
            Pick("Зарядка", listOf(18, 25, 33, 45, 67, 90, 120, 150).map { it to "$it Вт" }, s.watt) { put(s.copy(watt = it)) }
            Pick("Без провода", listOf(0, 15, 25, 50, 80).map { it to if (it == 0) "Нет" else "$it Вт" }, s.wireless) { put(s.copy(wireless = it)) }
        }
        6 -> {
            Comps("Рамка", "frame", s.frame, year) { put(s.copy(frame = it.id)) }
            Pick("Защита от воды", listOf(0 to "Нет", 54 to "Брызги", 65 to "Дождь", 68 to "Под водой", 69 to "Под напором"), when { s.ip >= 69 -> 69; s.ip >= 67 -> 68; s.ip >= 65 -> 65; s.ip >= 50 -> 54; else -> 0 }) { put(s.copy(ip = it)) }
            if (s.form.fold) Comps("Шарнир", "hinge", s.hinge, year) { put(s.copy(hinge = it.id)) }
            Comps("Сканер отпечатка", "finger", s.finger, year, { !s.lcd || it.id == "fside" || it.id == "fface" }) { put(s.copy(finger = it.id)) }
            Pick("Кнопки", listOf(false to "Справа", true to "Слева"), s.leftButtons) { put(s.copy(leftButtons = it)) }
            Pick("Чинится дома", listOf(false to "Обычный корпус", true to "На винтах, модули"), s.modular, "модули занимают место") { put(s.copy(modular = it)) }
        }
        else -> {
            Comps("Модем", "modem", s.modem, year, { it.id != "c2" && (s.chipInfo.g5 || it.id == "m4g") }) { put(s.copy(modem = it.id)) }
            Comps("Wi-Fi", "wifi", s.wifi, year) { put(s.copy(wifi = it.id)) }
            Pick("Оплата касанием", listOf(true to "Есть NFC", false to "Нет"), s.nfc) { put(s.copy(nfc = it)) }
            Comps("Звук", "speaker", s.speaker, year) { put(s.copy(speaker = it.id)) }; Comps("Вибрация", "haptic", s.haptic, year) { put(s.copy(haptic = it.id)) }
        }
    }
}

/** Новая форма с разумными размерами, чтобы телефон сразу выглядел правильно. */
fun shape(s: PhoneSpec, f: Form): PhoneSpec = when (f) {
    Form.FLIP -> s.copy(form = f, h = 167f, w = 74f, d = 6.9f, diag = 6.9f, mah = min(s.mah, 4500), hinge = "h2", glass = "utg", cam = "h3", teleMp = 0, teleX = 0f, tele2X = 0f)
    Form.BOOK -> s.copy(form = f, h = 157f, w = 143f, d = 4.8f, diag = 8f, mah = min(s.mah, 5200), hinge = "h2", glass = "utg")
    Form.TRI -> s.copy(form = f, h = 159f, w = 219f, d = 4.2f, diag = 10f, mah = min(s.mah, 5600), hinge = "h3", glass = "utg")
    Form.RUGGED -> s.copy(form = f, h = 172f, w = 81f, d = 15f, diag = 6.7f, hinge = "", glass = if (s.glass == "utg") "vic" else s.glass, ip = 69, back = "bfi", mah = max(s.mah, 6500))
    Form.COMPACT -> s.copy(form = f, h = 146f, w = 70f, d = 8f, diag = 6f, hinge = "", glass = if (s.glass == "utg") "vic" else s.glass, mah = min(s.mah, 5000))
    else -> s.copy(form = f, h = 161f, w = 76f, d = 8f, diag = 6.7f, hinge = "", glass = if (s.glass == "utg") "vic" else s.glass)
}.let { if (it.form.fold && it.lcd) it.copy(display = "oledf", nits = 1600) else it }

/** Испытания прототипа: шесть коротких сценок. */
@Composable
private fun Trials(b: MakeBase, d: Draft, set: (Draft) -> Unit, back: () -> Unit, next: () -> Unit) {
    val p = pal; val rel = d.attention[4] / 3.0; val l = remember(d.spec, d.attention) { Studio.tests(d.spec, rel) }; val calm = LocalCalm.current
    var at by rememberSaveable { mutableIntStateOf(if (d.tested > 0) 6 else 0) }; val k = remember { Animatable(0f) }; val pic = Pic(d.spec, b.brand.name, 0, b.brand.look.wall, b.brand.color); var show by remember { mutableIntStateOf(0) }
    val i = if (at < l.size) at else show
    LaunchedEffect(at) { if (at >= l.size) { if (d.tested < 6) set(d.copy(tested = 6)); return@LaunchedEffect }; k.snapTo(0f); k.animateTo(1f, tween(if (calm) 60 else 1500, easing = LinearEasing)); core.sound.play(if (l[at].id == "drop" && l[at].score < 45) Sfx.CRACK else if (l[at].score >= 45) Sfx.POP else Sfx.BAD); delay(if (calm) 60 else 380); show = at; at++ }
    LaunchedEffect(show) { if (at >= l.size) { k.snapTo(0f); k.animateTo(1f, tween(if (calm) 60 else 1500, easing = LinearEasing)) } }
    Page("Испытания", d.name, main = { if (at < l.size) MainButton("Пропустить") { at = l.size } else MainButton("Всё нравится, дальше") { next() } }, onBack = back) {
        item { Canvas(Modifier.fillMaxWidth().height(280.dp).background(p.stage)) { trial(l[i].id, k.value, l[i].score, pic, p) }
            Column(pad.padding(top = 16.dp)) { Txt(l[i].name, Ty.title); Txt(if (at < l.size && k.value < .95f) "Проверяем" else l[i].verdict, c = p.dim) } }
        items(l.size) { n -> val x = l[n]; val c = if (x.score >= 70) p.good else if (x.score >= 45) p.warn else p.bad
            AnimatedVisibility(n < at) { Row(pad.tap(scale = .985f) { show = n }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Txt("${x.score}", Ty.title, c, Modifier.width(46.dp)); Column(Modifier.weight(1f)) { Txt(x.name, Ty.head); Bar(x.score / 100f, c, Modifier.padding(vertical = 5.dp), 5.dp); if (x.score < 70) Txt(x.verdict, Ty.small, p.dim) }; if (x.fix != null) { Spacer(Modifier.width(10.dp)); Txt(x.fixLabel, Ty.small.copy(fontWeight = Ty.head.fontWeight), p.accent, Modifier.width(110.dp).tap(Sfx.GOOD) { set(d.copy(spec = x.fix!!)); show = n }.padding(6.dp), align = TextAlign.End) } } } }
        if (at >= l.size) item { Txt("Можно исправить слабое место или рискнуть и выпустить как есть.", Ty.small, p.dim, pad.padding(top = 12.dp)) }
    }
}

private fun DrawScope.trial(id: String, k: Float, score: Int, pic: Pic, p: Pal) {
    val s = pic.spec; val ground = size.height * .86f; val h = size.height * .62f; val w = h * s.w / s.h; val bad = score < 45; val acc = rgb(pic.accent)
    fun phone(cx: Float, bottom: Float, face: Boolean = true, rot: Float = 0f) = rotate(rot, Offset(cx, bottom - h / 2)) { val r = Rect(cx - w / 2, bottom - h, cx + w / 2, bottom); with(PhoneArt) { if (face) front(s, pic.body, r, pic.wall, acc) else back(s, pic.body, pic.brand, r) } }
    when (id) {
        "drop" -> { val t = (k / .45f).coerceAtMost(1f); val fall = t * t; val b = if (k > .45f) -kotlin.math.abs(sin((k - .45f) * 9f)) * 34.dp.toPx() * (1 - k) else 0f
            drawRect(mix(p.stage, p.ink, .14f), Offset(0f, ground), Size(size.width, size.height - ground)); phone(center.x, -h * .2f + (ground + h * .2f) * fall + b, rot = (1 - fall) * 28f + if (k > .45f) sin(k * 30f) * 5f * (1 - k) else 0f)
            if (k > .45f && bad) { val r = Rect(center.x - w / 2, ground - h, center.x + w / 2, ground); FaultFx.draw(this, "crack", PhoneArt.screen(s, r), k, 3) }; if (k in .45f.. .8f) for (i in 0..7) { val a = 3.14f + i * .45f; val d = (k - .45f) * 260.dp.toPx(); drawCircle(p.dim.copy(alpha = (.8f - k) * 2), 3.dp.toPx(), Offset(center.x + cos(a) * d, ground + sin(a) * d * .35f)) } }
        "water" -> { phone(center.x, ground); val y = size.height * (1f - .82f * (k * 1.6f).coerceAtMost(1f)); val path = Path().apply { moveTo(0f, size.height); lineTo(0f, y); for (i in 0..24) lineTo(size.width * i / 24, y + sin(i * .8f + k * 14) * 5.dp.toPx()); lineTo(size.width, size.height); close() }; drawPath(path, Color(0xFF4FA6CF).copy(alpha = .42f)); for (i in 0..14) { val t = (k * 1.4f + i * .137f) % 1f; val q = ground - (ground - y) * t; if (q > y) drawCircle(Color.White.copy(alpha = .6f), (2 + i % 4).dp.toPx(), Offset(center.x + ((i * 37) % 100 - 50) / 50f * w * .8f, q), style = Stroke(1.5.dp.toPx())) }; if (bad && k > .7f) FaultFx.draw(this, "line", PhoneArt.screen(s, Rect(center.x - w / 2, ground - h, center.x + w / 2, ground)), k, 5) }
        "bend" -> { val a = sin(k * 3.14f) * if (bad) 26f else if (score < 70) 12f else 4f; val L = size.width * .56f; val th = (s.d * L / s.h).coerceAtLeast(9.dp.toPx()); val y = size.height * .55f; val x0 = center.x - L / 2; val q = Path().apply { moveTo(x0, y); quadraticTo(center.x, y + a.dp.toPx() * 1.9f, x0 + L, y) }; drawPath(q, mix(pic.body, Color.Black, .25f), style = Stroke(th, cap = StrokeCap.Round)); drawPath(q, mix(pic.body, Color.White, .3f), style = Stroke(th * .42f, cap = StrokeCap.Round)); val f = sin(k * 3.14f) * 30.dp.toPx()
            fun press(x: Float, d: Float, y1: Float) { drawRoundRect(p.dim, Offset(x - 10.dp.toPx(), if (d > 0) y1 - 70.dp.toPx() else y1), Size(20.dp.toPx(), 70.dp.toPx()), CornerRadius(10.dp.toPx())) }
            press(center.x, 1f, y - th / 2 - 34.dp.toPx() + f + a); press(x0 + 24.dp.toPx(), -1f, y + th / 2 + 3.dp.toPx()); press(x0 + L - 24.dp.toPx(), -1f, y + th / 2 + 3.dp.toPx()) }
        "heat" -> { phone(center.x, ground, false); val hot = (1 - score / 100f) * k; val c = mix(Color(0xFF3AB7D8), Color(0xFFFF4B2B), hot); drawRoundRect(Brush.radialGradient(listOf(c.copy(alpha = .85f * k), c.copy(alpha = .15f * k)), Offset(center.x, ground - h * .68f), h * .7f), Offset(center.x - w / 2, ground - h), Size(w, h), CornerRadius(s.corner * w / s.w)); for (i in 0..2) { val x = center.x + (i - 1) * w * .32f; val t = (k * 2 + i * .3f) % 1f; val pth = Path().apply { moveTo(x, ground - h - 6.dp.toPx() - t * 18.dp.toPx()); cubicTo(x + 8.dp.toPx(), ground - h - 14.dp.toPx() - t * 18.dp.toPx(), x - 8.dp.toPx(), ground - h - 22.dp.toPx() - t * 18.dp.toPx(), x, ground - h - 30.dp.toPx() - t * 18.dp.toPx()) }; drawPath(pth, c.copy(alpha = (1 - t) * hot * 1.6f.coerceAtMost(1f)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) } }
        "battery" -> { phone(center.x, ground); val v = 1 - k * (1 - score / 100f); FaultFx.draw(this, "", Rect.Zero, 0f, 0); val r = Rect(center.x + w * .75f, ground - h * .8f, center.x + w * .75f + 34.dp.toPx(), ground); if (r.right < size.width) { drawRoundRect(p.dim, r.topLeft, r.size, CornerRadius(9.dp.toPx()), style = Stroke(3.dp.toPx())); drawRoundRect(p.dim, Offset(r.center.x - 7.dp.toPx(), r.top - 7.dp.toPx()), Size(14.dp.toPx(), 5.dp.toPx()), CornerRadius(3.dp.toPx())); val hh = (r.height - 12.dp.toPx()) * v; drawRoundRect(if (v > .5f) p.good else if (v > .25f) p.warn else p.bad, Offset(r.left + 6.dp.toPx(), r.bottom - 6.dp.toPx() - hh), Size(r.width - 12.dp.toPx(), hh), CornerRadius(4.dp.toPx())) }
            val o = Offset(center.x - w * 1.1f, ground - h * .5f); val rr = 34.dp.toPx(); if (o.x - rr > 0) { drawCircle(p.dim, rr, o, style = Stroke(3.dp.toPx())); drawLine(p.ink, o, o + Offset(sin(k * 12.5f) * rr * .6f, -cos(k * 12.5f) * rr * .6f), 3.dp.toPx(), StrokeCap.Round); drawLine(p.ink, o, o + Offset(sin(k * 50f) * rr * .8f, -cos(k * 50f) * rr * .8f), 2.dp.toPx(), StrokeCap.Round) } }
        else -> { val q = score / 100f; val ww = size.width * .66f; val hh = ww * .62f; val r = Rect(center.x - ww / 2, center.y - hh / 2, center.x + ww / 2, center.y + hh / 2); clipRect(r.left, r.top, r.right, r.bottom) { drawRect(Brush.verticalGradient(listOf(Color(0xFF16244A), Color(0xFF4A4F86), Color(0xFFE8925A)), r.top, r.bottom), r.topLeft, r.size); drawCircle(Color(0xFFFFE9B0).copy(alpha = .5f + .5f * q), hh * .10f, Offset(r.right - ww * .22f, r.top + hh * .25f)); for (i in 0..8) { val x = r.left + ww * (i / 9f); val bh = hh * (.25f + ((i * 53) % 40) / 100f); drawRect(Color(0xFF141A2C), Offset(x, r.bottom - bh), Size(ww / 9.6f, bh)); for (j in 0..3) for (n in 0..1) if ((i * 7 + j * 3 + n) % 3 != 0) drawRect(Color(0xFFFFD27A).copy(alpha = .35f + .65f * q), Offset(x + ww * (.018f + .04f * n), r.bottom - bh + hh * (.05f + j * .08f)), Size(ww * .02f, hh * .035f)) }
                val noise = ((1 - q) * 900 * k).toInt(); for (i in 0 until noise) { val u = Rnd.u(3L, i.toLong(), (k * 12).toLong()).toFloat(); val v = Rnd.u(4L, i.toLong(), (k * 12).toLong()).toFloat(); drawRect((if (i % 2 == 0) Color.White else Color.Black).copy(alpha = .22f), Offset(r.left + ww * u, r.top + hh * v), Size(3.dp.toPx(), 3.dp.toPx())) }; if (k < .25f) drawRect(Color.White.copy(alpha = 1 - k * 4), r.topLeft, r.size) }; drawRoundRect(Color.White, r.topLeft, r.size, CornerRadius(8.dp.toPx()), style = Stroke(5.dp.toPx())) }
    }
}

/** Имя, цена, страны, тираж и внимание команды. */
@Composable
private fun PlanStep(b: MakeBase, d: Draft, set: (Draft) -> Unit, back: () -> Unit, go: () -> Unit) {
    val p = pal; val sh = sheets; val ev = remember(d.spec) { Evaluator.eval(d.spec, 1 + (b.dram - 1) * Engine.BOM_MEM, 1 + (b.nand - 1) * Engine.BOM_MEM) }; val sum = d.attention.sum()
    val runs = listOf(100_000L, 300_000L, 1_000_000L, 3_000_000L, 10_000_000L)
    Page("Последние штрихи", main = { MainButton("Разработать и собрать", ico = "factory", enabled = d.name.isNotBlank()) { go() } }, onBack = back) {
        item { Row(pad, verticalAlignment = Alignment.CenterVertically) { Thumb(Pic(d.spec, b.brand.name, 0, 0, b.brand.color), 108.dp); Spacer(Modifier.width(16.dp)); Column { Txt("Как назовём", Ty.small, p.dim); Spacer(Modifier.height(6.dp)); Field(d.name, "Имя телефона", max = 28) { set(d.copy(name = it)) } } } }
        item {
            Section("Внимание команды"); Txt("Силы одни на всех: прибавил в одном, убавилось в другом.", Ty.small, p.dim, pad)
            for (i in 0..4) Row(pad.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Txt(Studio.areas[i], m = Modifier.width(112.dp)); Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { for (n in 1..5) Box(Modifier.weight(1f).height(36.dp).tap(Sfx.TICK, label = "${Studio.areas[i]} $n из 5") { set(d.copy(attention = d.attention.toMutableList().also { it[i] = n })) }.padding(vertical = 5.dp).background(if (n <= d.attention[i]) p.accent else p.raise, RoundedCornerShape(9.dp))) }; Txt(Fmt.pct(d.attention[i].toDouble() / sum, 0), Ty.small, p.dim, Modifier.width(46.dp), align = TextAlign.End) }
        }
        item {
            Section("Цена"); Row(pad, verticalAlignment = Alignment.CenterVertically) { Txt(Fmt.price(d.price), Ty.big, m = Modifier.weight(1f)); Soft("Совет: ${Fmt.price(ev.recommended)}") { set(d.copy(price = ev.recommended)) } }
            val lo = max(39.0, ev.cost * .8); val hi = ev.cost * 3.6; SliderBar(((d.price - lo) / (hi - lo)).toFloat(), Modifier.padding(horizontal = 8.dp), "Цена") { set(d.copy(price = Evaluator.nice(lo + (hi - lo) * it))) }
            val pr = d.price * .85 - ev.cost; Txt(if (pr >= 0) "С каждого телефона останется ${Fmt.price(pr)}" else "С каждого телефона теряем ${Fmt.price(-pr)}. Денег хватит, но в отчёте будет минус.", Ty.small, if (pr >= 0) p.good else p.bad, pad)
        }
        item {
            Section("Первый тираж"); Chips(runs.map { Fmt.short(it) }, runs.indexOf(d.run)) { set(d.copy(run = runs[it])) }
            Section("Реклама"); Seg(listOf("Нет", "Немного", "Много", "Везде"), d.ads, pad) { set(d.copy(ads = it)) }
            Section("Версии", more = null); Txt("Выйдут вместе с основной моделью", Ty.small, p.dim, pad.padding(bottom = 8.dp))
            FlowRow(pad, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Studio.versions.forEachIndexed { i, v -> val nm = if (i == 4) "Больше памяти" else v; Chip(nm, v in d.variants) { set(d.copy(variants = if (v in d.variants) d.variants - v else d.variants + v)) } } }
            if (d.variants.isNotEmpty()) Txt(d.variants.joinToString(". ") { v -> val i = Studio.versions.indexOf(v); "${if (i == 4) "Больше памяти" else v}: ${Fmt.lower(Studio.versionNotes[i])}, ${Fmt.price(Evaluator.nice(d.price * Studio.versionPrice[i]))}" } + ".", Ty.small, p.dim, pad.padding(top = 8.dp))
        }
        item { Column(pad.padding(top = 22.dp)) {
            Line("Где продаём", if (d.countries.isEmpty()) "Во всех странах" else "${d.countries.size} ${Fmt.plural(d.countries.size.toLong(), "страна", "страны", "стран")}", ico = "globe", onClick = { sh.show { CountryPick(d.countries) { set(d.copy(countries = it)) } } }); Rule()
            Line("Через кого", Studio.channels.filterIndexed { i, _ -> d.channels shr i and 1 == 1 }.joinToString(", ").ifEmpty { "Только по предзаказу" }, ico = "store", onClick = { sh.show { ChannelPick(d.channels) { set(d.copy(channels = it)) } } }); Rule()
            Line("Линейка", d.line.ifBlank { "Новая линейка" }, ico = "phones", onClick = { sh.show { LinePick(d.line, b.lines) { set(d.copy(line = it)) } } })
        } }
    }
}

@Composable
fun ColumnScope.CountryPick(sel: List<Int>, set: (List<Int>) -> Unit) {
    var cur by remember { mutableStateOf(sel.toSet()) }; val all = Catalog.countries; val p = pal; val sh = sheets
    fun put(x: Set<Int>) { cur = if (x.size == all.size) emptySet() else x; set(cur.toList()) }
    Txt("Где продаём", Ty.title); Spacer(Modifier.height(10.dp)); Chip("Весь мир", cur.isEmpty(), ico = "globe") { put(emptySet()) }
    for ((r, l) in all.groupBy { it.region }) { val ids = l.map { it.i }.toSet(); val on = cur.containsAll(ids)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Txt(r, Ty.head, m = Modifier.weight(1f)); Txt(if (on) "Убрать все" else "Все", Ty.small, p.accent, Modifier.tap { put(if (on) cur - ids else cur + ids) }.padding(8.dp)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (c in l) Chip(c.name, c.i in cur) { put(if (c.i in cur) cur - c.i else cur + c.i) } } }
    Spacer(Modifier.height(18.dp)); MainButton("Готово") { sh.hide() }
}
@Composable
private fun ColumnScope.ChannelPick(c0: Int, set: (Int) -> Unit) { var c by remember { mutableIntStateOf(c0) }; val sh = sheets; val notes = listOf("Телефон в рассрочку вместе с тарифом", "Витрины в каждом торговом центре", "Дороже держать, зато сервис свой", "Дешевле всего и быстрее всего"); Txt("Через кого продаём", Ty.title); Studio.channels.forEachIndexed { i, n -> Line(n, notes[i], end = { Toggle(c shr i and 1 == 1, n) { c = c xor (1 shl i); set(c) } }) }; Spacer(Modifier.height(14.dp)); MainButton("Готово") { sh.hide() } }
@Composable
private fun ColumnScope.LinePick(l0: String, l: List<String>, set: (String) -> Unit) { var t by remember { mutableStateOf(l0) }; val sh = sheets; Txt("Линейка", Ty.title); Spacer(Modifier.height(10.dp)); Field(t, "Имя линейки", max = 24) { t = it; set(it) }; Spacer(Modifier.height(12.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (x in l.take(14)) Chip(x, x == t) { t = x; set(x) } }; Spacer(Modifier.height(16.dp)); MainButton("Готово") { sh.hide() } }
