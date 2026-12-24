package ru.smartsim.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.smartsim.sim.Engine
import ru.smartsim.sim.Game
import ru.smartsim.sim.SaveCodec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveStoreTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun roundTripBackupAndWipe() {
        // Как в игре: с базой работает только фоновый поток
        var bad: Throwable? = null
        Thread { try { body() } catch (t: Throwable) { bad = t } }.apply { start(); join() }
        bad?.let { throw it }
    }

    private fun body() {
        val e = Engine.create(3); Game.takeBrand(e, 0)
        val bytes = SaveCodec.encode(e.w)
        assertTrue("сохранение режется на куски", bytes.size > SaveDao.CHUNK)
        val s = SaveStore(ctx)
        assertNull(s.load())
        s.save(bytes, 1000, e.w.t)
        assertArrayEquals(bytes, SaveCodec.encode(s.load()!!.world))
        // Основная запись испорчена: берём запасную
        val dao = SaveDb.open(ctx).dao()
        dao.write(SaveStore.MAIN, ByteArray(700_000) { it.toByte() }, 2000, 0)
        val l = s.load()!!
        assertTrue(l.fromBackup); assertEquals(e.w.seed, l.world.seed)
        s.wipe()
        assertNull(s.load()); assertFalse(s.has())
        assertFalse("после сброса файл пустой", ctx.getDatabasePath("world.db").length() > 100_000)
        s.close()
    }
}
