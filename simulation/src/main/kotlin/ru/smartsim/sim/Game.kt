package ru.smartsim.sim

import kotlin.math.max
import kotlin.math.min

/** Всё, что может сделать игрок, одним списком. Денег всегда хватает: траты только считаются. */
object Game {
    /** Сводка «Пока тебя не было». */
    class Away(val from: Long, val to: Long, val sold: Long, val news: List<News>, val notices: List<Notice>, val reviews: Int, val stars: Double)

    fun newWorld(seed: Long, now: Long): Engine { val e = Engine.create(seed); e.w.created = max(now, e.w.t); if (now > e.w.t) e.advance(now); e.w.notices.clear(); return e }

    fun takeBrand(e: Engine, id: Int) {
        val w = e.w; if (w.player == id) return
        val b = w.brands[id]
        w.player = id; b.switchedAt = w.t; b.visited = true
        Goals.retarget(w)
        if (b.exited) { b.exited = false; b.pull = DoubleArray(Catalog.nC) { max(b.pull.getOrElse(it) { 0.0 } * 0.3, 0.03) }; News0.add(e, "revive", id, big = true) }
        else News0.add(e, "boss", id)
        // Склады у бренда уже есть, директор по производству помогает с первого дня
        b.helpers = b.helpers or (1 shl Help.MAKE)
        w.seen = w.t; w.seenSold = b.money[9]
        w.reviews.removeAll { it.brand != id && it.reply.isEmpty() }
        // Свежие отзывы нового бренда появляются сразу
        val every = Bal.d("reviewEverySec").toLong() * SEC
        for (k in 40 downTo 1) Press.tick(e, w.t / every * every - k * every)
        w.reviews.sortBy { it.t }
        e.replan()
    }

    fun createBrand(e: Engine, name: String, color: Long, country: String): Brand {
        val w = e.w; val nC = Catalog.nC
        val b = Brand(w.brands.size, "own${w.brands.size}", name.trim().ifEmpty { "Моя марка" }, color, name, country, "android", "${name.trim().ifEmpty { "Моя" }} OS", "свой почерк", "Свежий взгляд", Season.date(w.t).year, 4, 50.0, 35.0, false, "", custom = true)
        b.base = DoubleArray(nC); b.pull = DoubleArray(nC) { if (Catalog.countries[it].code == country) 0.20 else 0.07 }
        b.trust = 75.0; b.look = ShellStyle(wall = 3, icon = 2, accent = color); b.shares = 20.0
        b.factories += Factory("Foxconn", false, 120_000, 0.5, 1.5); b.factories += Factory("BYD Electronic", false, 90_000, 0.6, 1.2)
        w.brands += b
        val a = w.vers.filter { it.family == "android" && it.brand == Catalog.brands.indexOfFirst { x -> x.id == "google" } && it.t <= w.t && it.minor == 0 }.maxByOrNull { it.major }!!
        w.vers += OsVer(w.vers.size, b.id, "android", a.major, 0, "${b.shell} 1", w.t, a.weight, 70.0, 74.0, 74.0, 74.0, 68.0, custom = true, start = true)
        b.lastMajor = a.major
        w.player = b.id; b.switchedAt = w.t; b.visited = true; b.helpers = 1 shl Help.MAKE
        w.seen = w.t; w.seenSold = 0.0
        News0.add(e, "new_brand", b.id, big = true, vars = mapOf("c" to Catalog.countries[Catalog.countryIdx.getValue(country)].name))
        e.replan()
        return b
    }

