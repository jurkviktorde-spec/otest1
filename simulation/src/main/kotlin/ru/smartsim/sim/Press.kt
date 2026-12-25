package ru.smartsim.sim

import kotlin.math.max
import kotlin.math.min

/** Заготовки текстов: файл «метка|текст». */
class Texts(file: String) {
    private val map: Map<String, List<Pair<Int, String>>> = Res.text(file).lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
        .mapIndexed { i, l -> Triple(l.substringBefore('|'), i, l.substringAfter('|')) }.groupBy({ it.first }, { it.second to it.third })
    val size = map.values.sumOf { it.size }
    fun has(tag: String) = tag in map
    fun tags() = map.keys

    /** Выбрать заготовку, которой не было в этом часовом блоке. */
    fun pick(w: World, tag: String, h: Long, t: Long): Pair<Int, String> {
        val l = map[tag] ?: map.getValue("any")
        val start = ((h ushr 7) % l.size).toInt()
        val from = Press.block(t)
        for (k in l.indices) {
            val x = l[(start + k) % l.size]
            var used = false
            for (i in w.reviews.indices.reversed()) { val r = w.reviews[i]; if (r.t < from) break; if (r.tpl == x.first) { used = true; break } }
            if (!used) return x
        }
        return l[start]
    }
}

object Press {
    val reviews by lazy { Texts("reviews.txt") }
    val outlets = listOf("GSMArena", "The Verge", "Android Authority", "Notebookcheck", "MKBHD", "Tom's Guide", "Engadget")
    val osOutlets = listOf("9to5Google", "Android Police", "The Verge", "Ars Technica", "XDA", "ZDNET")
    val catNames = listOf("Экран", "Скорость", "Камера", "Батарея", "Корпус", "Связь и мелочи")

    /** Насколько каждое направление лучше или хуже телефонов за те же деньги. */
    fun compare(e: Engine, m: Model): DoubleArray {
        val near = e.w.models.filter { !it.old && it.id != m.id && it.release <= m.release + 10 * DAY && it.release > m.release - 500 * DAY && it.price0 in m.price0 * 0.72..m.price0 * 1.35 }
        val c = e.eval(m).cats
        if (near.size < 3) { val x = e.expected(m.price0, m.release); return DoubleArray(6) { c[it] - x } }
        val a = DoubleArray(6)
        for (n in near) { val o = e.eval(n).cats; for (i in 0..5) a[i] += o[i] / near.size }
        val bonus = doubleArrayOf(0.0, (m.qa[3] - 1) * 14, (m.qa[1] - 1) * 34, (m.qa[2] - 1) * 30, (m.qa[0] - 1) * 36, 0.0)
        return DoubleArray(6) { c[it] - a[it] + bonus[it] }
    }

    fun verdict(e: Engine, m: Model): Int {
        val ev = e.eval(m)
        val cmp = compare(e, m)
        val rel = cmp[0] * .18 + cmp[1] * .19 + cmp[2] * .24 + cmp[3] * .17 + cmp[4] * .13 + cmp[5] * .09
        val abs = (ev.overall - 60) * 0.10
        val soft = (m.qa[3] - 1) * 26 + (e.w.vers[m.verAtSale].quality - 78) * 0.25
        val bug = m.bugs.sumOf { it.share * e.w.bugs[it.bug].perYear } / 550
        val issues = max(0.0, ev.heat - 72) * 0.18 + max(0.0, 45 - ev.strength) * 0.08
        val fresh = if (m.spec.form.fold) 1.5 else 0.0
        val noise = (Rnd.u(e.w.seed, 8100, m.id.toLong()) - 0.5) * 5
        return Math.round(76.5 + rel * 0.95 + abs + soft + fresh + noise - bug - issues).toInt().coerceIn(18, 98)
    }

    private val topics = listOf("screen", "speed", "camera", "battery", "body", "link")
    private val plus = mapOf("screen" to "Экран лучше соседей по цене", "speed" to "Быстрее конкурентов", "camera" to "Снимает лучше своей цены", "battery" to "Держит заряд дольше других", "body" to "Приятно держать в руке", "link" to "Уверенная связь и звук", "polish" to "Софт вылизан", "design" to "Красивый дизайн", "even" to "Ровный телефон без ярких провалов")
    private val minus = mapOf("screen" to "Экран слабее, чем ждёшь за эти деньги", "speed" to "Медленнее соседей по цене", "camera" to "Камера отстаёт от конкурентов", "battery" to "Батарея садится раньше других", "body" to "Корпус кажется дешевле цены", "link" to "Связь и звук простые", "heat" to "Заметно греется", "raw" to "Прошивка сырая", "clean" to "Серьёзных минусов не нашли")

