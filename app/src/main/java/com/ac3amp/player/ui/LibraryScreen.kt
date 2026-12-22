@file:OptIn(ExperimentalFoundationApi::class)

package com.ac3amp.player.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ac3amp.player.data.Track

private val TABS = listOf("Lagu", "Album", "Artis", "Folder", "Favorit", "Terbaru")

@Composable
fun LibraryScreen(model: PlayerViewModel) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.open(uri)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) model.addFolder(uri)
    }

    val all = model.tracks
    val groupKey: ((Track) -> String)? = when (tab) {
        1 -> { t -> t.album }
        2 -> { t -> t.artist }
        3 -> { t -> t.folder }
        else -> null
    }
    val visible: List<Track> = remember(all, tab, group, query, model.favorites) {
        var list = when {
            tab == 4 -> all.filter { it.uri in model.favorites }
            tab == 5 -> all.sortedByDescending { it.dateAdded }.take(100)
            group != null && groupKey != null -> all.filter { groupKey(it) == group }
            else -> all
        }
        if (query.isNotBlank()) {
            list = list.filter {
                it.title.contains(query, true) || it.artist.contains(query, true) ||
                    it.album.contains(query, true) || it.fileName.contains(query, true)
            }
        }
        list
    }

    BackHandler(enabled = group != null) { group = null }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ac3Amp", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Accent, modifier = Modifier.weight(1f))
            IconButton(onClick = { pickFile.launch(arrayOf("audio/*", "video/*", "application/octet-stream")) }) {
                Icon(Icons.Rounded.FileOpen, "Buka file")
            }
            IconButton(onClick = { pickFolder.launch(null) }) { Icon(Icons.Rounded.CreateNewFolder, "Tambah folder") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Menu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Pindai ulang") }, onClick = { menu = false; model.scan() })
                    model.folders.forEach { folder ->
                        DropdownMenuItem(
                            text = { Text("Lepas folder: " + android.net.Uri.decode(folder).substringAfterLast(':')) },
                            onClick = { menu = false; model.removeFolder(folder) },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari lagu, artis, album") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            TABS.forEachIndexed { i, label ->
                Tab(selected = tab == i, onClick = { tab = i; group = null }, text = { Text(label) })
            }
        }

        if (model.scanning) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (groupKey != null && group == null && query.isBlank()) {
            val groups = remember(all, tab) { all.groupBy(groupKey).toList().sortedBy { it.first.lowercase() } }
            LazyColumn(Modifier.fillMaxSize()) {
                items(groups, key = { it.first }) { (name, list) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { group = name }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Artwork(list.first().uri, 160, RoundedCornerShape(10.dp), Modifier.size(52.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text("${list.size} lagu", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        } else {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (group?.let { "$it · " } ?: "") + "${visible.size} lagu",
                    color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { model.shuffleAll(visible) }, enabled = visible.isNotEmpty()) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Acak semua")
                }
            }
            if (visible.isEmpty() && !model.scanning) {
                Text(
                    if (all.isEmpty()) "Belum ada lagu. File AC3 sering tidak terbaca otomatis: " +
                        "tekan ikon folder di atas lalu pilih folder musik Anda."
                    else "Tidak ada lagu di sini.",
                    color = Muted, modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(visible) { i, track ->
                    TrackRow(track, model, active = model.state.current?.uri == track.uri) { model.play(visible, i) }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, model: PlayerViewModel, active: Boolean, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = { menu = true })
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(track.uri, 160, RoundedCornerShape(10.dp), Modifier.size(52.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                color = if (active) Accent else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${track.format} · ${track.artist}" +
                    if (track.durationMs > 0) " · ${timeText(track.durationMs)}" else "",
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted, fontSize = 12.sp,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Opsi lagu", tint = Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Putar berikutnya") }, onClick = { menu = false; model.playNext(track) })
                DropdownMenuItem(text = { Text("Tambah ke antrean") }, onClick = { menu = false; model.addToQueue(track) })
                DropdownMenuItem(
                    text = { Text(if (track.uri in model.favorites) "Hapus dari favorit" else "Jadikan favorit") },
                    onClick = { menu = false; model.toggleFavorite(track.uri) },
                )
            }
        }
    }
}
