package ru.smartsim.sim

import org.junit.Assert.assertTrue
import org.junit.Test

/** Десять лет без игрока. Двадцать зёрен разбиты на классы, чтобы идти параллельно. */
object Long10 {
    fun run(seeds: LongRange) {
        for (s in seeds) {
            val e = Engine.create(s); val w = e.w; val from = w.t; val price0 = price(w)
            for (y in 1..10) {
                e.advance(from + y * 365 * DAY)
                val q = DoubleArray(w.brands.size) { Decade.year(w, it) }; val sum = q.sum(); val top = q.max() / sum
                val tag = "зерно $s, год $y"
                assertTrue("$tag: продажи $sum", sum in 7.5e8..1.6e9)
                assertTrue("$tag: лидер $top", top < 0.45)
                assertTrue("$tag: живых брендов мало", q.count { it > sum * 0.005 } >= 10)
                assertTrue("$tag: парк", w.hist["fleet"]!!.last() in 6.3e9..9.0e9)
                val p = price(w); assertTrue("$tag: цена $p", p / price0 in 0.6..1.7)
                val f = Stats.health(e, { true }).let { it.faulty.toDouble() / it.total }; assertTrue("$tag: неисправных $f", f in 0.04..0.25)
            }
            T.check(e)
            assertTrue("новых моделей мало", w.models.size > 1000)
            assertTrue(w.vers.maxOf { if (it.family == "android") it.major else 0 } >= 26)
            println("зерно $s: ${w.brands.sortedByDescending { Decade.year(w, it.id) }.take(4).joinToString { it.name }}, размер сохранения ${SaveCodec.encode(w).size / 1024} КБ")
        }
    }
    private fun price(w: World) = w.plan.sumOf { r -> r.plan.sum() * w.models[r.model].price } / w.plan.sumOf { it.plan.sum() }
}
class Long1Test { @Test fun decade() = Long10.run(1L..5L) }
class Long2Test { @Test fun decade() = Long10.run(6L..10L) }
class Long3Test { @Test fun decade() = Long10.run(11L..15L) }
class Long4Test { @Test fun decade() = Long10.run(16L..20L) }
