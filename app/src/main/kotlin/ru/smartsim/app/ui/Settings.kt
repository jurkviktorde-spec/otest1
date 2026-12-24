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

@Composable
fun SettingsPage() {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope(); val pr = core.prefs; val s = live(Unit, 5) { it.w.settings } ?: Settings()
    fun set(f: (Settings) -> Settings) = core.go { Game.settings(it, f(it.w.settings)) }
    val save = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> if (u != null) sc.launch { val ok = runCatching { val b = core.export(); withContext(Dispatchers.IO) { core.app.contentResolver.openOutputStream(u)!!.use { it.write(b) } } }.isSuccess; say(if (ok) "Копия мира сохранена" else "Не получилось записать файл") } }
    val load = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u -> if (u != null) sc.launch { val b = runCatching { withContext(Dispatchers.IO) { core.app.contentResolver.openInputStream(u)!!.use { it.readBytes() } } }.getOrNull(); val err = if (b == null) "Не получилось прочитать файл" else core.import(b); say(err ?: "Мир загружен"); if (err == null) nav.home() } }
    Page("Настройки") {
        item { Txt("Вид", Ty.title, m = pad.padding(bottom = 10.dp)); Seg(listOf("Как в телефоне", "Светлая", "Тёмная"), pr.theme, pad) { pr.theme = it }; Column(pad.padding(top = 8.dp)) { Line("Меньше анимаций", "Экраны меняются без движения", end = { Toggle(pr.calm, "Меньше анимаций") { pr.calm = it } }); Rule(); Line("Подсказки", "Короткие советы по ходу игры", end = { Toggle(pr.hints, "Подсказки") { pr.hints = it } }); Rule(); Line("Для профи", "Сразу показывать точные цифры", end = { Toggle(pr.pro, "Для профи") { pr.pro = it } }) } }
        item { Section("Звук"); Row(pad) { Txt("Звуки", m = Modifier.weight(1f)); Txt("${pr.sfx}%", c = p.dim) }; SliderBar(pr.sfx / 100f, Modifier.padding(horizontal = 8.dp), "Звуки", onDone = { core.sound.play(Sfx.GOOD) }) { pr.sfx = (it * 100).roundToInt() }; Row(pad) { Txt("Музыка", m = Modifier.weight(1f)); Txt("${pr.music}%", c = p.dim) }; SliderBar(pr.music / 100f, Modifier.padding(horizontal = 8.dp), "Музыка") { pr.music = (it * 100).roundToInt(); core.sound.musicOn(true) }; Column(pad) { Line("Вибрация", end = { Toggle(pr.haptic, "Вибрация") { pr.haptic = it } }) } }
        item { Section("Уведомления"); Column(pad) { Line("Присылать важное", "Рекорды, проблемы, конец раздачи", end = { Toggle(pr.notify, "Присылать важное") { pr.notify = it } }); if (pr.notify) { Rule(); Line("И мелочи тоже", "Каждый завершённый выпуск", end = { Toggle(pr.minor, "И мелочи тоже") { pr.minor = it } }) } }
            if (pr.notify) { Txt("Не больше в день", m = pad.padding(top = 10.dp, bottom = 8.dp)); Seg(listOf("1", "3", "5", "10"), listOf(1, 3, 5, 10).indexOf(pr.perDay), pad) { pr.perDay = listOf(1, 3, 5, 10)[it] }; Txt("Тихие часы: с ${pr.quietFrom}:00 до ${pr.quietTo}:00", m = pad.padding(top = 16.dp, bottom = 8.dp)); val f = listOf(20, 21, 22, 23, 0); Chips(f.map { "с $it:00" }, f.indexOf(pr.quietFrom)) { pr.quietFrom = f[it] }; Spacer(Modifier.height(8.dp)); val t = listOf(6, 7, 8, 9, 10); Chips(t.map { "до $it:00" }, t.indexOf(pr.quietTo)) { pr.quietTo = t[it] }
                Column(pad.padding(top = 8.dp)) { Line("Разрешение Android", if (Alarms.allowed(core.app)) "Включено" else "Выключено: уведомления не придут", ico = "bell", tint = if (Alarms.allowed(core.app)) p.good else p.bad, onClick = { runCatching { core.app.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, core.app.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }) } } }
        item { Section("Мир"); val lv = listOf("Спокойно", "Как в жизни", "Бурно"); Txt("Кризисы и поломки", m = pad.padding(bottom = 8.dp)); Seg(lv, s.crises, pad) { i -> set { it.copy(crises = i) } }; Txt("Конкуренты", m = pad.padding(top = 16.dp, bottom = 8.dp)); Seg(listOf("Мягкие", "Как в жизни", "Злые"), s.rivals, pad) { i -> set { it.copy(rivals = i) } }; Txt("Спрос", m = pad.padding(top = 16.dp, bottom = 8.dp)); Seg(listOf("Слабый", "Как в жизни", "Высокий"), s.demand, pad) { i -> set { it.copy(demand = i) } }
            Column(pad.padding(top = 8.dp)) { Line("Большие события", "Дефицит, пошлины, скандалы", end = { Toggle(s.events, "Большие события") { x -> set { it.copy(events = x) } } }); Rule(); Line("Управлять чужими телефонами", "Иначе только своей маркой", end = { Toggle(s.allBrands, "Управлять чужими телефонами") { x -> set { it.copy(allBrands = x) } } }); Pro { AutoRules(); Line("Допечатывать тираж самому", "Склад не опустеет", end = { Toggle(s.autoReprint, "Допечатывать тираж") { x -> set { it.copy(autoReprint = x) } } }) } } }
        item { Section("Сохранение"); Column(pad) { Txt("Мир сохраняется сам после каждого действия.", Ty.small, p.dim); Line("Сохранить копию в файл", ico = "files", onClick = { save.launch("smartphone-world.sim") }); Rule(); Line("Загрузить из файла", "Нынешний мир заменится", ico = "rollback", onClick = { load.launch(arrayOf("*/*")) }); Rule(); Line("Начать с нуля", "Стереть всё и создать новый мир", ico = "wipe".let { if (Ico.has(it)) it else "reboot" }, tint = p.bad, onClick = { nav.go("restart") }) } }
        item { Section("Об игре"); Column(pad) { Txt("Версия ${ru.smartsim.app.BuildConfig.VERSION_NAME}. Работает без интернета и ничего о тебе не собирает.", c = p.dim); Txt("Это симуляция: к настоящим телефонам она не подключается. Люди, цитаты и события вымышлены. Данные о моделях и рынке собраны по открытым источникам до декабря 2026 года, оценки помечены.", Ty.small, p.dim, Modifier.padding(top = 8.dp)); Txt("Шрифты Onest и Unbounded: SIL Open Font License 1.1. Контуры стран: Natural Earth, общественное достояние.", Ty.small, p.faint, Modifier.padding(top = 8.dp)) } }
    }
}

