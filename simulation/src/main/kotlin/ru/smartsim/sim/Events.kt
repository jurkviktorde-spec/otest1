package ru.smartsim.sim

import kotlin.math.max
import kotlin.math.min

class EventInfo(val key: String, val world: Boolean, val weight: Double, val days: Double, val power: Double, val cond: String, val title: String, val text: String, val init: List<String>, val opts: List<Opt>) {
    class Opt(val label: String, val result: String, val fx: List<String>)
}

/** События с причиной, решениями и последствиями. Описаны в events.txt. */
object Events {
    val list: List<EventInfo> by lazy {
        Res.text("events.txt").lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { l ->
            val p = l.split('|')
            EventInfo(p[0], p[1] == "world", p[2].toDouble(), p[3].toDouble(), p[4].toDouble(), p[5], p[6], p[7], p[8].split(',').filter { it.isNotBlank() },
                p[9].split("##").map { o -> val x = o.split(';'); EventInfo.Opt(x[0].trim(), x[1].trim(), x[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }) })
        }.toList()
    }
    private val fast = 60

    fun daily(e: Engine, day: Long) {
        val w = e.w
        for (b in w.brands) b.mods.removeAll { it.until <= day }
        if (!w.settings.events || day - w.created < 6 * DAY) return
        val rate = 1 / Bal.d("eventMeanDays") * when (w.settings.crises) { 0 -> 0.6; 2 -> 1.5; else -> 1.0 }
        if (Rnd.u(w.seed, 9800, day / DAY) >= rate) return
        val recent = w.usedEvents.takeLast(9)
        val foreign = w.player < 0 || Rnd.u(w.seed, 9801, day / DAY) < 0.34
        val pool = list.filter { it.key !in recent && !(it.key == "memory2" && w.dram > 5.2) && !(it.key == "rivalmem" && w.dram < 1.8) }
        val brands = w.brands.filter { !it.exited && it.key != "other" && w.models.any { m -> m.brand == it.id && m.onSale } }
        for (k in 0..7) {
            val i = pool[Press.weighted(DoubleArray(pool.size) { pool[it].weight }, Rnd.u(w.seed, 9802, day / DAY, k.toLong()))]
            val b = if (!foreign) w.brands[w.player] else brands[Rnd.int(min(12, brands.size), w.seed, 9803, day / DAY, k.toLong())]
            if (start(e, i, b, day)) break
        }
    }

    private fun techKey(i: EventInfo) = i.init.firstOrNull { it.startsWith("tech:") }?.substringAfter(':')

    fun start(e: Engine, i: EventInfo, b: Brand, now: Long): Boolean {
        val w = e.w
        val own = w.models.filter { it.brand == b.id && it.onSale && e.active(it.id) > 0 }
        val h = Rnd.h(w.seed, 9810, now / DAY, i.weight.toLong() * 100 + i.key.length)
        var m: Model? = null
        if (!i.world) {
            val c = when (i.cond) {
                "fast" -> own.filter { it.spec.watt >= fast }
                "oled" -> own.filter { !it.spec.lcd }
                "old" -> w.models.filter { it.brand == b.id && !it.old && now - it.release > 700 * DAY && e.active(it.id) > 1000 }
                else -> own
            }
            if (c.isEmpty()) return false
            m = c.sortedByDescending { e.active(it.id) }.take(6).let { it[((h ushr 11) % it.size).toInt()] }
        }
        if (techKey(i)?.let { it in w.techs } == true) return false
        var country = -1
        if (i.cond == "share" || i.key == "patent") {
            val s = Stats.shareByCountry(e, b.id)
            val l = Catalog.countries.filter { !it.aggregate && it.code != b.home && s[it.i] > 0.02 && it.active > 12 }.sortedByDescending { s[it.i] * it.active }
            if (l.isEmpty()) return false
            country = l[((h ushr 17) % min(8, l.size)).toInt()].i
        }
        val rival = w.brands.filter { !it.exited && it.id != b.id && it.key != "other" }.sortedByDescending { it.shares * it.rep }.let { it[((h ushr 23) % min(6, it.size)).toInt()] }
        val vars = mapOf("b" to b.name, "m" to (m?.name ?: ""), "c" to (if (country >= 0) Catalog.countries[country].name else ""), "r" to rival.name, "x" to (b.factories.getOrNull(((h ushr 29) % max(1, b.factories.size)).toInt())?.name ?: "сборочный завод"))
        val mine = b.id == w.player
        val id = e.id()
        // Чем заняты помощники, если игрок не ответил: самый бережный к доверию вариант
        val auto = i.opts.indices.maxByOrNull { k -> i.opts[k].fx.sumOf { f -> val v = f.substringAfter(':').substringBefore(':').toDoubleOrNull() ?: 0.0; when (f.substringBefore(':')) { "trust" -> v; "rep" -> v; "plan" -> 3.0; "ban" -> -20.0; else -> 0.0 } } }!!
        val ev = Event(id, i.key, now, News0.fill(i.title, vars), News0.fill(i.text, vars), b.id, m?.id ?: -1, country, i.opts.map { it.label }, i.opts.map { News0.fill(it.result, vars) }, i.power,
            effects = i.opts.map { it.fx.joinToString(",") }, decideBy = now + 2 * DAY, auto = auto)
        ev.end = now + (i.days * DAY).toLong()
        w.events += ev
        w.usedEvents += i.key; if (w.usedEvents.size > 40) w.usedEvents.removeAt(0)
        while (w.events.size > 90) w.events.removeAt(0)
        i.init.forEach { apply(e, ev, it) }
        News0.put(e, "event", ev.title, ev.text, b.id.takeIf { !i.world } ?: -1, m?.id ?: -1, id, true, "Reuters")
        if (mine) {
            if (!i.world || i.opts.size > 1) e.notice(if (i.key in setOf("fire", "vuln", "bancountry", "greenline2")) 3 else 2, ev.title, ev.text, "event", id, "event")
            e.schedule(ev.decideBy, "event", id)
        } else choose(e, id, if (b.rep > 60) auto else ((h ushr 37) % i.opts.size).toInt(), quiet = true)
        return true
    }

