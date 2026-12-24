package ru.smartsim.sim

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class Form(val title: String) { BAR("Обычный"), FLIP("Раскладушка"), BOOK("Книжка"), TRI("Тройной складной"), RUGGED("Защищённый"), COMPACT("Компактный");
    val fold get() = this == FLIP || this == BOOK || this == TRI
}
enum class Cutout(val title: String) { HOLE("Точка"), ISLAND("Остров"), NOTCH("Чёлка"), DROP("Капля"), UNDER("Под экраном") }
enum class Texture(val title: String) { MATTE("Матовая"), GLOSS("Глянец"), LEATHER("Кожа"), LINES("Линии"), MARBLE("Мрамор"), CLEAR("Прозрачная") }

@Serializable
data class PhoneSpec(
    val form: Form = Form.BAR,
    val h: Float = 158f, val w: Float = 75f, val d: Float = 8f, val diag: Float = 6.6f,
    /** H = HD+, F = Full HD+, K = 1.5K, Q = Quad HD+ */
    val res: String = "F", val hz: Int = 120, val nits: Int = 1000,
    val chip: String = "sd7g3", val ram: Int = 8, val storage: Int = 256,
    val mainMp: Int = 50, val mainInv: Float = 1.56f, val uwMp: Int = 8, val teleMp: Int = 0, val teleX: Float = 0f, val tele2X: Float = 0f, val frontMp: Int = 16,
    val mah: Int = 5000, val watt: Int = 45, val wireless: Int = 0, val weight: Int = 0, val ip: Int = 54,
    val cam: String = "v3", val colors: List<Long> = listOf(0x2B2D2F, 0xF1F1F1), val texture: Texture = Texture.MATTE,
    val corner: Float = 11f, val bezel: Float = 1.8f, val cutout: Cutout = Cutout.HOLE, val leftButtons: Boolean = false, val label: Int = 1,
    val display: String = "oledf", val sensor: String = "s50i", val battery: String = "lion", val store: String = "ufs31", val mem: String = "lp5",
    val cool: String = "vcs", val modem: String = "x35", val wifi: String = "w6", val finger: String = "fopt", val speaker: String = "ste",
    val haptic: String = "lra", val glass: String = "gg7", val frame: String = "al", val back: String = "bgl", val hinge: String = "",
    val nfc: Boolean = true, val modular: Boolean = false,
) {
    val lcd get() = display.startsWith("lcd")
    val chipInfo get() = Catalog.chipById.getValue(chip)
    fun comp(id: String) = Catalog.compById.getValue(id)
    val areaCm2 get() = (diag * 2.54f).let { it * it * if (form == Form.BOOK || form == Form.TRI) 0.49f else 0.415f }
    val lenses get() = 1 + (if (uwMp > 0) 1 else 0) + (if (teleMp > 0) 1 else 0) + (if (tele2X > 0) 1 else 0)
    val resText get() = when (res) { "H" -> "HD+"; "F" -> "Full HD+"; "K" -> "1.5K"; else -> "Quad HD+" }
}

class Part(val name: String, val group: String, val cost: Double)
class Issue(val text: String, val fixLabel: String, val fix: PhoneSpec, val fatal: Boolean)

/** Оценки 0..100 по семи направлениям плюс понятные прогнозы. */
class Eval(
    val parts: List<Part>, val cost: Double, val hours: Double, val antutu: Double, val single: Int, val multi: Int, val photo: Double, val weight: Int,
    val heat: Double, val strength: Double, val repair: Double, val smooth: Double,
    val screen: Double, val perf: Double, val battery: Double, val build: Double, val conn: Double, val overall: Double,
    val seg: DoubleArray, val issues: List<Issue>, val recommended: Double,
) {
    val cats get() = doubleArrayOf(screen, perf, photo, battery, build, conn)
}

object Segments {
    val names = listOf("Экономные", "Обычные", "Фанаты фото", "Геймеры", "Подростки", "Бизнес", "Ценители премиума", "Любители долгой батареи", "Пожилые")

    /** доля людей при низких, средних и высоких доходах */
    val pop = arrayOf(
        doubleArrayOf(.34, .25, .03, .06, .13, .04, .02, .09, .04),
        doubleArrayOf(.21, .29, .06, .07, .12, .06, .05, .08, .06),
        doubleArrayOf(.10, .28, .10, .06, .10, .10, .14, .05, .07),
    )

