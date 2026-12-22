package com.ac3amp.player.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File

private val AUDIO_EXT = setOf(
    "ac3", "eac3", "ec3", "dts", "thd", "mlp", "flac", "mp3", "m4a", "m4b", "aac",
    "ogg", "oga", "opus", "wav", "mka", "mkv", "mp4", "amr",
)

/** Dua sumber lagu: MediaStore (otomatis) dan folder pilihan pengguna (untuk AC3 yang tidak terindeks). */
class Library(private val context: Context) {
    private val resolver get() = context.contentResolver
    private val cacheFile = File(context.filesDir, "tags.json")

    fun scan(folders: Set<String>): List<Track> {
        val result = ArrayList<Track>()
        result.addAll(scanMediaStore())
        val known = result.map { it.fileName to it.size }.toHashSet()
        val cache = readCache()
        folders.forEach { folder ->
            scanTree(Uri.parse(folder), cache).forEach {
                if (known.add(it.fileName to it.size)) result.add(it)
            }
        }
        writeCache(cache)
        return result.sortedBy { it.title.lowercase() }
    }

    @Suppress("DEPRECATION")
    private fun scanMediaStore(): List<Track> {
        val out = ArrayList<Track>()
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
        )
        val where = "${MediaStore.Audio.Media.IS_RINGTONE}=0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION}=0 AND ${MediaStore.Audio.Media.IS_ALARM}=0"
        try {
            resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns, where, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                    out.add(
                        Track(
                            uri = uri.toString(),
                            fileName = name,
                            title = c.getString(2)?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.'),
                            artist = clean(c.getString(3), "Artis tidak dikenal"),
                            album = clean(c.getString(4), "Album tidak dikenal"),
                            folder = c.getString(8)?.substringBeforeLast('/')?.substringAfterLast('/') ?: "Perangkat",
                            durationMs = c.getLong(5),
                            size = c.getLong(6),
                            dateAdded = c.getLong(7),
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Izin ditolak: folder pilihan pengguna tetap bisa dipakai.
        }
        return out
    }

    private fun clean(value: String?, fallback: String) =
        if (value.isNullOrBlank() || value == "<unknown>") fallback else value

    private fun scanTree(tree: Uri, cache: JSONObject): List<Track> {
        val out = ArrayList<Track>()
        try {
            val pending = ArrayDeque<Pair<String, String>>()
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            pending.add(rootId to rootId.substringAfterLast(':').substringAfterLast('/').ifEmpty { "Folder" })
            val columns = arrayOf(
                Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
            )
            while (pending.isNotEmpty()) {
                val (dirId, dirName) = pending.removeFirst()
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId)
                resolver.query(children, columns, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val name = c.getString(1) ?: continue
                        if (c.getString(2) == Document.MIME_TYPE_DIR) {
                            pending.add(id to name)
                        } else if (name.substringAfterLast('.', "").lowercase() in AUDIO_EXT) {
                            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                            out.add(readTrack(uri, name, dirName, c.getLong(3), c.getLong(4) / 1000, cache))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Folder dihapus atau izin dicabut: lewati.
        }
        return out
    }

    /** Untuk satu file dari pemilih file atau "Buka dengan". */
    fun single(uri: Uri): Track {
        var name = uri.lastPathSegment ?: "Lagu"
        var size = 0L
        try {
            resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = c.getColumnIndex(OpenableColumns.SIZE)
                    if (n >= 0) name = c.getString(n) ?: name
                    if (s >= 0) size = c.getLong(s)
                }
            }
        } catch (_: Exception) {
        }
        return readTrack(uri, name, "File", size, 0, JSONObject())
    }

    private fun readTrack(uri: Uri, name: String, folder: String, size: Long, modified: Long, cache: JSONObject): Track {
        val key = "$uri|$size|$modified"
        var tags = cache.optJSONObject(key)
        if (tags == null) {
            tags = JSONObject()
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                fun put(k: String, code: Int) = retriever.extractMetadata(code)?.let { tags.put(k, it) }
                put("t", MediaMetadataRetriever.METADATA_KEY_TITLE)
                put("a", MediaMetadataRetriever.METADATA_KEY_ARTIST)
                put("l", MediaMetadataRetriever.METADATA_KEY_ALBUM)
                put("d", MediaMetadataRetriever.METADATA_KEY_DURATION)
            } catch (_: Exception) {
                // HP tanpa decoder AC3 bisa gagal membaca tag: pakai nama file.
            } finally {
                retriever.release()
            }
            cache.put(key, tags)
        }
        return Track(
            uri = uri.toString(),
            fileName = name,
            title = tags.optString("t").ifBlank { name.substringBeforeLast('.') },
            artist = tags.optString("a").ifBlank { "Artis tidak dikenal" },
            album = tags.optString("l").ifBlank { folder },
            folder = folder,
            durationMs = tags.optString("d").toLongOrNull() ?: 0,
            size = size,
            dateAdded = modified,
        )
    }

    private fun readCache(): JSONObject = try {
        JSONObject(cacheFile.readText())
    } catch (_: Exception) {
        JSONObject()
    }

    private fun writeCache(cache: JSONObject) {
        try {
            cacheFile.writeText(cache.toString())
        } catch (_: Exception) {
        }
    }
}
