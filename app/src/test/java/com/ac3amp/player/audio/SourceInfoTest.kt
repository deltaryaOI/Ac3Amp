package com.ac3amp.player.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class SourceInfoTest {
    private fun flac(rate: Int, channels: Int, bits: Int): ByteArray {
        val b = ByteArray(42)
        "fLaC".toByteArray().copyInto(b)
        b[4] = 0x80.toByte()
        b[7] = 34
        b[18] = (rate shr 12).toByte()
        b[19] = (rate shr 4).toByte()
        b[20] = (((rate and 0xF) shl 4) or ((channels - 1) shl 1) or ((bits - 1) shr 4)).toByte()
        b[21] = (((bits - 1) and 0xF) shl 4).toByte()
        return b
    }

    private fun parse(bytes: ByteArray) = readHeader(ByteArrayInputStream(bytes))!!

    @Test
    fun readsFlacHeader() {
        assertEquals("FLAC · 16-bit · 44.1 kHz · Stereo", parse(flac(44100, 2, 16)).label())
        assertEquals("FLAC · 24-bit · 96 kHz · Stereo", parse(flac(96000, 2, 24)).label())
    }

    @Test
    fun readsFlacBehindId3() {
        val tag = byteArrayOf(73, 68, 51, 4, 0, 0, 0, 0, 0, 5, 1, 2, 3, 4, 5)
        assertEquals("FLAC · 16-bit · 48 kHz · Stereo", parse(tag + flac(48000, 2, 16)).label())
    }

    @Test
    fun readsWavHeader() {
        fun le(v: Int, n: Int) = ByteArray(n) { (v shr (8 * it)).toByte() }
        val wav = "RIFF".toByteArray() + le(36, 4) + "WAVE".toByteArray() + "fmt ".toByteArray() +
            le(16, 4) + le(1, 2) + le(2, 2) + le(44100, 4) + le(176400, 4) + le(4, 2) + le(16, 2)
        assertEquals("WAV · 16-bit · 44.1 kHz · Stereo", parse(wav).label())
    }

    @Test
    fun bitPerfectVerdict() {
        val cd = SourceInfo("FLAC", 44100, 16, 2, lossless = true)
        fun verdict(source: SourceInfo, eq: EqSettings = EqSettings(), speed: Float = 1f) =
            notBitPerfectReason(source, eq, speed, true, true, "DAC", true)
        assertTrue(verdict(cd) == null)
        assertTrue(verdict(cd, EqSettings(bassDb = 3f)) != null)
        assertTrue(verdict(cd, speed = 1.5f) != null)
        assertTrue(verdict(cd.copy(bits = 24)) != null)
        assertTrue(verdict(SourceInfo("AC3", 48000, channels = 2)) != null)
    }
}
