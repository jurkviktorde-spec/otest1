package ru.smartsim.sim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class Idea(val name: String, val note: String, val price: Double, val combo: List<Int>, val comboName: String)

/** Конструктор, автосборка, разработка, запуск. */
object Studio {
    val areas = listOf("Дизайн", "Камера", "Батарея", "Софт", "Надёжность")
    val ideas = listOf(
        Idea("Хит для всех", "Ровный телефон без слабых мест", 399.0, listOf(3, 3, 3, 3, 3), "Золотая середина"),
        Idea("Дешёвый", "Минимум цены, крепкая батарея", 129.0, listOf(1, 1, 4, 2, 5), "Простой, но вечный"),
        Idea("Камерофон", "Лучшие фото за эти деньги", 799.0, listOf(2, 5, 2, 4, 2), "Умная оптика"),
        Idea("Игровой", "Скорость и холодный корпус", 649.0, listOf(2, 1, 4, 4, 3), "Холодная голова"),
        Idea("Убийца флагманов", "Флагманский чип без наценки", 549.0, listOf(2, 3, 3, 5, 2), "Быстрая рука"),
        Idea("Долгожитель", "Три дня без розетки", 299.0, listOf(1, 1, 5, 4, 4), "Три дня без розетки"),
        Idea("Премиум", "Материалы и мелочи", 1199.0, listOf(5, 4, 2, 4, 2), "Вещь на годы"),
        Idea("Складной", "Большой экран в кармане", 1299.0, listOf(4, 2, 2, 3, 5), "Без складки"),
        Idea("Неубиваемый", "Не боится воды и бетона", 349.0, listOf(1, 1, 4, 2, 5), "Броня"),
        Idea("Тонкий", "Тоньше карандаша", 899.0, listOf(5, 2, 4, 2, 4), "Лёгкость"),
    )

    /** На что смотрит идея: экран, скорость, фото, батарея, корпус, связь. */
    private val focus = listOf(
        doubleArrayOf(.18, .19, .24, .17, .13, .09), doubleArrayOf(.15, .15, .15, .30, .14, .11), doubleArrayOf(.14, .12, .48, .11, .09, .06), doubleArrayOf(.18, .42, .06, .22, .06, .06), doubleArrayOf(.18, .36, .18, .14, .07, .07),
        doubleArrayOf(.14, .14, .14, .40, .08, .10), doubleArrayOf(.20, .16, .24, .10, .22, .08), doubleArrayOf(.22, .17, .20, .15, .16, .10), doubleArrayOf(.14, .15, .15, .28, .18, .10), doubleArrayOf(.20, .16, .20, .14, .22, .08),
    )

