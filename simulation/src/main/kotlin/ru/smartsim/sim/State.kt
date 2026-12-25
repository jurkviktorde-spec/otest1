package ru.smartsim.sim

import kotlinx.serialization.Serializable

/** Ряд «день → значение». Старая половина прореживается, поэтому размер ограничен. */
@Serializable
class Series(var day: IntArray = IntArray(16), var v: FloatArray = FloatArray(16), var n: Int = 0) {
    fun put(d: Int, x: Double) {
        if (n > 0 && day[n - 1] == d) { v[n - 1] = x.toFloat(); return }
        if (n == day.size) {
            if (n >= 1024) {
                var k = 0
                for (i in 0 until n) if (i >= n / 2 || i % 2 == 0) { day[k] = day[i]; v[k] = v[i]; k++ }
                n = k
            } else { day = day.copyOf(n * 2); v = v.copyOf(n * 2) }
        }
        day[n] = d; v[n] = x.toFloat(); n++
    }
    fun last(): Double = if (n == 0) 0.0 else v[n - 1].toDouble()
    fun at(d: Int): Double {
        if (n == 0 || d < day[0]) return 0.0
        var lo = 0; var hi = n - 1
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (day[m] <= d) lo = m else hi = m - 1 }
        return v[lo].toDouble()
    }
}

/** Партия: телефоны одной модели, проданные за один период с одного завода. */
@Serializable
class Batch(val model: Int, val t: Long, val factory: Int, val sold: LongArray, val act: LongArray, var defect: Int = -1, val rev: Int = 1) {
    @kotlinx.serialization.Transient var actSum: Long = -1
    fun active(): Long { if (actSum < 0) actSum = act.sum(); return actSum }
}

@Serializable
class Defect(
    val id: Int, val model: Int, val fault: Int, val perYear: Double, val cause: String, val factory: String, val supplier: String,
    val from: Long, var to: Long, var known: Boolean = false, var fixed: Double = 0.0, var stopped: Boolean = false,
    /** 0 ничего, 1 бесплатный ремонт, 2 отзыв */
    var plan: Int = 0,
)

@Serializable
class Inst(val ver: Int, val cnt: LongArray)

@Serializable
class Bug(val id: Int, val brand: Int, val fault: Int, val module: Int, val perYear: Double, val cause: String, val t: Long, val source: String, var known: Boolean = false, var fixing: Boolean = false)

@Serializable
class BugOn(val bug: Int, var share: Double, val country: Int = -1)

@Serializable
class OsVer(
    val id: Int, val brand: Int, val family: String, val major: Int, val minor: Int, val shell: String, val t: Long, val weight: Double,
    val design: Double, val speed: Double, val battery: Double, val stability: Double, val features: Double,
    val items: List<String> = emptyList(), var press: Int = 0, var custom: Boolean = false, val patchNote: String = "", val start: Boolean = false,
) {
    val quality get() = design * .18 + speed * .22 + battery * .22 + stability * .24 + features * .14
}

/** Чем живёт модель телефона во время игры. */
@Serializable
class Model(
    val id: Int, val brand: Int, val line: String, var name: String, var spec: PhoneSpec, val release: Long, val price0: Double, var price: Double,
    val weight: Double, val src: String, val old: Boolean = false, val real: Boolean = true, val byPlayer: Boolean = false,
    var onSale: Boolean = true, var endSale: Long = 0, var bias: Double = 0.0, var stock: Long = 0, var made: Long = 0, var soldBefore: Long = 0,
    var press: Int = 0, var pressBy: List<PressScore> = emptyList(), var countries: List<Int> = emptyList(), var ads: Double = 1.0, var hype: Double = 1.0,
    /** качество проработки: дизайн, камера, батарея, софт, надёжность; 1 = обычная */
    var qa: DoubleArray = doubleArrayOf(1.0, 1.0, 1.0, 1.0, 1.0),
    var modQ: FloatArray = FloatArray(47), var bugs: MutableList<BugOn> = mutableListOf(), var limits: FloatArray = FloatArray(LIMITS),
    var off: FloatArray = FloatArray(0), var locked: FloatArray = FloatArray(0),
    var fStock: DoubleArray = DoubleArray(NF), var fRate: DoubleArray = DoubleArray(NF), var fCum: DoubleArray = DoubleArray(NF), var fT: Long = 0,
    var sat: Double = 78.0, var stars: Double = 4.2, var fresh: Double = 0.7, var support: Long = 0, var verAtSale: Int = 0,
    var sales: Series = Series(), var returns: Double = 0.0, var repairs: Double = 0.0, var line2: Int = -1, var num: Int = 0,
    var priceLog: MutableList<PricePoint> = mutableListOf(), var orders: Long = 0, var preorders: Long = 0, var profit: Double = 0.0, var revenue: Double = 0.0,
    var highlights: List<String> = emptyList(), var pressCats: List<Int> = emptyList(), var supplierNote: String = "", var tests: Int = 0, var replied: Int = 0, var savedTrust: Double = 0.0,
    var tint: Int = 0, var revision: Int = 1, var pullQ: Double = 1.0,
    /** Доля телефонов, где выключен модуль (камера, NFC и так далее). */
    var fnOff: FloatArray = FloatArray(0),
    /** Бесплатный ремонт поломки до даты. */
    var free: MutableMap<Int, Long> = mutableMapOf(),
    /** Что исправлено ревизией: поломка → (номер ревизии, множитель частоты). */
    var revFix: MutableMap<Int, RevFix> = mutableMapOf(), var lostSales: Double = 0.0, var mile: Int = 0,
) {
    fun offAt(c: Int): Double = if (off.isEmpty()) 0.0 else off[c].toDouble()
    fun allowed(c: Int) = countries.isEmpty() || c in countries
}

