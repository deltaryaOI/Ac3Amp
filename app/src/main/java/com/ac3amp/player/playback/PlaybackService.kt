package com.ac3amp.player.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ac3amp.player.MainActivity
import com.ac3amp.player.audio.EqProcessor
import com.ac3amp.player.audio.EqState
import com.ac3amp.player.audio.SourceInfo
import com.ac3amp.player.audio.readHeader
import com.ac3amp.player.data.Prefs
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

object SleepTimer {
    private val handler = Handler(Looper.getMainLooper())
    var onExpire: (() -> Unit)? = null
    var endsAt = 0L
        private set
    private val task = Runnable {
        endsAt = 0
        onExpire?.invoke()
    }

    fun start(minutes: Int) {
        handler.removeCallbacks(task)
        endsAt = 0
        if (minutes <= 0) return
        endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        handler.postDelayed(task, minutes * 60_000L)
    }
}

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var prefs: Prefs
    private lateinit var bitPerfect: BitPerfect
    private var deviceCallback: AudioDeviceCallback? = null
    private var headerUri: String? = null
    private var header: SourceInfo? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        EqState.settings = prefs.loadEq()

        val factory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(EqProcessor()))
                .build()
        }
        // PREFER: decoder FFmpeg dipakai lebih dulu, jadi AC3 jalan di HP tanpa lisensi Dolby.
        factory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, factory)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.shuffleModeEnabled = prefs.shuffle
        player.repeatMode = prefs.repeat
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED,
                    )
                ) saveQueue(p)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                prefs.shuffle = shuffleModeEnabled
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                prefs.repeat = repeatMode
            }
        })
        SleepTimer.onExpire = { player.pause() }

        bitPerfect = BitPerfect(this)
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?,
            ) = refreshAudio(player)
        })
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshAudio(player)
        })
        AudioStatus.onSettingChanged = { refreshAudio(player) }
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refreshAudio(player)
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refreshAudio(player)
        }
        deviceCallback = callback
        (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
            .registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(object : MediaSession.Callback {
                // Controller tidak mengirim URI, jadi dibangun ulang dari mediaId.
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    val resolved = mediaItems
                        .filter { it.mediaId.startsWith("content://") || it.mediaId.startsWith("file://") }
                        .map { it.buildUpon().setUri(it.mediaId).build() }
                        .toMutableList()
                    return Futures.immediateFuture(resolved)
                }
            })
            .build()
    }

    /** Membaca format lagu yang sedang diputar dan menerapkan mode bit-perfect. */
    private fun refreshAudio(player: ExoPlayer) {
        val uri = player.currentMediaItem?.mediaId
        if (uri != headerUri) {
            headerUri = uri
            header = uri?.let {
                try {
                    contentResolver.openInputStream(Uri.parse(it))?.buffered()?.use { s -> readHeader(s) }
                } catch (_: Exception) {
                    null
                }
            }
        }
        val source = header ?: player.audioFormat?.let { describe(it) }
        AudioStatus.source = source
        AudioStatus.usbName = bitPerfect.usbDevice()?.productName?.toString()
        val (granted, changed) = bitPerfect.apply(source, prefs.bitPerfect)
        AudioStatus.mixerGranted = granted
        AudioStatus.deviceReport = bitPerfect.report()
        // Mode mixer hanya berlaku untuk jalur audio baru, jadi buat ulang di posisi yang sama.
        if (changed && player.playbackState != Player.STATE_IDLE) {
            player.stop()
            player.prepare()
        }
    }

    private fun describe(f: Format): SourceInfo {
        val codec = when (f.sampleMimeType) {
            MimeTypes.AUDIO_AC3 -> "AC3"
            MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "E-AC3"
            MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD -> "DTS"
            MimeTypes.AUDIO_TRUEHD -> "TrueHD"
            MimeTypes.AUDIO_MPEG -> "MP3"
            MimeTypes.AUDIO_AAC -> "AAC"
            MimeTypes.AUDIO_FLAC -> "FLAC"
            MimeTypes.AUDIO_ALAC -> "ALAC"
            MimeTypes.AUDIO_OPUS -> "Opus"
            MimeTypes.AUDIO_VORBIS -> "Vorbis"
            else -> f.sampleMimeType?.substringAfter('/')?.uppercase() ?: "Audio"
        }
        return SourceInfo(
            codec = codec,
            sampleRate = f.sampleRate.coerceAtLeast(0),
            channels = f.channelCount.coerceAtLeast(0),
            bitrate = f.bitrate.coerceAtLeast(0),
            lossless = codec == "FLAC" || codec == "ALAC" || codec == "TrueHD",
        )
    }

    private fun saveQueue(player: Player) {
        if (player.mediaItemCount == 0) return
        val items = (0 until player.mediaItemCount).map {
            val item = player.getMediaItemAt(it)
            Triple(
                item.mediaId,
                item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(),
            )
        }
        prefs.saveQueue(items, player.currentMediaItemIndex, player.currentPosition)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player ?: return
        saveQueue(player)
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        SleepTimer.onExpire = null
        AudioStatus.onSettingChanged = null
        deviceCallback?.let {
            (getSystemService(Context.AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(it)
        }
        bitPerfect.apply(null, false)
        AudioStatus.source = null
        SleepTimer.start(0)
        session?.run {
            saveQueue(player)
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
