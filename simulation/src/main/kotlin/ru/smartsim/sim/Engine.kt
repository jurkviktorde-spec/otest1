package ru.smartsim.sim

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Ядро симуляции. Мир меняется только в моменты событий: сутки UTC, этапы раздачи, готовность разработки, решения игрока.
 * Между событиями всё описано формулами от времени, поэтому живые счётчики точны в любую секунду,
 * а результат не зависит от того, как часто игру открывали.
 */
class Engine(val w: World) {
    private class Ev0(val spec: PhoneSpec, val d: Long, val n: Long, val ev: Eval)
    private val evals = HashMap<Int, Ev0>()
    private var batchIdx: Array<ArrayList<Batch>> = emptyArray()
    private var batchN = -1
    private var baseC = DoubleArray(0)
    private val climates = HashMap<Int, Double>()
    private val mixes = HashMap<Int, OsMix>()
    val goneBy = LongArray(256)
    /** Меняется при каждом изменении мира: по нему интерфейс понимает, что пора сохраниться. */
    var rev = 0L

    // ---------- быстрый доступ ----------
    fun eval(m: Model): Eval {
        val b = w.brands[m.brand]
        val own = if (b.key == "samsung") 0.42 else 1.0
        val kd = Math.round(w.dram * 10); val kn = Math.round(w.nand * 10)
        evals[m.id]?.let { if (it.spec === m.spec && it.d == kd && it.n == kn) return it.ev }
        val disc = if (b.chips.isNotEmpty() && m.spec.chipInfo.maker.let { it == "Apple" || it == "Samsung" && b.key == "samsung" || it == "HiSilicon" || it == "Google" || it == "Xiaomi" }) 0.62 else 1.0
        val ev = Evaluator.eval(m.spec, 1 + (kd / 10.0 - 1) * own * BOM_MEM, 1 + (kn / 10.0 - 1) * own * BOM_MEM, disc)
        evals[m.id] = Ev0(m.spec, kd, kn, ev)
        return ev
    }

    fun batchesOf(model: Int): List<Batch> {
        if (batchN != w.batches.size || batchIdx.size < w.models.size) {
            batchIdx = Array(w.models.size + 64) { ArrayList(4) }
            for (b in w.batches) batchIdx[b.model].add(b)
            batchN = w.batches.size
        }
        return batchIdx.getOrNull(model) ?: emptyList()
    }

    fun active(model: Int): Long { var s = 0L; for (b in batchesOf(model)) s += b.active(); return s }
    fun activeC(model: Int, c: Int): Long { var s = 0L; for (b in batchesOf(model)) s += b.act[c]; return s }
    fun activeByCountry(model: Int): LongArray { val a = LongArray(Catalog.nC); for (b in batchesOf(model)) for (c in a.indices) a[c] += b.act[c]; return a }
    fun brandActive(brand: Int): Long = w.models.sumOf { if (it.brand == brand) active(it.id) else 0L }
    fun baseCountry(c: Int): Double { if (baseC.isEmpty()) baseC = DoubleArray(Catalog.nC) { k -> w.brands.sumOf { it.base.getOrElse(k) { 0.0 } } }; return baseC[c] }
    fun defectsOf(model: Int) = w.defects.filter { it.model == model }
    fun defectShare(d: Defect): Double {
        val act = active(d.model); if (act <= 0) return 0.0
        return batchesOf(d.model).sumOf { if (it.defect == d.id) it.active() else 0L }.toDouble() / act
    }
    fun climate(m: Model): Double = climates.getOrPut(m.id) {
        var n = 0.0; var s = 0.0
        val a = activeByCountry(m.id)
        for (c in a.indices) { n += a[c]; s += a[c] * Catalog.countries[c].temp }
        if (n > 0) s / n else 18.0
    }
    fun osMix(m: Model): OsMix = mixes.getOrPut(m.id) {
        var n = 0.0; val s = DoubleArray(6)
        for (i in w.installs[m.id].orEmpty()) {
            val v = w.vers[i.ver]; val x = i.cnt.sum().toDouble(); n += x
            s[0] += x * v.weight; s[1] += x * v.stability; s[2] += x * v.speed; s[3] += x * v.battery; s[4] += x * v.design; s[5] += x * v.features
        }
        if (n <= 0) { val v = w.vers[m.verAtSale]; OsMix(v.weight, v.stability, v.speed, v.battery, v.design, v.features) } else OsMix(s[0] / n, s[1] / n, s[2] / n, s[3] / n, s[4] / n, s[5] / n)
    }
    fun touch(m: Model) { mixes.remove(m.id); climates.remove(m.id) }

