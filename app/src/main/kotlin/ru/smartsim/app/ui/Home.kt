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

data class HomeView(
    val brand: Brand, val phones: List<HomePhone>, val today: Long, val rank: Int, val share: Double, val stars: Double, val total: Long, val ok: Long, val faulty: Long, val off: Long,
    val jobs: List<HomeJob>, val ready: List<Pair<Int, String>>, val rolls: List<HomeRoll>, val event: Pair<Int, String>?, val news: News?, val newsPic: Pic?, val review: Review?, val reviewPic: Pic?, val reviewModel: String, val unread: Int, val updates: Int,
    /** Дата мира, если время перемотали вперёд. */
    val date: String = "",
)
data class HomePhone(val id: Int, val name: String, val pic: Pic, val today: Long, val price: Double, val press: Int, val stars: Double, val soldOut: Boolean, val onSale: Boolean)
data class HomeJob(val id: Int, val title: String, val start: Long, val end: Long, val phone: Boolean)
data class HomeRoll(val id: Int, val title: String, val done: Long, val total: Long, val paused: Boolean)

fun homeView(e: Engine): HomeView? {
    val w = e.w; val b = e.me ?: return null; val live = Stats.now(e)
    val ms = w.models.filter { it.brand == b.id && !it.old }.sortedWith(compareByDescending<Model> { it.onSale }.thenByDescending { it.byPlayer }.thenByDescending { if (it.byPlayer) it.release else live.day[it.id] + (it.price * 40).toLong() }).take(12)
    val sh = Stats.marketShare(e, 7); val h = Stats.health(e, { it.brand == b.id })
    val news = w.news.lastOrNull { it.brand == b.id && it.t > w.t - 3 * DAY } ?: w.news.lastOrNull { it.big } ?: w.news.lastOrNull()
    val rv = w.reviews.lastOrNull { it.brand == b.id }
    val act = ms.filter { e.active(it.id) > 0 }; val n = act.sumOf { e.active(it.id).toDouble() }
    return HomeView(
        b, ms.map { HomePhone(it.id, it.name, picOf(b, it), live.day[it.id], it.price, it.press, it.stars, it.onSale && it.stock <= 0 && !e.autoMake(b), it.onSale) }, live.brandDay[b.id], sh.indexOfFirst { it.first == b.id } + 1, sh.firstOrNull { it.first == b.id }?.second ?: 0.0, if (n > 0) act.sumOf { it.stars * e.active(it.id) } / n else 0.0,
        h.total, h.work, h.faulty, h.off, w.jobs.filter { it.brand == b.id }.map { HomeJob(it.id, it.title, it.start, it.end, it.kind == "phone") }, w.ready.filter { it.brand == b.id }.map { it.id to it.draft.name },
        w.rollouts.filter { it.brand == b.id && it.state <= Software.PAUSED && it.total > 1 }.takeLast(2).map { HomeRoll(it.id, it.title, Software.doneNow(it, w.t), it.total, it.state == Software.PAUSED) },
        w.events.lastOrNull { it.brand == b.id && it.chosen < 0 && it.options.isNotEmpty() && it.decideBy > w.t }?.let { it.id to it.title }, news, news?.let { x -> w.models.getOrNull(x.model)?.let { picOf(w.brands[it.brand], it) } }, rv, rv?.let { r -> picOf(b, w.models[r.model]) }, rv?.let { r -> w.models[r.model].name } ?: "", w.notices.count { it.t > w.noticed && it.level > 0 }, Press.wishes(e).size,
        if (w.shift > MIN) Season.date(w.t).let { "${it.dayOfMonth} ${Fmt.months[it.monthValue - 1]}" + if (it.year != java.time.Year.now().value) " ${it.year}" else "" } else "",
    )
}

