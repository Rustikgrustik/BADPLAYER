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

- Локальна музика: виконавці, альбоми, усі треки, пошук, обране.
- Фонове відтворення через `MediaSessionService` (Media3 ExoPlayer).
- Hi-Fi режим: bit-perfect вивід, підтримка USB-ЦАП, відображення кодека, частоти та бітрейту.
- Кроссфейд, ReplayGain та еквалайзер (вимикаються в Hi-Fi режимі).
- Обкладинки: вбудовані в аудіофайл, окремі обкладинки альбомів, кеш на 16 МБ; якщо обкладинки немає — кольорова літера.
- Фон з обкладинки з розмиттям на Android 12+ і фіолетовим затемненням для читабельності.
- Вбудований браузер Ladybird на рушії з [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia): відкривається окремим екраном поверх плеєра, кнопка «Назад» повертає до плеєра.
- Приховувана нижня панель навігації та компактне меню розділів.
- Мови інтерфейсу: російська, українська, англійська та давньоруська.
- Налаштування теми, частоти кадрів, розмиття, заокруглень, теми плеєра тощо.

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
│   ├── settings/                # налаштування та SharedPreferences
│   └── ui/                      # Compose-екрани, плеєр, обкладинки
├── java/org/serenityos/ladybird/ # Android-порт Ladybird (Vedalia)
├── jniLibs/arm64-v8a/            # нативні бібліотеки рушія Ladybird
└── assets/ladybird-assets.zip    # вебресурси рушія
```

## Примітки

- Вбудований браузер працює на справжньому рушії Ladybird: у проєкт інтегровано Android-порт [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia 0.4.1, ліцензія BSD-2-Clause). Нативні бібліотеки рушія лежать у `app/src/main/jniLibs/arm64-v8a` і зібрані лише під `arm64-v8a`, тому браузер доступний на Android 11+ із 64-бітним ARM-процесором; на інших пристроях показується повідомлення.
- Назва пакета `com.example.chat` — історична. Її збережено для сумісності з уже встановленими збірками.
- APK у релізах підписано налагоджувальним сертифікатом і призначено для особистого встановлення. Для публікації в Google Play потрібен окремий release-ключ.

## Ліцензія

[MIT](LICENSE)

---

Проєкт розроблено за допомогою [OpenCode](https://opencode.ai) — AI-агента для розробки в терміналі.
