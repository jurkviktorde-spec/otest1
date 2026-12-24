package ru.smartsim.sim

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Операционные системы, приложения, функции и раздача обновлений. */
object Software {
    const val RUN = 0; const val PAUSED = 1; const val DONE = 2; const val ROLLED = 3
    private val M get() = Catalog.modules

    fun latest(w: World, brand: Int, t: Long = w.t): OsVer = w.vers.filter { it.brand == brand && it.t <= t }.maxWith(compareBy({ it.major }, { it.minor }, { it.id }))
    fun supported(m: Model, t: Long) = t < m.support

    /** Можно ли поставить версию на модель: поддержка и число крупных обновлений. */
    fun canGet(w: World, m: Model, v: OsVer): Boolean {
        if (!supported(m, w.t)) return false
        val years = ((m.support - m.release) / (365.0 * DAY)).toInt().coerceAtLeast(1)
        val fam = w.vers.filter { it.brand == m.brand && it.minor == 0 }.map { it.major }.distinct().sorted()
        val born = fam.lastOrNull { mj -> w.vers.first { it.brand == m.brand && it.major == mj }.t <= m.release + 40 * DAY } ?: fam.first()
        return fam.indexOf(v.major) - fam.indexOf(born) <= years
    }

    /** Новинки для крупной версии: название и модуль, который за них отвечает. */
    val novelties = listOf(
        "Живые обои от времени суток" to "launcher", "Папки, которые раскладываются сами" to "launcher", "Новая шторка с крупными кнопками" to "notif", "Сводка дня на экране блокировки" to "lock", "Часы в твоём стиле" to "lock",
        "Перевод звонка на лету" to "translate", "Удаление лишнего с фото" to "ai", "Краткий пересказ переписки" to "ai", "Помощник без интернета" to "assistant", "Два приложения рядом" to "perf", "Игровая панель" to "perf", "Умный заряд к будильнику" to "batprotect",
        "Глубокий сон приложений" to "powersave", "Плавные жесты" to "refresh", "Фото прямо из видео" to "camera", "Ночное видео" to "night", "Быстрая передача файлов" to "wifi", "Детский режим" to "security", "Сейф для фото" to "security", "Карта скидок в кошельке" to "wallet",
        "Поиск по всему телефону" to "settings", "Крупный простой режим" to "launcher", "Диктофон с расшифровкой" to "recorder", "Здоровье сна" to "health", "Аварийный режим через спутник" to "sos", "Поиск выключенного телефона" to "finddev",
    )
    /** Чего ещё не было у бренда; когда всё показано, список идёт по второму кругу. */
    fun fresh(w: World, brand: Int): List<Pair<String, String>> { val used = w.vers.filter { it.brand == brand }.flatMap { it.items }.toSet(); return novelties.filter { it.first !in used }.ifEmpty { novelties.map { "${it.first} 2" to it.second } } }

    // ---------- цели ----------
    fun share(e: Engine, m: Model, t: Target, c: Int): Double {
        if (t.model >= 0 && t.model != m.id || t.brand >= 0 && t.brand != m.brand || t.country >= 0 && t.country != c) return 0.0
        if (t.form == 1 && !m.spec.form.fold) return 0.0
        var k = 1.0
        if (t.ver >= 0) { val l = e.w.installs[m.id].orEmpty(); val n = l.sumOf { it.cnt[c] }.toDouble(); k *= if (n > 0) l.filter { it.ver == t.ver }.sumOf { it.cnt[c] } / n else 0.0 }
        if (t.minAge > 0 || t.maxAge > 0) {
            var n = 0.0; var s = 0.0
            for (b in e.batchesOf(m.id)) { val y = (e.w.t - b.t) / (365.25 * DAY); n += b.act[c]; if (y >= t.minAge && (t.maxAge <= 0 || y < t.maxAge)) s += b.act[c] }
            k *= if (n > 0) s / n else 0.0
        }
        if (t.badBattery) k *= Stats.badBatteryShare(e, m)
        if (t.faulty) k *= Stats.faultyShare(e, m)
        if (t.beta) k *= 0.004
        return k * t.percent / 100.0
    }

