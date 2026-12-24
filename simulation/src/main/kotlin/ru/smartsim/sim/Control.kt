package ru.smartsim.sim

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Действие над телефонами: группа или один. */
data class Act(val kind: String, val target: Target, val module: Int = -1, val text: String = "")
class Forecast(val phones: Long, val lines: List<String>, val harm: Int)

/** Центр управления: действия, их последствия и отмена в первые 10 секунд. */
object Control {
    const val UNDO_MS = 10_000L
    class Kind(val id: String, val title: String, val done: String, val harm: Int)
    val kinds = listOf(
        Kind("off", "Отключить", "Отключено", 3), Kind("on", "Включить", "Включено", 0), Kind("reboot", "Перезагрузить", "Перезагружено", 1), Kind("lock", "Заблокировать", "Заблокировано", 3), Kind("unlock", "Разблокировать", "Разблокировано", 0),
        Kind("update", "Обновить", "Обновляется", 0), Kind("rollback", "Откатить версию", "Откат выполнен", 1), Kind("wipe", "Сбросить", "Сброшено", 3), Kind("msg", "Сообщение на экран", "Сообщение показано", 0),
        Kind("fnoff", "Выключить функцию", "Функция выключена", 2), Kind("fnon", "Включить функцию", "Функция включена", 0), Kind("charge", "Ограничить заряд 80%", "Заряд ограничен", 1), Kind("no5g", "Отключить 5G", "5G отключён", 1), Kind("save", "Режим экономии", "Экономия включена", 1),
        Kind("restore", "Вернуть всё как было", "Всё возвращено", 0),
    )
    fun kind(id: String) = kinds.first { it.id == id }

    private class Undo(val id: Int, val until: Long, val back: () -> Unit)
    private var undo: Undo? = null

    private fun models(e: Engine, t: Target): List<Model> = e.w.models.filter { (t.brand < 0 || it.brand == t.brand) && (t.model < 0 || it.id == t.model) && (t.form != 1 || it.spec.form.fold) && (e.w.settings.allBrands || it.brand == e.w.player) && e.active(it.id) > 0 }

    fun forecast(e: Engine, a: Act): Forecast {
        val t = a.target
        val n = if (a.kind == "on") Stats.health(e, { m -> m in models(e, t) }).off else if (t.device.isNotEmpty()) 1 else models(e, t).sumOf { m -> val c = e.activeByCountry(m.id); var s = 0.0; for (k in c.indices) if (c[k] > 0) s += c[k] * Software.share(e, m, t, k); s }.toLong()
        val foreign = t.device.isEmpty() && t.brand != e.w.player
        val who = "${Fmt.short(n)} ${if (n < 10_000) Fmt.plural(n, "телефон", "телефона", "телефонов") else "телефонов"}"
        val l = when (a.kind) {
            "off" -> listOf("Погаснет: $who", "Люди не смогут звонить, платить и вызвать помощь", if (foreign) "Чужие телефоны: будет международный скандал" else "Доверие и акции упадут, начнутся иски")
            "on" -> listOf("Снова заработает: $who", "Доверие вернётся не сразу")
            "reboot" -> listOf("Перезагрузится: $who", "Связи не будет около минуты", "Поможет от зависаний и пропавшей сети, стекло не починит")
            "lock" -> listOf("Заблокируется: $who", "Владельцы увидят только экран блокировки", "Начнутся жалобы и проверки")
            "unlock" -> listOf("Откроется: $who")
            "wipe" -> listOf("Сотрутся фото и заметки: $who", "Память освободится, но люди разозлятся надолго")
            "msg" -> listOf("Сообщение увидят: $who")
            "fnoff" -> listOf("Функция «${Catalog.modules[a.module].name}» пропадёт: $who", "Довольство снизится")
            "fnon" -> listOf("Функция «${Catalog.modules[a.module].name}» вернётся: $who")
            "charge" -> listOf("Заряд остановится на 80%: $who", "Батареи прослужат дольше, риск вздутия и возгорания меньше", "Время работы сократится на пятую часть")
            "no5g" -> listOf("Останется только 4G: $who", "Меньше нагрева и расхода, но интернет медленнее")
            "save" -> listOf("Экономия включится: $who", "Работают дольше, но не так плавно")
            "rollback" -> listOf("Вернётся прошлая версия ОС: $who", "Ошибки новой версии исчезнут вместе с её пользой")
            "update" -> listOf("Обновление увидят: $who")
            else -> listOf("Все ограничения снимутся: $who")
        }
        return Forecast(n, l, kind(a.kind).harm)
    }