    /** Время на решение вышло: помощники выбирают сами. */
    fun finish(e: Engine, id: Int) {
        val ev = e.w.events.firstOrNull { it.id == id } ?: return
        if (ev.chosen < 0) choose(e, id, ev.auto, byHelper = true)
    }

    fun choose(e: Engine, id: Int, k: Int, quiet: Boolean = false, byHelper: Boolean = false) {
        val ev = e.w.events.firstOrNull { it.id == id } ?: return
        if (ev.chosen >= 0 || k !in ev.options.indices) return
        ev.chosen = k
        ev.outcome = (if (byHelper) "Решили помощники: ${Fmt.lower(ev.options[k])}. " else "") + ev.results[k]
        if (!quiet) e.settle()
        ev.effects[k].split(',').filter { it.isNotEmpty() }.forEach { apply(e, ev, it) }
        if (!quiet) { e.replan(); News0.put(e, "event", "${e.w.brands[ev.brand].name}: ${Fmt.lower(ev.options[k])}", ev.results[k], ev.brand, ev.model, ev.id, false, "Reuters") }
        e.rev++
    }

    /** Подсказка под вариантом: что изменится. */
    fun hint(fx: String): String {
        val out = ArrayList<String>()
        for (f in fx.split(',').filter { it.isNotEmpty() }) {
            val p = f.split(':'); val v = p.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            fun up(n: String) = "$n ${if (v > 0) "↑" else "↓"}"
            when (p[0]) { "trust" -> out += up("доверие"); "rep" -> out += up("репутация"); "sat" -> out += up("довольство"); "loyal" -> out += up("верность"); "shares" -> out += up("акции"); "cost", "rnd", "ads" -> out += "расход ${Fmt.money(v * 1e6)}"
                "pull", "cpull" -> out += if (v > 1) "спрос ↑" else "спрос ↓"; "unit" -> out += if (v > 0) "телефон дороже в производстве" else "телефон дешевле в производстве"; "ban" -> out += "продажи закрыты на ${v.toInt()} дней"; "plan" -> out += if (v > 1) "отзыв партии" else "бесплатный ремонт"
                "price" -> out += if (v > 1) "цены ↑" else "цены ↓"; "support" -> out += "поддержка +${v.toInt()} год"; "fresh" -> out += up("защита"); "limit" -> out += "заряд до 80%"; "mod" -> out += "${Fmt.lower(Catalog.modules[Catalog.moduleIdx.getValue(p[1])].name)} ↑"; "tech" -> out += "новая технология"; "def" -> out += "чуть больше брака" }
        }
        return out.distinct().take(3).joinToString(" · ")
    }

