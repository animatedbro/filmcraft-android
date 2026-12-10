# FilmCraft Android

A native, mobile-first non-linear video editor (NLE) for Android, redesigned from the ground up in **Kotlin**, **Jetpack Compose (Material 3)**, **Hilt**, **Room**, **DataStore**, and **AndroidX Media3** (`ExoPlayer`, `Transformer`, `Effect` / OpenGL ES 3.0 GLSL).

## Features

- **Home / Projects Hub**: Responsive grid of project cards with thumbnails, duration, last-edited timestamp, search & sort, long-press context menu (rename, duplicate, delete), and empty state CTA.
- **Android-Native Media Import**: Uses the Android Photo Picker (`PickMultipleVisualMedia`) with multi-select ordering and Storage Access Framework (`OpenMultipleDocuments`) fallback using persistable `content://` URIs — no broad storage permissions required.
- **Mobile-First Editor**:
  - **Program Monitor**: Tap to play/pause, safe-area guides, aspect-ratio-aware letterboxing (`9:16`, `16:9`, `1:1`, `4:5`), pinch/drag/rotate directly on the preview canvas, frame-step (`-1f` / `+1f`), loop, and fullscreen preview.
  - **Custom Canvas Multi-Track Timeline**: Fixed center playhead with momentum fling scrolling, pinch-to-zoom time scale, virtualized thumbnail strips & audio waveforms, draggable 48dp trim handles with haptic ticks, magnetic snapping, ripple-edit toggle, multi-select bulk actions, and `+` end-of-track add button.
  - **Context-Aware Bottom Toolbar & Sheets**: Swaps between Root tools (Edit, Audio, Text, Overlay, Effects, Filters, Captions, Canvas, Speed, Adjust) and Clip tools (Split, Trim, Speed, Volume, Animation, Transition, Crop, Rotate, Flip, Freeze Frame, Duplicate, Delete, Replace, Adjust).
- **OpenGL ES 3.0 GLSL Color & Filter Engine**: Single-pass GPU shader implementing exposure, contrast, saturation, temperature, tint, highlights, shadows, vignette, and 8 built-in Creative Looks for both real-time preview and Media3 `Transformer` export.
- **Background Foreground-Service Export**: Runs via `Media3` `Transformer` inside a `mediaProcessing` Foreground Service + `WorkManager` with live progress notification, ETA, cancel, thermal/battery checks, `MediaCodecList` capability clamping, and atomic `IS_PENDING` MediaStore publishing to `Movies/FilmCraft`.
- **Adaptive Layouts & Accessibility**: Supports Phone Portrait, Phone Landscape, Foldables, and Tablets via `WindowSizeClass`, TalkBack labels, RTL, English + Hindi strings, and dynamic Material You theming (dark editor default).

## Architecture

```text
:app (MainActivity, Navigation, Hilt, Baseline Profile)
 ├── :feature:home      (Project grid, search/sort, new project flow)
 ├── :feature:editor    (MVI EditorViewModel, Canvas timeline, Preview, Bottom sheets)
 ├── :feature:export    (Export config, Social presets, Foreground service status)
 ├── :feature:settings  (DataStore preferences, Cache manager, Privacy, Licenses)
 ├── :engine            (Media3 ExoPlayer/Transformer, GLSL GlEffect, Proxy, Waveform, ExportService)
 ├── :data              (Room DB + migrations, Repositories, DataStore Settings)
 ├── :core:ui           (Material 3 theme, Inter/NotoSerif/JetBrainsMono fonts, shared UI)
 ├── :core:model        (Pure Kotlin Tick timebase, Project/Track/Clip/Effect EDL models)
 └── :core:common       (Dispatcher qualifiers, AppResult, Thermal/Memory monitors)
```

## How to Build

### GitHub Actions (Zero Manual Steps)
1. Unzip this project and copy all files (including `.github/`) into your GitHub repository root.
2. Push to `origin`:
   ```bash
   git add .
   git commit -m "Add FilmCraft Android"
   git push origin main
   ```
3. Open **Actions → Android CI — Build & Test** and download `app-debug-apks` or `app-release-apks` from **Artifacts**.
*(Note: Because binary `gradle-wrapper.jar` is omitted from source archives, the CI workflow automatically generates it via `gradle/actions/setup-gradle` and `gradle wrapper` before running `./gradlew`.)*

### Local / Android Studio
```bash
gradle wrapper --gradle-version 8.9
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

## Signing
Release builds automatically use `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` if configured in GitHub Secrets, and gracefully fall back to the debug keystore when absent so CI never fails.

## Known Limitations
- **On-device Whisper / Kokoro TTS**: Dropped from the mobile APK to avoid multi-hundred-MB neural model downloads; manual timed captions and `.SRT` export are included.
- **Desktop NLE Interchange (FCPXML / AAF / OMF / EDL)**: Deferred from v1 mobile release; projects persist locally via Room EDL.
- **Keyframe Velocity Bezier Graphs**: Replaced with mobile-friendly In/Out animation presets and direct on-canvas transforms.
