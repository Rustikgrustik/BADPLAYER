package com.example.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.chat.R
import com.example.chat.Track

/** Поле сортировки для экрана «Все треки». */
private enum class TrackSortMode { ALBUM, ADDED }

/**
 * 4-й пункт нижней навигации: все треки библиотеки.
 * Сортировка по альбомам или по времени добавления, по возрастанию и убыванию.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllTracksScreen(
    tracks: List<Track>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onBack: () -> Unit = {},
    onTrackLongClick: ((Track) -> Unit)? = null
) {
    var sortMode by rememberSaveable { mutableStateOf(TrackSortMode.ALBUM) }
    var ascending by rememberSaveable { mutableStateOf(true) }

    val sorted = remember(tracks, sortMode, ascending) {
        val comparator: Comparator<Track> = when (sortMode) {
            TrackSortMode.ALBUM -> compareBy<Track>(
                { it.album.isBlank() },
                { normalizeSort(it.album) },
                { normalizeSort(it.artist) },
                { normalizeSort(it.name) }
            )
            TrackSortMode.ADDED -> compareBy<Track>(
                { it.addedDate },
                { normalizeSort(it.album) },
                { normalizeSort(it.name) }
            )
        }
        val list = tracks.sortedWith(comparator)
        if (ascending) list else list.reversed()
    }

    Scaffold(
        containerColor = Color.Black,
        contentColor = Color.White,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.all_tracks)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black)
        ) {
            // Выбор поля сортировки: по альбомам / по дате добавления.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = sortMode == TrackSortMode.ALBUM,
                    onClick = { sortMode = TrackSortMode.ALBUM },
                    label = { Text(stringResource(R.string.sort_by_album)) }
                )
                FilterChip(
                    selected = sortMode == TrackSortMode.ADDED,
                    onClick = { sortMode = TrackSortMode.ADDED },
                    label = { Text(stringResource(R.string.sort_by_added)) }
                )
            }

            // Направление: по возрастанию / по убыванию.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = ascending,
                    onClick = { ascending = true },
                    leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, null, Modifier.size(18.dp)) },
                    label = { Text(stringResource(R.string.sort_ascending)) }
                )
                FilterChip(
                    selected = !ascending,
                    onClick = { ascending = false },
                    leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp)) },
                    label = { Text(stringResource(R.string.sort_descending)) }
                )
            }

            Spacer(Modifier.height(4.dp))

            if (sorted.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.library_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(sorted) { index, track ->
                        AllTrackRow(
                            track = track,
                            onClick = { onPlayTracks(sorted, index) },
                            onLongClick = { onTrackLongClick?.invoke(track) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AllTrackRow(track: Track, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(size = 46.dp, artworkUri = track.artworkUri, name = track.artist)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                buildString {
                    if (track.album.isNotBlank()) append(track.album).append(" • ")
                    append(artistLabel(track.artist))
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = artistGlowStyle(MaterialTheme.typography.bodySmall),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun normalizeSort(value: String): String =
    value.lowercase().replace('ё', 'е').replace('ї', 'і').replace('є', 'е').replace('ґ', 'г').trim()
