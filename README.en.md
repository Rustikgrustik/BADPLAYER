# BADPLAYER

[![Android Build](https://github.com/Rustikgrustik/BADPLAYER/actions/workflows/android.yml/badge.svg)](https://github.com/Rustikgrustik/BADPLAYER/actions/workflows/android.yml)

[Русский](README.md) · **English** · [Українська](README.uk.md)

A native Android music player built with Jetpack Compose and Media3.
Dark purple theme, glassmorphism cards and a background made from the current track's artwork.

[Download APK](https://github.com/Rustikgrustik/BADPLAYER/releases/latest)

## Screenshots

| Home | Player | Albums |
|:---:|:---:|:---:|
| ![Home](docs/screenshots/home.png) | ![Player](docs/screenshots/player.png) | ![Albums](docs/screenshots/albums.png) |

| All tracks | Settings | Ladybird |
|:---:|:---:|:---:|
| ![All tracks](docs/screenshots/tracks.png) | ![Settings](docs/screenshots/settings.png) | ![Browser](docs/screenshots/browser.png) |

## Features

- Local music library: artists, albums, all tracks, search and favorites.
- Background playback via `MediaSessionService` (Media3 ExoPlayer).
- Hi-Fi mode: bit-perfect output, USB DAC support, codec, sample rate and bitrate display.
- Crossfade, ReplayGain and equalizer (disabled in Hi-Fi mode).
- Artwork: embedded in audio files, separate album covers, 16 MB cache; a colored letter placeholder when no artwork is available.
- Blurred artwork background on Android 12+ with a purple overlay for readability.
- Built-in Ladybird browser powered by [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia): opens as a separate screen over the player, and Back returns to the player.
- Collapsible bottom navigation bar and a compact section menu.
- Interface languages: Russian, Ukrainian, English and Old Russian.
- Theme, frame rate, blur, corner radius, player theme and other settings.

## Requirements

- Android 5.0 (API 21) or newer (the player).
- The built-in Ladybird browser requires Android 11 (API 30) or newer and the `arm64-v8a` ABI.
- **Build:** JDK 17, Android SDK 34, Gradle Wrapper 8.7.

## Build

```bash
git clone https://github.com/Rustikgrustik/BADPLAYER.git
cd BADPLAYER
```

Point `local.properties` to your Android SDK:

```properties
sdk.dir=C:\\Android\\Sdk
```

Or set the `ANDROID_HOME` environment variable.

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For a release build, add your own keystore and configure `signingConfigs` in `app/build.gradle.kts`.

## GitHub Actions

The **Android Build** workflow builds a debug APK on every push to `main` and on pull requests.
The APK is available under [Actions](https://github.com/Rustikgrustik/BADPLAYER/actions) as the `BADPLAYER-debug` artifact.

## Project structure

```
app/src/main/
├── java/com/example/chat/
│   ├── MainActivity.kt          # UI, MediaController connection, library
│   ├── PlaybackService.kt       # background playback, Hi-Fi, effects
│   ├── LibraryBridge.kt         # local media library reader
│   ├── settings/                # settings and SharedPreferences
│   └── ui/                      # Compose screens, player, artwork
├── java/org/serenityos/ladybird/ # Android port of Ladybird (Vedalia)
├── jniLibs/arm64-v8a/            # Ladybird engine native libraries
└── assets/ladybird-assets.zip    # engine web resources
```

## Notes

- The built-in browser runs on the real Ladybird engine: the Android port [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia 0.4.1, BSD-2-Clause) is integrated into the app. The engine's native libraries live in `app/src/main/jniLibs/arm64-v8a` and are built for `arm64-v8a` only, so the browser is available on Android 11+ with a 64-bit ARM CPU; other devices show a message.
- The `com.example.chat` package name is historical. It is kept for compatibility with existing installations.
- Release APKs are signed with a debug certificate and are intended for personal installation. Publishing to Google Play requires a separate release key.

## License

[MIT](LICENSE)

---

Built with [OpenCode](https://opencode.ai), an AI coding agent for the terminal.