    /** веса: экран, скорость, фото, батарея, сборка, связь и мелочи */
    val w = arrayOf(
        doubleArrayOf(.16, .16, .14, .30, .12, .12), doubleArrayOf(.18, .18, .22, .20, .12, .10), doubleArrayOf(.12, .10, .56, .08, .08, .06),
        doubleArrayOf(.20, .46, .04, .18, .05, .07), doubleArrayOf(.18, .20, .30, .12, .14, .06), doubleArrayOf(.14, .16, .14, .20, .16, .20),
        doubleArrayOf(.18, .16, .24, .08, .26, .08), doubleArrayOf(.10, .10, .08, .54, .08, .10), doubleArrayOf(.22, .08, .14, .28, .16, .12),
    )
    val price = doubleArrayOf(1.55, 1.05, .72, .88, 1.0, .58, .30, .98, 1.12)
}

object Evaluator {
    private fun sat(x: Double) = 100 * (1 - exp(-x))
    private fun cl(x: Double) = x.coerceIn(0.0, 100.0)

    fun photo(s: PhoneSpec): Double {
        val sensor = s.comp(s.sensor)
        val size = (0.98 / s.mainInv).pow(0.7)
        val base = 16 + 46 * size + 5 * (sensor.q / 100.0) + min(3.0, s.mainMp / 70.0)
        val uw = if (s.uwMp <= 0) 0.0 else 1.0 + 5.5 * min(1.0, s.uwMp / 48.0)
        val tele = if (s.teleMp <= 0) 0.0 else 4.0 + 4.5 * min(1.0, s.teleMp / 60.0) + 2.5 * min(1.0, s.teleX / 4.0) + if (s.tele2X > 0) 2.5 else 0.0
        val isp = 10 * (s.chipInfo.antutu / 3200).coerceAtMost(1.15).pow(0.5)
        return cl(base + uw + tele + isp)
    }

    fun volumeUse(s: PhoneSpec): Double {
        val bat = s.comp(s.battery)
        val inner = s.h * s.w * max(1.2, s.d.toDouble() - (if (s.form == Form.RUGGED) 4.2 else 1.75) - (if (s.form.fold) 0.35 else 0.0)) / 1000.0
        val batV = s.mah * 3.87 / bat.a * if (s.form.fold) 1.06 else 1.0
        val cool = s.comp(s.cool)
        val camV = 1.6 + 3.2 / (s.mainInv * s.mainInv) + (if (s.uwMp > 0) 0.6 else 0.0) + (if (s.teleMp > 0) 1.5 + s.teleX * 0.15 else 0.0) + if (s.tele2X > 0) 1.4 else 0.0
        val board = (if (s.chipInfo.nm <= 5) 9.0 else 10.5) + (if (s.speaker == "bigs") 2.4 else if (s.speaker == "ste") 1.6 else 1.0) + (if (s.wireless > 0) 1.2 else 0.0) + (if (s.modular) 7.0 else 0.0)
        val hinge = if (s.form.fold) 4.5 else 0.0
        return (batV + camV * 0.75 + board + hinge + cool.b * s.h * s.w * 0.4 / 1000.0) / inner
    }

    fun weight(s: PhoneSpec): Int {
        val fr = s.comp(s.frame)
        val bk = s.comp(s.back)
        val body = s.h * s.w * s.d / 1000.0
        val g = 24 + body * 0.52 * (fr.b / 100) + s.h * s.w / 1000.0 * 2.6 * (bk.b / 100) + s.mah * 0.0112 + s.areaCm2 * 0.22 + (if (s.form.fold) 24 else 0) +
            (if (s.form == Form.RUGGED) body * 0.42 else 0.0) + (if (s.wireless > 0) 3 else 0) + (if (s.teleMp > 0) 4 else 0)
        return g.toInt()
    }

    fun hours(s: PhoneSpec): Double {
        val wh = s.mah * 3.87 / 1000 * 0.92
        val disp = s.comp(s.display)
        val eff = if (s.lcd) 0.0056 else 0.0049 - 0.0010 * disp.q / 100.0
        val p = 0.33 + eff * s.areaCm2 + (if (s.hz >= 144) 0.13 else if (s.hz >= 120) 0.08 else if (s.hz >= 90) 0.04 else 0.0) + (if (s.res == "Q") 0.06 else if (s.res == "K") 0.02 else 0.0) +
            s.chipInfo.heat * 0.018 + s.chipInfo.nm * 0.016 + s.comp(s.modem).b * 0.02
        return wh / p
    }

