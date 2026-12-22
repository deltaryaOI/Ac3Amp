@file:OptIn(ExperimentalMaterial3Api::class)

package com.ac3amp.player.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ac3amp.player.audio.EqSettings
import kotlin.math.roundToInt

// Ganti dengan link Saweria/Trakteer/Ko-fi Anda. Tombol tersembunyi selama belum diganti.
private const val DONATE_URL = "https://saweria.co/usernamekamu"

private val LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

private val PRESETS = listOf(
    "Datar" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    "Bass" to listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0),
    "Rock" to listOf(4, 3, 2, 0, -1, -1, 1, 3, 4, 4),
    "Pop" to listOf(-1, 0, 2, 4, 4, 2, 0, -1, -1, -1),
    "Jazz" to listOf(3, 2, 1, 2, -1, -1, 0, 1, 2, 3),
    "Klasik" to listOf(3, 2, 1, 0, 0, 0, -1, -1, 1, 2),
    "Vokal" to listOf(-2, -2, -1, 1, 3, 4, 3, 2, 0, -1),
    "Film" to listOf(5, 4, 2, 0, 0, 1, 3, 3, 2, 2),
)

@Composable
fun EqScreen(model: PlayerViewModel) {
    val eq = model.eq
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Equalizer", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Switch(checked = eq.enabled, onCheckedChange = { model.updateEq(eq.copy(enabled = it)) })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Bit-perfect USB DAC", fontWeight = FontWeight.SemiBold)
                Text(
                    "Android 14+, file 16-bit. Matikan EQ. Kecilkan volume dulu: " +
                        "tombol volume bisa tidak berfungsi.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Switch(checked = model.bitPerfect, onCheckedChange = model::changeBitPerfect)
        }

        Row(Modifier.horizontalScroll(rememberScrollState())) {
            PRESETS.forEach { (name, gains) ->
                val values = gains.map { it.toFloat() }
                FilterChip(
                    selected = eq.bandsDb == values,
                    onClick = { model.updateEq(eq.copy(enabled = true, bandsDb = values)) },
                    label = { Text(name) },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }

        Row(Modifier.fillMaxWidth().height(280.dp).padding(top = 12.dp)) {
            Band("Pre", eq.preampDb, eq.enabled, Modifier.weight(1.2f)) { model.updateEq(model.eq.copy(preampDb = it)) }
            LABELS.forEachIndexed { i, label ->
                Band(label, eq.bandsDb[i], eq.enabled, Modifier.weight(1f)) { db ->
                    val bands = model.eq.bandsDb.toMutableList()
                    bands[i] = db
                    model.updateEq(model.eq.copy(bandsDb = bands))
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Labeled("Bass", "${eq.bassDb.roundToInt()} dB", eq.bassDb, -12f..12f) { model.updateEq(model.eq.copy(bassDb = it)) }
        Labeled("Treble", "${eq.trebleDb.roundToInt()} dB", eq.trebleDb, -12f..12f) {
            model.updateEq(model.eq.copy(trebleDb = it))
        }
        val balance = (eq.balance * 100).roundToInt()
        Labeled(
            "Balance",
            if (balance == 0) "Tengah" else if (balance < 0) "Kiri ${-balance}%" else "Kanan $balance%",
            eq.balance, -1f..1f,
        ) { model.updateEq(model.eq.copy(balance = if (it in -0.05f..0.05f) 0f else it)) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mono", modifier = Modifier.weight(1f))
            Switch(checked = eq.mono, onCheckedChange = { model.updateEq(model.eq.copy(mono = it)) })
        }
        Text("Balance dan mono berlaku untuk keluaran stereo.", color = Muted, fontSize = 12.sp)

        Row {
            TextButton(onClick = { model.updateEq(EqSettings()) }) { Text("Reset semua") }
            if (!DONATE_URL.endsWith("usernamekamu")) {
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DONATE_URL)))
                    } catch (_: ActivityNotFoundException) {
                    }
                }) { Text("Donasi") }
            }
        }
    }
}

@Composable
private fun Labeled(
    label: String,
    value: String,
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, color = Accent)
    }
    Slider(value = current, onValueChange = onChange, valueRange = range)
}

/** Slider vertikal -12..+12 dB. Ketuk dua kali untuk kembali ke 0. */
@Composable
private fun Band(label: String, db: Float, enabled: Boolean, modifier: Modifier, onChange: (Float) -> Unit) {
    val latest by rememberUpdatedState(onChange)
    val color = if (enabled) Accent else Muted
    fun toDb(y: Float, height: Int) = ((0.5f - y / height) * 24f).coerceIn(-12f, 12f).roundToInt().toFloat()

    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${db.roundToInt()}", fontSize = 10.sp, color = color)
        Canvas(
            Modifier.weight(1f).fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { latest(0f) },
                        onTap = { latest(toDb(it.y, size.height)) },
                    )
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        latest(toDb(change.position.y, size.height))
                    }
                },
        ) {
            val x = size.width / 2
            val middle = size.height / 2
            val y = middle - db / 24f * size.height
            drawLine(PanelHigh, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(x, middle), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(color, 7.dp.toPx(), Offset(x, y))
        }
        Text(label, fontSize = 10.sp, color = Muted)
    }
}
