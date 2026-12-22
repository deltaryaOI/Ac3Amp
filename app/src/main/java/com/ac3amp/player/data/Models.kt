package com.ac3amp.player.data

data class Track(
    val uri: String,
    val fileName: String,
    val title: String,
    val artist: String,
    val album: String,
    val folder: String,
    val durationMs: Long,
    val size: Long,
    val dateAdded: Long,
) {
    val format: String get() = fileName.substringAfterLast('.', "audio").uppercase()
}