    /** «Собрать за меня»: начинаем с простого телефона и по одной детали улучшаем то, что даёт больше всего пользы на доллар. */
    fun auto(w: World, idea: Int, price: Double, salt: Long = 0): PhoneSpec {
        val dram = 1 + (w.dram - 1) * Engine.BOM_MEM; val nand = 1 + (w.nand - 1) * Engine.BOM_MEM
        val budget = price * 0.85 * (0.70 - 0.12 * min(1.0, price / 1100))
        val chips = Catalog.chips.filter { it.date <= w.t && it.maker !in setOf("Apple", "HiSilicon", "Google", "Samsung", "Xiaomi") && it.date > w.t - 1300 * DAY }.sortedBy { it.price }
            .let { l -> var top = 0.0; l.filter { c -> (c.antutu > top).also { if (it) top = c.antutu } } }
        val fold = idea == 7; val big = price > 1500
        var s = PhoneSpec(
            form = if (fold) (if (big) Form.BOOK else Form.FLIP) else if (idea == 8) Form.RUGGED else Form.BAR, chip = chips.first().id, ram = if (price > 900) 12 else if (price > 330) 8 else if (price > 170) 6 else 4, storage = if (price > 480) 256 else if (price > 110) 128 else 64, display = "lcdb", res = "H", hz = 90, sensor = "s50o", uwMp = 0, teleMp = 0, frontMp = 8,
            store = "emmc", mem = "lp4x", cool = "gr", modem = "m4g", wifi = "w5", finger = "fside", speaker = "mono", haptic = "erm", glass = "g3", frame = if (price >= 450) "al" else "pl", back = if (idea == 8) "bfi" else if (idea == 6) "ble" else if (price >= 850) "bgl" else "bpl", battery = "lion",
            mah = when (idea) { 5 -> 7000; 1 -> 5500; 8 -> 8000; 9 -> 4000; 7 -> 4300; 3 -> 6000; else -> 5000 }, watt = 18, ip = if (idea == 8) 69 else 53, h = 161f, w = 76f, d = if (idea == 9) 6.4f else if (idea == 8) 14.5f else 8f, diag = 6.7f, bezel = 2.6f,
            nfc = price > 140,
        )
        if (fold) s = s.copy(display = "oledf", hinge = "h2", glass = "utg", h = if (big) 157f else 167f, w = if (big) 143f else 74f, d = if (big) 4.6f else 6.9f, diag = if (big) 8f else 6.9f, res = "F")
        fun norm(x: PhoneSpec): PhoneSpec { var y = x.copy(nits = min(x.comp(x.display).a.toInt(), 6000), mainMp = x.comp(x.sensor).a.toInt(), mainInv = x.comp(x.sensor).b.toFloat()); if (y.lcd) y = y.copy(finger = "fside"); if (!y.chipInfo.g5) y = y.copy(modem = "m4g"); return y }
        val fw = focus[idea.coerceIn(focus.indices)]
        fun score(e: Eval): Double { val c = e.cats; var x = 0.0; for (i in c.indices) x += c[i] * fw[i]; return x - max(0.0, e.heat - 68) * 0.25 + e.smooth * 0.05 }
        fun after(l: List<String>, cur: String) = l.drop(l.indexOf(cur) + 1)
        s = Evaluator.autofix(norm(s))
        var ev = Evaluator.eval(s, dram, nand)
        repeat(70) {
            val c = ArrayList<PhoneSpec>(40)
            chips.filter { it.price > s.chipInfo.price && it.antutu > s.chipInfo.antutu }.take(9).forEach { x -> c += s.copy(chip = x.id, modem = if (x.g5 && s.modem == "m4g") "mtk5" else s.modem); if (x.heat >= 6 && s.cool == "gr") c += s.copy(chip = x.id, modem = if (x.g5 && s.modem == "m4g") "mtk5" else s.modem, cool = "vcs") }
            after(if (fold) listOf("oledf", "oledb", "oleds", "oledm") else listOf("lcdb", "lcdg", "oledr", "oledf", "oledb", "oleds", "oledm"), s.display).take(3).forEach { c += s.copy(display = it, bezel = max(1.3f, s.bezel - 0.3f)) }
            after(listOf("s50o", "s50l", "s50i", "s50v", "s50x", "s200l", "s50m"), s.sensor).take(3).forEach { c += s.copy(sensor = it) }
            after(listOf("emmc", "ufs22", "ufs31", "ufs40", "ufs41"), s.store).take(2).forEach { c += s.copy(store = it) }
            after(listOf("gr", "vcs", "vcl") + (if (idea == 3) listOf("fan") else emptyList()), s.cool).take(1).forEach { c += s.copy(cool = it) }
            if (s.chipInfo.g5) after(listOf("m4g", "mtk5", "x35", "x75", "x85"), s.modem).take(2).forEach { c += s.copy(modem = it) }
            after(listOf("w5", "w6", "w7"), s.wifi).take(1).forEach { c += s.copy(wifi = it) }
            after(listOf("mono", "ste", "bigs"), s.speaker).take(1).forEach { c += s.copy(speaker = it) }
            after(listOf("erm", "lra", "lrax"), s.haptic).take(1).forEach { c += s.copy(haptic = it) }
            if (!s.lcd && !fold) after(listOf("fside", "fopt", "fus"), s.finger).take(1).forEach { c += s.copy(finger = it) }
            if (!fold) after(listOf("g3", "gg7", "vic", "cer"), s.glass).take(1).forEach { c += s.copy(glass = it) }
            after(listOf("pl", "al", "ti"), s.frame).take(1).forEach { c += s.copy(frame = it) }
            if (idea != 8) after(listOf("bpl", "ble", "bgl"), s.back).take(1).forEach { c += s.copy(back = it) }
            after(listOf("lion", "sic", "sic2"), s.battery).take(2).forEach { x -> val m = when (idea) { 9 -> 400; 5, 8 -> 1200; else -> 700 }; c += s.copy(battery = x, mah = s.mah + m) }
            if (s.uwMp < 50) c += s.copy(uwMp = if (s.uwMp == 0) 8 else if (s.uwMp < 12) 13 else 50)
            if (s.teleMp == 0 && idea != 9 && !fold) c += s.copy(teleMp = 50, teleX = 3f)
            if (s.ram < 16) c += s.copy(ram = if (s.ram < 8) s.ram + 2 else s.ram + 4)
            if (s.storage < 512) c += s.copy(storage = s.storage * 2)
            if (s.hz < 120) c += s.copy(hz = 120) else if (idea == 3 && s.hz < 144) c += s.copy(hz = 144)
            after(if (big && fold) listOf("F", "K", "Q") else listOf("H", "F", "K"), s.res).take(1).forEach { c += s.copy(res = it) }
            if (s.watt < 90) c += s.copy(watt = s.watt + 20)
            if (s.ip < 68) c += s.copy(ip = if (s.ip < 54) 54 else if (s.ip < 65) 65 else 68)
            if (s.wireless == 0 && price > 500) c += s.copy(wireless = 50)
            var best: PhoneSpec? = null; var bestE = ev; var bestV = 0.02
            for (x0 in c) {
                val x = Evaluator.autofix(norm(x0)); val e = Evaluator.eval(x, dram, nand)
                val dc = e.cost - ev.cost; val g = score(e) - score(ev)
                if (g <= 0.03 || e.cost > budget) continue
                val v = g / max(0.4, dc)
                if (v > bestV) { bestV = v; best = x; bestE = e }
            }
            val n = best ?: return dress(w, s, idea, price, salt)
            s = n; ev = bestE
        }
        return dress(w, s, idea, price, salt)
    }

