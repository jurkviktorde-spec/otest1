package ru.smartsim.sim

import kotlin.math.abs
import kotlin.math.max

/** Новости. Каждая рождается из того, что уже случилось в мире, и ссылается на модель или бренд. */
object News0 {
    class Line(val i: Int, val title: String, val text: String)
    private val map: Map<String, List<Line>> by lazy {
        Res.text("news.txt").lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.mapIndexed { i, l -> val p = l.split('|'); p[0] to Line(i, p[1], p[2]) }.groupBy({ it.first }, { it.second })
    }
    val size get() = map.values.sumOf { it.size }
    fun tags() = map.keys
    /** Рубрики для фильтра ленты. */
    val rubrics = listOf("Все", "Телефоны", "Системы", "Поломки", "Рынок", "События")
    fun rubric(kind: String) = when (kind) {
        "launch", "score_hit", "score_mid", "score_bad", "pricecut", "priceup", "leak", "eol", "bestseller", "flop", "million", "sold_out", "newchip", "tech", "happy", "return" -> 1
        "os", "os_good", "os_bad", "update", "support", "osshare", "osold", "extend" -> 2
        "badupdate", "bug", "defect", "faults", "rel_top", "recall", "repair", "revision", "limit" -> 3
        "event", "off_own", "off_foreign", "back_on", "lawsuit", "ban", "wipe", "lock", "new_brand", "revive", "boss" -> 5
        else -> 4
    }
    private val outlets = listOf("Bloomberg", "The Verge", "Reuters", "GSMArena", "Android Authority", "Engadget", "CNET", "Wired", "9to5Google", "MacRumors", "TechCrunch", "Nikkei Asia")

    fun add(e: Engine, tag: String, brand: Int = -1, model: Int = -1, big: Boolean = false, value: Double = 0.0, vars: Map<String, String> = emptyMap()) {
        val w = e.w
        val l = map.getValue(tag)
        val h = Rnd.h(w.seed, 9500, w.t / 1000, w.ids.toLong())
        val start = ((h ushr 9) % l.size).toInt()
        var x = l[start]
        for (k in l.indices) { val y = l[(start + k) % l.size]; if (y.i + 200_000 !in w.usedText) { x = y; break } }
        w.usedText += x.i + 200_000; if (w.usedText.size > 260) w.usedText.removeAt(0)
        val all = HashMap<String, String>(vars)
        if (brand >= 0) all.putIfAbsent("b", w.brands[brand].name)
        if (model >= 0) { all.putIfAbsent("m", w.models[model].name); all.putIfAbsent("p", Fmt.price(w.models[model].price)) }
        put(e, tag, fill(x.title, all), fill(x.text, all), brand, model, -1, big, outlets[((h ushr 31) % outlets.size).toInt()], value)
    }
    fun put(e: Engine, kind: String, title: String, text: String, brand: Int, model: Int, event: Int, big: Boolean, outlet: String, value: Double = 0.0) {
        val w = e.w
        w.news += News(e.id(), w.t, kind, cap(title), cap(text), brand, model, event, big, outlet, value)
        while (w.news.size > Bal.d("newsKeep").toInt()) w.news.removeAt(0)
        e.rev++
    }
    /** С заглавной буквы, но iPhone и vivo остаются собой. */
    private fun cap(s: String) = if (s.getOrNull(1)?.isUpperCase() == true || small.any { s.startsWith(it) }) s else Fmt.cap(s)
    private val small = listOf("realme", "vivo", "itel")
    fun fill(s: String, v: Map<String, String>): String {
        if ('{' !in s) return s
        val b = StringBuilder(); var i = 0
        while (i < s.length) {
            if (s[i] == '{') { val k = s.indexOf('}', i); val x = v[s.substring(i + 1, k)] ?: ""; b.append(x); i = k + 1 } else b.append(s[i++])
        }
        return b.toString().replace("..", ".")
    }
    private fun fault(f: Int) = Fmt.lower(Catalog.faults[f].name)