    fun count(e: Engine, t: Target): Long {
        if (t.device.isNotEmpty()) return 1
        var n = 0.0
        for (m in e.w.models) {
            if (t.model >= 0 && t.model != m.id || t.brand >= 0 && t.brand != m.brand) continue
            val a = e.activeByCountry(m.id)
            for (c in a.indices) if (a[c] > 0) n += a[c] * share(e, m, t, c)
        }
        return n.toLong()
    }

    // ---------- выпуск ----------
    fun duration(kind: String, tested: Boolean, h: Long): Long {
        val (a, b) = when (kind) { "major" -> "osMajorMin" to "osMajorMax"; "feature", "security" -> "updateMin" to "updateMax"; else -> "appMin" to "appMax" }
        val x = Bal.d(a) + (Bal.d(b) - Bal.d(a)) * ((h ushr 5 and 1023) / 1023.0)
        return (x * SEC * if (tested) 1.0 else 0.72).toLong()
    }

    /** Наглядный риск выпуска, 0..1. */
    fun risk(d: UpdateDraft): Double {
        val size = when (d.kind) { "major" -> 1.5; "feature" -> 1.0; "security" -> 0.45; "hot" -> 0.6; else -> 0.55 } * (1 + 0.05 * d.modules.size)
        val base = if (d.tested) Bal.d("bugChanceTested") else Bal.d("bugChanceFast")
        val speed = when (d.mode) { 0 -> 0.7; 1 -> 1.0; else -> 1.3 }
        return (base * size * speed).coerceIn(0.01, 0.9)
    }

    private val badFaults = listOf("drain", "overheat", "freeze", "cam_soft", "net_drop", "bootloop", "wifi_drop", "reboot", "finger_fail", "touch_soft", "greenline")

    /** Работа готова: создать версию и начать раздачу. */
    fun release(e: Engine, brand: Int, d: UpdateDraft): Rollout {
        val w = e.w
        val b = w.brands[brand]
        val id = e.id()
        val prev = latest(w, brand)
        var ver = -1
        if (d.kind == "major" || d.kind == "feature") {
            val h = { k: Long -> Rnd.u(w.seed, 3000 + id.toLong(), k) }
            val focus = { k: Int -> if (d.focus == k) 5.5 else 0.0 }
            val test = if (d.tested) 4.5 else -3.0
            val big = d.kind == "major"
            val gain = d.modules.size * (if (big) 0.55 else 0.35) + d.features.size * 0.8
            val major = if (big) prev.major + 1 else prev.major
            val minor = if (big) 0 else prev.minor + 1
            fun q(old: Double, up: Double) = (old + (74 - old) * 0.25 + up).coerceIn(25.0, 98.0)
            ver = w.vers.size
            w.vers += OsVer(
                ver, brand, b.family, major, minor, d.name.ifBlank { name(b, major, minor) }, w.t, prev.weight + (if (big) 2.6 - focus(1) * 0.5 else 0.4 - focus(1) * 0.2),
                q(prev.design, (if (big) 3.0 else 0.6) + focus(0) + h(1) * 4 - 1), q(prev.speed, focus(1) + gain * 0.5 + h(2) * 4 - (if (big) 2.0 else 0.0)),
                q(prev.battery, focus(2) + gain * 0.5 + h(3) * 4 - (if (big) 2.0 else 0.0)), q(prev.stability, focus(3) + test + h(4) * 4 - (if (big) 2.5 else 0.0)),
                q(prev.features, gain + focus(4) + (if (big) 2.0 else 0.5)), items = d.features + d.notes.take(8), custom = true,
            )
            if (big) b.lastMajor = major
            for (m in w.models) if (m.brand == brand && (m.onSale || m.release > w.t)) m.verAtSale = ver
        }
        d.look?.let { b.look = it }
        for (k in d.modules) {
            b.modVer[k] = b.modVer[k] + if (d.kind == "major") 10 - b.modVer[k] % 10 else 1
            b.modQ[k] = min(99f, b.modQ[k] + (if (d.tested) 4f else 2.6f))
        }
        val r = Rollout(id, brand, d.kind, d.title.ifBlank { title(w, b, d, ver) }, d.notes, d.modules, d.fixes, ver, d.target, d.mode, w.t, d.tested, d.force)
        // Цель раздачи
        for (m in w.models) {
            if (m.brand != brand) continue
            val a = e.active(m.id); if (a <= 0) continue
            if (ver >= 0 && !canGet(w, m, w.vers[ver])) continue
            if (ver < 0 && !supported(m, w.t) && d.kind != "hot") continue
            val per = e.activeByCountry(m.id)
            var n = 0.0; for (c in per.indices) if (per[c] > 0) n += per[c] * share(e, m, d.target, c)
            if (n >= 1) { r.tot[m.id] = n.toLong(); r.total += n.toLong() }
        }
        if (d.target.device.isNotEmpty()) { r.total = 1 }
        r.gain = if (d.tested) 1.0 else 0.72
        r.before = snapshot(e, r)
        r.ctry = LongArray(Catalog.nC)
        // Поспешный выпуск может принести ошибку; причина всегда конкретная
        val chance = risk(d)
        if (r.total > 1 && Rnd.u(w.seed, 5000 + id.toLong()) < chance) {
            val pool = if (ver >= 0 || d.modules.isEmpty()) badFaults else d.modules.flatMap { M[it].heals }.distinct().filter { it != "bat_wear" && it != "burnin" && it != "storage_full" }.ifEmpty { badFaults }
            val f = pool[Rnd.int(pool.size, w.seed, 5100 + id.toLong())]
            val fi = Catalog.faultIdx.getValue(f)
            val mod = d.modules.firstOrNull { f in M[it].heals } ?: M.firstOrNull { f in it.heals }?.i ?: Catalog.moduleIdx.getValue("perf")
            val sev = 0.5 + 1.8 * Rnd.u(w.seed, 5200 + id.toLong())
            val per = when (f) { "bootloop" -> 160.0; "greenline" -> 45.0; else -> 1500 + 5000 * sev }
            val bug = Bug(w.bugs.size, brand, fi, mod, per, bugCause(f, M[mod].name, r.title), w.t, r.title)
            w.bugs += bug
            r.newBugs += bug.id
        }
        w.rollouts += r
        if (w.rollouts.size > 120) w.rollouts.removeAll { it.state >= DONE && w.t - it.start > 300 * DAY && it.brand != w.player }
        for (k in d.fixes) w.bugs.getOrNull(k)?.fixing = true
        if (brand == w.player) for (k in d.modules) { w.taken.removeAll { it.module == k }; w.taken += Taken(k, w.t) }
        e.schedule(w.t + 1000, "roll", id)
        if (d.kind == "major") { for (k in 0..5) e.schedule(w.t + 9000 + k * 2600L, "ospress", ver, k); for (k in 1..26) e.schedule(w.t + 40_000 + k * 47_000L, "osburst", ver, k) }
        else if (r.total > 1) for (k in 1..7) e.schedule(w.t + 30_000 + k * 52_000L, "osburst", id, -k)
        News0.update(e, r)
        return r
    }