    /** Выполнить сразу. Последствия для доверия приходят после окна отмены. */
    fun act(e: Engine, a: Act): Int {
        val w = e.w
        commitUndo()
        val t = a.target
        if (t.device.isNotEmpty()) { one(e, a); return -1 }
        val ms = models(e, t)
        val n = forecast(e, a).phones
        val back = ms.map { m -> val off = m.off.copyOf(); val lim = m.limits.copyOf(); val fn = m.fnOff.copyOf(); val sat = m.sat; val st = m.fStock.copyOf(); val cu = m.fCum.copyOf()
            val f: () -> Unit = { m.off = off; m.limits = lim; m.fnOff = fn; m.sat = sat; System.arraycopy(st, 0, m.fStock, 0, NF); System.arraycopy(cu, 0, m.fCum, 0, NF); e.touch(m); Faults.refresh(e, m, w.t) }
            f
        }
        val inst = if (a.kind == "rollback") ms.associate { it.id to w.installs[it.id].orEmpty().map { i -> i.ver to i.cnt.copyOf() } } else emptyMap()
        val offedBefore = w.offed.filter { it.active }
        val nC = Catalog.nC
        for (m in ms) {
            Faults.settle(m, w.t)
            val c = e.activeByCountry(m.id)
            var s = 0.0; var tot = 0.0
            val sh = DoubleArray(nC) { k -> if (c[k] > 0) { val x = Software.share(e, m, t, k); s += x * c[k]; tot += c[k]; x } else if (t.country < 0 || t.country == k) t.percent / 100.0 else 0.0 }
            val avg = if (tot > 0) (s / tot).coerceIn(0.0, 1.0) else 0.0
            fun lim(k: Int, on: Boolean) { m.limits[k] = (if (on) m.limits[k] + (1 - m.limits[k]) * avg else m.limits[k] * (1 - avg)).toFloat() }
            when (a.kind) {
                "off" -> { if (m.off.isEmpty()) m.off = FloatArray(nC); for (k in 0 until nC) m.off[k] = (m.off[k] + (1 - m.off[k]) * sh[k]).toFloat() }
                "on" -> if (m.off.isNotEmpty()) for (k in 0 until nC) m.off[k] = (m.off[k] * (1 - sh[k])).toFloat().let { if (it < 1e-4f) 0f else it }
                "reboot" -> { for (f in Catalog.faults) if ("reboot" in f.fixes) m.fStock[f.i] *= 1 - 0.85 * avg; m.sat -= 0.4 * avg }
                "lock" -> { lim(Lim.LOCK, true); m.sat -= 18 * avg }
                "unlock" -> lim(Lim.LOCK, false)
                "wipe" -> { for (f in Catalog.faults) if (!f.hw) m.fStock[f.i] *= 1 - 0.8 * avg; m.sat -= 22 * avg }
                "charge" -> lim(Lim.CHARGE, true)
                "no5g" -> lim(Lim.NO5G, true)
                "save" -> lim(Lim.SAVE, true)
                "fnoff", "fnon" -> fn(m, a.module, avg, a.kind == "fnoff")
                "rollback" -> back(e, m, t)
                "restore" -> { for (k in 0 until LIMITS) m.limits[k] = (m.limits[k] * (1 - avg)).toFloat(); if (m.fnOff.isNotEmpty()) for (k in m.fnOff.indices) m.fnOff[k] = (m.fnOff[k] * (1 - avg)).toFloat(); if (m.off.isNotEmpty()) for (k in 0 until nC) m.off[k] = (m.off[k] * (1 - sh[k])).toFloat() }
            }
            e.touch(m); Faults.refresh(e, m, w.t)
        }
        if (a.kind == "msg") { w.msgs += Msg(e.id(), w.t, t, a.text); if (w.msgs.size > 12) w.msgs.removeAt(0) }
        if (a.kind == "on" || a.kind == "restore") for (o in offedBefore) if (Stats.health(e, { m -> (o.target.brand < 0 || m.brand == o.target.brand) && (o.target.model < 0 || m.id == o.target.model) }).off < 100) o.active = false
        val o = Offed(e.id(), w.t, t, title(e, t), n, kind = a.kind)
        w.offed += o
        while (w.offed.size > 60) w.offed.removeAt(0)
        undo = Undo(o.id, w.t + UNDO_MS) {
            back.forEach { it() }
            for ((id, l) in inst) { val cur = w.installs[id] ?: continue; for ((ver, cnt) in l) cur.firstOrNull { it.ver == ver }?.let { System.arraycopy(cnt, 0, it.cnt, 0, cnt.size) }; cur.removeAll { c -> l.none { it.first == c.ver } } }
            w.offed.remove(o); offedBefore.forEach { it.active = true }
            if (a.kind == "msg") w.msgs.removeAt(w.msgs.lastIndex)
        }
        e.schedule(w.t + UNDO_MS, "aftermath", o.id)
        e.rev++
        return o.id
    }
    fun undo(e: Engine, id: Int): Boolean { val u = undo ?: return false; if (u.id != id || e.w.t > u.until) return false; u.back(); undo = null; e.rev++; return true }
    private fun commitUndo() { undo = null }