const val LIMITS = 8
const val NF = 39
object Lim { const val CHARGE = 0; const val NO5G = 1; const val SAVE = 2; const val FN_OFF = 3; const val CAM = 4; const val PERF = 5; const val LOCK = 6; const val MSG = 7 }

@Serializable data class RevFix(val rev: Int, val k: Double)
/** Временное влияние на бренд: pull спрос, unit $ к себестоимости. country = -1 для всего мира. */
@Serializable data class Mod(val kind: String, val x: Double, val until: Long, val country: Int = -1)
@Serializable data class PressScore(val outlet: String, val score: Int, val quote: String, val t: Long)
@Serializable data class PricePoint(val t: Long, val price: Double)
@Serializable data class Factory(val name: String, val own: Boolean, val perDay: Long, val defect: Double, val extra: Double, val lines: Int = 1)

@Serializable
data class ShellStyle(
    val wall: Int = 0, val icon: Int = 0, val accent: Long = 0x3D6BFF, val font: Int = 0, val anim: Int = 1, val clock: Int = 0, val panel: Int = 0, val filled: Boolean = true,
)

@Serializable
class Brand(
    val id: Int, val key: String, var name: String, var color: Long, val group: String, val home: String, val family: String, var shell: String, val style: String, val strength: String,
    val founded: Int, var support: Int, var rep: Double, var loyalty: Double, var exited: Boolean, val chips: String, val custom: Boolean = false,
    var trust: Double = 80.0, var fit: Double = 1.0, var pull: DoubleArray = DoubleArray(0), var factories: MutableList<Factory> = mutableListOf(),
    /** выручка, себестоимость, разработка, реклама, гарантия, сервисы, налоги, логистика и зарплаты, потери, продано штук */
    var money: DoubleArray = DoubleArray(10), var shares: Double = 100.0, var modVer: IntArray = IntArray(47) { 10 }, var modQ: FloatArray = FloatArray(47) { 60f },
    var helpers: Int = 0, var look: ShellStyle = ShellStyle(), var lastMajor: Int = 0, var ads: Double = 1.0, var logo: String = "", var visited: Boolean = false,
    var days: MutableList<DoubleArray> = mutableListOf(), var record: Long = 0, var combos: MutableList<String> = mutableListOf(), var switchedAt: Long = 0, var mods: MutableList<Mod> = mutableListOf(), var base: DoubleArray = DoubleArray(0),
) {
    fun helper(k: Int) = helpers shr k and 1 == 1
}

object Help { const val DESIGN = 0; const val SOFT = 1; const val MAKE = 2; const val SELL = 3
    val names = listOf("Директор по дизайну", "Директор по софту", "Директор по производству", "Директор по продажам")
    val notes = listOf("Сам выпускает новые модели в привычные месяцы", "Сам выпускает ОС и исправляет ошибки", "Сам допечатывает тираж и следит за браком", "Сам меняет цены и запускает рекламу") }

@Serializable data class Ev(val t: Long, val seq: Int, val kind: String, val a: Int = 0, val b: Int = 0, val s: String = "")

