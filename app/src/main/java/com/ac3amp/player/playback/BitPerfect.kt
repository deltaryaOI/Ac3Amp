package com.ac3amp.player.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.annotation.RequiresApi
import com.ac3amp.player.audio.SourceInfo

/** Meminta Android 14+ mengirim PCM ke USB DAC tanpa mixer dan resampling. */
class BitPerfect(context: Context) {
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private var appliedKey: String? = null

    fun usbDevice(): AudioDeviceInfo? = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
        it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
    }

    /** Apa yang ditawarkan Android untuk DAC ini, untuk mencari penyebab penolakan. */
    fun report(): String {
        val device = usbDevice() ?: return ""
        val lines = mutableListOf(
            "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}",
            "Rate DAC: ${device.sampleRates.joinToString().ifEmpty { "tidak dilaporkan" }}",
            "Format DAC: ${device.encodings.joinToString { encodingName(it) }.ifEmpty { "tidak dilaporkan" }}",
        )
        if (Build.VERSION.SDK_INT >= 34) lines.addAll(mixerLines(device))
        return lines.joinToString("\n")
    }

    @RequiresApi(34)
    private fun mixerLines(device: AudioDeviceInfo): List<String> {
        val all = manager.getSupportedMixerAttributes(device)
        val exact = all.filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
        if (exact.isEmpty()) return listOf("Mode bit-perfect dari Android: TIDAK ADA (${all.size} mode biasa)")
        return listOf("Mode bit-perfect dari Android:") + exact.map {
            val f = it.format
            "  ${encodingName(f.encoding)} ${f.sampleRate} Hz, mask ${f.channelMask}/${f.channelIndexMask}"
        }
    }

    private fun encodingName(encoding: Int) = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> "16-bit"
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit"
        AudioFormat.ENCODING_PCM_32BIT -> "32-bit"
        AudioFormat.ENCODING_PCM_FLOAT -> "float"
        else -> "kode $encoding"
    }

    /** Mengembalikan (diterima, berubah). "berubah" berarti jalur audio perlu dibuat ulang. */
    fun apply(source: SourceInfo?, wanted: Boolean): Pair<Boolean, Boolean> {
        if (Build.VERSION.SDK_INT < 34) return false to false
        return apply34(source, wanted)
    }

    @RequiresApi(34)
    private fun apply34(source: SourceInfo?, wanted: Boolean): Pair<Boolean, Boolean> {
        val device = usbDevice()
        val mask = when (source?.channels) {
            1 -> AudioFormat.CHANNEL_OUT_MONO
            2 -> AudioFormat.CHANNEL_OUT_STEREO
            else -> null
        }
        val match = if (wanted && device != null && source != null && source.lossless && source.bits == 16 && mask != null) {
            manager.getSupportedMixerAttributes(device).firstOrNull {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
                    it.format.encoding == AudioFormat.ENCODING_PCM_16BIT &&
                    it.format.sampleRate == source.sampleRate &&
                    it.format.channelMask == mask
            }
        } else null

        var granted = false
        if (match != null && device != null) {
            granted = manager.setPreferredMixerAttributes(attributes, device, match)
        }
        val key = if (granted && device != null && source != null) {
            "${device.id}/${source.sampleRate}/${source.channels}"
        } else null
        if (key == null && device != null && appliedKey != null) {
            manager.clearPreferredMixerAttributes(attributes, device)
        }
        val changed = key != appliedKey
        appliedKey = key
        return granted to changed
    }
}
