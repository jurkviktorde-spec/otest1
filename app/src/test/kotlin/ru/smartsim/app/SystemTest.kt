package ru.smartsim.app

import android.app.NotificationManager
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ru.smartsim.app.live.calc
import ru.smartsim.app.sys.*
import ru.smartsim.sim.*
import java.time.ZoneId
import java.time.ZonedDateTime

/** Уведомления, сброс, звук и калькулятор: всё, что живёт рядом с миром. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class SystemTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2027, 1, d, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun n(id: Int, t: Long, level: Int) = Notice(id, t, level, "T$id", "text", "news", id, "k")
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)
    private fun until(what: String, f: suspend () -> Boolean) = runBlocking { withTimeout(60_000) { while (!f()) delay(50) }; what }

    @Test fun quietHoursAndDailyLimit() {
        val l = listOf(n(1, at(5, 10), 1), n(2, at(5, 11), 2), n(3, at(5, 12), 1), n(4, at(5, 13), 0), n(5, at(5, 23, 30), 2), n(6, at(6, 3), 1))
        val r = Alarms.choose(l, at(5, 9), zone, 2, 22, 9, false, 0)
        assertEquals(listOf(1, 2, 5, 6).sorted(), r.map { it.id }.sorted())
        assertTrue(r.filter { it.id >= 5 }.all { it.t == at(6, 9) })
        assertEquals("показанное сегодня считается", listOf(2), Alarms.choose(l.take(3), at(5, 9), zone, 2, 22, 9, false, 1).map { it.id })
        assertTrue("мелочи по желанию", Alarms.choose(l, at(5, 9), zone, 9, 22, 9, true, 0).any { it.id == 4 })
        assertTrue("прошлое не приходит", Alarms.choose(l, at(7, 9), zone, 9, 22, 9, true, 0).isEmpty())
        assertEquals(r, Alarms.parse(r.joinToString("\n") { it.line() }))
    }

    @Test fun futureComesAsNotificationsAndStopWorks() {
        var now = System.currentTimeMillis()
        val c = Core(ctx) { now }; core = c; c.prefs.quietFrom = 0; c.prefs.quietTo = 0; c.prefs.perDay = 50; c.prefs.minor = true
        val e = World0.rich(now)
        runBlocking { assertNull(c.import(SaveCodec.encode(e.w))); Alarms.plan(c) }
        val plan = Alarms.parse(c.prefs.plan); assertTrue("план есть", plan.isNotEmpty())
        val am = shadowOf(ctx.getSystemService(AlarmManager::class.java)); assertTrue(am.scheduledAlarms.any { it.triggerAtMs == plan.first().t })
        // Мир честно доживает до события: вести совпадают
        val last = plan.first(); now = last.t + 1000
        val real = runBlocking { c.act { x -> x.w.notices.map { it.title to it.text } } }; assertTrue("$last", (last.title to last.text) in real)
        WorldReceiver().onReceive(ctx, Intent(Alarms.FIRE)); assertTrue(shadowOf(nm).size() > 0)
        assertTrue(Alarms.parse(c.prefs.plan).none { it.t <= now })
        // Перезагрузка: записанный план заводится сразу, новый поручается фоновой работе
        WorldReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(1, ctx.getSystemService(android.app.job.JobScheduler::class.java).allPendingJobs.size)
        Alarms.parse(c.prefs.plan).firstOrNull()?.let { f -> assertTrue(am.scheduledAlarms.any { it.triggerAtMs == f.t }) }
        // Кнопка «Остановить раздачу»
        val id = runBlocking { c.act { x -> val j = Studio.start(x, x.w.player, UpdateDraft("app", "Проверка", listOf(0), emptyList(), Target(brand = x.w.player), 1, true)); j.end } }; now = id + 60_000
        val ro = runBlocking { c.act { x -> x.w.rollouts.last().also { check(it.state == Software.RUN) }.id } }
        val i = Intent(Alarms.STOP).putExtra("arg", ro).putExtra("note", 777)
        runCatching { WorldReceiver().onReceive(ctx, i) } // вне системы goAsync пустой
        until("раздача стоит") { c.read { x -> x.w.rollouts.first { it.id == ro }.state == Software.PAUSED } }
        runBlocking { c.scope.coroutineContext.job.children.toList().forEach { it.join() } } // обработчик кнопки доделал своё
        assertTrue("ответ на кнопку показан", shadowOf(nm).getNotification(777) != null)
        // Сброс: план пуст, старые уведомления убраны, после перезапуска мир новый
        val seed = runBlocking { c.read { it.w.seed } }; Alarms.fire(ctx, c.prefs, now)
        c.prefs.sfx = 33; runBlocking { c.restart() }
        assertEquals("", c.prefs.plan); assertEquals(0, shadowOf(nm).size()); assertEquals(Phase.START, c.phase.value); assertEquals(33, c.prefs.sfx)
        val fresh = runBlocking { c.read { it.w.seed } }; assertNotEquals(seed, fresh)
        val again = Core(ctx) { now }; assertEquals(fresh, runBlocking { again.read { it.w.seed } }); assertEquals(0, runBlocking { again.read { x -> x.w.models.count { it.byPlayer } } })
        runBlocking { Alarms.plan(again) }; assertEquals("", again.prefs.plan)
    }

    /** Новый мир: выбор марки открыт сразу, прожитые дни досчитываются рядом, начало игры их дожидается. */
    @Test fun newWorldOpensAtOnce() {
        val now = System.currentTimeMillis(); val c = Core(ctx) { now }; core = c
        until("выбор марки") { c.phase.value == Phase.START }
        assertTrue("марки видны сразу", runBlocking { c.read { it.w.brands.size } } > 10)
        c.begin { Game.takeBrand(it, 1) }; until("игра") { c.phase.value == Phase.PLAY }
        assertNull(c.waking.value); runBlocking { c.read { assertEquals(now, it.w.t); assertEquals(1, it.w.player) }; c.flush() }
        // Месяц спустя мир догоняет время и открывается сразу в игре
        val later = Core(ctx) { now + 31L * DAY }; until("игра") { later.phase.value == Phase.PLAY }
        runBlocking { later.read { assertEquals(now + 31L * DAY, it.w.t); assertEquals(1, it.w.player) } }; assertNotNull(later.away.value)
    }

    /** Перемотка: мир уходит вперёд, дальше идёт с обычной скоростью, переживает перезапуск, уведомления приходят по часам телефона. */
    @Test fun skipForwardKeepsWorldAndNotices() {
        var now = System.currentTimeMillis()
        val c = Core(ctx) { now }; core = c; c.prefs.quietFrom = 0; c.prefs.quietTo = 0; c.prefs.perDay = 50; c.prefs.minor = true
        val e = T0.brand(now); runBlocking { assertNull(c.import(SaveCodec.encode(e.w))) }; assertEquals(now, c.now())
        fun skip(ms: Long): Core.Skipped { c.skipped.value = null; c.forward(ms); until("перемотано") { c.skipped.value != null && c.skip.value == null }; return c.skipped.value!! }
        var rest = 7 * DAY; var guard = 0; while (rest > 0 && guard++ < 40) rest = skip(rest).rest
        assertEquals(now + 7 * DAY, c.now()); assertEquals(7 * DAY, c.ahead); assertEquals(now, c.real())
        now += HOUR; assertEquals(now + 7 * DAY, runBlocking { c.act { it.w.t } })
        // Запуск заново, сутки спустя: сдвиг на месте, мир догнал своё время
        runBlocking { c.flush() }; now += DAY; val d = Core(ctx) { now }; core = d; until("игра") { d.phase.value == Phase.PLAY }
        assertEquals(7 * DAY, d.ahead); assertEquals(now + 7 * DAY, runBlocking { d.read { it.w.t } })
        // Уведомления заведены на часы телефона, а не на дату мира
        runBlocking { Alarms.plan(d) }; val plan = Alarms.parse(d.prefs.plan); assertTrue(plan.isNotEmpty()); assertTrue(plan.all { it.t in now..now + 49 * HOUR })
        val first = plan.first(); now = first.t + 1000; assertTrue(runBlocking { d.act { x -> x.w.notices.any { it.title == first.title && it.t - d.ahead == first.t } } })
        // Остановка на полпути: мир стоит там, где остановили, и живёт дальше
        d.forward(30 * DAY); until("бежит") { d.skip.value.let { it != null && it.t > it.from } }; runBlocking { d.halt() }
        assertNull(d.skip.value); assertTrue(d.ahead > 7 * DAY && d.ahead < 37 * DAY); assertEquals(d.now(), runBlocking { d.act { it.w.t } })
        // Часы телефона перевели назад: мир ждёт, ничего не повторяется
        val t = runBlocking { d.read { it.w.t } }; now -= 2 * HOUR; assertEquals(t, runBlocking { d.act { it.w.t } })
        // «Начать с нуля» возвращает настоящую дату
        runBlocking { d.restart() }; assertEquals(0L, d.ahead); assertEquals(now, d.now())
    }

    /** Карта открывается на весь мир: крайние большие города видны в окне любой формы, а подсвечена только страна с бедой. */
    @Test fun mapStartsWithWholeWorldAndShowsTrouble() {
        for ((w, h) in listOf(822f to 1200f, 1000f to 822f, 822f to 460f)) { val c = ru.smartsim.app.ui.Camera().apply { this.w = w; this.h = h }
            for ((la, lo) in listOf(34.0 to -118.2, 35.7 to 139.7, -33.9 to 151.2, -34.6 to -58.4, 60.2 to 24.9)) { val o = c.at(la, lo); assertTrue("$w×$h $la,$lo $o", o.x in 0f..w && o.y in 0f..h) } }
        val de = Catalog.countryIdx.getValue("DE"); val l = Catalog.countries.flatMap { c -> c.cities.map { ru.smartsim.app.ui.Glow(it.lat, it.lon, 1e6, .1f, if (c.i == de) .3f else 0f, c.i) } }
        assertEquals(setOf(de), ru.smartsim.app.ui.troubleOf(l).keys); assertTrue(ru.smartsim.app.ui.troubleOf(l.filter { it.country != de }).isEmpty())
    }

    @Test fun soundsAreCleanAndNotSilent() {
        for (s in Sfx.entries) { val d = Sound.sfx(s); val top = d.maxOf { kotlin.math.abs(it.toInt()) }; assertTrue("$s $top", top in 1500..31900); assertTrue("$s обрывается", kotlin.math.abs(d.last().toInt()) < 400) }
        val m = Sound.music(); assertEquals(48, m.size / Sound.RATE); val top = m.maxOf { kotlin.math.abs(it.toInt()) }; assertTrue("$top", top in 4000..29900)
        assertTrue("петля без щелчка", kotlin.math.abs(m.first() - m.last()) < 1500)
    }

    @Test fun calculator() {
        assertEquals("14", calc("2+3×4")); assertEquals("0,3", calc("0,1+0,2")); assertEquals("−5", calc("5−10")); assertEquals("0,5", calc("50%")); assertEquals("На ноль нельзя", calc("7÷0")); assertEquals("Ошибка", calc("5+")); assertEquals("2,5", calc("5÷2"))
    }
}

private object T0 { fun brand(now: Long): Engine { val e = Game.newWorld(7, now - 3 * DAY); Game.takeBrand(e, 0); e.advance(now); return e } }