    /** Ступени по цене: простой, средний, почти флагман, премиум. */
    fun tier(price: Double) = if (price < 200) 0 else if (price < 450) 1 else if (price < 850) 2 else 3
    /** Блоки камер каждой ступени по числу камер: 1, 2, 3, 4. Ступени не пересекаются, поэтому цена видна по спинке. */
    private val camLooks = listOf(
        listOf(listOf("v1"), listOf("v2", "vp2"), listOf("v3"), listOf("v4")),
        listOf(listOf("pl1"), listOf("sq2", "h2"), listOf("v3p", "sq3"), listOf("v4")),
        listOf(listOf("bar1"), listOf("c2", "pill2"), listOf("pill3", "tri3", "h3"), listOf("sq4")),
        listOf(listOf("c1"), listOf("bar2", "pl2"), listOf("c3", "bar3", "pl3"), listOf("c4")),
    )
    /** Наборы цветов: дешёвые яркие, дорогие сдержанные. Первый цвет стоит на витрине. */
    private val bodyLooks = listOf(
        listOf(listOf(0xE8743BL, 0x24262AL, 0x7FB4DFL), listOf(0x59B7A0L, 0x24262AL, 0xF0C24BL), listOf(0x7FB4DFL, 0x24262AL, 0xE58A9BL), listOf(0xF0C24BL, 0x24262AL, 0x59B7A0L)),
        listOf(listOf(0xA9B89EL, 0x2B2D30L, 0xF3F2EEL), listOf(0xB9A9D6L, 0x2B2D30L, 0xBFD3DDL), listOf(0x8FA6BEL, 0x2B2D30L, 0xD9BFC6L), listOf(0xD9BFC6L, 0x2B2D30L, 0xA9B89EL)),
        listOf(listOf(0x2F4A7EL, 0xF3F2EEL, 0x24262AL), listOf(0x2F6B57L, 0xF3F2EEL, 0x24262AL), listOf(0x7A3340L, 0xF3F2EEL, 0x24262AL), listOf(0x6C5F9EL, 0xF3F2EEL, 0x24262AL)),
        listOf(listOf(0x34363AL, 0xD8CFC0L, 0x3E4E5EL), listOf(0xC7B299L, 0x24262AL, 0x8E9196L), listOf(0xE6E3DCL, 0x24262AL, 0x5C6B55L), listOf(0x8E8880L, 0x1C1E21L, 0xD8CFC0L)),
    )

