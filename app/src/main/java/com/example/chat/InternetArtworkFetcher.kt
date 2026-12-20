package com.example.chat

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Обложки из интернета для треков, у которых нет встроенной картинки.
 * Сначала ищем на Deezer, затем в iTunes. Скачанные обложки лежат в filesDir,
 * поэтому повторно не скачиваются.
 */
class InternetArtworkFetcher(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newFixedThreadPool(3)
    private val attempted = ConcurrentHashMap.newKeySet<String>()

    init {
        directory(appContext)
    }

    fun fetch(track: Track, onLoaded: (String) -> Unit) {
        if (!track.artworkUri.isNullOrBlank()) return
        if (!isSuitable(track)) return
        val key = cacheKey(track)
        if (key.isBlank() || !attempted.add(key)) return
        android.util.Log.d("BADPLAYER", "art fetch: ${track.artist} / ${track.name}")

        executor.execute {
            try {
                val existing = cachedUri(appContext, track)
                if (existing != null) {
                    onLoaded(existing)
                    return@execute
                }
                if (negativeMarker(appContext, key).exists()) return@execute

                val imageUrl = findImageUrl(track)
                if (imageUrl.isNullOrBlank()) {
                    markNone(appContext, key)
                    return@execute
                }
                val raw = download(imageUrl) ?: return@execute
                val prepared = prepareArtwork(raw)
                if (prepared == null) {
                    markNone(appContext, key)
                    return@execute
                }
                val target = fileFor(appContext, key)
                val temp = File(target.parentFile, target.name + ".part")
                FileOutputStream(temp).use { it.write(prepared) }
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return@execute
                }
                onLoaded(Uri.fromFile(target).toString())
            } catch (_: Exception) {
                // Сеть/сервер недоступны — не ставим отрицательную метку, попробуем позже.
            }
        }
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    companion object {
        private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

        fun cachedUri(context: Context, track: Track): String? {
            val key = cacheKey(track)
            if (key.isBlank()) return null
            val file = fileFor(context.applicationContext, key)
            return if (file.isFile && file.length() > 0L) Uri.fromFile(file).toString() else null
        }

        private fun directory(context: Context): File =
            File(context.filesDir, "internet_artwork").apply { mkdirs() }

        private fun fileFor(context: Context, key: String): File =
            File(directory(context), "$key.jpg")

        private fun negativeMarker(context: Context, key: String): File =
            File(directory(context), "$key.none")

        private fun markNone(context: Context, key: String) {
            try {
                File(directory(context), "$key.none").writeText("1")
            } catch (_: Exception) {}
        }

        private fun cacheKey(track: Track): String {
            val artist = normalizeArtistName(track.artist)
            val title = normalizeArtistName(track.name)
            if (title.isBlank()) return ""
            return sha1("$artist|$title")
        }

        private fun sha1(value: String): String {
            val bytes = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private fun isSuitable(track: Track): Boolean {
            val title = repairMojibake(track.name).trim()
            if (title.length < 2) return false
            val normalized = normalizeArtistName(title)
            if (normalized.isBlank()) return false
            if (normalized.matches(Regex("track \\d+"))) return false
            if (normalized in setOf(
                    "notification", "ringtone", "звонок", "уведомление",
                    "audio", "untitled", "без названия"
                )
            ) return false
            return true
        }

        private fun findImageUrl(track: Track): String? {
            val artist = repairMojibake(track.artist).trim()
            val title = repairMojibake(track.name).trim()
            val knownArtist = !isUnknownArtist(artist)
            val query = if (knownArtist) "$artist $title" else title

            deezerCover(query, artist, title, knownArtist)?.let { return it }
            itunesCover(query, artist, title, knownArtist)?.let { return it }
            return null
        }

        private fun deezerCover(query: String, artist: String, title: String, knownArtist: Boolean): String? {
            val url = "https://api.deezer.com/search?q=" + encode(query) + "&limit=15"
            val root = getJson(url) ?: return null
            val data = root.optJSONArray("data") ?: return null
            var bestScore = 0
            var bestCover: String? = null
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val foundTitle = item.optString("title")
                val foundArtist = item.optJSONObject("artist")?.optString("name").orEmpty()
                val album = item.optJSONObject("album") ?: continue
                val cover = album.optString("cover_xl").ifBlank { album.optString("cover_big") }
                if (cover.isBlank()) continue

                val titleScore = titleMatch(title, foundTitle)
                if (titleScore == 0) continue
                val score = if (knownArtist) {
                    val artistScore = artistMatch(artist, foundArtist)
                    if (artistScore == 0) continue
                    titleScore * 2 + artistScore
                } else {
                    if (titleScore < 60) continue
                    titleScore
                }
                if (score > bestScore) {
                    bestScore = score
                    bestCover = cover
                }
            }
            return bestCover
        }

        private fun itunesCover(query: String, artist: String, title: String, knownArtist: Boolean): String? {
            val url = "https://itunes.apple.com/search?term=" + encode(query) + "&media=music&entity=song&limit=15"
            val root = getJson(url) ?: return null
            val results = root.optJSONArray("results") ?: return null
            var bestScore = 0
            var bestCover: String? = null
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val foundTitle = item.optString("trackName")
                val foundArtist = item.optString("artistName")
                val artwork = item.optString("artworkUrl100")
                if (artwork.isBlank()) continue

                val titleScore = titleMatch(title, foundTitle)
                if (titleScore == 0) continue
                val score = if (knownArtist) {
                    val artistScore = artistMatch(artist, foundArtist)
                    if (artistScore == 0) continue
                    titleScore * 2 + artistScore
                } else {
                    if (titleScore < 60) continue
                    titleScore
                }
                if (score > bestScore) {
                    bestScore = score
                    bestCover = upscaleItunes(artwork)
                }
            }
            return bestCover
        }

        private fun titleMatch(want: String, found: String): Int {
            val variantsWant = linkedSetOf(normalizeArtistName(want), normalizeArtistName(coreTitle(want)))
            val variantsFound = linkedSetOf(normalizeArtistName(found), normalizeArtistName(coreTitle(found)))
            var best = 0
            for (a in variantsWant) {
                if (a.isBlank()) continue
                for (b in variantsFound) {
                    if (b.isBlank()) continue
                    val score = when {
                        a == b -> 60
                        a.contains(b) || b.contains(a) -> 30
                        else -> 0
                    }
                    if (score > best) best = score
                }
            }
            return best
        }

        private fun artistMatch(want: String, found: String): Int {
            val variantsWant = linkedSetOf(
                normalizeArtistName(want),
                normalizeArtistName(primaryArtistName(want))
            )
            val variantsFound = linkedSetOf(
                normalizeArtistName(found),
                normalizeArtistName(primaryArtistName(found))
            )
            var best = 0
            for (a in variantsWant) {
                if (a.isBlank()) continue
                for (b in variantsFound) {
                    if (b.isBlank()) continue
                    val score = when {
                        a == b -> 60
                        a.contains(b) || b.contains(a) -> 30
                        else -> 0
                    }
                    if (score > best) best = score
                }
            }
            return best
        }

        private fun coreTitle(title: String): String {
            val cleaned = repairMojibake(title)
                .replace(Regex("\\[[^\\]]*]"), " ")
                .replace(
                    Regex(
                        "\\([^)]*(?:mp3|official|video|audio|live|remix|remaster|prod\\.?|lyrics?)[^)]*\\)",
                        RegexOption.IGNORE_CASE
                    ),
                    " "
                )
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned.ifBlank { title }
        }

        private fun upscaleItunes(url: String): String =
            url.replace(Regex("/\\d+x\\d+bb\\.(jpg|png)$", RegexOption.IGNORE_CASE), "/600x600bb.$1")

        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8")

        private fun getJson(urlString: String): JSONObject? {
            val text = httpGet(urlString, 10_000, 15_000) ?: return null
            return try {
                JSONObject(text)
            } catch (_: Exception) {
                null
            }
        }

        private fun download(urlString: String): ByteArray? {
            val connection = URL(urlString).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "BADPLAYER/1.1 (Android local music player)")
            connection.setRequestProperty("Accept", "image/*")
            try {
                val code = connection.responseCode
                if (code != 200) return null
                val declared = connection.contentLengthLong
                if (declared > MAX_IMAGE_BYTES) return null
                val output = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_IMAGE_BYTES) return null
                        output.write(buffer, 0, read)
                    }
                }
                return output.toByteArray().takeIf { it.isNotEmpty() }
            } finally {
                connection.disconnect()
            }
        }

        private fun httpGet(urlString: String, connectTimeout: Int, readTimeout: Int): String? {
            val connection = URL(urlString).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeout
            connection.readTimeout = readTimeout
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "BADPLAYER/1.1 (Android local music player)")
            connection.setRequestProperty("Accept", "application/json")
            try {
                val code = connection.responseCode
                if (code != 200) return null
                return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }
}
