package com.example.chat

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.chat.audio.HiFi
import com.example.chat.audio.HiFiStatus

/**
 * Сервис фонового воспроизведения.
 *
 * MediaSessionService сам показывает медиа-уведомление, поддерживает
 * управление с экрана блокировки, из шторки и с Bluetooth-гарнитуры.
 * В систему (уведомление, локскрин, MediaSession) метаданные трека
 * не передаются — только управление воспроизведением.
 */
@SuppressLint("UnsafeOptInUsageError")
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var hiFiMode = false

    private lateinit var settingsPrefs: SharedPreferences
    private lateinit var audioManager: AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "hiFiMode") mainHandler.post { recreatePlayer() }
    }

    private var audioDeviceCallback: AudioDeviceCallback? = null

    override fun onCreate() {
        super.onCreate()

        settingsPrefs = getSharedPreferences("settings", MODE_PRIVATE)
        hiFiMode = settingsPrefs.getBoolean("hiFiMode", false)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

        val player = buildPlayer()
        exoPlayer = player
        mediaSession = buildSession(player)

        settingsPrefs.registerOnSharedPreferenceChangeListener(prefsListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = updateAudioOutput()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = updateAudioOutput()
            }
            audioDeviceCallback = callback
            audioManager.registerAudioDeviceCallback(callback, mainHandler)
        }
        updateAudioOutput()
        updateAudioFormat()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        settingsPrefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioDeviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        }
        audioDeviceCallback = null

        if (hiFiMode) HiFi.disableBitPerfect(this)
        HiFiStatus.bitPerfectActive = false
        HiFiStatus.usbDacConnected = false
        HiFiStatus.audioFormat = null

        mediaSession?.release()
        mediaSession = null
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }

    private fun buildPlayer(): ExoPlayer {
        val player = HiFi.createPlayer(this, hiFiMode)
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        player.setWakeMode(C.WAKE_MODE_LOCAL)

        var lastErrorIndex = -1
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val index = player.currentMediaItemIndex
                if (index == lastErrorIndex) return
                lastErrorIndex = index
                if (index < player.mediaItemCount - 1) {
                    val wasPlaying = player.playWhenReady
                    player.seekToNextMediaItem()
                    player.prepare()
                    if (wasPlaying) player.play()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) lastErrorIndex = -1
                updateAudioFormat()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                updateAudioFormat()
            }
        })
        return player
    }

    private fun buildSession(player: ExoPlayer): MediaSession {
        val contentIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        var pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags = pendingFlags or PendingIntent.FLAG_IMMUTABLE
        }

        return MediaSession.Builder(this, MetadataFreePlayer(player))
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, contentIntent, pendingFlags)
            )
            .build()
    }

    /**
     * Пересоздаёт ExoPlayer при включении или выключении Hi-Fi режима.
     * MediaSession остаётся прежней, поэтому MediaController в Activity
     * не отключается, а очередь, позиция и состояние воспроизведения
     * переносятся в новый плеер.
     */
    private fun recreatePlayer() {
        val newHiFi = settingsPrefs.getBoolean("hiFiMode", false)
        if (newHiFi == hiFiMode) return

        val old = exoPlayer
        val session = mediaSession
        if (old == null || session == null) {
            hiFiMode = newHiFi
            updateAudioOutput()
            return
        }

        val queue = (0 until old.mediaItemCount).map { old.getMediaItemAt(it) }
        val startIndex = old.currentMediaItemIndex.coerceIn(0, maxOf(queue.lastIndex, 0))
        val startPosition = old.currentPosition.coerceAtLeast(0L)
        val wasPlaying = old.playWhenReady
        val oldRepeatMode = old.repeatMode
        val oldShuffle = old.shuffleModeEnabled
        val oldVolume = old.volume

        hiFiMode = newHiFi
        val newPlayer = buildPlayer()
        if (queue.isNotEmpty()) {
            newPlayer.setMediaItems(queue, startIndex, startPosition)
            newPlayer.prepare()
        }
        newPlayer.repeatMode = oldRepeatMode
        newPlayer.shuffleModeEnabled = oldShuffle
        newPlayer.volume = if (newHiFi) 1f else oldVolume
        if (wasPlaying) newPlayer.play()

        exoPlayer = newPlayer
        session.setPlayer(MetadataFreePlayer(newPlayer))
        old.release()

        updateAudioOutput()
        updateAudioFormat()
    }

    /** Включает bit-perfect при Hi-Fi режиме и обновляет состояние для карточки. */
    private fun updateAudioOutput() {
        val dac = HiFi.findUsbDac(this)
        HiFiStatus.usbDacConnected = dac != null
        if (hiFiMode) {
            HiFiStatus.bitPerfectActive = HiFi.enableBitPerfect(this)
        } else {
            if (HiFiStatus.bitPerfectActive) HiFi.disableBitPerfect(this)
            HiFiStatus.bitPerfectActive = false
        }
    }

    private fun updateAudioFormat() {
        HiFiStatus.audioFormat = exoPlayer?.audioFormat
    }

    /**
     * ExoPlayer сам подмешивает в getMediaMetadata() теги из файла (ID3 и т.п.),
     * даже если MediaItem создан с пустыми метаданными. Эта обёртка скрывает их
     * от MediaSession, поэтому в системе нет ни названия, ни исполнителя, ни обложки.
     */
    @SuppressLint("UnsafeOptInUsageError")
    private class MetadataFreePlayer(player: Player) : ForwardingPlayer(player) {
        override fun getMediaMetadata(): MediaMetadata = MediaMetadata.EMPTY

        override fun getCurrentMediaItem(): MediaItem? =
            super.getCurrentMediaItem()
                ?.buildUpon()
                ?.setMediaMetadata(MediaMetadata.EMPTY)
                ?.build()
    }
}