    private fun apply(e: Engine, ev: Event, s: String) {
        val w = e.w
        val p = s.split(':')
        val b = w.brands[ev.brand]
        val m = w.models.getOrNull(ev.model)
        fun v(i: Int = 1) = p[i].toDouble()
        // Бюджеты в событиях рассчитаны на крупную компанию: у маленькой траты меньше
        val size = (0.06 + b.record / 3e5).coerceIn(0.05, 1.0)
        when (p[0]) {
            "trust" -> b.trust = (b.trust + v()).coerceIn(3.0, 100.0)
            "rep" -> b.rep = (b.rep + v()).coerceIn(3.0, 98.0)
            "loyal" -> b.loyalty = (b.loyalty + v()).coerceIn(5.0, 95.0)
            "shares" -> b.shares = max(1.0, b.shares * (1 + v() / 100))
            "cost" -> { b.money[8] += v() * 1e6 * size; ev.cost += v() * 1e6 * size }
            "rnd" -> { b.money[2] += v() * 1e6 * size; ev.cost += v() * 1e6 * size }
            "ads" -> { b.money[3] += v() * 1e6 * size; ev.cost += v() * 1e6 * size }
            "pull" -> b.mods += Mod("pull", v(), w.t + (v(2) * DAY).toLong())
            "cpull" -> b.mods += Mod("pull", v(), w.t + (v(2) * DAY).toLong(), ev.country)
            "unit" -> { val x = Mod("unit", v(), w.t + (v(2) * DAY).toLong()); if (list.first { it.key == ev.key }.world && ev.chosen < 0) w.brands.forEach { it.mods += x } else b.mods += x }
            "ban" -> { w.ban["${b.id}:${ev.country}"] = w.t + (v() * DAY).toLong(); News0.add(e, "ban", b.id, big = true, vars = mapOf("c" to Catalog.countries[ev.country].name, "n" to "${v().toInt()} дней")) }
            "sat" -> for (x in w.models) if (x.brand == b.id && (m == null || ev.key != "chipbreak" || x.id == m.id)) x.sat = (x.sat + v()).coerceIn(2.0, 97.0)
            "fresh" -> for (x in w.models) if (x.brand == b.id && Software.supported(x, w.t)) x.fresh = (x.fresh + v()).coerceIn(0.0, 1.0)
            "price" -> for (x in w.models) if (x.brand == b.id && x.onSale) { x.price = Evaluator.nice(x.price * v()); x.priceLog += PricePoint(w.t, x.price) }
            "support" -> { b.support += v().toInt(); for (x in w.models) if (x.brand == b.id && Software.supported(x, w.t)) x.support += (v() * 365 * DAY).toLong() }
            "stock" -> if (b.id == w.player && !e.autoMake(b)) for (x in w.models) if (x.brand == b.id) { val n = (x.stock * -v()).toLong(); x.stock -= n; x.made -= n; b.money[8] += n * e.costOf(x) }
            "tech" -> if (p[1] !in w.techs) w.techs += p[1]
            "limit" -> if (m != null) { m.limits[v().toInt()] = 1f; e.touch(m); Faults.refresh(e, m, w.t) }
            "mod" -> { val k = Catalog.moduleIdx.getValue(p[1]); for (x in w.models) if (x.brand == b.id && (ev.key != "chipbreak" || x.id == ev.model) && Software.supported(x, w.t)) { x.modQ[k] = min(16f, x.modQ[k] + v(2).toFloat()); e.touch(x) } }
            "plan" -> w.defects.filter { it.model == ev.model && it.fixed < 0.9 }.forEach { Control.plan(e, it, v().toInt()) }
            "def" -> (m ?: w.models.filter { it.brand == b.id && it.onSale }.maxByOrNull { e.active(it.id) })?.let { defect(e, b, it, p[1], v(2)) }
        }
    }

    /** Плохая партия: последние проданные телефоны модели. */
    private fun defect(e: Engine, b: Brand, m: Model, fault: String, per: Double) {
        val w = e.w
        val s = m.spec
        val ven = when (fault) { "fire", "bat_swell" -> s.comp(s.battery).vendor; else -> s.comp(s.display).vendor }
        val cause = when (fault) { "fire" -> "Разделитель батареи тоньше нормы"; "bat_swell" -> "Газ внутри батареи одной партии"; "greenline" -> "Слабая пайка шлейфа экрана"; else -> "Спешка на линии сборки экранов" }
        val fac = b.factories[Rnd.int(b.factories.size, w.seed, 9850, w.t / DAY, m.id.toLong())].name
        val l = e.batchesOf(m.id).filter { it.active() > 0 }.sortedByDescending { it.t }.take(2)
        val d = Defect(w.defects.size, m.id, Catalog.faultIdx.getValue(fault), per, cause, fac, ven, l.minOfOrNull { it.t } ?: w.t, w.t, known = true, stopped = true)
        w.defects += d
        l.forEach { if (it.defect < 0) it.defect = d.id }
        e.touch(m); Faults.refresh(e, m, w.t)
    }
}
