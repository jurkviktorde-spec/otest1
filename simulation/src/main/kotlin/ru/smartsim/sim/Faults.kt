package ru.smartsim.sim

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Показатели телефона с учётом прошивки, ошибок и ограничений. */
class Live(val hours: Double, val photo: Double, val smooth: Double, val heat: Double, val joy: Double, val security: Double, val perf: Double) {
    val arr get() = doubleArrayOf(hours, photo, smooth, heat, joy)
}

class Cause(val text: String, val share: Double, val kind: String, val ref: Int, val module: Int = -1)

/** Поломки. Частота каждой складывается из причин, поэтому причину всегда можно назвать. */
object Faults {
    private val F get() = Catalog.faults
    val k: DoubleArray by lazy { DoubleArray(NF) { ln(2.0) / (F[it].hours / 24) } }
    private val climate: Double by lazy { Catalog.countries.sumOf { it.temp * it.active } / Catalog.countries.sumOf { it.active } }

    fun stock(m: Model, f: Int, t: Long): Double {
        val dt = (t - m.fT).coerceAtLeast(0) / DAY.toDouble()
        val eq = m.fRate[f] / k[f]
        return max(0.0, eq + (m.fStock[f] - eq) * exp(-k[f] * dt))
    }
    fun cum(m: Model, f: Int, t: Long): Double = m.fCum[f] + m.fRate[f] * (t - m.fT).coerceAtLeast(0) / DAY

    fun settle(m: Model, t: Long) {
        if (t <= m.fT) return
        for (f in 0 until NF) { val s = stock(m, f, t); m.fCum[f] = cum(m, f, t); m.fStock[f] = s }
        m.fT = t
    }

    /** Множители по известным причинам. Возвращает пары «причина → множитель». */
    fun factors(e: Engine, m: Model, f: Int, ages: AgeMix, osw: Double): List<Pair<String, Double>> {
        val s = m.spec
        val i = F[f]
        val out = ArrayList<Pair<String, Double>>(6)
        fun a(t: String, x: Double) { out += t to x }
        val q = { id: String -> s.comp(id).q / 100.0 }
        val chip = s.chipInfo
        a("Производственный брак первых недель", 1 + (i.child - 1) * ages.child)
        a("Износ с возрастом", 1 + (i.wear - 1) * ages.wear)
        for (x in i.factors) when (x) {
            "os_heavy" -> a("Система тяжела для этого чипа", 1 + max(0.0, osw - 18 - 9 * ln(max(1.0, chip.antutu / 100)) + 2) / 34)
            "storage_slow" -> a("Медленный накопитель", 1.65 - 0.75 * q(s.store))
            "ram_low" -> a("Мало оперативной памяти", (9.0 / (s.ram + 2.0)).pow(0.55))
            "os_old" -> a("Старая система и новые приложения", 1 + 0.35 * ages.wear)
            "heat" -> a("Нагрев", 0.65 + e.eval(m).heat / 150 + (climateOf(e, m) - climate) * 0.012)
            "climate" -> a("Жаркий и влажный климат", 1 + (climateOf(e, m) - climate) * 0.022)
            "battery_old" -> a("Старая батарея", 1 + 0.5 * ages.wear * (1100.0 / s.comp(s.battery).b))
            "modem_weak" -> a("Слабый модем", 1.75 - 0.95 * q(s.modem))
            "wifi_weak" -> a("Простой модуль Wi-Fi", 1.45 - 0.55 * q(s.wifi))
            "finger_weak" -> a("Простой сканер отпечатка", 1.7 - 0.85 * q(s.finger))
            "chip_hot" -> a("Горячий чип", 0.6 + chip.heat * 0.07)
            "os_aggr" -> a("Оболочка усыпляет приложения", if (e.w.brands[m.brand].home == "CN") 1.35 else 0.85)
            "storage_small" -> a("Маленький накопитель", (190.0 / s.storage).pow(1.0).coerceIn(0.12, 3.2))
            "glass_weak" -> a("Хрупкое стекло", 1.65 - s.comp(s.glass).a / 100)
            "drop" -> a("Падения", (1.35 - Evaluator.strength(s) * 0.006).coerceIn(0.35, 1.4))
            "case" -> a("Без чехла", 1.0)
            "back_glass" -> a("Стеклянная спинка", if (s.back == "bgl") 1.25 else if (s.back == "bce") 0.9 else 0.05)
            "oled" -> a("Органический экран", if (s.lcd) 0.0 else 1.1)
            "oled_weak" -> a("Качество экрана", if (s.lcd) 0.12 else 5.6 - 5.0 * s.comp(s.display).b / 100)
            "fastcharge" -> a("Быстрая зарядка", 0.8 + s.watt / 220.0 * (1 - 0.35 * m.limits[Lim.CHARGE]))
            "battery_cheap" -> a("Дешёвая батарея", (2.6 - 2.1 * q(s.battery)).coerceAtLeast(0.35))
            "dust" -> a("Пыль", if (s.ip >= 65) 0.7 else 1.1)
            "ip_low" -> a("Слабая защита от воды", when { s.ip >= 68 -> 0.35; s.ip >= 65 -> 0.55; s.ip >= 53 -> 0.95; else -> 1.45 })
            "storage_cheap" -> a("Дешёвый накопитель", 6.6 - 6.0 * s.comp(s.store).b / 100)
            "fold" -> a("Складная конструкция", if (s.form.fold) (1.7 - s.comp(s.hinge.ifEmpty { "h1" }).q / 100.0) else 0.0)
            "cold" -> a("Мороз", 1 + max(0.0, 14 - climateOf(e, m)) * 0.03)
        }
        return out
    }

