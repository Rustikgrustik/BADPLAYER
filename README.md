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

- **Локальная музыка:** исполнители, альбомы, все треки, избранное, поиск по библиотеке.
- **Воспроизведение:** фоновый плеер на `MediaSessionService` (Media3 ExoPlayer), очередь, shuffle/repeat, мини-плеер и полноэкранная шторка плеера.
- **Плеер:** прогресс в виде «свечи» (можно выключить и вернуть обычный ползунок), слайдер громкости, кнопки управления, переход по трекам.
- **Обложки и фон:** встроенные обложки из аудиофайлов, подгрузка обложек артистов/альбомов из интернета, кэш; при отсутствии обложки показывается цветная буква-аватар. Фон подстраивается под обложку текущего трека (размытие на Android 12+).
- **Фильтр по языку интерфейса:** при русском/украинском языке скрываются треки другого языка (RU↔UA), нейтральные и англоязычные остаются видимыми. Язык артиста определяется локально и уточняется онлайн (Wikidata/Deezer, с кэшем).
- **Передача треков по Wi-Fi:** поиск устройств в одной сети, ручной ввод IP, отправка выбранных треков с экрана «Обмен». При входящей передаче показывается уведомление и диалог «Принять/Отклонить» (как в LocalSend); после приёма трек сохраняется в `Music/BADPLAYER`.
- **Быстрая отправка трека:** долгое нажатие на трек в альбоме, у исполнителя, в избранном и в «Все треки» открывает диалог отправки на другое устройство.
- **Встроенный браузер Ladybird:** движок [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia), открывается отдельным экраном поверх плеера, кнопка «Назад» возвращает в плеер. Требует Android 11+ и `arm64-v8a`.
- **Интерфейс:** тёмная тема, нижняя навигация (можно скрыть), настройка скруглений/размытия/полосы прокрутки/частоты кадров, темы плеера.
- **Языки интерфейса:** русский, украинский, английский, древнерусский.
- **Секретный чат (скрытая функция):** удержание кнопки «Перемешать» на главном экране 5 секунд открывает вход по паролю. Пароль хранится локально в виде хэша. Внутри — чат через DeepSeek API (нужен свой API-ключ), история хранится только на устройстве.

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
│   ├── InternetArtworkFetcher.kt # подгрузка обложек из интернета
│   ├── OnlineArtistLanguage.kt  # онлайн-определение языка артиста
│   ├── TrackLanguage.kt         # фильтр треков по языку
│   ├── secret/                  # секретный чат (пароль, DeepSeek API, история)
│   ├── settings/                # настройки и SharedPreferences
│   ├── transfer/                # обмен треками по Wi-Fi (discovery/HTTP)
│   └── ui/                      # Compose-экраны, плеер, обложки, браузер
├── java/org/serenityos/ladybird/ # Android-порт Ladybird (Vedalia)
├── jniLibs/arm64-v8a/            # нативные библиотеки движка Ladybird
└── assets/ladybird-assets.zip    # веб-ресурсы движка
```

## Примечания

- Встроенный браузер работает на настоящем движке Ladybird: в проект интегрирован Android-порт [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia 0.4.1, лицензия BSD-2-Clause). Нативные библиотеки движка лежат в `app/src/main/jniLibs/arm64-v8a` и собраны только под `arm64-v8a`, поэтому браузер доступен на Android 11+ с 64-битным ARM-процессором; на других устройствах показывается сообщение.
- Имя пакета `com.example.chat` — историческое. Оно сохранено для совместимости с уже установленными сборками.

## Лицензия

[MIT](LICENSE)

---

Проект разработан с помощью [OpenCode](https://opencode.ai) — AI-агента для разработки в терминале.