    // ---------- по событиям ----------
    fun launch(e: Engine, m: Model, base: Model?) {
        val mine = m.brand == e.w.player
        val loud = m.price0 > 700 || mine
        add(e, "launch", m.brand, m.id, big = loud, vars = mapOf("x" to m.spec.chipInfo.name))
        for ((c, n) in listOf("sic2" to "кремний-углеродная батарея второго поколения", "h3" to "титановый шарнир")) if (c !in e.w.techs && (m.spec.battery == c || m.spec.hinge == c)) { e.w.techs += c; add(e, "tech", m.brand, m.id, vars = mapOf("x" to n)) }
        val me = e.w.player
        if (!mine && me >= 0 && m.price0 > 450) {
            val hit = e.w.models.filter { it.brand == me && it.onSale && it.price in m.price * 0.75..m.price * 1.3 }.maxByOrNull { it.sales.last() }
            if (hit != null) e.notice(1, "${e.w.brands[m.brand].name} выпустил ${m.name}", "Прямой соперник для ${hit.name}. Цена ${Fmt.price(m.price)}.", "model", m.id, "rival")
        }
        if (base != null && !m.byPlayer) e.schedule(e.w.t + 40 * SEC + (m.id % 50) * SEC, "news", m.id, 2, "score")
    }
    fun scores(e: Engine, m: Model) {
        val (p, n) = Press.reasons(e, m)
        val tag = if (m.press >= 86) "score_hit" else if (m.press >= 72) "score_mid" else "score_bad"
        add(e, tag, m.brand, m.id, big = m.brand == e.w.player, vars = mapOf("n" to "${m.press}", "x" to Fmt.lower((if (tag == "score_bad") n else p).first())))
    }
    fun osRelease(e: Engine, b: Brand, v: OsVer) { add(e, "os", b.id, big = b.id == e.w.player || b.rep > 80, vars = mapOf("v" to v.shell)); osScores(e, v); if (b.id == e.w.player) e.notice(1, "Вышла ${v.shell}", "Директор по софту выпустил новую систему.", "os", v.id, "os") }
    fun osScores(e: Engine, v: OsVer) {
        if (v.press <= 0) return
        val c = Press.osCats(e, v); val good = v.press >= 76
        val i = if (good) c.indices.maxByOrNull { c[it] }!! else c.indices.minByOrNull { c[it] }!!
        add(e, if (good) "os_good" else "os_bad", v.brand, vars = mapOf("v" to v.shell, "n" to "${v.press}", "x" to Fmt.lower(Press.osCatNames[i])))
    }
    fun update(e: Engine, r: Rollout) {
        if (r.total < 1000) return
        if (r.kind == "major") add(e, "os", r.brand, big = true, vars = mapOf("v" to r.title))
        else add(e, "update", r.brand, vars = mapOf("v" to r.title, "n" to Fmt.short(r.total), "x" to Fmt.lower(r.notes.firstOrNull() ?: "исправления и мелкие улучшения")))
    }
    fun badUpdate(e: Engine, r: Rollout, g: Bug) = add(e, "badupdate", r.brand, big = true, vars = mapOf("v" to r.title, "f" to fault(g.fault), "n" to Fmt.short(r.done), "k" to Fmt.short(r.failed), "x" to g.cause))
    fun rivalBug(e: Engine, b: Brand, m: Model, g: Bug) = add(e, "bug", b.id, m.id, vars = mapOf("f" to fault(g.fault), "x" to g.cause))
    fun endOfSupport(e: Engine, m: Model) { add(e, "support", m.brand, m.id, vars = mapOf("n" to Fmt.short(e.active(m.id)))); if (m.brand == e.w.player) e.notice(1, "${m.name} остался без поддержки", "Таких телефонов ${Fmt.short(e.active(m.id))}. Поддержку можно продлить.", "model", m.id, "support") }
    fun record(e: Engine, b: Brand, n: Long) { add(e, "record", b.id, big = true, vars = mapOf("n" to Fmt.short(n))); e.notice(1, "Рекорд: ${Fmt.short(n)} за день", "${b.name} ещё не продавал столько за сутки.", "sales", b.id, "record") }
    fun defect(e: Engine, d: Defect) {
        val m = e.w.models[d.model]; val n = (e.active(m.id) * e.defectShare(d)).toLong()
        add(e, "defect", m.brand, m.id, big = m.brand == e.w.player, vars = mapOf("f" to fault(d.fault), "x" to "${d.cause}, завод ${d.factory}, поставщик ${d.supplier}", "n" to Fmt.short(n)))
        if (m.brand == e.w.player) e.notice(3, "Плохая партия ${m.name}", "${Catalog.faults[d.fault].name}. Затронуто ${Fmt.short(n)} телефонов. Причина найдена.", "fault", m.id * 100 + d.fault, "defect")
    }
    fun delayed(e: Engine, ev: Ev) {
        val m = e.w.models.getOrNull(ev.a) ?: return
        when (ev.s) {
            "score" -> scores(e, m)
            "arrive" -> if (!m.onSale && m.sales.n == 0) { Rivals.open(e, m, 1.0); launch(e, m, null); scores(e, m) }
        }
    }

