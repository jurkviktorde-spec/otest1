package ru.smartsim.sim

import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Создание стартового мира на 1 октября 2026 года из файлов данных. */
internal object Genesis {
    private val C get() = Catalog

    /** Итеративная подгонка таблицы под суммы строк и столбцов. */
    fun fit(m: Array<DoubleArray>, rows: DoubleArray, cols: DoubleArray, iter: Int = 60) {
        repeat(iter) {
            for (i in m.indices) { val s = m[i].sum(); if (s > 0) { val k = rows[i] / s; for (j in m[i].indices) m[i][j] *= k } }
            for (j in cols.indices) { var s = 0.0; for (i in m.indices) s += m[i][j]; if (s > 0) { val k = cols[j] / s; for (i in m.indices) m[i][j] *= k } }
        }
        for (i in m.indices) { val s = m[i].sum(); if (s > 0) { val k = rows[i] / s; for (j in m[i].indices) m[i][j] *= k } }
    }

    fun survive(ageYears: Double): Double = exp(-(max(0.0, ageYears) / Bal.d("retireScaleYears")).pow(Bal.d("retireShape")))

    fun create(seed: Long): World {
        val t0 = Bal.date("worldStart")
        val w = World(seed, t0, t0)
        w.dram = Bal.d("dramIndexStart"); w.nand = Bal.d("nandIndexStart")
        val nC = C.nC
        val seedShare = Array(C.brands.size) { b ->
            val info = C.brands[b]
            DoubleArray(nC) { c ->
                val x = C.countries[c]
                val listed = x.shares[info.id] ?: 0.0
                val floor = when { info.id == "other" -> 1.4; info.country == x.code -> 1.2; info.id == "huawei" && "nohuawei" in x.flags -> 0.0; else -> 0.03 }
                max(listed, floor)
            }
        }
        val shipC = DoubleArray(nC) { C.countries[it].yearly }
        val shipB = DoubleArray(C.brands.size) { C.brands[it].q3 }
        val q3 = shipB.sum()
        shipC.sum().let { s -> for (i in shipC.indices) shipC[i] *= q3 / s }
        val ship = Array(C.brands.size) { b -> DoubleArray(nC) { c -> seedShare[b][c] * shipC[c] / 100 } }
        fit(ship, shipB, shipC)
        val actC = DoubleArray(nC) { C.countries[it].active }
        val actB = DoubleArray(C.brands.size) { C.brands[it].active }
        actC.sum().let { s -> for (i in actC.indices) actC[i] *= actB.sum() / s }
        val act = Array(C.brands.size) { b -> DoubleArray(nC) { c -> max(seedShare[b][c], 0.05) * actC[c] / 100 } }
        fit(act, actB, actC)

        // Бренды
        C.brands.forEachIndexed { i, b ->
            w.brands += Brand(
                i, b.id, b.name, b.color, b.group, b.country, b.family, b.shells.values.lastOrNull()?.substringBeforeLast(' ') ?: "Android", b.style, b.strength, b.founded, b.support,
                b.rep, b.loyalty, b.exited, b.chips,
            ).also { x ->
                x.base = ship[i].map { v -> v / q3 }.toDoubleArray()
                x.pull = DoubleArray(nC) { 1.0 }
                val per = max(2000.0, b.q3 * 1e6 / 90 * 1.45 / b.factories.size)
                b.factories.forEachIndexed { k, f -> x.factories += Factory(f, k == 0 || f.startsWith(b.name), (per * (if (k == 0) 1.25 else 0.9)).toLong(), 0.35 + 0.5 * Rnd.u(seed, 11, i.toLong(), k.toLong()), if (k == 0) 0.0 else 1.5) }
                x.look = ShellStyle(wall = i % 8, icon = i % 5, accent = b.color, font = i % 4, clock = i % 4, panel = i % 3)
                x.trust = 60 + b.rep * 0.3
            }
        }
        versions(w, t0)
        models(w, t0, act)
        installs(w, t0)
        Goals.fill(w)
        // Линейки, у которых дата следующего выпуска ещё впереди
        w.demandK = 1.0
        w.baseFleet = w.batches.sumOf { it.act.sum() }
        w.batches.forEach { it.actSum = -1 }
        w.settings = Settings()
        return w
    }

