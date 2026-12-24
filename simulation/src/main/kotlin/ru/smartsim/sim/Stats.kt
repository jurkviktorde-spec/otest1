package ru.smartsim.sim

import kotlin.math.max
import kotlin.math.min

/** Все числа для экрана. Берутся только из мира, поэтому совпадают везде. */
object Stats {
    class LiveNow(val day: LongArray, val brandDay: LongArray, val total: Long, val perSec: Double)

    /** Продажи за текущие сутки UTC с точностью до секунды. */
    fun now(e: Engine, t: Long = e.w.t): LiveNow {
        val w = e.w
        val day = w.planDay.toLong() * DAY
        val nC = Catalog.nC
        val off = LongArray(nC) { Season.offsetMs(Catalog.countries[it], day) }
        val p = DoubleArray(nC) { Season.progress(off[it], day, t) }
        val p2 = DoubleArray(nC) { Season.progress(off[it], day, t + 60_000) }
        val m = LongArray(w.models.size); val b = LongArray(w.brands.size)
        var tot = 0L; var rate = 0.0
        val cache = HashMap<Long, DoubleArray>()
        for (r in w.plan) {
            val p0 = cache.getOrPut(r.t0) { DoubleArray(nC) { Season.progress(off[it], day, r.t0) } }
            var s = 0L; val br = w.models[r.model]; val stockLeft = if (e.autoMake(w.brands[br.brand])) Long.MAX_VALUE else br.stock + r.done.sum()
            for (c in 0 until nC) { val x = max(r.done[c], r.at(c, p[c], p0[c])); s += x; if (p0[c] < 1) rate += (r.plan[c] - r.base[c]) * (p2[c] - p[c]) / (1 - p0[c]) }
            s = min(s, stockLeft)
            m[r.model] = s; b[br.brand] += s; tot += s
        }
        return LiveNow(m, b, tot, rate / 60)
    }

    /** Продано моделью всего, вместе с историей до старта мира. */
    fun soldTotal(e: Engine, m: Model, live: LiveNow?): Long { val r = e.w.plan.firstOrNull { it.model == m.id }; return e.batchesOf(m.id).sumOf { it.sold.sum() } + (live?.let { it.day[m.id] - (r?.done?.sum() ?: 0) } ?: 0) }

    fun recordHours(e: Engine) {
        val w = e.w
        val day = w.planDay.toLong() * DAY
        if (w.hourDay == w.planDay && w.hours.isNotEmpty()) return
        val nC = Catalog.nC
        val off = LongArray(nC) { Season.offsetMs(Catalog.countries[it], day) }
        val pr = Array(25) { h -> DoubleArray(nC) { Season.progress(off[it], day, day + h * HOUR) } }
        fun put(key: String, h: Int, x: Long) { val a = w.hours.getOrPut(key) { LongArray(24 * 8) }; a[(w.planDay % 8) * 24 + h] += x }
        val di = w.planDay % 8
        for (a in w.hours.values) for (h in 0..23) a[di * 24 + h] = 0
        for (r in w.plan) {
            val m = w.models[r.model]; val key = "m${m.id}"; val keep = m.brand == w.player || m.byPlayer
            for (h in 0..23) {
                var s = 0.0
                for (c in 0 until nC) if (r.plan[c] > 0) s += r.plan[c] * (pr[h + 1][c] - pr[h][c])
                put("b${m.brand}", h, s.toLong()); if (keep) put(key, h, s.toLong())
            }
        }
        w.hourDay = w.planDay
    }

    /** Почасовые продажи за последние [n] часов: прошлые дни из записи, сегодня из плана. */
    fun hourly(e: Engine, key: String, n: Int): List<Pair<Long, Double>> {
        val w = e.w
        val day = w.planDay.toLong() * DAY
        val nowH = (w.t - day) / HOUR
        val out = ArrayList<Pair<Long, Double>>(n)
        val nC = Catalog.nC
        val off = LongArray(nC) { Season.offsetMs(Catalog.countries[it], day) }
        val rows = w.plan.filter { val m = w.models[it.model]; key == "all" || key == "b${m.brand}" || key == "m${m.id}" }
        val a = if (key == "all") null else w.hours[key]
        for (i in n - 1 downTo 0) {
            val h = nowH - i
            val t = day + h * HOUR
            if (h >= 0) {
                var s = 0.0
                val e1 = min(t + HOUR, w.t)
                for (c in 0 until nC) { val d = Season.progress(off[c], day, e1) - Season.progress(off[c], day, t); if (d > 0) for (r in rows) s += r.plan[c] * d }
                out += t to s
            } else {
                val dd = Math.floorDiv(h, 24L).toInt(); val hh = Math.floorMod(h, 24L).toInt()
                val idx = Math.floorMod(w.planDay + dd, 8) * 24 + hh
                val v = if (dd < -7) 0L else if (a != null) a[idx] else w.hours.filterKeys { it.startsWith("b") }.values.sumOf { it[idx] }
                out += t to v.toDouble()
            }
        }
        return out
    }

