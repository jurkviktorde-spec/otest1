package ru.smartsim.sim

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Общие помощники тестов. */
object T {
    fun samsung(seed: Long = 5, days: Int = 3): Engine { val e = Engine.create(seed); Game.takeBrand(e, 0); e.advance(e.w.t + days * DAY); return e }
    fun hash(w: World) = SaveCodec.encode(w).contentHashCode()
    fun draft(e: Engine, name: String, idea: Int, price: Double, run: Long = 400_000): Draft { val s = Studio.auto(e.w, idea, price); return Draft(name, s, price, attention = Studio.ideas[idea].combo, idea = idea, run = run, ads = 1, tested = 6) }
    /** Полный выпуск телефона: разработка, сцена, старт. */
    fun launch(e: Engine, d: Draft): Model {
        val j = Studio.start(e, e.w.player, d); e.advance(j.end + 1)
        val r = e.w.ready.last(); val f = Studio.features(e, r.draft).sortedByDescending { it.second }.take(4).map { it.first }
        val m = Studio.launch(e, r, f, 2); e.advance(e.w.t + 60 * SEC); return m
    }
    fun update(e: Engine, d: UpdateDraft): Rollout { val j = Studio.start(e, e.w.player, d); e.advance(j.end + 1); return e.w.rollouts.last() }

    fun check(e: Engine) {
        val w = e.w
        // Парк = продано − списано, версии ОС сходятся с парком
        val act = w.batches.sumOf { it.act.sum() }
        assertEquals("парк = старт + продано − списано", w.baseFleet + w.soldAll - w.goneAll, act)
        for (b in w.batches) for (c in b.act.indices) { assertTrue(b.act[c] >= 0); assertTrue(b.act[c] <= b.sold[c]) }
        for (m in w.models) {
            val a = e.activeByCountry(m.id); val i = LongArray(a.size)
            for (x in w.installs[m.id].orEmpty()) for (c in i.indices) { assertTrue("${m.name}: ${x.cnt[c]}", x.cnt[c] >= 0); i[c] += x.cnt[c] }
            assertArrayEquals("версии ${m.name}", a, i)
            assertTrue("склад ${m.name}", m.stock >= 0)
            // Сделано = продано в игре + склад (история до старта входит в made)
            assertEquals("тираж ${m.name}", m.made - m.soldBase(e), m.stock)
            assertTrue(m.sat in 1.0..100.0 && m.price > 0 && m.price.isFinite())
            for (f in 0 until NF) { val s = Faults.stock(m, f, w.t); assertTrue(s.isFinite() && s >= 0); assertTrue("${m.name} $f", s <= e.active(m.id) + 1.0) }
        }
        val sh = Stats.marketShare(e, 30).sumOf { it.second }
        assertEquals(1.0, sh, 1e-9)
        for (b in w.brands) { b.money.forEach { assertTrue(it.isFinite() && it >= -1.0) }; assertTrue(b.rep in 0.0..100.0 && b.trust in 0.0..100.0 && b.shares > 0) }
        // Деньги бренда складываются из моделей
        for (b in w.brands) { val r = w.models.filter { it.brand == b.id }.sumOf { it.revenue }; assertEquals("выручка ${b.name}", r, b.money[0], 1.0 + r * 1e-9) }
    }
    private fun Model.soldBase(e: Engine) = e.batchesOf(id).sumOf { it.sold.sum() }
}

class SimTests {
    @Test fun `стартовые данные сходятся`() {
        assertTrue(Catalog.countries.count { !it.aggregate } >= 40)
        assertTrue(Catalog.models.count { !it.old } >= 250)
        assertEquals(258.1, Catalog.brands.sumOf { it.q3 }, 0.05)
        assertEquals(327.3, Catalog.brands.sumOf { it.q3prev }, 1.5)
        assertEquals(7400.0, Catalog.brands.sumOf { it.active }, 40.0)
        assertEquals(22, Catalog.modules.count { it.app })
        assertEquals(NF, Catalog.faults.size)
        val e = Engine.create(1)
        assertEquals(7.4e9, e.w.baseFleet.toDouble(), 6e7)
        val apple = Catalog.brands.indexOfFirst { it.id == "apple" }
        assertEquals(0.25, e.brandActive(apple).toDouble() / e.w.baseFleet, 0.02)
        // Доли версий Android близки к опубликованным
        val s = Stats.osShare(e) { "${it.family}${it.major}" }.toMap()
        val andr = s.filterKeys { it.startsWith("android") }.values.sum()
        assertEquals(0.254, s.getValue("android16") / andr, 0.05)
        T.check(e)
    }