    private fun fn(m: Model, k: Int, s: Double, off: Boolean) {
        if (m.fnOff.isEmpty()) m.fnOff = FloatArray(47)
        m.fnOff[k] = (if (off) m.fnOff[k] + (1 - m.fnOff[k]) * s else m.fnOff[k] * (1 - s)).toFloat()
        m.limits[Lim.CAM] = m.fnOff[0]
        m.limits[Lim.FN_OFF] = min(1f, m.fnOff.drop(1).sum() / 3f)
    }
    private fun back(e: Engine, m: Model, t: Target) {
        val w = e.w
        val l = w.installs[m.id] ?: return
        val from = l.filter { i -> i.cnt.sum() > 0 && (t.ver < 0 || i.ver == t.ver) }.maxByOrNull { w.vers[it.ver].let { v -> v.major * 100 + v.minor } } ?: return
        val v = w.vers[from.ver]
        val p = w.vers.filter { it.brand == m.brand && Software.older(it, v) }.maxByOrNull { it.major * 100 + it.minor } ?: return
        val to = l.firstOrNull { it.ver == p.id } ?: Inst(p.id, LongArray(Catalog.nC)).also { l += it }
        for (c in from.cnt.indices) { val x = (from.cnt[c] * Software.share(e, m, t.copy(ver = -1), c)).toLong(); from.cnt[c] -= x; to.cnt[c] += x }
        m.bugs.removeAll { w.bugs[it.bug].source == v.shell }
        m.sat -= 1.0
    }

    fun title(e: Engine, t: Target): String {
        val w = e.w
        val p = ArrayList<String>()
        if (t.model >= 0) p += w.models[t.model].name else if (t.brand >= 0) p += w.brands[t.brand].name else p += "Все телефоны"
        if (t.country >= 0) p += Catalog.countries[t.country].name
        if (t.ver >= 0) p += w.vers[t.ver].shell
        if (t.minAge > 0 || t.maxAge > 0) p += if (t.maxAge > 0) "до ${Fmt.num(t.maxAge, 0)} лет" else "старше ${Fmt.num(t.minAge, 0)} лет"
        if (t.badBattery) p += "слабая батарея"
        if (t.faulty) p += "с проблемами"
        if (t.beta) p += "бета-тестеры"
        if (t.percent < 100) p += "${t.percent}%"
        return p.joinToString(" · ")
    }