    /** Внешность под цену. На характеристики и себестоимость не влияет; каждый следующий телефон бренда выглядит иначе. */
    fun dress(w: World, s: PhoneSpec, idea: Int, price: Double, salt: Long = 0): PhoneSpec {
        val t = tier(price); val k = salt + idea + w.models.count { it.byPlayer }
        fun <T> pick(l: List<T>, n: Long) = l[((Rnd.int(l.size, w.seed, 41 + n) + k) % l.size).toInt()]
        val n = s.lenses.coerceIn(1, 4)
        return s.copy(
            cam = if (s.form == Form.FLIP) (if (n > 2) "h3" else "h2") else pick(camLooks[t][n - 1], t.toLong()), colors = pick(bodyLooks[t], 10L + t),
            texture = if (s.back == "ble") Texture.LEATHER else if (s.form == Form.RUGGED) Texture.LINES else pick(listOf(listOf(Texture.GLOSS, Texture.LINES), listOf(Texture.MATTE, Texture.LINES), listOf(Texture.MATTE, Texture.GLOSS), listOf(Texture.MATTE, Texture.GLOSS))[t], 20L + t),
            corner = floatArrayOf(13f, 12f, 10f, 7f)[t],
        )
    }

    /** Короткие испытания прототипа: оценка 0..100 и слова. */
    class Test(val id: String, val name: String, val score: Int, val verdict: String, val fix: PhoneSpec?, val fixLabel: String)

    fun tests(s: PhoneSpec, rel: Double = 1.0): List<Test> {
        val e = Evaluator.eval(s)
        val out = ArrayList<Test>()
        fun a(id: String, n: String, v: Double, good: String, mid: String, bad: String, fix: PhoneSpec?, label: String) {
            val x = v.toInt().coerceIn(3, 99)
            out += Test(id, n, x, if (x >= 70) good else if (x >= 45) mid else bad, if (x < 70 && fix != null && fix != s) Evaluator.autofix(fix) else null, label)
        }
        val g = if (s.form.fold) s else if (s.glass == "g3") s.copy(glass = "gg7") else if (s.glass == "gg7") s.copy(glass = "vic") else s.copy(glass = "cer")
        a("drop", "Падение", e.strength * 0.95 * (0.85 + 0.15 * rel), "Упал с полутора метров и цел", "Царапины на углу, экран цел", "Экран разбился с первого раза", g, "Поставить стекло крепче")
        a("water", "Вода", when { s.ip >= 69 -> 96.0; s.ip >= 68 -> 90.0; s.ip >= 65 -> 68.0; s.ip >= 53 -> 48.0; else -> 18.0 }, "Час под водой, всё работает", "Дождь выдержит, бассейн нет", "Вода попала в разъём и динамик", s.copy(ip = if (s.ip < 65) 65 else 68), "Улучшить уплотнения")
        a("bend", "Сгибание", if (s.form.fold) s.comp(s.hinge.ifEmpty { "h1" }).q.toDouble() else 30 + s.comp(s.frame).a * 0.5 + (s.d - 6) * 12, if (s.form.fold) "200 тысяч сгибаний без люфта" else "Не гнётся", if (s.form.fold) "Шарнир начал скрипеть" else "Слегка пружинит", if (s.form.fold) "Шарнир разболтался" else "Согнулся посередине", if (s.form.fold) s.copy(hinge = "h3") else s.copy(frame = if (s.frame == "pl") "al" else "ti"), if (s.form.fold) "Титановый шарнир" else "Рамка прочнее")
        a("heat", "Нагрев", 118 - e.heat, "Час игры, а в руке прохладно", "Тёплый, но терпимо", "Обжигает уже через 10 минут", s.copy(cool = when (s.cool) { "gr" -> "vcs"; "vcs" -> "vcl"; else -> "fan" }), "Лучше охлаждение")
        a("battery", "Батарея", e.hours * 5.2, "${Fmt.num(e.hours)} ч экрана: хватит с запасом", "${Fmt.num(e.hours)} ч экрана: до вечера хватит", "${Fmt.num(e.hours)} ч экрана: к вечеру сядет", s.copy(mah = s.mah + 700), "Батарея побольше")
        a("camera", "Камера", e.photo * 1.04, "Чёткие кадры даже ночью", "Днём хорошо, вечером шумит", "Ночью почти ничего не видно", nextSensor(s), "Сенсор лучше")
        return out
    }
    private fun nextSensor(s: PhoneSpec): PhoneSpec { val l = listOf("s8", "s13", "s50o", "s50l", "s50i", "s50v", "s50x", "s50m"); val i = l.indexOf(s.sensor).let { if (it < 0) 4 else it }; val c = s.comp(l[min(l.lastIndex, i + 1)]); return s.copy(sensor = c.id, mainMp = c.a.toInt(), mainInv = c.b.toFloat()) }