    fun banned(b: Brand, c: Country): Double {
        val until = w.ban["${b.id}:${c.i}"] ?: return if (b.key == "huawei" && c.code == "US") 0.0 else 1.0
        return if (until > w.t) 0.0 else 1.0
    }
    fun countryMood(c: Int): Double { var k = 1.0; for (x in w.events) if (x.country == c && x.key == "tariff" && x.end > w.t) k *= 0.96; return k }

    // ---------- время ----------
    /** Довести мир до момента [to]. Возвращает true, если что-то произошло. */
    fun advance(to: Long, goal: Long = to, halt: () -> Boolean = { false }): Boolean {
        if (to <= w.t) return false
        var any = false
        while (true) {
            // Следующие сутки считаются от плана, а не от часов: событие ровно в полночь не должно их съесть
            val day = (w.planDay + 1L) * DAY
            val ev = w.queue.firstOrNull()
            val tick = nextReview(goal)
            val next = minOf(day, ev?.t ?: Long.MAX_VALUE, tick)
            if (next > to) break
            any = true
            if (ev != null && ev.t <= next && ev.t < day) {
                w.queue.removeAt(0)
                w.t = max(w.t, ev.t)
                handle(ev)
            } else if (tick <= next && tick < day) {
                w.t = tick
                Press.tick(this, tick)
            } else {
                w.t = day
                dayTick(day)
            }
            if (halt()) { rev++; return true }
        }
        w.t = to
        if (any) rev++
        return any
    }

    private val every = Bal.d("reviewEverySec").toLong() * SEC
    private fun nextReview(to: Long): Long {
        // Отзывы пишутся блоками по часу: блок не зависит от прошлого, поэтому пропущенные часы можно не считать
        val a = max(w.t, oldest(to))
        return (a / every + 1) * every
    }
    private fun oldest(to: Long) = Press.block(to - Bal.d("reviewsKeep").toLong() * every) - every

    /** Мир шёл к [goal], но остановился раньше: дописать отзывы последних часов, которые до цели не дожили бы. */
    fun fillReviews(from: Long, goal: Long) {
        var t = (max(from, oldest(w.t)) / every + 1) * every; val end = min(w.t, oldest(goal)); if (t > end) return
        while (t <= end) { Press.tick(this, t); t += every }
        w.reviews.sortBy { it.t }; rev++
    }

    fun schedule(t: Long, kind: String, a: Int = 0, b: Int = 0, s: String = "") {
        val e = Ev(max(t, w.t), w.seq++, kind, a, b, s)
        var i = w.queue.size
        while (i > 0 && (w.queue[i - 1].t > e.t)) i--
        w.queue.add(i, e)
    }

    private fun handle(e: Ev) {
        when (e.kind) {
            "job" -> Studio.finish(this, e.a)
            "launch" -> w.ready.firstOrNull { r -> r.id == e.a }?.let { Studio.launch(this, it, it.draft.highlights, it.draft.tone) }
            "press" -> Press.score(this, e.a, e.b)
            "ospress" -> Press.osScore(this, e.a, e.b)
            "burst" -> Press.burst(this, e.a, e.b)
            "osburst" -> Press.osBurst(this, e.a, e.b)
            "roll" -> Software.step(this, e.a)
            "event" -> Events.finish(this, e.a)
            "line" -> Rivals.launchLine(this, e.a)
            "newos" -> Rivals.majorOs(this, e.a, e.b)
            "aftermath" -> Control.aftermath(this, e.a, e.b)
            "news" -> News0.delayed(this, e)
            "replan" -> replan()
        }
    }

