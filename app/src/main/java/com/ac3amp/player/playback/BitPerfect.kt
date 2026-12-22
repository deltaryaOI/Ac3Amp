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
