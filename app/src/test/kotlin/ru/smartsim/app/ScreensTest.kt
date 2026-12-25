package ru.smartsim.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import ru.smartsim.app.sys.Core
import ru.smartsim.app.ui.Go
import ru.smartsim.app.ui.Nav
import ru.smartsim.app.ui.Root
import ru.smartsim.app.ui.Look
import ru.smartsim.app.ui.pal
import ru.smartsim.app.art.rgb
import ru.smartsim.app.live.*
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.*
import ru.smartsim.sim.ShellStyle
import ru.smartsim.sim.Catalog
import ru.smartsim.sim.Device
import ru.smartsim.sim.Devices
import ru.smartsim.sim.SaveCodec
import java.io.File

/**
 * Открывает все экраны игры и следит, чтобы ни один не упал и не остался пустым.
 * Снимки включаются файлом app/build/shots.txt со строками dir=папка, only=home,make, dark=1, scroll=2, q=квалификаторы, font=1.5
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
abstract class ScreensBase {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    protected val cfg = File("build/shots.txt").let { f -> if (f.exists()) f.readLines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') } else emptyMap() }
    protected val dir = cfg["dir"]?.let { File(it).apply { mkdirs() } }
    protected val only = cfg["only"]?.split(',')?.toSet()
    protected val dark = cfg["dark"] == "1"
    protected val scroll = cfg["scroll"]?.toInt() ?: 0

    protected fun settle(n: Int = 12) { repeat(n) { Thread.sleep(60); rule.mainClock.advanceTimeBy(150); rule.waitForIdle() } }
    protected fun shot(name: String) {
        val d = dir ?: return; val v = rule.activity.window.decorView
        rule.runOnUiThread { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); File(d, "$name${if (dark) "-d" else ""}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }

    /** Готовит игру с богатым миром и возвращает все экраны. */
    protected fun world(): List<Go> {
        core = Core(ApplicationProvider.getApplicationContext()); core.prefs.calm = true; core.prefs.sfx = 0; core.prefs.music = 0; core.prefs.theme = if (dark) 2 else 1; core.prefs.asked = true
        val e = World0.rich(System.currentTimeMillis()); val w = e.w
        println(w.models.filter { it.byPlayer }.joinToString { "${it.name} ${it.id} ${e.active(it.id)} ${it.stock}" } + " обновлений ${w.rollouts.count { it.brand == 0 }} игрок ${w.player} времени ${w.t} создан ${w.created}")
        val mine = w.models.last { it.byPlayer }.id; val m1 = w.models.first { it.byPlayer }.id; val r = w.rollouts.last { it.brand == 0 }; val f = w.models[m1].let { m -> ru.smartsim.sim.Faults.live(e, m).let { 0 } }
        val de = Catalog.countryIdx.getValue("DE"); fun find(id: Int, ok: (Device) -> Boolean) = (0..6000).asSequence().mapNotNull { Devices.pick(e, w.models[id], de, it / 6001.0) }.let { q -> q.firstOrNull(ok) ?: q.first() }.key
        val dev = find(m1) { it.faults.isEmpty() && !it.off }; val off = find(mine) { it.off }; val broken = find(m1) { it.faults.isNotEmpty() }
        val ver = w.vers.last { it.brand == 0 }.id
        val l = listOf(Go("home"), Go("brands"), Go("newbrand"), Go("make"), Go("make", m1), Go("dev", w.jobs.last { it.kind == "phone" }.id), Go("present", w.ready.last().id), Go("scores", m1), Go("model", m1), Go("sales", mine), Go("updates"), Go("compose"), Go("major"), Go("shell"), Go("rollout", r.id), Go("module"), Go("module", 0), Go("os", ver), Go("oscmp"), Go("osscores", ver), Go("control"), Go("control", 0, m1), Go("offed"), Go("device", s = dev), Go("device", s = off), Go("hand", s = dev), Go("hand", s = broken), Go("hand", s = "demo.$m1"),
            Go("fault", m1, f), Go("stats", 0), Go("stats", 1), Go("stats", 2), Go("stats", 3), Go("stats", 4), Go("stats", 5), Go("stats2", 1), Go("card"), Go("reviews"), Go("wishes"), Go("news"), Go("article", w.news.last().id), Go("event", w.events.lastOrNull()?.id ?: 0), Go("brand"), Go("factories"), Go("goals"), Go("museum"), Go("money"), Go("notices"), Go("settings"), Go("restart"), Go("search"), Go("search", 1), Go("search", 2), Go("compare"), Go("compare", m1, mine))
        runBlocking { check(core.import(SaveCodec.encode(w)) == null) }
        return l
    }

    protected fun press(part: Int) {
        val l = world(); val nav = Nav(); rule.mainClock.autoAdvance = false; rule.setContent { Root(nav) }; settle(20); var n = 0
        for ((q, g) in l.withIndex()) { if (q % 4 != part || only != null && g.name !in only) continue
            var i = 0
            while (i < 40) {
                rule.runOnUiThread { core.message.value = null; core.banner.value = null; rule.activity.onBackPressedDispatcher.onBackPressed(); nav.home(); nav.reset(g.name, g.a, g.b, g.s) }; settle(3)
                val nodes = rule.onAllNodes(hasClickAction()); val c = nodes.fetchSemanticsNodes(); if (i >= c.size) break
                if (g.name == "card") rule.runOnUiThread { rule.activity.window.decorView.draw(android.graphics.Canvas(Bitmap.createBitmap(822, 1782, Bitmap.Config.ARGB_8888))) }
                val name = c[i].config.let { x -> x.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: x.getOrNull(SemanticsProperties.Text)?.joinToString() ?: "?" }
                println("нажимаю $g №$i «$name»"); nodes[i].performSemanticsAction(SemanticsActions.OnClick); settle(3); i++; n++
                // Открылся лист снизу: нажимаем последнюю кнопку и в нём
                val after = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().size
                if (after > 0 && i % 3 == 0) { rule.onAllNodes(hasClickAction())[after - 1].performSemanticsAction(SemanticsActions.OnClick); settle(2) }
            }
        }
        println("нажатий $n"); runBlocking { core.read { ru.smartsim.sim.SaveCodec.encode(it.w) } }
    }
    /** Прокрутка настоящим жестом. */
    protected fun drag() { val v = rule.activity.window.decorView; val t = android.os.SystemClock.uptimeMillis(); val x = v.width * .5f; var y = v.height * .82f; fun ev(a: Int, dt: Long) = android.view.MotionEvent.obtain(t, t + dt, a, x, y, 0).let { v.dispatchTouchEvent(it); it.recycle() }
        ev(android.view.MotionEvent.ACTION_DOWN, 0); for (i in 1..20) { y -= v.height * .035f; ev(android.view.MotionEvent.ACTION_MOVE, i * 16L) }; ev(android.view.MotionEvent.ACTION_MOVE, 600); ev(android.view.MotionEvent.ACTION_UP, 700) }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest : ScreensBase() {
    /** Стрелка «Назад» в испытаниях возвращает к конструктору, а не выбрасывает черновик. */
    @Test fun backKeepsDraft() {
        world(); val nav = Nav(); rule.mainClock.autoAdvance = false; rule.setContent { Root(nav) }; settle(20)
        rule.runOnUiThread { nav.go("make") }; settle()
        fun tap(t: String) { rule.onAllNodes(hasClickAction() and (hasText(t) or hasAnyDescendant(hasText(t)) or hasContentDescription(t))).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle() }
        tap("Собрать за меня"); tap("Испытать прототип"); if (rule.onAllNodesWithText("Пропустить").fetchSemanticsNodes().isNotEmpty()) tap("Пропустить")
        tap("Всё нравится, дальше"); rule.onNodeWithText("Последние штрихи").assertExists()
        tap("Назад"); rule.onNodeWithText("Испытания").assertExists(); tap("Назад"); rule.onNodeWithText("Испытать прототип").assertExists()
    }

    @Test fun allScreensOpen() {
        cfg["q"]?.let { RuntimeEnvironment.setQualifiers(it) }
        cfg["font"]?.let { RuntimeEnvironment.setFontScale(it.toFloat()) }
        val l = world()
        val nav = Nav(); rule.mainClock.autoAdvance = false; rule.setContent { Root(nav) }; settle(20)
        val seen = HashMap<String, Int>()
        for (g in l) { val n = seen.merge(g.name, 1, Int::plus)!!; if (only != null && g.name !in only && "${g.name}$n" !in only) continue
            println("экран $g"); rule.runOnUiThread { nav.reset(g.name, g.a, g.b, g.s) }; settle(); shot("${g.name}$n")
            for (k in 1..scroll) { rule.runOnUiThread { drag() }; settle(4); shot("${g.name}$n-s$k") }
        }
        runBlocking { core.flush() }
    }
    /** Конструктор: после выбора у прогнозов видна разница, отмена показывает её с обратным знаком. */
    @Test fun choiceShowsChange() {
        cfg["q"]?.let { RuntimeEnvironment.setQualifiers(it) }; cfg["font"]?.let { RuntimeEnvironment.setFontScale(it.toFloat()) }
        val g = world().last { it.name == "make" }; val nav = Nav(); rule.mainClock.autoAdvance = false; rule.setContent { Root(nav) }; settle(10); rule.runOnUiThread { nav.reset(g.name, g.a, g.b, g.s) }; settle()
        fun tap(t: String) { (rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(t) and hasClickAction()).takeIf { it.fetchSemanticsNodes().isNotEmpty() } ?: rule.onAllNodes(androidx.compose.ui.test.hasText(t) and hasClickAction()))[0].performSemanticsAction(SemanticsActions.OnClick); settle(4) }
        fun signs() = rule.onAllNodes(androidx.compose.ui.test.hasText("+$", substring = true) or androidx.compose.ui.test.hasText("−$", substring = true)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString() }
        check(signs().isEmpty()) { "до выбора разницы нет: ${signs()}" }
        tap("Чип"); tap("24 ГБ"); shot("choice1"); val up = signs(); check(up.size == 2 && up.any { it.startsWith("+") } && up.any { it.startsWith("−") }) { "$up" }
        android.os.SystemClock.sleep(1000); tap("Вернуть как было"); val down = signs(); check(down.toSet() == up.map { if (it.startsWith("+")) it.replace("+", "−") else it.replace("−", "+") }.toSet()) { "$up $down" }
        android.os.SystemClock.sleep(1000); tap("Батарея"); tap("150 Вт"); shot("choice2")
    }
    /** Перемотка от кнопки до сводки: выбор срока, бегущее время, итог. */
    @Test fun skipTime() {
        cfg["q"]?.let { RuntimeEnvironment.setQualifiers(it) }; cfg["font"]?.let { RuntimeEnvironment.setFontScale(it.toFloat()) }
        world(); val nav = Nav(); rule.mainClock.autoAdvance = false; rule.setContent { Root(nav) }; settle(20)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Перемотать время")).performSemanticsAction(SemanticsActions.OnClick); settle(8); shot("skip1")
        fun tap(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t, substring = true) and hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performSemanticsAction(SemanticsActions.OnClick)
        fun wait() { var n = 0; settle(2); while (core.skip.value != null && n++ < 300) settle(1); settle(12) }
        val before = core.now(); tap("Перемотать"); wait(); shot("skip2") // остановилась сама: телефон готов
        check(core.now() > before + 30_000) { "время не ушло вперёд" }; tap("Мотать дальше"); settle(7); shot("skip3"); check(core.skip.value != null); wait(); shot("skip4")
        check(core.now() > before + 60 * 60_000L) { "дальше не пошло" }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(8); shot("skip5")
    }
    @Test fun allPhoneAppsOpen() {
        cfg["font"]?.let { RuntimeEnvironment.setFontScale(it.toFloat()) }
        core = Core(ApplicationProvider.getApplicationContext()); core.prefs.calm = true; core.prefs.sfx = 0; core.prefs.music = 0; core.prefs.theme = 1
        val e = World0.rich(System.currentTimeMillis()); val m = e.w.models.first { it.byPlayer }; val key = "demo.${m.id}"
        val normal = handView(e, key)!!; fun sick(vararg f: String) = normal.let { HandView(it.key, it.name, it.brand, it.mine, it.model, it.pic, it.style, it.shell, it.family, "Вера К.", "Берлин", it.country, f.map { x -> Catalog.faults.indexOfFirst { q -> q.fx == x } }, 12, 71, 44, false, false, true, "One UI 10", it.photo, it.smooth, it.hours, it.vers, listOf(1), emptySet(), "Купить молоко", "", .95, .2, it.news, true, false) }
        class Case(val name: String, val v: HandView, val f: PhoneState.() -> Unit, val st: St = St.HOME)
        val l = Catalog.modules.take(22).map { x -> Case("app-${x.id}", normal, { app = x.id }) } + listOf(Case("home", normal, {}), Case("lock", normal, {}, St.LOCK), Case("shade", sick("freeze"), { shade = true }), Case("boot", normal, {}, St.BOOT), Case("off", normal, {}, St.OFF), Case("update", sick("full"), { updating = .4f }), Case("dark", normal, { dark = true; app = "settings" })) +
            Catalog.faults.map { it.fx }.distinct().filter { it.isNotEmpty() }.map { Case("fx-$it", sick(it), {}) } + (0..4).map { k -> Case("style-$k", normal.let { HandView(it.key, it.name, it.brand, it.mine, it.model, it.pic, ShellStyle(wall = k + 1, icon = k, accent = 0x8E3FC4, font = k % 4, clock = k % 4, panel = k % 3, filled = k % 2 == 0), it.shell, it.family, "", "", it.country, emptyList(), 80, 100, 25, false, false, false, "", it.photo, it.smooth, it.hours, it.vers, emptyList(), emptySet(), "", "", .3, 1.0, it.news, true, false) }, {}, if (k < 4) St.LOCK else St.HOME) }
        var cur by mutableStateOf(l[0]); rule.mainClock.autoAdvance = false
        rule.setContent { Look(rgb(0x1B4FD8)) { key(cur.name) { val z = remember { PhoneState(cur.st).apply(cur.f) }; Box(Modifier.fillMaxSize().background(pal.bg)) { BoxWithConstraints { PhoneFrame(cur.v, z, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()) {} } } } } }
        for (c in l) { if (only != null && "apps" !in only && c.name !in only) continue; println("экран ${c.name}"); cur = c; settle(4); shot(c.name) }
    }


}

/** Нажимает каждую кнопку на каждом четвёртом экране; четыре класса идут параллельно. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class Buttons0Test : ScreensBase() { @Test fun everyButton() = press(0) }

/** Нажимает каждую кнопку на каждом четвёртом экране; четыре класса идут параллельно. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class Buttons1Test : ScreensBase() { @Test fun everyButton() = press(1) }

/** Нажимает каждую кнопку на каждом четвёртом экране; четыре класса идут параллельно. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class Buttons2Test : ScreensBase() { @Test fun everyButton() = press(2) }

/** Нажимает каждую кнопку на каждом четвёртом экране; четыре класса идут параллельно. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class Buttons3Test : ScreensBase() { @Test fun everyButton() = press(3) }

