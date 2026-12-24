@file:Suppress("ktlint")
@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package ru.smartsim.app.live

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
import ru.smartsim.app.ui.*
import ru.smartsim.app.sys.*
import ru.smartsim.sim.*
import kotlin.math.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import ru.smartsim.sim.Target
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Job
import androidx.compose.foundation.Canvas

/** Что внутри телефона, который держим в руках. */
class HandView(val key: String, val name: String, val brand: String, val mine: Boolean, val model: Int, val pic: Pic, val style: ShellStyle, val shell: String, val family: String, val owner: String, val city: String, val country: Int, val faults: List<Int>, val charge: Int, val health: Int, val temp: Int, val off: Boolean, val locked: Boolean, val stale: Boolean, val latest: String, val photo: Double, val smooth: Double, val hours: Double, val vers: IntArray, val limits: List<Int>, val noFn: Set<Int>, val note: String, val message: String, val used: Double, val fresh: Double, val news: List<News>, val support: Boolean, val badUpd: Boolean)

fun handView(e: Engine, s: String): HandView? {
    val w = e.w; val demo = s.startsWith("demo."); val d = if (demo) null else Devices.byKey(e, s); val m = w.models.getOrNull(if (demo) s.substringAfter('.').toIntOrNull() ?: return null else d?.model ?: return null) ?: return null
    val b = w.brands[m.brand]; val last = Software.latest(w, b.id); val v = if (d != null) Devices.verOf(e, d) else last.id; val live = Faults.live(e, m); val o = w.own[s]; val lim = o?.limits?.toList() ?: emptyList()
    val msg = o?.message?.ifEmpty { null } ?: w.msgs.lastOrNull { x -> w.t - x.t < 2 * DAY && (x.target.brand < 0 || x.target.brand == b.id) && (x.target.model < 0 || x.target.model == m.id) && (x.target.country < 0 || d == null || x.target.country == d.country) }?.text ?: ""
    return HandView(s, m.name, b.name, b.id == w.player, m.id, picOf(b, m, d?.color ?: 0), b.look.let { if (it.accent == 0x3D6BFFL) it.copy(accent = b.color) else it }, w.vers[v].shell, b.family, d?.owner ?: "", d?.city ?: "", d?.country ?: Catalog.countryIdx["DE"] ?: 0, d?.faults ?: emptyList(), d?.charge ?: 87, d?.health ?: 100, d?.temp ?: 28, d?.off == true, d?.locked == true, d != null && Software.canGet(w, m, last) && Software.older(w.vers[v], last), last.shell,
        live.photo, live.smooth, live.hours, b.modVer.copyOf(), lim, lim.filter { it >= 100 }.map { it - 100 }.toSet(), o?.note ?: "", msg, d?.used ?: .22, m.fresh, w.news.takeLast(8).asReversed(), Software.supported(m, w.t), w.rollouts.any { r -> r.brand == b.id && r.newBugs.isNotEmpty() && w.bugs[r.newBugs[0]].known && r.state != Software.ROLLED && m.bugs.any { it.bug in r.newBugs && it.share > .05 } })
}
fun HandView.has(fx: String) = faults.any { Catalog.faults[it].fx == fx }

enum class St { OFF, BOOT, LOCK, HOME }
/** Всё, что происходит на экране, пока телефон в руках. */
class PhoneState(start: St) {
    var st by mutableStateOf(start); var app by mutableStateOf<String?>(null); var shade by mutableStateOf(false); var frozen by mutableStateOf(false); var crash by mutableStateOf<String?>(null); var updating by mutableFloatStateOf(-1f)
    var wifi by mutableStateOf(true); var bt by mutableStateOf(true); var air by mutableStateOf(false); var torch by mutableStateOf(false); var dark by mutableStateOf(false); var save by mutableStateOf(false); var bright by mutableFloatStateOf(.9f); var drop by mutableIntStateOf(0); var wall by mutableIntStateOf(-1); var seenMsg by mutableStateOf("")
}

