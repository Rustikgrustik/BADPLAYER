# Фоновое воспроизведение

## Готовый APK

В корне папки лежит `MusicPlayer.apk` — debug-сборка:

- package: `com.example.chat`;
- minSdk 21, targetSdk 34;
- подпись: Android Debug (v1 + v2).

Установка: скопировать APK на телефон и разрешить установку из неизвестных источников.
Если на телефоне уже стоит приложение с этим package, но подписанное другим ключом,
сначала удалите старую версию.

Пересобрать проект: `.\gradlew.bat assembleDebug` (нужны JDK 17 и Android SDK 34).
Готовый файл появится в `app/build/outputs/apk/debug/app-debug.apk`.

Установка через ADB:

```powershell
adb install -r -g MusicPlayer.apk
adb shell am start -n com.example.chat/.MainActivity
```

Флаг `-g` сразу выдаёт разрешение на уведомления.

## Проверено на устройстве

Samsung Galaxy A55 (SM-A556E), Android 14:

- APK устанавливается и запускается без ошибок;
- после свёртывания приложения звук продолжает играть;
- в шторке есть название, обложка, перемотка и кнопки «назад/пауза/вперёд»;
- на экране блокировки видны обложка, название и управление;
- пауза и возобновление из шторки и медиа-кнопкой синхронизируются с интерфейсом;
- название и встроенная обложка читаются из ID3-тегов файла;
- сервис работает как foreground-сервис, разрешения выданы.

На Samsung дополнительно проверьте:
Настройки → Батарея → Ограничения фоновой активности → «Спящие приложения».
Приложения из этого списка система может останавливать в фоне.

В проект добавлены:

- `PlaybackService.kt` — foreground-сервис Media3 с `ExoPlayer` и `MediaSession`.
- `MainActivity.kt` — WebView + подключение к сервису через `MediaController` + JS-мост `AndroidPlayer`; чтение ID3-тегов и обложек.
- `index.html` — интерфейс теперь управляет нативным плеером; в обычном браузере остаётся старый режим через `<audio>`.

## 1. Зависимости

В `app/build.gradle.kts`:

```kotlin
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
}
```

Если проект на Groovy (`build.gradle`):

```groovy
dependencies {
    implementation 'androidx.media3:media3-exoplayer:1.4.1'
    implementation 'androidx.media3:media3-session:1.4.1'
}
```

Нужен `compileSdk 34` или новее и `minSdk 21+`.

## 2. Разрешения

В `AndroidManifest.xml`, внутри `<manifest>`:

```xml
<uses-permission android:name="android.permission.WAKE_LOCK" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

`POST_NOTIFICATIONS` нужен для показа медиа-уведомления на Android 13+.
Приложение запросит его при запуске.

## 3. Сервис

В `AndroidManifest.xml`, внутри `<application>`:

```xml
<service
    android:name=".PlaybackService"
    android:exported="true"
    android:foregroundServiceType="mediaPlayback">
    <intent-filter>
        <action android:name="androidx.media3.session.MediaSessionService" />
    </intent-filter>
</service>
```

## 4. Стартовая Activity

В манифесте должна остаться только одна стартовая Activity:

```xml
<activity
    android:name=".MainActivity"
    android:exported="true"
    android:windowSoftInputMode="adjustResize">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>
```

`IntroActivity` из проекта удалён.

## 5. Как это работает

- Кнопка «+ Добавить музыку» открывает системный выбор аудиофайлов.
- Из файлов читаются название, исполнитель, альбом и обложка (`MediaMetadataRetriever`).
- Обложка уменьшается до 512 px и сжимается в JPEG, чтобы не перегружать Binder и уведомление.
- Выбранные файлы добавляются в нативный `ExoPlayer` (плейлист сохраняется в сервисе).
- При уходе приложения в фон сервис продолжает играть и показывает уведомление с кнопками.
- Название, исполнитель и обложка видны в уведомлении и на экране блокировки.
- Управление также работает с экрана блокировки, из шторки и с Bluetooth-гарнитуры.
- При повторном открытии приложения WebView подхватывает текущее состояние плеера.

## 6. Ограничения

- Визуализатор при нативном воспроизведении декоративный: звук идёт мимо WebView, поэтому Web Audio API его не видит.
- Если в файле нет тегов, показывается имя файла, а вместо исполнителя — «Неизвестный исполнитель».
- Поддержка тегов зависит от контейнера: MP3 (ID3), FLAC, M4A/AAC, OGG обычно читаются системным `MediaMetadataRetriever`.
- Чтение тегов и обложек выполняется в фоне при добавлении файлов; на очень больших файлах это может занять пару секунд.
- Плейлист живёт, пока работает сервис. После принудительной остановки приложения он не сохраняется.
- Если система убьёт сервис, воспроизведение остановится.
