package com.example.chat.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat

object SettingsStore {
    private lateinit var prefs: SharedPreferences

    private val _language = mutableStateOf("system")
    private val _theme = mutableStateOf("system")
    private val _smoothCorners = mutableStateOf(true)
    private val _disableBlur = mutableStateOf(true)
    private val _showScrollbar = mutableStateOf(true)
    private val _showBottomBar = mutableStateOf(true)
    private val _frameRate = mutableIntStateOf(60)
    private val _playerTheme = mutableStateOf("dynamic")
    private val _showCodecInfo = mutableStateOf(true)
    private val _hiFiMode = mutableStateOf(false)
    private val _crossfade = mutableStateOf(true)
    private val _replayGain = mutableStateOf(true)
    private val _candleProgress = mutableStateOf(true)

    val language: String get() = _language.value
    val theme: String get() = _theme.value
    val smoothCorners: Boolean get() = _smoothCorners.value
    val disableBlur: Boolean get() = _disableBlur.value
    val showScrollbar: Boolean get() = _showScrollbar.value
    val showBottomBar: Boolean get() = _showBottomBar.value
    val frameRate: Int get() = _frameRate.value
    val playerTheme: String get() = _playerTheme.value
    val showCodecInfo: Boolean get() = _showCodecInfo.value
    val hiFiMode: Boolean get() = _hiFiMode.value
    val crossfade: Boolean get() = _crossfade.value
    val replayGain: Boolean get() = _replayGain.value
    val candleProgress: Boolean get() = _candleProgress.value

    /** Вызвать один раз в MainActivity.onCreate до setContent. */
    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val storedLanguage = prefs.getString("language", "system")!!
        _language.value = if (storedLanguage in LANGUAGE_OPTIONS) {
            storedLanguage
        } else {
            // Язык мог быть убран из списка доступных — возвращаемся к системному.
            prefs.edit().putString("language", "system").apply()
            "system"
        }
        _theme.value = prefs.getString("theme", "system")!!
        _smoothCorners.value = prefs.getBoolean("smoothCorners", true)
        _disableBlur.value = prefs.getBoolean("disableBlur", true)
        _showScrollbar.value = prefs.getBoolean("showScrollbar", true)
        _showBottomBar.value = prefs.getBoolean("showBottomBar", true)
        _frameRate.value = prefs.getInt("frameRate", 60)
        _playerTheme.value = prefs.getString("playerTheme", "dynamic")!!
        _showCodecInfo.value = prefs.getBoolean("showCodecInfo", true)
        _hiFiMode.value = prefs.getBoolean("hiFiMode", false)
        _crossfade.value = prefs.getBoolean("crossfade", true)
        _replayGain.value = prefs.getBoolean("replayGain", true)
        _candleProgress.value = prefs.getBoolean("candleProgress", true)

        AppCompatDelegate.setApplicationLocales(
            if (_language.value == "system") LocaleListCompat.getEmptyLocaleList()
            else LocaleListCompat.forLanguageTags(_language.value)
        )
    }

    fun setLanguage(value: String) {
        _language.value = value
        prefs.edit().putString("language", value).apply()
        AppCompatDelegate.setApplicationLocales(
            if (value == "system") LocaleListCompat.getEmptyLocaleList()
            else LocaleListCompat.forLanguageTags(value)
        )
    }

    fun setTheme(value: String) {
        _theme.value = value
        prefs.edit().putString("theme", value).apply()
    }

    fun setSmoothCorners(value: Boolean) {
        _smoothCorners.value = value
        prefs.edit().putBoolean("smoothCorners", value).apply()
    }

    fun setDisableBlur(value: Boolean) {
        _disableBlur.value = value
        prefs.edit().putBoolean("disableBlur", value).apply()
    }

    fun setShowScrollbar(value: Boolean) {
        _showScrollbar.value = value
        prefs.edit().putBoolean("showScrollbar", value).apply()
    }

    fun setShowBottomBar(value: Boolean) {
        _showBottomBar.value = value
        prefs.edit().putBoolean("showBottomBar", value).apply()
    }

    fun setFrameRate(value: Int) {
        _frameRate.value = value
        prefs.edit().putInt("frameRate", value).apply()
    }

    fun setPlayerTheme(value: String) {
        _playerTheme.value = value
        prefs.edit().putString("playerTheme", value).apply()
    }

    fun setShowCodecInfo(value: Boolean) {
        _showCodecInfo.value = value
        prefs.edit().putBoolean("showCodecInfo", value).apply()
    }

    fun setHiFiMode(value: Boolean) {
        _hiFiMode.value = value
        prefs.edit().putBoolean("hiFiMode", value).apply()
    }

    fun setCrossfade(value: Boolean) {
        _crossfade.value = value
        prefs.edit().putBoolean("crossfade", value).apply()
    }

    fun setReplayGain(value: Boolean) {
        _replayGain.value = value
        prefs.edit().putBoolean("replayGain", value).apply()
    }

    fun setCandleProgress(value: Boolean) {
        _candleProgress.value = value
        prefs.edit().putBoolean("candleProgress", value).apply()
    }

    /** Эффекты разрешены, только если Hi-Fi режим выключен. */
    val effectsAllowed: Boolean get() = !_hiFiMode.value
}

// Коды; локализованные подписи добавляются в SettingsScreen через stringResource.
val LANGUAGE_OPTIONS = listOf("system", "ru", "uk", "en", "ru-XC")
val THEME_OPTIONS = listOf("system", "light", "dark")
val PLAYER_THEME_OPTIONS = listOf("dynamic", "accent")
val FRAME_RATE_OPTIONS = listOf(60, 120)