/** Сброс мира: показать, что исчезнет, предложить копию, удерживать кнопку две секунды. */
@Composable
fun RestartPage() {
    val p = pal; val sc = rememberCoroutineScope(); class V(val l: List<Pair<String, String>>); var busy by remember { mutableStateOf(false) }
    val v = live(Unit, 30) { e -> val w = e.w; V(listOf("Созданные телефоны" to "${w.models.count { it.byPlayer }}", "Свои марки" to "${w.brands.count { it.custom }}", "Выпущенные обновления" to "${w.rollouts.count { it.brand == w.player }}", "Отзывы и новости" to Fmt.grouped((w.reviews.size + w.news.size).toLong()), "Цели и награды" to "${w.goals.count { it.done > 0 }}", "Избранное и личные телефоны" to "${w.own.size}", "Возраст мира" to Fmt.dur(w.t - w.created))) }
    val save = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> if (u != null) sc.launch { val ok = runCatching { val b = core.export(); withContext(Dispatchers.IO) { core.app.contentResolver.openOutputStream(u)!!.use { it.write(b) } } }.isSuccess; say(if (ok) "Копия мира сохранена" else "Не получилось записать файл") } }
    Page("Начать с нуля") {
        item { Column(pad) { Txt("Исчезнет навсегда", Ty.big); Txt("Вернуть этот мир потом можно только из сохранённой копии.", c = p.dim, m = Modifier.padding(top = 8.dp, bottom = 14.dp)); if (v == null) Wait() else for ((a, b) in v.l) { Row(Modifier.padding(vertical = 11.dp)) { Txt(a, m = Modifier.weight(1f)); Txt(b, Ty.head) }; Rule() }; Txt("Звук, тема и настройки уведомлений останутся.", Ty.small, p.dim, Modifier.padding(vertical = 16.dp)); Soft("Сначала сохранить копию", Modifier.fillMaxWidth(), "files") { save.launch("smartphone-world.sim") }; Spacer(Modifier.height(12.dp)); if (busy) Wait() else HoldButton("Удерживай 2 секунды, чтобы стереть", 2000) { busy = true; core.scope.launch { core.restart() } } } }
    }
}