    fun bugCause(f: String, mod: String, src: String) = when (f) {
        "drain" -> "«$mod» после «$src» не даёт процессору уснуть"
        "overheat" -> "«$mod» после «$src» держит чип на полной скорости"
        "freeze", "mem_leak" -> "«$mod» после «$src» не освобождает память"
        "cam_soft" -> "Ошибка в «$mod»: камера не получает доступ к сенсору"
        "bootloop" -> "Сбой при установке «$src»: система не проходит проверку"
        "greenline" -> "«$src» подаёт на часть экранов неверное напряжение"
        "net_drop" -> "«$mod» после «$src» теряет вышку при переключении"
        else -> "Ошибка в «$mod» из выпуска «$src»"
    }

    fun name(b: Brand, major: Int, minor: Int): String {
        val info = Catalog.brands.firstOrNull { it.id == b.key }
        val base = info?.shells?.get(major) ?: run {
            val last = info?.shells?.entries?.maxByOrNull { it.key }
            if (last == null) "${b.shell} ${major}" else {
                val num = last.value.substringAfterLast(' ').toDoubleOrNull()
                if (num == null) "${b.shell} $major" else last.value.substringBeforeLast(' ') + " " + (num.toInt() + major - last.key)
            }
        }
        return if (minor == 0) base else base.removeSuffix(".0") + ".$minor"
    }

    fun title(w: World, b: Brand, d: UpdateDraft, ver: Int): String = when (d.kind) {
        "major", "feature" -> w.vers[ver].shell
        "security" -> "Обновление безопасности, ${Season.date(w.t).let { Fmt.monthsNom[it.monthValue - 1] }}"
        "hot" -> "Срочное исправление" + (d.fixes.firstOrNull()?.let { ": " + Fmt.lower(Catalog.faults[w.bugs[it].fault].name) } ?: "")
        else -> d.modules.firstOrNull()?.let { "${M[it].name} ${verText(b.modVer[it])}" } ?: "Обновление"
    }
    fun verText(v: Int) = "${v / 10}.${v % 10}"