/** Главный экран: витрина, живой счётчик и четыре большие дороги. */
@Composable
fun Home() {
    val v = live(Unit, 1) { homeView(it) ?: Unit } as? HomeView; val nav = nav; val sh = sheets; val p = pal
    val away by core.away.collectAsState()
    LaunchedEffect(away) { val a = away; if (a != null) { sh.show { AwaySheet(a) }; core.away.value = null } }
    if (v == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { Wait() }; return }
    val land = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    Box(Modifier.fillMaxSize().background(p.bg)) {
        LazyColumn(Modifier.fillMaxHeight().fillMaxWidth(if (land) .62f else 1f), contentPadding = PaddingValues(bottom = if (land) 24.dp else 150.dp)) {
            item("stage") {
                Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(p.stage, p.stage, mix(p.stage, p.bg, .55f), p.bg)))) {
                    Column(Modifier.statusBarsPadding()) {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).tap(label = "Бренд") { nav.go("brand") }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Mark(v.brand.logo, 30.dp); Txt(v.brand.name, Ty.brand.copy(fontSize = Ty.title.fontSize), p.accent, Modifier.weight(1f, false), 1); Spacer(Modifier.width(4.dp)); Icon("down", c = p.accent, s = 16.dp) }
                            IcoBtn("search", "Поиск") { nav.go("search") }
                            Box { IcoBtn("bell", "Уведомления") { nav.go("notices") }; if (v.unread > 0) Txt(if (v.unread > 9) "9+" else "${v.unread}", Ty.tiny, if (p.dark) p.bg else Color.White, Modifier.align(Alignment.TopEnd).padding(4.dp).clip(CircleShape).background(p.bad).padding(horizontal = 6.dp, vertical = 1.dp)) }
                            IcoBtn("gear", "Настройки") { nav.go("settings") }
                        }
                        Shelf(v.phones, if (land) 190.dp else 306.dp)
                    }
                }
            }
            item("count") {
                Column(pad.padding(top = 4.dp).tap(scale = .99f) { nav.go("stats", 0) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Pulse(); Spacer(Modifier.width(8.dp)); Txt("Продано сегодня" + if (v.date.isEmpty()) "" else ", ${v.date}", Ty.small, p.dim, Modifier.weight(1f)); Row(Modifier.tap(Sfx.OPEN, label = "Перемотать время") { sh.show { SkipSheet() } }.clip(CircleShape).background(p.raise).padding(13.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon("skip", c = p.accent, s = 17.dp); Txt("Перемотать", Ty.small, p.accent, Modifier.padding(start = 6.dp), 1) } }
                    Running(v.today)
                    Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                        Txt("${v.rank}-е место", Ty.head); Txt("${Fmt.pct(v.share)} рынка", Ty.head, p.dim)
                        if (v.stars > 0) Row(verticalAlignment = Alignment.CenterVertically) { Txt(Fmt.num(v.stars, 1), Ty.head); Spacer(Modifier.width(5.dp)); Stars(v.stars.toFloat(), s = 13.dp) }
                    }
                }
            }
            item("busy") { Busy(v) }
            if (v.total > 0) item("health") {
                Column(pad.padding(top = 26.dp).tap(scale = .99f) { nav.go("stats", 3) }) {
                    HealthStrip(v.ok, v.faulty, v.off)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) { Fit(Fmt.short(v.ok), Ty.title); Txt("исправны", Ty.small, p.good) }
                        Column(Modifier.weight(1f)) { Fit(Fmt.short(v.faulty), Ty.title); Txt("с проблемой", Ty.small, p.warn) }
                        Column(Modifier.weight(1f)) { Fit(Fmt.short(v.off), Ty.title); Txt("отключены", Ty.small, p.dim) }
                    }
                }
            }
            v.news?.let { n -> item("news") { Section("Свежее", more = "Все новости", onMore = { nav.go("news") }); NewsHero(n, v.newsPic, pad) { nav.go("article", n.id) } } }
            v.review?.let { r -> item("review") { Section("Пишут люди", more = "Все отзывы", onMore = { nav.go("reviews") }); ReviewRow(r, v.reviewModel, v.reviewPic, pad) { nav.go("reviews") } } }
        }
        // Одна большая кнопка: сначала то, что ждёт решения, потом готовый телефон, иначе новый
        val busy = v.event != null || v.ready.isNotEmpty()
        val main: @Composable () -> Unit = {
            v.event?.let { MainButton("Принять решение", ico = "sos") { nav.go("event", it.first) } }
                ?: v.ready.firstOrNull()?.let { MainButton("Показать миру ${it.second}", ico = "phone") { nav.go("present", it.first) } }
                ?: MainButton("Создать телефон", ico = "plus") { nav.go("make") }
        }
        val docks = listOf(Triple("update", "Обновления") { nav.go("updates") }, Triple("globe", "Все телефоны") { nav.go("control") }, Triple("chart", "Статистика") { nav.go("stats", 0) }) + if (busy) listOf(Triple("plus", "Создать") { nav.go("make") }) else emptyList()
        if (land) Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.38f).systemBarsPadding().padding(16.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(p.sheet).padding(vertical = 4.dp)) { for ((i, t, f) in docks) Row(Modifier.fillMaxWidth().tap(onClick = f).padding(16.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) { Icon(i, c = p.accent, s = 21.dp); Txt(t, Ty.head, m = Modifier.padding(start = 12.dp), lines = 1) } }
            main()
        } else Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp).fillMaxWidth().background(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg.copy(alpha = .96f), p.bg, p.bg))).padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp).navigationBarsPadding()) {
            main()
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) { for ((i, t, f) in docks) Dock(i, t, Modifier.weight(1f), f) }
        }
    }
}

