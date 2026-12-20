package com.example.chat.ui

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.example.chat.R
import com.example.chat.audio.HiFiStatus
import com.example.chat.settings.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onTransferClick: () -> Unit = {}) {
    val s = SettingsStore
    var dialog by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onBack)

    val languageOptions = listOf(
        "system" to stringResource(R.string.lang_system),
        "ru" to stringResource(R.string.lang_ru),
        "uk" to stringResource(R.string.lang_uk),
        "en" to stringResource(R.string.lang_en),
        "ru-XC" to stringResource(R.string.lang_ru_old)
    )
    val themeOptions = listOf(
        "system" to stringResource(R.string.theme_system),
        "light" to stringResource(R.string.theme_light),
        "dark" to stringResource(R.string.theme_dark)
    )
    val playerThemeOptions = listOf(
        "dynamic" to stringResource(R.string.player_theme_dynamic),
        "accent" to stringResource(R.string.player_theme_accent)
    )
    val frameRateOptions = FRAME_RATE_OPTIONS.map { fps ->
        fps.toString() to stringResource(if (fps == 60) R.string.fps_60 else R.string.fps_120)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SectionTitle(stringResource(R.string.section_general)) }
            item {
                ChoiceRow(Icons.Default.Language, stringResource(R.string.language_title), stringResource(R.string.language_subtitle), languageOptions.label(s.language)) { dialog = "lang" }
            }
            item {
                SettingsCard {
                    Row(
                        Modifier
                            .clickable(onClick = onTransferClick)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SwapHoriz, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.transfer_settings_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.transfer_settings_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item { SectionTitle(stringResource(R.string.section_appearance)) }
            item {
                ChoiceRow(Icons.Default.LightMode, stringResource(R.string.theme_title), stringResource(R.string.theme_subtitle), themeOptions.label(s.theme)) { dialog = "theme" }
            }
            item {
                SwitchRow(Icons.Default.Crop, stringResource(R.string.smooth_corners_title), stringResource(R.string.smooth_corners_subtitle), s.smoothCorners, s::setSmoothCorners)
            }
            item {
                SwitchRow(Icons.Default.BlurOff, stringResource(R.string.disable_blur_title), stringResource(R.string.disable_blur_subtitle), s.disableBlur, s::setDisableBlur)
            }
            item {
                SwitchRow(Icons.Default.UnfoldMore, stringResource(R.string.show_scrollbar_title), stringResource(R.string.show_scrollbar_subtitle), s.showScrollbar, s::setShowScrollbar)
            }
            item {
                SwitchRow(Icons.Default.ViewAgenda, stringResource(R.string.show_bottom_bar_title), stringResource(R.string.show_bottom_bar_subtitle), s.showBottomBar, s::setShowBottomBar)
            }
            item {
                ChoiceRow(Icons.Default.Refresh, stringResource(R.string.frame_rate_title), stringResource(R.string.frame_rate_subtitle), frameRateOptions.label(s.frameRate.toString())) { dialog = "fps" }
            }

            item { SectionTitle(stringResource(R.string.section_sound)) }
            item {
                SwitchRow(
                    icon = Icons.Default.GraphicEq,
                    title = stringResource(R.string.hifi_mode_title),
                    subtitle = stringResource(R.string.hifi_mode_subtitle),
                    checked = s.hiFiMode,
                    onChange = s::setHiFiMode
                )
            }
            item {
                SwitchRow(
                    icon = Icons.Default.Tune,
                    title = stringResource(R.string.crossfade_title),
                    subtitle = if (s.hiFiMode) stringResource(R.string.hifi_unavailable) else stringResource(R.string.crossfade_subtitle),
                    checked = s.crossfade && s.effectsAllowed,
                    onChange = { if (s.effectsAllowed) s.setCrossfade(it) },
                    enabled = s.effectsAllowed
                )
            }
            item {
                SwitchRow(
                    icon = Icons.Default.VolumeUp,
                    title = stringResource(R.string.replaygain_title),
                    subtitle = if (s.hiFiMode) stringResource(R.string.hifi_unavailable) else stringResource(R.string.replaygain_subtitle),
                    checked = s.replayGain && s.effectsAllowed,
                    onChange = { if (s.effectsAllowed) s.setReplayGain(it) },
                    enabled = s.effectsAllowed
                )
            }
            item { AudioInfoCard() }

            item { SectionTitle(stringResource(R.string.section_now_playing)) }
            item {
                ChoiceRow(Icons.Default.PlayCircle, stringResource(R.string.player_theme_title), stringResource(R.string.player_theme_subtitle), playerThemeOptions.label(s.playerTheme)) { dialog = "player" }
            }
            item {
                SwitchRow(Icons.Default.Whatshot, stringResource(R.string.candle_progress_title), stringResource(R.string.candle_progress_subtitle), s.candleProgress, s::setCandleProgress)
            }
            item {
                SwitchRow(Icons.Default.Info, stringResource(R.string.show_codec_info_title), stringResource(R.string.show_codec_info_subtitle), s.showCodecInfo, s::setShowCodecInfo)
            }
        }
    }

    when (dialog) {
        "lang" -> ChoiceDialog(stringResource(R.string.language_title), languageOptions, s.language, s::setLanguage) { dialog = null }
        "theme" -> ChoiceDialog(stringResource(R.string.theme_title), themeOptions, s.theme, s::setTheme) { dialog = null }
        "player" -> ChoiceDialog(stringResource(R.string.player_theme_title), playerThemeOptions, s.playerTheme, s::setPlayerTheme) { dialog = null }
        "fps" -> ChoiceDialog(stringResource(R.string.frame_rate_title), frameRateOptions, s.frameRate.toString(), { fps -> s.setFrameRate(fps.toInt()) }) { dialog = null }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(shape = cardShape(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), modifier = Modifier.fillMaxWidth()) { content() }
}

@Composable
private fun ChoiceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, value: String, onClick: () -> Unit) {
    SettingsCard {
        Column(Modifier.clickable(onClick = onClick).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Column { Text(title, style = MaterialTheme.typography.titleMedium); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(10.dp))
            AssistChip(onClick = onClick, label = { Text(value) })
        }
    }
}