    class AgeMix(val child: Double, val wear: Double, val meanYears: Double)

    fun ages(e: Engine, m: Model, t: Long): AgeMix {
        var n = 0.0; var c = 0.0; var w = 0.0; var y = 0.0
        val yr = 365.25 * DAY
        for (b in e.batchesOf(m.id)) {
            val a = b.active().toDouble()
            if (a <= 0) continue
            val age = max(0.0, (t - b.t) / yr)
            n += a; y += a * age
            c += a * exp(-age * 12 / Bal.d("childMonths"))
            w += a * min(1.7, age / Bal.d("wearYears")).pow(1.7)
        }
        return if (n == 0.0) AgeMix(0.4, 0.0, 0.0) else AgeMix(c / n, w / n, y / n)
    }

    private fun climateOf(e: Engine, m: Model): Double = e.climate(m)

    /** Вклад прошивки: чем лучше модуль и версия, тем меньше программных сбоев. */
    fun softK(e: Engine, m: Model, f: Int): Double {
        var q = 0.0
        for (i in Catalog.healers[f]) q += m.modQ[i]
        val st = e.osMix(m).stability
        return exp(-0.045 * q) * exp((78 - st) * 0.012) * (2 - m.qa[3]).coerceIn(0.4, 1.8)
    }

    /** Частота на 1000 устройств в год. */
    fun perYear(e: Engine, m: Model, f: Int, ages: AgeMix, osw: Double): Double {
        val i = F[f]
        var r = i.base * Bal.d("faultScale") * when (e.w.settings.crises) { 0 -> 0.6; 2 -> 1.6; else -> 1.0 }
        for ((_, x) in factors(e, m, f, ages, osw)) r *= x
        r *= if (!i.hw) softK(e, m, f) else (2 - m.qa[4]).coerceIn(0.4, 1.9) * (if (f == iWear || f == iSwell || f == iFire) (2 - m.qa[2]).coerceIn(0.5, 1.7) * (1 - 0.6 * m.limits[Lim.CHARGE]) * exp(-0.05 * m.modQ[mBat]) else 1.0)
        if (m.limits[Lim.NO5G] > 0 && (i.id == "drain" || i.id == "overheat")) r *= 1 - 0.18 * m.limits[Lim.NO5G]
        if (m.limits[Lim.SAVE] > 0 && (i.id == "drain" || i.id == "overheat")) r *= 1 - 0.3 * m.limits[Lim.SAVE]
        for (b in m.bugs) { val g = e.w.bugs[b.bug]; if (g.fault == f) r += b.share * g.perYear }
        m.revFix[f]?.let { x -> val n = newShare(e, m, x.rev); r *= 1 - n * (1 - x.k) }
        for (d in e.defectsOf(m.id)) if (d.fault == f) r += e.defectShare(d) * d.perYear * (1 - d.fixed) * if (f == iFire || f == iSwell) 1 - 0.85 * m.limits[Lim.CHARGE] else 1.0
        return r
    }

    fun newShare(e: Engine, m: Model, rev: Int): Double { var a = 0.0; var n = 0.0; for (b in e.batchesOf(m.id)) { val x = b.active(); a += x; if (b.rev >= rev) n += x }; return if (a > 0) n / a else 0.0 }

    val iWear by lazy { Catalog.faultIdx.getValue("bat_wear") }
    val iSwell by lazy { Catalog.faultIdx.getValue("bat_swell") }
    val iFire by lazy { Catalog.faultIdx.getValue("fire") }
    private val mBat by lazy { Catalog.moduleIdx.getValue("batprotect") }

    fun refresh(e: Engine, m: Model, t: Long, first: Boolean = false) {
        val act = e.active(m.id).toDouble()
        if (!first) settle(m, t)
        val ages = ages(e, m, t)
        val osw = e.osMix(m).weight
        for (f in 0 until NF) {
            val r = if (act <= 0) 0.0 else perYear(e, m, f, ages, osw) / 1000 / 365.25 * act
            m.fRate[f] = r
            if (first) m.fStock[f] = r / k[f]
            if (m.fStock[f] > act * 0.98) m.fStock[f] = act * 0.98
        }
        if (first) m.fT = t
    }