    private fun versions(w: World, t0: Long) {
        C.brands.forEachIndexed { bi, b ->
            for (o in C.os.filter { it.family == b.family }) {
                if (o.date > t0 + 5 * 365 * DAY) continue
                val name = b.shells[o.major] ?: "Android ${o.major}"
                val lag = if (b.family != "android") 0.0 else (when (b.id) { "google" -> 0.0; "samsung" -> 25.0; "xiaomi", "oppo", "oneplus", "vivo" -> 60.0; "nothing", "motorola", "honor", "realme" -> 100.0; else -> 170.0 })
                val u = { k: Long -> (Rnd.u(77, bi.toLong(), o.major.toLong(), k) - 0.5) * 9 }
                val q = o.quality + (b.rep - 66) * 0.12
                w.vers += OsVer(w.vers.size, bi, b.family, o.major, 0, name, o.date + (lag * DAY).toLong(), o.weight, (q + 2 + u(1)).coerceIn(30.0, 97.0), (q + u(2)).coerceIn(30.0, 97.0), (q - 2 + u(3)).coerceIn(30.0, 97.0), (q + u(4)).coerceIn(30.0, 97.0), (q + 1 + u(5)).coerceIn(30.0, 97.0),
                    press = (q + u(6) * .5).toInt().coerceIn(40, 95), start = true)
            }
        }
        for (b in w.brands) b.lastMajor = w.vers.filter { it.brand == b.id && it.t <= t0 }.maxOfOrNull { it.major } ?: 0
    }

    private fun models(w: World, t0: Long, act: Array<DoubleArray>) {
        val nC = C.nC
        val yr = 365.25 * DAY
        val byBrand = C.models.groupBy { it.brand }
        C.brands.forEachIndexed { bi, b ->
            val seeds = byBrand[b.id].orEmpty()
            val cat = seeds.filter { !it.old }
            val target = b.active * 1e6
            // Доля «сырых» годовых продаж, которая даёт настоящие поставки бренда
            val dec = Bal.d("offerDecayPerYear")
            fun raw(m: ModelSeed, from: Long, to: Long): Double {
                val a = max(0.0, (from - m.date) / yr); val z = min((if (b.id == "apple") 3.2 else 2.2), (to - m.date) / yr)
                return if (z <= a) 0.0 else m.weight * (exp(-dec * a) - exp(-dec * z)) / dec
            }
            val lastYear = cat.sumOf { raw(it, t0 - yr.toLong(), t0) }
            val scale = if (lastYear > 0) (b.q3 * 2 + b.q3prev * 2) * 1.02 / lastYear else 0.0
            val rows = ArrayList<Triple<Model, Long, DoubleArray>>()
            val sold = ArrayList<Pair<Model, List<Pair<Long, Double>>>>()
            var catAct = 0.0
            for (m in cat) {
                val model = add(w, bi, m)
                val parts = ArrayList<Pair<Long, Double>>()
                if (m.date < t0) {
                    var q = m.date
                    while (q < t0) {
                        val e = min(t0, q + (yr / 4).toLong())
                        val growth = if (e < t0 - 1.2 * yr) (b.q3prev / max(0.05, b.q3)).coerceIn(0.8, 1.5) else 1.0
                        val u = raw(m, q, e) * scale * growth * 1e6
                        if (u > 50) { parts += (q + (e - q) / 2) to u; catAct += u * survive((t0 - q - (e - q) / 2) / yr) }
                        q = e
                    }
                }
                sold += model to parts
            }
            val shrink = if (catAct > target * 0.9) target * 0.9 / catAct else 1.0
            val rest = target - catAct * shrink
            val pr = act[bi].sum()
            for ((model, parts) in sold) {
                val cw = DoubleArray(nC) { c -> act[bi][c] / pr * Market.fitPrice(model.price0, C.countries[c]) }
                parts.forEach { (t, u) -> batch(w, model, t, u * shrink, t0, cw) }
                rows.size
            }
            val olds = seeds.filter { it.old }
            for (m in olds) {
                val model = add(w, bi, m)
                val a = rest * m.oldShare / olds.sumOf { it.oldShare }
                val cw = DoubleArray(nC) { c -> act[bi][c] / pr * Market.fitPrice(model.price0, C.countries[c]).pow(0.6) }
                for ((k, sh) in listOf(-0.75 to 0.22, -0.25 to 0.3, 0.3 to 0.28, 0.8 to 0.2)) {
                    val t = min(t0 - (0.6 * yr).toLong(), m.date + (k * yr).toLong())
                    val s = survive((t0 - t) / yr)
                    batch(w, model, t, a * sh / s, t0, cw)
                }
            }
        }
    }

