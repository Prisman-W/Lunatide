package com.lunatide.app.audio

import com.lunatide.app.data.Style
import com.lunatide.app.data.Track
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Synthesizer kecil: semua lagu dibuat di perangkat, tanpa file audio bawaan. */
object Synth {
    const val RATE = 22_050
    private val scale = intArrayOf(0, 2, 3, 5, 7, 8, 10)
    private val progressions = listOf(
        intArrayOf(0, 5, 3, 4), intArrayOf(0, 3, 4, 3), intArrayOf(0, 4, 5, 3),
        intArrayOf(5, 3, 0, 4), intArrayOf(3, 4, 2, 5), intArrayOf(0, 2, 3, 1),
    )

    private enum class Wave { SINE, TRIANGLE, SQUARE }

    private fun note(root: Int, degree: Int) = root + scale[Math.floorMod(degree, 7)] + 12 * Math.floorDiv(degree, 7)

    private fun tone(out: FloatArray, midi: Int, start: Int, seconds: Double, wave: Wave, volume: Float) {
        val freq = 440.0 * 2.0.pow((midi - 69) / 12.0)
        val length = min((seconds * RATE).toInt(), out.size - start)
        for (i in 0 until length) {
            val phase = (i * freq / RATE) % 1.0
            val raw = when (wave) {
                Wave.SINE -> sin(2 * PI * phase)
                Wave.TRIANGLE -> 4 * abs(phase - 0.5) - 1
                Wave.SQUARE -> if (phase < 0.5) 0.6 else -0.6
            }
            val attack = min(1.0, i / (RATE * 0.02))
            val release = exp(-4.0 * i / length) * min(1.0, (length - i) / (RATE * 0.01))
            out[start + i] += (raw * attack * release * volume).toFloat()
        }
    }

    private fun kick(out: FloatArray, start: Int) {
        var phase = 0.0
        for (i in 0 until min(RATE / 5, out.size - start)) {
            val t = i.toDouble() / RATE
            phase += (40 + 100 * exp(-t * 25)) / RATE
            out[start + i] += (sin(2 * PI * phase) * exp(-t * 18) * 0.5).toFloat()
        }
    }

    private fun hit(out: FloatArray, start: Int, seconds: Double, volume: Float, noise: Random) {
        var last = 0f
        val length = min((seconds * RATE).toInt(), out.size - start)
        for (i in 0 until length) {
            val white = noise.nextFloat() * 2 - 1
            out[start + i] += (white - last) * volume * exp(-5.0 * i / length).toFloat()
            last = white
        }
    }

    /** Hasil deterministik: parameter sama menghasilkan audio sama. */
    fun render(track: Track): FloatArray {
        val step = 15.0 / track.bpm
        val total = (track.bars * 16 * step * RATE).toInt()
        val out = FloatArray(total)
        val noise = Random(track.seed)
        val prog = progressions[Math.floorMod(track.seed, progressions.size)]
        val soft = track.style == Style.DREAM
        val drive = track.style == Style.DRIVE
        for (n in 0 until track.bars * 16) {
            val i = n % 16
            val bar = n / 16
            val chord = prog[(bar / 2) % prog.size]
            val at = (n * step * RATE).toInt()
            val intro = bar < 2
            val outro = bar >= track.bars - 2
            if (i == 0) intArrayOf(0, 2, 4, 6).forEach {
                tone(out, note(track.root, chord + it), at, step * 15, if (soft) Wave.SINE else Wave.TRIANGLE, 0.07f)
            }
            if (!intro && (if (drive) i % 2 == 0 else i == 0 || i == 6 || i == 8 || i == 11))
                tone(out, note(track.root - 24, chord), at, step * 2.5, Wave.TRIANGLE, 0.2f)
            if (!soft && !intro && !outro) {
                if (if (drive) i % 4 == 0 else i == 0 || i == 10) kick(out, at)
                if (i == 4 || i == 12) hit(out, at, 0.16, 0.12f, noise)
                if (i % 2 == 0) hit(out, at, 0.04, 0.035f, noise)
            }
            val raw = abs(sin((track.seed * 97 + (bar % 4) * 16 + i) * 12.9898) * 43758.5)
            val chance = raw - floor(raw)
            if (!outro && i % 2 == 0 && chance > (if (soft) 0.6 else 0.45)) {
                val degree = chord + intArrayOf(0, 2, 4, 6, 7, 9)[(chance * 997).toInt() % 6]
                val wave = if (track.style == Style.POP) Wave.SQUARE else Wave.SINE
                tone(out, note(track.root + 12, degree), at, step * (if (soft) 7 else 3), wave, if (wave == Wave.SQUARE) 0.035f else 0.09f)
            }
        }
        return out
    }

    /** Menulis WAV PCM 16-bit mono lewat file sementara agar tidak pernah setengah jadi. */
    fun writeWav(samples: FloatArray, file: File) {
        val data = samples.size * 2
        val tmp = File(file.path + ".tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { o ->
            fun le32(v: Int) = o.writeInt(Integer.reverseBytes(v))
            fun le16(v: Int) = o.writeShort(java.lang.Short.reverseBytes(v.toShort()).toInt())
            o.writeBytes("RIFF"); le32(36 + data); o.writeBytes("WAVEfmt ")
            le32(16); le16(1); le16(1); le32(RATE); le32(RATE * 2); le16(2); le16(16)
            o.writeBytes("data"); le32(data)
            samples.forEach { le16((it.coerceIn(-1f, 1f) * 32767).toInt()) }
        }
        check(tmp.renameTo(file)) { "Gagal menyimpan audio" }
    }

    /** Amplitudo per 50 ms, dipakai visualizer. */
    fun envelope(samples: FloatArray): FloatArray {
        val window = RATE / 20
        return FloatArray(samples.size / window) { w ->
            var sum = 0f
            for (i in 0 until window) sum += abs(samples[w * window + i])
            (sum / window * 5).coerceAtMost(1f)
        }
    }
}