    /** Темы, за которые телефон хвалят и ругают, от самой заметной. */
    private fun themes(e: Engine, m: Model): Pair<List<String>, List<String>> {
        val c = compare(e, m)
        val p = c.indices.filter { c[it] > 2.5 }.sortedByDescending { c[it] }.take(3).map { topics[it] }.toMutableList()
        val n = c.indices.filter { c[it] < -2.5 }.sortedBy { c[it] }.take(3).map { topics[it] }.toMutableList()
        if (e.eval(m).heat > 74) n += "heat"
        if (m.qa[3] < 0.95) n += "raw"
        if (m.qa[3] > 1.1) p += "polish"
        if (m.qa[0] > 1.1) p += "design"
        if (p.isEmpty()) p += "even"
        if (n.isEmpty()) n += "clean"
        return p to n
    }
    fun reasons(e: Engine, m: Model): Pair<List<String>, List<String>> = themes(e, m).let { (p, n) -> p.map { plus.getValue(it) } to n.map { minus.getValue(it) } }

    /** Голоса изданий: у каждого свои любимые темы и свои слова, поэтому на экране оценок фразы не повторяются. */
    private val voices: Map<String, Map<String, List<String>>> by lazy { Res.text("press.txt").lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('|') }.groupBy({ it[0] }, { it[1] to it.drop(2) }).mapValues { it.value.toMap() } }

    /** О чём напишет издание номер [k]: любимая тема, о которой другие ещё не писали, иначе самая заметная. */
    private fun quote(e: Engine, m: Model, k: Int, good: Boolean): String {
        val v = voices.getValue(outlets[k]); val (p, n) = themes(e, m); val sign = if (good) "+" else "-"; val list = if (good) p else n; val ev = e.eval(m)
        val fill = { s: String -> s.replace("{h}", Fmt.num(ev.hours)).replace("{mah}", Fmt.grouped(m.spec.mah.toLong())).replace("{nits}", Fmt.grouped(m.spec.nits.toLong())).replace("{w}", ev.weight.toString()) + "." }
        fun taken(t: String) = m.pressBy.count { x -> val o = voices[x.outlet]; o?.get(t + sign)?.any { fill(it) == x.quote } == true }
        val love = v.getValue("любит")[0].split(',')
        val t = list.sortedWith(compareBy<String> { taken(it) }.thenBy { love.indexOf(it).let { i -> if (i < 0) 9 else i } }.thenBy { list.indexOf(it) }).first()
        val l = v.getValue(t + sign); return fill(l[Rnd.int(l.size, e.w.seed, 8250, m.id.toLong(), k.toLong())])
    }

    fun score(e: Engine, mid: Int, k: Int) {
        val m = e.w.models[mid]
        if (k >= outlets.size) return
        val base = verdict(e, m)
        val s = if (k == outlets.size - 1) (base * outlets.size - m.pressBy.sumOf { it.score }).coerceIn(base - 7, base + 7).coerceIn(12, 99) else (base + Rnd.int(11, e.w.seed, 8200, mid.toLong(), k.toLong()) - 5).coerceIn(12, 99)
        val good = s >= base - 1 && base >= 68 || base >= 88
        m.pressBy = m.pressBy + PressScore(outlets[k], s, quote(e, m, k, good), e.w.t)
        if (k == outlets.size - 1) {
            m.press = Math.round(m.pressBy.map { it.score }.average()).toInt()
            m.pressCats = compare(e, m).map { (78 + it * 1.1).toInt().coerceIn(20, 99) }
            e.market { }
            if (m.brand == e.w.player) e.notice(1, "${m.name}: ${m.press} из 100", if (m.press >= 88) "Пресса в восторге. Продажи ускоряются." else if (m.press >= 75) "Хорошие оценки. Есть что улучшить." else "Обозреватели недовольны. Посмотри, что не понравилось.", "launch", m.id, "press")
            News0.scores(e, m)
        }
        e.rev++
    }

    fun osScore(e: Engine, ver: Int, k: Int) {
        val v = e.w.vers[ver]
        if (k == 5) {
            v.press = Math.round(osCats(e, v).average()).toInt().coerceIn(20, 98)
            if (v.brand == e.w.player) e.notice(1, "${v.shell}: ${v.press} из 100", "Обозреватели оценили новую систему.", "os", ver, "ospress")
            News0.osScores(e, v)
        }
        e.rev++
    }
    val osCatNames = listOf("Дизайн", "Скорость", "Батарея", "Стабильность", "Новые функции")
    fun osCats(e: Engine, v: OsVer): List<Int> {
        val bug = e.w.bugs.filter { it.source == v.shell && it.brand == v.brand }.sumOf { it.perYear } / 420
        return listOf(v.design, v.speed - bug * .3, v.battery - bug * .5, v.stability - bug, v.features).map { Math.round(it + 3).toInt().coerceIn(15, 99) }
    }
    fun osPressList(e: Engine, v: OsVer): List<Pair<String, Int>> = osOutlets.mapIndexed { i, o -> o to ((if (v.press > 0) v.press else osCats(e, v).average().toInt()) + Rnd.int(9, e.w.seed, 8300, v.id.toLong(), i.toLong()) - 4).coerceIn(10, 99) }

    fun block(t: Long) = Math.floorDiv(t, HOUR) * HOUR

    // ---------- отзывы людей ----------
    private val first = listOf("Аня", "Илья", "Марко", "Лусия", "Джейк", "Приянка", "Вэй", "Юки", "Омар", "Фатима", "Том", "Клара", "Рави", "Нгози", "Диего", "Сара", "Лена", "Паша", "Мин-джун", "Айгуль", "Пьер", "Ханна", "Карлос", "Зейнеп", "Кваме", "Эмма", "Лукас", "Софи", "Тимур", "Оля", "Мехмет", "Чинара", "Андрес", "Грета", "Хасан", "Мэй", "Ян", "Рита", "Бруно", "Ида")
    fun person(h: Long): String = first[((h ushr 9) % first.size).toInt()] + " " + "АБВГДЕЖЗИКЛМНОПРСТУФХЧШЭЮЯ"[((h ushr 23) % 26).toInt()] + "."

    fun tick(e: Engine, t: Long) {
        val w = e.w
        if (w.player < 0) return
        val h = Rnd.h(w.seed, 9000, t / 1000)
        val u = (h ushr 11) * (1.0 / (1L shl 53))
        val mine = u < 0.86
        val pool = w.models.filter { (it.brand == w.player) == mine && e.active(it.id) > 0 && (mine || !it.old) }
        if (pool.isEmpty()) return
        val wt = DoubleArray(pool.size) { i -> val m = pool[i]; Math.pow(e.active(m.id).toDouble(), 0.55) * (if (w.t - m.release < 60 * DAY) 4 else 1) * (if (m.old) 0.4 else 1.0) }
        val m = pool[weighted(wt, Rnd.u(w.seed, 9001, t / 1000))]
        // Иногда люди пишут об отдельном приложении или системе
        val r = Rnd.u(w.seed, 9002, t / 1000)
        write(e, m, t, h, if (r < 0.14) 1 else if (r < 0.30) 2 else 0, keep = true)
        trim(w, t)
        if (Rnd.u(w.seed, 9003, t / 1000) < 0.06) reconsider(e, h)
    }

    private fun trim(w: World, t: Long) {
        val old = t - Bal.d("reviewsKeep").toLong() * Bal.d("reviewEverySec").toLong() * SEC
        w.reviews.removeAll { it.t < old && it.reply.isEmpty() && (it.id >= 0 || it.t < t - 30 * DAY) }
        while (w.reviews.size > 1400) w.reviews.removeAt(0)
    }
    fun weighted(wt: DoubleArray, u: Double): Int { val s = wt.sum(); var x = u * s; for (i in wt.indices) { x -= wt[i]; if (x <= 0) return i }; return wt.lastIndex }

    fun burst(e: Engine, mid: Int, k: Int) { val m = e.w.models[mid]; if (e.active(mid) > 0) write(e, m, e.w.t, Rnd.h(e.w.seed, 9100, mid.toLong(), k.toLong()), 0, true, burst = true) }
    fun osBurst(e: Engine, a: Int, k: Int) {
        val w = e.w
        if (k > 0) {
            val v = w.vers[a]
            val pool = w.models.filter { m -> m.brand == v.brand && w.installs[m.id].orEmpty().any { it.ver == a && it.cnt.sum() > 0 } }.ifEmpty { return }
            val h = Rnd.h(w.seed, 9200, a.toLong(), k.toLong())
            write(e, pool[((h ushr 13) % pool.size).toInt()], w.t, h, 2, true, burst = true, ver = a)
        } else {
            val r = w.rollouts.firstOrNull { it.id == a } ?: return
            val ms = r.per.filter { it.value > 0 }.keys.toList().ifEmpty { return }
            val h = Rnd.h(w.seed, 9300, a.toLong(), k.toLong())
            write(e, w.models[ms[((h ushr 13) % ms.size).toInt()]], w.t, h, if (r.modules.isNotEmpty() && r.toVer < 0) 1 else 2, true, burst = true, module = r.modules.getOrElse(((h ushr 5) % max(1, r.modules.size)).toInt()) { -1 }, ro = r)
        }
    }

    private fun stars(sat: Double, h: Long): Int {
        // распределение вокруг довольства: у хороших телефонов тоже бывают единицы
        val u = Rnd.u(h, 5); val v = Rnd.u(h, 6)
        val x = sat + (u + v - 1) * 46
        return when { x > 74 -> 5; x > 58 -> 4; x > 44 -> 3; x > 30 -> 2; else -> 1 }
    }

    private fun write(e: Engine, m: Model, t: Long, h: Long, mode: Int, keep: Boolean, burst: Boolean = false, ver: Int = -1, module: Int = -1, ro: Rollout? = null) {
        val w = e.w
        val act = e.active(m.id); if (act <= 0) return
        val cs = e.activeByCountry(m.id)
        val c = weighted(DoubleArray(cs.size) { cs[it] * (0.3 + Season.intensity(Season.offsetMs(Catalog.countries[it], t), t)) }, Rnd.u(h, 1))
        val l = Faults.live(e, m)
        var fault = -1
        var dev = Devices.pick(e, m, c, Rnd.u(h, 2)) ?: return
        val off = m.offAt(c)
        if (off > 0 && Rnd.u(h, 3) < off) {
            val tp = reviews.pick(w, "off", h, t)
            add(w, Review(if (burst) -(h ushr 34).toInt() - 1 else (t / 60_000).toInt(), m.brand, m.id, -1, -1, 1, c, person(h), dev.months, tp.second.replace("{m}", m.name).replace("{b}", w.brands[m.brand].name).replace("{c}", dev.city), t, dev.key, tpl = tp.first))
            return
        }
        val st0 = stars(m.sat + (if (ver >= 0) (w.vers[ver].quality - 80) * 1.2 - max(0.0, e.osMix(m).weight - 60) * 0.3 else 0.0), h)
        if (st0 <= 3 || Rnd.u(h, 4) < 0.08) {
            // ищем владельца, с которым поломка случилась на самом деле
            for (k in 0..27) {
                val d = Devices.pick(e, m, c, Rnd.u(h, 40 + k.toLong())) ?: break
                val f = d.faults.filter { mode == 0 || !Catalog.faults[it].hw }.maxByOrNull { Catalog.faults[it].severity }
                if (f != null) { dev = d; fault = f; break }
            }
        }
        val b = w.brands[m.brand]
        val inst = Devices.verOf(e, dev)
        val tag: String; var stars = st0; var wish = ""; var mod = module
        when {
            fault >= 0 -> { tag = "f_" + Catalog.faults[fault].id; stars = min(st0, if (Catalog.faults[fault].severity >= 7) 2 else 3) }
            mode == 1 -> { if (mod < 0) mod = Rnd.int(47, h, 7); val q = b.modQ[mod] + m.modQ[mod] * 2; stars = if (q + Rnd.u(h, 8) * 40 > 82) 5 else if (q + Rnd.u(h, 8) * 40 > 66) 4 else 3; tag = if (stars >= 4) "app_good" else "app_bad"; if (stars < 4) wish = Catalog.modules[mod].notes[Rnd.int(Catalog.modules[mod].notes.size, h, 9)] }
            mode == 2 -> { tag = if (stars >= 4) "os_good" else if (l.smooth < 45) "os_slow" else "os_bad"; if (stars < 4) wish = "Вернуть удобную шторку" }
            stars >= 4 -> {
                val cmp = compare(e, m); val best = cmp.indices.maxByOrNull { cmp[it] + Rnd.u(h, 60 + it.toLong()) * 9 }!!
                tag = if (Rnd.u(h, 10) < 0.30) "good" else if (Rnd.u(h, 10) < 0.38) "fun" else listOf("g_screen", "g_perf", "g_photo", "g_battery", "g_build", "g_conn")[best]
            }
            else -> {
                val cmp = compare(e, m); val bad = cmp.indices.minByOrNull { cmp[it] + Rnd.u(h, 70 + it.toLong()) * 9 }!!
                tag = if (stars == 3 && Rnd.u(h, 11) < 0.35) "mid" else listOf("b_screen", "b_perf", "b_photo", "b_battery", "b_build", "b_conn")[bad]
                if (bad == 2) { mod = 22; wish = "Живые цвета" } else if (bad == 3) { mod = 26; wish = "Больше часов без розетки" } else if (bad == 1) { mod = 28; wish = "Приложения открываются быстрее" }
            }
        }
        val v = w.vers[inst]
        val tp = reviews.pick(w, tag, h, t)
        val text = tp.second
            .replace("{m}", m.name).replace("{b}", b.name).replace("{c}", dev.city).replace("{v}", v.shell).replace("{mo}", monthsText(dev.months))
            .replace("{a}", if (mod >= 0) Catalog.modules[mod].name else "Камера").replace("{h}", Fmt.num(l.hours, 0)).replace("{p}", Fmt.price(m.price))
            .replace("{bh}", "${dev.health}%").replace("{mah}", Fmt.grouped(m.spec.mah.toLong())).replace("{r}", rival(e, m, h))
        add(w, Review(if (burst) -(h ushr 34).toInt() - 1 else (t / 60_000).toInt(), m.brand, m.id, if (mode == 2) inst else -1, if (mode == 1) mod else -1, stars, c, person(h), dev.months, text, t, dev.key, fault, wish = wish, tpl = tp.first))
    }
    /** «Чего хотят люди»: просьбы из свежих отзывов, пока их не взяли в обновление. */
    fun wishes(e: Engine): List<Wish> {
        val w = e.w; val out = HashMap<Int, Wish>()
        val k = max(1.0, e.brandActive(w.player) / 60_000.0)
        for (r in w.reviews) {
            if (r.brand != w.player || r.wish.isEmpty()) continue
            val mod = when { r.module >= 0 -> r.module; r.ver >= 0 -> 20; r.wish == "Живые цвета" -> 22; r.wish == "Больше часов без розетки" -> 26; else -> 28 }
            if (w.taken.any { it.module == mod && it.t > r.t }) continue
            out.getOrPut(mod) { Wish(mod, r.wish, 0.0) }.votes += k
        }
        return out.values.sortedByDescending { it.votes }
    }
    fun monthsText(n: Int) = if (n <= 0) "несколько дней" else if (n < 12) "$n ${Fmt.plural(n.toLong(), "месяц", "месяца", "месяцев")}" else { val y = n / 12; "$y ${Fmt.plural(y.toLong(), "год", "года", "лет")}" }
    private fun rival(e: Engine, m: Model, h: Long): String { val l = e.w.models.filter { it.onSale && it.brand != m.brand && it.price in m.price * 0.6..m.price * 1.6 }; return if (l.isEmpty()) "другой телефон" else l[Rnd.int(l.size, h, 14)].name }

    private fun add(w: World, r: Review) { if (w.reviews.none { it.id == r.id }) w.reviews += r }

    /** После исправления часть людей меняет оценку. */
    private fun reconsider(e: Engine, h: Long) {
        val w = e.w
        val i = w.reviews.indexOfLast { it.fault >= 0 && it.was == 0 && it.stars <= 3 && it.t >= block(w.t) && w.t - it.t > 15 * MIN && Devices.byKey(e, it.device)?.faults?.contains(it.fault) == false }
        if (i < 0) return
        val r = w.reviews[i]
        w.reviews[i] = r.copy(stars = min(5, r.stars + 2), was = r.stars, text = r.text + " UPD: " + reviews.pick(w, "fixed", h, w.t).second)
    }
}