/** Взять телефон в руки. */
@Composable
fun Hand(s: String) {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope(); val v0 = live(s, 1) { handView(it, s) ?: Unit }; val v = v0 as? HandView
    if (v == null) { Page("Телефон") { item { if (v0 is Unit) Empty("phone", "Телефона больше нет", "Он отслужил своё.") else Wait() } }; return }
    val dead = v.off || v.has("dead"); val z = remember { PhoneState(if (dead) St.OFF else St.LOCK) }
    LaunchedEffect(dead) { if (dead) { if (z.st != St.OFF) core.sound.play(Sfx.OFF); z.st = St.OFF; z.app = null; z.shade = false } }
    LaunchedEffect(z.st, v.has("bootloop")) { if (z.st == St.BOOT) { core.sound.play(Sfx.BOOT); do { delay(if (core.prefs.calm) 500 else 2600) } while (v.has("bootloop")); z.st = St.LOCK } }
    LaunchedEffect(v.has("bootloop")) { if (v.has("bootloop") && z.st != St.OFF) z.st = St.BOOT }
    // Поломки проявляются сами: зависания, вылеты, перезагрузки, скачки заряда
    LaunchedEffect(v.has("freeze"), v.has("slow")) { val slow = v.has("slow"); if (v.has("freeze") || slow) while (true) { delay(if (slow) 1600 else 5200); z.frozen = true; delay(if (slow) 420 else 2600); z.frozen = false } else z.frozen = false }
    LaunchedEffect(z.app, v.has("crash")) { val a = z.app; if (a != null && v.has("crash")) { delay(1700); if (z.app == a) { core.sound.play(Sfx.BAD); z.app = null; z.crash = a } } }
    LaunchedEffect(v.has("reboot")) { if (v.has("reboot")) while (true) { delay(9000); if (z.st == St.HOME) { z.app = null; z.st = St.BOOT } } }
    LaunchedEffect(v.has("batjump"), v.has("drain")) { if (v.has("batjump")) while (true) { z.drop = 0; delay(6000); z.drop = 80; delay(1500); if (z.st != St.OFF) z.st = St.OFF; delay(4000) } else if (v.has("drain")) while (z.drop < 60) { delay(1500); z.drop += 1 } else z.drop = 0 }
    fun act(k: String) { sc.launch { core.act { e -> if (k == "hot") { val m = e.w.models[v.model]; val f = Doctor.plans(e, m, v.faults.first()).firstOrNull(); if (f != null) Doctor.run(e, f) } else Control.act(e, Act(k, Target(device = s))) } } }
    fun power() { when { v.has("nobutton") && !dead -> say("Кнопка не нажимается: поломка"); dead -> say(if (v.has("dead")) "Телефон не включается. Нужен ремонт." else "Телефон отключён тобой"); z.st == St.OFF -> z.st = St.BOOT; z.app != null || z.shade -> { z.app = null; z.shade = false; z.st = St.LOCK }; z.st == St.LOCK -> { z.st = St.OFF; core.sound.play(Sfx.OFF) }; else -> { z.st = St.LOCK } } }
    androidx.activity.compose.BackHandler { when { z.updating >= 0 -> Unit; z.shade -> z.shade = false; z.app != null -> z.app = null; else -> nav.back() } }
    val hw = v.faults.firstOrNull { Catalog.faults[it].hw }; val real = !s.startsWith("demo.")
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg))).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) { IcoBtn("back", "Положить телефон") { nav.back() }; Column(Modifier.weight(1f)) { Txt(v.name, Ty.head, lines = 1); Txt(if (v.owner.isNotEmpty()) "${v.owner}, ${v.city}" else "${v.shell}, новый из коробки", Ty.small, p.dim, lines = 1) }; if (real) IcoBtn("chart", "О телефоне") { nav.go("device", s = s) } }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { PhoneFrame(v, z, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), { act(it) }) }
        if (v.faults.isNotEmpty()) Txt(v.faults.joinToString(", ") { Catalog.faults[it].name }, Ty.small, p.warn, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), 1)
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            IcoBtn("off", "Кнопка питания", bg = p.sheet) { power() }; IcoBtn("back", "Назад на телефоне", bg = p.sheet) { if (z.shade) z.shade = false else z.app = null }
            if (dead && v.off) MainButton("Включить", Modifier.weight(1f), "play") { act("on") } else if (hw != null && real) MainButton("Починить", Modifier.weight(1f), "wrench") { act("repair"); core.sound.play(Sfx.GOOD) } else if (v.faults.isNotEmpty() && real) MainButton("Перезагрузить", Modifier.weight(1f), "reboot") { z.app = null; z.st = St.BOOT; act("reboot") }
            else MainButton(if (z.st == St.OFF) "Включить" else if (z.st == St.LOCK) "Открыть" else "Домой", Modifier.weight(1f)) { when (z.st) { St.OFF -> z.st = St.BOOT; St.LOCK -> z.st = St.HOME; else -> { z.app = null; z.shade = false } } }
        }
    }
}

