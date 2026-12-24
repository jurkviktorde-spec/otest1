package ru.smartsim.app

import ru.smartsim.sim.*
import ru.smartsim.sim.Target

/** Мир для проверок экранов: месяц жизни, свои телефоны, обновления, поломки и выключенные телефоны. */
object World0 {
    fun launch(e: Engine, name: String, idea: Int, price: Double, variants: List<String> = emptyList()): Model {
        val d = Draft(name, Studio.auto(e.w, idea, price), price, attention = Studio.ideas[idea].combo, idea = idea, run = 600_000, ads = 1, tested = 6, variants = variants)
        val j = Studio.start(e, e.w.player, d); e.advance(j.end + 1); val r = e.w.ready.last()
        return Studio.launch(e, r, Studio.features(e, r.draft).sortedByDescending { it.second }.take(4).map { it.first }, 2)
    }
    fun rich(now: Long): Engine {
        val e = Game.newWorld(7, now - 32 * DAY); Game.takeBrand(e, 0)
        e.advance(e.w.t + 2 * DAY); launch(e, "Galaxy S27 Ultra", 1, 1199.0, listOf("Lite", "Память")); e.advance(e.w.t + 5 * DAY)
        val j = Studio.start(e, 0, UpdateDraft("app", "Свежая камера", listOf(Catalog.moduleIdx.getValue("camera")), emptyList(), Target(brand = 0), 1, true, notes = listOf("Ночной режим"))); e.advance(j.end + 5 * DAY)
        launch(e, "Galaxy A57", 4, 399.0); e.advance(e.w.t + 6 * DAY)
        val m = e.w.models.last(); Control.act(e, Act("off", Target(model = m.id, percent = 10)))
        Control.act(e, Act("off", Target(brand = 0, country = Catalog.countryIdx.getValue("DE"), percent = 30)))
        e.advance(now - 3 * HOUR); Studio.start(e, 0, Draft("Galaxy Air 2", Studio.auto(e.w, 2, 899.0), 899.0, idea = 2, run = 300_000)); e.advance(now)
        Studio.start(e, 0, Draft("Galaxy Neo", Studio.auto(e.w, 0, 499.0), 499.0, run = 300_000)); return e
    }
}
