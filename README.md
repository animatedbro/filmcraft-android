# FilmCraft Android (Kotlin + Jetpack Compose)

A native Android mobile clone of **FilmCraft**, built in **Kotlin**, **Jetpack Compose**, and **AndroidX Media3** (ExoPlayer + Transformer), designed specifically for one-handed & landscape Android phone ergonomics with lag-free 60/120fps performance.

## Get Your APK via GitHub Actions

1. Unzip `FilmCraft-Android.zip` and copy all files (including the hidden `.github/` folder) into your GitHub repository root.
2. Commit and push to GitHub:
   ```bash
   git add .
   git commit -m "Add FilmCraft Android app"
   git push origin main
   ```
3. Open your repository on GitHub → **Actions** tab → click the latest **Build FilmCraft Android APK** workflow run → download **FilmCraft-Android-debug-apk** or **FilmCraft-Android-release-apk** from **Artifacts**.

## Architecture Highlights

- **Exact Integer Timebase (`Timebase.kt`)**: `254,016,000,000` ticks/sec so edits never drift across 23.976, 24, 25, 29.97, 30, or 60 fps.
- **Copy-on-Write Edit Engine (`EditEngine.kt`)**: Immutable snapshots for instant Undo/Redo, Razor split, In/Out trim, Ripple delete, Speed, Color Grading, Motion Transform, Audio Mix, Titles, Markers, and `.SRT` caption export.
- **Hardware-Accelerated Media3 (`ExoPlayer` & `Transformer`)**: Smooth playback, async `LruCache` filmstrip thumbnails, real-time `ColorMatrix` preview, and MP4 (H.264/AAC) export directly to `Movies/FilmCraft`.