    // ---------- модель ----------
    fun price(e: Engine, m: Model, p: Double) = e.market { m.price = max(29.0, Math.round(p).toDouble()); m.priceLog += PricePoint(e.w.t, m.price) }
    /** Уровень рекламы модели: 0 нет, 3 на каждом столбе. */
    fun ads(e: Engine, m: Model, level: Int) = e.market { m.ads = 1.0 + level * 0.9; e.w.brands[m.brand].money[3] += Bal.d("adsCostPerPoint") * level * 12; if (level > 0) m.hype = min(2.6, m.hype + 0.15 * level) }
    fun adsLevel(m: Model) = Math.round((m.ads - 1) / 0.9).toInt().coerceIn(0, 3)
    /** Допечатать тираж: завод отгружает по суточной мощности. */
    fun reprint(e: Engine, m: Model, n: Long) {
        val b = e.w.brands[m.brand]; val cap = b.factories.sumOf { it.perDay * it.lines }
        val now = min(n, max(20_000, cap / 2))
        e.market { e.make(m, now); m.orders += n - now }
        b.money[7] += n * 0.4
    }
    fun line(e: Engine, brand: Int, k: Int) { val b = e.w.brands[brand]; val f = b.factories[k]; b.factories[k] = f.copy(lines = f.lines + 1); b.money[2] += 45e6; e.rev++ }
    fun factory(e: Engine, brand: Int, name: String) { val b = e.w.brands[brand]; b.factories += Factory(name, name.startsWith("Свой"), if (name.startsWith("Свой")) 140_000 else 110_000, if (name.startsWith("Свой")) 0.4 else 0.6, if (name.startsWith("Свой")) 0.3 else 1.4); b.money[2] += if (name.startsWith("Свой")) 800e6 else 20e6; e.rev++ }
    val contractors = listOf("Foxconn", "Luxshare", "BYD Electronic", "Pegatron", "Wistron", "Huaqin", "Wingtech", "Longcheer", "Compal")
    fun stop(e: Engine, m: Model) = e.market { m.onSale = false; m.endSale = e.w.t; News0.add(e, "eol", m.brand, m.id, vars = mapOf("n" to Fmt.short(e.active(m.id)))) }
    fun resume(e: Engine, m: Model) = e.market { m.onSale = true; m.endSale = e.w.t + 6000 * DAY; if (m.stock < 50_000) e.make(m, 200_000) }
    fun support(e: Engine, m: Model) { m.support = max(m.support, e.w.t) + 365 * DAY; val b = e.w.brands[m.brand]; b.trust = min(100.0, b.trust + 0.8); b.money[2] += 6e6; m.fresh = max(m.fresh, 0.5); News0.add(e, "support".let { "extend" }, b.id, m.id, vars = mapOf("n" to "${m.name}: ещё год")); e.touch(m); Faults.refresh(e, m, e.w.t); e.rev++ }
    fun brandSupport(e: Engine, brand: Int, years: Int) {
        val b = e.w.brands[brand]; val d = years - b.support; if (d == 0) return
        b.support = years
        for (m in e.w.models) if (m.brand == brand && m.onSale) m.support = max(e.w.t, m.support + d * 365L * DAY)
        b.trust = (b.trust + d * 1.4).coerceIn(3.0, 100.0)
        if (d > 0) News0.add(e, "extend", b.id, vars = mapOf("n" to "$years ${Fmt.plural(years.toLong(), "год", "года", "лет")}"))
        e.rev++
    }

    // ---------- люди ----------
    val replies = listOf("Спасибо! Передали команде" to 0, "Извините, уже чиним" to 1, "Заменим телефон бесплатно" to 2)
    fun reply(e: Engine, id: Int, kind: Int) {
        val w = e.w; val i = w.reviews.indexOfFirst { it.id == id }; if (i < 0 || w.reviews[i].reply.isNotEmpty()) return
        val r = w.reviews[i]; val m = w.models[r.model]; val b = w.brands[r.brand]
        val up = when (kind) { 2 -> if (r.stars < 4) 2 else 0; 1 -> if (r.stars < 3 && Rnd.u(w.seed, 600, id.toLong()) < 0.6) 1 else 0; else -> 0 }
        w.reviews[i] = r.copy(reply = replies[kind].first, stars = min(5, r.stars + up), was = if (up > 0) r.stars else r.was)
        m.replied++
        b.trust = min(100.0, b.trust + if (kind == 2) 0.12 else 0.05)
        if (kind == 2) { b.money[4] += e.costOf(m); if (r.device.isNotEmpty()) Control.act(e, Act("repair", Target(device = r.device))) }
        e.rev++
    }
    /** Средний рейтинг по доле довольных, как в магазинах приложений. */
    fun topics(e: Engine, brand: Int, model: Int = -1): Pair<List<Triple<String, Double, Int>>, List<Triple<String, Double, Int>>> {
        val rs = e.w.reviews.filter { it.brand == brand && (model < 0 || it.model == model) }
        val bad = HashMap<String, Int>(); val badF = HashMap<String, Int>()
        for (r in rs) if (r.fault >= 0) { val n = Catalog.faults[r.fault].name; bad.merge(n, 1) { a, b -> a + b }; badF[n] = r.model * 100 + r.fault } else if (r.stars <= 3 && r.module >= 0) bad.merge(Catalog.modules[r.module].name, 1) { a, b -> a + b }
        val ms = e.w.models.filter { it.brand == brand && (model < 0 || it.id == model) && !it.old && e.active(it.id) > 0 }.sortedByDescending { e.active(it.id) }.take(6)
        val good = DoubleArray(6); for (m in ms) { val c = Press.compare(e, m); for (k in 0..5) good[k] += max(0.0, c[k] + 6) * e.active(m.id) }
        val gs = good.sum().coerceAtLeast(1.0); val bs = bad.values.sum().coerceAtLeast(1)
        return good.indices.sortedByDescending { good[it] }.take(4).map { Triple(Press.catNames[it], good[it] / gs, -1) } to bad.entries.sortedByDescending { it.value }.take(5).map { Triple(it.key, it.value.toDouble() / bs, badF[it.key] ?: -1) }
    }

