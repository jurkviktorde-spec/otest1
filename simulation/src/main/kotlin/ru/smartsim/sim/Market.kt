package ru.smartsim.sim

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Спрос, доли, продажи, списания и деньги. Дневной план считается в 00:00 UTC и после каждого решения. */
internal object Market {
    fun fitPrice(price: Double, c: Country): Double = 1.0 / (1.0 + (price / c.cap).pow(2.1))

    /** Привлекательность модели для трёх групп стран по доходам. */
    class Pull(val m: Model, val a: DoubleArray)

    private fun segAppeal(e: Eval, price: Double, inc: Int): Double {
        var s = 0.0
        val pop = Segments.pop[inc]
        for (k in 0..8) s += pop[k] * exp(e.seg[k] * 0.055 - Segments.price[k] * ln(price / 300.0) * (if (inc == 0) 1.12 else if (inc == 1) 1.0 else 0.82))
        return s
    }

    fun calibrateBias(e: Engine) {
        val w = e.w
        // линейная регрессия смещения по логарифму цены: им пользуются новые модели
        var n = 0.0; var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
        for (m in w.models) {
            if (m.old) continue
            val a = segAppeal(e.eval(m), m.price0, 1)
            m.bias = ln(m.weight / a)
            val x = ln(m.price0)
            val k = 1.0
            n += k; sx += x * k; sy += m.bias * k; sxx += x * x * k; sxy += x * m.bias * k
        }
        w.biasB = (n * sxy - sx * sy) / (n * sxx - sx * sx)
        w.biasA = (sy - w.biasB * sx) / n
    }

    fun biasFor(w: World, price: Double) = w.biasA + w.biasB * ln(price.coerceIn(70.0, 2600.0))

    fun appeal(e: Engine, m: Model, t: Long): DoubleArray {
        val ev = e.eval(m)
        val age = max(0.0, (t - m.release) / (365.25 * DAY))
        val days = (t - m.release).toDouble() / DAY
        val boost = 1 + Bal.d("launchBoost") * m.hype * exp(-days / Bal.d("launchBoostDays"))
        val press = exp(Bal.d("reviewsWeight") * ((if (m.press > 0) m.press else 78) - 80) + 0.010 * (m.sat - 76))
        val cut = (m.price0 / m.price).coerceIn(0.6, 2.5)
        // устаревание: новые телефоны вокруг становятся лучше, снижение цены это частично возвращает
        val decay = exp(-Bal.d("offerDecayPerYear") * age) * cut.pow(0.55)
        val ads = 1 + Bal.d("adsPower") * (m.ads - 1)
        val fam = e.w.brands[m.brand].fit
        return DoubleArray(3) { segAppeal(ev, m.price, it) * exp(m.bias) * boost * press * decay * ads * fam }
    }

    fun macro(w: World, t: Long): Double {
        val years = (t - Bal.date("worldStart")) / (365.25 * DAY)
        val mem = (w.dram * 0.7 + w.nand * 0.3 - 1).coerceAtLeast(0.0)
        val mem0 = Bal.d("dramIndexStart") * 0.7 + Bal.d("nandIndexStart") * 0.3 - 1
        val rec = 1 + Bal.d("memoryDemandDrag") * (mem0 - mem)
        val grow = 1 + Bal.d("recoveryPerYear") * (1 - exp(-years / 3.0))
        val set = when (w.settings.demand) { 0 -> 0.8; 2 -> 1.25; else -> 1.0 }
        return rec * grow * set
    }

    fun offers(w: World, t: Long): List<Model> = w.models.filter { it.onSale && it.release <= t }