/** Корпус и экран: всё внутри экрана живёт в своей сетке шириной 360 точек. */
@Composable
fun PhoneFrame(v: HandView, z: PhoneState, wPx: Float, hPx: Float, act: (String) -> Unit) {
    val d = LocalDensity.current; val r = PhoneArt.fitRect(v.pic.spec, Size(wPx, hPx), with(d) { 12.dp.toPx() }); val sc = PhoneArt.screen(v.pic.spec, r); val rad = PhoneArt.screenCorner(v.pic.spec, r); val calm = LocalCalm.current
    val k = if (calm) .4f else rememberInfiniteTransition(label = "h").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "k").value; val acc = rgb(v.style.accent); val on = z.st != St.OFF; val virt = 360f * (sc.width / sc.height / .46f).coerceIn(1f, 2.4f)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { with(PhoneArt) { front(v.pic.spec, v.pic.body, r, if (z.wall >= 0) z.wall else v.style.wall, acc, on = on, face = false) } }
        if (on) CompositionLocalProvider(LocalDensity provides Density(sc.width / virt, 1f)) {
            Box(with(LocalDensity.current) { Modifier.offset { IntOffset(sc.left.roundToInt(), sc.top.roundToInt()) }.size(sc.width.toDp(), sc.height.toDp()).clip(RoundedCornerShape(rad.toDp())) }) {
                Shell(v, z, act, k)
                if (z.frozen) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }.background(Color.Black.copy(alpha = .10f)), Alignment.Center) { if (v.has("freeze")) Canvas(Modifier.size(46.dp)) { drawArc(Color.White, k * 360, 250f, false, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round)) } }
                Canvas(Modifier.fillMaxSize()) { for (f in v.faults) { val x = Catalog.faults[f].fx; if (x in setOf("crack", "line", "burn", "pixels", "water", "ghost") || x == "hot") FaultFx.draw(this, if (x == "hot") "" else x, Rect(Offset.Zero, size), k, v.key.hashCode()) }; if (z.bright < .95f) drawRect(Color.Black.copy(alpha = (.95f - z.bright) * .62f)); if (v.pic.spec.nits < 700) drawRect(Color(0xFF6B7276).copy(alpha = .10f)) }
            }
        }
        Canvas(Modifier.fillMaxSize()) { val u = r.width / v.pic.spec.w; with(PhoneArt) { cutout(v.pic.spec, sc, u) }; if (z.torch) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3C4).copy(alpha = .8f), Color.Transparent), Offset(r.left, r.top + 30 * u), 46 * u), 46 * u, Offset(r.left, r.top + 30 * u)) }
    }
}

private val ink = Color.White
/** Шрифт оболочки. */
@Composable fun Txo(s: String, sz: Int, c: Color = ink, m: Modifier = Modifier, w: Int = 500, font: Int = 0, lines: Int = Int.MAX_VALUE, align: TextAlign? = null) = Txt(s, Ty.body.copy(fontSize = sz.sp, lineHeight = (sz * 1.25f).sp, fontWeight = androidx.compose.ui.text.font.FontWeight(w), fontFamily = when (font) { 1 -> Ty.brand.fontFamily; 2 -> androidx.compose.ui.text.font.FontFamily.Serif; 3 -> androidx.compose.ui.text.font.FontFamily.Monospace; else -> Ty.body.fontFamily }), c, m, lines, align)

