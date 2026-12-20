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

- **Local music library:** artists, albums, all tracks, favorites, and library search.
- **Playback:** background player via `MediaSessionService` (Media3 ExoPlayer), queue, shuffle/repeat, mini player and full-screen player sheet.
- **Player UI:** candle-style progress bar (can be switched back to a normal slider), volume slider, playback controls, track navigation.
- **Artwork and background:** embedded audio artwork, online artist/album artwork lookup, cache; when artwork is missing a colored letter avatar is shown. The background adapts to the current track artwork (blur on Android 12+).
- **UI-language track filter:** when the UI language is Russian/Ukrainian, tracks in the other language (RU↔UA) are hidden while neutral/English tracks remain visible. Artist language is detected locally and refined online (Wikidata/Deezer, cached).
- **Wi-Fi track transfer:** device discovery on the same network, manual IP input, and sending selected tracks from the Transfer screen. Incoming transfers show a notification and an Accept/Decline dialog (LocalSend-style); accepted tracks are saved to `Music/BADPLAYER`.
- **Quick track sharing:** long-press a track in an album, artist list, favorites, or All Tracks to send it to another device.
- **Built-in Ladybird browser:** engine from [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia), opens as a separate screen over the player, Back returns to the player. Requires Android 11+ and `arm64-v8a`.
- **Interface:** dark theme, bottom navigation (can be hidden), corner radius/blur/scrollbar/frame rate settings, player theme.
- **Interface languages:** Russian, Ukrainian, English, Old Russian.
- **Secret chat (hidden feature):** holding the **Shuffle** button on the home screen for 5 seconds opens a password-protected entry. The password is stored locally as a hash. Inside is a chat powered by the DeepSeek API (bring your own API key); chat history is stored only on the device.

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
│   ├── InternetArtworkFetcher.kt # online artwork lookup
│   ├── OnlineArtistLanguage.kt  # online artist-language detection
│   ├── TrackLanguage.kt         # track language filter
│   ├── secret/                  # secret chat (password, DeepSeek API, history)
│   ├── settings/                # settings and SharedPreferences
│   ├── transfer/                # Wi-Fi track transfer (discovery/HTTP)
│   └── ui/                      # Compose screens, player, artwork, browser
├── java/org/serenityos/ladybird/ # Android port of Ladybird (Vedalia)
├── jniLibs/arm64-v8a/            # Ladybird engine native libraries
└── assets/ladybird-assets.zip    # engine web resources
```

## Notes

- The built-in browser runs on the real Ladybird engine: the Android port [kleops9/ladybird-android](https://github.com/kleops9/ladybird-android) (Vedalia 0.4.1, BSD-2-Clause) is integrated into the app. The engine's native libraries live in `app/src/main/jniLibs/arm64-v8a` and are built for `arm64-v8a` only, so the browser is available on Android 11+ with a 64-bit ARM CPU; other devices show a message.
- The `com.example.chat` package name is historical. It is kept for compatibility with existing installations.

## License

[MIT](LICENSE)

---

Built with [OpenCode](https://opencode.ai), an AI coding agent for the terminal.