    /** Зафиксировать продажи и списания на текущий момент. Вызывается перед любым решением, которое меняет рынок. */
    fun settle(full: Boolean = false) {
        val day = w.planDay.toLong() * DAY
        val off = LongArray(Catalog.nC) { Season.offsetMs(Catalog.countries[it], day) }
        val prog = DoubleArray(off.size) { if (full) 1.0 else Season.progress(off[it], day, w.t) }
        for (r in w.plan) {
            var n = 0L
            val add = LongArray(r.plan.size)
            for (c in add.indices) { val d = r.at(c, prog[c], Season.progress(off[c], day, r.t0)) - r.done[c]; if (d > 0) { add[c] = d; r.done[c] += d; n += d } }
            if (n > 0) sell(w.models[r.model], add, n)
        }
    }

    private fun sell(m: Model, add: LongArray, n0: Long) {
        var n = n0
        val b = w.brands[m.brand]
        if (m.stock < n) {
            if (autoMake(b)) { val need = max(n - m.stock, n * 3); make(m, need) }
            else {
                // Склад пуст: часть покупателей уходит ни с чем
                val k = m.stock.toDouble() / n; var s = 0L
                for (c in add.indices) { add[c] = (add[c] * k).toLong(); s += add[c] }
                m.lostSales += (n - s).toDouble()
                n = s
            }
        }
        if (n <= 0) return
        m.stock -= n
        val ev = eval(m)
        val rev = n * m.price * (1 - Bal.d("channelMargin"))
        val cost = n * costOf(m, ev)
        b.money[0] += rev; b.money[1] += cost; b.money[9] += n.toDouble()
        val ops = rev * Bal.d("opexShare"); b.money[7] += ops
        m.revenue += rev; m.profit += rev - cost - ops
        val day = w.planDay
        val sea = m.sales
        sea.put(day, (if (sea.n > 0 && sea.day[sea.n - 1] == day) sea.last() else 0.0) + n)
        w.soldAll += n
        if (w.firstShipped == 0L) w.firstShipped = w.t
        val batch = currentBatch(m)
        val inst = w.installs.getOrPut(m.id) { mutableListOf() }
        val ver = inst.firstOrNull { it.ver == m.verAtSale } ?: Inst(m.verAtSale, LongArray(Catalog.nC)).also { inst += it }
        for (c in add.indices) { batch.sold[c] += add[c]; batch.act[c] += add[c]; ver.cnt[c] += add[c] }
        batch.actSum = -1
        touch(m)
    }

    /** Отгрузка вне дневного плана: и план, и выполненное растут одинаково. */
    fun shipNow(m: Model, add: LongArray) {
        val row = w.plan.firstOrNull { it.model == m.id } ?: return
        val before = m.stock
        sell(m, add, add.sum())
        if (before == m.stock) return
        for (c in add.indices) { row.done[c] += add[c]; row.base[c] += add[c]; row.plan[c] += add[c] }
    }

    fun costOf(m: Model, ev: Eval = eval(m)): Double = ev.cost * (1 - 0.05 * min(1.0, m.made / 2e7)) + w.brands[m.brand].factories.firstOrNull()?.extra.let { it ?: 1.0 } + modSum(m.brand, "unit")