private class Found(val id: Int, val name: String, val sub: String, val pic: Pic, val price: Double, val brand: Int, val fav: Boolean)
/** Поиск по всем моделям мира. a = 1 выбор основы, 2 поиск телефона на карте. */
@Composable
fun SearchPage(a: Int) {
    val nav = nav; val p = pal; var q by rememberSaveable { mutableStateOf("") }; var f by rememberSaveable { mutableIntStateOf(0) }; var br by rememberSaveable { mutableIntStateOf(-1) }; var sort by rememberSaveable { mutableIntStateOf(0) }; val sh = sheets
    val all = live(Unit, 30) { e -> val w = e.w; w.models.filter { a != 1 || !it.old }.map { m -> val b = w.brands[m.brand]; Triple(Found(m.id, m.name, "${b.name} · ${Season.date(m.release).year}", picOf(b, m), m.price, b.id, w.own["model${m.id}"]?.fav == true), m, doubleArrayOf(e.active(m.id).toDouble(), m.release.toDouble(), m.price, m.press.toDouble())) } }
    val brands = live("b", 60) { e -> e.w.brands.filter { it.key != "other" }.sortedByDescending { e.brandActive(it.id) }.map { it.id to it.name } } ?: emptyList()
    val devs = live("d", 10) { e -> e.w.own.values.filter { it.fav && it.key.count { c -> c == '.' } == 2 }.mapNotNull { o -> Devices.byKey(e, o.key)?.let { d -> Triple(o.key, "${d.owner}, ${d.city}", e.w.models[d.model].let { it.name to picOf(e.w.brands[it.brand], it, d.color) }) } } } ?: emptyList()
    val l = remember(all, q, f, br, sort) { all.orEmpty().filter { (x, m, _) -> (q.isBlank() || q.trim().lowercase().split(' ').all { w -> "${x.name} ${x.sub} ${m.spec.chipInfo.name}".lowercase().contains(w) }) && (br < 0 || x.brand == br) && when (f) { 1 -> m.onSale; 2 -> x.fav; 3 -> x.price < 300; 4 -> x.price > 800; 5 -> m.spec.form.fold; 6 -> m.spec.mah >= 6500; 7 -> m.spec.diag <= 6.3f && !m.spec.form.fold; else -> true } }.sortedByDescending { it.third[sort] } }
    Page(if (a == 1) "Что взять за основу" else "Поиск", if (all != null) "${l.size} ${Fmt.plural(l.size.toLong(), "модель", "модели", "моделей")}" else null) {
        item { Column(pad) { Field(q, "Название, марка или чип", max = 40) { q = it } }; Spacer(Modifier.height(12.dp)); Chips(listOf("Все", "В продаже", "Избранные", "До $300", "Дороже $800", "Складные", "Большая батарея", "Компактные"), f) { f = it }; Row(pad.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Soft(brands.firstOrNull { it.first == br }?.second ?: "Все марки", ico = "down") { sh.show { OneOf("Марка", listOf(-1 to "Все марки") + brands) { br = it; sh.hide() } } }; Soft(listOf("Популярные", "Новые", "Дорогие", "По оценке")[sort], ico = "swap") { sort = (sort + 1) % 4 } }; Spacer(Modifier.height(10.dp)) }
        if (a != 1 && f == 2 && devs.isNotEmpty()) { item { Txt("Телефоны, за которыми слежу", Ty.head, m = pad.padding(vertical = 8.dp)) }; items(devs.size) { i -> val d = devs[i]; Row(pad.tap(scale = .985f) { nav.go("device", s = d.first) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Thumb(d.third.second, 64.dp, face = true); Column(Modifier.padding(start = 14.dp)) { Txt(d.second, Ty.head); Txt(d.third.first, Ty.small, p.dim) } } } }
        if (all == null) item { Wait() } else if (l.isEmpty()) item { Empty("search", "Ничего не нашлось", "Попробуй другое слово или сними фильтр.") }
        items(l.size, key = { l[it].first.id }) { i -> val x = l[i].first; Row(pad.tap(scale = .985f) { when (a) { 1 -> nav.swap("make", x.id); 2 -> nav.go("control", x.brand, x.id); else -> nav.go("model", x.id) } }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(62.dp), Alignment.Center) { Thumb(x.pic, if (x.pic.spec.w > 100) 48.dp else 78.dp) }; Column(Modifier.weight(1f).padding(start = 14.dp)) { Txt(x.name, Ty.head, lines = 2); Txt(x.sub, Ty.small, p.dim, lines = 1) }; if (x.fav) Icon("star", Modifier.padding(end = 8.dp), Color(0xFFF2A81D), 16.dp); Txt(Fmt.price(x.price), Ty.head, p.dim) } }
    }
}