    /** По минутам за последний час. */
    fun minutes(e: Engine, key: String): List<Pair<Long, Double>> {
        val w = e.w; val day = w.planDay.toLong() * DAY
        val rows = w.plan.filter { val m = w.models[it.model]; key == "all" || key == "b${m.brand}" || key == "m${m.id}" }
        val nC = Catalog.nC; val off = LongArray(nC) { Season.offsetMs(Catalog.countries[it], day) }
        val by = DoubleArray(nC) { c -> rows.sumOf { it.plan[c].toDouble() } }
        return (59 downTo 0).map { i -> val t = w.t / MIN * MIN - i * MIN; var s = 0.0
            for (c in 0 until nC) { val a = t + off[c]; s += by[c] * minuteShare(a) }
            t to s }
    }
    private fun minuteShare(local: Long): Double { val d = Math.floorMod(local, DAY); return Season.progress(d, 0, MIN) }

    fun recordDay(e: Engine, d: Int, soldBy: LongArray) {
        val w = e.w
        fun put(k: String, v: Double) = w.hist.getOrPut(k) { Series() }.put(d, v)
        put("u", soldBy.sum().toDouble())
        val fam = HashMap<String, Double>(); val shell = HashMap<Int, Double>()
        var fleet = 0.0
        val act = DoubleArray(w.brands.size); val bad = DoubleArray(w.brands.size)
        for (m in w.models) {
            val a = e.active(m.id).toDouble(); if (a <= 0) continue
            fleet += a; act[m.brand] += a; bad[m.brand] += a * faultyShare(e, m)
            for (i in w.installs[m.id].orEmpty()) { val n = i.cnt.sum().toDouble(); if (n > 0) { val v = w.vers[i.ver]; fam.merge("${v.family}:${v.major}", n) { x, y -> x + y }; shell.merge(v.id, n) { x, y -> x + y } } }
        }
        put("fleet", fleet)
        for ((k, v) in fam) put("os:$k", v)
        for ((k, v) in shell) if (v > 1000) put("v:$k", v)
        for (b in w.brands) {
            put("u:${b.id}", soldBy[b.id].toDouble()); put("a:${b.id}", act[b.id]); put("bad:${b.id}", if (act[b.id] > 0) bad[b.id] / act[b.id] else 0.0)
            put("rep:${b.id}", b.rep); put("sat:${b.id}", e.brandSat(b.id)); put("sh:${b.id}", b.shares); put("rev:${b.id}", b.money[0]); put("prof:${b.id}", e.profit(b))
        }
        put("dram", w.dram); put("nand", w.nand)
    }

    fun faultyShare(e: Engine, m: Model): Double {
        val a = e.active(m.id).toDouble(); if (a <= 0) return 0.0
        var ok = 1.0
        for (f in 0 until NF) ok *= 1 - (Faults.stock(m, f, e.w.t) / a).coerceIn(0.0, 0.98)
        return 1 - ok
    }

    fun badBatteryShare(e: Engine, m: Model): Double {
        var n = 0.0; var s = 0.0
        val bat = m.spec.comp(m.spec.battery)
        for (b in e.batchesOf(m.id)) { val a = b.active(); val y = (e.w.t - b.t) / (365.25 * DAY); n += a; val c = y * 365 * 1.05 * 0.92 / bat.b; s += a * (1 / (1 + Math.exp(-(c - 0.95) * 5))) }
        return if (n > 0) s / n else 0.0
    }

    class Health(val total: Long, val work: Long, val frozen: Long, val repair: Long, val dead: Long, val off: Long, val byFault: LongArray, val faulty: Long)

    fun health(e: Engine, f: (Model) -> Boolean, t: Long = e.w.t): Health {
        var tot = 0L; var off = 0.0; val by = DoubleArray(NF); var faulty = 0.0
        for (m in e.w.models) if (f(m)) { val a = e.active(m.id); if (a <= 0) continue; tot += a; faulty += a * faultyShare(e, m); off += a * e.offShare(m); for (k in 0 until NF) by[k] += Faults.stock(m, k, t) }
        val F = Catalog.faults
        var fr = 0.0; var rep = 0.0; var dead = 0.0
        for (k in 0 until NF) when { F[k].fx == "freeze" || F[k].fx == "reboot" || F[k].fx == "bootloop" -> fr += by[k]; F[k].fx == "dead" -> dead += by[k]; F[k].hw && F[k].hours < 600 -> rep += by[k] * 0.55 }
        val r = LongArray(NF) { by[it].toLong() }
        val offL = off.toLong(); val fl = faulty.toLong().coerceAtMost(tot)
        return Health(tot, (tot - fl - offL).coerceAtLeast(0), fr.toLong(), rep.toLong(), dead.toLong(), offL, r, fl)
    }

    /** Неисправные по странам: сумма совпадает с общим числом. */
    fun faultyByCountry(e: Engine, t: Target): LongArray {
        val w = DoubleArray(Catalog.nC); var tot = 0.0
        for (m in e.w.models) if ((t.brand < 0 || t.brand == m.brand) && (t.model < 0 || t.model == m.id)) { val s = faultyShare(e, m); val a = e.activeByCountry(m.id); for (c in w.indices) { val x = a[c] * s; w[c] += x * (1 + (Catalog.countries[c].temp - 16) * 0.008); tot += x } }
        return spread(tot.toLong(), w)
    }

