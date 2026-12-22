package com.ac3amp.player.ui

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val Accent = Color(0xFFFFB454)
val Cool = Color(0xFF5FD4C4)
val Ink = Color(0xFF101418)
val Panel = Color(0xFF1A2027)
val PanelHigh = Color(0xFF252D36)
val Muted = Color(0xFF8D99A6)

@Composable
fun Ac3Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Ink, secondary = Cool,
            background = Ink, surface = Ink, surfaceVariant = PanelHigh,
            onBackground = Color(0xFFEDF1F5), onSurface = Color(0xFFEDF1F5), onSurfaceVariant = Muted,
        ),
        content = content,
    )
}

private val artCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}
private val noArt = HashSet<String>()

@Composable
fun Artwork(uri: String?, sizePx: Int, shape: Shape, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = "$uri@$sizePx"
    val image by produceState<ImageBitmap?>(artCache.get(key), key) {
        value = artCache.get(key)
        if (value == null && uri != null && synchronized(noArt) { key !in noArt }) {
            value = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, Uri.parse(uri))
                    retriever.embeddedPicture?.let { bytes ->
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= sizePx) sample *= 2
                        val options = BitmapFactory.Options().apply { inSampleSize = sample }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    retriever.release()
                }
            }
            val loaded = value
            if (loaded != null) artCache.put(key, loaded) else synchronized(noArt) { noArt.add(key) }
        }
    }
    Box(modifier.clip(shape).background(PanelHigh), contentAlignment = Alignment.Center) {
        val bitmap = image
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Accent)
        }
    }
}

fun timeText(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
