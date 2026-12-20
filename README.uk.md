# BADPLAYER

[![Android Build](https://github.com/Rustikgrustik/BADPLAYER/actions/workflows/android.yml/badge.svg)](https://github.com/Rustikgrustik/BADPLAYER/actions/workflows/android.yml)

[Русский](README.md) · [English](README.en.md) · **Українська**

Нативний музичний плеєр для Android на Jetpack Compose і Media3.
Темна фіолетова тема, «скляні» картки та фон з обкладинки поточного треку.

[Завантажити APK](https://github.com/Rustikgrustik/BADPLAYER/releases/latest)

## Скриншоти

| Головна | Плеєр | Альбоми |
|:---:|:---:|:---:|
| ![Головна](docs/screenshots/home.png) | ![Плеєр](docs/screenshots/player.png) | ![Альбоми](docs/screenshots/albums.png) |

| Усі треки | Налаштування | Ladybird |
|:---:|:---:|:---:|
| ![Усі треки](docs/screenshots/tracks.png) | ![Налаштування](docs/screenshots/settings.png) | ![Браузер](docs/screenshots/browser.png) |

## Можливості

- **Локальна музика:** виконавці, альбоми, усі треки, обране, пошук по бібліотеці.
- **Відтворення:** фоновий плеєр на `MediaSessionService` (Media3 ExoPlayer), черга, shuffle/repeat, мініплеєр і повноекранна шторка плеєра.
- **Плеєр:** прогрес у вигляді «свічки» (можна вимкнути й повернути звичайний повзунок), повзунок гучності, кнопки керування, перехід між треками.
- **Обкладинки та фон:** вбудовані обкладинки з аудіофайлів, підвантаження обкладинок артистів/альбомів з інтернету, кеш; якщо обкладинки немає — показується кольорова літера-аватар. Фон підлаштовується під обкладинку поточного треку (розмиття на Android 12+).
- **Фільтр за мовою інтерфейсу:** коли мова інтерфейсу російська/українська, треки іншою мовою (RU↔UA) приховуються, а нейтральні та англомовні залишаються видимими. Мова артиста визначається локально й уточнюється онлайн (Wikidata/Deezer, з кешем).
- **Передача треків по Wi-Fi:** пошук пристроїв в одній мережі, ручне введення IP, надсилання вибраних треків з екрана «Обмін». Під час вхідної передачі показується сповіщення і діалог «Прийняти/Відхилити» (як у LocalSend); після приймання трек зберігається в `Music/BADPLAYER`.
- **Швидке надсилання треку:** довге натискання на трек в альбомі, у виконавця, в обраному та в «Усі треки» відкриває діалог надсилання на інший пристрій.
- **Вбудований браузер Ladybird:** рушій [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia), відкривається окремим екраном поверх плеєра, кнопка «Назад» повертає до плеєра. Потребує Android 11+ і `arm64-v8a`.
- **Інтерфейс:** темна тема, нижня навігація (можна приховати), налаштування заокруглень/розмиття/смуги прокрутки/частоти кадрів, теми плеєра.
- **Мови інтерфейсу:** російська, українська, англійська, давньоруська.
- **Секретний чат (прихована функція):** утримання кнопки «Перемішати» на головному екрані 5 секунд відкриває вхід за паролем. Пароль зберігається локально у вигляді хешу. Всередині — чат через DeepSeek API (потрібен власний API-ключ), історія зберігається лише на пристрої.

## Вимоги

- Android 5.0 (API 21) і новіше (плеєр).
- Вбудований браузер Ladybird потребує Android 11 (API 30) і новішого та ABI `arm64-v8a`.
- **Збірка:** JDK 17, Android SDK 34, Gradle Wrapper 8.7.

## Збірка

```bash
git clone https://github.com/Rustikgrustik/BADPLAYER.git
cd BADPLAYER
```

Вкажіть шлях до Android SDK у `local.properties`:

```properties
sdk.dir=C:\\Android\\Sdk
```

Або задайте змінну середовища `ANDROID_HOME`.

```bash
./gradlew assembleDebug
```

Готовий APK: `app/build/outputs/apk/debug/app-debug.apk`.

Для release-збірки додайте власний keystore і налаштуйте `signingConfigs` у `app/build.gradle.kts`.

## GitHub Actions

На кожен push у `main` і на pull request workflow **Android Build** збирає debug APK.
Готовий файл доступний у розділі [Actions](https://github.com/Rustikgrustik/BADPLAYER/actions) як артефакт `BADPLAYER-debug`.

## Структура проєкту

```
app/src/main/
├── java/com/example/chat/
│   ├── MainActivity.kt          # UI, підключення до MediaController, бібліотека
│   ├── PlaybackService.kt       # фонове відтворення, Hi-Fi, ефекти
│   ├── LibraryBridge.kt         # читання локальної медіатеки
│   ├── InternetArtworkFetcher.kt # підвантаження обкладинок з інтернету
│   ├── OnlineArtistLanguage.kt  # онлайн-визначення мови артиста
│   ├── TrackLanguage.kt         # фільтр треків за мовою
│   ├── secret/                  # секретний чат (пароль, DeepSeek API, історія)
│   ├── settings/                # налаштування та SharedPreferences
│   ├── transfer/                # обмін треками по Wi-Fi (discovery/HTTP)
│   └── ui/                      # Compose-екрани, плеєр, обкладинки, браузер
├── java/org/serenityos/ladybird/ # Android-порт Ladybird (Vedalia)
├── jniLibs/arm64-v8a/            # нативні бібліотеки рушія Ladybird
└── assets/ladybird-assets.zip    # вебресурси рушія
```

## Примітки

- Вбудований браузер працює на справжньому рушії Ladybird: у проєкт інтегровано Android-порт [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia 0.4.1, ліцензія BSD-2-Clause). Нативні бібліотеки рушія лежать у `app/src/main/jniLibs/arm64-v8a` і зібрані лише під `arm64-v8a`, тому браузер доступний на Android 11+ із 64-бітним ARM-процесором; на інших пристроях показується повідомлення.
- Назва пакета `com.example.chat` — історична. Її збережено для сумісності з уже встановленими збірками.

## Ліцензія

[MIT](LICENSE)

---

Проєкт розроблено за допомогою [OpenCode](https://opencode.ai) — AI-агента для розробки в терміналі.
