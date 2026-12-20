package com.example.chat.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.chat.R
import com.example.chat.Track
import com.example.chat.settings.SettingsStore

@Composable
fun MusicNavHost(
    artists: List<ArtistItem>,
    tracks: List<Track>,
    nowPlaying: NowPlaying?,
    onShuffle: () -> Unit,
    onPlayPause: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    favoriteTracks: List<Track> = emptyList(),
    onBottomBarHeightChanged: (Int) -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = (currentRoute == null || currentRoute == "artists") && SettingsStore.showBottomBar
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var trackToSend by remember { mutableStateOf<Track?>(null) }
    val onTrackLongClick: (Track) -> Unit = { track -> trackToSend = track }

    LaunchedEffect(showBottomBar) {
        if (!showBottomBar) onBottomBarHeightChanged(0)
    }

    val albums = remember(tracks) {
        tracks
            .filter { it.album.isNotBlank() }
            .groupBy { it.album }
            .map { (name, list) ->
                val artist = list
                    .map { it.artist }
                    .filter { it.isNotBlank() }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key ?: ""
                AlbumItem(
                    name = name,
                    artist = artist,
                    songCount = list.size,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .then(if (SettingsStore.showBottomBar) Modifier else Modifier.navigationBarsPadding())
    ) {
        Box(Modifier.weight(1f)) {
            NavHost(navController = navController, startDestination = "artists") {
                composable("artists") {
                    ArtistsScreen(
                        artists = artists,
                        albums = albums,
                        nowPlaying = nowPlaying,
                        selectedTab = selectedTab,
                        onArtistClick = { artist -> navController.navigate("artist/${Uri.encode(artist.name)}") },
                        onArtistPlay = { artist ->
                            val artistTracks = tracksByArtist(tracks, artist.name)
                            if (artistTracks.isNotEmpty()) onPlayTracks(artistTracks, 0)
                        },
                        onAlbumClick = { album -> navController.navigate("album/${Uri.encode(album.name)}") },
                        onShuffle = onShuffle,
                        onPlayPause = onPlayPause,
                        onBrowserClick = { launchLadybird(context) },
                        onFavoritesClick = { navController.navigate("favorites") },
                        onTabSelected = { selectedTab = it },
                        onAllTracksClick = { navController.navigate("all_tracks") },
                        onSettingsClick = { navController.navigate("settings") }
                    )
                }

                composable(
                    route = "artist/{name}",
                    arguments = listOf(navArgument("name") { type = NavType.StringType })
                ) { entry ->
                    val name = Uri.decode(entry.arguments?.getString("name") ?: "")
                    val artistTracks = tracksByArtist(tracks, name)
                    TrackListScreen(
                        title = if (name.isBlank() || name.equals("<unknown>", ignoreCase = true)) stringResource(R.string.unknown_artist) else name,
                        subtitle = if (artistTracks.isEmpty()) null else "${artistTracks.size} ${songWord(artistTracks.size)}",
                        tracks = artistTracks,
                        onTrackClick = { list, index -> onPlayTracks(list, index) },
                        onBack = { navController.popBackStack() },
                        onTrackLongClick = onTrackLongClick
                    )
                }

                composable(
                    route = "album/{name}",
                    arguments = listOf(navArgument("name") { type = NavType.StringType })
                ) { entry ->
                    val name = Uri.decode(entry.arguments?.getString("name") ?: "")
                    val albumTracks = tracks.filter { it.album == name }.sortedBy { it.name.lowercase() }
                    TrackListScreen(
                        title = name,
                        subtitle = albumTracks.firstOrNull()?.artist?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) },
                        tracks = albumTracks,
                        onTrackClick = { list, index -> onPlayTracks(list, index) },
                        onBack = { navController.popBackStack() },
                        showArtistInRows = true,
                        onTrackLongClick = onTrackLongClick
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onTransferClick = { navController.navigate("transfer") }
                    )
                }

                composable("transfer") {
                    TransferScreen(tracks = tracks, onBack = { navController.popBackStack() })
                }

                composable("all_tracks") {
                    AllTracksScreen(
                        tracks = tracks,
                        onPlayTracks = { list, index -> onPlayTracks(list, index) },
                        onBack = { navController.popBackStack() },
                        onTrackLongClick = onTrackLongClick
                    )
                }

                composable("favorites") {
                    TrackListScreen(
                        title = stringResource(R.string.favorites),
                        tracks = favoriteTracks,
                        onTrackClick = { list, index -> onPlayTracks(list, index) },
                        onBack = { navController.popBackStack() },
                        subtitle = null,
                        showArtistInRows = true,
                        onTrackLongClick = onTrackLongClick
                    )
                }
            }
        }

        // Место под свёрнутую шапку шторки: контент экранов не уходит под неё.
        if (nowPlaying != null) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(PlayerSheetHeaderHeight)
                    .background(Color.Black)
            )
        }

        if (showBottomBar) {
            HomeNavBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                onSettingsClick = { navController.navigate("settings") },
                onAllTracksClick = { navController.navigate("all_tracks") },
                modifier = Modifier.onSizeChanged { onBottomBarHeightChanged(it.height) }
            )
        }
    }

    trackToSend?.let { track ->
        SendTrackDialog(track = track, onDismiss = { trackToSend = null })
    }
}

private fun launchLadybird(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        Toast.makeText(
            context,
            context.getString(R.string.ladybird_requires_android_11),
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val intent = Intent()
        .setClassName(context.packageName, "org.serenityos.ladybird.LadybirdActivity")
        .putExtra("org.serenityos.ladybird.extra.FROM_PLAYER", true)
    context.startActivity(intent)
}

private fun tracksByArtist(tracks: List<Track>, name: String): List<Track> =
    tracks.filter { it.artist.ifBlank { "<unknown>" } == name }