    @Test fun `тексты без пустых мест`() {
        assertTrue("отзывы ${Press.reviews.size}", Press.reviews.size >= 600)
        assertTrue("новости ${News0.size}", News0.size >= 300)
        for (f in Catalog.faults) assertTrue(f.id, Press.reviews.has("f_" + f.id))
        for (t in listOf("off", "good", "fun", "mid", "fixed", "app_good", "app_bad", "os_good", "os_bad", "os_slow")) assertTrue(t, Press.reviews.has(t))
        val ok = setOf("b", "m", "v", "c", "n", "k", "p", "r", "f", "x")
        for (l in Res.text("news.txt").lines()) if (!l.startsWith("#")) for (k in Regex("\\{(.*?)\\}").findAll(l)) assertTrue(l, k.groupValues[1] in ok)
        for (i in Events.list) for (o in i.opts) for (x in o.fx + i.init) assertTrue("${i.key} $x", x.substringBefore(':') in setOf("trust", "rep", "loyal", "sat", "shares", "cost", "rnd", "ads", "pull", "cpull", "unit", "ban", "def", "plan", "fresh", "limit", "support", "tech", "price", "stock", "mod"))
        assertTrue(Events.list.all { it.opts.size in 2..4 })
    }

    @Test fun `одинаковые зерно и время дают одинаковый мир`() {
        val a = T.samsung(9, 0); val b = T.samsung(9, 0)
        val t = a.w.t + 11 * DAY + 5 * HOUR + 1234
        a.advance(t)
        // второй мир открывали часто и в случайные моменты
        var x = b.w.t; var k = 0L
        while (x < t) { x = minOf(t, x + 40 * MIN + Rnd.int(400, 5, k++) * MIN); b.advance(x) }
        assertEquals(T.hash(a.w), T.hash(b.w))
        assertNotEquals(T.hash(a.w), T.hash(T.samsung(10, 11).w))
    }

    @Test fun `сохранение ничего не меняет`() {
        val a = T.samsung(4, 4)
        T.update(a, UpdateDraft("app", modules = listOf(0), target = Target(brand = 0)))
        Control.act(a, Act("off", Target(brand = 0, country = 5))); a.advance(a.w.t + HOUR)
        val bytes = SaveCodec.encode(a.w)
        val b = Engine(SaveCodec.decode(bytes))
        assertArrayEquals(bytes, SaveCodec.encode(b.w))
        a.advance(a.w.t + 9 * DAY); b.advance(b.w.t + 9 * DAY)
        assertEquals(T.hash(a.w), T.hash(b.w))
    }

    @Test fun `чужой и битый файл не ломают игру`() {
        for (x in listOf(ByteArray(0), ByteArray(50) { 7 }, SaveCodec.encode(Engine.create(1).w).let { it.copyOf(it.size / 2) }, SaveCodec.encode(Engine.create(1).w, SaveCodec.VERSION + 1)))
            try { SaveCodec.decode(x); throw AssertionError("должна быть ошибка") } catch (_: SaveCodec.BadSave) { }
    }

    @Test fun `суммы сходятся после месяца с действиями`() {
        val e = T.samsung(6, 5)
        val m = T.launch(e, T.draft(e, "Проба 1", 4, 549.0))
        Game.price(e, m, 499.0); Game.reprint(e, m, 900_000); Game.ads(e, m, 3)
        e.advance(e.w.t + 6 * HOUR); T.check(e)
        e.advance(e.w.t + 25 * DAY); T.check(e)
        Game.stop(e, m); e.advance(e.w.t + 2 * DAY); T.check(e)
    }

    @Test fun `первый квартал близок к отчётам`() {
        val e = Engine.create(2); val w = e.w
        val from = w.t; val t0 = System.nanoTime()
        e.advance(from + 92 * DAY)
        println("квартал посчитан за ${(System.nanoTime() - t0) / 1_000_000} мс")
        val q = w.brands.map { w.hist["u:${it.id}"]!!.let { h -> (0 until h.n).sumOf { i -> h.v[i].toDouble() } } }
        assertEquals(258.0, q.sum() / 1e6, 26.0)
        fun g(n: String) = w.brands.filter { it.group == n }.sumOf { q[it.id] } / q.sum()
        assertEquals("Samsung", 0.224, g("Samsung"), 0.04)
        assertEquals("Apple", 0.222, g("Apple"), 0.05)
        assertEquals("Xiaomi", 0.119, g("Xiaomi"), 0.03)
        assertEquals("OPPO", 0.097, g("OPPO"), 0.04)
        assertEquals("vivo", 0.074, g("vivo"), 0.03)
        val avg = w.plan.sumOf { r -> r.plan.sum() * w.models[r.model].price } / w.plan.sumOf { it.plan.sum() }
        assertTrue("средняя цена $avg", avg in 370.0..560.0)
        T.check(e)
    }

