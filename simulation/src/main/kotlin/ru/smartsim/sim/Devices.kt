package ru.smartsim.sim

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Отдельный телефон. Он не хранится, а вычисляется по номеру: модель, страна и порядковый номер продажи.
 * Доли неисправных, версий и списанных берутся из групп, поэтому отдельные телефоны им не противоречат.
 */
class Device(
    val key: String, val model: Int, val country: Int, val n: Long, val batch: Batch, val city: String, val lat: Double, val lon: Double, val owner: String, val serial: String,
    val bought: Long, val months: Int, val health: Int, val charge: Int, val used: Double, val temp: Int, val faults: List<Int>, val off: Boolean, val locked: Boolean, val rebooting: Boolean,
    val alive: Boolean, val sat: Int, val color: Int, val second: Boolean, val cycles: Int,
)

object Devices {
    fun keyOf(model: Int, c: Int, n: Long) = "$model.$c.$n"

    fun byKey(e: Engine, key: String, t: Long = e.w.t): Device? {
        val p = key.split('.')
        if (p.size != 3) return null
        return of(e, p[0].toIntOrNull() ?: return null, p[1].toInt(), p[2].toLong(), t)
    }

    fun pick(e: Engine, m: Model, c: Int, u: Double, t: Long = e.w.t): Device? {
        val sold = e.batchesOf(m.id).sumOf { it.sold[c] }
        if (sold <= 0) return null
        for (k in 0..11) {
            val n = (((u + k * 0.6180339887) % 1.0) * sold).toLong().coerceIn(0, sold - 1)
            val d = of(e, m.id, c, n, t) ?: continue
            if (d.alive) return d
        }
        return null
    }

