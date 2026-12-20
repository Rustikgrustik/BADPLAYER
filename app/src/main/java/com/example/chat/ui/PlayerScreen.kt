package com.example.chat.ui

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.example.chat.R
import com.example.chat.Track
import com.example.chat.settings.SettingsStore
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class RepeatMode { OFF, ALL, ONE }

fun repeatModeToEnum(mode: Int): RepeatMode = when (mode) {
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    else -> RepeatMode.OFF
}

fun repeatModeToPlayerMode(mode: RepeatMode): Int = when (mode) {
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    else -> Player.REPEAT_MODE_OFF
}

@Composable
fun PlayerModeBar(
    shuffleOn: Boolean,
    repeatMode: RepeatMode,
    favorite: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        shape = RectangleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Row(
            Modifier.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ModeButton(
                icon = Icons.Default.Shuffle,
                contentDescription = "Перемешать",
                active = shuffleOn,
                onClick = onShuffle,
                modifier = Modifier.weight(1f)
            )
            ModeButton(
                icon = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                contentDescription = "Повтор",
                active = repeatMode != RepeatMode.OFF,
                onClick = onRepeat,
                modifier = Modifier.weight(1f)
            )
            ModeButton(
                icon = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = "В избранное",
                active = favorite,
                onClick = onFavorite,
                modifier = Modifier.weight(1f),
                iconTint = Color.White
            )
        }
    }
}

@Composable
private fun ModeButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color? = null
) {
    val container = if (active)
        MaterialTheme.colorScheme.primaryContainer
    else
        MaterialTheme.colorScheme.surfaceContainerHigh
    val resolvedTint = iconTint ?: if (active)
        MaterialTheme.colorScheme.onPrimaryContainer
    else
        MaterialTheme.colorScheme.onSurfaceVariant

    // В плеере нет скруглений: кнопки прямоугольные.
    Surface(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RectangleShape,
        color = container
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = resolvedTint)
        }
    }
}

/**
 * Верхняя панель раскрытой шторки: «BADPLAYER» по центру, флаг языка,
 * свернуть, ИИ-поиск и добавление файлов.
 */
@Composable
fun PlayerSheetTopBar(
    onClose: () -> Unit,
    onAddFiles: () -> Unit,
    tracks: List<Track>,
    onPlayTracks: (List<Track>, Int) -> Unit
) {
    var showAiSearch by remember { mutableStateOf(false) }
    val language = currentLanguageCode()

    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.collapse_player),
                tint = Color.White
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "BADPLAYER",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            if (language.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                CurrentLanguageFlag()
            }
        }

        Row(Modifier.align(Alignment.CenterEnd)) {
            IconButton(onClick = { showAiSearch = true }) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = stringResource(R.string.ai_search_title),
                    tint = Color.White
                )
            }
            IconButton(onClick = onAddFiles) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.add),
                    tint = Color.White
                )
            }
        }
    }

    if (showAiSearch) {
        SmartSearchDialog(
            tracks = tracks,
            onPlayTracks = onPlayTracks,
            onDismiss = { showAiSearch = false }
        )
    }
}

/**
 * Полный контент плеера без собственной шапки/Scaffold — его показывает
 * раскрытая [PlayerSheet]. Сверху оставлено место под 88.dp-шапку шторки.
 */