    fun heat(s: PhoneSpec): Double {
        val c = s.chipInfo
        val area = s.h * s.w / 11800.0
        return cl(18 + c.heat * 8.6 - s.comp(s.cool).a * 0.30 + (8.2 - s.d) * 5 - (area - 1) * 25 + max(0, s.watt - 60) * 0.12 + (if (s.frame == "pl") 5 else 0))
    }

    fun strength(s: PhoneSpec): Double {
        val g = s.comp(s.glass)
        val f = s.comp(s.frame)
        val ipb = when { s.ip >= 69 -> 14; s.ip >= 68 -> 12; s.ip >= 65 -> 8; s.ip >= 53 -> 4; else -> 0 }
        val thin = max(0.0, 7.4 - s.d) * 7
        return cl(16 + g.a * 0.42 + f.a * 0.20 + s.comp(s.back).a * 0.12 + ipb - (if (s.form.fold) 24.0 else thin) - (s.weight.let { if (it > 0) it else weight(s) } - 190) * 0.05 + if (s.form == Form.RUGGED) 34 else 0)
    }

    fun repair(s: PhoneSpec): Double = cl(46.0 - (if (s.ip >= 68) 9 else 0) - (if (s.form.fold) 22 else 0) + (if (s.back == "bpl") 13 else 0) + (if (s.modular) 44 else 0) + (s.d - 8) * 4 - (if (s.back == "bce") 5 else 0) + if (s.finger == "fside") 4 else 0)

    fun bom(s: PhoneSpec, dram: Double, nand: Double, chipDiscount: Double = 1.0): List<Part> {
        val out = ArrayList<Part>(20)
        fun a(n: String, g: String, c: Double) { out += Part(n, g, c) }
        val c = s.chipInfo
        a(c.name, "Чип", c.price * chipDiscount)
        val ram = s.comp(s.mem)
        a("${ram.name} ${s.ram} ГБ", "Память", ram.price * s.ram * dram)
        val st = s.comp(s.store)
        a("${st.name} ${s.storage} ГБ", "Накопитель", st.price * (s.storage / 128.0).pow(0.88) * nand)
        val d = s.comp(s.display)
        a(d.name, "Экран", d.price * (s.areaCm2 / 115.0) * (if (s.form.fold) 2.3 else 1.0) * (if (s.res == "Q") 1.15 else if (s.res == "H") 0.8 else 1.0) * (if (s.hz >= 144) 1.1 else 1.0))
        val m = s.comp(s.sensor)
        a("${m.name}, ${s.mainMp} Мп", "Камера", m.price + 3)
        if (s.uwMp > 0) a("Широкая камера ${s.uwMp} Мп", "Камера", 1.5 + s.uwMp * 0.2)
        if (s.teleMp > 0) a("Зум ${Fmt.num(s.teleX.toDouble())}x", "Камера", 5.0 + s.teleMp * 0.11 + s.teleX * 1.6 + if (s.tele2X > 0) 13 else 0)
        a("Фронтальная ${s.frontMp} Мп", "Камера", 1.0 + s.frontMp * 0.12)
        val b = s.comp(s.battery)
        a("${b.name}, ${s.mah} мА·ч", "Батарея", b.price * s.mah / 1000)
        a("Зарядка ${s.watt} Вт" + if (s.wireless > 0) " и беспроводная" else "", "Батарея", 1.2 + s.watt * 0.08 + s.wireless * 0.09)
        for ((id, g) in listOf(s.cool to "Охлаждение", s.modem to "Связь", s.wifi to "Связь", s.finger to "Защита", s.speaker to "Звук", s.haptic to "Вибрация", s.glass to "Корпус", s.frame to "Корпус", s.back to "Корпус")) {
            val x = s.comp(id)
            a(x.name, g, x.price * if (id == "m4g" && c.g5) 0.0 else 1.0)
        }
        if (s.hinge.isNotEmpty()) a(s.comp(s.hinge).name, "Шарнир", s.comp(s.hinge).price * if (s.form == Form.TRI) 1.9 else 1.0)
        a("Уплотнения IP${s.ip}", "Корпус", when { s.ip >= 69 -> 5.0; s.ip >= 68 -> 3.6; s.ip >= 65 -> 2.4; s.ip >= 50 -> 0.9; else -> 0.2 })
        a("Плата, мелочи, коробка", "Прочее", 9 + c.price * 0.07 + (if (s.nfc) 0.8 else 0.0) + (if (s.modular) 6 else 0))
        a("Сборка и проверка", "Прочее", 5 + out.sumOf { it.cost } * 0.025)
        return out
    }

