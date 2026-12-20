package com.example.chat.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.chat.R
import com.example.chat.isUnknownArtist
import com.example.chat.repairMojibake
import com.example.chat.settings.SettingsStore

private val GlassPurpleTop = Color(0xCC7A3CFF)
private val GlassPurpleBottom = Color(0xB35A1FD6)
private val GlassBorder = Color(0x59FFFFFF)
private val GlassButton = Color(0x33FFFFFF)
private val GlassIcon = Color(0xFFF5EEFF)

data class ArtistItem(val name: String, val songCount: Int, val artworkUri: String? = null)

data class NowPlaying(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val artworkUri: String? = null,
    val artworkData: ByteArray? = null,
    val buffering: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistsScreen(
    artists: List<ArtistItem>,
    albums: List<AlbumItem>,
    nowPlaying: NowPlaying?,
    selectedTab: Int,
    onArtistClick: (ArtistItem) -> Unit,
    onArtistPlay: (ArtistItem) -> Unit = {},
    onAlbumClick: (AlbumItem) -> Unit,
    onShuffle: () -> Unit,
    onPlayPause: () -> Unit,
    onFavoritesClick: () -> Unit = {},
    onBrowserClick: () -> Unit = {},
    onTabSelected: (Int) -> Unit = {},
    onAllTracksClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    var showSecretFeature by remember { mutableStateOf(false) }
    var resumeMusicAfterSecret by remember { mutableStateOf(false) }
    var showNavMenu by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showSecretChat by remember { mutableStateOf(false) }
    val isUkrainian = currentLanguageCode() == "uk"

    AppBackground(
        coverUri = nowPlaying?.artworkUri,
        coverData = nowPlaying?.artworkData
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Box(Modifier.fillMaxWidth()) {
                BrandHeader(
                    onClick = if (isUkrainian) {
                        {
                            if (nowPlaying?.isPlaying == true) {
                                resumeMusicAfterSecret = true
                                onPlayPause()
                            }
                            showSecretFeature = true
                        }
                    } else null
                )
                // Если нижняя панель скрыта, оставляем компактный доступ к разделам.
                if (!SettingsStore.showBottomBar) {
                    Box(Modifier.align(Alignment.CenterEnd)) {
                        IconButton(onClick = { showNavMenu = true }) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.more),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        DropdownMenu(expanded = showNavMenu, onDismissRequest = { showNavMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(if (selectedTab == 0) R.string.albums else R.string.home)) },
                                leadingIcon = { Icon(if (selectedTab == 0) Icons.Default.Album else Icons.Default.Home, null) },
                                onClick = {
                                    showNavMenu = false
                                    onTabSelected(if (selectedTab == 0) 1 else 0)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.all_tracks)) },
                                leadingIcon = { Icon(Icons.Default.MusicNote, null) },
                                onClick = {
                                    showNavMenu = false
                                    onAllTracksClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings)) },
                                leadingIcon = { Icon(Icons.Default.Settings, null) },
                                onClick = {
                                    showNavMenu = false
                                    onSettingsClick()
                                }
                            )
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecretShuffleButton(
                    onShuffle = onShuffle,
                    onSecretUnlock = { showPasswordDialog = true },
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onBrowserClick,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Icon(Icons.Default.BugReport, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.ladybird),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = onFavoritesClick,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Icon(
                        Icons.Default.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.favorites),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when (selectedTab) {
                0 -> ArtistsTab(artists, onArtistClick, onArtistPlay, Modifier.weight(1f))
                else -> AlbumsTab(albums, onAlbumClick, Modifier.weight(1f))
            }
        }
    }

    if (showSecretFeature) {
        SecretVideoDialog(
            onDismiss = {
                showSecretFeature = false
                if (resumeMusicAfterSecret) {
                    resumeMusicAfterSecret = false
                    onPlayPause()
                }
            }
        )
    }

    if (showPasswordDialog) {
        SecretAccessDialog(
            onDismiss = { showPasswordDialog = false },
            onUnlocked = {
                showPasswordDialog = false
                showSecretChat = true
            }
        )
    }

    if (showSecretChat) {
        SecretChatDialog(onDismiss = { showSecretChat = false })
    }
}

@Composable
private fun BrandHeader(onClick: (() -> Unit)? = null) {
    val language = currentLanguageCode()
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            "BADPLAYER",
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (language.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            CurrentLanguageFlag(
                fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                flagWidth = 26.dp,
                flagHeight = 18.dp
            )
        }
    }
}