    @Test fun `доли версий ОС всегда сто процентов`() {
        val e = T.samsung(3, 2)
        fun check() { for (c in listOf(-1, 0, 3, 20)) assertEquals(1.0, Stats.osShare(e, c) { "${it.id}" }.sumOf { it.second }, 1e-9) }
        check()
        T.update(e, UpdateDraft("major", name = "One UI 10", modules = listOf(20, 28), target = Target(brand = 0), mode = 0, tested = true))
        for (k in 1..12) { e.advance(e.w.t + 40 * SEC); check() }
        val v = Software.latest(e.w, 0)
        assertEquals("One UI 10", v.shell)
        assertTrue(e.w.models.filter { it.brand == 0 }.sumOf { m -> e.w.installs[m.id].orEmpty().filter { it.ver == v.id }.sumOf { it.cnt.sum() } } > 10_000_000)
        T.check(e)
        val r = e.w.rollouts.last(); Software.rollback(e, r); T.check(e); check()
    }

    @Test fun `обновление одного приложения меняет только своё`() {
        val e = T.samsung(3, 2)
        val m = e.w.models.first { it.name == "Galaxy S26 Ultra" }
        val before = Faults.live(e, m); val other = e.w.models.filter { it.brand != 0 }.take(40).map { Faults.live(e, it).photo }
        val osBefore = Stats.osShare(e) { "${it.id}" }
        var seed = 0
        var r: Rollout
        do { r = T.update(e, UpdateDraft("app", modules = listOf(0), target = Target(brand = 0), mode = 0, tested = true)) } while (r.newBugs.isNotEmpty() && seed++ < 5)
        e.advance(e.w.t + 20 * MIN)
        val after = Faults.live(e, m)
        assertTrue("фото ${before.photo} → ${after.photo}", after.photo > before.photo + 0.1)
        assertEquals(before.hours, after.hours, 1e-9); assertEquals(before.heat, after.heat, 1e-9); assertEquals(before.smooth, after.smooth, 1e-9); assertEquals(before.security, after.security, 1e-9)
        assertEquals(other, e.w.models.filter { it.brand != 0 }.take(40).map { Faults.live(e, it).photo })
        assertEquals(osBefore.size, Stats.osShare(e) { "${it.id}" }.size)
    }

    @Test fun `кривая отказов похожа на жизнь`() {
        val e = Engine.create(1)
        val m = e.w.models.first { it.name == "Galaxy A56" }
        val f = Catalog.faultIdx.getValue("bat_wear"); val d = Catalog.faultIdx.getValue("deadpix")
        fun at(f: Int, child: Double, wear: Double) = Faults.perYear(e, m, f, Faults.AgeMix(child, wear, 0.0), 40.0)
        // брак первых недель → спокойные годы → износ
        assertTrue(at(d, 1.0, 0.0) > at(d, 0.05, 0.15) * 1.8)
        assertTrue(at(f, 0.0, 1.0) > at(f, 0.05, 0.1) * 2.5)
        val old = e.w.models.filter { it.old }.map { Stats.faultyShare(e, it) }.average(); val fresh = e.w.models.filter { !it.old && it.release > e.w.t - 400 * DAY && e.active(it.id) > 10_000 }.map { Stats.faultyShare(e, it) }.average()
        assertTrue("старые $old, новые $fresh", old > fresh * 1.5)
        for (f0 in Catalog.faults) assertTrue(Faults.causes(e, m, f0.i).isNotEmpty())
    }

    @Test fun `склейка мёртвых партий не теряет продажи и не сдвигает номера`() {
        val e = T.samsung(8, 2)
        val m = e.w.models.first { x -> x.brand == 0 && e.batchesOf(x.id).size >= 4 }
        val bs = e.batchesOf(m.id).toList()
        for (b in bs.take(3)) { b.act.fill(0); b.actSum = -1 }
        val c = bs.last().act.indices.maxByOrNull { bs.last().act[it] }!!
        val sold = bs.sumOf { it.sold[c] }; val total = Stats.soldTotal(e, m, null); val n = e.w.batches.size
        fun who() = (1L..200L).map { Devices.of(e, m.id, c, sold - it) }.map { it?.let { d -> "${d.owner}/${d.city}/${d.health}/${d.faults}" } }
        val before = who()
        e.compact()
        assertTrue(e.w.batches.size < n)
        assertEquals(total, Stats.soldTotal(e, m, null))
        assertEquals(before, who())
    }