    fun of(e: Engine, model: Int, c: Int, n: Long, t: Long = e.w.t): Device? {
        val w = e.w
        val m = w.models.getOrNull(model) ?: return null
        val co = Catalog.countries[c]
        var left = n
        var b: Batch? = null
        for (x in e.batchesOf(model)) { if (left < x.sold[c]) { b = x; break }; left -= x.sold[c] }
        if (b == null) return null
        val h = Rnd.h(w.seed, model * 1000L + c, n)
        fun u(k: Long) = Rnd.u(h, k)
        val key = keyOf(model, c, n)
        val own = w.own[key]
        val alive = u(1) < b.act[c].toDouble() / max(1L, b.sold[c]) || own?.fav == true
        val wt = DoubleArray(co.cities.size) { co.cities[it].w }
        val city = co.cities[Press.weighted(wt, u(2))]
        val a = u(3) * 6.2831; val r = Math.pow(u(4), 1.6) * (0.25 + 0.06 * Math.sqrt(city.w))
        val span = (if (m.byPlayer) 15 else 40) * DAY
        val bought = max(m.release, min(b.t + ((u(5) - 0.5) * 2 * span).toLong(), t - 30 * MIN))
        val years = max(0.0, (t - bought) / (365.25 * DAY))
        val use = 0.6 + u(6) * 0.9
        val bat = m.spec.comp(m.spec.battery)
        val cyc = years * 365 * use * min(1.0, 4300.0 / m.spec.mah) * 0.92
        val hot = 1 + max(0.0, co.temp - 18) * 0.018 + m.spec.watt / 420.0
        val swapped = own?.swapped == true || years > 2.5 && u(7) < 0.16
        val health = if (swapped) 99 else (100 - 20 * Math.pow(cyc / bat.b * hot, 0.9) - years * 1.1).toInt().coerceIn(48, 100)
        val local = ((t + Season.offsetMs(co, t)) % DAY + DAY) % DAY / HOUR.toDouble()
        val limit = if (own?.limits?.contains(Lim.CHARGE) == true || u(8) < m.limits[Lim.CHARGE]) 0.8 else 1.0
        val plug = 21.0 + u(9) * 4 // время, когда ставит на зарядку
        val since = ((local - (plug - 22.5 + 8.5)) % 24 + 24) % 24
        val drainK = 100.0 / max(6.0, e.eval(m).hours * 1.55 * health / 100) * use
        var ch = if (since > 15.5) min(limit * 100, 20 + (since - 15.5) * 28) else limit * 100 - since * drainK
        if (ch < 4) ch = 14 + ((since * 13 + u(10) * 60) % 70)
        val act = max(1.0, e.active(model).toDouble())
        val faults = ArrayList<Int>(2)
        val healT = own?.healT ?: 0
        for (f in 0 until NF) {
            val share = Faults.stock(m, f, t) / act * skew(e, m, f, b, c, act)
            if (share <= 0) continue
            val phase = (u(100L + f) + Faults.cum(m, f, t) / act) % 1.0
            if (phase < min(0.97, share)) {
                val healed = own != null && f in own.healed && (t - healT) < Catalog.faults[f].hours.let { if (Catalog.faults[f].hw) 24 * 400.0 else max(6.0, it * 4) } * HOUR
                if (!healed) faults += f
            }
        }
        faults.sortByDescending { Catalog.faults[it].severity }
        while (faults.size > 3) faults.removeAt(faults.lastIndex)
        val dead = faults.any { Catalog.faults[it].fx == "dead" }
        val offG = m.offAt(c) > 0 && u(11) < m.offAt(c)
        val off = when (own?.off) { 1 -> true; -1 -> false; else -> offG } || dead
        val locked = own?.locked == true || u(12) < m.limits[Lim.LOCK]
        val boot = own != null && own.bootAt > 0 && t - own.bootAt < 55_000
        val live = Faults.live(e, m)
        val temp = (co.temp * 0.3 + 19 + live.heat * 0.13 * (if (local in 9.0..23.0) 1.0 else 0.4) + if (faults.any { Catalog.faults[it].fx == "hot" }) 13 else 0).toInt()
        val used = min(1.0, (0.24 + years * 0.17 + u(13) * 0.34) * Math.pow(170.0 / m.spec.storage, 0.4)).let { if (faults.any { f -> Catalog.faults[f].fx == "full" }) 0.995 else min(it, 0.97) }
        val sat = (m.sat + (u(14) - 0.5) * 30 - faults.sumOf { Catalog.faults[it].severity } * 3.2 - (if (off) 45 else 0) - (100 - health) * 0.25).toInt().coerceIn(1, 100)
        return Device(
            key, model, c, n, b, city.name, city.lat + Math.sin(a) * r, city.lon + Math.cos(a) * r, Press.person(h), serial(m, h), bought, (years * 12).toInt(), health, if (dead) 0 else ch.toInt().coerceIn(1, 100), used, temp,
            faults, off, locked, boot, alive, sat, (u(15) * max(1, m.spec.colors.size)).toInt().coerceAtMost(m.spec.colors.lastIndex.coerceAtLeast(0)), years > 2 && u(16) < Bal.d("secondHandShare") * 1.5, cyc.toInt(),
        )
    }

    /** Старые партии и жаркие страны ломаются чаще, но в среднем по модели выходит та же доля. */
    private fun skew(e: Engine, m: Model, f: Int, b: Batch, c: Int, act: Double): Double {
        val i = Catalog.faults[f]
        val d = e.w.defects.firstOrNull { it.model == m.id && it.fault == f && it.fixed < 1 }
        if (d != null) { val s = e.defectShare(d); if (s > 0) { val ds = d.perYear * (1 - d.fixed) * s; val all = m.fRate[f] / act * 365250.0; val part = (ds / max(1e-9, all)).coerceIn(0.0, 1.0); return if (b.defect == d.id) (1 - part) + part / s else 1 - part } }
        if (!i.hw) return 1.0
        val mean = Faults.ages(e, m, e.w.t).meanYears
        val age = (e.w.t - b.t) / (365.25 * DAY)
        return exp(((age - mean) * 0.16 * (i.wear - 1)).coerceIn(-1.2, 1.2)).coerceAtMost(2.2)
    }

