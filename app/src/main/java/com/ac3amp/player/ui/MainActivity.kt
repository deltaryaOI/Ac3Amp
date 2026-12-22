package com.ac3amp.player

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.media3.common.Player
import com.ac3amp.player.ui.PlayerScreen

class MainActivity : ComponentActivity() {
    private lateinit var audioManager: AudioPlayerManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioManager = AudioPlayerManager(this)

        setContent {
            var trackTitle by remember { mutableStateOf("Pilih file audio (.ac3 / .flac / .mp3)") }
            var formatLabel by remember { mutableStateOf("READY") }
            var isPlaying by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                val listener = object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }
                }
                audioManager.player.addListener(listener)
                onDispose { audioManager.player.removeListener(listener) }
            }

            val filePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    val name = getFileName(uri)
                    trackTitle = name
                    formatLabel = name.substringAfterLast('.', "AUDIO").uppercase()
                    audioManager.loadAndPlay(uri)
                }
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                PlayerScreen(
                    trackTitle = trackTitle,
                    isPlaying = isPlaying,
                    formatLabel = formatLabel,
                    onPickFile = { filePicker.launch(arrayOf("audio/*", "*/*")) },
                    onPlayPause = { audioManager.togglePlayPause() },
                    onEqChange = { band, gain -> audioManager.setEqBandGain(band, gain) }
                )
            }
        }
    }

    private fun getFileName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) {
                return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment ?: "Unknown Track"
    }

    override fun onDestroy() {
        super.onDestroy()
        audioManager.release()
    }
}