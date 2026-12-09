package com.example.chat.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Format
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink

/** Фабрика рендереров: в Hi-Fi режиме звук не обрабатывается лишний раз. */
@SuppressLint("UnsafeOptInUsageError")
class HiFiRenderersFactory(
    context: Context,
    private val hiFi: Boolean
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return DefaultAudioSink.Builder(context)
            // Файлы 24 бит и выше не обрезаются до 16 бит при выводе.
            .setEnableFloatOutput(hiFi || enableFloatOutput)
            // Изменение скорости и тона отключаем: оно меняет сигнал.
            .setEnableAudioTrackPlaybackParams(!hiFi && enableAudioTrackPlaybackParams)
            .build()
    }
}

/**
 * Текущее состояние звукового вывода для интерфейса.
 * Сервис и Activity живут в одном процессе, поэтому объект общий.
 */
object HiFiStatus {
    var bitPerfectActive by mutableStateOf(false)
    var usbDacConnected by mutableStateOf(false)
    var audioFormat by mutableStateOf<Format?>(null)
}

@SuppressLint("UnsafeOptInUsageError")
object HiFi {

    fun createPlayer(context: Context, hiFi: Boolean): ExoPlayer =
        ExoPlayer.Builder(context, HiFiRenderersFactory(context, hiFi))
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player ->
                if (hiFi) player.volume = 1f // без программного изменения громкости
            }

    /** Находит подключённый USB-ЦАП или USB-наушники. */
    fun findUsbDac(context: Context): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET)
        }
    }

    /**
     * Просит систему передавать поток на USB-ЦАП без обработки (bit-perfect).
     * Работает на Android 14 (API 34) и новее и только если устройство и драйвер это поддерживают.
     * Возвращает true, если режим включился.
     */
    fun enableBitPerfect(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 34) return false
        val dac = findUsbDac(context) ?: return false
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        return try {
            val bitPerfect = am.getSupportedMixerAttributes(dac).firstOrNull {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            } ?: return false

            am.setPreferredMixerAttributes(attrs, dac, bitPerfect)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: UnsupportedOperationException) {
            false
        }
    }

    fun disableBitPerfect(context: Context) {
        if (Build.VERSION.SDK_INT < 34) return
        val dac = findUsbDac(context) ?: return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        try {
            am.clearPreferredMixerAttributes(attrs, dac)
        } catch (_: SecurityException) {
            // Нет доступа — режим и так не был включён.
        } catch (_: IllegalArgumentException) {
            // Устройство уже отключилось.
        } catch (_: UnsupportedOperationException) {
            // Прошивка не поддерживает API.
        }
    }
}
