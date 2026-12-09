package com.example.chat.ui

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.chat.settings.SettingsStore

/** Чистый фиолетовый акцент — основной цвет плеера. */
val PurePurple = Color(0xFF800080)

/** Глубокий фон, чуть светлее акцент, мягкий lavender для вторичного текста. */
val DeepPurple = Color(0xFF170023)
val MidPurple = Color(0xFF2D1048)
val SoftPurple = Color(0xFF3A0B52)
val RoyalPurple = Color(0xFF4B0082)
val BrightPurple = Color(0xFF8A2BE2)
val Lavender = Color(0xFFF3E8FF)

/** Градиент для плеера: не однотонная заливка. */
val PlayerGradient = listOf(
    Color(0xFF24003A),
    PurePurple,
    Color(0xFF4B0082),
    Color(0xFF170023)
)

private val PurePurpleScheme = darkColorScheme(
    primary = PurePurple,
    onPrimary = Color.White,
    primaryContainer = RoyalPurple,
    onPrimaryContainer = Color.White,

    secondary = BrightPurple,
    onSecondary = Color.White,
    secondaryContainer = SoftPurple,
    onSecondaryContainer = Lavender,

    tertiary = Lavender,
    onTertiary = Color(0xFF1A0024),

    background = DeepPurple,
    onBackground = Color.White,

    surface = MidPurple,
    onSurface = Color.White,

    surfaceVariant = SoftPurple,
    onSurfaceVariant = Lavender,

    outline = Color.White.copy(alpha = 0.5f),
    outlineVariant = Color.White.copy(alpha = 0.22f),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF601410)
).copy(
    surfaceContainer = MidPurple,
    surfaceContainerLow = Color(0xFF24003A),
    surfaceContainerLowest = DeepPurple,
    surfaceContainerHigh = SoftPurple,
    surfaceContainerHighest = RoyalPurple,
    surfaceDim = DeepPurple,
    surfaceBright = BrightPurple,
    scrim = Color(0xCC000000),
    inverseSurface = Lavender,
    inverseOnSurface = Color(0xFF1A0024),
    inversePrimary = PurePurple,
    surfaceTint = PurePurple
)

// Светлая версия той же фиолетовой палитры; не однотонная заливка.
private val PurePurpleLightScheme = lightColorScheme(
    primary = PurePurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E8FF),
    onPrimaryContainer = Color(0xFF24003A),
    secondary = RoyalPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAD9FF),
    onSecondaryContainer = Color(0xFF24003A),
    tertiary = BrightPurple,
    onTertiary = Color.White,
    background = Color(0xFFFFFBFF),
    onBackground = Color(0xFF1A0024),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF1A0024),
    surfaceVariant = Color(0xFFF3E8FF),
    onSurfaceVariant = Color(0xFF4B0082),
    outline = Color(0xFF800080).copy(alpha = 0.45f),
    outlineVariant = Color(0xFF800080).copy(alpha = 0.18f)
).copy(
    surfaceContainer = Color(0xFFF8F1FF),
    surfaceContainerLow = Color(0xFFFFFBFF),
    surfaceContainerLowest = Color.White,
    surfaceContainerHigh = Color(0xFFF3E8FF),
    surfaceContainerHighest = Color(0xFFEAD9FF),
    surfaceTint = PurePurple
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (SettingsStore.theme) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    MaterialTheme(colorScheme = if (useDark) PurePurpleScheme else PurePurpleLightScheme, content = content)
}

/** Полупрозрачная «стеклянная» поверхность поверх фона. */
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(28.dp),
    fillAlpha: Float = 0.10f
): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = fillAlpha * 1.5f), Color.White.copy(alpha = fillAlpha * 0.5f))
        )
    )
    .border(
        1.dp,
        Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x14FFFFFF))),
        shape
    )

/**
 * Фон приложения из обложки текущего трека. Размытие только на Android 12+,
 * и только если пользователь не отключил эффекты размытия в настройках.
 */
@Composable
fun AppBackground(
    coverUri: String? = null,
    coverData: ByteArray? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val cover = rememberArtwork(coverUri, 512)
    val coverFromData = remember(coverData) {
        coverData?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
    val image = cover ?: coverFromData
    val canBlur = Build.VERSION.SDK_INT >= 31 && !SettingsStore.disableBlur

    Box(modifier.fillMaxSize().background(DeepPurple)) {
        Crossfade(targetState = image, animationSpec = tween(600), label = "bgCover") { img ->
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (canBlur) Modifier.blur(48.dp) else Modifier)
                )
            }
        }
        // Затемнение с фиолетовым оттенком: текст остаётся читаемым на любой обложке.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF2A0B44).copy(alpha = if (image != null) 0.78f else 1f),
                        0.38f to Color(0xFF4B0082).copy(alpha = if (image != null) 0.55f else 1f),
                        0.72f to Color(0xFF3A0B52).copy(alpha = if (image != null) 0.75f else 1f),
                        1f to DeepPurple.copy(alpha = if (image != null) 0.95f else 1f)
                    )
                )
        )
        content()
    }
}