    private fun currentBatch(m: Model): Batch {
        val span = if (m.byPlayer) 30 else 91
        val key = w.planDay / span
        val t = (key.toLong() * span + span / 2) * DAY
        val real = min(max(t, m.release), w.planDay.toLong() * DAY + DAY)
        batchesOf(m.id).lastOrNull { it.rev == m.revision && ((it.t / DAY / span).toInt() == key || abs(it.t - real) < DAY) }?.let { return it }
        val fac = Rnd.int(w.brands[m.brand].factories.size, w.seed, 6, m.id.toLong(), key.toLong())
        val b = Batch(m.id, real, fac, LongArray(Catalog.nC), LongArray(Catalog.nC), rev = m.revision)
        val d = w.defects.lastOrNull { it.model == m.id && !it.stopped && it.from <= w.t && w.t <= it.to }
        if (d != null) b.defect = d.id
        w.batches += b
        return b
    }

    fun modSum(brand: Int, kind: String): Double { var s = 0.0; for (x in w.brands[brand].mods) if (x.kind == kind && x.until > w.t) s += x.x; return s }
    fun modMul(brand: Int, kind: String, country: Int): Double { var s = 1.0; for (x in w.brands[brand].mods) if (x.kind == kind && x.until > w.t && (x.country < 0 || x.country == country)) s *= x.x; return s }
    fun autoMake(b: Brand) = b.id != w.player || b.helper(Help.MAKE) || w.settings.autoReprint
    fun make(m: Model, n: Long) { m.stock += n; m.made += n }

    fun replan() { Market.plan(this, w.t); rev++ }
    /** Решение игрока на рынке: зафиксировать прошлое и пересчитать остаток дня. */
    fun market(block: () -> Unit) { settle(); block(); replan() }

    // ---------- сутки ----------
    private fun dayTick(day: Long) {
        settle(true)
        Stats.recordHours(this)
        val d = (day / DAY).toInt()
        java.util.Arrays.fill(goneBy, 0L)
        Market.retire(this, 1.0, day / DAY)
        memory(day)
        fresh()
        val soldBy = LongArray(w.brands.size)
        for (r in w.plan) soldBy[w.models[r.model].brand] += r.done.sum()
        flows(soldBy)
        for (m in w.models) {
            touch(m)
            // Чужие модели без происшествий пересчитываются раз в четыре дня: между пересчётами работает точная формула
            val near = m.brand == w.player || m.byPlayer || day - m.release < 60 * DAY
            if (active(m.id) > 0 && (near || (d + m.id) % 4 == 0)) { Faults.refresh(this, m, day); mood(m, day, if (near) 0.22 else 0.63) }
        }
        Software.daily(this, day)
        finance(soldBy, day)
        brandsDaily(day, soldBy)
        Rivals.daily(this, day)
        Events.daily(this, day)
        Stats.recordDay(this, d - 1, soldBy)
        News0.daily(this, day, soldBy)
        Goals.check(this)
        // Остаток склада и новая волна заказов
        for (r in w.plan) java.util.Arrays.fill(r.done, 0L)
        for (m in w.models) if (m.onSale && autoMake(w.brands[m.brand])) {
            val rate = recentRate(m); val want = (rate * Bal.d("playerDefaultStockDays") * 0.5).toLong()
            if (m.stock < want) make(m, want - m.stock)
        } else if (m.onSale && m.orders > 0) {
            val f = w.brands[m.brand].factories
            val got = min(m.orders, f.sumOf { it.perDay * it.lines } / max(1, w.models.count { it.brand == m.brand && it.orders > 0 }))
            make(m, got); m.orders -= got
            if (m.orders == 0L) notice(1, "Партия ${m.name} готова", "На склад приехало ещё ${Fmt.short(got)} телефонов.", "model", m.id, "stock")
        }
        Market.plan(this, day)
        if (w.batches.size > 5200) compact()
        fresh()
    }

    /** Забыть посчитанное заранее: всё это можно в любой момент получить из мира заново. */
    private fun fresh() { mixes.clear(); climates.clear(); regs.clear() }