    /** Окно отмены закрылось: люди, биржа и государства реагируют. */
    fun aftermath(e: Engine, id: Int, x: Int) {
        val w = e.w
        val o = w.offed.firstOrNull { it.id == id } ?: return
        if (undo?.id == id) undo = null
        val me = e.me ?: return
        val hit = HashMap<Int, Double>(); var all = 0.0
        for (m in models(e, o.target)) { val c = e.activeByCountry(m.id); var s = 0.0; for (k in c.indices) if (c[k] > 0) s += c[k] * Software.share(e, m, o.target, k); hit.merge(m.brand, s) { a, b -> a + b }; all += s }
        val where = if (o.target.country >= 0) Catalog.countries[o.target.country].name else "Весь мир"
        val vars = mapOf("n" to Fmt.short(o.count), "c" to where)
        when (o.kind) {
            "off" -> {
                if (o.count < 100) return
                e.settle()
                for ((b, n) in hit) {
                    val br = w.brands[b]; val sh = (n / max(1L, e.brandActive(b))).coerceIn(0.0, 1.0)
                    if (b == me.id) {
                        val k = sh.pow(0.4)
                        br.trust = max(3.0, br.trust - Bal.d("trustOffPenalty") * 2.2 * k); br.rep = max(3.0, br.rep - 12 * k); br.shares *= 1 - 0.28 * k; br.fit = max(0.05, br.fit * (1 - 0.55 * k)); br.loyalty = max(5.0, br.loyalty - 12 * k)
                        val fine = n * 9; br.money[8] += fine
                        if (x == 0) e.schedule(w.t + 3 * HOUR, "aftermath", id, 1)
                    } else {
                        me.trust = max(3.0, me.trust - 16 * (n / 5e7).coerceIn(0.05, 1.0).pow(0.35)); me.rep = max(3.0, me.rep - 9 * (n / 5e7).coerceIn(0.05, 1.0).pow(0.35)); me.shares *= 0.93
                        br.fit = max(0.05, br.fit * (1 - 0.18 * sh)); br.shares *= 1 - 0.08 * sh
                    }
                }
                val foreign = hit.filter { it.key != me.id }.maxByOrNull { it.value }
                if ((hit[me.id] ?: 0.0) > 0) News0.add(e, "off_own", me.id, big = true, vars = vars)
                if (foreign != null && foreign.value > 0) { News0.add(e, "off_foreign", me.id, big = true, vars = vars + ("r" to if (o.target.brand < 0) "всех марок" else w.brands[foreign.key].name)); if (x == 0) e.schedule(w.t + 3 * HOUR, "aftermath", id, 1) }
                if (x == 0 && o.target.country >= 0) { val c = o.target.country; val part = all / max(1.0, w.models.sumOf { e.activeC(it.id, c).toDouble() }); if (part > 0.05) { val d = if (part > 0.3) 60 else 21; w.ban["${me.id}:$c"] = w.t + d * DAY; News0.add(e, "ban", me.id, big = true, vars = mapOf("c" to where, "n" to "$d дней")) } }
                e.replan()
                e.notice(2, "Последствия отключения", "$where: погасло ${Fmt.short(o.count)} телефонов. Доверие падает, продажи замедляются.", "control", id, "off")
            }
            "off1" -> Unit
            "on" -> if (o.count > 1000) { News0.add(e, "back_on", me.id, vars = vars); me.trust = min(100.0, me.trust + 3) }
            "lock" -> if (o.count > 1000) { News0.add(e, "lock", me.id, big = true, vars = vars); me.trust = max(3.0, me.trust - 9 * (o.count / 1e7).coerceIn(0.1, 1.0)) }
            "wipe" -> if (o.count > 1000) { News0.add(e, "wipe", me.id, big = true, vars = vars); me.trust = max(3.0, me.trust - 12 * (o.count / 1e7).coerceIn(0.1, 1.0)) }
            "charge", "no5g", "save", "fnoff" -> if (o.count > 100_000) { val m = o.target.model
                val why = when (o.kind) { "charge" -> "заряд до 80%"; "no5g" -> "без 5G"; "save" -> "режим экономии"; else -> "часть функций выключена" }
                News0.add(e, "limit", if (o.target.brand >= 0) o.target.brand else me.id, m, vars = vars + mapOf("x" to why, "m" to (w.models.getOrNull(m)?.name ?: "телефоны"))); me.trust = max(3.0, me.trust - (if (o.kind == "fnoff") 4.0 else 1.5) * (o.count / 2e7).coerceIn(0.1, 1.0)) }
        }
        if (x == 1 && o.kind == "off") { val sum = o.count * 14.0; me.money[8] += sum; News0.add(e, "lawsuit", me.id, vars = mapOf("n" to Fmt.money(sum))) }
        e.rev++
    }

