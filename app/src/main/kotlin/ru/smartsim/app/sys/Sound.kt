package ru.smartsim.app.sys

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.Vibrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class Sfx { TAP, TICK, OPEN, POP, SCORE, GOOD, WIN, BAD, OFF, BOOT, WHOOSH, CRACK, CLAP }

/** Все звуки и музыка считаются в коде: ни одного звукового файла в игре нет. */
class Sound(private val x: Context, private val p: Prefs, private val scope: CoroutineScope) {
    companion object {
        const val RATE = 24_000
        private fun note(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)

        /** Один звук: сумма затухающих тонов. n нота MIDI, at начало в секундах. */
        class Tone(val n: Int, val at: Double, val len: Double, val amp: Double, val bright: Double = 0.25, val attack: Double = 0.004)

        fun render(l: List<Tone>, noise: List<Triple<Double, Double, Double>> = emptyList(), tail: Double = 0.05): ShortArray {
            val sec = maxOf(l.maxOfOrNull { it.at + it.len } ?: 0.0, noise.maxOfOrNull { it.first + it.second } ?: 0.0) + tail
            val out = DoubleArray((sec * RATE).toInt())
            for (t in l) {
                val f = note(t.n) * 2 * PI / RATE; val s = (t.at * RATE).toInt(); val n = (t.len * RATE).toInt()
                for (i in 0 until n) { if (s + i >= out.size) break; val u = i.toDouble() / RATE; val e = min(1.0, u / t.attack) * exp(-4.2 * i / n); val a = i * f; out[s + i] += t.amp * e * (sin(a) + t.bright * sin(2 * a) * exp(-3.0 * i / n) + t.bright * 0.4 * sin(3.01 * a) * exp(-7.0 * i / n)) }
            }
            val r = Random(7)
            for ((at, len, amp) in noise) { val s = (at * RATE).toInt(); val n = (len * RATE).toInt(); var y = 0.0; for (i in 0 until n) { if (s + i >= out.size) break; y += (r.nextDouble() * 2 - 1 - y) * 0.35; out[s + i] += y * amp * sin(PI * min(1.0, i.toDouble() / n)).pow(0.6) * exp(-2.0 * i / n) } }
            return ShortArray(out.size) { (out[it].coerceIn(-1.0, 1.0) * 32000).toInt().toShort() }
        }

        fun sfx(s: Sfx): ShortArray = when (s) {
            Sfx.TAP -> render(listOf(Tone(81, 0.0, 0.05, 0.16, 0.1, 0.001)))
            Sfx.TICK -> render(listOf(Tone(93, 0.0, 0.022, 0.10, 0.0, 0.001)))
            Sfx.OPEN -> render(listOf(Tone(74, 0.0, 0.14, 0.14), Tone(81, 0.05, 0.18, 0.12)))
            Sfx.POP -> render(listOf(Tone(67, 0.0, 0.09, 0.22, 0.1), Tone(79, 0.03, 0.10, 0.14, 0.1)))
            Sfx.SCORE -> render(listOf(Tone(62, 0.0, 0.32, 0.26, 0.5), Tone(74, 0.01, 0.42, 0.18)))
            Sfx.GOOD -> render(listOf(Tone(72, 0.0, 0.3, 0.2), Tone(76, 0.07, 0.3, 0.2), Tone(79, 0.14, 0.5, 0.22)))
            Sfx.WIN -> render(listOf(Tone(60, 0.0, 0.7, 0.2), Tone(67, 0.0, 0.7, 0.16), Tone(72, 0.12, 0.6, 0.2), Tone(76, 0.24, 0.6, 0.2), Tone(79, 0.36, 0.7, 0.2), Tone(84, 0.50, 1.1, 0.24)))
            Sfx.BAD -> render(listOf(Tone(57, 0.0, 0.35, 0.26, 0.5), Tone(52, 0.13, 0.55, 0.26, 0.5)))
            Sfx.OFF -> render(listOf(Tone(64, 0.0, 0.22, 0.22), Tone(57, 0.10, 0.3, 0.2), Tone(45, 0.22, 0.6, 0.24)))
            Sfx.BOOT -> render(listOf(Tone(60, 0.0, 0.8, 0.14, 0.2, 0.08), Tone(67, 0.2, 0.8, 0.14, 0.2, 0.08), Tone(76, 0.4, 1.2, 0.16, 0.2, 0.08)))
            Sfx.WHOOSH -> render(emptyList(), listOf(Triple(0.0, 0.42, 0.55)))
            Sfx.CRACK -> render(listOf(Tone(98, 0.0, 0.05, 0.2, 0.9, 0.001), Tone(103, 0.03, 0.08, 0.16, 0.9, 0.001)), listOf(Triple(0.0, 0.10, 0.9), Triple(0.09, 0.16, 0.5)))
            Sfx.CLAP -> render(emptyList(), (0 until 46).map { Triple(0.04 * it + 0.013 * (it * 7 % 5), 0.035, 0.30 + 0.25 * sin(PI * it / 46)) })
        }

        /** Спокойная петля на 48 секунд: четыре мягких аккорда и редкие капли мелодии. */
        fun music(): ShortArray {
            val chords = listOf(listOf(48, 55, 64, 71), listOf(45, 52, 60, 67), listOf(41, 53, 60, 69), listOf(43, 55, 62, 69), listOf(48, 55, 62, 67), listOf(40, 55, 59, 67), listOf(41, 53, 57, 64), listOf(43, 50, 59, 65))
            val step = 6.0; val total = chords.size * step; val out = DoubleArray((total * RATE).toInt()); val r = Random(12)
            fun add(n: Int, at: Double, len: Double, amp: Double, soft: Boolean) {
                val f = note(n) * 2 * PI / RATE; val s = (at * RATE).toInt(); val c = (len * RATE).toInt()
                for (i in 0 until c) { val k = i.toDouble() / c; val e = if (soft) sin(PI * k).pow(1.3) else min(1.0, i / 200.0) * exp(-5 * k); val a = i * f; val v = sin(a) + 0.18 * sin(2 * a + 0.4 * sin(i * 0.0004)) + (if (soft) 0.35 * sin(a * 1.003) else 0.0); out[(s + i) % out.size] += v * e * amp }
            }
            for ((i, ch) in chords.withIndex()) { for (n in ch) add(n, i * step, step * 1.6, 0.05, true); for (k in 0 until 4) if (r.nextDouble() < 0.62) add(ch[r.nextInt(1, 4)] + 12 + (if (r.nextDouble() < 0.3) 12 else 0), i * step + k * 1.5 + 0.75 * r.nextInt(2), 2.6, 0.055, false) }
            return ShortArray(out.size) { (out[it].coerceIn(-1.0, 1.0) * 30000).toInt().toShort() }
        }
    }