    /** Партии, где не осталось живых телефонов, склеиваются с соседними. Продажи не теряются, номера остальных телефонов не сдвигаются. */
    internal fun compact() {
        val dead = HashSet<Batch>()
        for (m in w.models) {
            var into: Batch? = null
            for (b in batchesOf(m.id)) {
                val a = into
                if (b.active() > 0) into = null
                else if (a != null && a.defect == b.defect && a.rev == b.rev) { for (c in b.sold.indices) a.sold[c] += b.sold[c]; dead += b }
                else into = b
            }
        }
        w.batches.removeAll { it in dead }; batchN = -1
    }

    fun recentRate(m: Model): Double {
        val s = m.sales; if (s.n == 0) return if (m.onSale) 2000.0 else 0.0
        var x = 0.0; var k = 0
        for (i in s.n - 1 downTo max(0, s.n - 7)) { x += s.v[i]; k++ }
        return x / k
    }

    private fun memory(t: Long) {
        val peak = Bal.date("memoryPeak"); val start = Bal.date("worldStart")
        val shock = w.events.filter { it.key == "memory2" && it.end > t }.sumOf { it.power }
        val y = (t - start).toDouble() / DAY
        val wave = 0.14 * kotlin.math.sin(y / 97.0 + Rnd.u(w.seed, 91) * 6) + 0.10 * kotlin.math.sin(y / 311.0 + Rnd.u(w.seed, 92) * 6)
        fun path(s: Double, top: Double, fl: Double): Double = if (t < peak) s + (top - s) * (t - start).toDouble() / (peak - start) else fl + (top - fl) * exp(-(t - peak).toDouble() / DAY / Bal.d("memoryHalfLifeDays") * 0.693)
        w.dram = (path(Bal.d("dramIndexStart"), Bal.d("dramPeak"), Bal.d("dramFloor")) * (1 + wave * min(1.0, y / 200)) + shock).coerceIn(0.8, 9.0)
        w.nand = (path(Bal.d("nandIndexStart"), Bal.d("nandIndexStart") * 1.12, Bal.d("nandFloor")) * (1 + wave * min(1.0, y / 200)) + shock * 0.6).coerceIn(0.8, 7.0)
    }

    private fun flows(soldBy: LongArray) {
        val gone = goneBy.sumOf { it }.toDouble(); val sold = soldBy.sum().toDouble()
        if (gone <= 0 || sold <= 0) return
        val map = w.flows.associateBy { it.from * 1000 + it.to }.toMutableMap()
        for (f in w.flows) f.n *= 0.985
        for (b in w.brands) {
            val s = soldBy[b.id].toDouble(); if (s <= 0) continue
            val stay = min(s * 0.92, goneBy[b.id] * b.loyalty / 100 * (sold / gone))
            val rest = s - stay
            val pool = gone - goneBy[b.id]
            fun add(from: Int, x: Double) { if (x < 1) return; val k = from * 1000 + b.id; val f = map[k] ?: Flow(from, b.id, 0.0).also { map[k] = it; w.flows += it }; f.n += x }
            add(b.id, stay)
            if (pool > 0) for (o in w.brands) if (o.id != b.id && goneBy[o.id] > 0) add(o.id, rest * goneBy[o.id] / pool)
        }
    }

    /** Довольство владельцев модели медленно идёт к тому, что они реально видят каждый день. */
    fun mood(m: Model, t: Long, speed: Double = 0.22) {
        val p = Faults.painRatio(this, m)
        val l = Faults.live(this, m)
        val off = offShare(m)
        val e = eval(m)
        val value = (e.overall - expected(m.price0, m.release)) * 0.5
        val target = (80 - 13 * (p - 1).coerceIn(-0.7, 6.0) + value.coerceIn(-10.0, 10.0) + (l.smooth - e.smooth) * 0.25 + (l.photo - e.photo) * 0.2 + (l.joy - 78) * 0.12 + (if (t > m.support) -4 else 0) - off * 75 -
            6 * m.limits[Lim.CHARGE] - 4 * m.limits[Lim.NO5G] - 3 * m.limits[Lim.SAVE] - 9 * m.limits[Lim.FN_OFF] - 14 * m.limits[Lim.CAM]).coerceIn(2.0, 97.0)
        m.sat += (target - m.sat) * speed
        m.stars = (1 + 4 * (m.sat / 100).coerceIn(0.0, 1.0).pow(0.95))
    }