    // ---------- один телефон ----------
    private fun one(e: Engine, a: Act) {
        val w = e.w
        val o = own(e, a.target.device)
        val d = Devices.byKey(e, a.target.device) ?: return
        fun log(s: String) { o.log += LogLine(w.t, s); if (o.log.size > 40) o.log.removeAt(0) }
        when (a.kind) {
            "off" -> { o.off = 1; log("Отключён тобой") }
            "on" -> { o.off = -1; log("Включён тобой") }
            "reboot" -> { o.bootAt = w.t; val ok = d.faults.filter { "reboot" in Catalog.faults[it].fixes }; o.healed += ok; o.healT = w.t; log(if (ok.isEmpty()) "Перезагружен" else "Перезагружен: ${ok.joinToString { Fmt.lower(Catalog.faults[it].name) }}, прошло") }
            "lock" -> { o.locked = true; log("Заблокирован") }
            "unlock" -> { o.locked = false; log("Разблокирован") }
            "wipe" -> { o.wiped = w.t; o.healed += d.faults.filter { !Catalog.faults[it].hw }; o.healT = w.t; o.note = ""; o.bootAt = w.t; log("Сброшен до заводских настроек") }
            "msg" -> { o.message = a.text; log("Получил сообщение: «${a.text}»") }
            "charge" -> { toggle(o, Lim.CHARGE); log(if (Lim.CHARGE in o.limits) "Заряд ограничен до 80%" else "Ограничение заряда снято") }
            "no5g" -> { toggle(o, Lim.NO5G); log(if (Lim.NO5G in o.limits) "5G отключён" else "5G включён") }
            "save" -> { toggle(o, Lim.SAVE); log(if (Lim.SAVE in o.limits) "Экономия включена" else "Экономия выключена") }
            "fnoff" -> { if (100 + a.module !in o.limits) o.limits += 100 + a.module; log("Выключено: ${Catalog.modules[a.module].name}") }
            "fnon" -> { o.limits -= 100 + a.module; log("Включено: ${Catalog.modules[a.module].name}") }
            "update" -> { val v = Software.latest(w, w.models[d.model].brand); val cur = Devices.verOf(e, d); if (Software.canGet(w, w.models[d.model], v) && Software.older(w.vers[cur], v)) { o.ver = v.id; o.bootAt = w.t; o.healed += d.faults.filter { !Catalog.faults[it].hw }; o.healT = w.t; log("Обновлён до ${v.shell}") } else log("Проверил обновления: стоит последняя доступная версия") }
            "rollback" -> { val cur = w.vers[Devices.verOf(e, d)]; val p = w.vers.filter { it.brand == cur.brand && Software.older(it, cur) }.maxByOrNull { it.major * 100 + it.minor }; if (p != null) { o.ver = p.id; o.bootAt = w.t; log("Откат на ${p.shell}") } }
            "repair" -> { val hw = d.faults.filter { Catalog.faults[it].hw }; o.healed += hw; o.healT = w.t; if (d.health < 85) o.swapped = true; val did = hw.map { Fmt.lower(Catalog.faults[it].name) } + (if (d.health < 85) listOf("новая батарея") else emptyList()); log("Бесплатный ремонт: " + did.ifEmpty { listOf("проверка, всё цело") }.joinToString()); w.brands[w.models[d.model].brand].money[4] += 30.0 }
            "restore" -> { o.limits.clear(); o.off = -1; o.locked = false; log("Все ограничения сняты") }
            "fav" -> o.fav = !o.fav
        }
        e.rev++
    }
    private fun toggle(o: Own, k: Int) { if (k in o.limits) o.limits -= k else o.limits += k }
    fun own(e: Engine, key: String): Own = e.w.own.getOrPut(key) { Own(key) }

