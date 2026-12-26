# VibeFlux Video

A modern Android video player built with **Jetpack Compose**, **AndroidX Media3 (ExoPlayer)**, and **Nextlib FFmpeg** decoders.

## Features

- **Universal Playback & Decoder Switching**: Powered by Media3 `1.10.1` and `nextlib-media3ext` (`Auto`, `Hardware`, and `Software / FFmpeg` modes) with automatic software fallback for 10-bit HEVC, AC3/EAC3, DTS, and MKV/AVI/TS containers.
- **Auto-Resume & Playback Persistence**: Saves playback position, `lastPlayedTimestamp`, and `hasBeenOpened` per video in Room (preserved across media rescans), persisting progress every 5s and on pause/stop/exit via a `NonCancellable` `Dispatchers.IO` scope so exiting never cancels DB writes. Non-forced saves ignore `0ms` positions and use a `lastKnownValidPositionMs` fallback, while an idempotent `hasReleasedPlayback` guard prevents duplicate teardown saves after `clearMediaItems()`. Loads the folder playlist and calls `setMediaItems(..., targetIndex, resumePosition)`, `prepare()`, and `play()` in a single atomic controller action using `video.id.toString()` media IDs (ignoring `MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED` and matching by `mediaId` so `NEW` badges are only cleared for the video actually played), with a 4.5-second floating **Start Over** pill.
- **Seek Thumbnail Previews**: `SeekThumbnailProvider` extracts `160×90` keyframe previews on `Dispatchers.IO` (`OPTION_CLOSEST_SYNC`, 24-frame `LruCache` bucketed at 2s, 120ms debounce) for a floating preview card above the scrubber thumb during scrubbing and fast-forward/rewind (automatically skipped for remote streams).
- **Network Streaming & Stream URL Resolution**: Dedicated **Network Stream** screen (accessible directly from the home top bar) supporting `HTTP`, `HTTPS`, `HLS (.m3u8)`, `DASH (.mpd)`, and `RTSP` URLs as well as web video pages via `StreamUrlResolver` + `OkHttpNewPipeDownloader` (**NewPipeExtractor** `v0.27.1` + **OkHttp**). Supports direct streams, live HLS manifests, muxed streams (≥ 720p), and `MergingMediaSource` for adaptive video-only + audio streams, with clipboard paste, inline validation/loading/error states, resolved title in the player top bar, and DataStore-backed recent stream history (up to 10 URLs).
- **Gesture Controls with System Edge Protection**:
  - Vertical swipe on left/right half for brightness and volume.
  - Horizontal swipe to scrub/seek and double-tap left/center/right for `-10s`, play/pause, and `+10s`.
  - Edge dead-zones (`56dp` top/bottom, `40dp` left/right) keep system notification drawer, navigation bar, and edge-back gestures separate from player controls.
- **Subtitles & Audio**: Tabbed subtitle dialog (`Tracks | Folder | Online`) with collapsible style & sync timing controls, embedded/sidecar/local/online subtitles, and a dedicated Audio Track selection sheet (`English • 5.1 • AC3`, disable audio) plus Volume Boost, Night Mode, Audio Sync, and optional background audio via `VideoPlaybackService`.
- **Picture-in-Picture (PiP) & Playback Lifecycle**: Enters PiP via the player PiP button or Home (`onUserLeaveHint`) while actively playing (never on Back press), and stops/clears playback and the foreground service when exiting the player or removing the task.
- **Media Scanner, Playlists & Library Browser**: Manual rescan walks standard video folders (`Movies`, `DCIM`, `Download`, `Videos`) and existing Room folder paths via `MediaScannerConnection.scanFile` before querying `MediaStore` so newly added videos appear immediately. Includes case-insensitive alphabetical folder sorting, real-time folder and global video search, List/Grid toggle, flicker-free Coil thumbnail caching (`thumb_${video.id}_${video.size}` keys, `crossfade(false)`, 100 MB disk cache), `#06B6D4` thumbnail playback progress bars with watched indicators, `NEW` badges for unwatched videos added within 2 days, long-press context menus (Rename, Share, Copy, Move, Add to Playlist, Info, Delete), Room-backed playlists, multi-select batch actions for both folders and videos, and long-press folder exclusion with Undo.
- **Obsidian Cyan Design System & Brand Identity**: Unified `#040A0E` / `#0D1519` / `#06B6D4` Obsidian Cyan styling across all screens, cards, top bars, dialogs, and the reusable `ObsidianSnackbarHost` (with AMOLED black support). Features a custom stylized bat-wing + play adaptive launcher icon (radial obsidian/cyan glow background, dark metallic `#0D1519` emblem with `#22D3EE` stroke & `#06B6D4` outer glow, Android 13+ monochrome themed icon) reused as rounded brand badges in the Home header (`34.dp`) and About screen (`76.dp`).

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (Material 3), Navigation Compose
- **Media**: AndroidX Media3 (`media3-exoplayer`, `media3-ui`, `media3-ui-compose`, `media3-session`, `media3-exoplayer-dash`), `nextlib-media3ext`, `NewPipeExtractor` (`v0.27.1`)
- **Persistence**: Room, DataStore Preferences
- **Networking & Images**: OkHttp, Coil (`coil-compose`, `coil-video`)
- **SDK**: `minSdk 26` (Android 8.0+), `targetSdk 35`, `compileSdk 36`, Java 17

## Project Structure

```text
app/src/main/java/com/manujayaraj/vibeflux/
├── feature/video/
│   ├── controller/       # VideoPlayerController, DecoderMode & SeekThumbnailProvider
│   ├── data/             # Media scanner, settings, Room DB, online subtitles, network/ (NewPipe + StreamUrlResolver)
│   ├── service/          # VideoPlaybackService (MediaSessionService)
│   └── ui/
│       ├── components/   # Dialogs, bottom sheets (decoder, subtitles, actions)
│       ├── screens/      # Folder list, video list, player, network stream, settings, about
│       ├── viewmodel/    # VideoViewModel & VideoPlayerViewModel
│       └── VideoStudioActivity.kt
├── ui/                   # Shared components (ObsidianSnackbarHost, etc.) & Material 3 theme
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
