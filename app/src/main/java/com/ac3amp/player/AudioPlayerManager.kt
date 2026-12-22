package com.ac3amp.player

import android.content.Context
import android.media.audiofx.Equalizer
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer

class AudioPlayerManager(context: Context) {

    // Menggunakan EXTENSION_RENDERER_MODE_PREFER agar saat AAR FFmpeg
    // sudah dipasang di app/libs/, format AC3 / E-AC3 otomatis diputar oleh FFmpeg.
    private val renderersFactory = DefaultRenderersFactory(context).apply {
        setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
    }

    val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
        .setHandleAudioBecomingNoisy(true)
        .build()

    private var systemEq: Equalizer? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    attachEqualizer(audioSessionId)
                }
            }
        })
    }

    private fun attachEqualizer(sessionId: Int) {
        try {
            systemEq?.release()
            systemEq = Equalizer(0, sessionId).apply { enabled = true }
        } catch (_: Exception) {
            // Beberapa perangkat/DAC bypass mungkin menonaktifkan system EQ
        }
    }

    fun loadAndPlay(uri: Uri) {
        val item = MediaItem.fromUri(uri)
        player.setMediaItem(item)
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        val eq = systemEq ?: return
        val maxBands = eq.numberOfBands.toInt()
        if (bandIndex in 0 until maxBands) {
            val millibels = (gainDb * 100).toInt()
                .coerceIn(eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
            eq.setBandLevel(bandIndex.toShort(), millibels.toShort())
        }
    }

    fun release() {
        systemEq?.release()
        player.release()
    }
}