    fun marketShare(e: Engine, days: Int): List<Pair<Int, Double>> {
        val w = e.w; val live = now(e); val s = DoubleArray(w.brands.size)
        for (b in w.brands) { val h = w.hist["u:${b.id}"] ?: continue; for (i in h.n - 1 downTo 0) { if (h.day[i] <= w.planDay - days) break; s[b.id] += h.v[i].toDouble() }; if (days <= 1) s[b.id] = 0.0; s[b.id] += live.brandDay[b.id].toDouble() }
        // Первые минуты мира: своих продаж ещё нет, показываем доли из плана продаж на сегодня
        if (s.sum() <= 0) for (r in w.plan) s[w.models[r.model].brand] += r.plan.sum().toDouble()
        val t = s.sum().coerceAtLeast(1.0)
        return s.indices.map { it to s[it] / t }.sortedByDescending { it.second }
    }

    fun shareByCountry(e: Engine, brand: Int): DoubleArray { val a = DoubleArray(Catalog.nC); val b = DoubleArray(Catalog.nC); for (r in e.w.plan) { val x = e.w.models[r.model].brand; for (c in a.indices) { b[c] += r.plan[c].toDouble(); if (x == brand) a[c] += r.plan[c].toDouble() } }; return DoubleArray(a.size) { if (b[it] > 0) a[it] / b[it] else 0.0 } }

    fun osShare(e: Engine, country: Int = -1, f: (OsVer) -> String): List<Pair<String, Double>> {
        val o = HashMap<String, Double>(); var n = 0.0
        for ((_, l) in e.w.installs) for (i in l) { val x = if (country < 0) i.cnt.sum().toDouble() else i.cnt[country].toDouble(); if (x > 0) { o.merge(f(e.w.vers[i.ver]), x) { a, b -> a + b }; n += x } }
        return o.entries.sortedByDescending { it.value }.map { it.key to it.value / max(1.0, n) }
    }

    /** Почему продажи изменились: главная причина словами. */
    fun why(e: Engine, brand: Int): String {
        val w = e.w
        val s = w.hist["u:$brand"] ?: return "История только начинается: первые выводы появятся завтра."
        if (s.n < 9) return "Мир только начался: выводы появятся через неделю."
        val a = (s.n - 7 until s.n).sumOf { s.v[it].toDouble() }; val from = max(0, s.n - 14); val b = (from until s.n - 7).sumOf { s.v[it].toDouble() } * 7.0 / max(1, s.n - 7 - from)
        val d = if (b > 0) a / b - 1 else 0.0
        val dir = if (d > 0.03) "Продажи выросли на ${Fmt.pct(d, 0)}" else if (d < -0.03) "Продажи упали на ${Fmt.pct(-d, 0)}" else "Продажи держатся ровно"
        val all = w.hist["u"]!!.let { h -> val x = (h.n - 7 until h.n).sumOf { h.v[it].toDouble() }; val y = (max(0, h.n - 14) until h.n - 7).sumOf { h.v[it].toDouble() }; if (y > 0) x / y - 1 else 0.0 }
        val br = w.brands[brand]
        val mine = w.models.filter { it.brand == brand && it.release > w.t - 16 * DAY && it.onSale }.maxByOrNull { it.release }
        val home = Catalog.countryIdx[br.home] ?: 0
        val other = w.models.filter { it.brand != brand && it.onSale && it.release > w.t - 12 * DAY && w.models.any { m -> m.brand == brand && m.onSale && m.price in it.price * 0.7..it.price * 1.4 } }.maxByOrNull { it.sales.last() }
        val hol = Season.holiday(Catalog.countries[home], Season.date(w.t)) ?: Season.holiday(Catalog.countries[2], Season.date(w.t))
        val why = when {
            d > 0.03 && mine != null -> "потому что вышел ${mine.name}"
            kotlin.math.abs(d) > 0.03 && kotlin.math.abs(all) > kotlin.math.abs(d) * 0.55 && all * d > 0 -> if (d > 0) "вместе со всем рынком" + (hol?.let { ": $it" } ?: "") else "вместе со всем рынком: сезон закончился"
            d < -0.03 && br.trust < 68 -> "потому что люди меньше доверяют бренду"
            d < -0.03 && other != null -> "потому что вышел ${other.name}"
            d < -0.03 -> "потому что модели стареют и ждут замены"
            d > 0.03 -> "потому что растёт репутация и цены стали ниже"
            else -> if (all > 0.03) "хотя рынок растёт" else if (all < -0.03) "хотя рынок падает" else "заметных событий не было"
        }
        return "$dir, $why.".replace("ровно, хотя", "ровно, хотя")
    }

    fun survival(e: Engine, m: Model): List<Pair<Double, Double>> = e.batchesOf(m.id).filter { it.sold.sum() > 0 }.map { (e.w.t - it.t) / (365.25 * DAY) to it.active().toDouble() / it.sold.sum() }.sortedBy { it.first }

    fun goneShare(age: Double) = 1 - Genesis.survive(age)
}