    @Test fun `плохая партия видна по статистике и чинится`() {
        val e = T.samsung(8, 2)
        val m = e.w.models.first { it.name == "Galaxy S26" }
        val i = Events.list.first { it.key == "greenline2" }
        val b = e.w.brands[0]
        val before = e.w.defects.size
        var k = 0L
        while (e.w.defects.size == before && k++ < 30) { Events.start(e, i, b, e.w.t); e.advance(e.w.t + DAY) }
        val d = e.w.defects.last(); val x = e.w.models[d.model]
        // в плохой партии доля заметно выше
        val c = e.activeByCountry(x.id).let { a -> a.indices.maxByOrNull { a[it] }!! }
        var badIn = 0; var bad = 0; var okIn = 0; var ok = 0
        val sold = e.batchesOf(x.id).sumOf { it.sold[c] }
        e.advance(e.w.t + 20 * DAY)
        for (n in 0 until 60_000) { val q = Devices.of(e, x.id, c, sold * n / 60_000) ?: continue; if (!q.alive) continue; if (q.batch.defect == d.id) { badIn++; if (d.fault in q.faults) bad++ } else { okIn++; if (d.fault in q.faults) ok++ } }
        println("партия: $bad из $badIn, остальные $ok из $okIn")
        assertTrue(badIn > 500 && bad.toDouble() / badIn > 4 * (ok + 1.0) / (okIn + 1))
        assertEquals("defect", Faults.causes(e, x, d.fault).first().kind)
        // Считаем на один телефон: сама модель продаётся дальше, и телефонов становится больше
        fun per() = x.fRate[d.fault] / e.active(x.id)
        fun fromBatch() = Faults.causes(e, x, d.fault).filter { it.kind == "defect" }.sumOf { it.share } * per()
        val was = per(); val part = fromBatch()
        Doctor.run(e, Doctor.plans(e, x, d.fault).first()); e.advance(e.w.t + 50 * DAY)
        println("поломок на телефон: было $was стало ${per()}, из-за партии было $part стало ${fromBatch()}")
        assertTrue(per() < was * 0.75)
        assertTrue(fromBatch() < part * 0.4)
        assertNotNull(m)
    }

    @Test fun `ошибка обновления находится и исправляется`() {
        val e = T.samsung(12, 1)
        Game.settings(e, e.w.settings.copy(autoStop = false))
        var r: Rollout; var k = 0
        do { r = T.update(e, UpdateDraft("feature", modules = listOf(34), target = Target(brand = 0), mode = 0, tested = false)); e.advance(e.w.t + 6 * MIN) } while (r.newBugs.isEmpty() && k++ < 40)
        assertTrue(r.newBugs.isNotEmpty())
        val g = e.w.bugs[r.newBugs.first()]
        assertTrue("игрок узнал", e.w.notices.any { it.kind == "badupdate" })
        assertTrue("новость есть", e.w.news.any { it.kind == "badupdate" })
        val m = e.w.models.filter { it.brand == 0 && it.onSale }.maxByOrNull { e.active(it.id) }!!
        assertEquals("bug", Faults.causes(e, m, g.fault).first().kind)
        val was = m.fRate[g.fault]
        Doctor.run(e, Doctor.plans(e, m, g.fault).first()); e.advance(e.w.t + 10 * MIN)
        assertTrue("$was → ${m.fRate[g.fault]}", m.fRate[g.fault] < was * 0.7)
    }

    @Test fun `плохая раздача сама останавливается`() {
        val e = T.samsung(12, 1); var k = 0
        var r: Rollout
        do { r = T.update(e, UpdateDraft("feature", modules = listOf(26), target = Target(brand = 0), mode = 1, tested = false)); e.advance(e.w.t + 58 * MIN) } while (r.state != Software.PAUSED && k++ < 60)
        assertEquals(Software.PAUSED, r.state)
        val o = r.offered; val done = r.done
        e.advance(e.w.t + 3 * HOUR); assertEquals(done, r.done)
        Software.resume(e, r, 0); e.advance(e.w.t + 10 * SEC); assertTrue(r.offered >= o - 0.02)
    }

    @Test fun `отключение страны, отмена и последствия`() {
        val e = T.samsung(7, 2); val b = e.w.brands[0]; val c = Catalog.countryIdx.getValue("DE")
        val t = Target(brand = 0, country = c)
        val n = Control.forecast(e, Act("off", t)).phones
        val id = Control.act(e, Act("off", t))
        assertEquals(n.toDouble(), Stats.health(e, { it.brand == 0 }).off.toDouble(), n * 0.01)
        e.advance(e.w.t + 5000); assertTrue(Control.undo(e, id)); assertEquals(0L, Stats.health(e, { it.brand == 0 }).off)
        e.advance(e.w.t + HOUR); assertFalse(e.w.news.any { it.kind == "off_own" })
        val trust = b.trust
        Control.act(e, Act("off", t)); e.advance(e.w.t + 11 * SEC)
        assertFalse(Control.undo(e, e.w.offed.last().id))
        assertTrue(b.trust < trust - 5); assertTrue(e.w.news.any { it.kind == "off_own" })
        e.advance(e.w.t + 4 * HOUR); assertTrue(e.w.news.any { it.kind == "lawsuit" })
        Control.act(e, Act("on", Target())); e.advance(e.w.t + 11 * SEC)
        assertEquals(0L, Stats.health(e, { true }).off); assertTrue(e.w.offed.none { it.active && it.kind == "off" })
        T.check(e)
    }

