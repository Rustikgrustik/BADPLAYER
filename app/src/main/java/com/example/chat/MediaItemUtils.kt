package com.example.chat

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.ByteArrayOutputStream

/** Достаёт title/artist/album/cover из ID3/метаданных и создаёт Media3 MediaItem. */
fun readMediaItem(ctx: Context, uri: Uri): MediaItem {
    val fallbackTitle = cleanName(queryDisplayName(ctx.contentResolver, uri, ctx.getString(com.example.chat.R.string.track)))
    var title = fallbackTitle
    var artist: String? = null
    var album: String? = null
    var artwork: ByteArray? = null

    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(ctx, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            ?.trim()?.takeIf { it.isNotEmpty() }?.let { title = it }
        artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            ?.trim()?.takeIf { it.isNotEmpty() }
            ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?.trim()?.takeIf { it.isNotEmpty() }
        album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            ?.trim()?.takeIf { it.isNotEmpty() }
        artwork = retriever.embeddedPicture?.let { prepareArtwork(it) }
    } catch (_: Exception) {
        // Без тегов — имя файла.
    } finally {
        try { retriever.release() } catch (_: Exception) {}
    }

    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .apply {
            artist?.let { setArtist(it) }
            album?.let { setAlbumTitle(it) }
            artwork?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
        }
        .build()

    return MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri.toString())
        .setMediaMetadata(metadata)
        .build()
}

fun prepareArtwork(raw: ByteArray): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2

    val bitmap = try {
        BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Throwable) { null } ?: return null

    return try {
        val maxSide = 512
        val scaled = if (bitmap.width > maxSide || bitmap.height > maxSide) {
            val ratio = minOf(maxSide.toFloat() / bitmap.width, maxSide.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1), (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
        } else bitmap

        try {
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                out.toByteArray().takeIf { it.isNotEmpty() }
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    } catch (_: Throwable) { null } finally {
        bitmap.recycle()
    }
}

fun queryDisplayName(resolver: ContentResolver, uri: Uri, fallback: String = "Трек"): String {
    try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0) {
                    val value = cursor.getString(column)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
    } catch (_: Exception) {}
    return uri.lastPathSegment ?: fallback
}

fun cleanName(name: String): String {
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(0, dot) else name
}