@Composable
private fun SwitchRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    SettingsCard {
        Row(Modifier.clickable(enabled = enabled) { onChange(!checked) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
    }
}

/** Показывает, что сейчас реально происходит с аудиопотоком. */
@SuppressLint("UnsafeOptInUsageError")
@Composable
private fun AudioInfoCard() {
    val format = HiFiStatus.audioFormat
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current).get(0) ?: Locale.getDefault()
    val none = stringResource(R.string.value_none)

    val sampleRate = format?.sampleRate?.takeIf { it > 0 }
    val rateText = if (sampleRate != null) {
        stringResource(R.string.audio_rate_value, String.format(locale, "%.1f", sampleRate / 1000f))
    } else none

    val bitrate = format?.bitrate?.takeIf { it > 0 }
    val bitrateText = if (bitrate != null) {
        stringResource(R.string.audio_bitrate_value, (bitrate / 1000).toString())
    } else none

    val codec = format?.sampleMimeType?.substringAfter('/') ?: none
    val usbText = stringResource(if (HiFiStatus.usbDacConnected) R.string.usb_connected else R.string.usb_not_found)
    val bitPerfectText = stringResource(if (HiFiStatus.bitPerfectActive) R.string.state_on else R.string.state_off)

    SettingsCard {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.audio_stream_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.audio_format_line, codec, rateText, bitrateText), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.audio_usb_line, usbText), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.bit_perfect_line, bitPerfectText), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = {}, title = { Text(title) }, text = {
        Column {
            options.forEach { (value, label) ->
                Row(Modifier.fillMaxWidth().clickable { onSelect(value); onDismiss() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = value == selected, onClick = null); Spacer(Modifier.width(8.dp)); Text(label)
                }
            }
        }
    })
}

private fun List<Pair<String, String>>.label(code: String): String = firstOrNull { it.first == code }?.second ?: code

/** Форма карточек зависит от настройки «Плавные скругления». */
fun cardShape(): Shape = if (SettingsStore.smoothCorners) RoundedCornerShape(24.dp) else RoundedCornerShape(6.dp)