    // ---------- поломки: решения ----------
    /** Программа по плохой партии: 1 бесплатный ремонт, 2 отзыв. */
    fun plan(e: Engine, d: Defect, kind: Int) {
        val w = e.w; val m = w.models[d.model]; val b = w.brands[m.brand]
        if (d.plan >= kind) return
        d.plan = kind; d.known = true; d.stopped = true; d.to = min(d.to, w.t)
        val n = (e.active(m.id) * e.defectShare(d)).toLong()
        News0.add(e, if (kind == 2) "recall" else "repair", b.id, m.id, big = b.id == w.player, vars = mapOf("f" to Fmt.lower(Catalog.faults[d.fault].name), "n" to Fmt.short(n)))
        b.trust = min(100.0, b.trust + if (kind == 2) 3.0 else 1.5)
        e.rev++
    }
    fun freeRepair(e: Engine, m: Model, f: Int) {
        m.free[f] = e.w.t + 90 * DAY
        for (d in e.defectsOf(m.id)) if (d.fault == f && d.fixed < 0.9) plan(e, d, 1)
        if (e.defectsOf(m.id).none { it.fault == f }) News0.add(e, "repair", m.brand, m.id, vars = mapOf("f" to Fmt.lower(Catalog.faults[f].name), "n" to Fmt.short(Faults.stock(m, f, e.w.t))))
        e.w.brands[m.brand].let { it.trust = min(100.0, it.trust + 1.2) }
        e.rev++
    }
    /** Исправленная ревизия: новые телефоны собирают иначе и с другим поставщиком. */
    fun revise(e: Engine, m: Model, f: Int) {
        val w = e.w
        m.revision++
        m.revFix[f] = RevFix(m.revision, 0.35)
        for (d in e.defectsOf(m.id)) if (d.fault == f) { d.stopped = true; d.known = true; d.to = min(d.to, w.t) }
        w.brands[m.brand].money[2] += 5e6
        News0.add(e, "revision", m.brand, m.id, vars = mapOf("f" to Fmt.lower(Catalog.faults[f].name), "n" to "${m.revision}"))
        e.rev++
    }
}

/** Понятный план: что сделать с поломкой. */
class FixPlan(val kind: String, val title: String, val text: String, val model: Int, val fault: Int, val draft: UpdateDraft? = null, val defect: Int = -1)

