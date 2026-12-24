package ru.smartsim.app.sys

import android.content.Context
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.smartsim.data.SaveStore
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Game
import ru.smartsim.sim.Notice
import ru.smartsim.sim.SaveCodec
import java.util.concurrent.Executors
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
    val away = MutableStateFlow<Game.Away?>(null)
    /** Важные вести, пока игра открыта: показываются полоской сверху. */
    val banner = MutableStateFlow<Notice?>(null)
    val message = MutableStateFlow<String?>(null)
    val cache = LruCache<Any, Any>(160)
    /** Снимки, сделанные на живых телефонах, пока игра открыта. */
    val shots = HashMap<String, List<Int>>()

    @Volatile var visible = false; private set
    private var savedRev = -1L
    private var lastNotice = 0
    private var ticker: Job? = null
    private var saver: Job? = null

    init { scope.launch(sim) { boot() } }

    private fun boot() {
        val l = runCatching { store.load() }.getOrNull()
        engine = if (l != null) Engine(l.world) else Game.newWorld(Random.nextLong(), clock())
        if (l?.fromBackup == true) message.value = "Последняя запись не прочиталась. Открыта копия, сделанная чуть раньше."
        engine.advance(clock())
        lastNotice = engine.w.notices.lastOrNull()?.id ?: 0
        savedRev = if (l == null) -1 else engine.rev
        away.value = Game.away(engine)
        phase.value = if (engine.w.player < 0) Phase.START else Phase.PLAY
    }

    private suspend fun ready() { if (phase.value == Phase.LOADING) phase.first { it != Phase.LOADING } }

    suspend fun <R> read(f: (Engine) -> R): R { ready(); return withContext(sim) { f(engine) } }

    /** Действие игрока: мир доводится до этой секунды, меняется и сохраняется. */
    suspend fun <R> act(f: (Engine) -> R): R {
        ready()
        val r = withContext(sim) { engine.advance(clock()); val x = f(engine); engine.rev++; x }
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
                val fresh = withContext(sim) {
                    engine.advance(clock())
                    val l = engine.w.notices.filter { it.id > lastNotice }
                    if (l.isNotEmpty()) lastNotice = l.last().id
                    l.maxByOrNull { it.level }
                }
                if (fresh != null && phase.value == Phase.PLAY) banner.value = fresh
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
            withContext(sim) { engine.advance(clock()); Game.seen(engine); engine.rev++ }
            write()
            Alarms.plan(this@Core)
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
        phase.value = Phase.LOADING
        saver?.cancel()
        Alarms.wipe(this)
        disk.withLock { withContext(Dispatchers.IO) { store.wipe(); app.filesDir.listFiles()?.filter { it.name.startsWith("logo") }?.forEach { it.delete() }; app.cacheDir.listFiles()?.forEach { it.deleteRecursively() } } }
        swap(withContext(sim) { Game.newWorld(Random.nextLong(), clock()) })
        flush()
    }

    private suspend fun swap(e: Engine) {
        withContext(sim) { engine = e; engine.advance(clock()); lastNotice = engine.w.notices.lastOrNull()?.id ?: 0; engine.rev++; savedRev = -1 }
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
    fun now() = clock()
}
