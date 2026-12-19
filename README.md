# VibeFlux Video

A modern Android video player built with **Jetpack Compose**, **AndroidX Media3 (ExoPlayer)**, and **Nextlib FFmpeg** decoders.

## Features

- **Universal Playback & Decoder Switching**: Powered by Media3 `1.10.1` and `nextlib-media3ext` (`Auto`, `Hardware`, and `Software / FFmpeg` modes) with automatic software fallback for 10-bit HEVC, AC3/EAC3, DTS, and MKV/AVI/TS containers.
- **Auto-Resume & Continue Watching**: Saves playback position per video in Room (preserved across media rescans). Features a **Continue Watching** row on the home screen that launches straight into playback, and automatically resumes videos between `5s` and `95%` progress with a 5-second floating **Start Over** pill.
- **Seek Thumbnail Previews**: `SeekThumbnailProvider` extracts `160×90` keyframe previews on `Dispatchers.IO` (`OPTION_CLOSEST_SYNC`, 24-frame `LruCache` bucketed at 2s, 120ms debounce) for a floating preview card above the scrubber thumb during scrubbing and fast-forward/rewind.
- **Gesture Controls with System Edge Protection**:
  - Vertical swipe on left/right half for brightness and volume.
  - Horizontal swipe to scrub/seek and double-tap left/center/right for `-10s`, play/pause, and `+10s`.
  - Edge dead-zones (`56dp` top/bottom, `40dp` left/right) keep system notification drawer, navigation bar, and edge-back gestures separate from player controls.
- **Subtitles & Audio**: Embedded tracks, automatic sidecar detection, manual local subtitle picking, online subtitle search/download, subtitle styling, audio/subtitle sync offset controls, volume boost, night mode, and optional background audio via `VideoPlaybackService`.
- **Picture-in-Picture (PiP) & Playback Lifecycle**: Enters PiP via the player PiP button or Home (`onUserLeaveHint`) while actively playing (never on Back press), and stops/clears playback and the foreground service when exiting the player or removing the task.
- **Media Scanner & Library Browser**: Organizes device videos by folder with real-time folder and global video search, List/Grid toggle, `NEW` badges for unwatched videos added within the last 2 days, multi-select batch actions, and hidden/excluded folder controls.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (Material 3), Navigation Compose
- **Media**: AndroidX Media3 (`media3-exoplayer`, `media3-ui`, `media3-ui-compose`, `media3-session`, `media3-exoplayer-dash`), `nextlib-media3ext`
- **Persistence**: Room, DataStore Preferences
- **Networking & Images**: OkHttp, Coil (`coil-compose`, `coil-video`)
- **SDK**: `minSdk 26` (Android 8.0+), `targetSdk 35`, `compileSdk 36`, Java 17

## Project Structure

```text
app/src/main/java/com/manujayaraj/vibeflux/
├── feature/video/
│   ├── controller/       # VideoPlayerController, DecoderMode & SeekThumbnailProvider
│   ├── data/             # Media scanner, settings, Room DB, online subtitles
│   ├── service/          # VideoPlaybackService (MediaSessionService)
│   └── ui/
│       ├── components/   # Dialogs, bottom sheets (decoder, subtitles, actions)
│       ├── screens/      # Folder list, video list, player, settings, about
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
