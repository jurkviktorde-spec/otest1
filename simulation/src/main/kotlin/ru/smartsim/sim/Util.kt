package ru.smartsim.sim

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** Детерминированный генератор: одинаковые числа на входе всегда дают одинаковый результат. */
object Rnd {
    fun mix(z0: Long): Long {
        var z = z0 + -0x61c8864680b583ebL
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun h(a: Long, b: Long, c: Long = 0, d: Long = 0): Long = mix(mix(mix(mix(a) xor b) xor (c * 31 + 7)) xor (d * 131 + 13))
    fun u(a: Long, b: Long, c: Long = 0, d: Long = 0): Double = (h(a, b, c, d) ushr 11) * (1.0 / (1L shl 53))
    fun int(n: Int, a: Long, b: Long, c: Long = 0, d: Long = 0): Int = (u(a, b, c, d) * n).toInt().coerceIn(0, maxOf(0, n - 1))

    /** Округление со случайной дробной частью: сумма в среднем не теряется. */
    fun round(x: Double, a: Long, b: Long, c: Long = 0, d: Long = 0): Long = if (x <= 0) 0 else floor(x + u(a, b, c, d)).toLong()
}

/** Разложить целое [total] по весам так, чтобы сумма сошлась точно. */
fun spread(total: Long, w: DoubleArray): LongArray {
    val out = LongArray(w.size)
    val s = w.sum()
    if (total <= 0 || s <= 0) return out
    var left = total
    var acc = 0.0
    var given = 0L
    for (i in w.indices) {
        acc += w[i]
        val upTo = if (i == w.lastIndex) total else floor(total * (acc / s) + 1e-9).toLong().coerceIn(given, total)
        out[i] = upTo - given
        given = upTo
        left -= out[i]
    }
    if (left > 0) out[w.indices.maxBy { w[it] }] += left
    return out
}

const val SEC = 1000L
const val MIN = 60_000L
const val HOUR = 3_600_000L
const val DAY = 86_400_000L

private val ru = Locale.forLanguageTag("ru")

object Fmt {
    fun num(v: Double, digits: Int = 1): String {
        val s = String.format(Locale.ROOT, "%.${digits}f", v).replace('.', ',')
        return if (digits > 0) s.trimEnd('0').trimEnd(',') else s
    }

    fun grouped(v: Long): String {
        val s = abs(v).toString()
        val b = StringBuilder()
        s.forEachIndexed { i, c -> if (i > 0 && (s.length - i) % 3 == 0) b.append('\u00A0'); b.append(c) }
        return (if (v < 0) "−" else "") + b
    }

    /** 1,24 млрд, 8,4 млн, 41 тыс. */
    fun short(v: Double): String {
        val a = abs(v)
        val sign = if (v < 0) "−" else ""
        fun d(x: Double) = if (x >= 100) 0 else if (x >= 10) 1 else 2
        return sign + when {
            a >= 999.5e9 -> num(a / 1e12, d(a / 1e12)) + " трлн"
            a >= 999.5e6 -> num(a / 1e9, d(a / 1e9)) + " млрд"
            a >= 999.5e3 -> num(a / 1e6, d(a / 1e6)) + " млн"
            a >= 10e3 -> num(a / 1e3, if (a >= 100e3) 0 else 1) + " тыс."
            else -> grouped(a.toLong())
        }.replace(' ', '\u00A0')
    }

    fun short(v: Long) = short(v.toDouble())
    fun money(v: Double): String = (if (v < 0) "−$" else "$") + short(abs(v))
    fun price(v: Double): String = "$" + grouped(Math.round(v))
    fun pct(v: Double, digits: Int = 1): String = num(v * 100, digits) + "%"
    fun signPct(v: Double, digits: Int = 1): String = (if (v >= 0) "+" else "−") + num(abs(v) * 100, digits) + "%"

    fun plural(n: Long, one: String, few: String, many: String): String {
        val a = abs(n) % 100
        val b = a % 10
        return if (a in 11..19) many else if (b == 1L) one else if (b in 2..4) few else many
    }

    fun dur(ms: Long): String {
        val s = maxOf(0, ms) / 1000
        return when {
            s < 60 -> "$s с"
            s < 3600 -> "${s / 60} мин" + if (s % 60 > 0 && s < 600) " ${s % 60} с" else ""
            s < 86400 -> "${s / 3600} ч" + if (s % 3600 / 60 > 0) " ${s % 3600 / 60} мин" else ""
            else -> "${s / 86400} ${plural(s / 86400, "день", "дня", "дней")}"
        }
    }

    val months = listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")
    val monthsNom = listOf("январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь")
    fun lower(s: String) = s.lowercase(ru)
    fun cap(s: String) = s.replaceFirstChar { it.titlecase(ru) }
    fun roman(n: Int): String {
        val v = intArrayOf(50, 40, 10, 9, 5, 4, 1)
        val r = arrayOf("L", "XL", "X", "IX", "V", "IV", "I")
        var x = n
        val b = StringBuilder()
        for (i in v.indices) while (x >= v[i]) { b.append(r[i]); x -= v[i] }
        return b.toString()
    }
}
