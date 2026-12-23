package com.ac3amp.player.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ac3amp.player.audio.SourceInfo

/** Diisi oleh layanan, dibaca oleh tampilan (satu proses). */
object AudioStatus {
    var source by mutableStateOf<SourceInfo?>(null)
    var usbName by mutableStateOf<String?>(null)
    var mixerGranted by mutableStateOf(false)
    var deviceReport by mutableStateOf("")
    var onSettingChanged: (() -> Unit)? = null
}