    fun offShare(m: Model): Double {
        if (m.off.isEmpty()) return 0.0
        val a = activeByCountry(m.id); var n = 0.0; var s = 0.0
        for (c in a.indices) { n += a[c]; s += a[c] * m.off[c].toDouble() }
        return if (n > 0) s / n else 0.0
    }

    /** Средний уровень телефонов за эти деньги: с ним сравнивают обозреватели. */
    fun expected(price: Double, date: Long): Double {
        val r = regression(date)
        return r.first + r.second * kotlin.math.ln(price.coerceIn(60.0, 2600.0))
    }
    private val regs = HashMap<Long, Pair<Double, Double>>()
    private var regRev = 0
    /** Прямая «цена → уровень» за квартал. Зависит только от мира: ни порядок вопросов, ни прошлые ответы на неё не влияют. */
    private fun regression(date: Long): Pair<Double, Double> {
        val q = date / (91 * DAY)
        if (regRev != w.models.size) { regs.clear(); regRev = w.models.size }
        regs[q]?.let { return it }
        val mid = q * 91 * DAY + 45 * DAY
        return (fit(mid - 480 * DAY, mid + 20 * DAY) ?: fit(Long.MIN_VALUE, Long.MAX_VALUE) ?: (-9.0 to 13.0)).also { regs[q] = it }
    }
    private fun fit(from: Long, to: Long): Pair<Double, Double>? {
        var n = 0.0; var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
        for (m in w.models) {
            if (m.old || m.release > to || m.release < from) continue
            val x = kotlin.math.ln(m.price0); val y = eval(m).overall
            n++; sx += x; sy += y; sxx += x * x; sxy += x * y
        }
        if (n < 8 || n * sxx - sx * sx <= 1e-6) return null
        val b = (n * sxy - sx * sy) / (n * sxx - sx * sx)
        return (sy - b * sx) / n to b
    }

    private fun finance(soldBy: LongArray, day: Long) {
        for (b in w.brands) {
            val before = b.days.lastOrNull()?.copyOf(10) ?: DoubleArray(10)
            val rev = b.money[0]
            val act = brandActive(b.id)
            val per = Bal.d(if (b.key == "apple") "servicesPerDeviceYearApple" else "servicesPerDeviceYear") * (b.rep / 70)
            b.money[5] += act * per / 365.25 * (1 - brandOff(b))
            var hw = 0.0
            for (m in w.models) if (m.brand == b.id) {
                val act2 = active(m.id); if (act2 <= 0) continue
                var young = 0.0
                for (x in batchesOf(m.id)) if ((day - x.t) / (365.25 * DAY) < Bal.d("warrantyYears")) young += x.active()
                young /= act2
                var r = 0.0
                for (f in Catalog.faults) if (f.hw && f.id !in NOT_WARRANTY) r += m.fRate[f.i]
                val n = r * young * Bal.d("repairHardware")
                var hwAll = 0.0; for (f in Catalog.faults) if (f.hw) hwAll += m.fRate[f.i]
                m.repairs += hwAll * Bal.d("repairHardware")
                m.returns += (m.sales.let { s -> if (s.n > 0 && s.day[s.n - 1] >= day / DAY - 1) s.last() else 0.0 }) * Bal.d("returnRate") * (1 + (78 - m.sat) / 40).coerceIn(0.3, 4.0)
                hw += n * m.price0 * Bal.d("warrantyRepairShare")
            }
            b.money[4] += hw
            val dRev = rev - (if (b.days.isEmpty()) rev else before[0])
            if (b.id != w.player) b.money[2] += dRev * Bal.d("rndShare")
            b.money[3] += dRev * 0.028 * b.ads
            val prof = profit(b) - (if (b.days.isEmpty()) 0.0 else before[0] - before[1] - before[2] - before[3] - before[4] + before[5] - before[6] - before[7] - before[8])
            if (prof > 0) b.money[6] += prof * Bal.d("taxRate")
            b.days += b.money.copyOf()
            if (b.days.size > 800) b.days.removeAt(1)
        }
    }