    @Test fun `чужие телефоны ведут к скандалу`() {
        val e = T.samsung(7, 2); val trust = e.w.brands[0].trust
        Control.act(e, Act("off", Target(brand = 1))); e.advance(e.w.t + 11 * SEC)
        assertTrue(e.w.brands[0].trust < trust - 5); assertTrue(e.w.news.any { it.kind == "off_foreign" })
        e.advance(e.w.t + 3 * DAY); T.check(e)
    }

    @Test fun `отдельный телефон всегда одинаков и совпадает с группой`() {
        val e = T.samsung(7, 2)
        val m = e.w.models.first { it.name == "Galaxy A16" }; val c = Catalog.countryIdx.getValue("BR")
        val d = Devices.pick(e, m, c, 0.37)!!; val x = Devices.byKey(e, d.key)!!
        assertEquals(d.owner, x.owner); assertEquals(d.serial, x.serial); assertEquals(d.faults, x.faults); assertEquals(d.city, x.city)
        // Доля неисправных среди отдельных телефонов близка к групповой
        var n = 0; var bad = 0; val sold = e.batchesOf(m.id).sumOf { it.sold[c] }
        val f = Catalog.faultIdx.getValue("storage_full"); var byF = 0
        for (k in 0 until 8000) { val q = Devices.of(e, m.id, c, sold * k / 8000)!!; if (!q.alive) continue; n++; if (q.faults.isNotEmpty()) bad++; if (f in q.faults) byF++ }
        assertEquals(Stats.faultyShare(e, m), bad.toDouble() / n, 0.025)
        assertEquals(Faults.stock(m, f, e.w.t) / e.active(m.id), byF.toDouble() / n, 0.02)
        // Личное действие сохраняется
        Control.act(e, Act("off", Target(device = d.key))); assertTrue(Devices.byKey(e, d.key)!!.off)
        assertTrue(Engine(SaveCodec.decode(SaveCodec.encode(e.w))).let { Devices.byKey(it, d.key)!!.off })
        Control.act(e, Act("on", Target(device = d.key))); assertFalse(Devices.byKey(e, d.key)!!.off)
        assertTrue(Devices.history(e, d).size >= 3)
    }

    @Test fun `время не идёт назад и события не повторяются`() {
        val e = T.samsung(7, 2); val t = e.w.t; val h = T.hash(e.w); val n = e.w.news.size
        assertFalse(e.advance(t - 5 * HOUR)); assertEquals(h, T.hash(e.w)); assertEquals(t, e.w.t)
        e.advance(t + 60_000); e.advance(t + DAY); assertTrue(e.w.news.size >= n)
        assertEquals(e.w.news.size, e.w.news.map { it.id }.toSet().size)
        assertEquals(e.w.reviews.size, e.w.reviews.map { it.id }.toSet().size)
        for (i in 1 until e.w.news.size) assertTrue(e.w.news[i].t >= e.w.news[i - 1].t)
    }

    @Test fun `план уведомлений точно совпадает с будущим`() {
        val a = T.samsung(21, 3)
        val copy = Engine(SaveCodec.decode(SaveCodec.encode(a.w))); copy.advance(a.w.t + 48 * HOUR)
        a.advance(a.w.t + 48 * HOUR)
        assertEquals(copy.w.notices, a.w.notices)
    }

    @Test fun `месяц отсутствия считается быстро`() {
        val e = T.samsung(5, 1); e.advance(e.w.t + 5 * DAY)
        val t = System.nanoTime(); e.advance(e.w.t + 30 * DAY); val ms = (System.nanoTime() - t) / 1_000_000
        println("месяц: $ms мс"); assertTrue("$ms мс", ms < 3000)
    }

    @Test fun `разработка укладывается в обещанное время`() {
        val e = T.samsung(5, 1)
        for (i in Studio.ideas.indices) assertTrue(Studio.phoneTime(e, T.draft(e, "x", i, Studio.ideas[i].price)) in 60_000L..180_000L)
        for (k in 0L..50) {
            assertTrue(Software.duration("major", true, Rnd.h(k, 1)) in 60_000L..120_000L); assertTrue(Software.duration("feature", true, Rnd.h(k, 1)) in 20_000L..40_000L); assertTrue(Software.duration("app", true, Rnd.h(k, 1)) in 5_000L..20_000L)
        }
        assertEquals(300_000L, Software.span(0)); assertEquals(3_600_000L, Software.span(1)); assertEquals(DAY, Software.span(2))
    }

