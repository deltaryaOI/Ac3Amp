package com.ac3amp.player.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ac3amp.player.audio.EqSettings
import com.ac3amp.player.audio.EqState
import com.ac3amp.player.data.Library
import com.ac3amp.player.data.Prefs
import com.ac3amp.player.data.Track
import com.ac3amp.player.playback.AudioStatus
import com.ac3amp.player.playback.PlaybackService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class QueueItem(val uri: String, val title: String, val artist: String)

data class PlayerState(
    val queue: List<QueueItem> = emptyList(),
    val index: Int = 0,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
) {
    val current: QueueItem? get() = queue.getOrNull(index)
}

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val library = Library(app)
    private var controller: MediaController? = null
    private var future: ListenableFuture<MediaController>? = null
    private var pendingOpen: Uri? = null
    private var scanJob: Job? = null

    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var state by mutableStateOf(PlayerState())
        private set
    var eq by mutableStateOf(prefs.loadEq())
        private set
    var favorites by mutableStateOf(prefs.favorites)
        private set
    var folders by mutableStateOf(prefs.folders)
        private set
    var error by mutableStateOf<String?>(null)
    var bitPerfect by mutableStateOf(prefs.bitPerfect)
        private set

    init {
        EqState.settings = eq
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            val c = try {
                f.get()
            } catch (_: Exception) {
                error = "Layanan pemutar gagal dijalankan"
                return@addListener
            }
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = sync()
                override fun onPlayerError(e: PlaybackException) {
                    error = "Tidak bisa memutar file ini (${e.errorCodeName})"
                }
            })
            if (c.mediaItemCount == 0) restoreQueue(c)
            sync()
            pendingOpen?.let { open(it) }
        }, ContextCompat.getMainExecutor(app))
    }

    private fun sync() {
        val c = controller ?: return
        val queue = (0 until c.mediaItemCount).map {
            val item = c.getMediaItemAt(it)
            QueueItem(
                item.mediaId,
                item.mediaMetadata.title?.toString().orEmpty(),
                item.mediaMetadata.artist?.toString().orEmpty(),
            )
        }
        state = PlayerState(
            queue = queue,
            index = c.currentMediaItemIndex,
            playing = c.isPlaying,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            speed = c.playbackParameters.speed,
        )
    }

    private fun mediaItem(uri: String, title: String, artist: String) = MediaItem.Builder()
        .setMediaId(uri)
        .setUri(uri)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).build())
        .build()

    private fun restoreQueue(c: MediaController) {
        val (items, index, position) = prefs.loadQueue()
        if (items.isEmpty()) return
        c.setMediaItems(
            items.map { mediaItem(it.first, it.second, it.third) },
            index.coerceIn(0, items.size - 1),
            position,
        )
        c.prepare()
    }

    val position: Long get() = controller?.currentPosition?.coerceAtLeast(0) ?: 0
    val duration: Long get() = controller?.duration?.takeIf { it > 0 } ?: 0

    fun scan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            scanning = true
            tracks = withContext(Dispatchers.IO) { library.scan(folders) }
            scanning = false
        }
    }

    fun addFolder(uri: Uri) {
        persist(uri)
        folders = folders + uri.toString()
        prefs.folders = folders
        scan()
    }

    fun removeFolder(uri: String) {
        folders = folders - uri
        prefs.folders = folders
        scan()
    }

    private fun persist(uri: Uri) {
        try {
            getApplication<Application>().contentResolver
                .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Sebagian aplikasi hanya memberi izin sementara.
        }
    }

    fun open(uri: Uri) {
        val c = controller
        if (c == null) {
            pendingOpen = uri
            return
        }
        pendingOpen = null
        persist(uri)
        viewModelScope.launch {
            val track = withContext(Dispatchers.IO) { library.single(uri) }
            play(listOf(track), 0)
        }
    }

    fun play(list: List<Track>, index: Int) {
        val c = controller ?: return
        if (list.isEmpty()) return
        c.setMediaItems(list.map { mediaItem(it.uri, it.title, it.artist) }, index, 0)
        c.prepare()
        c.play()
    }

    fun shuffleAll(list: List<Track>) {
        if (list.isEmpty()) return
        controller?.shuffleModeEnabled = true
        play(list, list.indices.random())
    }

    fun playNext(track: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) play(listOf(track), 0)
        else c.addMediaItem(c.currentMediaItemIndex + 1, mediaItem(track.uri, track.title, track.artist))
    }

    fun addToQueue(track: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) play(listOf(track), 0)
        else c.addMediaItem(mediaItem(track.uri, track.title, track.artist))
    }

    fun jumpTo(index: Int) {
        val c = controller ?: return
        c.seekTo(index, 0L)
        c.prepare()
        c.play()
    }

    fun removeFromQueue(index: Int) {
        controller?.removeMediaItem(index)
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.prepare()
            c.play()
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
    }

    fun updateEq(settings: EqSettings) {
        eq = settings
        EqState.settings = settings
        prefs.saveEq(settings)
    }

    fun changeBitPerfect(on: Boolean) {
        bitPerfect = on
        prefs.bitPerfect = on
        AudioStatus.onSettingChanged?.invoke()
    }

    fun toggleFavorite(uri: String) {
        favorites = if (uri in favorites) favorites - uri else favorites + uri
        prefs.favorites = favorites
    }

    override fun onCleared() {
        future?.let { MediaController.releaseFuture(it) }
    }
}