    fun refPrice(cost: Double, style: Double = 1.0) = nice((cost + 6) / (0.85 * (0.63 - 0.17 * min(1.0, cost / 520))) * style)

    fun nice(p: Double): Double {
        val step = if (p < 200) 10.0 else if (p < 600) 20.0 else 50.0
        return max(39.0, Math.round(p / step) * step - 1)
    }

    fun eval(s: PhoneSpec, dram: Double = 1.0, nand: Double = 1.0, chipDiscount: Double = 1.0, issues: Boolean = false): Eval {
        val c = s.chipInfo
        val parts = bom(s, dram, nand, chipDiscount)
        val cost = parts.sumOf { it.cost }
        val heat = heat(s)
        val thr = 1 - max(0.0, heat - 55) * 0.004
        val hours = hours(s)
        val ramOk = (ln(s.ram / 2.0) / ln(8.0)).coerceIn(0.1, 1.1)
        val st = s.comp(s.store)
        val smooth = cl(sat((c.antutu * thr / 1150).pow(0.62)) * 0.62 + st.q * 0.16 + ramOk * 14 + (if (s.hz >= 120) 8 else if (s.hz >= 90) 5 else 0))
        val perf = cl(sat((c.antutu * thr / 1500).pow(0.75)) * 0.82 + s.comp(s.cool).a * 0.05 + st.q * 0.05 + ramOk * 13)
        val d = s.comp(s.display)
        val screen = cl(20 + d.q * 0.34 + min(1.0, ln(max(300, s.nits) / 300.0) / ln(20.0)) * 18 + (when (s.res) { "H" -> 0; "F" -> 9; "K" -> 13; else -> 15 }) +
            (if (s.hz >= 144) 9 else if (s.hz >= 120) 8 else if (s.hz >= 90) 4 else 0) - (s.bezel - 1.3) * 3.2 + (if (s.cutout == Cutout.UNDER) 3 else if (s.cutout == Cutout.DROP) -3 else 0) + if (s.form.fold) 6 else 0)
        val photo = photo(s)
        val battery = cl(sat(hours / 13.5) * 0.98 + min(1.0, s.watt / 100.0) * 12 + min(1.0, s.wireless / 50.0) * 6)
        val w = if (s.weight > 0) s.weight else weight(s)
        val str = strength(s)
        val slim = cl(74 - (s.d - 7.2) * 13 - abs(w - 180) * 0.12)
        val build = cl(s.comp(s.frame).q * 0.20 + s.comp(s.back).q * 0.18 + str * 0.26 + slim * 0.22 + s.comp(s.haptic).q * 0.06 + s.comp(s.finger).q * 0.08 + if (s.form.fold) 14 else 0)
        val conn = cl(s.comp(s.modem).q * 0.42 + s.comp(s.wifi).q * 0.24 + s.comp(s.speaker).q * 0.18 + (if (s.nfc) 9 else 0) + (ln(s.storage / 64.0) / ln(2.0)).coerceIn(-1.0, 4.0) * 3.4)
        val cats = doubleArrayOf(screen, perf, photo, battery, build, conn)
        val overall = cats[0] * .18 + cats[1] * .19 + cats[2] * .24 + cats[3] * .17 + cats[4] * .13 + cats[5] * .09
        val seg = DoubleArray(9) { k -> var x = 0.0; for (j in 0..5) x += Segments.w[k][j] * cats[j]; x + (if (k == 3 && s.cool == "fan") 6 else 0) + (if (k == 8 && s.diag > 6.6f) 3 else 0) - (if (s.form == Form.RUGGED) 14 else 0) }
        return Eval(parts, cost, hours, c.antutu * thr * (0.93 + 0.07 * ramOk), (c.single * (0.97 + 0.03 * thr)).toInt(), (c.multi * thr).toInt(), photo, w, heat, str, repair(s), smooth, screen, perf, battery, build, conn, overall, seg,
            if (issues) issues(s, heat) else emptyList(), refPrice(cost))
    }

