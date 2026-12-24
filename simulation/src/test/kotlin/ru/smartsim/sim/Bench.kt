package ru.smartsim.sim

/** Замер скорости досчёта: запускается вручную. */
object Bench {
    @JvmStatic fun main(a: Array<String>) {
        val e = Engine.create(3)
        Game.takeBrand(e, 0)
        e.advance(e.w.t + 40 * DAY)
        val n = a.firstOrNull()?.toInt() ?: 10
        val t = System.nanoTime()
        e.advance(e.w.t + n * 30L * DAY)
        println("месяц: ${(System.nanoTime() - t) / 1_000_000 / n} мс")
    }
}