    @Test fun `сборка за меня всегда удачна`() {
        val e = T.samsung(5, 1)
        for (i in Studio.ideas.indices) for (p in listOf(99.0, 149.0, 299.0, 599.0, 999.0, 1599.0)) { val s = Studio.auto(e.w, i, p); assertTrue("${Studio.ideas[i].name} $p", Evaluator.issues(s).none { it.fatal }) }
    }

    @Test fun `пресса и отзывы приходят быстро и честно`() {
        val e = T.samsung(31, 2)
        val good = T.launch(e, T.draft(e, "Хорош 1", 4, 599.0))
        assertTrue("оценка ${good.press}", good.press > 0)
        assertEquals(7, good.pressBy.size)
        assertEquals(good.pressBy.map { it.score }.average(), good.press.toDouble(), 0.51)
        val s = Studio.auto(e.w, 1, 99.0)
        val bad = T.launch(e, Draft("Жадный 1", s, 899.0, attention = listOf(1, 1, 1, 1, 1), run = 100_000))
        println("хороший ${good.press}, жадный ${bad.press}")
        assertTrue(bad.press < 60 && good.press > bad.press + 15)
        e.advance(e.w.t + 6 * MIN); assertTrue(e.w.reviews.count { it.model == good.id } >= 3)
        for (r in e.w.reviews) { assertFalse(r.text, '{' in r.text); if (r.fault >= 0) assertTrue(e.w.models[r.model].fCum[r.fault] >= 0) }
    }

    @Test fun `свой бренд начинает с нуля и растёт`() {
        val e = Engine.create(14); e.advance(e.w.t + DAY)
        val b = Game.createBrand(e, "Нова", 0x5B5BD6, "DE")
        assertEquals(0L, e.brandActive(b.id))
        val m = T.launch(e, T.draft(e, "Нова 1", 4, 449.0)); e.advance(e.w.t + 30 * DAY)
        println("свой бренд: ${Fmt.short(e.brandActive(b.id))} за месяц, пресса ${m.press}, предзаказы ${Fmt.short(m.preorders)}")
        assertTrue(e.brandActive(b.id) in 10_000..12_000_000)
        T.check(e)
        // Передача марки ИИ и возврат не теряют прогресс
        Game.takeBrand(e, 1); e.advance(e.w.t + DAY); Game.takeBrand(e, b.id); assertTrue(e.w.models[m.id].byPlayer); T.check(e)
    }

    @Test fun `версии выходят семьёй и делят покупателей`() {
        fun sold(v: List<String>): Pair<Long, List<Model>> { val e = T.samsung(21); val d = T.draft(e, "Семья 1", 4, 549.0).copy(variants = v); val m = T.launch(e, d); e.advance(e.w.t + 20 * DAY); T.check(e); val l = e.w.models.filter { it.byPlayer }; assertEquals(m.release, l.last().release); return l.sumOf { Stats.soldTotal(e, it, Stats.now(e)) } to l }
        val (one, _) = sold(emptyList()); val (many, l) = sold(listOf("Lite", "Pro", "Память"))
        println("одна модель ${Fmt.short(one)}, семья ${Fmt.short(many)}: " + l.joinToString { "${it.name} ${it.price.toInt()}$ пресса ${it.press}" })
        assertEquals(4, l.size); assertTrue(many > one); assertTrue("семья не умножает продажи вчетверо", many < one * 2.6)
        assertTrue(l[1].price < l[0].price && l[2].price > l[0].price); assertEquals(l[0].spec.storage * 2, l[3].spec.storage)
    }

    @Test fun `старт продаж можно назначить на дату`() {
        val e = T.samsung(22); val d = T.draft(e, "Позже 1", 0, 399.0); val j = Studio.start(e, e.w.player, d); e.advance(j.end + 1)
        val n = e.w.models.size; val r = e.w.ready.last(); assertTrue(Studio.announce(e, r, Studio.features(e, r.draft).take(3).map { it.first }, 2, 7) == null)
        e.advance(e.w.t + 6 * DAY); assertTrue(e.w.models.drop(n).none { it.name == "Позже 1" })
        val back = Engine(SaveCodec.decode(SaveCodec.encode(e.w))); back.advance(back.w.t + 2 * DAY); val m = back.w.models.first { it.name == "Позже 1" }; assertTrue(m.preorders > 0 && m.onSale); assertTrue(back.w.ready.isEmpty()); T.check(back)
    }

