package com.ac3amp.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val LIBRARY = 0
private const val PLAYER = 1
private const val EQUALIZER = 2

@Composable
fun AppRoot(model: PlayerViewModel) = Ac3Theme {
    var screen by rememberSaveable { mutableStateOf(LIBRARY) }
    val holder = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }

    BackHandler(enabled = screen != LIBRARY) { screen = LIBRARY }

    val error = model.error
    LaunchedEffect(error) {
        if (error != null) {
            snackbar.showSnackbar(error)
            model.error = null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                if (screen != PLAYER) MiniPlayer(model) { screen = PLAYER }
                NavigationBar(containerColor = Panel) {
                    listOf(
                        Triple(LIBRARY, "Koleksi", Icons.Rounded.LibraryMusic),
                        Triple(PLAYER, "Diputar", Icons.Rounded.PlayCircle),
                        Triple(EQUALIZER, "Equalizer", Icons.Rounded.Equalizer),
                    ).forEach { (id, label, icon) ->
                        NavigationBarItem(
                            selected = screen == id,
                            onClick = { screen = id },
                            icon = { Icon(icon, null) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            holder.SaveableStateProvider(screen) {
                when (screen) {
                    PLAYER -> NowPlayingScreen(model) { screen = LIBRARY }
                    EQUALIZER -> EqScreen(model)
                    else -> LibraryScreen(model)
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(model: PlayerViewModel, onOpen: () -> Unit) {
    val current = model.state.current ?: return
    Row(
        Modifier.fillMaxWidth().background(PanelHigh).clickable(onClick = onOpen).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(current.uri, 160, RoundedCornerShape(8.dp), Modifier.size(44.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clip(RoundedCornerShape(4.dp))) {
            Text(current.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(current.artist, maxLines = 1, color = Muted, fontSize = 12.sp)
        }
        IconButton(onClick = model::toggle) {
            Icon(if (model.state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda")
        }
        IconButton(onClick = model::next) { Icon(Icons.Rounded.SkipNext, "Berikutnya") }
    }
}