@Composable
private fun BoxScope.Shell(v: HandView, z: PhoneState, act: (String) -> Unit, k: Float) {
    val sc = rememberCoroutineScope(); val now = rememberNow(1000); val zone = Catalog.countries[v.country].zone; val t = java.time.Instant.ofEpochMilli(now).atZone(if (v.owner.isEmpty()) java.time.ZoneId.systemDefault() else zone); val time = "%d:%02d".format(t.hour, t.minute); val bat = (v.charge - z.drop).coerceAtLeast(1)
    if (z.updating >= 0) { UpdateRun(v, z, act); return }
    if (z.st == St.BOOT) { BootView(v, k); return }
    if ((if (z.wall >= 0) z.wall else v.style.wall % 8) in setOf(2, 3, 5)) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .20f))) // светлые обои: белый текст должен читаться
    val speed = listOf(120, 260, 420)[v.style.anim.coerceIn(0, 2)]
    if (z.st == St.LOCK) {
        LockView(v, z, time, t, bat)
    } else {
        HomeView0(v, z, time, t)
        AnimatedContent(z.app, transitionSpec = { (scaleIn(tween(speed), .7f) + fadeIn(tween(speed))) togetherWith (scaleOut(tween(speed), .7f) + fadeOut(tween(speed))) }, label = "app") { a -> if (a != null) Box(Modifier.fillMaxSize()) { AppHost(a, v, z, act) } else Spacer(Modifier.fillMaxSize()) }
    }
    val light = z.st != St.LOCK && z.app != null && z.app !in setOf("camera", "music", "clock", "weather") && !z.dark
    Row(Modifier.fillMaxWidth().height(38.dp).tap(null, scale = 1f, label = "Открыть шторку") { if (z.st == St.HOME || z.st == St.LOCK) z.shade = !z.shade }.pointerInput(Unit) { detectVerticalDragGestures { _, y -> if (y > 4) z.shade = true } }.padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) { val c = if (light) Color(0xFF14191B) else ink; Txo(time, 14, c, w = 600); Spacer(Modifier.weight(1f)); val net = !z.air && !v.has("nonet"); if (!v.has("nowifi") && z.wifi && !z.air) Icon("wifi", c = c, s = 15.dp, w = 2f); Spacer(Modifier.width(5.dp)); if (net) { if (Lim.NO5G !in v.limits && v.pic.spec.chipInfo.g5) Txo("5G", 11, c, w = 600); Icon("modem", c = c, s = 15.dp, w = 2.4f) } else Txo(if (z.air) "Самолёт" else "Нет сети", 11, c); Spacer(Modifier.width(6.dp)); BatteryPic(bat, c); Txo("$bat", 12, c, Modifier.padding(start = 4.dp), 600) }
    AnimatedVisibility(z.shade, enter = slideInVertically(tween(speed)) { -it }, exit = slideOutVertically(tween(speed)) { -it }) { ShadeView(v, z, time, t, bat, act) }
    z.crash?.let { a -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).tap(null, scale = 1f) { z.crash = null }, Alignment.Center) { Column(Modifier.padding(28.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFFF7F8F8)).padding(22.dp)) { Txo("«${Catalog.modules.first { it.id == a }.name}» не отвечает", 18, Color(0xFF14191B), w = 700); Txo("Приложение закрыто из-за ошибки.", 14, Color(0xFF5A666B), Modifier.padding(vertical = 8.dp)); Txo("Закрыть", 16, rgb(v.style.accent), Modifier.align(Alignment.End).tap { z.crash = null }.padding(10.dp), 700) } } }
    if (v.message.isNotEmpty() && z.seenMsg != v.message && z.st != St.OFF) Column(Modifier.align(Alignment.TopCenter).padding(14.dp, 46.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).tap { z.seenMsg = v.message }.padding(18.dp, 14.dp)) { Txo("Сообщение от ${v.brand}", 12, Color(0xFF5A666B), w = 600); Txo(v.message, 16, Color(0xFF14191B), w = 600) }
    if (v.has("hot")) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp).clip(CircleShape).background(Color(0xE6C2371D)).padding(16.dp, 9.dp), verticalAlignment = Alignment.CenterVertically) { Icon("thermal", c = ink, s = 17.dp); Txo("Телефон перегрелся: ${v.temp}°", 13, m = Modifier.padding(start = 7.dp), w = 600) }
    val quiet = silent.entries.firstOrNull { v.has(it.key) }; if (quiet != null && (z.st == St.LOCK || z.app == null) && !v.has("hot")) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = if (z.st == St.LOCK) 170.dp else 100.dp).clip(CircleShape).background(Color(0xD914191B)).padding(16.dp, 9.dp)) { Txo(quiet.value, 13, w = 600) }
    if (v.badUpd && z.st == St.HOME && z.app == null) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 150.dp).clip(CircleShape).background(Color(0xCC14191B)).padding(16.dp, 9.dp)) { Txo("После обновления телефон работает хуже", 12) }
    if (v.locked) Column(Modifier.fillMaxSize().background(Color(0xF20A0D0F)).tap(null, scale = 1f) {}, Arrangement.Center, Alignment.CenterHorizontally) { Icon("lock", c = ink, s = 58.dp); Txo("Телефон заблокирован", 22, w = 700, m = Modifier.padding(top = 16.dp)); Txo("Производитель ограничил доступ", 14, ink.copy(alpha = .7f)) }
}

/** Поломки, которых не видно на экране: телефон сам о них говорит. */
private val silent = mapOf("swell" to "Корпус вздулся. Не заряжай!", "nocharge" to "Зарядка не определяется", "slowchg" to "Заряжается очень медленно", "nobutton" to "Кнопка не нажимается", "nogps" to "Место не определяется", "hinge" to "Шарнир заедает", "badupd" to "После обновления всё тормозит", "nosound" to "Динамик молчит")

@Composable fun BatteryPic(n: Int, c: Color) = Canvas(Modifier.size(24.dp, 12.dp)) { drawRoundRect(c.copy(alpha = .5f), size = Size(size.width - 3.dp.toPx(), size.height), cornerRadius = CornerRadius(3.5.dp.toPx()), style = Stroke(1.2.dp.toPx())); drawRoundRect(if (n <= 15) Color(0xFFFF5B45) else c, Offset(2.2.dp.toPx(), 2.2.dp.toPx()), Size((size.width - 7.4.dp.toPx()) * n / 100, size.height - 4.4.dp.toPx()), CornerRadius(2.dp.toPx())); drawRoundRect(c.copy(alpha = .5f), Offset(size.width - 2.dp.toPx(), size.height * .32f), Size(1.8.dp.toPx(), size.height * .36f), CornerRadius(1.dp.toPx())) }

