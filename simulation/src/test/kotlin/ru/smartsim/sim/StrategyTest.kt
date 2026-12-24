package ru.smartsim.sim

import org.junit.Assert.assertTrue
import org.junit.Test

/** Боты ведут одинаковую новую марку год, каждый по-своему. Ни одна тактика не должна быть лучшей во всём. */
object Bots {
    class R(val name: String, val sold: Double, val profit: Double, val stars: Double, val trust: Double) { override fun toString() = "$name: продано ${Fmt.short(sold.toLong())}, прибыль ${Fmt.short(profit.toLong())}, оценка ${"%.2f".format(stars)}, доверие ${trust.toInt()}" }

    fun play(seed: Long, bot: String): R {
        val e = Engine.create(seed); val b = Game.createBrand(e, "Бот", 0xFF2B5BD7, "DE"); val w = e.w; val from = w.t; val r = java.util.Random(seed)
        fun phone(n: Int, idea: Int, price: Double, ads: Int, tested: Int, run: Long) {
            val j = Studio.start(e, b.id, Draft("Бот $n", Studio.auto(w, idea, price), price, attention = if (bot == "хаос") List(5) { r.nextInt(6) } else Studio.ideas[idea].combo, idea = idea, run = run, ads = ads, tested = tested)); e.advance(j.end + 1)
            val x = w.ready.last(); Studio.launch(e, x, Studio.features(e, x.draft).sortedByDescending { it.second }.take(4).map { it.first }, 2)
        }
        fun update(big: Boolean, night: Boolean) {
            val j = Studio.start(e, b.id, UpdateDraft("patch", "Правки", if (big) listOf(0, 1, 2, 3) else listOf(r.nextInt(Catalog.modules.size)), emptyList(), Target(brand = b.id), if (night) 0 else 2, true)); e.advance(j.end + 1)
        }
        for (month in 0 until 12) {
            val t = from + month * 30 * DAY; if (w.t < t) e.advance(t)
            when (bot) {
                "дешёвый" -> if (month % 3 == 0) phone(month, 1, 129.0, 1, 4, 800_000)
                "премиум" -> if (month % 6 == 0) phone(month, 6, 1199.0, 2, 8, 300_000)
                "частые обновления" -> { if (month % 6 == 0) phone(month, 0, 399.0, 1, 6, 500_000); if (month > 0) for (k in 0..3) { update(false, true); e.advance(w.t + 6 * DAY) } }
                else -> { phone(month, r.nextInt(8), 100.0 + r.nextInt(1400), r.nextInt(4), 0, 100_000L + r.nextInt(900_000)); if (r.nextBoolean()) update(true, true); for (m in w.models.filter { it.brand == b.id && it.onSale }) if (r.nextInt(4) == 0) Game.price(e, m, m.price * (0.5 + r.nextDouble())); if (r.nextInt(3) == 0) Control.act(e, Act("off", Target(brand = b.id, percent = 5 + r.nextInt(20)))) }
            }
        }
        e.advance(from + 365 * DAY); T.check(e)
        val ms = w.models.filter { it.brand == b.id }; val a = ms.sumOf { e.active(it.id).toDouble() }.coerceAtLeast(1.0)
        val money = News0.quarter(b, 365).second
        return R(bot, b.money[9], money, ms.sumOf { it.stars * e.active(it.id) } / a, b.trust)
    }
    val names = listOf("дешёвый", "премиум", "частые обновления", "хаос")
    fun compare(seed: Long) {
        val l = names.map { play(seed, it) }; for (x in l) println("зерно $seed $x")
        for (x in l) assertTrue("${x.name} выигрывает во всём: $l", l.any { it.sold > x.sold } || l.any { it.profit > x.profit } || l.any { it.stars > x.stars } || l.any { it.trust > x.trust })
        assertTrue("хаос не должен побеждать: $l", l.last().trust < l.dropLast(1).maxOf { it.trust } && l.last().stars < l.dropLast(1).maxOf { it.stars })
    }
}
class Strategy1Test { @Test fun year() = Bots.compare(1) }
class Strategy2Test { @Test fun year() = Bots.compare(2) }
class Strategy3Test { @Test fun year() = Bots.compare(3) }
