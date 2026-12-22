package com.ac3amp.player.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Pengaturan suara. Immutable supaya aman dibaca dari thread audio. */
data class EqSettings(
    val enabled: Boolean = true,
    val preampDb: Float = 0f,
    val bandsDb: List<Float> = List(10) { 0f },
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val balance: Float = 0f, // -1 = kiri, +1 = kanan
    val mono: Boolean = false,
)

val EQ_FREQS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

class Biquad(
    val b0: Double, val b1: Double, val b2: Double,
    val a1: Double, val a2: Double,
) {
    companion object {
        private fun normalized(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

        fun peaking(sampleRate: Int, freq: Float, gainDb: Float, q: Double = 1.41): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w = 2 * PI * freq / sampleRate
            val alpha = sin(w) / (2 * q)
            val c = cos(w)
            return normalized(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
        }

        fun lowShelf(sampleRate: Int, freq: Float, gainDb: Float) = shelf(sampleRate, freq, gainDb, low = true)

        fun highShelf(sampleRate: Int, freq: Float, gainDb: Float) = shelf(sampleRate, freq, gainDb, low = false)

        private fun shelf(sampleRate: Int, freq: Float, gainDb: Float, low: Boolean): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w = 2 * PI * freq / sampleRate
            val c = cos(w)
            val k = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
            val s = if (low) 1.0 else -1.0
            return normalized(
                a * ((a + 1) - s * (a - 1) * c + k),
                s * 2 * a * ((a - 1) - s * (a + 1) * c),
                a * ((a + 1) - s * (a - 1) * c - k),
                (a + 1) + s * (a - 1) * c + k,
                s * -2 * ((a - 1) + s * (a + 1) * c),
                (a + 1) + s * (a - 1) * c - k,
            )
        }
    }
}

/** Memproses satu frame (satu sample per channel) dalam rentang -1..1, di tempat. */
class EqDsp(private val sampleRate: Int, private val channels: Int) {
    private var current: EqSettings? = null
    private var filters: List<Biquad> = emptyList()
    private var z1 = Array(0) { DoubleArray(channels) }
    private var z2 = Array(0) { DoubleArray(channels) }
    private var preamp = 1.0
    private var limiterGain = 1.0
    private val release = 1.0 / (sampleRate * 0.25)

    fun update(settings: EqSettings) {
        if (settings === current) return
        current = settings
        val list = ArrayList<Biquad>()
        if (settings.enabled) {
            val maxFreq = sampleRate * 0.45f
            settings.bandsDb.forEachIndexed { i, db ->
                if (db != 0f && EQ_FREQS[i] < maxFreq) list.add(Biquad.peaking(sampleRate, EQ_FREQS[i], db))
            }
            if (settings.bassDb != 0f) list.add(Biquad.lowShelf(sampleRate, 100f, settings.bassDb))
            if (settings.trebleDb != 0f && 10000f < maxFreq) {
                list.add(Biquad.highShelf(sampleRate, 10000f, settings.trebleDb))
            }
        }
        if (list.size != filters.size) {
            z1 = Array(list.size) { DoubleArray(channels) }
            z2 = Array(list.size) { DoubleArray(channels) }
        }
        filters = list
        preamp = if (settings.enabled) 10.0.pow(settings.preampDb / 20.0) else 1.0
    }

    fun isBypass(): Boolean {
        val s = current ?: return true
        return !s.enabled || (filters.isEmpty() && preamp == 1.0 && s.balance == 0f && !s.mono)
    }

    fun reset() {
        z1.forEach { it.fill(0.0) }
        z2.forEach { it.fill(0.0) }
        limiterGain = 1.0
    }

    fun process(frame: DoubleArray) {
        val s = current ?: return
        if (!s.enabled) return
        for (ch in 0 until channels) {
            var x = frame[ch] * preamp
            for (i in filters.indices) {
                val f = filters[i]
                val y = f.b0 * x + z1[i][ch]
                z1[i][ch] = f.b1 * x - f.a1 * y + z2[i][ch]
                z2[i][ch] = f.b2 * x - f.a2 * y
                x = y
            }
            frame[ch] = x
        }
        if (channels == 2) {
            if (s.mono) {
                val m = (frame[0] + frame[1]) / 2
                frame[0] = m
                frame[1] = m
            }
            if (s.balance > 0f) frame[0] *= (1.0 - s.balance)
            if (s.balance < 0f) frame[1] *= (1.0 + s.balance)
        }
        // Limiter: turunkan volume sesaat kalau boost membuat sinyal pecah.
        var peak = 0.0
        for (ch in 0 until channels) peak = maxOf(peak, abs(frame[ch]))
        limiterGain = minOf(1.0, limiterGain + release)
        if (peak * limiterGain > 1.0) limiterGain = 1.0 / peak
        for (ch in 0 until channels) frame[ch] *= limiterGain
    }
}
