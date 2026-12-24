package ru.smartsim.sim

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.max
import kotlin.math.min

/** Конкуренты: линейки, цены, новые версии ОС, брак и его исправление. */
object Rivals {
    private fun ms(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 9 * HOUR

    fun scheduleAll(e: Engine) {
        val start = Season.date(e.w.t)
        for (l in Catalog.lines) {
            var d = LocalDate.of(start.year, l.month, l.day)
            val baseM = e.w.models.firstOrNull { it.name == l.base && Catalog.brands[it.brand].id == l.brand }
            while (ms(d) <= e.w.t || (baseM != null && ms(d) < baseM.release + (l.period * 0.6 * 30 * DAY).toLong())) d = d.plusMonths(min(12, l.period).toLong())
            e.w.lineNext[l.i] = l.next
            val jitter = Rnd.int(13, e.w.seed, 7000 + l.i.toLong()) - 6
            e.schedule(ms(d.plusDays(jitter.toLong())), "line", l.i)
        }
        for (b in e.w.brands) if (!b.exited) nextOs(e, b)
        for (m in e.w.models) if (!m.old && m.release > e.w.t) e.schedule(m.release + 7 * HOUR + m.id % 9 * HOUR, "news", m.id, 1, "arrive")
    }

    private fun nextOs(e: Engine, b: Brand) {
        val now = Season.date(e.w.t)
        val (mo, day) = when (b.family) { "ios" -> 9 to 15; "harmony" -> 10 to 1; else -> when (b.key) { "google" -> 6 to 16; "samsung" -> 7 to 22; else -> 8 + Rnd.int(5, 71, b.id.toLong()) to 5 + Rnd.int(20, 72, b.id.toLong()) } }
        var d = LocalDate.of(now.year, minOf(12, mo), day)
        if (!d.isAfter(now.plusDays(20))) d = d.plusYears(1)
        e.schedule(ms(d), "newos", b.id, 0)
    }

    fun majorOs(e: Engine, brand: Int, x: Int) {
        val w = e.w
        val b = w.brands[brand]
        if (!(b.id == w.player && !b.helper(Help.SOFT)) && !b.exited) {
            val p = Software.latest(w, brand)
            val r = { k: Long -> (Rnd.u(w.seed, 7300 + brand.toLong(), w.t / DAY, k) - 0.42) * 9 }
            val major = p.major + 1
            fun q(o: Double, k: Long) = (o + (76 + (b.rep - 66) * 0.2 - o) * 0.35 + r(k)).coerceIn(35.0, 96.0)
            val v = OsVer(w.vers.size, brand, b.family, major, 0, Software.name(b, major, 0), w.t, p.weight + 2.4, q(p.design, 1), q(p.speed, 2), q(p.battery, 3), q(p.stability, 4) - 1, q(p.features, 5), press = 0)
            v.press = (v.quality + 3 + r(9) * 0.5).toInt().coerceIn(35, 96)
            w.vers += v; b.lastMajor = major
            News0.osRelease(e, b, v)
        }
        nextOs(e, b)
    }

    fun lineBase(w: World, l: LineInfo): Model? = w.models.lastOrNull { it.line2 == l.i } ?: w.models.lastOrNull { it.name == l.base }

    fun launchLine(e: Engine, i: Int) {
        val w = e.w
        val l = Catalog.lines[i]
        val b = w.brands.first { it.key == l.brand }
        val next = Season.date(w.t).plusMonths(l.period.toLong())
        e.schedule(ms(next.withDayOfMonth(min(l.day, 28)).plusDays((Rnd.int(11, w.seed, 7100 + i.toLong(), w.t / DAY) - 5).toLong())), "line", i)
        val n = w.lineNext[i] ?: l.next
        w.lineNext[i] = n + max(l.step, if (l.step == 0) 0 else 1)
        if (b.exited || b.id == w.player && !b.helper(Help.DESIGN)) return
        val base = lineBase(w, l) ?: return
        val year = Season.date(w.t).year
        var name = l.pattern.replace("{n}", "$n").replace("{r}", Fmt.roman(n))
        if (l.step == 0) name = l.pattern.replace("{n}8", "$n${year - 2019}")
        if (l.pattern == "iPhone {n}" && n == 18) name = "iPhone 18"
        if (l.brand == "oneplus" && n == 14) name = "OnePlus 15"
        while (w.models.any { it.name == name }) name = "$name (${year})"
        val m = successor(e, base, l, name)
        w.models += m
        e.touch(m)
        open(e, m, preorder = 1.0)
        // Предшественник дешевеет и уходит
        e.market {
            base.price = Evaluator.nice(base.price * 0.88); base.priceLog += PricePoint(w.t, base.price)
            base.endSale = min(base.endSale, w.t + (if (b.key == "apple") 360 else 150) * DAY)
        }
        News0.launch(e, m, base)
    }

    fun successor(e: Engine, base: Model, l: LineInfo, name: String): Model {
        val w = e.w
        val b = w.brands[base.brand]
        val s0 = base.spec
        val r = { k: Long -> Rnd.u(w.seed, 7200 + l.i.toLong(), w.t / DAY, k) }
        val years = ((w.t - base.release) / (365.0 * DAY)).coerceIn(0.4, 3.0)
        val old = s0.chipInfo
        val pick = Catalog.chips.filter { it.date <= w.t && it.maker == old.maker && it.price <= old.price * 1.12 + 3 && it.price >= old.price * 0.6 }.maxByOrNull { it.antutu } ?: old
        val chip = if (pick.antutu > old.antutu * 1.02) pick else old
        val f = l.focus
        var s = s0.copy(
            chip = chip.id, weight = 0,
            mah = ((s0.mah * (1 + (if ("bat" in f) 0.07 else 0.025) * years * (0.5 + r(1)))).toInt() / 50) * 50,
            nits = min(12000, (s0.nits * (1 + 0.08 * years * (if ("disp" in f) 2 else 1))).toInt()),
            watt = min(150, s0.watt + if (r(2) < 0.25) 10 else 0),
            colors = palette(w.seed, l.i.toLong() * 31 + w.t / DAY, 3 + (r(3) * 2).toInt()),
        )
        if ("cam" in f && r(4) < 0.55 * years) s = s.copy(mainInv = max(0.98f, s.mainInv * 0.93f), uwMp = min(50, max(8, s.uwMp + 4)))
        if (r(5) < 0.22 * years && s.ram < 24) s = s.copy(ram = s.ram + if (s.ram >= 8) 4 else 2)
        if (r(6) < 0.18 * years && w.nand < 2.6) s = s.copy(storage = min(1024, s.storage * 2))
        if (s.battery == "lion" && r(7) < 0.4 || s.battery == "lionp" && r(7) < 0.25) s = s.copy(battery = "sic")
        if (s.battery == "sic" && r(8) < 0.4) s = s.copy(battery = "sic2")
        if (s.res == "H" && r(9) < 0.2) s = s.copy(res = "F")
        val years2 = Season.date(w.t).year
        s = s.copy(sensor = Seeds.sensorFor(s.mainInv.toDouble(), s.mainMp, b.key))
        s = s.copy(nits = min(s.nits, (s.comp(s.display).a * 1.04).toInt()))
        s = Evaluator.autofix(s)
        val cost0 = Evaluator.eval(s0, 1 + (w.dram - 1) * Engine.BOM_MEM, 1 + (w.nand - 1) * Engine.BOM_MEM).cost
        val cost1 = Evaluator.eval(s, 1 + (w.dram - 1) * Engine.BOM_MEM, 1 + (w.nand - 1) * Engine.BOM_MEM).cost
        val price = Evaluator.nice((base.price0 * (0.55 + 0.45 * cost1 / cost0) * (0.985 + 0.05 * r(10))).coerceIn(base.price0 * 0.9, base.price0 * 1.14))
        val m = Model(w.models.size, b.id, base.line, name, s, w.t, price, price, base.weight, "sim", real = false, bias = base.bias, line2 = l.i, num = years2)
        m.fT = w.t
        m.endSale = w.t + ((if (b.key == "apple") Bal.d("saleLifeMonthsApple") else Bal.d("saleLifeMonths")) * 30.4 * DAY).toLong()
        m.support = w.t + (b.support * (if (price < 250) 0.55 else if (price < 500) 0.8 else 1.0) * 365 * DAY).toLong() + 200 * DAY
        m.verAtSale = Software.latest(w, b.id).id
        m.qa = DoubleArray(5) { 0.9 + 0.2 * r(20 + it.toLong()) }
        m.priceLog += PricePoint(w.t, price)
        // смещение не должно накапливать разницу характеристик: иначе через годы всё решит железо
        val a = Evaluator.eval(s).overall - Evaluator.eval(s0).overall
        m.bias -= a * 0.045
        m.hype = 0.8 + 0.6 * r(30)
        return m
    }

    /** Старт продаж: общий для всех брендов. */
    fun open(e: Engine, m: Model, preorder: Double) {
        val w = e.w
        val b = w.brands[m.brand]
        e.settle()
        m.onSale = true
        if (b.id != w.player || e.autoMake(b)) e.make(m, 100_000 + (m.weight * 4e4).toLong())
        batchLuck(e, m)
        if (m.press == 0 && !m.byPlayer) m.press = Press.verdict(e, m)
        e.touch(m)
        e.replan()
    }

    /** Дефект партии: конкретный завод, поставщик и даты. */
    fun batchLuck(e: Engine, m: Model) {
        val w = e.w
        val b = w.brands[m.brand]
        val cr = when (w.settings.crises) { 0 -> 0.5; 2 -> 1.7; else -> 1.0 }
        val p = Bal.d("badBatchChance") * cr * (2.1 - m.qa[4]).coerceIn(0.15, 2.0)
        if (Rnd.u(w.seed, 7500, m.id.toLong()) > p) return
        val s = m.spec
        val opts = ArrayList<Triple<String, Double, Pair<String, String>>>()
        if (!s.lcd) opts += Triple("greenline", 38.0, "Плохая пайка шлейфа экрана" to s.comp(s.display).vendor)
        opts += Triple("deadpix", 30.0, "Пыль в чистом цехе экранов" to s.comp(s.display).vendor)
        opts += Triple("bat_swell", 14.0, "Неровный разделитель внутри батареи" to s.comp(s.battery).vendor)
        opts += Triple("modem_hw", 26.0, "Трещины в пайке модема" to s.comp(s.modem).vendor)
        opts += Triple("cam_hw", 34.0, "Клей стабилизатора камеры отходит" to s.comp(s.sensor).vendor)
        opts += Triple("storage_bad", 20.0, "Брак микросхем накопителя" to s.comp(s.store).vendor)
        if (s.form.fold) opts += Triple("hinge", 90.0, "Перекос шарнира" to s.comp(s.hinge).vendor)
        if (s.watt > 60) opts += Triple("fire", 0.35, "Замыкание в батарее при быстрой зарядке" to s.comp(s.battery).vendor)
        val o = opts[Rnd.int(opts.size, w.seed, 7600, m.id.toLong())]
        val fac = b.factories[Rnd.int(b.factories.size, w.seed, 7700, m.id.toLong())].name
        w.defects += Defect(w.defects.size, m.id, Catalog.faultIdx.getValue(o.first), o.second * (0.6 + Rnd.u(w.seed, 7800, m.id.toLong())), o.third.first, fac, o.third.second, w.t - DAY, w.t + (40 + Rnd.int(70, w.seed, 7900, m.id.toLong())) * DAY)
    }

    fun daily(e: Engine, day: Long) {
        val w = e.w
        val cut = Bal.d("aiPriceCutMonthly") * when (w.settings.rivals) { 0 -> 0.6; 2 -> 1.5; else -> 1.0 }
        for (m in w.models) {
            val b = w.brands[m.brand]
            if (!m.onSale && !m.old && m.real && m.release in (day - 2 * DAY)..day && m.release > Bal.date("worldStart") && !b.exited && m.sales.n == 0 && m.endSale > day) {
                if (b.id != w.player || true) { open(e, m, 1.0); News0.launch(e, m, null) }
            }
            if (!m.onSale) continue
            val auto = b.id != w.player || b.helper(Help.SELL)
            if (auto && (day / DAY + m.id) % 30 == 0L && day - m.release > 60 * DAY) {
                val slow = m.sales.let { it.n > 40 && it.v[it.n - 1] < it.v[it.n - 30] * 0.75 }
                val p = Evaluator.nice(m.price * (1 - cut * (if (slow) 3.2 else 1.0) * (if (b.key == "apple") 0.25 else 1.0)))
                val floor = e.costOf(m) * (if (m.price0 < 180) 1.04 else 1.18) / (1 - Bal.d("channelMargin"))
                if (p >= floor && p < m.price) { m.price = p; m.priceLog += PricePoint(day, p) }
                else if (m.price < floor * 0.98) { m.price = Evaluator.nice(min(floor * 1.02, m.price * 1.07)); m.priceLog += PricePoint(day, m.price) }
            }
            if (day > m.endSale && auto) { m.onSale = false; m.stock.let { s -> m.made -= s; m.stock = 0 }; if (w.models.none { it.brand == b.id && it.onSale }) { m.onSale = true; m.endSale = day + 200 * DAY; e.make(m, 10_000) } }
        }
        for (d in w.defects) {
            val m = w.models[d.model]; val b = w.brands[m.brand]
            val seen = day - d.from > (24 + d.id % 20) * DAY
            if (seen && !d.known && e.defectShare(d) > 0.0) { d.known = true; News0.defect(e, d) }
            if (d.plan == 0 && d.known && day - d.from > 45 * DAY && (b.id != w.player || b.helper(Help.MAKE))) Control.plan(e, d, if (Catalog.faults[d.fault].severity >= 9) 2 else 1)
            val top = if (d.plan == 2) 0.98 else 0.9; val speed = if (d.plan == 2) 0.04 else 0.02
            if (d.plan > 0 && d.fixed < top) { val s = min(speed, top - d.fixed); d.fixed += s; b.money[4] += e.active(m.id) * e.defectShare(d) * s * (if (d.plan == 2) e.costOf(m) else 14 + m.price0 * 0.12) }
        }
        // Бесплатные программы ремонта: очередь в сервисах постепенно рассасывается
        for (m in w.models) if (m.free.isNotEmpty()) {
            for ((f, until) in m.free) if (until > day) { val n = m.fStock[f] * 0.06; m.fStock[f] -= n; w.brands[m.brand].money[4] += n * (12 + m.price0 * 0.1); m.sat = min(97.0, m.sat + 0.02) }
            m.free.values.removeAll { it <= day }
        }
        // Свои и возрождённые марки без игрока тоже выпускают преемников
        for (b in w.brands) if (b.id != w.player || b.helper(Help.DESIGN)) {
            val mine = w.models.filter { it.brand == b.id && it.byPlayer }; val last = mine.maxByOrNull { it.release } ?: continue
            if (Catalog.lines.any { it.brand == b.key } && !b.exited && b.id != w.player) continue
            if (day - last.release > 300 * DAY && Rnd.u(w.seed, 7950 + b.id.toLong(), day / DAY) < 0.03) {
                val n = Regex("^(.*?)(\\d+)$").matchEntire(last.name)?.let { it.groupValues[1] + (it.groupValues[2].toLong() + 1) } ?: "${last.name} 2"
                val m = successor(e, last, LineInfo(900 + b.id, b.key, n, 1, 1, 1, 1, 12, last.name, emptyList()), n); w.models += m; open(e, m, 1.0); News0.launch(e, m, last); last.endSale = day + 150 * DAY
            }
        }
    }

    fun palette(seed: Long, k: Long, n: Int): List<Long> {
        val base = longArrayOf(0x24262A, 0xF3F2EE, 0x8FA6BE, 0xA9B89E, 0xD9BFC6, 0x6C6F8E, 0x3E4E5E, 0xC9A67A, 0x7A3340, 0xBFD3DD, 0x5C6B55, 0xE07A45, 0xB9A9D6, 0x2F4A7E, 0xD8CFC0)
        val out = arrayListOf(base[0])
        var i = 0L
        while (out.size < n) { val c = base[1 + Rnd.int(base.size - 1, seed, 7400 + k, i++)]; if (c !in out) out += c }
        return out
    }
}
