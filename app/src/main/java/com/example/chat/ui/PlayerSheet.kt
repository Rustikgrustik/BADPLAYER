package com.example.chat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Высота шапки шторки — единственная зона, за которую её можно тянуть. */
val PlayerSheetHeaderHeight: Dp = 88.dp

/**
 * Внешнее управление шторкой: позволяет открыть её из любого экрана,
 * например сразу после выбора трека в списке.
 */
@Stable
class PlayerSheetState {
    internal var expandRequests by mutableIntStateOf(0)
        private set
    internal var collapseRequests by mutableIntStateOf(0)
        private set

    fun expand() {
        expandRequests++
    }

    fun collapse() {
        collapseRequests++
    }

    internal fun consumeExpand(): Boolean {
        if (expandRequests == 0) return false
        expandRequests = 0
        return true
    }

    internal fun consumeCollapse(): Boolean {
        if (collapseRequests == 0) return false
        collapseRequests = 0
        return true
    }
}

@Composable
fun rememberPlayerSheetState(): PlayerSheetState = remember { PlayerSheetState() }

/**
 * Плеер-шторка. Свёрнутая шапка [collapsedContent] всегда видна снизу;
 * тянуть и раскрывать можно только за неё. Полный контент [expandedContent]
 * не перехватывает касания, пока шторка свёрнута.
 *
 * @param expandedHeader шапка в раскрытом состоянии (например, верхняя панель
 * плеера). По умолчанию остаётся [collapsedContent].
 * @param collapsedBottomInset сколько места снизу занимает нижняя навигация:
 * в свёрнутом состоянии шторка поднимается ровно на эту высоту.
 */
@Composable
fun PlayerSheet(
    collapsedContent: @Composable () -> Unit,
    expandedContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    expandedHeader: (@Composable () -> Unit)? = null,
    collapsedBottomInset: Dp = 0.dp,
    state: PlayerSheetState = rememberPlayerSheetState()
) {
    val density = LocalDensity.current
    val headerHeightPx = with(density) { PlayerSheetHeaderHeight.toPx() }
    val bottomInsetPx = with(density) { collapsedBottomInset.toPx() }

    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    val collapsedY = (containerHeightPx - headerHeightPx - bottomInsetPx).coerceAtLeast(0f)

    // 0 — полностью раскрыта, collapsedY — свёрнута.
    val sheetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    var initialized by remember { mutableStateOf(false) }
    var lastCollapsedY by remember { mutableFloatStateOf(-1f) }
    var dragTarget by remember { mutableFloatStateOf(0f) }

    fun expand() {
        scope.launch { sheetY.animateTo(0f, spring(dampingRatio = 0.85f)) }
    }

    fun collapse() {
        if (collapsedY <= 0f) return
        scope.launch { sheetY.animateTo(collapsedY, spring(dampingRatio = 0.85f)) }
    }

    // Меняется высота экрана/нижней навигации — сохраняем текущее состояние.
    LaunchedEffect(collapsedY) {
        if (collapsedY <= 0f) return@LaunchedEffect

        if (!initialized) {
            sheetY.snapTo(if (state.consumeExpand()) 0f else collapsedY)
            initialized = true
            lastCollapsedY = collapsedY
            return@LaunchedEffect
        }

        val wasCollapsed = lastCollapsedY > 0f && sheetY.value >= lastCollapsedY - 1f
        val target = when {
            wasCollapsed -> collapsedY
            sheetY.value <= 1f -> 0f
            else -> sheetY.value.coerceIn(0f, collapsedY)
        }
        sheetY.snapTo(target)
        lastCollapsedY = collapsedY
    }

    // Запрос сбрасываем только после анимации: изменение ключа LaunchedEffect
    // во время animateTo отменило бы саму анимацию.
    LaunchedEffect(state.expandRequests) {
        if (state.expandRequests > 0 && initialized && collapsedY > 0f) {
            sheetY.animateTo(0f, spring(dampingRatio = 0.85f))
            state.consumeExpand()
        }
    }

    LaunchedEffect(state.collapseRequests) {
        if (state.collapseRequests > 0 && initialized && collapsedY > 0f) {
            sheetY.animateTo(collapsedY, spring(dampingRatio = 0.85f))
            state.consumeCollapse()
        }
    }

    // 1 — раскрыта, 0 — свёрнута.
    val progress = remember(collapsedY) {
        derivedStateOf {
            if (collapsedY > 0f) {
                1f - (sheetY.value / collapsedY).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
    }
    val expanded by remember(progress) {
        derivedStateOf { progress.value > 0.5f }
    }

    // Назад при раскрытой шторке сворачивает её, а не закрывает экран под ней.
    BackHandler(enabled = expanded) { collapse() }

    fun settle() {
        if (collapsedY <= 0f) return
        // Только положение, без учёта скорости: половина хода.
        val target = if (dragTarget < collapsedY / 2f) 0f else collapsedY
        scope.launch { sheetY.animateTo(target, spring(dampingRatio = 0.85f)) }
    }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { containerHeightPx = it.height.toFloat() }
    ) {
        // Затемнение и перехват касаний фона, пока шторка не свёрнута.
        SheetScrim(progress, onClick = { collapse() })

        Box(
            Modifier
                .fillMaxSize()
                .offset { IntOffset(0, sheetY.value.roundToInt()) }
                .clipToBounds()
        ) {
            SheetExpandedContent(progress) { expandedContent() }

            // Шапка 88.dp: тянем только за неё, поэтому скролл полного
            // контента не конфликтует с жестом шторки.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(PlayerSheetHeaderHeight)
                    .pointerInput(collapsedY) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragTarget = sheetY.value
                                scope.launch { sheetY.stop() }
                            },
                            onDragEnd = { settle() },
                            onDragCancel = { settle() }
                        ) { change, dragAmount ->
                            change.consume()
                            if (collapsedY > 0f) {
                                dragTarget = (dragTarget + dragAmount).coerceIn(0f, collapsedY)
                                scope.launch { sheetY.snapTo(dragTarget) }
                            }
                        }
                    }
                    .clickable(enabled = !expanded) { expand() },
                contentAlignment = Alignment.Center
            ) {
                val header = expandedHeader
                if (expanded && header != null) header() else collapsedContent()
            }
        }
    }
}

@Composable
private fun SheetScrim(progress: State<Float>, onClick: () -> Unit) {
    val visible by remember(progress) { derivedStateOf { progress.value > 0.01f } }
    if (visible) {
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(Color.Black.copy(alpha = 0.5f * progress.value.coerceIn(0f, 1f)))
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
        )
    }
}

/**
 * Полный контент композится только когда шторка хоть немного приоткрыта:
 * при alpha = 0 он всё ещё ловил бы касания.
 */
@Composable
private fun SheetExpandedContent(
    progress: State<Float>,
    content: @Composable () -> Unit
) {
    val visible by remember(progress) { derivedStateOf { progress.value > 0.005f } }
    if (visible) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
        ) {
            content()
        }
    }
}