@Composable
private fun BoxScope.BootView(v: HandView, k: Float) = Column(Modifier.fillMaxSize().background(Color(0xFF050607)), Arrangement.Center, Alignment.CenterHorizontally) { Txo(v.brand, 34, rgb(v.pic.accent).let { mix(it, Color.White, .35f) }, w = 700, font = 1, align = TextAlign.Center); Spacer(Modifier.height(40.dp)); Canvas(Modifier.size(46.dp)) { for (i in 0..7) { val a = i / 8f * 6.283f; val o = ((k * 8).toInt() - i + 16) % 8; drawCircle(Color.White.copy(alpha = 1f - o * .115f), 3.dp.toPx(), center + Offset(cos(a) * 17.dp.toPx(), sin(a) * 17.dp.toPx())) } }; Txo(if (v.has("bootloop")) "Восстановление системы" else v.shell, 13, Color.White.copy(alpha = .6f), Modifier.padding(top = 34.dp)) }

private val dow = listOf("понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье")
fun dateText(t: java.time.ZonedDateTime) = "${Fmt.cap(dow[t.dayOfWeek.value - 1])}, ${t.dayOfMonth} ${Fmt.months[t.monthValue - 1]}"

/** Экран блокировки: четыре расположения часов. */
@Composable
private fun BoxScope.LockView(v: HandView, z: PhoneState, time: String, t: java.time.ZonedDateTime, bat: Int) {
    var y by remember { mutableFloatStateOf(0f) }; val f = v.style.font
    fun open() { if (v.has("nofinger")) say("Телефон не узнал палец. Помог пароль."); core.sound.play(Sfx.OPEN); z.st = St.HOME }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (y < -60.dp.toPx()) open(); y = 0f }) { _, dy -> y = (y + dy).coerceAtMost(0f) } }.tap(null, scale = 1f, label = "Разблокировать") { open() }.graphicsLayer { translationY = y * .5f; alpha = 1 + y / 900f }) {
        when (v.style.clock) {
            1 -> Column(Modifier.align(Alignment.TopStart).padding(28.dp, 78.dp)) { Txo(time, 68, w = 700, font = f, lines = 1); Txo(dateText(t), 16) }
            2 -> Column(Modifier.align(Alignment.Center).offset(y = (-60).dp), horizontalAlignment = Alignment.CenterHorizontally) { Txo(time.substringBefore(':').padStart(2, '0'), 132, w = 700, font = f, lines = 1); Txo(time.substringAfter(':'), 132, ink.copy(alpha = .78f), Modifier.offset(y = (-34).dp), 700, f, 1); Txo(dateText(t), 16, m = Modifier.offset(y = (-28).dp)) }
            3 -> Column(Modifier.align(Alignment.BottomStart).padding(28.dp, 130.dp)) { Txo(time, 58, w = 500, font = f, lines = 1); Txo(dateText(t), 16) }
            else -> Column(Modifier.align(Alignment.TopCenter).padding(top = 82.dp), horizontalAlignment = Alignment.CenterHorizontally) { Txo(dateText(t), 16); Txo(time, 82, w = 600, font = f, lines = 1) }
        }
        if (v.stale) Row(Modifier.align(Alignment.Center).offset(y = 60.dp).padding(18.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = .22f)).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { Icon("update", c = ink, s = 22.dp); Column(Modifier.padding(start = 12.dp)) { Txo("Доступна ${v.latest}", 15, w = 600); Txo("Открой Настройки, чтобы установить", 12, ink.copy(alpha = .8f)) } }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) { if (v.pic.spec.finger == "fopt" || v.pic.spec.finger == "fus") Icon("fingerprint", c = ink.copy(alpha = .9f), s = 42.dp); Txo("Проведи вверх", 13, ink.copy(alpha = .85f), Modifier.padding(top = 8.dp)) }
    }
}

private val dock = listOf("phone", "messages", "browser", "camera")
private val tiles = mapOf("camera" to 0xFF5D6B78, "gallery" to 0xFFE2668F, "phone" to 0xFF2FAE66, "messages" to 0xFF3D8BFF, "contacts" to 0xFFE98A2E, "browser" to 0xFF4B66E8, "clock" to 0xFF343B46, "calendar" to 0xFFE5533D, "weather" to 0xFF45A7E0, "notes" to 0xFFE0A81F, "files" to 0xFF6F7BE8, "music" to 0xFFD0417E, "keyboard" to 0xFF7C8794, "calculator" to 0xFF4A535C, "recorder" to 0xFFD64545, "health" to 0xFF2BB4A0, "wallet" to 0xFF2C4F7C, "store" to 0xFF22A06B, "assistant" to 0xFF8B5CF6, "settings" to 0xFF66727D, "launcher" to 0xFF5E8C6A, "security" to 0xFF1F9D74)
/** Форма значка: круг, сквиркл, мягкий квадрат, капля, без подложки. */
private fun iconShape(k: Int) = when (k) { 0 -> CircleShape; 1 -> RoundedCornerShape(34); 2 -> RoundedCornerShape(20); 3 -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 14, bottomStartPercent = 50); else -> RoundedCornerShape(26) }
@Composable
fun AppIcon(id: String, st: ShellStyle, s: Dp) { val c = Color(tiles[id] ?: 0xFF66727D); val mono = !st.filled; val bg = if (st.icon == 4) Color(0x8014191B) else if (mono) mix(rgb(st.accent), Color.White, .80f) else mix(c, rgb(st.accent), .10f); Box(Modifier.size(s).clip(iconShape(st.icon)).background(if (st.icon == 4 || mono) SolidColor(bg) else Brush.verticalGradient(listOf(mix(bg, Color.White, .16f), mix(bg, Color.Black, .06f)))), Alignment.Center) { Icon(if (id == "phone") "call" else id, c = if (mono && st.icon != 4) mix(rgb(st.accent), Color.Black, .35f) else Color.White, s = s * .56f, w = 1.8f) } }