    fun issues(s: PhoneSpec, heat: Double = heat(s)): List<Issue> {
        val out = ArrayList<Issue>()
        val use = volumeUse(s)
        if (use > 1.0) {
            var thicker = s
            while (volumeUse(thicker) > 0.97 && thicker.d < 30f) thicker = thicker.copy(d = Math.round((thicker.d + 0.1f) * 10) / 10f)
            var less = s
            while (volumeUse(less) > 0.97 && less.mah > 1500) less = less.copy(mah = less.mah - 100)
            val sic = if (s.battery != "sic2") s.copy(battery = "sic2") else s
            if (sic !== s && volumeUse(sic) <= 1.0) out += Issue("Внутри не хватает места: батарея и камеры не помещаются.", "Взять плотную кремний-углеродную батарею", sic, true)
            else if (thicker.d - s.d <= 1.6f) out += Issue("Внутри не хватает места: батарея и камеры не помещаются.", "Сделать корпус толще: ${Fmt.num(thicker.d.toDouble())} мм", thicker, true)
            else out += Issue("Внутри не хватает места: батарея и камеры не помещаются.", "Уменьшить батарею до ${less.mah} мА·ч", less, true)
        }
        if (heat > 82) {
            val better = when (s.cool) { "gr" -> "vcs"; "vcs" -> "vcl"; else -> "fan" }
            out += Issue("Чип будет сильно греться: игры начнут тормозить уже через несколько минут.", "Поставить: ${Fmt.lower(s.comp(better).name)}", s.copy(cool = better), false)
        }
        if (s.form.fold && s.hinge.isEmpty()) out += Issue("Складному телефону нужен шарнир.", "Поставить капельный шарнир", s.copy(hinge = "h2", glass = "utg"), true)
        if (!s.form.fold && s.hinge.isNotEmpty()) out += Issue("Обычному телефону шарнир не нужен.", "Убрать шарнир", s.copy(hinge = "", glass = "vic"), true)
        if (s.form.fold && s.lcd) out += Issue("LCD-экран не умеет складываться.", "Поставить гибкий OLED", s.copy(display = "oleds", nits = 2600), true)
        if (s.watt > 100 && s.battery != "sic2" && s.battery != "sic") out += Issue("Такая быстрая зарядка быстро состарит обычную батарею.", "Взять кремний-углеродную батарею", s.copy(battery = "sic"), false)
        if (s.d < 6.4f && !s.form.fold && s.frame == "pl") out += Issue("Тонкий пластиковый корпус легко согнуть в кармане.", "Взять алюминиевую рамку", s.copy(frame = "al"), false)
        if (s.d < 6.4f && s.mainInv < 1.2f) out += Issue("Дюймовая камера не войдёт в такой тонкий корпус.", "Толщина 7,6 мм", s.copy(d = 7.6f), true)
        if (s.finger == "fopt" && s.lcd || s.finger == "fus" && s.lcd) out += Issue("Сканер под экраном работает только с OLED.", "Перенести сканер в кнопку", s.copy(finger = "fside"), true)
        if (s.cutout == Cutout.UNDER && s.frontMp > 32) out += Issue("Камера под экраном не вытянет столько мегапикселей: лица будут мыльными.", "Поставить 16 Мп", s.copy(frontMp = 16), false)
        if (!s.chipInfo.g5 && s.modem != "m4g") out += Issue("Этот чип не поддерживает 5G.", "Поставить 4G-модем", s.copy(modem = "m4g"), true)
        if (s.nits > s.comp(s.display).a * 1.05) out += Issue("Такой экран не бывает настолько ярким.", "Яркость ${s.comp(s.display).a.toInt()} нит", s.copy(nits = s.comp(s.display).a.toInt()), true)
        return out
    }

    fun autofix(s0: PhoneSpec): PhoneSpec {
        var s = s0
        repeat(14) { val i = issues(s).firstOrNull() ?: return s; s = i.fix }
        return s
    }
}

/** Перевод строк models.txt и oldgroups.txt в полные характеристики. */
internal object Seeds {
    private fun displayFor(price: Double, brand: String, lcd: Boolean, nits: Int, hz: Int) = when {
        lcd -> if (hz >= 120 || nits > 700) "lcdg" else "lcdb"
        brand == "apple" -> if (price > 900) "oledm" else "oledlg"
        brand == "samsung" -> if (price > 1100) "oledm" else if (price > 550) "oleds" else "oledf"
        price > 950 -> "oleds"
        price > 480 -> "oledb"
        price > 260 -> "oledf"
        else -> "oledr"
    }