@Serializable
data class Target(
    val brand: Int = -1, val model: Int = -1, val country: Int = -1, val ver: Int = -1, val minAge: Double = 0.0, val maxAge: Double = 0.0,
    val badBattery: Boolean = false, val faulty: Boolean = false, val percent: Int = 100, val beta: Boolean = false, val device: String = "", val form: Int = -1,
)
/** Сообщение, которое игрок отправил на экраны. */
@Serializable data class Msg(val id: Int, val t: Long, val target: Target, val text: String)
@Serializable class Saved(val name: String, val target: Target)

@Serializable
class Rollout(
    val id: Int, val brand: Int, val kind: String, val title: String, val notes: List<String>, val modules: List<Int>, val fixes: List<Int>, val toVer: Int, val target: Target,
    var mode: Int, val start: Long, val tested: Boolean, val force: Boolean, var total: Long = 0, var offered: Double = 0.0, var done: Long = 0, var failed: Long = 0, var state: Int = 0,
    var step: Int = 0, var newBugs: MutableList<Int> = mutableListOf(), var gain: Double = 0.0, var per: MutableMap<Int, Long> = mutableMapOf(), var tot: MutableMap<Int, Long> = mutableMapOf(),
    var before: DoubleArray = DoubleArray(5), var curve: Series = Series(), var auto: Boolean = false, var offeredT: Long = 0, var stopped: String = "", var ctry: LongArray = LongArray(0), var phase0: Double = 0.0,
)

@Serializable
class Job(val id: Int, val brand: Int, val kind: String, val title: String, val start: Long, var end: Long, val draft: Draft? = null, val upd: UpdateDraft? = null)

@Serializable
data class Draft(
    val name: String = "", val spec: PhoneSpec = PhoneSpec(), val price: Double = 499.0, val countries: List<Int> = emptyList(), val attention: List<Int> = listOf(3, 3, 3, 3, 3),
    val factory: Int = 0, val run: Long = 1_000_000, val channels: Int = 15, val ads: Int = 1, val highlights: List<String> = emptyList(), val tone: Int = 0, val idea: Int = 0,
    val line: String = "", val base: Int = -1, val tested: Int = 0, val variants: List<String> = emptyList(),
)

@Serializable
data class UpdateDraft(
    val kind: String = "app", val title: String = "", val modules: List<Int> = emptyList(), val fixes: List<Int> = emptyList(), val target: Target = Target(), val mode: Int = 1,
    val tested: Boolean = false, val force: Boolean = false, val notes: List<String> = emptyList(), val name: String = "", val features: List<String> = emptyList(), val look: ShellStyle? = null, val focus: Int = 0,
)

@Serializable
class Ready(val id: Int, val brand: Int, val draft: Draft, val t: Long, val qa: DoubleArray, val combo: String = "", /** Назначенная дата старта продаж, 0 = ещё не показан. */ var at: Long = 0)

@Serializable
data class Review(
    val id: Int, val brand: Int, val model: Int, val ver: Int, val module: Int, val stars: Int, val country: Int, val author: String, val months: Int, val text: String, val t: Long,
    val device: String = "", val fault: Int = -1, val reply: String = "", val wish: String = "", val was: Int = 0, val tpl: Int = -1,
)

@Serializable
data class News(val id: Int, val t: Long, val kind: String, val title: String, val text: String, val brand: Int = -1, val model: Int = -1, val event: Int = -1, val big: Boolean = false, val outlet: String = "", val value: Double = 0.0)

@Serializable data class Notice(val id: Int, val t: Long, val level: Int, val title: String, val text: String, val action: String = "", val arg: Int = -1, val kind: String = "")

@Serializable
class Event(
    val id: Int, val key: String, val t: Long, val title: String, val text: String, val brand: Int, val model: Int, val country: Int, val options: List<String>, val results: List<String>,
    val power: Double, var chosen: Int = -1, var end: Long = 0, val effects: List<String> = emptyList(), val decideBy: Long = 0, val auto: Int = 0, var outcome: String = "", var cost: Double = 0.0,
)

@Serializable class Offed(val id: Int, val t: Long, val target: Target, val title: String, val count: Long, var active: Boolean = true, val kind: String = "off")
@Serializable data class Wish(val module: Int, val text: String, var votes: Double, var taken: Boolean = false)
/** Когда просьбу взяли в работу: старые отзывы с ней больше не считаются. */
@Serializable data class Taken(val module: Int, val t: Long)

