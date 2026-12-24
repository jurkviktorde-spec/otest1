package ru.smartsim.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction

/** Кусок сохранения. Одна строка SQLite в Android читается не больше чем по 2 МБ, поэтому файл режется. */
@Entity(tableName = "chunk", primaryKeys = ["slot", "idx"])
class Chunk(val slot: Int, val idx: Int, val data: ByteArray)

@Entity(tableName = "head", primaryKeys = ["slot"])
class Head(val slot: Int, val savedAt: Long, val worldTime: Long, val chunks: Int, val bytes: Int)

@Dao
abstract class SaveDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) protected abstract fun put(c: Chunk)
    @Insert(onConflict = OnConflictStrategy.REPLACE) protected abstract fun put(h: Head)
    @Query("DELETE FROM chunk WHERE slot = :slot") protected abstract fun dropChunks(slot: Int)
    @Query("DELETE FROM head WHERE slot = :slot") protected abstract fun dropHead(slot: Int)
    @Query("SELECT * FROM head WHERE slot = :slot") abstract fun head(slot: Int): Head?
    @Query("SELECT data FROM chunk WHERE slot = :slot AND idx = :idx") protected abstract fun chunk(slot: Int, idx: Int): ByteArray?
    @Query("DELETE FROM chunk") protected abstract fun clearChunks()
    @Query("DELETE FROM head") protected abstract fun clearHeads()

    /** Записать целиком или не записать ничего. */
    @Transaction
    open fun write(slot: Int, bytes: ByteArray, now: Long, worldTime: Long) {
        dropChunks(slot)
        var i = 0; var at = 0
        while (at < bytes.size) { val end = minOf(at + CHUNK, bytes.size); put(Chunk(slot, i++, bytes.copyOfRange(at, end))); at = end }
        put(Head(slot, now, worldTime, i, bytes.size))
    }

    @Transaction
    open fun read(slot: Int): ByteArray? {
        val h = head(slot) ?: return null
        val out = ByteArray(h.bytes); var at = 0
        for (i in 0 until h.chunks) { val c = chunk(slot, i) ?: return null; if (at + c.size > out.size) return null; c.copyInto(out, at); at += c.size }
        return if (at == out.size) out else null
    }

    @Transaction
    open fun clear() { clearChunks(); clearHeads() }

    companion object { const val CHUNK = 512 * 1024 }
}

@Database(entities = [Chunk::class, Head::class], version = 1, exportSchema = true)
abstract class SaveDb : RoomDatabase() {
    abstract fun dao(): SaveDao
    companion object { fun open(c: Context): SaveDb = Room.databaseBuilder(c.applicationContext, SaveDb::class.java, "world.db").build() }
}
