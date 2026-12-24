package ru.smartsim.sim

/** Ручной прогон десяти лет с печатью: Decade <зерно>. */
object Decade {
    @JvmStatic fun main(a: Array<String>) {
        val t = System.nanoTime()
        val e = Engine.create(a[0].toLong())
        val w = e.w
        val from = w.t
        for (y in 1..10) {
            e.advance(from + y * 365 * DAY)
            val q = DoubleArray(w.brands.size) { year(w, it) }
            val avg = w.plan.sumOf { r -> r.plan.sum() * w.models[r.model].price } / w.plan.sumOf { it.plan.sum() }
            val bad = Stats.health(e, { true }).let { it.faulty.toDouble() / it.total }
            println("год $y: ${Fmt.short(q.sum())} парк ${Fmt.short(w.hist["fleet"]!!.last())} цена ${Fmt.price(avg)} моделей ${w.models.count { it.onSale }}/${w.models.size} партий ${w.batches.size} неиспр ${Fmt.pct(bad)} соб ${w.events.size}")
            println("   " + q.indices.sortedByDescending { q[it] }.take(12).joinToString { "${w.brands[it].name} ${Fmt.pct(q[it] / q.sum())} r${w.brands[it].rep.toInt()} s${e.brandSat(it).toInt()} $${w.brands[it].shares.toInt()}" })
        }
        val top = w.models.filter { it.onSale }.sortedByDescending { it.sales.last() }.take(12)
        println("${(System.nanoTime() - t) / 1_000_000_000} с " + top.joinToString { "${it.name} ${Fmt.price(it.price)} п${it.press} ${Fmt.short(it.sales.last())}" })
    }

    /** Продажи бренда за последние 365 дней с учётом прореживания ряда. */
    fun year(w: World, b: Int): Double {
        val h = w.hist["u:$b"] ?: return 0.0
        var s = 0.0
        for (i in h.n - 1 downTo 0) {
            if (h.day[i] <= w.planDay - 365) break
            s += h.v[i] * (if (i > 0) h.day[i] - h.day[i - 1] else 1)
        }
        return s
    }
}
