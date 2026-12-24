package ru.smartsim.sim

/** Цели по желанию. Ничего не запрещают, только радуют. */
object Goals {
    private class G(val id: String, val title: String, val text: String, val a: Int = 0, val b: Int = 0, val x: Double = 0.0)

    fun fill(w: World) {
        fun br(k: String) = Catalog.brands.indexOfFirst { it.id == k }
        fun c(k: String) = Catalog.countryIdx.getValue(k)
        val l = listOf(
            G("first", "Первый телефон", "Выпусти свою первую модель"),
            G("press", "Выше 85", "Получи 85 баллов прессы", x = 85.0),
            G("press", "Почти идеал", "Получи 93 балла прессы", x = 93.0),
            G("cheap", "Телефон до $150 с прибылью", "Продай 100 тысяч дешёвых телефонов и заработай на каждом", x = 150.0),
            G("sold", "Миллионный тираж", "Продай миллион телефонов одной модели", x = 1e6),
            G("sold", "Народный телефон", "Продай 10 миллионов одной модели", x = 1e7),
            G("beat", "Обгони Apple в Германии", "Продавай в стране больше, чем Apple", br("apple"), c("DE")),
            G("beat", "Обгони Samsung в Индии", "Продавай в стране больше, чем Samsung", br("samsung"), c("IN")),
            G("beat", "Обгони Xiaomi в Испании", "Продавай в стране больше, чем Xiaomi", br("xiaomi"), c("ES")),
            G("beat", "Обгони Apple в Японии", "Продавай в стране больше, чем Apple", br("apple"), c("JP")),
            G("share", "Пять процентов мира", "Займи 5% мировых продаж за день", x = 0.05),
            G("share", "Первые в мире", "Займи 25% мировых продаж за день", x = 0.25),
            G("support", "7 лет поддержки", "Пообещай владельцам семь лет обновлений", x = 7.0),
            G("os", "Система на отлично", "Выпусти версию ОС с оценкой 88", x = 88.0),
            G("fold", "Складной без нареканий", "Складной телефон с довольством 82", x = 82.0),
            G("rep", "Доброе имя", "Подними репутацию до 85", x = 85.0),
            G("trust", "Полное доверие", "Доверие людей 92 из 100", x = 92.0),
            G("sat", "Счастливые владельцы", "Модель с довольством 88 и миллионом владельцев", x = 88.0),
            G("hours", "Три дня без розетки", "Телефон, который работает 24 часа с включённым экраном", x = 24.0),
            G("fix", "Скорая помощь", "Сними половину сбоев одним срочным исправлением"),
            G("repair", "Чинится отвёрткой", "Телефон с ремонтопригодностью 85", x = 85.0),
            G("million", "Миллион друзей", "Перемани миллион людей из других марок за месяц", x = 1e6),
            G("combo", "Знаток рецептов", "Открой 5 удачных сочетаний внимания команды", x = 5.0),
            G("lineup", "Семья телефонов", "Держи в продаже 6 своих моделей сразу", x = 6.0),
        )
        w.goals += l.mapIndexed { i, g -> Goal("${g.id}$i", g.title, g.text, on = i in setOf(0, 1, 4), a = g.a, b = g.b, x = g.x) }
    }

    /** Обгонять самого себя нельзя: при смене марки соперник в цели меняется. */
    fun retarget(w: World) {
        val apple = w.brands.first { it.key == "apple" }; val samsung = w.brands.first { it.key == "samsung" }
        for (g in w.goals) if (g.id.startsWith("beat") && g.done == 0L && g.a == w.player) {
            val x = if (w.player == apple.id) samsung else apple
            g.a = x.id; g.title = "Обгони ${x.name} в " + g.title.substringAfterLast(" в "); g.text = "Продавай в стране больше, чем ${x.name}"
        }
    }

    /** Насколько близко к цели, 0..1. */
    fun progress(e: Engine, g: Goal): Double {
        val w = e.w
        val b = e.me ?: return 0.0
        val ms = w.models.filter { it.brand == b.id && it.byPlayer }
        fun sold(m: Model) = e.batchesOf(m.id).sumOf { it.sold.sum() }.toDouble()
        val v = when (g.id.trimEnd { it.isDigit() }) {
            "first" -> if (ms.isNotEmpty()) 1.0 else 0.0
            "press" -> (ms.maxOfOrNull { it.press } ?: 0) / g.x
            "cheap" -> ms.filter { it.price <= g.x && it.price * (1 - Bal.d("channelMargin")) > e.costOf(it) }.maxOfOrNull { sold(it) / 1e5 } ?: 0.0
            "sold" -> (ms.maxOfOrNull { sold(it) } ?: 0.0) / g.x
            "beat" -> { var me = 0.0; var he = 0.0; for (r in w.plan) { val k = w.models[r.model].brand; if (k == b.id) me += r.plan[g.b]; if (k == g.a) he += r.plan[g.b] }; if (b.id == g.a || he <= 0) 0.0 else (me / he).let { if (it > 1) 1.0 else it * 0.99 } }
            "share" -> Stats.now(e).let { if (it.total > 0) it.brandDay[b.id].toDouble() / it.total / g.x else 0.0 }
            "support" -> b.support / g.x
            "os" -> (w.vers.filter { it.brand == b.id && it.custom && it.minor == 0 }.maxOfOrNull { it.press } ?: 0) / g.x
            "fold" -> (ms.filter { it.spec.form.fold && e.active(it.id) > 10_000 && w.t - it.release > 7 * DAY }.maxOfOrNull { it.sat } ?: 0.0) / g.x
            "rep" -> b.rep / g.x
            "trust" -> b.trust / g.x
            "sat" -> (ms.filter { e.active(it.id) >= 1_000_000 }.maxOfOrNull { it.sat } ?: 0.0) / g.x
            "hours" -> (ms.maxOfOrNull { Faults.live(e, it).hours } ?: 0.0) / g.x
            "fix" -> if (w.rollouts.any { it.brand == b.id && it.kind == "hot" && it.fixes.isNotEmpty() && it.total > 1000 && it.done > it.total / 2 }) 1.0 else 0.0
            "repair" -> (ms.maxOfOrNull { e.eval(it).repair } ?: 0.0) / g.x
            "million" -> w.flows.filter { it.to == b.id && it.from != b.id }.sumOf { it.n } / g.x
            "combo" -> b.combos.size / g.x
            else -> ms.count { it.onSale } / g.x
        }
        return v.coerceIn(0.0, 1.0)
    }

    fun check(e: Engine) {
        val w = e.w
        if (w.player < 0) return
        for (g in w.goals) if (g.on && g.done == 0L && progress(e, g) >= 1.0) { g.done = w.t; e.notice(1, "Цель достигнута: ${g.title}", g.text, "goals", -1, "goal") }
    }
}