    private val basePain: Double by lazy { F.sumOf { pain(it, it.base) } * 1.22 }
    private fun pain(i: FaultInfo, perYear: Double): Double = i.severity * (perYear / 1000 / 365.25 / k[i.i] * 100 * 0.8 + perYear / 1000 * 0.55)

    fun painRatio(e: Engine, m: Model): Double {
        val act = max(1.0, e.active(m.id).toDouble())
        var p = 0.0
        for (f in 0 until NF) p += pain(F[f], m.fRate[f] / act * 1000 * 365.25)
        return p / basePain
    }

    /** Разбор: почему эта поломка случается на этой модели. */
    fun causes(e: Engine, m: Model, f: Int): List<Cause> {
        val ages = ages(e, m, e.w.t)
        val osw = e.osMix(m).weight
        val total = max(1e-9, perYear(e, m, f, ages, osw))
        val out = ArrayList<Cause>()
        for (b in m.bugs) { val g = e.w.bugs[b.bug]; if (g.fault == f && b.share > 0.001) out += Cause(g.cause, b.share * g.perYear / total, "bug", g.id, g.module) }
        for (d in e.defectsOf(m.id)) if (d.fault == f && d.fixed < 1) out += Cause("${d.cause}. Завод ${d.factory}, поставщик ${d.supplier}", e.defectShare(d) * d.perYear * (1 - d.fixed) / total, "defect", d.id)
        val special = out.sumOf { it.share }
        val fs = factors(e, m, f, ages, osw).filter { it.second > 1.06 }.sortedByDescending { it.second }
        val sum = fs.sumOf { ln(it.second) }.coerceAtLeast(0.2)
        for ((t, x) in fs.take(3)) out += Cause(t, (1 - special).coerceAtLeast(0.0) * ln(x) / sum * 0.8, "factor", -1)
        if (!F[f].hw && softK(e, m, f) > 1.05) out += Cause("Сырая прошивка", (1 - special) * 0.2, "soft", -1, Catalog.modules.firstOrNull { F[f].id in it.heals }?.i ?: -1)
        if (out.isEmpty()) out += Cause(if (F[f].hw) "Обычный износ: у этой модели всё в пределах нормы" else "Редкие ошибки приложений, всё в пределах нормы", 1.0, "norm", -1)
        return out.sortedByDescending { it.share }
    }

    fun live(e: Engine, m: Model): Live {
        val ev = e.eval(m)
        val os = e.osMix(m)
        val fx = HashMap<String, Double>()
        if (m.fnOff.isNotEmpty() || m.modQ.any { it != 0f }) for (i in Catalog.modules) { val q = m.modQ[i.i] - (if (m.fnOff.isEmpty()) 0.0 else m.fnOff[i.i] * 14.0); if (q != 0.0) for ((kk, v) in i.effects) fx.merge(kk, q * v) { a, b -> a + b } }
        fun x(s: String) = fx[s] ?: 0.0
        var drain = 0.0; var hot = 0.0; var cam = 0.0; var slow = 0.0
        for (b in m.bugs) { val g = e.w.bugs[b.bug]; when (F[g.fault].id) { "drain" -> drain += b.share * g.perYear; "overheat" -> hot += b.share * g.perYear; "cam_soft" -> cam += b.share * g.perYear; "freeze", "mem_leak" -> slow += b.share * g.perYear } }
        val osw = max(0.0, os.weight - 18 - 9 * ln(max(1.0, m.spec.chipInfo.antutu / 100)))
        return Live(
            hours = ev.hours * m.qa[2].coerceIn(0.85, 1.15) * (1 + x("hours") * 0.006) * (0.86 + os.battery * 0.0018) * (1 - min(0.35, drain / 9000)) * (1 + 0.28 * m.limits[Lim.SAVE] + 0.06 * m.limits[Lim.NO5G] - 0.2 * m.limits[Lim.CHARGE]),
            photo = (ev.photo * (0.95 + 0.05 * m.qa[1]) + x("photo") * 0.16 - min(18.0, cam / 260) - 30 * m.limits[Lim.CAM]).coerceIn(1.0, 100.0),
            smooth = (ev.smooth + x("smooth") * 0.18 + (os.speed - 78) * 0.2 - osw * 0.45 - min(25.0, slow / 420) - 8 * m.limits[Lim.SAVE] - 10 * m.limits[Lim.PERF]).coerceIn(5.0, 100.0),
            heat = (ev.heat - x("heat") * 0.35 + min(30.0, hot / 150) - 5 * m.limits[Lim.SAVE]).coerceIn(0.0, 100.0),
            joy = (os.features * 0.5 + os.design * 0.5 + x("joy") * 0.25).coerceIn(5.0, 100.0),
            security = (m.fresh * 100 + x("security") * 0.2).coerceIn(0.0, 100.0),
            perf = ev.perf,
        )
    }
}

class OsMix(val weight: Double, val stability: Double, val speed: Double, val battery: Double, val design: Double, val features: Double)