@Composable
private fun ArtistsTab(
    artists: List<ArtistItem>,
    onArtistClick: (ArtistItem) -> Unit,
    onArtistPlay: (ArtistItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    if (artists.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.library_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Box(modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(artists, key = { it.name }) { artist ->
                ArtistCard(
                    artist,
                    onClick = { onArtistClick(artist) },
                    onPlay = { onArtistPlay(artist) }
                )
            }
        }
        if (SettingsStore.showScrollbar) {
            VerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
fun ArtistCard(artist: ArtistItem, onClick: () -> Unit, onPlay: () -> Unit = {}) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().glass(cardShape()),
        shape = cardShape(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(size = 64.dp, artworkUri = artist.artworkUri, name = artist.name)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(artistLabel(artist.name), style = artistGlowStyle(MaterialTheme.typography.titleMedium), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${artist.songCount} ${songWord(artist.songCount)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(
                onClick = onPlay,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play_all),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun Avatar(
    size: Dp,
    artworkUri: String? = null,
    artworkData: ByteArray? = null,
    name: String? = null,
    shape: Shape = CircleShape
) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val isTrackUri = !artworkUri.isNullOrBlank() && ArtworkLoader.isTrackUri(artworkUri)
    val embedded = if (isTrackUri) {
        rememberArtwork(artworkUri, px)
    } else {
        null
    }

    val imageData = artworkData?.takeIf { it.isNotEmpty() }
    Box(Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        // Буква исполнителя — всегда подложка: если обложка не загрузилась,
        // Coil покажет прозрачную картинку поверх неё, и буква останется видна.
        LetterAvatar(name, size)
        when {
            imageData != null ->
                AsyncImage(model = imageData, contentDescription = null, modifier = Modifier.fillMaxSize().clip(shape), contentScale = ContentScale.Crop)
            embedded != null ->
                Image(bitmap = embedded, contentDescription = null, modifier = Modifier.fillMaxSize().clip(shape), contentScale = ContentScale.Crop)
            // Аудио-адрес Coil не декодирует: без встроенной картинки остаётся буква.
            !isTrackUri && !artworkUri.isNullOrBlank() ->
                AsyncImage(model = artworkUri, contentDescription = null, modifier = Modifier.fillMaxSize().clip(shape), contentScale = ContentScale.Crop)
        }
    }
}

/** Подсветка текста исполнителя трека: мягкое голубое свечение вокруг букв. */
fun artistGlowStyle(base: TextStyle): TextStyle =
    base.copy(shadow = Shadow(color = Color(0xFF9FD4FF), offset = Offset.Zero, blurRadius = 10f))

/** Цветная буква исполнителя, когда обложки нет. */
@Composable
private fun LetterAvatar(name: String?, size: Dp) {
    val raw = repairMojibake(name.orEmpty()).trim()
    val letter = when {
        raw.isBlank() -> "?"
        isUnknownArtist(raw) ->
            stringResource(R.string.unknown_artist).trim().firstOrNull()?.uppercase() ?: "?"
        else -> raw.trimStart('"', '\'', '«', '“', '<', ' ').firstOrNull()?.uppercase() ?: "?"
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2F6BFF), Color(0xFF1447C8))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Буква обычная, без свечения: подсвечивается аватарка целиком (см. Avatar).
        Text(
            letter,
            color = Color.White,
            fontSize = (size.value * 0.42f).sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun GlassMiniPlayer(
    title: String,
    artist: String,
    isPlaying: Boolean,
    artwork: @Composable () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassPurpleTop, GlassPurpleBottom)))
            .border(1.dp, GlassBorder, shape)
    ) {
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x33FFFFFF), Color.Transparent),
                        startY = 0f,
                        endY = 120f
                    )
                )
        )

        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .border(1.dp, GlassBorder, CircleShape)
            ) { artwork() }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = GlassIcon,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    artist,
                    style = artistGlowStyle(MaterialTheme.typography.bodySmall),
                    color = GlassIcon.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            GlassIconButton(onClick = onPrev, icon = Icons.Default.SkipPrevious, size = 48.dp)
            Spacer(Modifier.width(6.dp))
            GlassIconButton(
                onClick = onPlayPause,
                icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                size = 56.dp,
                filled = true
            )
            Spacer(Modifier.width(6.dp))
            GlassIconButton(onClick = onNext, icon = Icons.Default.SkipNext, size = 48.dp)
        }
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    size: Dp,
    filled: Boolean = false
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) Color(0x66FFFFFF) else GlassButton)
            .border(1.dp, GlassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = GlassIcon)
    }
}

/** Нижняя навигация главного экрана. Живёт в MusicNavHost, чтобы шторка плеера могла лечь над ней. */
@Composable
fun HomeNavBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onSettingsClick: () -> Unit,
    onAllTracksClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = Color.Black,
        tonalElevation = 0.dp
    ) {
        NavigationBarItem(
            selected = selectedTab == 0,
            onClick = { onTabSelected(0) },
            icon = { Icon(Icons.Default.Home, null) },
            label = { Text(stringResource(R.string.home)) }
        )
        NavigationBarItem(
            selected = selectedTab == 1,
            onClick = { onTabSelected(1) },
            icon = {
                Image(
                    painter = painterResource(R.drawable.badplayer_bear),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .border(
                            width = if (selectedTab == 1) 1.5.dp else 1.dp,
                            color = if (selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                )
            },
            label = { Text(stringResource(R.string.albums)) }
        )
        NavigationBarItem(
            selected = false,
            onClick = onAllTracksClick,
            icon = { Icon(Icons.Default.MusicNote, null) },
            label = { Text(stringResource(R.string.all_tracks)) }
        )
        NavigationBarItem(
            selected = false,
            onClick = onSettingsClick,
            icon = { Icon(Icons.Default.Settings, null) },
            label = { Text(stringResource(R.string.settings)) }
        )
    }
}

@Composable
fun songWord(n: Int): String {
    val one = stringResource(R.string.song_word_one)
    val few = stringResource(R.string.song_word_few)
    val many = stringResource(R.string.song_word_many)
    val mod10 = n % 10
    val mod100 = n % 100
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

/** MediaStore часто отдаёт буквальную строку "<unknown>" — показываем нормальную подпись. */
@Composable
fun artistLabel(name: String): String {
    return if (name.isBlank() || name.equals("<unknown>", ignoreCase = true)) {
        stringResource(R.string.unknown_artist)
    } else {
        name
    }
}
