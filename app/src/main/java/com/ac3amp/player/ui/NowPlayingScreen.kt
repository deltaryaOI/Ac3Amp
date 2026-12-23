@file:OptIn(ExperimentalMaterial3Api::class)

package com.ac3amp.player.ui

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.ac3amp.player.audio.notBitPerfectReason
import com.ac3amp.player.playback.AudioStatus
import com.ac3amp.player.playback.SleepTimer
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(model: PlayerViewModel, onClose: () -> Unit) {
    val state = model.state
    val current = state.current
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var sleepLeft by remember { mutableStateOf(0L) }
    var sheet by remember { mutableStateOf(false) }
    var sleepMenu by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            position = model.position
            duration = model.duration
            sleepLeft = (SleepTimer.endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            delay(250)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Tutup") }
            Text(
                if (state.queue.isEmpty()) "" else "${state.index + 1} / ${state.queue.size}",
                color = Muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { sheet = true }) { Icon(Icons.Rounded.QueueMusic, "Antrean") }
        }

        // Geser gambar ke kiri/kanan untuk ganti lagu.
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -120f) model.next()
                        if (total > 120f) model.previous()
                    },
                ) { _, amount -> total += amount }
            },
            contentAlignment = Alignment.Center,
        ) {
            Artwork(current?.uri, 900, RoundedCornerShape(28.dp), Modifier.aspectRatio(1f))
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    current?.title ?: "Belum ada lagu", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(current?.artist.orEmpty(), color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val uri = current?.uri
            IconButton(onClick = { if (uri != null) model.toggleFavorite(uri) }) {
                val favorite = uri != null && uri in model.favorites
                Icon(
                    if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorit",
                    tint = if (favorite) Accent else Muted,
                )
            }
        }
        AudioBadge(model)

        Slider(
            value = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { model.seekTo((it * duration).toLong()) }
                dragging = null
            },
            enabled = duration > 0,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(timeText(dragging?.let { (it * duration).toLong() } ?: position), color = Muted, fontSize = 12.sp)
            Text(timeText(duration), color = Muted, fontSize = 12.sp)
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = model::toggleShuffle) {
                Icon(Icons.Rounded.Shuffle, "Acak", tint = if (state.shuffle) Accent else Muted)
            }
            IconButton(onClick = model::previous) { Icon(Icons.Rounded.SkipPrevious, "Sebelumnya", Modifier.size(36.dp)) }
            FilledIconButton(onClick = model::toggle, modifier = Modifier.size(76.dp), shape = CircleShape) {
                Icon(
                    if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda",
                    Modifier.size(42.dp),
                )
            }
            IconButton(onClick = model::next) { Icon(Icons.Rounded.SkipNext, "Berikutnya", Modifier.size(36.dp)) }
            IconButton(onClick = model::cycleRepeat) {
                Icon(
                    if (state.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Ulangi", tint = if (state.repeat == Player.REPEAT_MODE_OFF) Muted else Accent,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            TextButton(onClick = { model.seekTo((position - 10_000).coerceAtLeast(0)) }) { Text("-10 dtk") }
            Box {
                TextButton(onClick = { sleepMenu = true }) {
                    Text(if (sleepLeft > 0) "Tidur ${timeText(sleepLeft)}" else "Timer tidur")
                }
                DropdownMenu(expanded = sleepMenu, onDismissRequest = { sleepMenu = false }) {
                    listOf(0, 10, 20, 30, 45, 60, 90).forEach { m ->
                        DropdownMenuItem(
                            text = { Text(if (m == 0) "Mati" else "$m menit") },
                            onClick = { SleepTimer.start(m); sleepMenu = false },
                        )
                    }
                }
            }
            Box {
                TextButton(onClick = { speedMenu = true }) { Text("${state.speed}x") }
                DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                        DropdownMenuItem(text = { Text("${s}x") }, onClick = { model.setSpeed(s); speedMenu = false })
                    }
                }
            }
            TextButton(onClick = { model.seekTo(position + 10_000) }) { Text("+10 dtk") }
        }
    }

    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = Panel) {
            Text("Antrean", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                itemsIndexed(state.queue) { i, item ->
                    Row(
                        Modifier.fillMaxWidth().clickable { model.jumpTo(i) }.padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(
                                item.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (i == state.index) Accent else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(item.artist, color = Muted, fontSize = 12.sp, maxLines = 1)
                        }
                        IconButton(onClick = { model.removeFromQueue(i) }) {
                            Icon(Icons.Rounded.Close, "Hapus dari antrean", tint = Muted)
                        }
                    }
                }
            }
        }
    }
}

/** Format file dan status bit-perfect. Ketuk untuk rincian. */
@Composable
private fun AudioBadge(model: PlayerViewModel) {
    var detail by remember { mutableStateOf(false) }
    val source = AudioStatus.source ?: return
    val reason = notBitPerfectReason(
        source, model.eq, model.state.speed, model.bitPerfect,
        Build.VERSION.SDK_INT >= 34, AudioStatus.usbName, AudioStatus.mixerGranted,
    )
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).background(Panel)
            .clickable { detail = true }.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            source.label(), color = Cool, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (reason == null) "● BIT-PERFECT" else "○ bit-perfect",
            color = if (reason == null) Accent else Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        )
    }
    if (detail) {
        AlertDialog(
            onDismissRequest = { detail = false },
            confirmButton = { TextButton(onClick = { detail = false }) { Text("Tutup") } },
            title = { Text("Jalur audio") },
            text = {
                Text(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    text = "File: ${source.label()}\n" +
                        "USB DAC: ${AudioStatus.usbName ?: "tidak terdeteksi"}\n" +
                        "Status: ${reason ?: "bit-perfect (dikonfirmasi Android)"}\n\n" +
                        AudioStatus.deviceReport,
                )
            },
        )
    }
}