    fun helper(e: Engine, k: Int, on: Boolean) { val b = e.me ?: return; b.helpers = if (on) b.helpers or (1 shl k) else b.helpers and (1 shl k).inv(); if (k == Help.MAKE) e.market { } else e.rev++ }
    fun settings(e: Engine, s: Settings) { e.w.settings = s; for (m in e.w.models) if (e.active(m.id) > 0) Faults.refresh(e, m, e.w.t); e.market { } }

    /** Из-за чего перемотка останавливается сама: массовая беда, решение за игроком, телефон готов к показу. */
    fun important(e: Engine, n: Notice) = n.level >= 3 || n.kind == "ready" || n.kind == "event" && e.w.events.any { it.id == n.arg && it.chosen < 0 && it.options.size > 1 }

    /** Прожить время до [to] тем же расчётом, что и обычно. На важном мир останавливается и возвращает весть о нём.
     *  [goal] это дата, до которой мотают: отзывы, которые до неё не доживут, не пишутся. Остановились раньше: нужен [Engine.fillReviews]. */
    fun forward(e: Engine, to: Long, goal: Long = to): Notice? {
        var last = e.w.notices.lastOrNull()?.id ?: 0; var stop: Notice? = null
        e.advance(to, goal) {
            for (n in e.w.notices.asReversed()) { if (n.id <= last) break; if (stop == null && important(e, n)) stop = n }
            last = e.w.notices.lastOrNull()?.id ?: last
            stop != null
        }
        return stop
    }

    fun away(e: Engine): Away? {
        val w = e.w; val b = e.me ?: return null
        if (w.seen == 0L || w.t - w.seen < 15 * MIN) return null
        val rs = w.reviews.filter { it.t > w.seen && it.brand == b.id }
        return Away(w.seen, w.t, soldSince(e), w.news.filter { it.t > w.seen && (it.big || it.brand == b.id) }.takeLast(5).reversed(), w.notices.filter { it.t > w.seen && it.level > 0 }.takeLast(5).reversed(), rs.size, if (rs.isEmpty()) 0.0 else rs.map { it.stars }.average())
    }
    /** Сколько телефонов бренд продал с последнего взгляда игрока. */
    fun soldSince(e: Engine): Long { val w = e.w; val b = e.me ?: return 0; val done = w.plan.filter { w.models[it.model].brand == b.id }.sumOf { it.done.sum() }; return (b.money[9] - w.seenSold).toLong() + (Stats.now(e).brandDay[b.id] - done) }
    fun seen(e: Engine) { val b = e.me ?: return; e.w.seen = e.w.t; val live = Stats.now(e); val done = e.w.plan.filter { e.w.models[it.model].brand == b.id }.sumOf { it.done.sum() }; e.w.seenSold = b.money[9] + live.brandDay[b.id] - done }
}