/** Своё изображение бренда, если игрок его выбрал. */
@Composable
fun Mark(path: String, s: Dp) {
    if (path.isEmpty()) return
    val b = remember(path) { runCatching { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() } ?: return
    Image(b, "Эмблема", Modifier.padding(end = 10.dp).size(s).clip(RoundedCornerShape(s * .28f)), contentScale = ContentScale.Crop)
}

@Composable
private fun Dock(ico: String, t: String, m: Modifier, onClick: () -> Unit) = Column(m.tap(onClick = onClick).padding(vertical = 7.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(ico, c = pal.dim, s = 21.dp); Spacer(Modifier.height(3.dp)); Fit(t, Ty.tiny, c = pal.dim, align = TextAlign.Center)
}

@Composable
fun Pulse(c: Color = pal.good) { val calm = LocalCalm.current; val k = if (calm) 0f else rememberInfiniteTransition(label = "p").animateFloat(0f, 1f, infiniteRepeatable(tween(1600)), label = "p").value; Canvas(Modifier.size(12.dp)) { drawCircle(c.copy(alpha = .35f * (1 - k)), size.width / 2 * (.5f + .5f * k)); drawCircle(c, size.width * .25f) } }

@Composable
fun HealthStrip(ok: Long, bad: Long, off: Long, m: Modifier = Modifier, h: Dp = 16.dp) { val t = (ok + bad + off).coerceAtLeast(1).toDouble(); val p = pal; ShareStrip(listOf(Triple("Исправны", ok / t, p.good), Triple("С проблемой", bad / t, p.warn), Triple("Отключены", off / t, p.faint)), m, h) }

/** Витрина: телефоны стоят на полу сцены, соседние чуть дальше. */
@Composable
private fun Shelf(l: List<HomePhone>, h: Dp) {
    val nav = nav; val p = pal
    if (l.isEmpty()) { Column(Modifier.fillMaxWidth().height(h), Arrangement.Center, Alignment.CenterHorizontally) { Thumb(Pic(PhoneSpec(colors = listOf(0x9AA6AB)), ""), h * .62f); Txt("Витрина ждёт первый телефон", Ty.head, p.dim, Modifier.padding(top = 14.dp)) }; return }
    val st = rememberPagerState { l.size }
    HorizontalPager(st, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = (LocalConfiguration.current.screenWidthDp.coerceAtMost(900) * .27f).dp), beyondViewportPageCount = 1, key = { l[it].id }) { i ->
        val d = ((st.currentPage - i) + st.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f); val x = l[i]
        Column(Modifier.fillMaxWidth().graphicsLayer { val s = 1 - .24f * d; scaleX = s; scaleY = s; alpha = 1 - .35f * d; translationY = -14.dp.toPx() * d }.tap(Sfx.OPEN, label = x.name) { nav.go("model", x.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(h - 74.dp).fillMaxWidth(), Alignment.BottomCenter) {
                Canvas(Modifier.fillMaxWidth(.9f).height(26.dp).offset(y = 9.dp)) { drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = if (p.dark) .5f else .20f), Color.Transparent), center, size.width / 2), size = size) }
                val wide = x.pic.spec.w > 100; val hh = (h - 86.dp) * if (wide) .62f else 1f
                Thumb(x.pic, hh, Modifier.fly("phone${x.id}"), label = x.name)
            }
            Spacer(Modifier.height(10.dp)); Txt(x.name, Ty.head, lines = 1, align = TextAlign.Center)
            Txt(if (!x.onSale) "Снят с продажи" else if (x.soldOut) "Закончился на складе" else "+${Fmt.grouped(x.today)} сегодня · ${Fmt.price(x.price)}", Ty.small, if (x.soldOut) p.bad else p.dim, lines = 1, align = TextAlign.Center)
        }
    }
    Spacer(Modifier.height(18.dp))
}