    @Test fun `наказание за отключение приходит дважды, а не каждые три часа`() {
        fun share(e: Engine) = Stats.marketShare(e, 7).first { it.first == 0 }.second
        val small = T.samsung(7, 10); val was = share(small); val news = small.w.news.size; Control.act(small, Act("off", Target(model = 5, percent = 10))); small.advance(small.w.t + 25 * DAY)
        val big = T.samsung(7, 10); Control.act(big, Act("off", Target(brand = 0, percent = 100))); big.advance(big.w.t + 25 * DAY)
        println("доля была ${Fmt.pct(was)}, после 10% одной модели ${Fmt.pct(share(small))}, после отключения всей марки ${Fmt.pct(share(big))}")
        assertTrue(small.w.news.drop(news).count { "отключ" in it.title.lowercase() || "погас" in it.title.lowercase() } <= 3)
        assertTrue(share(small) > was * .6); assertTrue(share(small) < was); assertTrue(share(big) < was * .35); T.check(small); T.check(big)
    }

    @Test fun `контуры стран не перечёркивают карту`() {
        for ((c, l) in Catalog.shapes) for (r in l) for (i in 0 until r.size / 2) { assertTrue(c, r[i * 2] in -180.01f..180.01f); if (i > 0) assertTrue("$c: ${r[i * 2 - 2]} -> ${r[i * 2]}", abs(r[i * 2] - r[i * 2 - 2]) < 180) }
        assertTrue(Catalog.shapes.getValue("RU").any { r -> r.indices.all { it % 2 == 1 || r[it] < -165 } })
    }

    @Test fun `цель не просит обогнать самого себя`() {
        val e = Engine.create(3); for (k in listOf("samsung", "apple", "xiaomi")) { Game.takeBrand(e, e.w.brands.first { it.key == k }.id); assertTrue(e.w.goals.none { it.id.startsWith("beat") && (it.a == e.w.player || e.me!!.name in it.title) }) }
    }

    @Test fun `деньги ничего не запрещают`() {
        val e = Engine.create(14); val b = Game.createBrand(e, "Транжира", 1, "US")
        val m = T.launch(e, T.draft(e, "Дар", 6, 29.0, 5_000_000)); assertTrue(m.onSale)
        for (k in 0..20) { Game.line(e, b.id, 0); Game.ads(e, m, 3); Game.reprint(e, m, 5_000_000) }
        e.advance(e.w.t + 10 * DAY); assertTrue(e.profit(b) < 0); assertTrue(m.onSale); T.check(e)
    }

    @Test fun `числа на экранах совпадают`() {
        val e = T.samsung(5, 4); e.advance(e.w.t + 7 * HOUR + 123)
        val n = Stats.now(e); assertEquals(n.total, n.brandDay.sum()); assertEquals(n.total, n.day.sum())
        e.settle(); val s = Stats.now(e)
        assertTrue(abs(n.total - s.total) <= e.w.plan.size * 60L)
        val t = Target(brand = 0); val h = Stats.health(e, { it.brand == 0 })
        assertEquals(h.faulty.toDouble(), Stats.faultyByCountry(e, t).sum().toDouble(), 5.0 + h.faulty * 1e-6)
        val day = Stats.hourly(e, "b0", 24); assertEquals(24, day.size); assertTrue(day.all { it.second >= 0 })
    }

    @Test fun `события решаются и не повторяются подряд`() {
        val e = T.samsung(17, 1); e.advance(e.w.t + 200 * DAY)
        val k = e.w.usedEvents; println("события: $k")
        assertTrue(k.size > 8); for (i in 1 until k.size) assertNotEquals(k[i], k[i - 1])
        assertTrue(e.w.events.filter { it.decideBy < e.w.t }.all { it.chosen >= 0 && it.outcome.isNotEmpty() })
        for (ev in e.w.events) assertFalse(ev.title + ev.text, "{" in ev.title + ev.text)
        for (x in e.w.news) assertFalse(x.title, "{" in x.title + x.text || "  " in x.title)
        T.check(e)
    }

    /** На Android 10–13 база часовых поясов старая: новое имя Europe/Kyiv роняло игру при запуске. */
    @Test fun `часовые пояса известны и старым телефонам`() {
        val fresh = setOf("Europe/Kyiv", "America/Nuuk", "Asia/Qostanay", "America/Ciudad_Juarez", "Pacific/Kanton", "America/Coyhaique")
        for (c in Catalog.countries) assertTrue("${c.name}: ${c.zone}", c.zone.id !in fresh)
    }

    @Test fun `телефоны разной цены выглядят по-разному`() {
        for (seed in 1L..4L) {
            val e = T.samsung(seed)
            for (i in listOf(0, 1, 2, 3, 4, 5, 6)) {
                val l = listOf(129.0, 349.0, 699.0, 1199.0).map { Studio.auto(e.w, i, it) }
                assertEquals("$seed $i: ${l.map { it.cam }}", 4, l.map { it.cam }.toSet().size)
                assertEquals(4, l.map { it.colors.first() }.toSet().size)
                for (s in l) assertEquals("линз на спинке столько, сколько камер", s.lenses, s.cam.first { it.isDigit() }.digitToInt())
            }
        }
    }
    @Test fun `два телефона подряд по одной идее не близнецы, а внешность не меняет расчёт`() {
        val e = T.samsung(); val d = T.draft(e, "Раз", 0, 399.0); val s = Studio.auto(e.w, 0, 399.0)
        T.launch(e, d)
        val t = Studio.dress(e.w, s, 0, 399.0)
        assertTrue(s.colors.first() != t.colors.first()); assertEquals(Evaluator.eval(s).cost, Evaluator.eval(t).cost, 1e-9); assertEquals(Evaluator.eval(s).overall, Evaluator.eval(t).overall, 1e-9)
    }