@Composable
fun PlayerContent(
    nowPlaying: NowPlaying?,
    controller: MediaController?,
    positionMs: Long,
    durationMs: Long,
    shuffle: Boolean,
    repeatMode: Int = Player.REPEAT_MODE_OFF,
    onShuffle: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onRepeat: () -> Unit = {},
    onAddFiles: () -> Unit = {},
    favorite: Boolean = false,
    onFavorite: () -> Unit = {}
) {
    var seeking by remember { mutableStateOf(false) }
    var seekMs by remember { mutableLongStateOf(0L) }

    val safeDuration = durationMs.coerceAtLeast(0)
    val actualPosition = positionMs.coerceIn(0, safeDuration.coerceAtLeast(1))
    val shownPosition = if (seeking) seekMs else actualPosition
    val hasTrack = controller?.mediaItemCount?.let { it > 0 } == true || nowPlaying != null
    val canSeek = safeDuration > 0

    // Громкость медиа: слайдер двигает системную громкость, кнопки громкости - слайдер
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var volume by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
    }
    LaunchedEffect(Unit) {
        while (true) {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
            if (current != volume) volume = current
            delay(300)
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(PlayerGradient))) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = PlayerSheetHeaderHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))

            val artworkShape = RectangleShape

            Surface(
                Modifier.size(280.dp),
                shape = artworkShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Avatar(
                    size = 280.dp,
                    artworkUri = nowPlaying?.artworkUri,
                    artworkData = nowPlaying?.artworkData,
                    name = nowPlaying?.artist,
                    shape = artworkShape
                )
            }

            Spacer(Modifier.height(24.dp))

            Text(
                nowPlaying?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.no_track),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                nowPlaying?.artist?.takeIf { it.isNotBlank() } ?: stringResource(R.string.choose_track),
                style = artistGlowStyle(MaterialTheme.typography.bodyMedium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (nowPlaying?.buffering == true) {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }

            nowPlaying?.error?.takeIf { it.isNotBlank() }?.let { err ->
                Spacer(Modifier.height(8.dp))
                Text(err, color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            Spacer(Modifier.height(20.dp))

            PlayerModeBar(
                shuffleOn = shuffle,
                repeatMode = repeatModeToEnum(repeatMode),
                favorite = favorite,
                onShuffle = onShuffle,
                onRepeat = onRepeat,
                onFavorite = onFavorite
            )

            Spacer(Modifier.height(20.dp))

            if (SettingsStore.candleProgress) {
                WaxBurnProgress(
                    progress = if (durationMs > 0)
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    else 0f,
                    isPlaying = nowPlaying?.isPlaying == true,
                    onSeek = { fraction ->
                        if (canSeek) onSeek((fraction * durationMs.toFloat()).toLong().coerceIn(0, durationMs))
                    }
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmt(positionMs), color = Lavender.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    Text("-" + fmt((durationMs - positionMs).coerceAtLeast(0L)), color = Lavender.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Slider(
                    value = shownPosition.coerceIn(0, safeDuration.coerceAtLeast(1)).toFloat(),
                    onValueChange = { v -> seeking = true; seekMs = v.toLong().coerceIn(0, safeDuration) },
                    onValueChangeFinished = {
                        seeking = false
                        if (canSeek) onSeek(seekMs.coerceIn(0, safeDuration))
                    },
                    valueRange = 0f..(safeDuration.coerceAtLeast(1)).toFloat(),
                    enabled = canSeek,
                    colors = SliderDefaults.colors(
                        activeTrackColor = PurePurple,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                        thumbColor = PurePurple,
                        activeTickColor = Color.White,
                        inactiveTickColor = Color.White.copy(alpha = 0.4f)
                    )
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmt(shownPosition), color = Color.White)
                    Text(fmt(safeDuration), color = Color.White)
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.VolumeDown,
                    contentDescription = "Громкость",
                    tint = Lavender.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
                Slider(
                    value = volume,
                    onValueChange = { v ->
                        volume = v
                        audioManager.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (v * maxVolume).roundToInt(),
                            0
                        )
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(
                        activeTrackColor = PurePurple,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                        thumbColor = PurePurple,
                        activeTickColor = Color.White,
                        inactiveTickColor = Color.White.copy(alpha = 0.4f)
                    )
                )
                Icon(
                    Icons.Default.VolumeUp,
                    contentDescription = null,
                    tint = Lavender.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayerControlButton(
                    onClick = onPrev,
                    enabled = hasTrack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.SkipPrevious, null)
                }
                PlayerControlButton(
                    onClick = onPlayPause,
                    filled = true,
                    modifier = Modifier.size(72.dp)
                ) {
                    if (nowPlaying?.buffering == true) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            if (nowPlaying?.isPlaying == true) Icons.Default.Pause else Icons.Default.PlayArrow,
                            null
                        )
                    }
                }
                PlayerControlButton(
                    onClick = onNext,
                    enabled = hasTrack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.SkipNext, null)
                }
            }

            if (!hasTrack) {
                Spacer(Modifier.height(20.dp))
                FilledTonalButton(onClick = onAddFiles) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_music))
                }
            }
        }
    }
}

/** Кнопка управления воспроизведением без скруглений. */
@Composable
private fun PlayerControlButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
    content: @Composable () -> Unit
) {
    val container = if (filled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = if (filled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RectangleShape,
        color = if (enabled) container else container.copy(alpha = 0.4f),
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.6f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