    fun phoneTime(e: Engine, d: Draft): Long { val x = Rnd.u(e.w.seed, 88, e.w.ids.toLong()); return ((Bal.d("devPhoneMin") + (Bal.d("devPhoneMax") - Bal.d("devPhoneMin")) * (0.3 * x + 0.7 * min(1.0, d.spec.chipInfo.price / 260))) * SEC).toLong() }

    fun start(e: Engine, brand: Int, d: Draft): Job { val j = Job(e.id(), brand, "phone", d.name, e.w.t, e.w.t + phoneTime(e, d), draft = d); e.w.jobs += j; e.schedule(j.end, "job", j.id); e.rev++; return j }
    fun start(e: Engine, brand: Int, d: UpdateDraft): Job {
        val t = if (d.title.isNotBlank()) d.title else when (d.kind) { "major" -> d.name.ifBlank { "Новая версия ОС" }; "feature" -> d.name.ifBlank { "Обновление функций" }; "security" -> "Обновление безопасности"; "hot" -> "Срочное исправление"; else -> d.modules.firstOrNull()?.let { Catalog.modules[it].name } ?: "Обновление" }
        val j = Job(e.id(), brand, "update", t, e.w.t, e.w.t + Software.duration(d.kind, d.tested, Rnd.h(e.w.seed, e.w.ids.toLong())), upd = d)
        e.w.jobs += j; e.schedule(j.end, "job", j.id); e.rev++; return j
    }

    /** Сбалансированное внимание сильнее крайностей, но характер телефона важен. */
    fun quality(e: Engine, brand: Int, d: Draft): Pair<DoubleArray, String> {
        val sum = d.attention.sum().coerceAtLeast(1).toDouble()
        val idea = ideas[d.idea.coerceIn(0, ideas.lastIndex)]
        val isum = idea.combo.sum().toDouble()
        val diff = (0..4).sumOf { abs(d.attention[it] / sum - idea.combo[it] / isum) }
        val hit = diff < 0.15
        val xp = min(0.06, e.w.models.count { it.brand == brand && it.byPlayer } * 0.006)
        val q = DoubleArray(5) { i ->
            val a = d.attention[i] / sum * 5
            val fromTests = if (i == 4) 0.012 * d.tested else 0.0
            (0.80 + 0.30 * (1 - Math.exp(-a * 0.95)) + xp + fromTests + (if (hit) 0.06 else 0.0) + (Rnd.u(e.w.seed, 97, e.w.ids.toLong(), i.toLong()) - 0.5) * 0.05).coerceIn(0.7, 1.28)
        }
        return q to if (hit) idea.comboName else ""
    }

    fun finish(e: Engine, id: Int) {
        val w = e.w
        val j = w.jobs.firstOrNull { it.id == id } ?: return
        w.jobs.remove(j)
        if (j.kind == "phone" && j.draft != null) {
            val (q, combo) = quality(e, j.brand, j.draft)
            val b = w.brands[j.brand]
            if (combo.isNotEmpty() && combo !in b.combos) b.combos += combo
            w.ready += Ready(j.id, j.brand, j.draft, w.t, q, combo)
            if (j.brand == w.player) e.notice(1, "${j.draft.name} готов", "Первая партия на складе. Осталось показать его миру.", "present", j.id, "ready")
        } else if (j.upd != null) {
            val r = Software.release(e, j.brand, j.upd)
            if (j.brand == w.player && r.total > 1) e.notice(0, "«${r.title}» пошло на телефоны", "Обновление увидят ${Fmt.short(r.total)} телефонов.", "rollout", r.id, "rollstart")
        }
    }

