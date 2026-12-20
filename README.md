# VibeFlux Video

A modern Android video player built with **Jetpack Compose**, **AndroidX Media3 (ExoPlayer)**, and **Nextlib FFmpeg** decoders.

## Features

- **Universal Playback & Decoder Switching**: Powered by Media3 `1.10.1` and `nextlib-media3ext` (`Auto`, `Hardware`, and `Software / FFmpeg` modes) with automatic software fallback for 10-bit HEVC, AC3/EAC3, DTS, and MKV/AVI/TS containers.
- **Auto-Resume & Continue Watching**: Saves playback position per video in Room (preserved across media rescans). Passes `lastPlayedPositionMs` directly to `setMediaItem` before `prepare()` (guarding against `0L` overwrites on initial load) and shows a 4-second floating **Start Over** pill. The **Continue Watching** row on the home screen launches straight into playback, supports one-by-one removal with Undo, and includes a **Clear All** action.
- **Seek Thumbnail Previews**: `SeekThumbnailProvider` extracts `160×90` keyframe previews on `Dispatchers.IO` (`OPTION_CLOSEST_SYNC`, 24-frame `LruCache` bucketed at 2s, 120ms debounce) for a floating preview card above the scrubber thumb during scrubbing and fast-forward/rewind.
- **Network Streaming**: Dedicated **Network Stream** screen (via the home overflow menu) supporting `HTTP`, `HTTPS`, `HLS (.m3u8)`, and `RTSP` URLs with clipboard paste, inline validation, and DataStore-backed recent stream history.
- **Gesture Controls with System Edge Protection**:
  - Vertical swipe on left/right half for brightness and volume.
  - Horizontal swipe to scrub/seek and double-tap left/center/right for `-10s`, play/pause, and `+10s`.
  - Edge dead-zones (`56dp` top/bottom, `40dp` left/right) keep system notification drawer, navigation bar, and edge-back gestures separate from player controls.
- **Subtitles & Audio**: Tabbed subtitle dialog (`Tracks | Folder | Online`) with collapsible style & sync timing controls, embedded/sidecar/local/online subtitles, and a dedicated Audio Track selection sheet (`English • 5.1 • AC3`, disable audio) plus Volume Boost, Night Mode, Audio Sync, and optional background audio via `VideoPlaybackService`.
- **Picture-in-Picture (PiP) & Playback Lifecycle**: Enters PiP via the player PiP button or Home (`onUserLeaveHint`) while actively playing (never on Back press), and stops/clears playback and the foreground service when exiting the player or removing the task.
- **Media Scanner, Playlists & Library Browser**: Case-insensitive alphabetical folder sorting, real-time folder and global video search, List/Grid toggle, thumbnail playback progress bars with watched indicators, `NEW` badges for unwatched videos added within 2 days, long-press context menus (Rename, Share, Copy, Move, Add to Playlist, Info, Delete), Room-backed playlists, multi-select batch actions for both folders and videos, and long-press folder exclusion with Undo.
- **Obsidian Cyan Design System**: Unified `#040A0E` / `#0D1519` / `#06B6D4` Obsidian Cyan styling across all screens, cards, top bars, and dialogs (with AMOLED black support).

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
│       ├── screens/      # Folder list, video list, player, network stream, settings, about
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