    private fun brandOff(b: Brand): Double { var n = 0.0; var s = 0.0; for (m in w.models) if (m.brand == b.id && m.off.isNotEmpty()) { val a = active(m.id); s += a * offShare(m); n += a } ; return if (n > 0) s / max(n, brandActive(b.id).toDouble()) else 0.0 }

    fun profit(b: Brand): Double { val x = b.money; return x[0] - x[1] - x[2] - x[3] - x[4] + x[5] - x[6] - x[7] - x[8] }

    private fun brandsDaily(day: Long, soldBy: LongArray) {
        val back = Bal.d("repReturnDays")
        val tot = soldBy.sum().toDouble().coerceAtLeast(1.0)
        for (b in w.brands) {
            val sat = brandSat(b.id)
            val h = w.hist["sat:${b.id}"]
            val sat0 = if (h == null || h.n == 0) sat else h.v[0].toDouble()
            val info = Catalog.brands.firstOrNull { it.id == b.key }
            val rep0 = info?.rep ?: 55.0
            val recent = w.models.filter { it.brand == b.id && it.press > 0 && day - it.release < 400 * DAY }
            val press = if (recent.isEmpty()) 0.0 else recent.map { it.press }.average() - 79
            b.rep = (b.rep + ((sat - sat0).coerceIn(-22.0, 18.0) * 0.6 + press.coerceIn(-14.0, 12.0) * 0.6 + (b.trust - 80) * 0.5 + (rep0 - b.rep) * 0.6) / back).coerceIn(3.0, 98.0)
            b.trust += (80 - b.trust) / 130
            b.loyalty = (b.loyalty + ((info?.loyalty ?: 45.0) + (sat - sat0) * 0.8 + (b.trust - 80) * 0.5 - b.loyalty) / 200).coerceIn(5.0, 95.0)
            val lim = Bal.d("fitMax")
            val goal = exp(((b.rep - rep0) * 0.030 + (b.trust - 80) * 0.016).coerceIn(-2.5, 1.2)).coerceIn(0.04, lim)
            b.fit += (goal - b.fit) / 45
            if (b.custom) {
                // Узнаваемость своего бренда растёт от проданных телефонов, рекламы и репутации
                val reach = (soldBy[b.id] / tot * 30).coerceIn(0.0, 1.0)
                val top = (b.rep / 70).coerceIn(0.2, 1.25)
                val live = w.models.any { it.brand == b.id && it.onSale }
                for (c in b.pull.indices) b.pull[c] += (top - b.pull[c]) * (if (live) 0.0022 + 0.010 * reach + 0.0016 * b.ads else -0.0004) * (if (Catalog.countries[c].code == b.home) 2.2 else 1.0)
            }
            val pr = b.days.let { d -> if (d.size > 8) (gain(d.last()) - gain(d[d.size - 8])) / 7 else 0.0 }
            // Биржа сравнивает неделю с обычной прибылью компании, а обычная прибыль медленно подтягивается
            val pk = "p${b.id}"
            var base = w.soldQ[pk] ?: 0.0
            if (base == 0.0 && pr != 0.0) base = max(1.0, abs(pr))
            base += (max(1.0, abs(pr)) - base) / 150
            if (pr != 0.0) w.soldQ[pk] = base
            val z = Rnd.u(w.seed, 400 + b.id.toLong(), day / DAY) + Rnd.u(w.seed, 800 + b.id.toLong(), day / DAY) - 1
            b.shares = (b.shares * exp(z * 0.017 + (if (pr == 0.0) 0.0 else (pr / base).coerceIn(-3.0, 4.0) - 1) * 0.0016 + (b.trust - 80) * 0.00006 + kotlin.math.ln(100 * (0.45 + b.rep / 130) / b.shares).coerceIn(-2.0, 2.0) * 0.0022 + 0.0002)).coerceIn(2.0, 5000.0)
            if (soldBy[b.id] > b.record) {
                if (b.record > 0 && b.id == w.player && w.hist["u:${b.id}"]?.let { it.n > 20 } == true) News0.record(this, b, soldBy[b.id])
                b.record = soldBy[b.id]
            }
        }
    }
    private fun gain(x: DoubleArray) = x[0] - x[1] - x[2] - x[3] - x[4] + x[5] - x[6] - x[7] - x[8]