    fun snapshot(e: Engine, r: Rollout): DoubleArray {
        var n = 0.0; val s = DoubleArray(6)
        for ((id, k) in r.tot) { val m = e.w.models[id]; val l = Faults.live(e, m); n += k; s[0] += k * l.hours; s[1] += k * l.photo; s[2] += k * l.smooth; s[3] += k * failRate(e, m); s[4] += k * m.sat; s[5] += k * l.heat }
        return if (n > 0) DoubleArray(6) { s[it] / n } else DoubleArray(6)
    }
    /** Сбои на 1000 устройств в неделю. */
    fun failRate(e: Engine, m: Model): Double { val a = e.active(m.id); if (a <= 0) return 0.0; var s = 0.0; for (f in Catalog.faults) if (!f.hw) s += m.fRate[f.i]; return s * 7 / a * 1000 }

    fun span(mode: Int) = (Bal.d(if (mode == 0) "rolloutFast" else if (mode == 1) "rolloutNormal" else "rolloutSlow") * SEC).toLong()

    /** Какой доле предложено обновление. */
    fun offered(r: Rollout, t: Long): Double {
        if (r.state != RUN) return r.offered
        val x = (r.phase0 + (t - r.offeredT.let { if (it == 0L) r.start else it }).toDouble() / span(r.mode)).coerceIn(0.0, 1.0)
        return if (r.mode != 2) x else when { x < .15 -> .01 * x / .15; x < .4 -> .01 + .09 * (x - .15) / .25; x < .7 -> .1 + .4 * (x - .4) / .3; else -> .5 + .5 * (x - .7) / .3 }.coerceIn(0.0, 1.0)
    }
    private fun phase(r: Rollout, t: Long) = (r.phase0 + (t - r.offeredT.let { if (it == 0L) r.start else it }).toDouble() / span(r.mode)).coerceIn(0.0, 1.0)

    fun installed(r: Rollout, t: Long): Double {
        val o = offered(r, t)
        if (r.force) return o * Bal.d("forceInstall")
        val days = (t - r.start).toDouble() / DAY
        return o * (Bal.d("autoInstall") + Bal.d("delayInstall") * (1 - exp(-days / Bal.d("delayDays"))))
    }

    /** Живое число установивших для экрана: плавно между шагами. */
    fun doneNow(r: Rollout, t: Long): Long = if (r.state != RUN) r.done else max(r.done, min(r.total, (r.total * installed(r, t)).toLong()))

    fun step(e: Engine, id: Int) {
        val w = e.w
        val r = w.rollouts.firstOrNull { it.id == id } ?: return
        if (r.state != RUN) return
        apply(e, r)
        r.step++
        if (check(e, r)) return
        val sp = span(r.mode)
        val el = w.t - r.start
        val next = when {
            offered(r, w.t) < 1.0 || r.step < 60 && el < sp * 1.1 -> max(4000L, sp / 60)
            r.force -> -1L
            el < sp + 2 * DAY -> 3 * HOUR
            el < 24 * DAY -> DAY
            else -> -1L
        }
        if (next < 0) { finish(e, r) } else {
            if (offered(r, w.t) >= 1.0 && r.offered < 1.0) { r.offered = 1.0; r.phase0 = 1.0; r.offeredT = w.t
                if (r.brand == w.player && r.total > 1) e.notice(1, "«${r.title}»: раздача завершена", "Предложено всем. Уже установили ${Fmt.short(r.done)} из ${Fmt.short(r.total)}.", "rollout", r.id, "rollend") }
            e.schedule(w.t + next, "roll", id)
        }
    }

    private fun finish(e: Engine, r: Rollout) { r.state = DONE; r.offered = 1.0 }

