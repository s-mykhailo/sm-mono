# SM Mono

[Українська](README.uk.md)

A black-and-white media player for the Android lock screen and notification shade. I use a monochrome setup, and the system player takes its colors from the album art, so it stood out. SM Mono fixes that.

<p>
  <img src="docs/screenshots/lock-screen.jpg" width="250">
  <img src="docs/screenshots/app.jpg" width="250">
</p>

## How it works

Android does not let one app recolor another app's player. So SM Mono:

1. Reads the active media session of any player (YouTube Music, Spotify and so on) through a `NotificationListenerService`.
2. Desaturates the album art with a `ColorMatrix`.
3. Shows its own `MediaStyle` notification with the same track, the grayscale art and the same buttons (play/pause, next, previous, like, shuffle, repeat). Button presses are passed to the original player.
4. Optionally hides the original colored player notification.

Icons for like, shuffle, repeat and other actions are my own vector drawables.

## Setup

1. Install the APK and open SM Mono.
2. Tap "Give notification access" and enable SM Mono. If Android says "Restricted setting", go to Settings > Apps > SM Mono > ⋮ > "Allow restricted settings" and try again.
3. Allow notifications.
4. Start playing music.

If a colored card still shows next to the black-and-white one, it is usually Android's "Media resumption" card. Turn it off in Settings > Sound & vibration > Media.

## Tech

- Java, no Gradle, no dependencies
- minSdk 33, targetSdk 35
- Built with plain SDK tools: `aapt2`, `javac`, `d8`, `zipalign`, `apksigner` (see `build.sh`)

## Build

Needs JDK 17+ and Android SDK (`platforms;android-35`, `build-tools;35.0.0`).

```sh
export ANDROID_HOME=/path/to/android-sdk
export SM_KS_PASS=your-keystore-password   # a keystore is created on first run if missing
sh build.sh
```

`SM_KS` can point to an existing keystore (default: `smmono.jks`, ignored by git).

## Author

S-Mykhailo - [@savchenko_mykhailo](https://t.me/savchenko_mykhailo)

## License

All Rights Reserved. No copying, modification or redistribution without written permission. Versions up to 1.1 remain available under GPL-3.0-or-later. See [LICENSE](LICENSE).

---

## Автооновлення та автор

Сервіси автооновлюються з GitHub.

- Репозиторій: https://github.com/s-mykhailo/sm-mono
- Канал: https://t.me/s_mykhailo_dev
- Автор: https://t.me/savchenko_mykhailo