/** Рабочий стол оболочки. */
@Composable
private fun BoxScope.HomeView0(v: HandView, z: PhoneState, time: String, t: java.time.ZonedDateTime) {
    val st = v.style; val ids = Catalog.modules.take(22).map { it.id }.filter { it !in dock }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectVerticalDragGestures { _, y -> if (y > 6) z.shade = true } }) {
        val cols = (maxWidth / 86.dp).toInt().coerceIn(4, 9); val per = if (cols > 5) ids.size else 12; val pages = rememberPagerState { (ids.size + per - 1) / per }
        Column(Modifier.fillMaxSize().padding(top = 46.dp, bottom = 10.dp)) {
            Column(Modifier.fillMaxWidth().tap(null, scale = .98f, label = "Часы") { z.app = "clock" }.padding(horizontal = 26.dp, vertical = 14.dp), horizontalAlignment = if (st.clock == 0 || st.clock == 2) Alignment.CenterHorizontally else Alignment.Start) { Txo(time, 46, w = 600, font = st.font, lines = 1); Txo(dateText(t), 14) }
            Spacer(Modifier.weight(.4f))
            HorizontalPager(pages, Modifier.fillMaxWidth()) { pg -> Column(Modifier.padding(horizontal = 12.dp)) { for (row in ids.drop(pg * per).take(per).chunked(cols)) Row(Modifier.fillMaxWidth()) { for (id in row) AppCell(id, st, Modifier.weight(1f)) { z.app = id }; repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center) { repeat(pages.pageCount) { Box(Modifier.padding(3.dp).size(if (it == pages.currentPage) 16.dp else 6.dp, 6.dp).background(ink.copy(alpha = if (it == pages.currentPage) 1f else .5f), CircleShape)) } }
            Spacer(Modifier.weight(.6f))
            Row(Modifier.padding(horizontal = if (st.panel == 2) 26.dp else 10.dp).fillMaxWidth().then(if (st.panel == 1) Modifier else Modifier.clip(RoundedCornerShape(if (st.panel == 2) 50 else 26)).background(ink.copy(alpha = .20f))).padding(vertical = 9.dp, horizontal = 6.dp)) { for (id in dock) Box(Modifier.weight(1f).tap(Sfx.TICK, label = Catalog.modules.first { it.id == id }.name) { z.app = id }, Alignment.Center) { AppIcon(id, st, 54.dp) } }
            Box(Modifier.padding(top = 9.dp).align(Alignment.CenterHorizontally).size(120.dp, 4.dp).background(ink.copy(alpha = .85f), CircleShape))
        }
    }
}
@Composable
private fun AppCell(id: String, st: ShellStyle, m: Modifier, onClick: () -> Unit) = Column(m.tap(Sfx.TICK, label = Catalog.modules.first { it.id == id }.name, onClick = onClick).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { AppIcon(id, st, 54.dp); Txo(Catalog.modules.first { it.id == id }.name.let { if (it == "Магазин приложений") "Магазин" else it }, 11, m = Modifier.padding(top = 5.dp), lines = 1, font = if (st.font == 1) 0 else st.font) }

/** Шторка: переключатели, яркость, уведомления. */
@Composable
private fun ShadeView(v: HandView, z: PhoneState, time: String, t: java.time.ZonedDateTime, bat: Int, act: (String) -> Unit) {
    val acc = rgb(v.style.accent); val big = v.style.panel == 1
    Column(Modifier.fillMaxSize().background(Color(0xF0101518)).tap(null, scale = 1f, label = "Закрыть шторку") { z.shade = false }.padding(20.dp, 46.dp, 20.dp, 20.dp)) {
        Txo(time, 34, w = 600, font = v.style.font); Txo(dateText(t), 14, ink.copy(alpha = .7f), Modifier.padding(bottom = 16.dp))
        val l = listOf(Triple("wifi", "Wi-Fi", z.wifi) to { z.wifi = !z.wifi }, Triple("bluetooth", "Bluetooth", z.bt) to { z.bt = !z.bt }, Triple("plane", "Самолёт", z.air) to { z.air = !z.air }, Triple("bulb", "Фонарик", z.torch) to { z.torch = !z.torch }, Triple("night", "Тёмный", z.dark) to { z.dark = !z.dark }, Triple("powersave", "Экономия", z.save) to { z.save = !z.save })
        for (row in l.chunked(if (big) 3 else 2)) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) { for ((x, f) in row) { val (i, n, on) = x; val no = i == "wifi" && v.has("nowifi") || i == "bluetooth" && v.has("nobt"); Row(Modifier.weight(1f).tap(Sfx.TICK, label = n) { if (no) say("$n не включается: поломка") else f() }.clip(RoundedCornerShape(if (v.style.icon == 0) 50 else 30)).background(if (on && !no) acc else ink.copy(alpha = .13f)).padding(14.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) { Icon(i, c = ink, s = 21.dp); if (!big) Txo(n, 14, m = Modifier.padding(start = 10.dp), w = 600, lines = 1) } } }
        SliderBar(z.bright, label = "Яркость", c = acc) { z.bright = it.coerceAtLeast(.1f) }
        Txo("Уведомления", 14, ink.copy(alpha = .7f), Modifier.padding(top = 14.dp, bottom = 8.dp))
        val n = ArrayList<Pair<String, String>>(); if (v.message.isNotEmpty()) n += "Сообщение от ${v.brand}" to v.message; if (v.stale) n += "Доступно обновление" to v.latest; if (bat < 20) n += "Мало заряда" to "Осталось $bat%"; if (v.has("full")) n += "Память заполнена" to "Удали ненужные файлы"; if (!v.has("nonotif")) n += "Погода" to "Сегодня ${weather(v, t.toLocalDate())}°"
        if (n.isEmpty()) Txo("Пусто", 14, ink.copy(alpha = .5f)); for ((a, b) in n) Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(ink.copy(alpha = .13f)).tap(Sfx.TICK) { z.shade = false; z.st = St.HOME; z.app = if (a.startsWith("Пог")) "weather" else if (a.startsWith("Пам")) "files" else "settings" }.padding(16.dp, 12.dp)) { Txo(a, 14, w = 600); Txo(b, 13, ink.copy(alpha = .75f)) }
    }
}

/** Установка обновления на телефоне. */
@Composable
private fun BoxScope.UpdateRun(v: HandView, z: PhoneState, act: (String) -> Unit) {
    LaunchedEffect(Unit) { val t = if (core.prefs.calm) 1200 else 6500; Animatable(0f).animateTo(1f, tween(t, easing = LinearEasing)) { z.updating = value }; act("update"); core.sound.play(Sfx.GOOD); z.updating = -1f; z.app = null; z.st = St.BOOT }
    Column(Modifier.fillMaxSize().background(Color(0xFF07090B)).padding(40.dp), Arrangement.Center, Alignment.CenterHorizontally) { val a = rgb(v.style.accent); val k = z.updating.coerceIn(0f, 1f); Box(Modifier.size(150.dp), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawArc(Color.White.copy(alpha = .14f), 0f, 360f, false, style = Stroke(9.dp.toPx())); drawArc(mix(a, Color.White, .2f), -90f, 360 * k, false, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round)) }; Txo("${(k * 100).toInt()}%", 32, w = 700) }; Txo("Ставим ${v.latest}", 20, w = 700, m = Modifier.padding(top = 30.dp), align = TextAlign.Center); Txo("Не выключай телефон", 14, ink.copy(alpha = .6f), Modifier.padding(top = 6.dp)) }
}