    val tones = listOf("Дерзко", "Душевно", "По делу", "Празднично")
    val toneFit = listOf(listOf(3, 4, 9), listOf(0, 5, 8, 1), listOf(2, 3, 5, 6), listOf(6, 7, 9, 0))

    /** Какие фишки можно показать на сцене и насколько они сильны. */
    fun features(e: Engine, d: Draft): List<Pair<String, Double>> {
        val s = d.spec; val ev = Evaluator.eval(s); val ref = e.expected(d.price, e.w.t)
        val out = ArrayList<Pair<String, Double>>()
        fun a(n: String, v: Double) { out += n to v }
        a("Чип ${s.chipInfo.name}", ev.perf - ref - 2)
        a("Камера ${s.mainMp} Мп", ev.photo - ref + 2)
        if (s.teleMp > 0) a("Зум ${Fmt.num(s.teleX.toDouble())}x", ev.photo - ref + 5)
        a("Батарея ${Fmt.grouped(s.mah.toLong())} мА·ч", ev.battery - ref)
        if (s.watt >= 60) a("Зарядка ${s.watt} Вт", (s.watt - 55) / 4.0)
        a("Экран ${Fmt.num(s.diag.toDouble())}″, ${s.hz} Гц", ev.screen - ref - 2)
        if (s.nits >= 2500) a("Яркость ${Fmt.grouped(s.nits.toLong())} нит", s.nits / 700.0)
        if (s.ip >= 68) a("Защита IP${s.ip}", if (d.price < 500) 12.0 else 4.0)
        if (s.d <= 6.8f && !s.form.fold) a("Толщина ${Fmt.num(s.d.toDouble())} мм", (7.4 - s.d) * 10)
        if (s.form.fold) a("Складной экран", 16.0)
        if (s.form == Form.RUGGED) a("Не боится бетона", 12.0)
        if (s.frame == "ti") a("Титановая рамка", 7.0)
        if (s.modular) a("Чинится дома отвёрткой", 13.0)
        if (s.cutout == Cutout.UNDER) a("Камера под экраном", 12.0)
        a("Цена ${Fmt.price(d.price)}", (Evaluator.refPrice(ev.cost * 1.0) - d.price) / d.price * 45 + 3)
        a("Поддержка ${e.w.brands.getOrNull(e.w.player)?.support ?: 3} ${Fmt.plural((e.w.brands.getOrNull(e.w.player)?.support ?: 3).toLong(), "год", "года", "лет")}", ((e.w.brands.getOrNull(e.w.player)?.support ?: 3) - 3) * 3.0)
        return out
    }

    /** Реакция зала 0..100. */
    fun applause(e: Engine, d: Draft): Int {
        val f = features(e, d).toMap()
        val v = d.highlights.map { f[it] ?: 0.0 }
        val fit = d.idea in toneFit[d.tone.coerceIn(0, 3)]
        return (46 + v.sumOf { it.coerceIn(-12.0, 18.0) } * 0.85 / max(1.0, v.size / 3.5) + (if (fit) 9 else -4) + (if (v.size in 3..4) 4 else 0) + ((e.me?.rep ?: 60.0) - 60) * 0.3).toInt().coerceIn(8, 99)
    }

    /** Версии на основе одной модели: название → что меняется. */
    val versions = listOf("Lite", "Plus", "Pro", "Ultra", "Память")
    val versionNotes = listOf("Проще чип и камера, цена ниже", "Больше экран и батарея", "Лучше камера и зум", "Всё самое лучшее", "Вдвое больше места")
    val versionPrice = listOf(0.70, 1.15, 1.30, 1.65, 1.13)