object Doctor {
    /** Решения по порядку: первое самое разумное, его и запускает кнопка «Исправить». */
    fun plans(e: Engine, m: Model, f: Int): List<FixPlan> {
        val w = e.w
        val i = Catalog.faults[f]
        val out = ArrayList<FixPlan>()
        if (!i.hw) {
            val bugs = m.bugs.map { w.bugs[it.bug] }.filter { it.fault == f }
            val cause = Faults.causes(e, m, f).first()
            val mods = (bugs.map { it.module } + Catalog.modules.filter { i.id in it.heals }.map { it.i }).distinct().take(if (bugs.isEmpty()) 2 else 1)
            val names = mods.joinToString { "«${Catalog.modules[it].name}»" }
            val wide = bugs.isNotEmpty() && w.models.count { x -> x.brand == m.brand && x.bugs.any { it.bug == bugs.first().id } } > 1
            val d = UpdateDraft("hot", "", mods, bugs.map { it.id }, Target(brand = m.brand, model = if (wide) -1 else m.id), 0, tested = true, notes = listOf("Исправлено: ${Fmt.lower(i.name)}") + mods.map { Catalog.modules[it].notes.first() })
            out += FixPlan("hot", "Исправить обновлением", if (bugs.isNotEmpty()) "Обновим $names и уберём ошибку. Раздача всем сразу, около пяти минут." else "Улучшим $names. Причина глубже (${Fmt.lower(cause.text)}), поэтому сбоев станет меньше, но не ноль.", m.id, f, d)
            if (w.rollouts.any { r -> r.newBugs.any { g -> bugs.any { it.id == g } } && r.state != Software.ROLLED }) out += FixPlan("undo", "Отозвать плохое обновление", "Телефоны вернутся на прежнюю версию за минуты.", m.id, f)
            if ("reboot" in i.fixes) out += FixPlan("reboot", "Перезагрузить все ${m.name}", "Поможет прямо сейчас, но причина останется.", m.id, f)
            if ("limit" in i.fixes) out += FixPlan("save", "Включить экономию", "Меньше нагрев, чуть медленнее работа.", m.id, f)
        } else {
            val d = e.defectsOf(m.id).filter { it.fault == f && it.fixed < 0.9 }.maxByOrNull { e.defectShare(it) * it.perYear }
            val n = if (d != null) (e.active(m.id) * e.defectShare(d)).toLong() else 0
            val recall = d?.let { FixPlan("recall", "Отозвать партию", "Заменим ${Fmt.short(n)} телефонов из плохой партии. Дорого, но честно.", m.id, f, defect = it.id) }
            val free = FixPlan("repair", "Чинить бесплатно", "Три месяца бесплатного ремонта. Люди это ценят.", m.id, f, defect = d?.id ?: -1)
            val rev = if (m.onSale) FixPlan("revision", "Выпустить исправленную ревизию", "Новые телефоны соберут иначе и с другим поставщиком. Уже проданные не изменятся.", m.id, f) else null
            val lim = if ("limit" in i.fixes) FixPlan("charge", "Ограничить заряд до 80%", "Батареям станет легче сразу. Время работы сократится.", m.id, f) else null
            if (d != null && i.severity >= 9) listOfNotNull(recall, lim, free, rev).let { out += it }
            else if (d != null) listOfNotNull(free, recall, rev, lim).let { out += it }
            else if (f == Faults.iWear) listOfNotNull(free, lim, rev).let { out += it }
            else listOfNotNull(if (m.onSale && Faults.causes(e, m, f).first().kind == "factor") rev else null, free, lim, rev).distinct().let { out += it }
        }
        return out
    }

    /** Запустить решение. Возвращает короткий итог для экрана. */
    fun run(e: Engine, p: FixPlan): String {
        val w = e.w; val m = w.models[p.model]
        return when (p.kind) {
            "hot" -> { Studio.start(e, m.brand, p.draft!!); "Исправление уже делают. Через несколько секунд оно пойдёт на телефоны." }
            "undo" -> { val g = m.bugs.map { it.bug }; w.rollouts.filter { r -> r.newBugs.any { it in g } }.forEach { Software.rollback(e, it) }; "Обновление отозвано." }
            "reboot" -> { Control.act(e, Act("reboot", Target(brand = m.brand, model = m.id))); "Телефоны перезагружаются." }
            "save" -> { Control.act(e, Act("save", Target(brand = m.brand, model = m.id))); "Экономия включена." }
            "charge" -> { Control.act(e, Act("charge", Target(brand = m.brand, model = m.id))); "Заряд ограничен до 80%." }
            "recall" -> { Control.plan(e, w.defects[p.defect], 2); "Отзыв начался. Партию меняют в сервисах." }
            "repair" -> { Control.freeRepair(e, m, p.fault); "Бесплатный ремонт открыт на три месяца." }
            else -> { Control.revise(e, m, p.fault); "Завод перешёл на ревизию ${m.revision}." }
        }
    }
}