/** Погода из климата страны и времени года: выдуманная, но одинаковая в один и тот же день. */
fun weather(v: HandView, d: java.time.LocalDate, h: Int = 14): Int { val c = Catalog.countries[v.country]; val north = if (c.lat >= 0) 1 else -1; val amp = min(16.0, abs(c.lat) * .27); return (c.temp + 3 - amp * north * cos(2 * PI * (d.dayOfYear - 18) / 365) + (Rnd.u(d.toEpochDay(), v.country.toLong()) - .5) * 8 - 4 * cos((h - 3) / 24.0 * 2 * PI) + 1).roundToInt() }

/** Редактор облика: слева телефон, рядом выбор. Изменения придут обновлением. */
@Composable
fun ShellEditor() {
    val nav = nav; val p = pal; val sc = rememberCoroutineScope()
    val base = live(Unit, 600) { e -> val b = e.me!!; val m = e.w.models.filter { it.brand == b.id && !it.spec.form.fold }.maxByOrNull { it.release } ?: e.w.models.filter { !it.spec.form.fold }.maxByOrNull { it.release }!!; handView(e, "demo.${m.id}")!!.let { h -> HandView(h.key, h.name, b.name, true, h.model, picOf(b, m), b.look, Software.latest(e.w, b.id).shell, b.family, "", "", h.country, emptyList(), 87, 100, 27, false, false, false, "", h.photo, h.smooth, h.hours, h.vers, emptyList(), emptySet(), "", "", h.used, 1.0, h.news, true, false) } }
    var st by remember { mutableStateOf<ShellStyle?>(null) }; LaunchedEffect(base != null) { if (st == null) st = base?.style }; val z = remember { PhoneState(St.HOME) }; val s = st
    if (base == null || s == null) { Page("Облик системы") { item { Wait() } }; return }
    val h = base.let { HandView(it.key, it.name, it.brand, true, it.model, it.pic, s, it.shell, it.family, "", "", it.country, emptyList(), 87, 100, 27, false, false, false, "", it.photo, it.smooth, it.hours, it.vers, emptyList(), emptySet(), "", "", it.used, 1.0, it.news, true, false) }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) { IcoBtn("back", "Назад") { nav.back() }; Txt("Облик системы", Ty.title, m = Modifier.weight(1f)); IcoBtn(if (z.st == St.LOCK) "launcher" else "lock", if (z.st == St.LOCK) "Рабочий стол" else "Экран блокировки") { z.app = null; z.st = if (z.st == St.LOCK) St.HOME else St.LOCK } }
        BoxWithConstraints(Modifier.weight(1.1f).fillMaxWidth().background(Brush.verticalGradient(listOf(p.bg, p.stage, p.bg)))) { PhoneFrame(h, z, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()) {} }
        LazyColumn(Modifier.weight(1f)) {
            item { Head("Обои"); LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(8) { i -> Canvas(Modifier.size(58.dp, 92.dp).tap(Sfx.TICK, label = Wall.names[i]) { st = s.copy(wall = i) }.border(3.dp, if (s.wall % 8 == i) p.accent else Color.Transparent, RoundedCornerShape(18.dp)).padding(5.dp).clip(RoundedCornerShape(13.dp))) { Wall.draw(this, Rect(Offset.Zero, size), i, rgb(s.accent)) } } } }
            item { Head("Цвет"); LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) { val l = listOf(0x3D6BFFL, 0x5B5BD6L, 0x8E3FC4L, 0xD6336CL, 0xE5533DL, 0xE8590CL, 0xE0A81FL, 0x2B8A3EL, 0x0C8599L, 0x343A40L).let { l -> if (base.style.accent in l) l else listOf(base.style.accent) + l }; items(l.size) { i -> Box(Modifier.size(52.dp).tap(Sfx.TICK, label = "Цвет") { st = s.copy(accent = l[i]) }.padding(4.dp).border(3.dp, if (s.accent == l[i]) p.ink else Color.Transparent, CircleShape).padding(6.dp).background(rgb(l[i]), CircleShape)) } } }
            item { Head("Значки"); LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) { items(5) { i -> Box(Modifier.size(72.dp).tap(Sfx.TICK, label = "Форма значков") { st = s.copy(icon = i) }.padding(4.dp).border(3.dp, if (s.icon == i) p.accent else Color.Transparent, RoundedCornerShape(20.dp)), Alignment.Center) { Box(Modifier.size(54.dp).background(if (i == 4) p.dim else Color.Transparent, RoundedCornerShape(26)), Alignment.Center) { AppIcon("weather", s.copy(icon = i), 48.dp) } } } }; Seg(listOf("Цветные", "В один цвет"), if (s.filled) 0 else 1, pad.padding(top = 6.dp)) { st = s.copy(filled = it == 0) } }
            item { Head("Шрифт"); Seg(listOf("Ровный", "Широкий", "Книжный", "Машинка"), s.font, pad) { st = s.copy(font = it) }; Head("Часы"); Seg(listOf("Сверху", "Слева", "Огромные", "Внизу"), s.clock, pad) { st = s.copy(clock = it); z.app = null; z.st = St.LOCK }; Head("Нижняя панель"); Seg(listOf("Подложка", "Без неё", "Пилюля"), s.panel, pad) { st = s.copy(panel = it); z.st = St.HOME }; Head("Анимации"); Seg(listOf("Быстрые", "Обычные", "Мягкие"), s.anim, pad) { st = s.copy(anim = it) }; Spacer(Modifier.height(16.dp)) }
        }
        Box(Modifier.padding(16.dp, 8.dp).navigationBarsPadding()) { MainButton("Выпустить обновлением", ico = "update", enabled = s != base.style) { sc.launch { val id = core.act { e -> Studio.start(e, e.w.player, UpdateDraft("app", "Новый облик системы", listOf(Catalog.moduleIdx.getValue("launcher")), emptyList(), Target(brand = e.w.player), 0, true, notes = listOf("Новый облик: обои, значки, часы"), look = s)).id }; nav.swap("rollout", id) } } }
    }
}
@Composable private fun Head(t: String) = Txt(t, Ty.head, m = pad.padding(top = 14.dp, bottom = 8.dp))