    /** Собрать версию: удачные детали базовой модели остаются, меняется только обещанное. */
    fun version(w: World, d: Draft, name: String): Draft {
        val k = versions.indexOf(name); val s = d.spec
        fun up(l: List<String>, cur: String, n: Int = 1) = l[min(l.lastIndex, max(0, l.indexOf(cur)) + n)]
        val chips = Catalog.chips.filter { it.date <= w.t && it.date > w.t - 1500 * DAY && it.maker !in setOf("Apple", "HiSilicon", "Google", "Samsung", "Xiaomi") }.sortedBy { it.antutu }
        val x = when (k) {
            0 -> { val c = chips.lastOrNull { it.antutu < s.chipInfo.antutu * 0.68 } ?: chips.firstOrNull() ?: s.chipInfo; s.copy(chip = c.id, teleMp = 0, tele2X = 0f, sensor = "s50o", mainMp = 50, mainInv = 2.88f, wireless = 0, watt = min(s.watt, 45), frame = "pl", back = "bpl", modem = if (c.g5) s.modem else "m4g") }
            1 -> { val z = 1.06f; if (s.form.fold) s.copy(mah = s.mah + 300) else s.copy(diag = s.diag * z, h = s.h * z, w = s.w * z, mah = (s.mah * 1.12f / 100).toInt() * 100) }
            2 -> nextSensor(nextSensor(s)).copy(teleMp = max(50, s.teleMp), teleX = max(3.2f, s.teleX), storage = max(256, s.storage))
            3 -> { val c = chips.lastOrNull { it.antutu > s.chipInfo.antutu * 1.1 } ?: s.chipInfo; nextSensor(nextSensor(nextSensor(s))).copy(chip = c.id, uwMp = 50, teleMp = max(50, s.teleMp), teleX = 3.5f, tele2X = if (s.form.fold) 0f else 6f, display = up(listOf("lcdb", "lcdg", "oledr", "oledf", "oledb", "oleds", "oledm"), s.display, 2), ram = max(12, s.ram), storage = max(512, s.storage), frame = "ti", cool = "vcl") }
            else -> s.copy(storage = min(2048, s.storage * 2), ram = if (s.ram < 16) s.ram + 4 else s.ram)
        }
        val y = x.copy(nits = if (x.display != s.display) x.comp(x.display).a.toInt() else x.nits)
        val price = Evaluator.nice(d.price * versionPrice[max(0, k)])
        // Lite и Ultra узнаются по блоку камер: число линз на спинке совпадает с настоящим
        val z = if ((k == 0 || k == 3) && y.lenses != s.lenses) y.copy(cam = dress(w, y, d.idea, price).cam) else y
        val nm = if (k == 4) "${d.name} ${y.storage} ГБ" else "${d.name} $name"
        return d.copy(name = nm, spec = Evaluator.autofix(z), price = price, run = max(20_000, d.run / 3), variants = emptyList())
    }

    /** Показать телефон миру сейчас или назначить старт продаж на дату. */
    fun announce(e: Engine, r: Ready, highlights: List<String>, tone: Int, days: Int): Model? {
        val w = e.w
        if (days <= 0) return launch(e, r, highlights, tone)
        w.ready.remove(r)
        val n = Ready(r.id, r.brand, r.draft.copy(highlights = highlights, tone = tone), r.t, r.qa, r.combo, w.t + days * DAY)
        w.ready += n; e.schedule(n.at, "launch", n.id); e.rev++
        News0.add(e, "announce", r.brand, vars = mapOf("n" to r.draft.name, "x" to "${Season.date(n.at).dayOfMonth} ${Fmt.months[Season.date(n.at).monthValue - 1]}"))
        return null
    }

    fun launch(e: Engine, r: Ready, highlights: List<String>, tone: Int): Model {
        val m = launchOne(e, r, highlights, tone)
        // Версии делят между собой внимание покупателя, поэтому каждая чуть слабее одиночной модели
        val family = r.draft.variants.filter { it in versions }.distinct()
        if (family.isNotEmpty()) {
            val all = listOf(m) + family.map { v -> launchOne(e, Ready(e.id(), r.brand, version(e.w, r.draft, v).copy(base = m.id, line = m.line), r.t, r.qa), highlights.filter { h -> h.startsWith("Поддержка") || h.startsWith("Цена") }, tone, false) }
            e.market { for (x in all) x.bias -= Bal.d("familySplit") * kotlin.math.ln(all.size.toDouble()) }
        }
        return m
    }

