package com.ac3amp.player.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

class EqDspTest {
    /** Penguatan (dB) untuk sinus berfrekuensi tertentu setelah melewati EQ. */
    private fun gainAt(freq: Double, settings: EqSettings, amplitude: Double = 0.1): Double {
        val dsp = EqDsp(48000, 1)
        dsp.update(settings)
        val frame = DoubleArray(1)
        var peak = 0.0
        for (n in 0 until 48000) {
            frame[0] = amplitude * sin(2 * PI * freq * n / 48000)
            dsp.process(frame)
            if (n > 24000) peak = maxOf(peak, abs(frame[0]))
        }
        return 20 * log10(peak / amplitude)
    }

    private fun band(index: Int, db: Float) =
        EqSettings(bandsDb = List(10) { if (it == index) db else 0f })

    @Test
    fun peakingBandBoostsItsOwnFrequency() {
        assertEquals(6.0, gainAt(1000.0, band(5, 6f)), 0.2)
        assertEquals(0.0, gainAt(60.0, band(5, 6f)), 0.2)
        assertEquals(-9.0, gainAt(125.0, band(2, -9f)), 0.2)
    }

    @Test
    fun shelvesAffectOnlyTheirSide() {
        assertEquals(6.0, gainAt(25.0, EqSettings(bassDb = 6f)), 0.3)
        assertEquals(0.0, gainAt(2000.0, EqSettings(bassDb = 6f)), 0.3)
        assertEquals(6.0, gainAt(19997.0, EqSettings(trebleDb = 6f)), 0.3)
        assertEquals(0.0, gainAt(500.0, EqSettings(trebleDb = 6f)), 0.3)
    }

    @Test
    fun preampAndDisabled() {
        assertEquals(-6.0, gainAt(1000.0, EqSettings(preampDb = -6f)), 0.1)
        assertEquals(0.0, gainAt(1000.0, EqSettings(enabled = false, preampDb = -6f)), 0.1)
    }

    @Test
    fun limiterKeepsOutputInRange() {
        val dsp = EqDsp(48000, 2)
        dsp.update(EqSettings(preampDb = 12f, bassDb = 12f))
        val frame = DoubleArray(2)
        for (n in 0 until 48000) {
            frame[0] = sin(2 * PI * 80 * n / 48000.0)
            frame[1] = frame[0]
            dsp.process(frame)
            assertTrue(abs(frame[0]) <= 1.0 + 1e-9)
        }
    }

    @Test
    fun balanceAndMono() {
        val dsp = EqDsp(48000, 2)
        dsp.update(EqSettings(balance = 1f))
        val frame = doubleArrayOf(0.5, 0.5)
        dsp.process(frame)
        assertEquals(0.0, frame[0], 1e-9)
        assertEquals(0.5, frame[1], 1e-9)
        dsp.update(EqSettings(mono = true))
        val other = doubleArrayOf(0.8, 0.2)
        dsp.process(other)
        assertEquals(0.5, other[0], 1e-9)
        assertEquals(0.5, other[1], 1e-9)
    }
}
