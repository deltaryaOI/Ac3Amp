package com.ac3amp.player.audio

import java.io.InputStream
import java.util.Locale

/** Format asli file. Nilai null/0 berarti tidak diketahui. */
data class SourceInfo(
    val codec: String,
    val sampleRate: Int = 0,
    val bits: Int? = null,
    val channels: Int = 0,
    val bitrate: Int = 0,
    val lossless: Boolean = false,
) {
    fun label(): String = listOfNotNull(
        codec,
        bits?.let { "$it-bit" },
        if (sampleRate > 0) {
            String.format(Locale.US, "%.1f", sampleRate / 1000.0).removeSuffix(".0") + " kHz"
        } else null,
        when (channels) {
            0 -> null
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> "$channels ch"
        },
        if (!lossless && bitrate > 0) "${bitrate / 1000} kbps" else null,
    ).joinToString(" · ")
}

/** Membaca header FLAC atau WAV, karena pemutar tidak selalu memberi tahu bit depth. */
fun readHeader(input: InputStream): SourceInfo? {
    fun read(n: Int): ByteArray? {
        val out = ByteArray(n)
        var done = 0
        while (done < n) {
            val r = input.read(out, done, n - done)
            if (r < 0) return null
            done += r
        }
        return out
    }
    fun skip(n: Long): Boolean {
        var left = n
        val scratch = ByteArray(8192)
        while (left > 0) {
            val r = input.read(scratch, 0, minOf(left, scratch.size.toLong()).toInt())
            if (r < 0) return false
            left -= r
        }
        return true
    }
    fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF
    fun ByteArray.le16(i: Int) = u(i) or (u(i + 1) shl 8)
    fun ByteArray.le32(i: Int) = le16(i) or (le16(i + 2) shl 16)
    fun ByteArray.text(i: Int) = String(this, i, 4, Charsets.ISO_8859_1)

    var magic = read(4) ?: return null
    // Sebagian file FLAC diawali tag ID3v2.
    if (magic.text(0).startsWith("ID3")) {
        val rest = read(6) ?: return null
        val size = (rest.u(2) shl 21) or (rest.u(3) shl 14) or (rest.u(4) shl 7) or rest.u(5)
        if (!skip(size.toLong())) return null
        magic = read(4) ?: return null
    }
    if (magic.text(0) == "fLaC") {
        val block = read(4 + 18) ?: return null
        if (block.u(0) and 0x7F != 0) return null // blok pertama harus STREAMINFO
        val b = block.copyOfRange(4, 22)
        return SourceInfo(
            codec = "FLAC",
            sampleRate = (b.u(10) shl 12) or (b.u(11) shl 4) or (b.u(12) shr 4),
            bits = (((b.u(12) and 1) shl 4) or (b.u(13) shr 4)) + 1,
            channels = ((b.u(12) shr 1) and 7) + 1,
            lossless = true,
        )
    }
    if (magic.text(0) == "RIFF") {
        val wave = read(8) ?: return null
        if (wave.text(4) != "WAVE") return null
        while (true) {
            val head = read(8) ?: return null
            val size = head.le32(4).toLong() and 0xFFFFFFFFL
            if (head.text(0) == "fmt ") {
                val f = read(16) ?: return null
                val tag = f.le16(0)
                // 1 = PCM, 3 = float, 0xFFFE = extensible
                if (tag != 1 && tag != 3 && tag != 0xFFFE) return null
                return SourceInfo(
                    codec = "WAV",
                    sampleRate = f.le32(4),
                    bits = f.le16(14),
                    channels = f.le16(2),
                    lossless = true,
                )
            }
            if (!skip(size + (size and 1))) return null
        }
    }
    return null
}

/** null = bit-perfect; selain itu alasan kenapa belum. */
fun notBitPerfectReason(
    source: SourceInfo?,
    eq: EqSettings,
    speed: Float,
    enabled: Boolean,
    androidSupported: Boolean,
    usbName: String?,
    mixerGranted: Boolean,
): String? {
    val eqNeutral = !eq.enabled || (eq.preampDb == 0f && eq.bassDb == 0f && eq.trebleDb == 0f &&
        eq.balance == 0f && !eq.mono && eq.bandsDb.all { it == 0f })
    return when {
        !enabled -> "Mode bit-perfect belum dinyalakan"
        !androidSupported -> "Butuh Android 14 ke atas"
        usbName == null -> "USB DAC tidak terdeteksi"
        source == null -> "Format lagu belum terbaca"
        !source.lossless -> "Sumber ${source.codec} bukan lossless yang didukung"
        source.bits != 16 -> "Baru mendukung 16-bit, file ini ${source.bits}-bit"
        !eqNeutral -> "Equalizer sedang mengubah suara"
        speed != 1f -> "Kecepatan putar bukan 1x"
        !mixerGranted -> "DAC atau HP menolak 16-bit ${source.sampleRate} Hz"
        else -> null
    }
}
