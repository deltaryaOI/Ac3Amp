package com.ac3amp.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/** Menyambungkan EqDsp ke jalur audio ExoPlayer, jadi EQ tidak bergantung pada HP. */
class EqProcessor : BaseAudioProcessor() {
    private var dsp: EqDsp? = null
    private var frame = DoubleArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush() {
        dsp = EqDsp(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        frame = DoubleArray(inputAudioFormat.channelCount)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val engine = dsp
        if (engine != null) engine.update(EqState.settings)
        if (engine == null || engine.isBypass()) {
            output.put(inputBuffer)
        } else {
            val frameBytes = frame.size * 2
            while (inputBuffer.remaining() >= frameBytes) {
                for (ch in frame.indices) frame[ch] = inputBuffer.short / 32768.0
                engine.process(frame)
                for (ch in frame.indices) {
                    output.putShort((frame[ch] * 32768.0).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        output.flip()
    }
}

object EqState {
    @Volatile
    var settings: EqSettings = EqSettings()
}