    fun sensorFor(inv: Double, mp: Int, brand: String): String = when {
        mp <= 8 || inv >= 3.9 -> "s8"
        inv >= 3.0 -> "s13"
        inv >= 2.3 -> if (brand == "samsung") "s50j" else "s50o"
        inv >= 1.8 -> "s50l"
        mp >= 100 && inv <= 1.2 -> "s200l"
        mp >= 100 && inv <= 1.34 -> "s200u"
        mp >= 100 -> "s200h"
        inv <= 1.05 -> "s50m"
        inv <= 1.24 -> "s50x"
        mp == 48 && inv <= 1.4 -> "s48a"
        inv <= 1.32 -> if (brand == "samsung") "s50v" else "s50x"
        inv <= 1.45 -> "s50v"
        brand == "samsung" -> "s50g"
        else -> "s50i"
    }

    fun complete(s: PhoneSpec, price: Double, year: Int, brand: String): PhoneSpec {
        val chip = s.chipInfo
        val hi = price >= 600
        val mid = price in 280.0..600.0
        return s.copy(
            store = when { chip.antutu < 360 -> "emmc"; year >= 2026 && price > 900 && brand != "apple" -> "ufs41"; hi || brand == "apple" -> "ufs40"; mid -> "ufs31"; else -> "ufs22" },
            mem = when { hi -> "lp5x"; mid -> "lp5"; else -> "lp4x" },
            cool = when { chip.antutu > 2300 && brand != "apple" -> "vcl"; chip.antutu > 900 && brand != "apple" || s.weight > 200 && brand == "apple" && year >= 2025 -> "vcs"; else -> "gr" },
            modem = when { !chip.g5 -> "m4g"; brand == "apple" -> if (year >= 2026) "c2" else "x75"; chip.maker == "MediaTek" || chip.maker == "HiSilicon" || chip.maker == "Unisoc" -> if (hi) "x75" else "mtk5"; chip.maker == "Samsung" || chip.maker == "Google" -> "sh5"; hi && year >= 2025 -> "x85"; hi -> "x75"; else -> "x35" },
            wifi = when { price > 750 && year >= 2024 -> "w7"; price > 260 -> "w6"; else -> "w5" },
            finger = when { brand == "apple" -> "fface"; s.lcd || s.form.fold || s.form == Form.RUGGED || brand == "sony" -> "fside"; price > 750 -> "fus"; else -> "fopt" },
            speaker = when { hi -> "bigs"; price > 170 -> "ste"; else -> "mono" },
            haptic = when { hi -> "lrax"; price > 260 -> "lra"; else -> "erm" },
            glass = when { s.form.fold -> "utg"; brand == "apple" -> if (year >= 2024) "cer" else "vic"; brand == "samsung" && price > 1150 -> "cer"; hi -> "vic"; mid -> "gg7"; else -> "g3" },
            frame = when { brand == "apple" && year == 2022 && price > 950 -> "st"; price >= 1150 && year in 2023..2025 && !s.form.fold -> "ti"; price > 380 -> "al"; else -> "pl" },
            back = when { s.form == Form.RUGGED -> "bfi"; price > 420 -> "bgl"; price > 260 && (s.colors.size % 2 == 0) -> "ble"; else -> "bpl" },
            hinge = if (!s.form.fold) "" else if (year >= 2025) "h3" else if (year >= 2023) "h2" else "h1",
            nfc = price > 170, bezel = when { price > 900 -> 1.4f; price > 400 -> 1.8f; price > 200 -> 2.4f; else -> 3.0f },
            corner = when { brand == "samsung" && price > 1150 -> 7f; brand == "apple" -> 13.5f; brand == "sony" -> 5f; brand == "google" -> 12f; else -> 10.5f },
            cutout = when { brand == "apple" -> if (year < 2022 || s.chip == "a15" || s.chip == "a18" && s.cam == "v1" || s.cam == "v1") Cutout.NOTCH else Cutout.ISLAND; price < 170 && year < 2025 -> Cutout.DROP; else -> Cutout.HOLE },
        )
    }

