package com.example.chat

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.webkit.JavascriptInterface
import org.json.JSONArray
import org.json.JSONObject

/** Медиатека устройства. В нативном Compose-режиме используется напрямую; @JavascriptInterface оставлен как запасной путь. */
class LibraryBridge(private val ctx: Context) {

    @JavascriptInterface
    fun tracks(): String {
        val arr = JSONArray()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, sort
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val displayNameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val albumId = if (albumIdCol >= 0 && !c.isNull(albumIdCol)) c.getLong(albumIdCol) else -1L
                    val artworkUri = if (albumId > 0) {
                        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                    } else ""

                    arr.put(JSONObject().apply {
                        put("name", c.getString(titleCol) ?: "Без названия")
                        put("artist", c.getString(artistCol) ?: "Неизвестный исполнитель")
                        put("album", if (albumCol >= 0) c.getString(albumCol) ?: "" else "")
                        put("albumId", albumId)
                        put("duration", c.getLong(durCol) / 1000)
                        put("addedDate", if (dateAddedCol >= 0 && !c.isNull(dateAddedCol)) c.getLong(dateAddedCol) else 0L)
                        put("url", ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString())
                        put("artworkUri", artworkUri)
                        put("fileName", if (displayNameCol >= 0) c.getString(displayNameCol) ?: "" else "")
                    })
                }
            }
        } catch (_: Exception) {
            // Нет разрешения или ошибка MediaStore — пустой список, UI покажет fallback.
        }
        Log.d("BADPLAYER", "AndroidLibrary.tracks -> ${arr.length()}")
        return arr.toString()
    }
}

data class Track(
    val name: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val url: String,
    val artworkUri: String?,
    val addedDate: Long = 0L,
    val fileName: String = ""
)

fun loadTracks(ctx: Context): List<Track> {
    val json = JSONArray(LibraryBridge(ctx).tracks())
    return buildList {
        for (i in 0 until json.length()) {
            val o = json.optJSONObject(i) ?: continue
            add(
                Track(
                    name = o.optString("name", "Без названия"),
                    artist = o.optString("artist", "Неизвестный исполнитель").ifBlank { "Неизвестный исполнитель" },
                    album = o.optString("album", ""),
                    duration = o.optLong("duration", 0L),
                    url = o.optString("url", ""),
                    artworkUri = o.optString("artworkUri", "").takeIf { it.isNotBlank() },
                    addedDate = o.optLong("addedDate", 0L),
                    fileName = o.optString("fileName", "")
                )
            )
        }
    }
}
