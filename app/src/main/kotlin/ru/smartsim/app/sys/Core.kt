package ru.smartsim.app.sys

import android.content.Context
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import ru.smartsim.data.SaveStore
import ru.smartsim.sim.DAY
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Game
import ru.smartsim.sim.Notice
import ru.smartsim.sim.SaveCodec
import java.util.concurrent.Executors
import kotlin.math.ln
import kotlin.random.Random

enum class Phase { LOADING, START, PLAY }

/** Сердце приложения: один фоновый поток владеет миром, экраны только читают снимки и отправляют действия. */
class Core(val app: Context, private val clock: () -> Long = System::currentTimeMillis) {
    val sim: CoroutineDispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "sim").apply { priority = Thread.NORM_PRIORITY - 1 } }.asCoroutineDispatcher()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = Prefs(app)
    val sound = Sound(app, prefs, scope)
    private val store = SaveStore(app)
    private val disk = Mutex()

    /** Доступен только из потока симуляции. */
    private lateinit var engine: Engine
    val phase = MutableStateFlow(Phase.LOADING)
    /** Растёт раз в секунду, пока игра открыта. */
    val pulse = MutableStateFlow(0L)
    /** Растёт сразу после действия игрока. */
    val changes = MutableStateFlow(0L)
    /** Доля прожитых дней, пока мир догоняет настоящее время. */
    val waking = MutableStateFlow<Float?>(null)
    val away = MutableStateFlow<Game.Away?>(null)
    /** Важные вести, пока игра открыта: показываются полоской сверху. */
    val banner = MutableStateFlow<Notice?>(null)
    val message = MutableStateFlow<String?>(null)
    val cache = LruCache<Any, Any>(160)
    /** Снимки, сделанные на живых телефонах, пока игра открыта. */
    val shots = HashMap<String, List<Int>>()

    @Volatile var visible = false; private set
    @Volatile private var shift = 0L
    private var savedRev = -1L
    private var lastNotice = 0
    private var ticker: Job? = null
    private var saver: Job? = null

    init { scope.launch(sim) { boot() } }

    private suspend fun boot() {
        val l = runCatching { store.load() }.getOrNull()
        if (l == null) { birth(); return }
        own(Engine(l.world))
        if (l?.fromBackup == true) message.value = "Последняя запись не прочиталась. Открыта копия, сделанная чуть раньше."
        savedRev = engine.rev
        if (engine.w.player < 0) { waking.value = 0f; phase.value = Phase.START; wake(); return }
        val from = engine.w.t; val gap = now() - from
        if (gap > 5 * DAY) while (engine.w.t + DAY < now()) { engine.advance(engine.w.t + DAY); waking.value = (engine.w.t - from).toFloat() / gap }
        engine.advance(now()); waking.value = null
        lastNotice = engine.w.notices.lastOrNull()?.id ?: 0
        away.value = Game.away(engine)
        phase.value = Phase.PLAY
    }

    /** Новый мир появляется сразу, а прожитые им дни досчитываются, пока игрок выбирает марку. */
    private suspend fun birth() {
        own(Engine.create(Random.nextLong())); engine.w.created = maxOf(now(), engine.w.t); engine.rev++; savedRev = -1; lastNotice = 0
        waking.value = 0f; phase.value = Phase.START
        scope.launch(sim) { wake() }
    }

    private suspend fun wake() {
        val from = engine.w.t; val mine = engine; waking.value = 0f
        while (mine === engine && mine.w.t + DAY < now()) { mine.advance(mine.w.t + DAY); waking.value = (mine.w.t - from).toFloat() / (now() - from); yield() }
        if (mine !== engine) return
        mine.advance(now()); lastNotice = mine.w.notices.lastOrNull()?.id ?: 0; mine.w.notices.clear()
        waking.value = null; changes.value++
    }

    /** Игрок выбрал марку. Если мир ещё догоняет сегодняшний день, показывается, сколько осталось. */
    fun begin(f: (Engine) -> Unit) { scope.launch { if (waking.value != null) phase.value = Phase.LOADING; act(f); sound.play(Sfx.WIN); play() } }

    private suspend fun ready() { if (phase.value == Phase.LOADING && waking.value == null) phase.first { it != Phase.LOADING } }

    suspend fun <R> read(f: (Engine) -> R): R { ready(); return withContext(sim) { f(engine) } }

    /** Действие игрока: мир доводится до этой секунды, меняется и сохраняется. */
    suspend fun <R> act(f: (Engine) -> R): R {
        ready(); waking.first { it == null }
        val r = withContext(sim) { engine.advance(now()); val x = f(engine); engine.rev++; x }
        changes.value++
        save(700)
        return r
    }
    fun go(f: (Engine) -> Unit) { scope.launch { act(f) } }

    // ---------- ход времени ----------
    fun resume() {
        visible = true
        Alarms.clear(this)
        ticker?.cancel()
        ticker = scope.launch {
            ready()
            var n = 0
            while (isActive) {
                val fresh = if (waking.value != null) null else withContext(sim) {
                    engine.advance(now())
                    val l = engine.w.notices.filter { it.id > lastNotice }
                    if (l.isNotEmpty()) lastNotice = l.last().id
                    l.maxByOrNull { it.level }
                }
                if (fresh != null && phase.value == Phase.PLAY && skip.value == null) banner.value = fresh
                pulse.value++
                if (++n % 60 == 0) save(0)
                delay(1000 - clock() % 1000)
            }
        }
    }

    fun pause() {
        visible = false
        ticker?.cancel(); ticker = null
        scope.launch {
            if (phase.value == Phase.LOADING) return@launch
            halt()
            if (waking.value == null) withContext(sim) { engine.advance(now()); Game.seen(engine); engine.rev++ }
            write()
            PlanJob.ask(app)
        }
    }

    // ---------- сохранение ----------
    private fun save(wait: Long) { saver?.cancel(); saver = scope.launch { delay(wait); write() } }

    private suspend fun write() = disk.withLock {
        var t = 0L
        val raw = withContext(sim) { if (engine.rev == savedRev) null else { savedRev = engine.rev; t = engine.w.t; SaveCodec.raw(engine.w) } } ?: return@withLock
        withContext(Dispatchers.IO) { store.save(SaveCodec.pack(raw), clock(), t) }
    }
    suspend fun flush() { saver?.cancel(); write() }

    suspend fun export(): ByteArray { val raw = act { SaveCodec.raw(it.w) }; return SaveCodec.pack(raw) }

    /** Заменить мир сохранением из файла. Возвращает текст ошибки или null. */
    suspend fun import(b: ByteArray): String? {
        val w = try { withContext(Dispatchers.Default) { SaveCodec.decode(b) } } catch (x: SaveCodec.BadSave) { return x.message }
        swap(Engine(w))
        return null
    }

    /** «Начать с нуля»: ничего от старого мира не остаётся, настройки звука, темы и уведомлений сохраняются. */
    suspend fun restart() {
        halt(); skipped.value = null
        phase.value = Phase.LOADING
        saver?.cancel()
        Alarms.wipe(this)
        disk.withLock { withContext(Dispatchers.IO) { store.wipe(); app.filesDir.listFiles()?.filter { it.name.startsWith("logo") }?.forEach { it.delete() }; app.cacheDir.listFiles()?.forEach { it.deleteRecursively() } } }
        withContext(sim) { birth() }
        cache.evictAll(); shots.clear(); away.value = null; banner.value = null; changes.value++
        flush()
    }

    private suspend fun swap(e: Engine) {
        halt(); skipped.value = null
        withContext(sim) { own(e); waking.value = null; engine.advance(now()); lastNotice = engine.w.notices.lastOrNull()?.id ?: 0; engine.rev++; savedRev = -1 }
        cache.evictAll(); shots.clear(); away.value = null; banner.value = null
        phase.value = if (e.w.player < 0) Phase.START else Phase.PLAY
        changes.value++
        save(0)
    }

    suspend fun play() { phase.value = Phase.PLAY; changes.value++ }

    /** Будущее на [hours] часов вперёд: копия мира проживает его заранее, поэтому уведомления совпадут с миром. */
    suspend fun future(hours: Int): List<Notice> {
        ready()
        val (raw, last) = withContext(sim) { SaveCodec.raw(engine.w) to (engine.w.notices.lastOrNull()?.id ?: 0) }
        return withContext(Dispatchers.Default) {
            val c = Engine(SaveCodec.unraw(raw)); if (c.w.player < 0) return@withContext emptyList()
            c.advance(c.w.t + hours * 3_600_000L)
            c.w.notices.filter { it.id > last }
        }
    }

    /** Время мира. Без перемотки совпадает с часами телефона, после неё идёт с той же скоростью, но впереди. */
    fun now() = clock() + shift
    /** Часы телефона: для уведомлений и дат сохранений. */
    fun real() = clock()
    /** На сколько мир впереди часов телефона. */
    val ahead get() = shift

    private fun own(e: Engine) { engine = e; shift = e.w.shift }

    // ---------- перемотка вперёд ----------
    /** Ход перемотки: откуда, куда, где сейчас, сколько продано и из-за чего остановилась. */
    class Skip(val from: Long, val to: Long, val t: Long, val sold: Long)
    /** Чем закончилась перемотка: сводка, причина остановки и сколько осталось до выбранной даты. */
    class Skipped(val from: Long, val t: Long, val away: Game.Away?, val stop: Notice?, val rest: Long)
    val skip = MutableStateFlow<Skip?>(null)
    val skipped = MutableStateFlow<Skipped?>(null)
    private var skipJob: Job? = null

    /** Прожить [ms] вперёд. Мир считается честно, каждый день; после каждого шага он готов к сохранению. */
    fun forward(ms: Long) {
        if (skipJob?.isActive == true || ms <= 0) return
        skipJob = scope.launch {
            ready(); waking.first { it == null }
            val from = withContext(sim) { engine.advance(now()); Game.seen(engine); engine.rev++; engine.w.t }
            val to = from + ms; var at = from; var stop: Notice? = null
            // Короткая перемотка длится пару секунд, месяц около шести: успеваешь увидеть, как бежит время
            val steps = (24 * ln(1.0 + ms / 3_600_000.0)).toInt().coerceIn(24, 130)
            skip.value = Skip(from, to, from, 0)
            try {
                while (isActive && at < to && stop == null) {
                    val t0 = System.nanoTime()
                    val sold = withContext(sim) {
                        stop = Game.forward(engine, minOf(to, at + ms / steps + 1), to)
                        at = engine.w.t; engine.w.shift = at - clock(); shift = engine.w.shift; engine.rev++
                        Game.soldSince(engine)
                    }
                    skip.value = Skip(from, to, at, sold)
                    delay((45 - (System.nanoTime() - t0) / 1_000_000).coerceAtLeast(1))
                }
            } finally {
                withContext(NonCancellable) {
                    val a = withContext(sim) { if (at < to) engine.fillReviews(from, to); lastNotice = engine.w.notices.lastOrNull()?.id ?: lastNotice; Game.away(engine) }
                    if (at > from) skipped.value = Skipped(from, at, a, stop, to - at)
                    skip.value = null; changes.value++
                    write()
                }
            }
        }
    }
    /** Остановить перемотку там, где она сейчас. */
    suspend fun halt() { skipJob?.cancelAndJoin() }
}
