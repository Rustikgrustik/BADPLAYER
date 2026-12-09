package com.example.chat.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Обложки из самого аудиофайла. Coil умеет читать отдельный адрес обложки альбома,
 * но встроенную картинку из тегов (ID3 и т.п.) достаёт только MediaMetadataRetriever.
 */
object ArtworkLoader {
    // Кэш на 16 МБ: ключ — адрес трека и размер.
    private val cache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    // Треки без обложки, чтобы не читать их файлы повторно.
    private val missing = ConcurrentHashMap<String, Boolean>()

    suspend fun load(context: Context, uriString: String, sizePx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val key = "$uriString@$sizePx"
            cache.get(key)?.let { return@withContext it }
            if (missing.containsKey(key)) return@withContext null

            val uri = Uri.parse(uriString)
            var bitmap: Bitmap? = null

            // На Android 10+ система сама отдаёт превью файла.
            if (Build.VERSION.SDK_INT >= 29) {
                bitmap = runCatching {
                    context.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
                }.getOrNull()
            }
            if (bitmap == null) bitmap = embeddedPicture(context, uri, sizePx)

            if (bitmap != null) cache.put(key, bitmap) else missing[key] = true
            bitmap
        }

    private fun embeddedPicture(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= sizePx) sample *= 2
            BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    /** Адрес самого аудиофайла, а не отдельной обложки альбома. */
    fun isTrackUri(uri: String): Boolean = uri.contains("/audio/media/")
}

@Composable
fun rememberArtwork(uri: String?, sizePx: Int): ImageBitmap? {
    val context = LocalContext.current
    val state = produceState<ImageBitmap?>(null, uri, sizePx) {
        value = uri?.let { ArtworkLoader.load(context, it, sizePx)?.asImageBitmap() }
    }
    return state.value
}