private class CmpItem(val v: ModelView, val launch: List<Pair<Double, Double>>)
/** До трёх телефонов рядом и их запуски на одном графике. */
@Composable
fun ComparePage(a0: Int, b0: Int) {
    val nav = nav; val p = pal; val sh = sheets; var ids by rememberSaveable { mutableStateOf(listOf(a0, b0).filter { it >= 0 }) }
    LaunchedEffect(Unit) { if (ids.size < 2) { val add = core.read { e -> val w = e.w; val m = w.models.getOrNull(ids.firstOrNull() ?: -1); val pool = w.models.filter { it.onSale && it.id !in ids && it.brand != (m?.brand ?: -1) }; if (m != null) listOfNotNull(pool.minByOrNull { abs(it.price - m.price) - it.press * 2 }?.id) else { val mine = w.models.filter { it.brand == w.player && it.onSale }.maxByOrNull { it.release }?.id; listOfNotNull(mine, pool.filter { it.brand != w.player }.maxByOrNull { it.price + it.press }?.id) } }; ids = (ids + add).distinct() } }
    val l = live(ids, 10) { e -> ids.mapNotNull { id -> modelView(e, id)?.let { v -> val m = e.w.models[id]; CmpItem(v, (0 until m.sales.n).map { m.sales.day[it] - (m.release / DAY).toDouble() to m.sales.v[it].toDouble() }.filter { it.first >= 0 }) } } }
    val names = live("n", 60) { e -> e.w.models.filter { !it.old }.sortedByDescending { e.active(it.id) }.map { it.id to it.name } } ?: emptyList(); val cols = listOf(p.accent, p.warn, p.series[3 % p.series.size])
    Page("Сравнение", main = { MainButton(if (ids.size < 3) "Добавить телефон" else "Начать заново", ico = if (ids.size < 3) "plus" else "reboot") { if (ids.size < 3) sh.show { OneOf("Что сравнить", names.filter { it.first !in ids }.take(120)) { ids = ids + it; sh.hide() } } else ids = ids.take(1) } }) {
        if (l == null || l.isEmpty()) { item { Wait() }; return@Page }
        item { Row(pad, Arrangement.spacedBy(8.dp)) { l.forEachIndexed { i, x -> Column(Modifier.weight(1f).tap(Sfx.OPEN) { nav.go("model", x.v.id) }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.height(190.dp), Alignment.Center) { Thumb(x.v.pics[0], if (x.v.pics[0].spec.w > 100) 90.dp else 186.dp) }; Box(Modifier.padding(vertical = 8.dp).size(26.dp, 5.dp).background(cols[i], CircleShape)); Txt(x.v.name, Ty.head, lines = 2, align = TextAlign.Center); Txt(Fmt.price(x.v.price), c = p.dim); if (l.size > 1) Txt("Убрать", Ty.small, p.accent, Modifier.tap { ids = ids - x.v.id }.padding(6.dp)) } } } }
        if (l.size >= 2) item { Radar(Press.catNames, l[0].v.eval.cats.toList(), l[1].v.eval.cats.toList(), Modifier.fillMaxWidth().height(260.dp).padding(top = 12.dp), cols[0], cols[1]) }
        item { Column(pad.padding(top = 10.dp)) { val rows: List<Triple<String, (ModelView) -> Double, (Double) -> String>> = listOf(Triple("Пресса", { it.press.toDouble() }, { if (it <= 0) "—" else Fmt.num(it, 0) }), Triple("Покупатели", { it.stars }, { Fmt.num(it, 1) }), Triple("Часов экрана", { it.live.hours }, { Fmt.num(it, 1) }), Triple("Фото", { it.live.photo }, { Fmt.num(it, 0) }), Triple("Плавность", { it.live.smooth }, { Fmt.num(it, 0) }), Triple("AnTuTu, тыс.", { it.eval.antutu }, { Fmt.num(it, 0) }), Triple("Вес, г", { -it.eval.weight.toDouble() }, { Fmt.num(-it, 0) }), Triple("Прочность", { it.eval.strength }, { Fmt.num(it, 0) }), Triple("Исправны", { 1 - it.faulty }, { Fmt.pct(it, 0) }), Triple("Продано", { it.sold.toDouble() }, { Fmt.short(it.toLong()) }))
            for ((n, g, f) in rows) { val b = l.maxOf { g(it.v) }; Column(Modifier.padding(vertical = 9.dp)) { Txt(n, Ty.small, p.dim, Modifier.align(Alignment.CenterHorizontally)); Row(Modifier.padding(top = 3.dp)) { for (x in l) { val v = g(x.v); Txt(f(v), Ty.head, if (v >= b && l.any { g(it.v) != v }) p.good else p.ink, Modifier.weight(1f), align = TextAlign.Center) } } }; Rule() } } }
        if (l.any { it.launch.size > 2 }) item { Section("Запуски на одном графике"); Txt("Продажи по дням после старта", Ty.small, p.dim, pad); Chart(l.mapIndexedNotNull { i, x -> if (x.launch.size > 1) Ser(x.v.name, cols[i], x.launch) else null }, Plot.LINE, pad, fmt = { Fmt.short(it) }, x = { "${it.toInt()}-й день" }) }
        item { Column(pad) { Pro { for ((i, r) in specRows(l[0].v.pics[0].spec, l[0].v.eval).withIndex()) { Txt(r.first, Ty.small, p.dim, Modifier.padding(top = 10.dp)); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (x in l) Txt(specRows(x.v.pics[0].spec, x.v.eval)[i].second, Ty.small, m = Modifier.weight(1f)) } } } } }
    }
}