    fun models(): List<ModelSeed> = Res.text("models.txt").lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { l ->
        val r = l.split(';')
        val price = r[4].toDouble()
        val (ram, sto) = r[6].split('/').map { it.toInt() }
        val dm = Regex("([0-9.]+)([HFKQ])(\\d+)/(\\d+)(L?)").matchEntire(r[7])!!.groupValues
        val cams = r[8].split(',')
        val mp = cams[0].substringBefore('@').toInt()
        val inv = cams[0].substringAfter('@').toDouble()
        val uw = cams.getOrNull(1)?.takeIf { 'x' !in it }?.toInt() ?: 0
        val teles = cams.drop(1).filter { 'x' in it }.flatMap { it.split('+') }.map { it.substringBefore('x').toInt() to it.substringAfter('x').toFloat() }
        val (watt, wl) = r[11].split('/').map { it.toInt() }
        val flags = r[18].split('+')
        val form = when (flags[0]) { "flip" -> Form.FLIP; "book" -> Form.BOOK; "tri" -> Form.TRI; "rugged" -> Form.RUGGED; else -> if (dm[1].toFloat() <= 6.15f) Form.COMPACT else Form.BAR }
        val diag = dm[1].toFloat()
        val dims = if (r[13] == "-") {
            val k = diag / 6.7f
            listOf(161.5f * k, 75.8f * k, if (r[10].toInt() > 7000) 8.4f else 8.0f)
        } else r[13].split('x').map { it.toFloat() }
        val year = r[3].take(4).toInt()
        val s = PhoneSpec(
            form = if (form == Form.COMPACT) Form.BAR else form, h = dims[0], w = dims[1], d = dims[2], diag = diag, res = dm[2], hz = dm[3].toInt(), nits = dm[4].toInt(),
            chip = r[5], ram = ram, storage = sto, mainMp = mp, mainInv = inv.toFloat(), uwMp = uw, teleMp = teles.maxOfOrNull { it.first } ?: 0,
            teleX = teles.firstOrNull()?.second ?: 0f, tele2X = teles.getOrNull(1)?.second ?: 0f, frontMp = r[9].toInt(), mah = r[10].toInt(), watt = watt, wireless = wl,
            weight = r[12].toInt(), ip = r[14].toInt(), cam = r[15], colors = r[16].split(',').map { it.toLong(16) },
            display = displayFor(price, r[0], dm[5] == "L", dm[4].toInt(), dm[3].toInt()), sensor = sensorFor(inv, mp, r[0]),
            battery = when { "sic" in flags -> if (year >= 2026) "sic2" else "sic"; price < 130 -> "cheap"; r[0] == "apple" || price > 500 -> "lionp"; else -> "lion" },
            texture = if (r[15].startsWith("gl")) Texture.CLEAR else if (price < 200) Texture.GLOSS else Texture.MATTE, modular = "mod" in flags,
        )
        var full = complete(s, price, year, r[0])
        if ("cool" in flags) full = full.copy(cool = "fan")
        ModelSeed(r[0], r[1], r[2], Res.ym(r[3]), price, full, r[17].toDouble(), r[19], false, 0.0)
    }.toList()

    fun olds(): List<ModelSeed> = Res.rows("oldgroups.txt", '|').map { r ->
        val price = r[3].toDouble()
        val (ram, sto) = r[5].split('/').map { it.toInt() }
        val diag = r[6].toFloat()
        val mp = r[7].toInt()
        val k = diag / 6.7f
        val s = PhoneSpec(
            h = 163f * k, w = 76.5f * k, d = 8.4f, diag = diag, res = if (price > 700) "Q" else if (price > 180) "F" else "H", hz = 60, nits = if (price > 500) 900 else 450,
            chip = r[4], ram = ram, storage = sto, mainMp = mp, mainInv = if (price > 500) 1.7f else 2.6f, uwMp = if (price > 150) 8 else 0, teleMp = if (price > 480 && mp > 12) 8 else 0, teleX = if (price > 480 && mp > 12) 3f else 0f,
            frontMp = if (price > 300) 12 else 8, mah = r[8].toInt(), watt = if (price > 300) 25 else 12, ip = if (price > 600) 68 else 0, cam = r[10],
            colors = listOf(0x33363B, 0xE9E9E6, 0x6E87A8), display = if (price > 250) "oledr" else "lcdb", sensor = sensorFor(if (price > 500) 1.7 else 2.6, mp, r[0]), battery = if (price < 130) "cheap" else "lion",
            texture = Texture.GLOSS,
        )
        ModelSeed(r[0], "Старые модели", r[1], Res.ym(r[2]), price, complete(s, price, r[2].take(4).toInt(), r[0]), 0.0, "k", true, r[9].toDouble())
    }
}