    private fun apply(e: Engine, r: Rollout) {
        val w = e.w
        val frac = installed(r, w.t)
        r.offered = offered(r, w.t)
        for ((mid, tot) in r.tot) {
            val m = w.models[mid]
            val act = e.active(mid); if (act <= 0) continue
            val goal = min(act, (tot * frac).toLong())
            val had = r.per[mid] ?: 0
            val add = goal - had
            if (add <= 0) continue
            val real = if (r.toVer >= 0) moveVer(e, m, r, add) else { for (c in r.ctry.indices) Unit; add }
            r.per[mid] = had + add; r.done += add
            val ds = real.toDouble() / act
            val left = max(1e-6, 1 - had.toDouble() / max(tot, 1))
            val keep = (1 - add.toDouble() / max(tot, 1) / left).coerceIn(0.0, 1.0)
            val cover = tot.toDouble() / act
            for (k in r.modules) m.modQ[k] = min(16f, m.modQ[k] + (ds * r.gain * (if (r.kind == "major") 2.2 else 3.4) * exp(-m.modQ[k] / 9.0)).toFloat())
            for (x in m.bugs) if (x.bug in r.fixes) x.share = x.share * (1 - cover) .coerceAtLeast(0.0) + x.share * cover * keep
            m.bugs.removeAll { it.share < 0.0005 }
            for (n in r.newBugs) { val x = m.bugs.firstOrNull { it.bug == n } ?: BugOn(n, 0.0, r.target.country).also { m.bugs += it }; x.share = min(1.0, x.share + ds) }
            if (r.kind != "app" && r.kind != "fn") m.fresh = min(1.0, m.fresh + ds * (1 - m.fresh).coerceAtLeast(0.2))
            e.touch(m)
            Faults.refresh(e, m, w.t)
            e.mood(m, w.t, 0.02)
        }
        val wt = DoubleArray(Catalog.nC)
        for ((mid, n) in r.per) { val a = e.activeByCountry(mid); val s = a.sum().toDouble().coerceAtLeast(1.0); for (c in wt.indices) if (r.target.country < 0 || r.target.country == c) wt[c] += n * a[c] / s }
        r.ctry = spread(r.done, wt)
        r.failed = failedOf(e, r)
        r.curve.put(((w.t - r.start) / 1000).toInt(), r.done.toDouble())
    }

    fun failedOf(e: Engine, r: Rollout): Long {
        var s = 0.0
        for (n in r.newBugs) { val g = e.w.bugs[n]; s += r.done * (g.perYear / 1000 / 365.25 * 7).coerceAtMost(0.5) }
        return (s + r.done * 0.0004).toLong()
    }

    private fun moveVer(e: Engine, m: Model, r: Rollout, add: Long): Long {
        val w = e.w
        val v = w.vers[r.toVer]
        val l = w.installs.getOrPut(m.id) { mutableListOf() }
        val to = l.firstOrNull { it.ver == v.id } ?: Inst(v.id, LongArray(Catalog.nC)).also { l += it }
        val wt = DoubleArray(Catalog.nC)
        for (i in l) if (i !== to && older(w.vers[i.ver], v)) for (c in wt.indices) if (r.target.country < 0 || r.target.country == c) wt[c] += i.cnt[c].toDouble()
        val n = min(add, wt.sum().toLong())
        val per = spread(n, wt)
        for (c in per.indices) move(w, l, to, v, c, per[c])
        return n
    }
    private fun move(w: World, l: List<Inst>, to: Inst, v: OsVer, c: Int, n: Long) {
        var left = n
        for (i in l.filter { it !== to && older(w.vers[it.ver], v) }.sortedByDescending { w.vers[it.ver].let { x -> x.major * 100 + x.minor } }) {
            if (left <= 0) break
            val g = min(left, i.cnt[c]); i.cnt[c] -= g; to.cnt[c] += g; left -= g
        }
    }
    fun older(a: OsVer, b: OsVer) = a.major < b.major || a.major == b.major && a.minor < b.minor

    /** Правило автоматизации: плохая раздача останавливается сама. */
    private fun check(e: Engine, r: Rollout): Boolean {
        val w = e.w
        if (r.newBugs.isEmpty() || r.done < r.total * 0.02 || r.done < 200) return false
        val pct = r.failed * 100.0 / max(1L, r.done)
        val g = w.bugs[r.newBugs.first()]
        if (!g.known && pct > 0.8) {
            g.known = true
            if (r.brand == w.player) {
                val f = Catalog.faults[g.fault]
                e.notice(3, "🔴 ${f.name} после «${r.title}»", "Телефонов: ${Fmt.short(r.done)} · Жалоб: ${Fmt.short(r.failed)}", "stop", r.id, "badupdate")
            }
            News0.badUpdate(e, r, g)
        }
        if ((w.settings.autoStop || r.brand != w.player) && pct > w.settings.autoStopAt && offered(r, w.t) < 0.999) {
            pause(e, r, "Помощник остановил раздачу: сбоев ${Fmt.num(pct)}%")
            return true
        }
        return false
    }