    // ---------- ежедневная лента ----------
    fun daily(e: Engine, day: Long, soldBy: LongArray) {
        val w = e.w
        val d = (day / DAY).toInt()
        val dow = d % 7
        val live = w.brands.filter { !it.exited && it.key != "other" }
        fun week(k: String, back: Int = 0): Double { val h = w.hist[k] ?: return 0.0; var s = 0.0; for (i in h.n - 1 downTo 0) { val x = d - 1 - h.day[i]; if (x >= back + 7) break; if (x >= back) s += h.v[i] }; return s }
        fun last(k: String, back: Int): Double = w.hist[k]?.at(d - 1 - back) ?: 0.0
        val old = (w.hist["u"]?.n ?: 0) > 15
        // Цены, которые изменились сегодня
        val ch = w.models.filter { it.onSale && it.priceLog.size > 1 && it.priceLog.last().t == day && it.brand != w.player }
        ch.maxByOrNull { abs(it.priceLog.last().price / it.priceLog[it.priceLog.size - 2].price - 1) * it.sales.last() }?.let { m ->
            val k = m.price / m.priceLog[m.priceLog.size - 2].price - 1
            if (abs(k) > 0.025) add(e, if (k < 0) "pricecut" else "priceup", m.brand, m.id, value = k, vars = mapOf("k" to Fmt.pct(abs(k), 0)))
        }
        if (!old) return
        when (dow) {
            0 -> { val a = week("u"); val b = week("u", 7); if (b > 0) { val k = a / b - 1; val top = live.maxByOrNull { week("u:${it.id}") }!!; if (abs(k) > 0.015) add(e, if (k > 0) "market_up" else "market_down", top.id, big = abs(k) > 0.12, value = k, vars = mapOf("n" to Fmt.short(a), "k" to Fmt.pct(abs(k), 0))) } }
            1 -> { val t = week("u"); val l = live.sortedByDescending { week("u:${it.id}") }; add(e, "rank", l[0].id, vars = mapOf("n" to Fmt.pct(week("u:${l[0].id}") / t), "r" to l[1].name, "k" to Fmt.pct(week("u:${l[1].id}") / t)))
                val ms = w.models.filter { it.onSale && w.brands[it.brand].key != "other" && day - it.release > 10 * DAY }
                fun wk(m: Model): Double { var s = 0.0; for (i in m.sales.n - 1 downTo max(0, m.sales.n - 7)) s += m.sales.v[i]; return s }
                ms.maxByOrNull { wk(it) }?.let { add(e, "bestseller", it.brand, it.id, vars = mapOf("n" to Fmt.short(wk(it)))) }
                if (d % 14 < 7) ms.filter { it.price0 > 250 && day - it.release < 120 * DAY && it.weight >= 0.0 }.minByOrNull { wk(it) }?.let { if (wk(it) in 1.0..20_000.0) add(e, "flop", it.brand, it.id, vars = mapOf("n" to Fmt.short(wk(it)))) } }
            2 -> { val h = Stats.health(e, { true }); val f = h.byFault.indices.filter { Catalog.faults[it].id != "app_crash" }.sortedByDescending { h.byFault[it] * Catalog.faults[it].severity }[(d / 7) % 6]
                add(e, "faults", vars = mapOf("f" to Catalog.faults[f].name, "n" to Fmt.short(h.byFault[f])))
                val l = live.filter { e.brandActive(it.id) > 2_000_000 }.sortedBy { last("bad:${it.id}", 0) }
                if (l.size > 2 && d % 21 < 7) add(e, "rel_top", l.first().id, vars = mapOf("n" to Fmt.pct(last("bad:${l.first().id}", 0)), "r" to l.last().name, "k" to Fmt.pct(last("bad:${l.last().id}", 0)))) }
            3 -> { val l = live.filter { it.shares > 0 }.map { it to last("sh:${it.id}", 0) / max(0.1, last("sh:${it.id}", 7)) - 1 }; val x = l.maxByOrNull { abs(it.second) }!!
                add(e, if (x.second > 0) "sh_up" else "sh_down", x.first.id, value = x.second, vars = mapOf("n" to Fmt.pct(abs(x.second)))) }
            4 -> { val c = Rnd.int(Catalog.nC, w.seed, 9700, d.toLong()); val s = shares(e, c); if (s.size > 1) add(e, "country", s[0].first, vars = mapOf("c" to Catalog.countries[c].name, "n" to Fmt.pct(s[0].second, 0), "r" to w.brands[s[1].first].name))
                Catalog.lines.filter { l -> w.queue.any { it.kind == "line" && it.a == l.i && it.t - day in 6 * DAY..34 * DAY } }.let { l -> if (l.isNotEmpty()) { val x = l[Rnd.int(l.size, w.seed, 9710, d.toLong())]; val ev = w.queue.first { it.kind == "line" && it.a == x.i }; val b = w.brands.first { it.key == x.brand }
                    if (b.id != w.player && !b.exited) add(e, "leak", b.id, vars = mapOf("m" to x.pattern.replace("{n}", "${w.lineNext[x.i] ?: x.next}").replace("{r}", Fmt.roman(w.lineNext[x.i] ?: x.next)), "x" to "${Season.date(ev.t).dayOfMonth} ${Fmt.months[Season.date(ev.t).monthValue - 1]}")) } } }
            5 -> { if (d % 14 < 7) { val l = live.filter { e.brandActive(it.id) > 2_000_000 }.sortedByDescending { e.brandSat(it.id) }; if (l.size > 2) add(e, "sat", l.first().id, vars = mapOf("n" to "${e.brandSat(l.first().id).toInt()}", "r" to l.last().name, "k" to "${e.brandSat(l.last().id).toInt()}")) }
                else { val v = w.hist.keys.filter { it.startsWith("os:") }.map { it to last(it, 0) - last(it, 7) }.maxByOrNull { it.second }; val fl = last("fleet", 0); if (v != null && v.second > 0 && fl > 0) add(e, "osshare", vars = mapOf("v" to osName(v.first), "n" to Fmt.pct(last(v.first, 0) / fl), "k" to Fmt.pct(last(v.first, 7) / max(1.0, last("fleet", 7))))) } }
            6 -> when (d / 7 % 3) {
                0 -> { val fl = last("fleet", 0); val b = live.maxByOrNull { last("a:${it.id}", 0) }!!; add(e, "fleet", b.id, vars = mapOf("n" to Fmt.short(fl), "k" to Fmt.short(last("a:${b.id}", 0)))) }
                1 -> w.flows.filter { it.from != it.to && w.brands[it.from].key != "other" && w.brands[it.to].key != "other" }.maxByOrNull { it.n }?.let { add(e, "flow", it.to, vars = mapOf("r" to w.brands[it.from].name, "n" to Fmt.short(it.n))) }
                else -> { val by = HashMap<Int, Long>(); for (m in w.models) if (!Software.supported(m, day)) by.merge(m.brand, e.active(m.id)) { a, b -> a + b }; val x = by.filter { w.brands[it.key].key != "other" }.maxByOrNull { it.value }; if (x != null) add(e, "osold", x.key, vars = mapOf("n" to Fmt.short(by.values.sum()))) }
            }
        }
        // Память раз в месяц
        if (d % 30 == 0) { val a = last("dram", 0); val b = last("dram", 30); if (b > 0 && abs(a / b - 1) > 0.012) add(e, if (a > b) "mem_up" else "mem_down", big = abs(a / b - 1) > 0.08, value = a / b - 1, vars = mapOf("n" to Fmt.num(a), "k" to Fmt.pct(abs(a / b - 1), 0))) }
        // Праздники
        val c = Catalog.countries.firstOrNull { Season.holiday(it, Season.date(day)) != null && Season.holiday(it, Season.date(day - DAY)) == null }
        if (c != null) { val s = shares(e, c.i); if (s.isNotEmpty()) add(e, "holiday", s[0].first, vars = mapOf("x" to Season.holiday(c, Season.date(day))!!, "c" to c.name)) }
        // Перестановки в мировом рейтинге по 30 дням
        val month = w.brands.map { b -> if (b.key == "other") -1.0 else { var s = 0.0; val h = w.hist["u:${b.id}"]; if (h != null) for (i in h.n - 1 downTo max(0, h.n - 30)) s += h.v[i]; s } }
        val rank = w.brands.indices.filter { month[it] > 0 }.sortedByDescending { month[it] }.take(8)
        if (w.ranks.isNotEmpty() && d % 3 == 0) {
            for (i in 0 until rank.size - 1) { val a = rank[i]; val b = rank[i + 1]; val pa = w.ranks.indexOf(a); val pb = w.ranks.indexOf(b)
                if (pb >= 0 && (pa < 0 || pa > pb)) { val t = month.filter { it > 0 }.sum(); add(e, "leader", a, big = i == 0, vars = mapOf("r" to w.brands[b].name, "n" to Fmt.pct(month[a] / t), "k" to Fmt.pct(month[b] / t))); if (a == w.player) e.notice(1, "${w.brands[a].name} поднялся на ${i + 1}-е место", "Позади остался ${w.brands[b].name}.", "sales", a, "rank"); break } }
        }
        if (d % 3 == 0 || w.ranks.isEmpty()) w.ranks = rank.toMutableList()
        // Круглые числа и пустые склады
        for (m in w.models) if (m.brand == w.player || m.byPlayer) {
            if (d % 2 == 0) { val s = e.batchesOf(m.id).sumOf { it.sold.sum() }; val marks = longArrayOf(100_000, 1_000_000, 5_000_000, 10_000_000, 25_000_000, 50_000_000, 100_000_000); while (m.mile < marks.size && s >= marks[m.mile]) { if (m.byPlayer) { add(e, "million", m.brand, m.id, vars = mapOf("n" to Fmt.short(marks[m.mile]))); if (m.brand == w.player) e.notice(1, "${m.name}: ${Fmt.short(marks[m.mile])}", "Столько телефонов уже нашли хозяев.", "model", m.id, "million") }; m.mile++ } }
            if (m.onSale && m.byPlayer && m.stock <= 0 && m.lostSales > 500 && (d + m.id) % 5 == 0) { add(e, "sold_out", m.brand, m.id); if (m.brand == w.player) e.notice(2, "${m.name} закончился", "Не хватило уже ${Fmt.short(m.lostSales)} покупателям. Допечатай тираж.", "model", m.id, "stock") }
            if (m.byPlayer && day - m.release in 20 * DAY..21 * DAY) { if (m.sat > 86) add(e, "happy", m.brand, m.id, vars = mapOf("n" to "${m.sat.toInt()}")) else if (m.sat < 62) add(e, "return", m.brand, m.id, vars = mapOf("n" to Fmt.short(m.returns), "k" to "${m.sat.toInt()}")) }
        }
        w.models.firstOrNull { !it.onSale && !it.old && it.endSale in day - DAY..day && it.sales.n > 0 && it.brand != w.player }?.let { add(e, "eol", it.brand, it.id, vars = mapOf("n" to Fmt.short(e.active(it.id)))) }
        Catalog.chips.firstOrNull { it.date in day - DAY + 1..day && it.price > 90 }?.let { x -> put(e, "newchip", "Вышел ${x.name}", "${x.maker} обещает ${Fmt.grouped(x.antutu.toLong() * 1000)} баллов AnTuTu. Чип уже доступен в конструкторе.", -1, -1, -1, false, "Tom's Hardware", x.antutu) }
        // Квартальный отчёт
        val dt = Season.date(day)
        if (dt.dayOfMonth == 20 && dt.monthValue % 3 == 1) {
            val b = if (w.player >= 0 && !w.brands[w.player].exited) w.brands[w.player] else live.maxByOrNull { it.shares }!!
            val q = quarter(b, 91)
            add(e, "quarter", b.id, big = b.id == w.player, vars = mapOf("n" to Fmt.money(q.first), "k" to Fmt.money(q.second), "x" to Fmt.short(q.third)))
            if (b.id == w.player) e.notice(1, "Квартальный отчёт готов", "Выручка ${Fmt.money(q.first)}, прибыль ${Fmt.money(q.second)}.", "brand", b.id, "quarter")
        }
    }
    /** Выручка, прибыль и штуки за последние [n] дней. */
    fun quarter(b: Brand, n: Int): Triple<Double, Double, Double> {
        val d = b.days; if (d.size < 2) return Triple(0.0, 0.0, 0.0)
        val a = d.last(); val z = d[max(0, d.size - 1 - n)]
        fun g(x: DoubleArray) = x[0] - x[1] - x[2] - x[3] - x[4] + x[5] - x[6] - x[7] - x[8]
        return Triple(a[0] - z[0] + a[5] - z[5], g(a) - g(z), a[9] - z[9])
    }
    fun shares(e: Engine, c: Int): List<Pair<Int, Double>> {
        val a = DoubleArray(e.w.brands.size); for (r in e.w.plan) a[e.w.models[r.model].brand] += r.plan[c].toDouble()
        val s = a.sum(); if (s <= 0) return emptyList()
        return a.indices.filter { a[it] > 0 && e.w.brands[it].key != "other" }.map { it to a[it] / s }.sortedByDescending { it.second }
    }
    /** «os:android:17» → «Android 17». */
    fun osName(k: String): String { val p = k.removePrefix("os:").split(':'); return when (p[0]) { "ios" -> "iOS"; "harmony" -> "HarmonyOS"; else -> "Android" } + " " + p[1] }
}
