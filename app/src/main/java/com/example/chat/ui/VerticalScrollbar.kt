package com.example.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Простая полоса прокрутки для LazyColumn. Поставь внутрь Box, где лежит список. */
@Composable
fun VerticalScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo.size
    if (total == 0 || visible >= total) return

    val thumbFraction = visible.toFloat() / total
    val offsetFraction = state.firstVisibleItemIndex.toFloat() / total

    BoxWithConstraints(modifier.fillMaxHeight().width(4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(thumbFraction)
                .offset(y = maxHeight * offsetFraction)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

/** Та же полоса, но для сетки альбомов. */
@Composable
fun VerticalScrollbar(state: LazyGridState, modifier: Modifier = Modifier) {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val visible = info.visibleItemsInfo.size
    if (total == 0 || visible >= total) return

    val thumbFraction = visible.toFloat() / total
    val offsetFraction = state.firstVisibleItemIndex.toFloat() / total

    BoxWithConstraints(modifier.fillMaxHeight().width(4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(thumbFraction)
                .offset(y = maxHeight * offsetFraction)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