/** Личная история одного телефона. */
@Serializable
class Own(
    val key: String, var fav: Boolean = false, var off: Int = 0, var locked: Boolean = false, var bootAt: Long = 0, var healed: MutableList<Int> = mutableListOf(), var limits: MutableList<Int> = mutableListOf(),
    var note: String = "", var ver: Int = -1, var log: MutableList<LogLine> = mutableListOf(), var message: String = "", var swapped: Boolean = false, var wiped: Long = 0, var healT: Long = 0, var alias: String = "",
)
@Serializable data class LogLine(val t: Long, val text: String)

@Serializable data class Settings(val crises: Int = 1, val rivals: Int = 1, val demand: Int = 1, val events: Boolean = true, val allBrands: Boolean = true, val autoStop: Boolean = true, val autoStopAt: Double = 2.0, val autoFixPatch: Boolean = false, val autoReprint: Boolean = false)

@Serializable class Flow(val from: Int, val to: Int, var n: Double)
@Serializable class Goal(val id: String, var title: String, var text: String, var done: Long = 0, var on: Boolean = false, var a: Int = 0, val b: Int = 0, val x: Double = 0.0)

/** План дня: base отгружено к моменту t0, plan будет к концу суток, done уже учтено в мире. */
@Serializable
class PlanRow(val model: Int, val plan: LongArray, val done: LongArray, val base: LongArray, val t0: Long) {
    fun at(c: Int, p: Double, p0: Double): Long =
        if (p >= 1.0) plan[c] else if (p0 >= 1.0) base[c] else base[c] + ((plan[c] - base[c]) * ((p - p0) / (1 - p0)).coerceIn(0.0, 1.0)).toLong()
}

@Serializable
class World(
    val seed: Long, var t: Long = 0, var created: Long = 0, var player: Int = -1, var settings: Settings = Settings(),
    val brands: MutableList<Brand> = mutableListOf(), val models: MutableList<Model> = mutableListOf(), val batches: MutableList<Batch> = mutableListOf(),
    val installs: MutableMap<Int, MutableList<Inst>> = mutableMapOf(), val vers: MutableList<OsVer> = mutableListOf(),
    val bugs: MutableList<Bug> = mutableListOf(), val defects: MutableList<Defect> = mutableListOf(),
    val queue: MutableList<Ev> = mutableListOf(), var seq: Int = 0, var ids: Int = 1,
    val rollouts: MutableList<Rollout> = mutableListOf(), val jobs: MutableList<Job> = mutableListOf(), val ready: MutableList<Ready> = mutableListOf(),
    val reviews: MutableList<Review> = mutableListOf(), val news: MutableList<News> = mutableListOf(), val notices: MutableList<Notice> = mutableListOf(), val events: MutableList<Event> = mutableListOf(),
    val offed: MutableList<Offed> = mutableListOf(), val own: MutableMap<String, Own> = mutableMapOf(), val groups: MutableList<Saved> = mutableListOf(),
    val hist: MutableMap<String, Series> = mutableMapOf(), val hours: MutableMap<String, LongArray> = mutableMapOf(), var hourDay: Int = 0,
    var plan: MutableList<PlanRow> = mutableListOf(), var planDay: Int = 0, var dram: Double = 1.0, var nand: Double = 1.0, var demandK: Double = 1.0, var retireK: Double = 1.0, var attract0: DoubleArray = DoubleArray(0),
    val lineNext: MutableMap<Int, Int> = mutableMapOf(), var flows: MutableList<Flow> = mutableListOf(), val taken: MutableList<Taken> = mutableListOf(), val goals: MutableList<Goal> = mutableListOf(),
    var usedText: MutableList<Int> = mutableListOf(), var techs: MutableList<String> = mutableListOf(), var gone: DoubleArray = DoubleArray(4), var ban: MutableMap<String, Long> = mutableMapOf(), var repairs: DoubleArray = DoubleArray(3), var firstShipped: Long = 0,
    var biasA: Double = 0.0, var biasB: Double = 0.0, var noticed: Long = 0, var baseFleet: Long = 0, var soldAll: Long = 0, var goneAll: Long = 0, var hashSalt: Int = 0, var soldQ: MutableMap<String, Double> = mutableMapOf(),
    var usedEvents: MutableList<String> = mutableListOf(), val msgs: MutableList<Msg> = mutableListOf(), var ranks: MutableList<Int> = mutableListOf(), var seen: Long = 0, var seenSold: Double = 0.0,
    /** На сколько игрок перемотал время: часы мира впереди часов телефона на столько миллисекунд. */
    var shift: Long = 0,
)