    /** Полный план продаж на текущие сутки. */
    fun plan(e: Engine, t: Long) {
        val w = e.w
        val nC = Catalog.nC
        val day = t / DAY
        val old = w.plan.associateBy { it.model }
        val list = offers(w, t)
        val ap = list.map { appeal(e, it, t) }
        val nB = w.brands.size
        val mac = macro(w, t) * w.demandK * 1e6
        val date = Season.date(t)
        val rows = list.map { m -> val done = old[m.id]?.done ?: LongArray(nC); PlanRow(m.id, done.copyOf(), done, done.copyOf(), t) }
        val dayStart = day * DAY
        val left = DoubleArray(nC) { 1 - Season.progress(Season.offsetMs(Catalog.countries[it], dayStart), dayStart, t) }
        val wt = DoubleArray(list.size)
        val bs = DoubleArray(nB)
        val mod = Array(nB) { b -> val q = w.brands[b].mods.any { it.kind == "pull" && it.until > t }; DoubleArray(nC) { c -> if (q) e.modMul(b, "pull", c) else 1.0 } }
        val firstDay = w.attract0.isEmpty()
        val att = if (firstDay) DoubleArray(nC) else w.attract0
        for (c in 0 until nC) {
            val x = Catalog.countries[c]
            java.util.Arrays.fill(bs, 0.0)
            var sum = 0.0
            for (i in list.indices) {
                val m = list[i]
                if (!m.allowed(c)) { wt[i] = 0.0; continue }
                val b = w.brands[m.brand]
                val base = b.pull[c]
                val v = if (base <= 0) 0.0 else ap[i][x.income] * base * fitPrice(m.price, x) * e.banned(b, x) * supplyWish(m) * mod[m.brand][c]
                wt[i] = v; bs[m.brand] += v; sum += v
            }
            if (firstDay) att[c] = sum
            if (sum <= 0) continue
            // Чем больше доля сверх привычной, тем труднее расти дальше
            var s2 = 0.0
            val cong = Bal.d("congestion"); val inertia = Bal.d("shareInertia")
            for (b in 0 until nB) if (bs[b] > 0) {
                val share = bs[b] / sum
                val home = w.brands[b].base.getOrElse(c) { 0.0 } * w.brands[b].base.size.coerceAtMost(1)
                val norm = home / max(1e-9, e.baseCountry(c))
                var k = 1.0
                if (norm > 0.0005 && share > norm) k = (norm / share).pow(inertia * 0.5)
                if (share > 0.30) k *= (0.30 / share).pow(cong)
                bs[b] = k; s2 += share * k
            }
            val need = x.yearly / 365.25 * mac * Season.factor(x, date) * (sum / att[c]).coerceIn(0.2, 5.0).pow(Bal.d("worldElasticity") * 0.35) * e.countryMood(c)
            for (i in list.indices) if (wt[i] > 0) {
                val u = need * (wt[i] / sum) * bs[list[i].brand] / s2
                rows[i].plan[c] += Rnd.round(u * left[c], w.seed, day, list[i].id.toLong(), c.toLong())
            }
        }
        if (firstDay) w.attract0 = att
        w.plan = rows.toMutableList()
        w.planDay = day.toInt()
    }

    private fun supplyWish(m: Model): Double = if (m.stock <= 0 && m.made > 0) 0.0 else 1.0

    /** Подогнать силу брендов под реальные доли на старте. */
    fun calibratePull(e: Engine, t: Long) {
        val w = e.w
        val list = offers(w, t)
        val ap = list.map { appeal(e, it, t) }
        for (c in 0 until Catalog.nC) {
            val x = Catalog.countries[c]
            val bs = DoubleArray(w.brands.size)
            for (i in list.indices) bs[list[i].brand] += ap[i][x.income] * fitPrice(list[i].price, x)
            var ref = 0.0; var refN = 0.0
            for (b in w.brands) if (bs[b.id] > 0) { ref += b.base[c]; refN += bs[b.id] }
            for (b in w.brands) b.pull[c] = if (bs[b.id] > 0) (b.base[c] / ref) / (bs[b.id] / refN) else 0.35
        }
    }

    /** Списание старых телефонов за долю суток. */
    fun retire(e: Engine, frac: Double, key: Long) {
        val w = e.w
        val yr = 365.25 * DAY
        val k = Bal.d("retireShape"); val lam = Bal.d("retireScaleYears")
        // Парк держится около спокойного роста: в дорогие годы люди дольше не меняют телефон
        val goal = w.baseFleet * Math.pow(1 + Bal.d("fleetGrowth"), (w.t - Bal.date("worldStart")) / yr)
        val fleet = w.batches.sumOf { it.active() }
        val hold = exp(8 * (fleet / goal - 1)).coerceIn(0.35, 2.0)
        var last = -1
        val per = LongArray(Catalog.nC)
        fun flush() { if (last >= 0) for (c in per.indices) if (per[c] > 0) { takeInstall(w, last, c, per[c]); per[c] = 0 } }
        for (b in w.batches) {
            val a = b.active()
            if (a <= 0) continue
            val age = max(0.05, (w.t - b.t) / yr)
            val m = w.models[b.model]
            val hw = 1 + 0.35 * ((70 - m.sat) / 40).coerceIn(-0.4, 1.0)
            val h = k / lam * (age / lam).pow(k - 1) / 365.25 * w.retireK * hw * hold * frac
            var gone = 0L
            if (m.id != last) { flush(); last = m.id }
            val salt = Rnd.h(w.seed, key, b.model.toLong(), b.t / DAY)
            for (c in b.act.indices) {
                val x = b.act[c]
                if (x <= 0) continue
                val g = min(x, (x * h + (Rnd.mix(salt + c) ushr 11) * U).toLong())
                if (g > 0) { b.act[c] = x - g; gone += g; per[c] += g }
            }
            b.actSum = a - gone
            w.goneAll += gone
            e.goneBy[m.brand] += gone
        }
        flush()
    }

    private const val U = 1.0 / (1L shl 53)
    fun takeInstall(w: World, model: Int, c: Int, n: Long) {
        val l = w.installs[model] ?: return
        var left = n
        val tot = l.sumOf { it.cnt[c] }
        if (tot <= 0) return
        for (i in l) { val g = min(i.cnt[c], (n.toDouble() * i.cnt[c] / tot).toLong()); i.cnt[c] -= g; left -= g }
        for (i in l) { if (left <= 0) break; val g = min(left, i.cnt[c]); i.cnt[c] -= g; left -= g }
    }
}
