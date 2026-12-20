package com.example.chat

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.chat.settings.SettingsStore
import com.example.chat.transfer.TransferManager
import com.example.chat.ui.*
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private var controller: MediaController? by mutableStateOf(null)
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private var artists: List<ArtistItem> by mutableStateOf(emptyList())
    private var allTracks: List<Track> by mutableStateOf(emptyList())
    private var tracks: List<Track> by mutableStateOf(emptyList())
    private var favoriteTracks: List<Track> by mutableStateOf(emptyList())
    private var nowPlaying: NowPlaying? by mutableStateOf(null)
    private var positionMs: Long by mutableLongStateOf(0L)
    private var durationMs: Long by mutableLongStateOf(0L)
    private var shuffle: Boolean by mutableStateOf(false)
    private var repeatMode: Int by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    private var favoriteUri: String? by mutableStateOf<String?>(null)
    private var artistLanguages: Map<String, TrackLanguage> by mutableStateOf(emptyMap())
    private val artistLookupAttempted = mutableSetOf<String>()
    private val artistLookupLock = Any()
    private var artworkFetcher: InternetArtworkFetcher? = null
    private val metadataCache = mutableMapOf<String, MediaMetadata>()
    private var playRequestId = 0

    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioPermissionRequested = false

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateNowPlaying(player)
        }
    }

    private val positionTicker = object : Runnable {
        override fun run() {
            controller?.let { updateNowPlaying(it); positionMs = it.currentPosition.coerceAtLeast(0); durationMs = it.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0L }
            mainHandler.postDelayed(this, 500)
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val audioPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        audioPermissionRequested = false
        if (granted) refreshLibrary() else artists = emptyList()
    }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (!uris.isNullOrEmpty()) addTracks(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsStore.init(this) // вызвать один раз до setContent
        com.example.chat.secret.SecretStore.init(this)
        artistLanguages = OnlineArtistLanguage.loadCached(this)
        artworkFetcher = InternetArtworkFetcher(this)

        setContent {
            AppTheme {
                LaunchedEffect(SettingsStore.frameRate) {
                    applyFrameRate(SettingsStore.frameRate)
                }

                val configuration = LocalConfiguration.current
                LaunchedEffect(SettingsStore.language, configuration) {
                    applyLanguageFilter()
                }

                val sheetState = rememberPlayerSheetState()
                var bottomBarHeightPx by remember { mutableIntStateOf(0) }
                val density = LocalDensity.current
                val bottomBarInset = with(density) { bottomBarHeightPx.toDp() }
                // Без нижней панели шторка должна стоять над системной полосой жестов.
                val navBarsBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
                val sheetBottomInset = if (SettingsStore.showBottomBar) bottomBarInset else navBarsBottom
                val playAndOpen: (List<Track>, Int) -> Unit = { list, index ->
                    playTracks(list, index)
                    sheetState.expand()
                }

                Box(Modifier.fillMaxSize()) {
                    MusicNavHost(
                        artists = artists,
                        tracks = tracks,
                        nowPlaying = nowPlaying,
                        onShuffle = { onShuffle() },
                        onPlayPause = { onPlayPause() },
                        onPlayTracks = playAndOpen,
                        favoriteTracks = favoriteTracks,
                        onBottomBarHeightChanged = { bottomBarHeightPx = it }
                    )

                    val current = nowPlaying
                    if (current != null) {
                        PlayerSheet(
                            collapsedContent = {
                                GlassMiniPlayer(
                                    title = current.title,
                                    artist = current.artist,
                                    isPlaying = current.isPlaying,
                                    artwork = {
                                        Avatar(
                                            size = 52.dp,
                                            artworkUri = current.artworkUri,
                                            artworkData = current.artworkData,
                                            name = current.artist
                                        )
                                    },
                                    onPlayPause = { onPlayPause() },
                                    onPrev = { onPrev() },
                                    onNext = { onNext() }
                                )
                            },
                            expandedHeader = {
                                PlayerSheetTopBar(
                                    onClose = { sheetState.collapse() },
                                    onAddFiles = { openFilePicker() },
                                    tracks = tracks,
                                    onPlayTracks = playAndOpen
                                )
                            },
                            expandedContent = {
                                PlayerContent(
                                    nowPlaying = current,
                                    controller = controller,
                                    positionMs = positionMs,
                                    durationMs = durationMs,
                                    shuffle = shuffle,
                                    repeatMode = repeatMode,
                                    onShuffle = { onShuffle() },
                                    onPlayPause = { onPlayPause() },
                                    onPrev = { onPrev() },
                                    onNext = { onNext() },
                                    onSeek = { ms -> onSeek(ms) },
                                    onRepeat = { onRepeat() },
                                    onAddFiles = { openFilePicker() },
                                    favorite = favoriteUri != null,
                                    onFavorite = { toggleFavorite() }
                                )
                            },
                            collapsedBottomInset = sheetBottomInset,
                            state = sheetState
                        )
                    }

                    val incoming = TransferManager.pendingIncoming
                    if (incoming != null) {
                        IncomingTransferDialog(incoming)
                    }
                }
            }
        }

        TransferManager.start(this) { refreshLibrary() }
        connectPlayer()
        askNotificationPermission()
        askAudioPermission()
    }

    private fun applyFrameRate(fps: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.attributes.preferredRefreshRate = fps.toFloat()
            getWindowManager().updateViewLayout(window.decorView, window.attributes)
        }
    }

    override fun onStart() {
        super.onStart()
        mainHandler.removeCallbacks(positionTicker)
        mainHandler.post(positionTicker)
    }

    override fun onStop() {
        mainHandler.removeCallbacks(positionTicker)
        super.onStop()
    }

    override fun onDestroy() {
        TransferManager.stop()
        mainHandler.removeCallbacksAndMessages(null)
        artworkFetcher?.shutdown()
        artworkFetcher = null
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }

    private fun connectPlayer() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (!isDestroyed) {
                try {
                    val connected = future.get()
                    controller = connected
                    connected.addListener(playerListener)
                    shuffle = connected.shuffleModeEnabled
                    repeatMode = connected.repeatMode
                    updateNowPlaying(connected)
                } catch (e: Exception) {
                    Toast.makeText(this, getString(R.string.connect_error), Toast.LENGTH_SHORT).show()
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun askAudioPermission() {
        // На старых Android приём треков пишет в общую папку Music/BADPLAYER.
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            if (!audioPermissionRequested) {
                audioPermissionRequested = true
                audioPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            return
        }
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            refreshLibrary()
        } else if (!audioPermissionRequested) {
            audioPermissionRequested = true
            audioPermissionLauncher.launch(permission)
        }
    }

    private fun refreshLibrary() {
        thread(name = "load-media-store") {
            val loadedTracks = loadTracks(this).map { track ->
                // MediaStore иногда отдаёт битый адрес обложки альбома — проверяем,
                // иначе картинка не появится и интернет-обложка не загрузится.
                val validArtwork = track.artworkUri?.takeIf { artworkReadable(it) }
                if (validArtwork == null) {
                    track.copy(artworkUri = InternetArtworkFetcher.cachedUri(this, track))
                } else {
                    track.copy(artworkUri = validArtwork)
                }
            }
            runOnUiThread {
                allTracks = loadedTracks
                applyLanguageFilter()
            }
        }
    }

    private fun artworkReadable(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).isFile } == true
        }
        if (!uriString.contains("/albumart/")) return true
        return try {
            contentResolver.openInputStream(uri)?.use { it.read() } != null
        } catch (_: Exception) {
            false
        }
    }

    /** Показывает только треки, подходящие под язык интерфейса. */
    private fun applyLanguageFilter() {
        val language = effectiveLanguage()
        val visibleTracks = allTracks.filter { isTrackVisibleForLanguage(it, language, artistLanguages) }
        tracks = visibleTracks
        artists = visibleTracks
            .groupBy { it.artist.ifBlank { "<unknown>" } }
            .map { (name, list) -> ArtistItem(name = name, songCount = list.size, artworkUri = list.firstNotNullOfOrNull { it.artworkUri } ?: list.firstOrNull { it.url.isNotBlank() }?.url) }
            .sortedBy { it.name.lowercase() }
        refreshFavorites()
        if (language == "ru" || language == "uk") {
            requestArtistLanguages()
            requestArtwork(visibleTracks)
        }
    }

    private fun effectiveLanguage(): String = when (val selected = SettingsStore.language) {
        "system" -> ConfigurationCompat.getLocales(resources.configuration).get(0)?.language
            ?: Locale.getDefault().language
        "ru-XC" -> "ru"
        else -> selected
    }

    /** Дозапрашивает у Wikidata страну/язык исполнителей, которых нет в кэше. */
    private fun requestArtistLanguages() {
        val pending = LinkedHashMap<String, String>()
        for (track in allTracks) {
            val rawArtist = track.artist
            if (isUnknownArtist(rawArtist)) continue
            val variants = listOf(repairMojibake(rawArtist).trim(), primaryArtistName(rawArtist).trim())
                .filter { it.isNotBlank() }
                .distinctBy { normalizeArtistName(it) }
            for (name in variants) {
                if (detectTextLanguage(name) != TrackLanguage.NEUTRAL) continue
                val key = normalizeArtistName(name)
                if (key.isBlank()) continue
                val cachedLanguage = artistLanguages[key]
                if (cachedLanguage != null && cachedLanguage != TrackLanguage.NEUTRAL) continue
                if (cachedLanguage == TrackLanguage.NEUTRAL &&
                    OnlineArtistLanguage.isDeezerTried(this, key)
                ) continue
                pending.putIfAbsent(key, name)
            }
        }
        if (pending.isEmpty()) return

        val fresh = synchronized(artistLookupLock) {
            pending.entries.filter { it.key !in artistLookupAttempted }.also { entries ->
                entries.forEach { artistLookupAttempted.add(it.key) }
            }
        }
        if (fresh.isEmpty()) return
        val names = fresh.map { it.value }
        thread(name = "artist-language-lookup") {
            val resolved = try {
                OnlineArtistLanguage.lookupAndCache(this, names)
            } catch (_: Exception) {
                emptyMap()
            }
            val deezerResult = try {
                OnlineArtistLanguage.lookupViaDeezer(this, names)
            } catch (_: Exception) {
                emptyMap()
            }
            val merged = resolved + deezerResult
            if (merged.isEmpty()) return@thread
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                artistLanguages = artistLanguages + merged
                applyLanguageFilter()
            }
        }
    }

    /** Догружает обложки для видимых треков без картинки. */
    private fun requestArtwork(tracksToLoad: List<Track>) {
        val fetcher = artworkFetcher ?: return
        android.util.Log.d("BADPLAYER", "requestArtwork: ${tracksToLoad.size}, missing=${tracksToLoad.count { it.artworkUri.isNullOrBlank() }}")
        for (track in tracksToLoad) {
            if (!track.artworkUri.isNullOrBlank()) continue
            fetcher.fetch(track) { artworkUri ->
                runOnUiThread {
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    if (allTracks.none { it.url == track.url && it.artworkUri.isNullOrBlank() }) {
                        return@runOnUiThread
                    }
                    allTracks = allTracks.map {
                        if (it.url == track.url && it.artworkUri.isNullOrBlank()) {
                            it.copy(artworkUri = artworkUri)
                        } else {
                            it
                        }
                    }
                    applyLanguageFilter()
                }
            }
        }
    }

    private fun openFilePicker() {
        try { filePicker.launch(arrayOf("audio/*")) } catch (_: Exception) {}
    }

    private fun addTracks(uris: List<Uri>) {
        val current = controller ?: return
        if (!current.isConnected) return
        for (uri in uris) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
        }
        thread(name = "track-metadata") {
            val loaded = uris.map { readMediaItem(this, it) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val player = controller ?: return@runOnUiThread
                if (!player.isConnected) return@runOnUiThread
                loaded.forEach { metadataCache[it.mediaId] = it.mediaMetadata }
                val wasEmpty = player.mediaItemCount == 0
                player.addMediaItems(loaded)
                if (wasEmpty) { player.prepare(); player.play() }
            }
        }
    }

    private fun playTracks(selected: List<Track>, startIndex: Int) {
        if (selected.isEmpty()) return
        val player = controller ?: return
        if (!player.isConnected) return
        val index = startIndex.coerceIn(0, selected.lastIndex)
        val requestId = ++playRequestId
        thread(name = "play-tracks") {
            val loaded = selected.map { readMediaItem(this, Uri.parse(it.url)) }
            runOnUiThread {
                if (isDestroyed || requestId != playRequestId) return@runOnUiThread
                val current = controller ?: return@runOnUiThread
                if (!current.isConnected) return@runOnUiThread
                metadataCache.clear()
                loaded.forEach { metadataCache[it.mediaId] = it.mediaMetadata }
                current.setMediaItems(loaded, index, 0L)
                current.prepare()
                current.play()
            }
        }
    }

    private fun onShuffle() {
        val player = controller ?: return
        val enabled = !player.shuffleModeEnabled
        player.setShuffleModeEnabled(enabled)
        shuffle = enabled
        if (player.mediaItemCount > 0) {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    private fun onPrev() {
        val player = controller ?: return
        if (player.mediaItemCount == 0) return
        player.seekToPrevious()
    }

    private fun onNext() {
        val player = controller ?: return
        if (player.mediaItemCount == 0) return
        player.seekToNextMediaItem()
    }

    private fun onSeek(ms: Long) {
        val player = controller ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        player.seekTo(ms.coerceIn(0, duration))
    }

    private fun refreshFavorites() {
        val prefs = getSharedPreferences("favorites", MODE_PRIVATE)
        favoriteTracks = tracks.filter { prefs.contains("fav_" + it.url) }
    }

    private fun onRepeat() {
        val player = controller ?: return
        val next = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        player.setRepeatMode(next)
        repeatMode = next
    }

    private fun toggleFavorite() {
        val uri = controller?.currentMediaItem?.mediaId ?: return
        val prefs = getSharedPreferences("favorites", MODE_PRIVATE)
        val key = "fav_$uri"
        val wasFavorite = prefs.getString(key, null) != null
        if (wasFavorite) prefs.edit().remove(key).apply() else prefs.edit().putString(key, "1").apply()
        favoriteUri = if (wasFavorite) null else uri
        refreshFavorites()
    }

    private fun onPlayPause() {
        val player = controller ?: return
        if (player.mediaItemCount == 0) { openFilePicker(); return }
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) player.prepare()
            player.play()
        }
    }


    private fun updateNowPlaying(player: Player) {
        val item = player.currentMediaItem
        if (item == null) {
            nowPlaying = null
            positionMs = 0L
            durationMs = 0L
            repeatMode = player.repeatMode
            return
        }
        val md = metadataCache[item.mediaId]
        val track = allTracks.firstOrNull { it.url == item.mediaId }
        nowPlaying = NowPlaying(
            title = md?.title?.toString()?.takeIf { it.isNotBlank() }
                ?: track?.name?.takeIf { it.isNotBlank() }
                ?: getString(R.string.no_track),
            artist = md?.artist?.toString()?.takeIf { it.isNotBlank() }
                ?: track?.artist
                ?: "",
            isPlaying = player.isPlaying,
            artworkUri = md?.artworkUri?.toString()?.takeIf { it.isNotBlank() }
                ?: track?.artworkUri
                ?: track?.url,
            artworkData = md?.artworkData,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            error = player.playerError?.message
        )
        repeatMode = player.repeatMode
        favoriteUri = getSharedPreferences("favorites", MODE_PRIVATE).getString("fav_${item.mediaId}", null)
        refreshFavorites()
        durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        positionMs = player.currentPosition.coerceAtLeast(0)
    }
}
