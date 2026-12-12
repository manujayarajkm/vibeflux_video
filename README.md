# VibeFlux Video

A modern Android video player built with **Jetpack Compose**, **AndroidX Media3 (ExoPlayer)**, and **Nextlib FFmpeg** decoders.

## Features

- **Universal Playback & Decoder Switching**: Powered by Media3 `1.10.1` and `nextlib-media3ext` (`Auto`, `Hardware`, and `Software / FFmpeg` modes) with automatic software fallback for 10-bit HEVC, AC3/EAC3, DTS, and MKV/AVI/TS containers.
- **Resume Playback**: Saves playback position per video in Room (preserved across media rescans), with a **Resume Playback** dialog and an in-player **Start from beginning** action.
- **Gesture Controls with System Edge Protection**:
  - Vertical swipe on left/right half for brightness and volume.
  - Horizontal swipe to scrub/seek and double-tap left/center/right for `-10s`, play/pause, and `+10s`.
  - Edge dead-zones (`56dp` top/bottom, `40dp` left/right) keep system notification drawer, navigation bar, and edge-back gestures separate from player controls.
- **Subtitles & Audio**: Supports embedded tracks, automatic sidecar detection, manual local subtitle picking, online subtitle search/download, and audio/subtitle sync offset controls.
- **Picture-in-Picture (PiP)**: Auto-enters PiP when leaving the player during active playback.
- **Media Scanner & Folder Browser**: Organizes device videos by folder with hidden/excluded folder controls and DataStore-backed preferences.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (Material 3), Navigation Compose
- **Media**: AndroidX Media3 (`media3-exoplayer`, `media3-ui`, `media3-session`, `media3-exoplayer-dash`), `nextlib-media3ext`
- **Persistence**: Room, DataStore Preferences
- **Networking & Images**: OkHttp, Coil (`coil-compose`, `coil-video`)
- **SDK**: `minSdk 33` (Android 13+), `targetSdk 35`, `compileSdk 36`, Java 17

## Project Structure

```text
app/src/main/java/com/manujayaraj/vibeflux/
├── feature/video/
│   ├── controller/       # VideoPlayerController & DecoderMode
│   ├── data/             # Media scanner, settings, Room DB, online subtitles
│   └── ui/
│       ├── components/   # Dialogs, bottom sheets (decoder, subtitles, actions)
│       ├── screens/      # Folder list, video list, player, scanner settings
│       ├── viewmodel/    # VideoViewModel & VideoPlayerViewModel
│       └── VideoStudioActivity.kt
├── ui/                   # Shared components & Material 3 theme
└── util/                 # Network utilities
```

## Building

### Debug APK
```bash
./gradlew assembleDebug
```

### Release APKs (R8 + ABI Splits)
Release builds use R8 code shrinking, resource shrinking, and ABI splits (`arm64-v8a`, `armeabi-v7a`, plus a universal APK):
```bash
./gradlew assembleRelease
```
Outputs are generated under `app/build/outputs/apk/release/`:
- `app-arm64-v8a-release.apk`
- `app-armeabi-v7a-release.apk`
- `app-universal-release.apk`

> **Note:** Release builds currently use the debug signing config in `app/build.gradle.kts` for local sideloading. Configure a release keystore before publishing.

### Unit Tests
```bash
./gradlew testDebugUnitTest
```
