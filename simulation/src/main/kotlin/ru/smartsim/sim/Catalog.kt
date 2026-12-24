package ru.smartsim.sim

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** Неизменяемые исходные данные мира. Всё читается из текстовых файлов resources/world. */
class Country(
    val i: Int, val code: String, val name: String, val region: String, val lat: Double, val lon: Double, val zone: ZoneId,
    val pop: Double, val active: Double, val yearly: Double, val gdp: Double, val tax: Double, val temp: Double,
    val flags: Set<String>, val shares: Map<String, Double>, val cities: List<City>,
) {
    /** Цена, выше которой покупателей заметно меньше. */
    val cap = 105.0 * Math.pow(gdp, 0.62)
    val income = if (gdp < 6) 0 else if (gdp < 25) 1 else 2
    val aggregate get() = code.startsWith("X")
}

class City(val name: String, val lat: Double, val lon: Double, val w: Double)

class ChipInfo(
    val id: String, val name: String, val maker: String, val date: Long, val nm: Int, val antutu: Double,
    val single: Int, val multi: Int, val price: Double, val heat: Double, val g5: Boolean,
)

class Comp(
    val kind: String, val id: String, val name: String, val vendor: String, val year: Int, val price: Double,
    val q: Int, val a: Double, val b: Double, val note: String,
)

class ModuleInfo(
    val i: Int, val id: String, val app: Boolean, val name: String, val size: Int,
    val effects: Map<String, Double>, val heals: List<String>, val notes: List<String>,
)

class FaultInfo(
    val i: Int, val id: String, val hw: Boolean, val name: String, val symptom: String, val base: Double, val child: Double,
    val wear: Double, val hours: Double, val severity: Double, val factors: List<String>, val fixes: List<String>, val fx: String,
)

class LineInfo(
    val i: Int, val brand: String, val pattern: String, val next: Int, val step: Int, val month: Int, val day: Int, val period: Int,
    val base: String, val focus: List<String>,
)

class BrandInfo(
    val id: String, val name: String, val group: String, val country: String, val founded: Int, val color: Long, val q3: Double, val q3prev: Double,
    val active: Double, val avgPrice: Double, val family: String, val support: Int, val rep: Double, val loyalty: Double,
    val strength: String, val exited: Boolean, val chips: String, val style: String, val factories: List<String>, val shells: Map<Int, String>,
)

class OsSeed(val family: String, val major: Int, val date: Long, val share: Double, val quality: Double, val weight: Double, val src: String)

class ModelSeed(val brand: String, val line: String, val name: String, val date: Long, val price: Double, val spec: PhoneSpec, val weight: Double, val src: String, val old: Boolean, val oldShare: Double)

class ChipFuture(val base: String, val pattern: String, val next: Int, val month: Int, val grow: Double, val priceGrow: Double)

