package com.example.chat.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Код языка, который сейчас используется в приложении/на устройстве. */
@Composable
fun currentLanguageCode(): String {
    val configuration = LocalConfiguration.current
    val locale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        configuration.locales.get(0)
    } else {
        @Suppress("DEPRECATION")
        configuration.locale
    }
    val language = locale?.language?.lowercase().orEmpty()
    val region = locale?.country?.uppercase().orEmpty()
    return when {
        // Древнерусский вариант помечаем служебным регионом XC.
        language == "ru" && region == "XC" -> "ru-old"
        language == "ru" || language == "uk" || language == "en" -> language
        else -> ""
    }
}

/**
 * Флаг текущего языка.
 * Для русского используется исторический имперский флаг — чёрно-жёлто-белый,
 * для древнерусского — багряное полотно с золотым тризубом.
 */
@Composable
fun CurrentLanguageFlag(
    fontSize: TextUnit = 22.sp,
    flagWidth: Dp = 24.dp,
    flagHeight: Dp = 16.dp
) {
    when (currentLanguageCode()) {
        "ru" -> ImperialFlag(flagWidth, flagHeight)
        "uk" -> Text("\uD83C\uDDFA\uD83C\uDDE6", fontSize = fontSize) // 🇺🇦
        "en" -> Text("\uD83C\uDDEC\uD83C\uDDE7", fontSize = fontSize) // 🇬🇧
        "ru-old" -> OldRussianFlag(flagWidth, flagHeight)
    }
}

@Composable
private fun ImperialFlag(width: Dp, height: Dp) {
    val shape = RoundedCornerShape(2.dp)
    Column(
        Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .border(0.5.dp, Color(0x66FFFFFF), shape)
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black))
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFFFFC400)))
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.White))
    }
}

/** Багряное полотно с золотым знаком Рюриковичей. */
@Composable
private fun OldRussianFlag(width: Dp, height: Dp) {
    val shape = RoundedCornerShape(2.dp)
    Canvas(
        Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(Color(0xFF7E1216))
            .border(0.5.dp, Color(0x66FFFFFF), shape)
    ) {
        val w = size.width
        val h = size.height
        val gold = Color(0xFFE8C15A)
        val stroke = (h * 0.075f).coerceAtLeast(1f)
        val midX = w * 0.5f
        val barY = h * 0.55f
        val leftX = w * 0.27f
        val rightX = w * 0.73f

        // Центральный зуб и основание.
        drawLine(gold, Offset(midX, h * 0.16f), Offset(midX, h * 0.86f), stroke, StrokeCap.Round)
        drawLine(gold, Offset(leftX, barY), Offset(rightX, barY), stroke, StrokeCap.Round)

        // Боковые зубы с загнутыми концами.
        drawLine(gold, Offset(leftX, h * 0.26f), Offset(leftX, barY + h * 0.12f), stroke, StrokeCap.Round)
        drawLine(gold, Offset(leftX, h * 0.26f), Offset(leftX + w * 0.09f, h * 0.26f), stroke, StrokeCap.Round)
        drawLine(gold, Offset(rightX, h * 0.26f), Offset(rightX, barY + h * 0.12f), stroke, StrokeCap.Round)
        drawLine(gold, Offset(rightX, h * 0.26f), Offset(rightX - w * 0.09f, h * 0.26f), stroke, StrokeCap.Round)

        // Небольшой ромб на конце центрального зуба.
        val diamond = Path().apply {
            moveTo(midX, h * 0.86f)
            lineTo(midX + w * 0.06f, h * 0.93f)
            lineTo(midX, h)
            lineTo(midX - w * 0.06f, h * 0.93f)
            close()
        }
        drawPath(diamond, gold)
    }
}
