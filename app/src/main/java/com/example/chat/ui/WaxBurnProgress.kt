package com.example.chat.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

@Composable
fun WaxBurnProgress(
    progress: Float,                       // 0..1
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,               // вызывается, когда палец отпущен
    modifier: Modifier = Modifier,
    waxTop: Color = Color(0xFFD9B8FF),     // фиолетовый воск
    waxBottom: Color = Color(0xFF9B5CF6)
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val shown = (dragFraction ?: progress).coerceIn(0f, 1f)
    val seek by rememberUpdatedState(onSeek)

    // Дым запускается, когда воск догорел, и сбрасывается при перемотке назад
    val ended = shown >= 0.995f
    val smoke = remember { Animatable(0f) }
    LaunchedEffect(ended) {
        smoke.snapTo(0f)
        if (ended) smoke.animateTo(1f, tween(3600, easing = LinearOutSlowInEasing))
    }

    // Один «часы» для всего огня: 0..1 за 1,2 с, повторяется без скачка
    val clockAnim by rememberInfiniteTransition(label = "fire").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "clock"
    )
    // На паузе огонь не анимируем: статичное значение, Canvas не перерисовывается каждый кадр
    val clock = if (isPlaying) clockAnim else 0.25f
    // На паузе огонь гаснет полностью: воск не горит, пока трек остановлен
    val fire by animateFloatAsState(if (isPlaying) 1f else 0f, tween(500), label = "fire")

    Canvas(
        modifier
            .fillMaxWidth()
            .height(84.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> seek((o.x / size.width).coerceIn(0f, 1f)) }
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
                contentDescription = "Прогресс песни"
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
            }
    ) {
        val pad = 16.dp.toPx()
        val startX = pad
        val endX = size.width - pad
        val burnX = startX + (endX - startX) * shown
        val bodyH = 20.dp.toPx()
        val cy = size.height * 0.70f
        val top = cy - bodyH / 2
        val tableY = cy + bodyH / 2 + 3.dp.toPx()
        val waxLen = endX - burnX

        // Тонкая линия под воском
        drawLine(
            Color(0x33FFFFFF), Offset(startX, tableY), Offset(endX, tableY),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
        )

        // Сколько огня осталось: гаснет, когда воска почти не осталось
        val endFade = (waxLen / 28.dp.toPx()).coerceIn(0f, 1f)
        val f = fire * endFade

        if (waxLen > 2f) {
            val zone = minOf(34.dp.toPx(), waxLen)

            // Воск
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(waxTop, waxBottom), startY = top, endY = top + bodyH),
                topLeft = Offset(burnX, top),
                size = Size(waxLen, bodyH),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            // Блик на воске
            val highlight = waxLen - 12.dp.toPx()
            if (highlight > 0f) {
                drawRoundRect(
                    Color(0x55FFFFFF),
                    Offset(burnX + 6.dp.toPx(), top + 3.dp.toPx()),
                    Size(highlight, 2.dp.toPx()),
                    CornerRadius(1.dp.toPx())
                )
            }

            // Раскалённая зона у фронта горения
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFFFFB347).copy(alpha = 0.95f * fire), Color(0x00FF6A1A)),
                    startX = burnX, endX = burnX + zone
                ),
                topLeft = Offset(burnX, top),
                size = Size(zone, bodyH),
                cornerRadius = CornerRadius(6.dp.toPx())
            )

            // Капли расплавленного воска за фронтом: места постоянные, поэтому
            // по мере движения огня они появляются и исчезают вместе с воском
            val spacing = 9.dp.toPx()
            var k = ceil(((burnX + 6.dp.toPx()) - startX) / spacing).toInt().coerceAtLeast(0)
            while (true) {
                val x = startX + k * spacing
                if (x > burnX + zone || x > endX - 6.dp.toPx()) break
                val near = 1f - ((x - burnX - 6.dp.toPx()) / zone).coerceIn(0f, 1f)
                val variety = 0.6f + 0.4f * ((k * 7) % 5) / 4f
                val len = bodyH * 0.75f * near * variety * fire * (0.96f + 0.04f * sin(2f * PI.toFloat() * (clock + k * 0.13f)))
                if (len > 1.5.dp.toPx()) {
                    val y0 = top + 1.dp.toPx()
                    drawLine(
                        Color(0xCCFFE2B8), Offset(x, y0), Offset(x, y0 + len),
                        strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round
                    )
                    drawCircle(Color(0xE6FFE9C8), 2.4.dp.toPx(), Offset(x, y0 + len))
                }
                k++
            }

            if (f > 0.02f) {
                // Свечение вокруг огня
                val glowCenter = Offset(burnX + zone * 0.4f, top - 8.dp.toPx() * f)
                val glowR = 52.dp.toPx() * f
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0x66FFB347), Color.Transparent),
                        center = glowCenter, radius = glowR
                    ),
                    radius = glowR, center = glowCenter
                )

                fun tongue(bx: Float, by: Float, hh: Float, ww: Float, lean: Float) = Path().apply {
                    moveTo(bx - ww, by)
                    cubicTo(bx - ww, by - hh * 0.35f, bx - ww * 0.3f + lean * 0.4f, by - hh * 0.75f, bx + lean, by - hh)
                    cubicTo(bx + ww * 0.3f + lean * 0.4f, by - hh * 0.75f, bx + ww, by - hh * 0.35f, bx + ww, by)
                    close()
                }

                // Языки пламени вдоль фронта. Рисуем от дальних к передним,
                // чтобы передние перекрывали остальные
                val n = 7
                val by = top + 2.dp.toPx()
                for (i in n - 1 downTo 0) {
                    val u = i / (n - 1f)   // 0 — передний край, 1 — глубже в воск
                    val bx = burnX + 3.dp.toPx() + u * (zone - 6.dp.toPx()).coerceAtLeast(0f)
                    val wave = sin(2f * PI.toFloat() * (clock + i * 0.06f))
                    val hh = 30.dp.toPx() * (1f - 0.25f * u) * f * (0.94f + 0.06f * wave)
                    val ww = (7.dp.toPx() - 2.5.dp.toPx() * u) * f
                    val lean = (-2.5.dp.toPx() - 0.5.dp.toPx() * wave) * f

                    drawPath(
                        tongue(bx, by, hh, ww, lean),
                        Brush.verticalGradient(
                            listOf(Color(0xFFFF6A1A), Color(0xFFFFD27A)),
                            startY = by - hh, endY = by
                        )
                    )
                    drawPath(
                        tongue(bx, by, hh * 0.55f, ww * 0.55f, lean * 0.6f),
                        Brush.verticalGradient(
                            listOf(Color(0xFFFFC34D), Color(0xFFFFF6CC)),
                            startY = by - hh * 0.55f, endY = by
                        )
                    )
                }

                // Искры
                for (i in 0 until 6) {
                    val life = (clock + i / 6f) % 1f
                    val sx = burnX + zone * (0.1f + 0.8f * ((i * 37) % 10) / 10f) +
                        sin(life * 5f + i) * 4.dp.toPx()
                    val sy = top - 4.dp.toPx() - life * 38.dp.toPx() * f
                    drawCircle(
                        Color(0xFFFFB347).copy(alpha = ((1f - life) * 0.9f * f).coerceIn(0f, 1f)),
                        1.6.dp.toPx() * (1f - life * 0.5f),
                        Offset(sx, sy)
                    )
                }

                // Дымка над огнём: расплывчатое облако без круглой границы,
                // постоянно при воспроизведении, мягко покачивается
                val smokeX = burnX + zone * 0.4f
                val smokeBaseY = by - 27.dp.toPx() * f
                val nativeCanvas = drawContext.canvas.nativeCanvas
                    // Рассеянное облако: несколько размытых пятен вверх, шире кверху
                    for (i in 0 until 4) {
                        val u3 = i / 3f
                        val cx = smokeX +
                            sin(clock * 6.283f + i * 0.9f) * (2.dp.toPx() + 3.dp.toPx() * u3) -
                            i * 1.dp.toPx()
                        val cy = smokeBaseY - (5.dp.toPx() + i * 7.dp.toPx())
                        val rx = 16.dp.toPx() + i * 7.dp.toPx()
                        val ry = 9.dp.toPx() + i * 3.dp.toPx()
                        val cloudPaint = Paint().apply {
                            isAntiAlias = true
                            color = Color(0xFFD7CCEB).copy(alpha = (0.20f - i * 0.04f) * f).toArgb()
                            style = Paint.Style.FILL
                            maskFilter = BlurMaskFilter(16.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                        }
                        nativeCanvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), cloudPaint)
                    }
                    // Мягкие размытые струйки дыма внутри облака
                    val wispPaint = Paint().apply {
                        isAntiAlias = true
                        color = Color(0xFFD7CCEB).copy(alpha = 0.28f * f).toArgb()
                        style = Paint.Style.STROKE
                        strokeWidth = 5.dp.toPx()
                        strokeCap = Paint.Cap.ROUND
                        maskFilter = BlurMaskFilter(6.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    }
                    for (i in 0 until 3) {
                        val smokePath = Path()
                        val steps = 12
                        val phase = clock + i * 0.15f
                        for (j in 0..steps) {
                            val u2 = j / steps.toFloat()
                            val x = smokeX + (i - 1) * 4.dp.toPx() +
                                sin(u2 * 5f + phase * 6.283f + i * 0.6f) * (0.8.dp.toPx() + 2.2.dp.toPx() * u2)
                            val y = smokeBaseY - 17.dp.toPx() * f * u2
                            if (j == 0) smokePath.moveTo(x, y) else smokePath.lineTo(x, y)
                        }
                        nativeCanvas.drawPath(smokePath.asAndroidPath(), wispPaint)
                    }
            }
        } else {
            // Воск догорел: жар гаснет, поднимается дым
            val t = smoke.value
            if (ended && t > 0f && t < 1f) {
                val ox = endX - 3.dp.toPx()
                val oy = top

                val ember = (1f - t * 2.5f).coerceIn(0f, 1f)
                if (ember > 0f) {
                    drawCircle(Color(0xFFFF6A2A).copy(alpha = ember), 3.dp.toPx(), Offset(ox, oy))
                }

                val rise = 64.dp.toPx() * t
                for (i in 0 until 3) {
                    val path = Path()
                    val steps = 14
                    for (j in 0..steps) {
                        val u = j / steps.toFloat()
                        val x = ox +
                            sin(u * 6f + i * 2.1f + t * 7f) * (2.dp.toPx() + 9.dp.toPx() * u) +
                            (i - 1) * 3.dp.toPx() * u
                        val y = oy - rise * u
                        if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path,
                        Color(0xFFD7CCEB).copy(alpha = (0.55f * (1f - t)).coerceIn(0f, 1f)),
                        style = Stroke(width = (2.4f - i * 0.5f).dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
