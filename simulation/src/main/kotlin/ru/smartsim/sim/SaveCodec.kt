package ru.smartsim.sim

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Сохранение мира в байты. Впереди метка и номер формата, поэтому старые файлы можно перенести. */
@OptIn(ExperimentalSerializationApi::class)
object SaveCodec {
    const val VERSION = 2
    private const val MAGIC = 0x5353494D // «SSIM»
    class BadSave(text: String) : Exception(text)
    private val proto = ProtoBuf { encodeDefaults = false }

    /** Шаги переноса: ключ = старый номер формата. Поля с новыми значениями по умолчанию ProtoBuf дополняет сам. */
    private val steps: Map<Int, (World) -> Unit> = mapOf(
        1 to { w -> w.shift = 0 }, // до 1.1 перемотки не было: часы мира равны часам телефона
    )

    /** Снимок мира в байты. Делается в потоке симуляции, а сжимать и писать на диск можно уже в другом. */
    fun raw(w: World): ByteArray = proto.encodeToByteArray(World.serializer(), w)

    fun unraw(b: ByteArray): World = proto.decodeFromByteArray(World.serializer(), b)

    fun encode(w: World, version: Int = VERSION): ByteArray = pack(raw(w), version)

    fun pack(raw: ByteArray, version: Int = VERSION): ByteArray {
        val out = ByteArrayOutputStream(1 shl 20)
        DataOutputStream(out).apply { writeInt(MAGIC); writeInt(version); flush() }
        object : GZIPOutputStream(out, 1 shl 16) { init { def.setLevel(Deflater.BEST_SPEED) } }.use { it.write(raw) }
        return out.toByteArray()
    }

    fun decode(b: ByteArray): World {
        if (b.size < 16) throw BadSave("Файл пустой или повреждён")
        val d = DataInputStream(ByteArrayInputStream(b))
        if (d.readInt() != MAGIC) throw BadSave("Это не сохранение игры")
        val v = d.readInt()
        if (v > VERSION) throw BadSave("Сохранение сделано более новой версией игры")
        val w = try { proto.decodeFromByteArray(World.serializer(), GZIPInputStream(d).readBytes()) } catch (x: Exception) { throw BadSave("Файл повреждён") }
        for (k in v until VERSION) steps[k]?.invoke(w)
        for (m in w.models) {
            // Модулей или поломок стало больше: старые массивы дополняются
            if (m.modQ.size < Catalog.modules.size) m.modQ = m.modQ.copyOf(Catalog.modules.size)
            if (m.fStock.size < NF) { m.fStock = m.fStock.copyOf(NF); m.fRate = m.fRate.copyOf(NF); m.fCum = m.fCum.copyOf(NF) }
            if (m.limits.size < LIMITS) m.limits = m.limits.copyOf(LIMITS)
        }
        return w
    }
}
