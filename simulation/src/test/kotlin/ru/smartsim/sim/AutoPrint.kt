package ru.smartsim.sim

/** Ручная проверка автосборки: что получается и сколько баллов даёт пресса. */
object AutoPrint {
    @JvmStatic fun main(a: Array<String>) {
        val e = T.samsung(31, 2)
        for (i in Studio.ideas.indices) for (k in listOf(0.5, 1.0, 1.7)) {
            val p = Evaluator.nice(Studio.ideas[i].price * k); val d = T.draft(e, "П$i $k", i, p, 100_000)
            val m = T.launch(e, d); val ev = e.eval(m); val s = m.spec
            println("${Studio.ideas[i].name} ${Fmt.price(p)}: пресса ${m.press} себест ${ev.cost.toInt()} рек ${ev.recommended.toInt()} | ${s.chipInfo.name} ${s.ram}/${s.storage} ${s.mainMp}Мп ${s.mah} ${s.watt}Вт ${s.d}мм ${ev.weight}г жар ${ev.heat.toInt()} ч ${Fmt.num(ev.hours)} | " + Press.compare(e, m).joinToString { "${it.toInt()}" } + " предз ${m.preorders}")
        }
    }
}
