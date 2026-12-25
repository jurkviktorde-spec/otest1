@file:Suppress("ktlint")

package ru.smartsim.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.smartsim.app.core
import ru.smartsim.app.sys.Core
import ru.smartsim.app.sys.Sfx
import ru.smartsim.sim.*

private val spans = listOf("Час" to HOUR, "День" to DAY, "Неделя" to 7 * DAY, "Месяц" to 30 * DAY)
private fun dayText(t: Long) = Season.date(t).let { "${it.dayOfMonth} ${Fmt.months[it.monthValue - 1]}" }
private fun yearText(t: Long) = "${Season.date(t).year}, ${clockText(t.toDouble())}"

/** Выбор, на сколько перемотать время. */
@Composable
fun ColumnScope.SkipSheet() {
    val sh = sheets; var k by remember { mutableIntStateOf(1) }; val to = rememberNow(1000) + spans[k].second
    Txt("Перемотать время", Ty.title); Spacer(Modifier.height(16.dp))
    Seg(spans.map { it.first }, k) { k = it }
    Spacer(Modifier.height(22.dp)); Txt("В игре будет", Ty.small, pal.dim); Txt(dayText(to), Ty.big); Txt(yearText(to), Ty.head, pal.dim)
    Spacer(Modifier.height(16.dp)); Txt("Мир проживёт каждый день: продажи, поломки, отзывы. На важном остановится сам. Вернуть время назад нельзя.", Ty.small, pal.dim)
    Spacer(Modifier.height(18.dp)); MainButton("Перемотать", ico = "skip") { sh.hide(); core.forward(spans[k].second) }
}

/** Пока время бежит, экран занят датой, картой и счётчиком продаж. Потом появляется сводка. */
@Composable
fun SkipOver(sh: Sheets) {
    val x by core.skip.collectAsState(); val end by core.skipped.collectAsState()
    LaunchedEffect(end) { val e = end; if (e != null) { core.skipped.value = null; core.away.value = null; core.sound.play(if (e.stop != null) Sfx.OPEN else Sfx.GOOD); sh.show { SkippedSheet(e) } } }
    val s = x ?: return
    val p = pal; val sc = rememberCoroutineScope(); val cam = remember { Camera() }
    val glow = live("skip", 60) { glowOf(it, Target(brand = it.w.player)) } ?: emptyList()
    BackHandler { sc.launch { core.halt() } }
    Column(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }.systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Тень ночи бежит по карте только на коротких отрезках, иначе она бы мигала
        WorldMap(cam, Modifier.fillMaxWidth().weight(1f), glow, night = s.to - s.from <= DAY, at = s.t) { }
        Column(Modifier.widthIn(max = 620.dp).padding(20.dp)) {
            Fit(dayText(s.t), Ty.giant); Txt(yearText(s.t), Ty.head, p.dim)
            Row(Modifier.padding(top = 14.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) { Txt("+${Fmt.grouped(s.sold.coerceAtLeast(0))}", Ty.title, p.good); Txt("продано", Ty.small, p.dim, Modifier.padding(start = 8.dp, bottom = 3.dp)) }
            val k = ((s.t - s.from).toFloat() / (s.to - s.from)).coerceIn(0f, 1f); val c = p.accent; val bg = p.raise
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height); drawRoundRect(bg, cornerRadius = r); drawRoundRect(c, size = androidx.compose.ui.geometry.Size((size.width * k).coerceAtLeast(size.height), size.height), cornerRadius = r) }
            Spacer(Modifier.height(18.dp)); MainButton("Остановить здесь") { sc.launch { core.halt() } }
        }
    }
}

@Composable
private fun ColumnScope.SkippedSheet(e: Core.Skipped) {
    val sh = sheets; val nav = nav; val stop = e.stop
    if (stop != null) {
        Txt("Остановились ${dayText(e.t)}", Ty.small, pal.dim); Txt(stop.title.removePrefix("🔴 "), Ty.title, if (stop.level >= 3) pal.bad else pal.ink); Txt(stop.text, Ty.small, pal.dim, Modifier.padding(top = 4.dp))
    } else { Txt("Прошло ${Fmt.dur(e.t - e.from)}", Ty.small, pal.dim); Txt("Сегодня ${dayText(e.t)}", Ty.big) }
    val a = e.away?.let { Game.Away(it.from, it.to, it.sold, it.news, it.notices.filter { n -> n.id != stop?.id }, it.reviews, it.stars) }
    if (a != null) AwayBody(a) else Spacer(Modifier.height(18.dp))
    if (stop != null && e.rest > MIN) { Soft("Мотать дальше, ещё ${Fmt.dur(e.rest)}", Modifier.fillMaxWidth(), ico = "skip") { sh.hide(); core.forward(e.rest) }; Spacer(Modifier.height(8.dp)) }
    if (stop != null) MainButton(when (stop.kind) { "ready" -> "Показать миру"; "event" -> "Принять решение"; else -> "Посмотреть" }) { sh.hide(); follow(nav, stop.action, stop.arg) }
    else MainButton("Продолжить") { sh.hide() }
}