    fun pause(e: Engine, r: Rollout, why: String) {
        if (r.state != RUN) return
        apply(e, r)
        r.phase0 = phase(r, e.w.t); r.offeredT = e.w.t; r.offered = offered(r, e.w.t); r.state = PAUSED; r.stopped = why
        e.rev++
    }
    fun resume(e: Engine, r: Rollout, mode: Int = r.mode) {
        if (r.state != PAUSED && r.state != RUN) return
        val o = r.offered
        if (r.state == RUN) { apply(e, r) }
        r.mode = mode
        // подобрать фазу так, чтобы охват не прыгнул
        r.phase0 = if (mode != 2) max(o, r.offered) else { var x = 0.0; val was = r.state; r.state = RUN; r.offeredT = e.w.t; while (x < 1) { r.phase0 = x; if (offered(r, e.w.t) >= o) break; x += 0.005 }; r.state = was; x }
        r.offeredT = e.w.t; r.state = RUN; r.stopped = ""
        e.schedule(e.w.t + 2000, "roll", r.id)
        e.rev++
    }
    fun rollback(e: Engine, r: Rollout) {
        if (r.state == ROLLED) return
        val w = e.w
        if (r.state == RUN) apply(e, r)
        for ((mid, n) in r.per) {
            val m = w.models[mid]
            val act = e.active(mid).coerceAtLeast(1)
            m.bugs.removeAll { it.bug in r.newBugs }
            for (k in r.modules) m.modQ[k] = (m.modQ[k] - (n.toDouble() / act * r.gain * 2.4).toFloat())
            if (r.toVer >= 0) {
                val l = w.installs[mid].orEmpty()
                val from = l.firstOrNull { it.ver == r.toVer }
                val back = l.filter { it.ver != r.toVer && older(w.vers[it.ver], w.vers[r.toVer]) }.maxByOrNull { w.vers[it.ver].let { x -> x.major * 100 + x.minor } }
                    ?: w.vers.filter { it.brand == m.brand && older(it, w.vers[r.toVer]) }.maxByOrNull { it.major * 100 + it.minor }?.let { v -> Inst(v.id, LongArray(Catalog.nC)).also { w.installs.getValue(mid) += it } }
                if (from != null && back != null) for (c in from.cnt.indices) { val x = min(from.cnt[c], (n * (from.cnt[c].toDouble() / max(1L, from.cnt.sum()))).toLong()); back.cnt[c] += x; from.cnt[c] -= x }
            }
            e.touch(m); Faults.refresh(e, m, w.t); m.sat -= 1.5
        }
        if (r.toVer >= 0) for (m in w.models) if (m.verAtSale == r.toVer) m.verAtSale = w.vers.filter { it.brand == m.brand && older(it, w.vers[r.toVer]) }.maxByOrNull { it.major * 100 + it.minor }!!.id
        r.state = ROLLED; r.stopped = "Выпуск отозван, телефоны вернулись на прежнюю версию"
        e.rev++
    }

