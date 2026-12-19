# BADPLAYER

[![Android Build](https://github.com/Rustikgrustik/BADPLAYER/actions/workflows/android.yml/badge.svg)](https://github.com/Rustikgrustik/BADPLAYER/actions/workflows/android.yml)

**Русский** · [English](README.en.md) · [Українська](README.uk.md)

Нативный музыкальный плеер для Android на Jetpack Compose и Media3.
Тёмная фиолетовая тема, «стеклянные» карточки и фон из обложки текущего трека.

[Скачать APK](https://github.com/Rustikgrustik/BADPLAYER/releases/latest)

## Скриншоты

| Главная | Плеер | Альбомы |
|:---:|:---:|:---:|
| ![Главная](docs/screenshots/home.png) | ![Плеер](docs/screenshots/player.png) | ![Альбомы](docs/screenshots/albums.png) |

| Все треки | Настройки | Ladybird |
|:---:|:---:|:---:|
| ![Все треки](docs/screenshots/tracks.png) | ![Настройки](docs/screenshots/settings.png) | ![Браузер](docs/screenshots/browser.png) |

## Возможности

- Локальная музыка: исполнители, альбомы, все треки, поиск, избранное.
- Фоновое воспроизведение через `MediaSessionService` (Media3 ExoPlayer).
- Hi-Fi режим: bit-perfect вывод, поддержка USB-ЦАП, отображение кодека, частоты и битрейта.
- Кроссфейд, ReplayGain и эквалайзер (отключаются в Hi-Fi режиме).
- Обложки: встроенные в аудиофайл, отдельные обложки альбомов, кэш на 16 МБ; при отсутствии обложки — цветная буква.
- Фон из обложки с размытием на Android 12+ и фиолетовым затемнением для читаемости.
- Встроенный браузер Ladybird на движке из [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia): открывается отдельным экраном поверх плеера, кнопка «Назад» возвращает в плеер.
- Скрываемая нижняя панель навигации и компактное меню разделов.
- Языки интерфейса: русский, украинский, английский и древнерусский.
- Настройки темы, частоты кадров, размытия, скруглений, темы плеера и другое.

## Требования

- Android 5.0 (API 21) и выше (плеер).
- Встроенный браузер Ladybird требует Android 11 (API 30) и выше и ABI `arm64-v8a`.
- **Сборка:** JDK 17, Android SDK 34, Gradle Wrapper 8.7.

## Сборка

```bash
git clone https://github.com/Rustikgrustik/BADPLAYER.git
cd BADPLAYER
```

Укажите путь к Android SDK в `local.properties`:

```properties
sdk.dir=C:\\Android\\Sdk
```

Или задайте переменную окружения `ANDROID_HOME`.

```bash
./gradlew assembleDebug
```

Готовый APK: `app/build/outputs/apk/debug/app-debug.apk`.

Для release-сборки добавьте свой keystore и настройте `signingConfigs` в `app/build.gradle.kts`.

## GitHub Actions

На каждый push в `main` и на pull request workflow **Android Build** собирает debug APK.
Готовый файл доступен в разделе [Actions](https://github.com/Rustikgrustik/BADPLAYER/actions) как артефакт `BADPLAYER-debug`.

## Структура проекта

```
app/src/main/
├── java/com/example/chat/
│   ├── MainActivity.kt          # UI, подключение к MediaController, библиотека
│   ├── PlaybackService.kt       # фоновое воспроизведение, Hi-Fi, эффекты
│   ├── LibraryBridge.kt         # чтение локальной медиатеки
│   ├── settings/                # настройки и SharedPreferences
│   └── ui/                      # Compose-экраны, плеер, обложки
├── java/org/serenityos/ladybird/ # Android-порт Ladybird (Vedalia)
├── jniLibs/arm64-v8a/            # нативные библиотеки движка Ladybird
└── assets/ladybird-assets.zip    # веб-ресурсы движка
```

## Примечания

- Встроенный браузер работает на настоящем движке Ladybird: в проект интегрирован Android-порт [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia 0.4.1, лицензия BSD-2-Clause). Нативные библиотеки движка лежат в `app/src/main/jniLibs/arm64-v8a` и собраны только под `arm64-v8a`, поэтому браузер доступен на Android 11+ с 64-битным ARM-процессором; на других устройствах показывается сообщение.
- Имя пакета `com.example.chat` — историческое. Оно сохранено для совместимости с уже установленными сборками.
- APK в релизах подписан отладочным сертификатом и предназначен для личной установки. Для публикации в Google Play нужен отдельный release-ключ.

## Лицензия

[MIT](LICENSE)

---

Проект разработан с помощью [OpenCode](https://opencode.ai) — AI-агента для разработки в терминале.