    private fun serial(m: Model, h: Long): String { val a = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ"; val b = StringBuilder("R"); var x = h ushr 1; repeat(9) { b.append(a[(x % a.length).toInt()]); x /= a.length }; return b.insert(4, '-').toString() }

    /** Версия ОС: кто-то ставит обновления первым, кто-то последним. */
    fun verOf(e: Engine, d: Device): Int {
        e.w.own[d.key]?.let { if (it.ver >= 0) return it.ver }
        val l = e.w.installs[d.model].orEmpty().filter { it.cnt[d.country] > 0 }.sortedByDescending { e.w.vers[it.ver].let { v -> v.major * 100 + v.minor } }
        if (l.isEmpty()) return e.w.models[d.model].verAtSale
        val u = Rnd.u(Rnd.h(e.w.seed, d.model * 1000L + d.country, d.n), 77)
        val tot = l.sumOf { it.cnt[d.country] }.toDouble()
        var x = u * tot
        for (i in l) { x -= i.cnt[d.country]; if (x <= 0) return i.ver }
        return l.last().ver
    }

    /** История: поломки по накопленной частоте, обновления и личные действия. */
    fun history(e: Engine, d: Device): List<LogLine> {
        val m = e.w.models[d.model]
        val out = ArrayList<LogLine>()
        out += LogLine(d.bought, "Куплен новым: ${d.city}")
        val h = Rnd.h(e.w.seed, d.model * 1000L + d.country, d.n)
        val act = max(1.0, e.active(d.model).toDouble())
        val now = e.w.t
        for (f in Catalog.faults) {
            val now0 = Rnd.u(h, 100L + f.i) + Faults.cum(m, f.i, now) / act
            val since = now0 % 1.0 / max(1e-12, m.fRate[f.i] / act) * DAY
            val rate = m.fRate[f.i] / act * 365.25
            if (rate <= 0) continue
            val start = now - since.toLong()
            if (d.faults.contains(f.i)) out += LogLine(max(d.bought + HOUR, now - min(since, f.hours * 3 * HOUR).toLong()), "Началось: ${Fmt.lower(f.name)}")
            else if (start > d.bought && since < 900.0 * DAY && f.severity >= 3) {
                out += LogLine(start, "${f.name}. " + if (f.hw) "Сдан в ремонт" else if ("reboot" in f.fixes) "Помогла перезагрузка" else "Прошло после обновления")
                if (f.hw) out += LogLine(min(now, start + (f.hours * HOUR * 1.2).toLong()), "Вернулся из ремонта")
            }
        }
        if (d.second) out += LogLine(d.bought + (now - d.bought) / 2, "Продан второму владельцу")
        for (i in e.w.installs[d.model].orEmpty()) { val v = e.w.vers[i.ver]; if (v.t in d.bought..now && !Software.older(e.w.vers[verOf(e, d)], v)) out += LogLine(min(now, v.t + (Rnd.u(h, 500L + v.id) * 40 * DAY).toLong()), "Обновлён до ${v.shell}") }
        e.w.own[d.key]?.log?.let { out += it }
        return out.filter { it.t <= now }.sortedByDescending { it.t }.take(40)
    }

    /** Телефоны рядом с точкой карты для самого крупного масштаба. */
    fun around(e: Engine, t: Target, country: Int, count: Int, salt: Long): List<Device> {
        val ms = e.w.models.filter { (t.model < 0 || t.model == it.id) && (t.brand < 0 || t.brand == it.brand) && e.activeC(it.id, country) > 0 }
        if (ms.isEmpty()) return emptyList()
        val wt = DoubleArray(ms.size) { e.activeC(ms[it].id, country).toDouble() * (if (t.faulty || t.badBattery) 1.0 else Software.share(e, ms[it], t.copy(percent = 100, beta = false), country)) }
        if (wt.sum() <= 0) return emptyList()
        val out = ArrayList<Device>(count)
        val seen = HashSet<String>()
        var k = 0
        val lim = if (t.faulty || t.badBattery || t.ver >= 0 || t.minAge > 0 || t.maxAge > 0) count * 60 else count * 3
        while (out.size < count && k < lim) {
            val d = pick(e, ms[Press.weighted(wt, Rnd.u(77, salt, k.toLong()))], country, Rnd.u(78, salt, k.toLong())); k++
            if (d == null || !match(e, d, t) || !seen.add(d.key)) continue
            out += d
        }
        return out
    }
    fun match(e: Engine, d: Device, t: Target): Boolean {
        val y = d.months / 12.0
        return !(t.faulty && d.faults.isEmpty()) && !(t.badBattery && d.health >= 80) && !(t.ver >= 0 && verOf(e, d) != t.ver) && y >= t.minAge && (t.maxAge <= 0 || y < t.maxAge)
    }
}