/** Дела, которые идут прямо сейчас. */
@Composable
private fun Busy(v: HomeView) {
    val nav = nav; val p = pal
    if (v.jobs.isEmpty() && v.ready.size < (if (v.event == null) 2 else 1) && v.rolls.isEmpty() && v.event == null) return
    Column(pad.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
        // Первый готовый телефон стоит на большой кнопке, остальные ждут строкой
        for ((id, n) in if (v.event == null) v.ready.drop(1) else v.ready) Line("$n готов", "Пора показать его миру", ico = "phone", tint = p.accent, onClick = { nav.go("present", id) })
        v.event?.let { (id, t) -> Row(Modifier.fillMaxWidth().tap(Sfx.OPEN) { nav.go("event", id) }.clip(RoundedCornerShape(22.dp)).background(p.bad.copy(alpha = .14f)).padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) { Icon("sos", c = p.bad); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Txt(t, Ty.head); Txt("Нужно твоё решение", Ty.small, p.dim) }; Icon("next", c = p.dim, s = 18.dp) } }
        for (j in v.jobs) JobRow(j) { if (j.phone) nav.go("dev", j.id) else nav.go("updates") }
        for (r in v.rolls) Column(Modifier.fillMaxWidth().tap(scale = .985f) { nav.go("rollout", r.id) }.padding(vertical = 6.dp)) { Row { Txt(r.title, Ty.head, m = Modifier.weight(1f), lines = 1); Spacer(Modifier.width(8.dp)); Txt(if (r.paused) "На паузе" else "${Fmt.short(r.done)} из ${Fmt.short(r.total)}", Ty.small, if (r.paused) p.warn else p.dim) }; Spacer(Modifier.height(7.dp)); Bar(r.done.toFloat() / r.total.coerceAtLeast(1), if (r.paused) p.warn else p.accent) }
    }
}

@Composable
fun rememberNow(ms: Long = 250): Long { var t by remember { mutableLongStateOf(core.now()) }; LaunchedEffect(Unit) { while (true) { delay(ms); t = core.now() } }; return t }

@Composable
fun JobRow(j: HomeJob, onClick: () -> Unit) {
    val t = rememberNow(); val k = ((t - j.start).toFloat() / (j.end - j.start).coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().tap(scale = .985f, onClick = onClick).padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(if (j.phone) "phone" else "update", c = pal.accent, s = 19.dp); Spacer(Modifier.width(8.dp)); Txt(j.title, Ty.head, m = Modifier.weight(1f), lines = 1); Txt(if (t >= j.end) "готово" else Fmt.dur(j.end - t), Ty.small, pal.dim) }
        Spacer(Modifier.height(7.dp)); val c = pal.accent; val bg = pal.raise; Canvas(Modifier.fillMaxWidth().height(8.dp)) { drawRoundRect(bg, cornerRadius = CornerRadius(size.height)); drawRoundRect(c, size = Size((size.width * k).coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(size.height)) }
    }
}

@Composable
private fun ColumnScope.AwaySheet(a: Game.Away) {
    val sh = sheets
    Txt("Пока тебя не было", Ty.small, pal.dim); Txt(Fmt.dur(a.to - a.from), Ty.big)
    AwayBody(a); MainButton("Продолжить") { sh.hide() }
}

/** Что произошло за время без игрока: продажи, отзывы, важные вести. */
@Composable
fun ColumnScope.AwayBody(a: Game.Away) {
    val sh = sheets; val nav = nav
    Spacer(Modifier.height(18.dp))
    Facts(Fmt.short(a.sold.coerceAtLeast(0)) to Fmt.plural(if (a.sold > 9999) 5 else a.sold, "телефон продан", "телефона продано", "телефонов продано"), (if (a.reviews > 0) Fmt.num(a.stars, 1) else "—") to if (a.reviews > 0) "${a.reviews} ${Fmt.plural(a.reviews.toLong(), "отзыв", "отзыва", "отзывов")} за это время" else "новых отзывов нет")
    if (a.notices.isNotEmpty()) { Spacer(Modifier.height(12.dp)); for (n in a.notices) Line(n.title.removePrefix("🔴 "), n.text, ico = noticeIcon(n.kind), tint = if (n.level >= 3) pal.bad else pal.accent, onClick = { sh.hide(); follow(nav, n.action, n.arg) }) }
    else for (n in a.news.take(3)) Line(n.title, News0.rubrics[News0.rubric(n.kind)], ico = "news", onClick = { sh.hide(); nav.go("article", n.id) })
    Spacer(Modifier.height(16.dp))
}
