package com.ac3amp.player.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PlayerScreen(
    trackTitle: String,
    isPlaying: Boolean,
    formatLabel: String,
    onPickFile: () -> Unit,
    onPlayPause: () -> Unit,
    onEqChange: (bandIndex: Int, gainDb: Float) -> Unit,
    donateUrl: String = "https://saweria.co/usernamekamu" // Ganti ke link Saweria/Trakteer/Ko-fi kamu
) {
    val context = LocalContext.current
    var showEq by remember { mutableStateOf(false) }

    val freqLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val eqValues = remember { mutableStateListOf(*Array(10) { 0f }) }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF1A1D24), Color(0xFF0D0F12))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header + Tombol Donate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ac3Amp",
                color = Color(0xFFE5E7EB),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            FilledTonalButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(donateUrl))
                    context.startActivity(intent)
                },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color(0xFF2D2518),
                    contentColor = Color(0xFFF59E0B)
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.LocalCafe, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Donate", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(28.dp))

        // Album Art Box (vibe gelap minimalis)
        Box(
            modifier = Modifier
                .size(250.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1F2937)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = Color(0xFF60A5FA),
                modifier = Modifier.size(90.dp)
            )
        }

        Spacer(Modifier.height(20.dp))

        // Info Lagu + Badge Format
        Text(
            text = trackTitle,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Surface(
            color = Color(0xFF1E3A5F),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = formatLabel,
                color = Color(0xFF93C5FD),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(24.dp))

        // Tombol Kontrol Utama
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPickFile,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF252A34))
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Pilih File", tint = Color.White)
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3B82F6))
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            IconButton(
                onClick = { showEq = !showEq },
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (showEq) Color(0xFF3B82F6) else Color(0xFF252A34))
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "EQ", tint = Color.White)
            }
        }

        Spacer(Modifier.height(24.dp))

        // Panel 10-Band EQ (Tampil saat tombol Tune ditekan)
        if (showEq) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161920)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("10-Band Equalizer", color = Color.White, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = {
                            for (i in eqValues.indices) {
                                eqValues[i] = 0f
                                onEqChange(i, 0f)
                            }
                        }) {
                            Text("Reset", color = Color(0xFF60A5FA))
                        }
                    }

                    eqValues.forEachIndexed { index, value ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = freqLabels[index],
                                color = Color(0xFF9CA3AF),
                                fontSize = 12.sp,
                                modifier = Modifier.width(36.dp)
                            )
                            Slider(
                                value = value,
                                onValueChange = {
                                    eqValues[index] = it
                                    onEqChange(index, it)
                                },
                                valueRange = -12f..12f,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${if (value > 0) "+" else ""}${value.toInt()}dB",
                                color = Color(0xFFD1D5DB),
                                fontSize = 11.sp,
                                modifier = Modifier.width(42.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}