object Bal {
    private val map: Map<String, String> = Res.rows("balance.txt", '=').associate { it[0] to it[1] }
    private val nums: Map<String, Double> = map.mapNotNull { (k, v) -> v.toDoubleOrNull()?.let { k to it } }.toMap(HashMap())
    fun d(k: String): Double = nums[k] ?: error("Нет числа баланса $k")
    fun date(k: String): Long = LocalDate.parse(map.getValue(k)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

internal object Res {
    fun text(name: String): String =
        (Res::class.java.getResourceAsStream("/world/$name") ?: error("Нет файла данных $name")).use { it.readBytes().decodeToString() }

    fun rows(name: String, sep: Char): List<List<String>> = text(name).lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { l -> (if (sep == '=') l.substringBefore('#') else l).split(sep).map { it.trim() } }.toList()

    fun ym(s: String): Long = YearMonth.parse(s.take(7)).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

object Catalog {
    private val codes = mapOf(
        "sa" to "samsung", "ap" to "apple", "xi" to "xiaomi", "op" to "oppo", "re" to "realme", "on" to "oneplus", "vi" to "vivo",
        "ho" to "honor", "hu" to "huawei", "te" to "tecno", "in" to "infinix", "it" to "itel", "mo" to "motorola", "go" to "google", "no" to "nothing",
        "hm" to "hmd", "so" to "sony", "zt" to "zte", "sh" to "sharp", "tc" to "tcl", "la" to "lava", "fa" to "fairphone", "fc" to "fairphone",
        "ul" to "ulefone", "do" to "doogee", "bl" to "blackview", "ok" to "oukitel", "ot" to "other",
    )

    val countries: List<Country> by lazy {
        val cities = Res.text("cities.txt").lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.associate { l ->
            l.substringBefore(':') to l.substringAfter(':').split(';').map { c ->
                val p = c.split(',')
                City(p[0], p[1].toDouble(), p[2].toDouble(), p[3].toDouble())
            }
        }
        Res.rows("countries.txt", '|').mapIndexed { i, r ->
            Country(
                i, r[0], r[1], r[2], r[3].toDouble(), r[4].toDouble(), ZoneId.of(r[5]), r[6].toDouble(), r[7].toDouble(), r[8].toDouble(),
                r[9].toDouble(), r[10].toDouble() / 100, r[11].toDouble(), r[12].split(',').filter { it.isNotEmpty() }.toSet(),
                r[13].split(' ').filter { it.isNotEmpty() }.associate { codes.getValue(it.take(2)) to it.drop(2).toDouble() },
                cities.getValue(r[0]),
            )
        }
    }
    val nC: Int by lazy { countries.size }
    val countryIdx: Map<String, Int> by lazy { countries.associate { it.code to it.i } }

    /** Контур, который переходит линию перемены дат (Чукотка, Фиджи), делится на две части по краям карты. */
    fun cutDateLine(r: FloatArray): List<FloatArray> {
        val n = r.size / 2
        if ((0 until n).none { kotlin.math.abs(r[(it + 1) % n * 2] - r[it * 2]) > 180 }) return listOf(r)
        val lon = FloatArray(n); lon[0] = r[0]
        for (i in 1 until n) { var d = r[i * 2] - r[i * 2 - 2]; if (d > 180) d -= 360 else if (d < -180) d += 360; lon[i] = lon[i - 1] + d }
        val edge = if (lon.max() > 180) 180f else -180f
        fun side(keep: (Float) -> Boolean, shift: Float): FloatArray {
            val out = ArrayList<Float>()
            for (i in 0 until n) {
                val j = (i + 1) % n; val x = lon[i]; val y = r[i * 2 + 1]
                if (keep(x)) { out += x + shift; out += y }
                if (keep(x) != keep(lon[j])) { out += edge + shift; out += y + (r[j * 2 + 1] - y) * (edge - x) / (lon[j] - x) }
            }
            return out.toFloatArray()
        }
        val inside = if (edge > 0) side({ it <= edge }, 0f) else side({ it >= edge }, 0f)
        val beyond = if (edge > 0) side({ it > edge }, -360f) else side({ it < edge }, 360f)
        return listOf(inside, beyond).filter { it.size >= 6 }
    }

    /** Контуры стран: плоские массивы долгота, широта. */
    val shapes: Map<String, List<FloatArray>> by lazy {
        Res.rows("map.txt", '|').associate { r ->
            r[0] to r[1].split(';').flatMap { p ->
                val pts = p.trim().split(' ')
                cutDateLine(FloatArray(pts.size * 2) { k -> pts[k / 2].split(',')[k % 2].toFloat() / 10f })
            }
        }
    }

    val futures: List<ChipFuture> by lazy {
        Res.rows("futurechips.txt", '|').map { ChipFuture(it[0], it[1], it[2].toInt(), it[3].toInt(), it[4].toDouble() / 100, it[5].toDouble() / 100) }
    }
    private val chipSeeds: List<ChipInfo> by lazy {
        Res.rows("chips.txt", '|').map { r ->
            ChipInfo(r[0], r[1], r[2], Res.ym(r[3].replace('.', '-')), r[4].toInt(), r[5].toDouble(), r[6].toInt(), r[7].toInt(), r[8].toDouble(), r[9].toDouble(), r[10] == "1")
        }
    }

    /** Реальные чипы и их вымышленные наследники до 2045 года (появляются по дате). */
    val chips: List<ChipInfo> by lazy {
        val byId = chipSeeds.associateBy { it.id }
        val out = chipSeeds.toMutableList()
        for (f in futures) {
            var prev = byId.getValue(f.base)
            for (y in 0..18) {
                val n = f.next + y
                val year = 2027 + y - if (f.month == 12) 0 else 0
                val nm = when { year >= 2036 -> 1; year >= 2031 -> 1; else -> 2 }
                val g = f.grow * Math.pow(0.94, y.toDouble())
                val c = ChipInfo(
                    "${f.base}_$n", f.pattern.replace("{n}", "$n"), prev.maker, Res.ym("%04d-%02d".format(year, f.month)), minOf(prev.nm, if (prev.nm <= 2) nm else prev.nm - if (y % 3 == 2) 1 else 0),
                    prev.antutu * (1 + g), (prev.single * (1 + g * 0.55)).toInt(), (prev.multi * (1 + g * 0.8)).toInt(),
                    prev.price * (1 + f.priceGrow * 0.6), prev.heat, prev.g5,
                )
                out += c
                prev = c
            }
        }
        out
    }
    val chipById: Map<String, ChipInfo> by lazy { chips.associateBy { it.id } }

    val comps: List<Comp> by lazy {
        Res.rows("components.txt", '|').map { r ->
            // У части строк нет отдельного поля свойства качества-надёжности: разбираем с конца.
            val note = r.last()
            Comp(r[0], r[1], r[2], r[3], r[4].toInt(), r[5].toDouble(), r[6].toDouble().toInt(), r[7].toDouble(), r.getOrNull(8)?.toDoubleOrNull() ?: 0.0, note)
        }
    }
    val compById: Map<String, Comp> by lazy { comps.associateBy { it.id } }
    fun comps(kind: String) = comps.filter { it.kind == kind }

    val modules: List<ModuleInfo> by lazy {
        Res.rows("modules.txt", '|').mapIndexed { i, r ->
            ModuleInfo(i, r[0], r[1] == "app", r[2], r[3].toInt(), r[4].split(',').associate { it.substringBefore('=') to it.substringAfter('=').toDouble() }, r[5].split(','), r[6].split('/'))
        }
    }
    val moduleIdx: Map<String, Int> by lazy { modules.associate { it.id to it.i } }
    val faults: List<FaultInfo> by lazy {
        Res.rows("faults.txt", '|').mapIndexed { i, r ->
            FaultInfo(i, r[0], r[1] == "hw", r[2], r[3], r[4].toDouble(), r[5].toDouble(), r[6].toDouble(), r[7].toDouble(), r[8].toDouble(), r[9].split(','), r[10].split(','), r[11])
        }
    }
    /** Какие модули лечат поломку. */
    val healers: Array<IntArray> by lazy { Array(faults.size) { f -> modules.filter { faults[f].id in it.heals }.map { it.i }.toIntArray() } }
    val faultIdx: Map<String, Int> by lazy { faults.associate { it.id to it.i } }
    val lines: List<LineInfo> by lazy {
        Res.rows("lines.txt", '|').mapIndexed { i, r ->
            LineInfo(i, r[0], r[1], r[2].toInt(), r[3].toInt(), r[4].take(2).toInt(), r[4].takeLast(2).toInt(), r[5].toInt(), r[6], r[7].split(','))
        }
    }
    val os: List<OsSeed> by lazy {
        Res.rows("osversions.txt", '|').map { r -> OsSeed(r[0], r[1].toInt(), Res.ym(r[2]), r[3].toDouble(), r[4].toDouble(), r[5].toDouble(), r[6]) }
    }
    val brands: List<BrandInfo> by lazy {
        val sh = Res.rows("shells.txt", '|').associate { r -> r[0] to r[1].split(',').associate { it.substringBefore('=').toInt() to it.substringAfter('=') } }
        Res.rows("brands.txt", '|').map { r ->
            BrandInfo(
                r[0], r[1], r[2], r[3], r[4].toInt(), r[5].toLong(16), r[6].toDouble(), r[7].toDouble(), r[8].toDouble(), r[9].toDouble(), r[10],
                r[13].toInt(), r[14].toDouble(), r[15].toDouble(), r[16], r[17] != "active", r[18], r[19], r[20].split(','), sh[r[0]] ?: emptyMap(),
            )
        }
    }

    val models: List<ModelSeed> by lazy { Seeds.models() + Seeds.olds() }
    val shipHistory: List<Pair<String, Map<String, Double>>> by lazy {
        Res.rows("history.txt", '|').map { r -> r[0] to r[1].split(' ').associate { it.substringBefore('=') to it.substringAfter('=').toDouble() } }
    }

    /** Подогреть всё сразу в фоне при старте. */
    fun warm() { countries; chips; comps; modules; faults; lines; os; brands; models; shipHistory }
}
