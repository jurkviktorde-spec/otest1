package ru.smartsim.data

import android.content.Context
import ru.smartsim.sim.SaveCodec
import ru.smartsim.sim.World

/**
 * Хранилище мира. Основная запись обновляется после каждого действия, запасная раз в несколько часов:
 * если основная не читается, игра продолжится с запасной. Вызывать только из фонового потока.
 */
class SaveStore(context: Context) {
    private val db = SaveDb.open(context)
    private val dao = db.dao()

    class Loaded(val world: World, val fromBackup: Boolean)

    fun load(): Loaded? {
        for (slot in intArrayOf(MAIN, BACKUP)) {
            val b = runCatching { dao.read(slot) }.getOrNull() ?: continue
            val w = try { SaveCodec.decode(b) } catch (_: SaveCodec.BadSave) { continue }
            return Loaded(w, slot == BACKUP)
        }
        return null
    }

    fun save(bytes: ByteArray, now: Long, worldTime: Long) {
        dao.write(MAIN, bytes, now, worldTime)
        val h = dao.head(BACKUP)
        if (h == null || now - h.savedAt > BACKUP_EVERY || now < h.savedAt) dao.write(BACKUP, bytes, now, worldTime)
    }

    fun has(): Boolean = dao.head(MAIN) != null || dao.head(BACKUP) != null

    /** «Начать с нуля»: стереть обе записи и сжать файл базы, чтобы от старого мира ничего не осталось. */
    fun wipe() {
        dao.clear()
        val d = db.openHelper.writableDatabase
        d.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        d.execSQL("VACUUM")
        d.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
    }

    fun close() = db.close()

    companion object { const val MAIN = 0; const val BACKUP = 1; const val BACKUP_EVERY = 3 * 3_600_000L }
}