    @Test fun `перемотка даёт тот же мир, что и обычный ход времени`() {
        val a = T.samsung(9); val b = Engine(SaveCodec.unraw(SaveCodec.raw(a.w))); val to = a.w.t + 30 * DAY
        a.advance(to)
        // Перемотка идёт короткими шагами и останавливается на важном, потом продолжается
        var stops = 0; while (b.w.t < to) { val n = Game.forward(b, minOf(to, b.w.t + 5 * HOUR + 7), to); if (n != null) { stops++; assertTrue(Game.important(b, n)); assertEquals("остановка ровно на событии", n.t, b.w.t) } }
        assertEquals(T.hash(a.w), T.hash(b.w)); T.check(b)
    }
    @Test fun `перемотка останавливается, когда телефон готов`() {
        val e = T.samsung(); val j = Studio.start(e, e.w.player, T.draft(e, "Стоп", 0, 399.0)); val n = Game.forward(e, e.w.t + 7 * DAY)
        assertEquals("ready", n!!.kind); assertEquals(j.end, e.w.t); assertEquals(1, e.w.ready.size)
        // Остановились на полпути месяца: в ленте есть свежие отзывы, по порядку и без повторов
        val from = e.w.t; val goal = from + 30 * DAY; while (e.w.t < from + 6 * DAY) Game.forward(e, e.w.t + 6 * HOUR, goal)
        assertTrue(e.w.reviews.none { it.t > e.w.t - 5 * HOUR }); e.fillReviews(from, goal)
        assertTrue(e.w.reviews.count { it.t > e.w.t - 5 * HOUR } > 20); assertEquals(e.w.reviews.map { it.t }.sorted(), e.w.reviews.map { it.t }); assertEquals(e.w.reviews.size, e.w.reviews.map { it.id }.toSet().size); T.check(e)
    }

    @Test fun `издания пишут своими словами и не повторяются`() {
        val rows = Res.text("press.txt").lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('|') }
        val need = listOf("screen", "speed", "camera", "battery", "body", "link").flatMap { listOf("$it+", "$it-") } + listOf("heat-", "raw-", "clean-", "polish+", "design+", "even+", "любит")
        for (o in Press.outlets) assertEquals(o, need.toSet(), rows.filter { it[0] == o }.map { it[1] }.toSet())
        val all = rows.filter { it[1] != "любит" }.flatMap { it.drop(2) }; assertEquals("одинаковых фраз нет", all.size, all.toSet().size)
        val e = T.samsung(11); val used = HashSet<String>()
        for ((i, p) in listOf(0 to 399.0, 1 to 129.0, 2 to 899.0, 6 to 1299.0)) {
            val m = T.launch(e, T.draft(e, "Пресса $i", i, p)); e.advance(e.w.t + HOUR)
            val q = m.pressBy.map { it.quote }; assertEquals(7, q.size); assertEquals("$q", 7, q.toSet().size); used += q
            assertTrue("$q", q.none { '{' in it || it.isBlank() }); println(m.pressBy.joinToString("\n") { "${it.score} ${it.outlet}: ${it.quote}" })
        }
        assertTrue("новый телефон, новые слова: ${used.size}", used.size >= 16)
    }

    @Test fun `шаг перемотки не дороже самой жизни мира`() {
        val e = T.samsung(9); val b = Engine(SaveCodec.unraw(SaveCodec.raw(e.w))); e.advance(e.w.t + 2 * DAY); b.advance(b.w.t + 2 * DAY); Game.seen(b)
        var t = System.nanoTime(); e.advance(e.w.t + 30 * DAY); val life = (System.nanoTime() - t) / 1e6
        var fw = 0.0; var sold = 0.0; val to = b.w.t + 30 * DAY
        while (b.w.t < to) { t = System.nanoTime(); Game.forward(b, minOf(to, b.w.t + 30 * DAY / 130), to); fw += (System.nanoTime() - t) / 1e6; t = System.nanoTime(); Game.soldSince(b); sold += (System.nanoTime() - t) / 1e6 }
        println("жизнь $life мс, перемотка $fw мс, счётчик $sold мс")
        assertTrue("счётчик $sold при жизни $life", sold < life + 200); assertTrue("перемотка $fw при жизни $life", fw < life * 2.5 + 300)
    }
}