    private val tracks = HashMap<Sfx, AudioTrack>()
    private var loop: AudioTrack? = null
    private var fade: Job? = null
    @Volatile private var ready = false

    init { scope.launch { runCatching { for (s in Sfx.entries) tracks[s] = track(sfx(s), false); ready = true } } }

    private fun track(d: ShortArray, music: Boolean): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(if (music) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(d.size * 2).build()
        t.write(d, 0, d.size)
        if (music) t.setLoopPoints(0, d.size, -1)
        return t
    }

    fun play(s: Sfx) {
        buzz(s)
        if (!ready || p.sfx == 0) return
        val t = tracks[s] ?: return
        runCatching { if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop(); t.reloadStaticData(); t.setVolume((p.sfx / 100f).pow(1.4f)); t.play() }
    }

    private val vib by lazy { x.getSystemService(Vibrator::class.java) }
    private fun buzz(s: Sfx) {
        if (!p.haptic) return
        val e = when (s) { Sfx.TICK, Sfx.TAP -> VibrationEffect.EFFECT_TICK; Sfx.SCORE, Sfx.POP, Sfx.OPEN, Sfx.CRACK -> VibrationEffect.EFFECT_CLICK; Sfx.GOOD, Sfx.WIN -> VibrationEffect.EFFECT_DOUBLE_CLICK; Sfx.BAD, Sfx.OFF -> VibrationEffect.EFFECT_HEAVY_CLICK; else -> return }
        runCatching { vib?.vibrate(VibrationEffect.createPredefined(e)) }
    }

    /** Музыка плавно появляется и уходит. */
    fun musicOn(on: Boolean) {
        fade?.cancel()
        fade = scope.launch {
            runCatching {
                if (on && p.music > 0 && loop == null) loop = track(music(), true)
                val t = loop ?: return@launch
                val v = (p.music / 100f).pow(1.4f)
                if (on && p.music > 0) { if (t.playState != AudioTrack.PLAYSTATE_PLAYING) { t.setVolume(0f); t.play(); for (k in 1..20) { if (!isActive) return@launch; t.setVolume(v * k / 20); delay(90) } } else t.setVolume(v) }
                else { for (k in 10 downTo 0) { t.setVolume(v * k / 10); delay(30) }; t.pause() }
            }
        }
    }
}