    private fun launchOne(e: Engine, r: Ready, highlights: List<String>, tone: Int, main: Boolean = true): Model {
        val w = e.w
        val d = r.draft.copy(highlights = highlights, tone = tone)
        val b = w.brands[r.brand]
        val clap = applause(e, d)
        val base = w.models.getOrNull(d.base)
        val m = Model(w.models.size, b.id, d.line.ifBlank { base?.takeIf { it.brand == b.id }?.line ?: "Мои модели" }, d.name, d.spec, w.t, d.price, d.price, 0.0, "sim", real = false, byPlayer = true, qa = r.qa, countries = d.countries, ads = 1.0 + d.ads * 0.9)
        m.fT = w.t; m.highlights = highlights; m.tests = d.tested
        m.bias = Market.biasFor(w, d.price) + channelBonus(d.channels)
        m.hype = 0.35 + clap / 55.0 + if (r.at > 0) min(0.15, (r.at - r.t) / DAY * 0.006) else 0.0
        m.endSale = w.t + 6000 * DAY
        m.support = w.t + b.support * 365 * DAY + 200 * DAY
        m.verAtSale = Software.latest(w, b.id).id
        m.priceLog += PricePoint(w.t, d.price)
        m.num = d.channels
        w.models += m
        w.ready.remove(r)
        e.touch(m)
        val cost = e.costOf(m)
        b.money[2] += 14e6 + cost * 42_000 + d.ads * 1e6
        b.money[3] += Bal.d("adsCostPerPoint") * d.ads * (if (d.countries.isEmpty()) Catalog.nC else d.countries.size)
        e.make(m, d.run)
        b.money[7] += d.run * 0.6
        // выявленные проблемы разработки превращаются в известные причины
        if (Rnd.u(w.seed, 7990, m.id.toLong()) < (1.12 - r.qa[3]) * 2.2) {
            val f = listOf("drain", "overheat", "cam_soft", "freeze", "net_drop")[Rnd.int(5, w.seed, 7991, m.id.toLong())]
            val mod = Catalog.modules.first { f in it.heals }.i
            val g = Bug(w.bugs.size, b.id, Catalog.faultIdx.getValue(f), mod, 900 + 2600 * (1.2 - r.qa[3]), "Прошивку не успели довести до старта продаж: «${Catalog.modules[mod].name}» работает с ошибкой", w.t, "первая прошивка ${m.name}")
            w.bugs += g; m.bugs += BugOn(g.id, 0.8)
        }
        e.settle(); m.onSale = true
        Rivals.batchLuck(e, m)
        Faults.refresh(e, m, w.t, true)
        e.replan()
        val plan = w.plan.firstOrNull { it.model == m.id }?.plan?.sum() ?: 0
        m.preorders = min(m.stock, (plan * (0.4 + clap / 60.0)).toLong())
        if (m.preorders > 0) preship(e, m)
        for (k in 0..6) e.schedule(w.t + 5000 + k * 2300L, "press", m.id, k)
        for (k in 1..34) e.schedule(w.t + 45_000 + (k * k * 1100L) + k * 21_000L, "burst", m.id, k)
        if (main) News0.launch(e, m, null)
        e.schedule(w.t + 26 * HOUR, "news", m.id, 2, "day1")
        e.rev++
        return m
    }

    /** Предзаказы уезжают покупателям сразу, сверх обычных продаж дня. */
    private fun preship(e: Engine, m: Model) {
        val row = e.w.plan.firstOrNull { it.model == m.id } ?: return
        e.shipNow(m, spread(m.preorders, DoubleArray(row.plan.size) { row.plan[it].toDouble() }))
    }

    fun channelBonus(ch: Int): Double { var x = -0.35; for ((i, v) in listOf(.12, .11, .05, .10).withIndex()) if (ch shr i and 1 == 1) x += v; return x }
    val channels = listOf("Операторы", "Сети магазинов", "Свой магазин", "Интернет")
}