    fun add(w: World, bi: Int, m: ModelSeed): Model {
        val t0 = Bal.date("worldStart")
        val life = if (m.brand == "apple") Bal.d("saleLifeMonthsApple") else Bal.d("saleLifeMonths")
        val end = m.date + (life * 30.4 * DAY).toLong()
        val x = Model(w.models.size, bi, m.line, m.name, m.spec, m.date, m.price, now(m, t0), m.weight, m.src, old = m.old, onSale = false, endSale = end)
        x.fT = t0
        x.priceLog += PricePoint(m.date, m.price)
        val sup = C.brands[bi].support.toDouble() * (if (m.price < 250) 0.55 else if (m.price < 500) 0.8 else 1.0) + 1.2
        x.support = m.date + (sup * 365 * DAY).toLong()
        w.models += x
        return x
    }

    /** Цена на старте мира: старые модели уже подешевели. */
    private fun now(m: ModelSeed, t0: Long): Double {
        val y = max(0.0, (t0 - m.date) / (365.25 * DAY))
        val k = if (m.brand == "apple") 1 - 0.09 * y else exp(-0.2 * y)
        return Evaluator.nice(m.price * k.coerceAtLeast(0.45))
    }

    private fun batch(w: World, m: Model, t: Long, units: Double, t0: Long, cw: DoubleArray) {
        val sold = spread(units.toLong(), cw)
        val s = survive((t0 - t) / (365.25 * DAY))
        val fac = Rnd.int(w.brands[m.brand].factories.size, w.seed, 5, m.id.toLong(), t / DAY)
        val b = Batch(m.id, t, fac, sold, LongArray(sold.size) { (sold[it] * s).toLong() })
        w.batches += b
        m.soldBefore += units.toLong(); m.made += sold.sum()
    }

    /** Какая версия стоит на каждой модели: подгонка под общие доли версий Android и iOS. */
    private fun installs(w: World, t0: Long) {
        val nC = C.nC
        val actM = LongArray(w.models.size)
        val cAct = arrayOfNulls<LongArray>(w.models.size)
        for (b in w.batches) { val a = cAct[b.model] ?: LongArray(nC).also { cAct[b.model] = it }; for (c in 0 until nC) a[c] += b.act[c]; actM[b.model] += b.act.sum() }
        for (fam in listOf("android", "ios", "harmony")) {
            val vs = C.os.filter { it.family == fam }
            val ms = w.models.filter { w.brands[it.brand].family == fam && actM[it.id] > 0 }
            val tot = ms.sumOf { actM[it.id].toDouble() }
            val m = Array(ms.size) { i ->
                val x = ms[i]
                val b = w.brands[x.brand]
                val years = ((x.support - x.release) / (365.0 * DAY)).toInt()
                val born = vs.lastOrNull { it.date <= x.release + 40 * DAY }?.major ?: vs.first().major
                val iBorn = vs.indexOfFirst { it.major == born }
                val avail = w.vers.filter { it.brand == b.id && it.t <= t0 }.maxOfOrNull { it.major } ?: born
                val iMax = min(vs.indexOfFirst { it.major == avail }.coerceAtLeast(iBorn), iBorn + max(0, years - 1))
                DoubleArray(vs.size) { v -> if (v < iBorn || v > iMax) 0.0 else (if (v == iMax) 0.5 else 0.5.pow(iMax - v) * 0.4) * actM[x.id] }.also { r -> if (r.sum() == 0.0) r[iBorn] = actM[x.id].toDouble() }
            }
            fit(m, DoubleArray(ms.size) { actM[ms[it].id].toDouble() }, vs.map { it.share / vs.sumOf { s -> s.share } * tot }.toDoubleArray(), 80)
            ms.forEachIndexed { i, x ->
                val list = mutableListOf<Inst>()
                val a = cAct[x.id]!!
                val ids = vs.indices.filter { m[i][it] > 0 }
                val cnt = Array(ids.size) { LongArray(nC) }
                for (c in 0 until nC) { val p = spread(a[c], DoubleArray(ids.size) { m[i][ids[it]] }); for (k in ids.indices) cnt[k][c] = p[k] }
                ids.forEachIndexed { k, vi -> list += Inst(w.vers.first { it.brand == x.brand && it.major == vs[vi].major }.id, cnt[k]) }
                w.installs[x.id] = list
            }
        }
        for (x in w.models) {
            val b = w.brands[x.brand]
            x.verAtSale = w.vers.filter { it.brand == b.id && it.t <= max(t0, x.release) }.maxByOrNull { it.major }?.id ?: w.vers.first { it.brand == b.id }.id
            if (x.release < t0 && !x.old) {
                // Старые модели уже получили оценки: восстанавливаем их из характеристик
                x.fresh = 0.6
            }
            if (t0 > x.support) x.fresh = 0.0
        }
    }

    fun year(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneOffset.UTC).year
}
