# Masih Music

A personal Android music player with a classic gold & black design and a full Persian (RTL) interface.

**Programmer: Masih Bakhshpoor**

## Features

- **My Phone** — automatically scans all music stored on the device (no manual adding) and plays local files in full
- **Online** — charts & trends, search, and genre browsing with online playback
- Playlists, favourites, recently played and play queue
- Full-screen Now Playing with a real 5-band equalizer (6 presets), sleep timer and playback speed control
- Floating in-app player popup — keep controlling playback while browsing the app
- **Notification & lock-screen controls** — when a song is playing, a media card appears in the phone's notification panel and on the lock screen (previous / play-pause / next), backed by a foreground playback service, so playback continues outside the app
- Tap any song row (name, artist or cover) to play it instantly

## Tech

- Native Android (Java) WebView shell around a single-file web UI (`app/src/main/assets/index.html`)
- `MediaStore` bridge for the on-device library, with a local HTTP streaming server (Range support) for reliable local playback
- Framework `MediaSession` + foreground `MediaService` for notification / lock-screen transport controls
- Package: `com.masihbakhshpoor.masihmusic` — Min SDK 24, Target/Compile SDK 35

## Build

Open the project in Android Studio (JDK 17, Android SDK 35) and run:

```
./gradlew assembleDebug     # test APK
./gradlew bundleRelease     # signed AAB for Google Play
```

See `README-GOOGLE-PLAY.md` for the Google Play publishing checklist.

## Project structure

```
app/src/main/java/com/masihbakhshpoor/masihmusic/
  MainActivity.java      WebView shell, permission handling, JS bridges
  LocalAudioServer.java  Localhost streaming server for device audio files
  MediaService.java      Foreground service: notification & lock-screen player
  ControlRelay.java      Relays notification button presses to the player
app/src/main/assets/index.html   The complete player UI
```

---

Developed by **Masih Bakhshpoor** — Programmer (.NET & Android), Tehran.