    // ---------- сутки: обновления конкурентов и помощника ----------
    fun daily(e: Engine, day: Long) {
        val w = e.w
        val fam = HashMap<Int, OsVer>()
        for (b in w.brands) fam[b.id] = latest(w, b.id, day)
        for (m in w.models) {
            val b = w.brands[m.brand]
            val a = e.active(m.id); if (a <= 0) continue
            m.fresh = (m.fresh - (if (supported(m, day)) 0.004 else 0.02)).coerceIn(0.0, 1.0)
            val auto = b.id != w.player || b.helper(Help.SOFT)
            if (!auto) { for (i in m.modQ.indices) m.modQ[i] *= 0.9985f; continue }
            if (supported(m, day)) {
                m.fresh = min(1.0, m.fresh + (if (m.price0 > 500) 0.016 else 0.008) * (b.support / 5.0).coerceIn(0.4, 1.3))
                val v = fam.getValue(b.id)
                if (canGet(w, m, v)) {
                    val wave = v.t + (if (m.price0 > 900) 12 else if (m.price0 > 450) 45 else 95) * DAY / (if (b.family == "ios") 12 else 1)
                    if (day >= wave) {
                        val l = w.installs.getOrPut(m.id) { mutableListOf() }
                        val to = l.firstOrNull { it.ver == v.id } ?: Inst(v.id, LongArray(Catalog.nC)).also { l += it }
                        val rate = if (b.family == "ios") 0.017 else 0.021
                        for (i in l) if (i !== to && older(w.vers[i.ver], v)) for (c in i.cnt.indices) { val g = min(i.cnt[c], Rnd.round(i.cnt[c] * rate, w.seed, day / DAY, m.id * 100L + c, i.ver.toLong())); i.cnt[c] -= g; to.cnt[c] += g }
                        if (m.onSale) m.verAtSale = v.id
                    }
                }
            } else if (supported(m, day - DAY) && a > 400_000) News0.endOfSupport(e, m)
            for (x in m.bugs) { val g = w.bugs[x.bug]; val age = (day - g.t) / DAY; if (age > 6) g.known = true; if (age > Bal.d("aiPatchDays") * 0.4) x.share *= 0.90 }
            m.bugs.removeAll { it.share < 0.0005 }
            e.touch(m)
        }
        // Новая сырая прошивка у конкурентов
        for (b in w.brands) {
            if (b.exited || b.id == w.player && !b.helper(Help.SOFT)) continue
            val chance = Bal.d("aiBugChance") / 30 * (1.4 - b.rep / 100)
            if (Rnd.u(w.seed, 6000 + b.id.toLong(), day / DAY) < chance) aiBug(e, b, day / DAY)
        }
        for (b in w.brands) if (!b.exited && (b.id != w.player || b.helper(Help.SOFT))) {
            // мелкие обновления приложений: качество прошивки держится около нормы
            val k = Rnd.int(47, w.seed, 6100 + b.id.toLong(), day / DAY)
            if ((day / DAY + b.id) % 4 == 0L) { b.modVer[k]++; for (m in w.models) if (m.brand == b.id && supported(m, day) && m.modQ[k] < 2f) m.modQ[k] += 0.25f }
        }
    }

    fun aiBug(e: Engine, b: Brand, key: Long) {
        val w = e.w
        val ms = w.models.filter { it.brand == b.id && !it.old && supported(it, w.t) && e.active(it.id) > 1000 }.ifEmpty { return }
        val m = ms[Rnd.int(ms.size, w.seed, 6200 + b.id.toLong(), key)]
        val f = badFaults[Rnd.int(badFaults.size, w.seed, 6300 + b.id.toLong(), key)]
        val mod = M.firstOrNull { f in it.heals }?.i ?: 0
        val v = latest(w, b.id)
        val per = when (f) { "bootloop" -> 60.0; "greenline" -> 25.0; else -> 900 + 3200 * Rnd.u(w.seed, 6400 + b.id.toLong(), key) }
        val g = Bug(w.bugs.size, b.id, Catalog.faultIdx.getValue(f), mod, per, bugCause(f, M[mod].name, "${v.shell} (июльский патч)".replace("июльский", MONTH_ADJ[Season.date(w.t).monthValue - 1])), w.t, v.shell)
        w.bugs += g
        for (x in ms) if (x.line == m.line) { x.bugs += BugOn(g.id, 0.25 + 0.5 * Rnd.u(w.seed, 6500 + x.id.toLong(), key)); e.touch(x); Faults.refresh(e, x, w.t) }
        if (per > 2200) News0.rivalBug(e, b, m, g)
        if (b.id == w.player) e.notice(2, "${Catalog.faults[g.fault].name}: ${m.line}", "Жалоб становится больше. Причина уже видна в разделе надёжности.", "model", m.id, "bug")
    }
    private val MONTH_ADJ = listOf("январский", "февральский", "мартовский", "апрельский", "майский", "июньский", "июльский", "августовский", "сентябрьский", "октябрьский", "ноябрьский", "декабрьский").map { it }

    fun seedBugs(e: Engine) {
        for (b in e.w.brands) if (!b.exited && Rnd.u(e.w.seed, 6600 + b.id.toLong()) < 0.55) aiBug(e, b, -1)
        for (m in e.w.models) e.mood(m, e.w.t, 1.0)
    }
}