    fun brandSat(b: Int): Double { var n = 0.0; var s = 0.0; for (m in w.models) if (m.brand == b) { val a = active(m.id).toDouble(); n += a; s += a * m.sat }; return if (n > 0) s / n else 78.0 }

    // ---------- вспомогательное ----------
    fun id() = w.ids++
    fun notice(level: Int, title: String, text: String, action: String = "", arg: Int = -1, kind: String = "") {
        w.notices += Notice(id(), w.t, level, title, text, action, arg, kind)
        if (w.notices.size > 300) w.notices.removeAt(0)
    }
    val me: Brand? get() = w.brands.getOrNull(w.player)

    companion object {
        /** Доля подорожания памяти, которую производитель платит сразу: часть закрыта долгими контрактами. */
        const val BOM_MEM = 0.55
        val NOT_WARRANTY = setOf("screen", "backglass", "water", "bat_wear", "burnin")

        fun create(seed: Long): Engine {
            val w = Genesis.create(seed)
            val e = Engine(w)
            Market.calibrateBias(e)
            for (m in w.models) { m.onSale = !m.old && m.release <= w.t && m.endSale > w.t && !w.brands[m.brand].exited; m.press = 0 }
            for (m in w.models) if (!m.old) m.press = Press.verdict(e, m).coerceIn(35, 97)
            // У действующего бренда всегда есть что купить
            for (b in w.brands) if (!b.exited && w.models.none { it.brand == b.id && it.onSale }) w.models.filter { it.brand == b.id && it.release <= w.t }.sortedByDescending { it.release }.take(2).forEach { it.onSale = true; it.endSale = w.t + 500 * DAY }
            Market.calibratePull(e, w.t)
            // Масштаб спроса: первый квартал должен дать известные поставки с сезонной поправкой
            var q = 0.0
            for (d in 0 until 92) { val dt = Season.date(w.t + d * DAY); for (c in Catalog.countries) q += c.yearly / 365.25 * Season.factor(c, dt) * 1e6 }
            w.demandK = Catalog.brands.sumOf { it.q3 } * 1e6 * Bal.d("q4Factor") / q
            // Списания уравновешены продажами с небольшим ростом парка
            val yr = 365.25 * DAY; val k = Bal.d("retireShape"); val lam = Bal.d("retireScaleYears")
            var h = 0.0
            for (b in w.batches) h += b.active() * k / lam * (max(0.05, (w.t - b.t) / yr) / lam).pow(k - 1)
            w.retireK = (Bal.d("yearShipments") * 1e6 - w.baseFleet * Bal.d("fleetGrowth")) / h
            for (m in w.models) if (e.active(m.id) > 0) { Faults.refresh(e, m, w.t, true); m.sat = 78.0; e.mood(m, w.t, 1.0) }
            for (m in w.models) if (m.onSale) e.make(m, 200_000 + (m.weight * 6e4).toLong())
            Market.plan(e, w.t)
            Software.seedBugs(e)
            Rivals.scheduleAll(e)
            Stats.recordDay(e, (w.t / DAY).toInt() - 1, LongArray(w.brands.size))
            return e
        }
    }
}
