package ru.smartsim.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Сохранение версии 1.0 лежит рядом с тестами. Каждая следующая версия игры обязана его открыть. */
class SaveV1Test {
    @Test fun `сохранение версии 1 открывается и мир живёт дальше`() {
        val b = javaClass.getResourceAsStream("/save-v1.bin")!!.readBytes(); val w = SaveCodec.decode(b); val e = Engine(w)
        assertTrue(w.player >= 0); assertEquals("Galaxy Первый", w.models.last { it.byPlayer }.name)
        assertTrue(w.rollouts.isNotEmpty()); assertEquals("до 1.1 перемотки не было", 0L, w.shift)
        e.advance(w.t + 10 * DAY); T.check(e)
        assertTrue(e.active(w.models.last { it.byPlayer }.id) > 0)
    }
}

/** Делает образец сохранения. Запускать только при выпуске нового формата. */
object MakeSave {
    @JvmStatic fun main(a: Array<String>) {
        val e = T.samsung(5, 2); T.launch(e, T.draft(e, "Galaxy Первый", 0, 399.0)); T.update(e, UpdateDraft("app", modules = listOf(0), target = Target(brand = 0), mode = 1, tested = true))
        e.advance(e.w.t + 2 * DAY); File(a[0]).writeBytes(SaveCodec.encode(e.w))
    }
}
