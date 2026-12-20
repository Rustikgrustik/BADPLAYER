package com.example.chat.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun CandleProgress(
    progress: Float,                       // 0..1
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,               // вызывается, когда отпустили палец / тапнули
    modifier: Modifier = Modifier,
    waxTop: Color = Color(0xFFD9B8FF),     // фиолетовый воск
    waxBottom: Color = Color(0xFF9B5CF6)
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val shown = (dragFraction ?: progress).coerceIn(0f, 1f)
    val seek by rememberUpdatedState(onSeek)

    val transition = rememberInfiniteTransition(label = "flame")
    val flickerAnim by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "flicker"
    )
    val swayAnim by transition.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sway"
    )
    // На паузе пламя не анимируем: статичные значения, Canvas не перерисовывается каждый кадр
    val flicker = if (isPlaying) flickerAnim else 0.5f
    val sway = if (isPlaying) swayAnim else 0f
    // На паузе пламя уменьшается, но не гаснет
    val flameScale by animateFloatAsState(if (isPlaying) 1f else 0.55f, tween(500), label = "flameScale")

    Canvas(
        modifier
            .fillMaxWidth()
            .height(76.dp)
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    seek((o.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragFraction = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragFraction?.let { seek(it) }; dragFraction = null },
                    onDragCancel = { dragFraction = null }
                ) { change, _ ->
                    change.consume()
                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
            .semantics {
                contentDescription = "Прогрес пісні"
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
            }
    ) {
        val pad = 16.dp.toPx()
        val startX = pad
        val endX = size.width - pad
        val burnX = startX + (endX - startX) * shown
        val bodyH = 16.dp.toPx()
        val cy = size.height * 0.68f
        val top = cy - bodyH / 2
        val tableY = cy + bodyH / 2 + 3.dp.toPx()

        // Тонкая линия под свечой
        drawLine(
            Color(0x33FFFFFF), Offset(startX, tableY), Offset(endX, tableY),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
        )

        // Оставшийся воск
        val waxLen = endX - burnX
        if (waxLen > 2f) {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(waxTop, waxBottom), startY = top, endY = top + bodyH),
                topLeft = Offset(burnX, top),
                size = Size(waxLen, bodyH),
                cornerRadius = CornerRadius(bodyH / 2)
            )
            val highlight = waxLen - bodyH
            if (highlight > 0f) {
                drawRoundRect(
                    Color(0x55FFFFFF),
                    Offset(burnX + bodyH / 2, top + 3.dp.toPx()),
                    Size(highlight, 2.dp.toPx()),
                    CornerRadius(1.dp.toPx())
                )
            }
        }

        // Пламя уменьшается и гаснет, когда воска почти не осталось
        val endFade = ((endX - burnX) / 24.dp.toPx()).coerceIn(0f, 1f)
        if (endFade <= 0f) return@Canvas

        val wickX = (burnX + bodyH * 0.6f).coerceAtMost(endX)
        val wickTopY = top - 9.dp.toPx()
        drawLine(
            Color(0xFF3B2A20),
            Offset(wickX, top + 2.dp.toPx()), Offset(wickX + 1.dp.toPx(), wickTopY),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
        )

        val f = flameScale * endFade
        if (f > 0.02f) {
            val bx = wickX + 1.dp.toPx()
            val by = wickTopY
            val h = 26.dp.toPx() * f * (0.88f + 0.24f * flicker)
            val w = 9.dp.toPx() * f
            val tip = sway * 2.5f.dp.toPx() * f

            // Свечение вокруг пламени
            val glowCenter = Offset(bx, by - h * 0.45f)
            val glowR = 42.dp.toPx() * f
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0x66FFB347), Color.Transparent),
                    center = glowCenter, radius = glowR
                ),
                radius = glowR, center = glowCenter
            )

            fun flame(hh: Float, ww: Float) = Path().apply {
                moveTo(bx, by)
                cubicTo(bx - ww, by - hh * 0.30f, bx - ww * 0.35f + tip * 0.3f, by - hh * 0.75f, bx + tip, by - hh)
                cubicTo(bx + ww * 0.35f + tip * 0.3f, by - hh * 0.75f, bx + ww, by - hh * 0.30f, bx, by)
                close()
            }

            drawPath(
                flame(h, w),
                Brush.verticalGradient(listOf(Color(0xFFFFD27A), Color(0xFFFF7A1A)), startY = by - h, endY = by)
            )
            drawPath(
                flame(h * 0.55f, w * 0.55f),
                Brush.verticalGradient(
                    listOf(Color(0xFFFFF6CC), Color(0xFFFFC34D)),
                    startY = by - h * 0.55f, endY = by
                )
            )
        }
    }
}
