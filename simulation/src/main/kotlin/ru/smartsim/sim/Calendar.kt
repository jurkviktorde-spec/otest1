package ru.smartsim.sim

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.exp

/** Сезоны, праздники и суточный ритм стран. */
object Season {
    /** Лунный Новый год и Дивали по годам: день года. Для далёких лет берётся цикл 19 лет. */
    private val lunar = mapOf(2026 to 48, 2027 to 37, 2028 to 26, 2029 to 44, 2030 to 34, 2031 to 23, 2032 to 42, 2033 to 31, 2034 to 50, 2035 to 39, 2036 to 28, 2037 to 46, 2038 to 35, 2039 to 24, 2040 to 43, 2041 to 32, 2042 to 22, 2043 to 41, 2044 to 30)
    private val diwali = mapOf(2026 to 312, 2027 to 302, 2028 to 291, 2029 to 309, 2030 to 299, 2031 to 318, 2032 to 307, 2033 to 295, 2034 to 313, 2035 to 303, 2036 to 292, 2037 to 311, 2038 to 300, 2039 to 319, 2040 to 309, 2041 to 298, 2042 to 316, 2043 to 305, 2044 to 294)
    private fun table(m: Map<Int, Int>, y: Int): Int = m[y] ?: m[2026 + (y - 2026).mod(19)] ?: 300
    /** Ид аль-Фитр: лунный календарь сдвигается примерно на 10,875 дня в год. */
    private fun eid(y: Int): Int { val d = 79.0 - (y - 2026) * 10.875; return (((d % 354.4) + 354.4) % 354.4).toInt() + 1 }

    fun date(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(ZoneOffset.UTC).toLocalDate()
    private fun bump(day: Int, at: Int, w: Double, h: Double): Double { var d = abs(day - at).toDouble(); if (d > 183) d = 365 - d; return h * exp(-(d * d) / (2 * w * w)) }

    fun factor(c: Country, d: LocalDate): Double {
        val y = d.dayOfYear
        var f = 0.95
        val leap = if (d.isLeapYear) 1 else 0
        f += bump(y, 355 + leap, 9.0, if (c.region in setOf("Европа", "Америка", "Океания", "Латинская Америка")) 0.75 else 0.22)
        val th = LocalDate.of(d.year, 11, 1).let { n -> n.plusDays(((DayOfWeek.THURSDAY.value - n.dayOfWeek.value + 7) % 7).toLong() + 22) }.dayOfYear
        f += bump(y, th, 2.4, if (c.code in setOf("CN", "KR", "IR")) 0.1 else 1.0)
        if (c.code == "CN") { f += bump(y, 315, 4.5, 1.2) + bump(y, 169, 5.0, 0.8) }
        if (c.code == "KR" || c.code == "VN" || c.code == "MY") f += bump(y, 315, 1.6, 0.7)
        if ("lunar" in c.flags || c.code == "CN") f += bump(y, table(lunar, d.year) - 9, 6.0, 0.35) - bump(y, table(lunar, d.year), 3.0, 0.4)
        if ("diwali" in c.flags) f += bump(y, table(diwali, d.year) - 6, 9.0, 0.95) + bump(y, 219, 5.0, 0.35)
        if ("ramadan" in c.flags) f += bump(y, eid(d.year) - 5, 7.0, 0.55)
        if (c.region == "Европа" || c.region == "Америка") f += bump(y, 244, 8.0, 0.14)
        f += when (d.dayOfWeek) { DayOfWeek.SATURDAY -> 0.16; DayOfWeek.SUNDAY -> 0.09; DayOfWeek.FRIDAY -> 0.06; DayOfWeek.TUESDAY -> -0.08; else -> -0.04 }
        return maxOf(0.35, f)
    }

    fun holiday(c: Country, d: LocalDate): String? {
        val y = d.dayOfYear
        return when {
            c.code == "CN" && abs(y - 315) <= 4 -> "Распродажа 11.11"
            c.code == "CN" && abs(y - 169) <= 4 -> "Распродажа 618"
            "diwali" in c.flags && abs(y - table(diwali, d.year)) <= 8 -> "Дивали"
            "ramadan" in c.flags && y in eid(d.year) - 9..eid(d.year) + 2 -> "Ид аль-Фитр"
            ("lunar" in c.flags || c.code == "CN") && y in table(lunar, d.year) - 12..table(lunar, d.year) + 3 -> "Лунный Новый год"
            d.monthValue == 11 && d.dayOfMonth in 22..30 && c.code !in setOf("CN", "IR") -> "Чёрная пятница"
            d.monthValue == 12 && d.dayOfMonth in 10..31 -> "Новогодние покупки"
            else -> null
        }
    }

    /** Относительная активность покупателей по местным часам. */
    private val hourly = doubleArrayOf(.22, .12, .07, .05, .05, .08, .18, .38, .65, .95, 1.25, 1.45, 1.6, 1.5, 1.4, 1.4, 1.5, 1.65, 1.8, 1.9, 1.85, 1.5, .95, .5)
    private val cum = DoubleArray(25).also { for (i in 0..23) it[i + 1] = it[i] + hourly[i]; val s = it[24]; for (i in it.indices) it[i] /= s }
    private fun part(h: Double): Double { val k = Math.floor(h / 24); val x = h - k * 24; val i = x.toInt().coerceIn(0, 23); return k + cum[i] + (cum[i + 1] - cum[i]) * (x - i) }

    fun offsetMs(c: Country, t: Long): Long = c.zone.rules.getOffset(Instant.ofEpochMilli(t)).totalSeconds * 1000L

    /** Какая часть дневных продаж страны уже случилась между началом суток UTC и моментом t. */
    fun progress(offMs: Long, dayStart: Long, t: Long): Double {
        if (t <= dayStart) return 0.0
        if (t >= dayStart + DAY) return 1.0
        val a = offMs.toDouble() / HOUR
        return (part(a + (t - dayStart).toDouble() / HOUR) - part(a)).coerceIn(0.0, 1.0)
    }
    fun intensity(offMs: Long, t: Long): Double = hourly[(((t + offMs) % DAY + DAY) % DAY / HOUR).toInt()]
}
