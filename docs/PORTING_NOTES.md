# FilmCraft Desktop-to-Android Porting Notes

## 1. Feature Inventory & Android Mapping

| Original FilmCraft Feature | Category | Android Mapping | Rationale |
|---|---|---|---|
| Integer Tick Timebase (`254,016,000,000` ticks/s) | Core Engine | **Keep as is** | Pure Kotlin `Tick` / `FrameRate` math prevents drift across 23.976/29.97/30/60fps. |
| Copy-on-Write Undo/Redo Snapshots | Core Engine | **Keep as is (bounded 100)** | Immutable MVI `EditorState` + Command stack gives instant O(1) undo/redo on mobile. |
| Multi-track Timeline (V1, V2/PiP, A1, Text, FX) | Timeline | **Redesign for touch** | Fixed center playhead with scrolling timeline beneath, pinch-to-zoom, 48dp trim handles, magnetic snap. |
| Three-point Editing (Source/Program Monitors) | Editing | **Redesign for touch** | Single Program Monitor + Photo Picker ordering + `+` end-of-track button + one-tap Split at playhead. |
| Razor, Trim, Ripple Delete, Duplicate, Speed | Editing | **Redesign for touch** | Context-aware bottom toolbar swaps to clip tools on tap; haptic feedback on snap/split/limit. |
| Slip / Slide / Dynamic J-K-L Shuttle | Editing | **Redesign for touch** | Transport bar speed cycle (`0.5x/1x/2x`), frame-step `-1f/+1f`, `SEEK_CLOSEST_SYNC` scrub. |
| Basic Color Correction (Exp, Contrast, Sat, Temp, Tint, Highlights, Shadows) | Color | **Replace with Android API (GLSL)** | Ported to OpenGL ES 3.0 `GlShaderProgram` (`Media3` `GlEffect`) for GPU preview & export. |
| 8 Built-in Creative Looks + Intensity + Vignette | Color | **Replace with Android API (GLSL)** | Implemented in the same single-pass GLSL fragment shader (no LUT file overhead). |
| RGB Curves & HSL Secondary Keying | Color | **Redesign (Reduced)** | Replaced complex desktop bezier/matte panels with touch-friendly Adjust sliders + Chroma/Luma presets. |
| Video Scopes (Luma Waveform) | Color | **Redesign for touch** | Compact toggleable Canvas luma scope inside Color bottom sheet. |
| Video Transitions (Dissolve, Dip Black/White, Slide, Zoom) | Effects | **Redesign + GLSL** | Duration/type picker in clip Transition sheet; crossfade/dip rendered via Media3 effects. |
| Motion Transform (Scale, Pos X/Y, Rotation, Opacity) | Effects | **Redesign for touch** | Direct pinch-to-zoom/rotate/drag on Preview canvas + fine sliders in Transform sheet. |
| Keyframe Value/Velocity Graphs | Effects | **Drop (v1)** | Tiny bezier handles are unusable on 6" screens; replaced with preset In/Out animations. |
| 90+ Desktop VFX & VR/360° Effects | Effects | **Redesign (Curated Mobile Set)** | Curated mobile filters/effects (Glow, Vignette, Blur/Fade, Mono, Vintage) in GLSL; VR dropped. |
| Audio Mixing (Gain dB, Fade In/Out, Mute, Solo, Ducking) | Audio | **Replace with Android API** | Media3 `AudioProcessor` + ExoPlayer volume/fade + disk-cached waveform extraction. |
| Voiceover Recording | Audio | **Replace with Android API** | Android `MediaRecorder` / `AudioRecord` with just-in-time `RECORD_AUDIO` permission & rationale. |
| BS.1770 Loudness Meter | Audio | **Redesign for touch** | Compact real-time level meter inside Audio bottom sheet. |
| Titles & Captions (Bundled Inter/Noto Serif/JetBrains Mono + SRT) | Text | **Redesign + Android Canvas** | Rendered via Android `Canvas` to GL overlay/bitmap; SRT export via Share Sheet. |
| Local Whisper Speech-to-Text / Kokoro TTS | AI/Speech | **Drop (Bundle size)** | Multi-hundred-MB model downloads unsuitable for base APK; manual timed captions + SRT kept. |
| Pure-Rust H.264/HEVC/ProRes/AV1/DNxHR Codecs | Codecs | **Replace with Android API** | `MediaCodec` hardware decoders/encoders via `Media3` `Transformer` + `DefaultEncoderFactory`. |
| Desktop Export (ProRes, MXF, OP-Atom, FTP) | Export | **Replace with Android presets** | Mobile presets: 480p–4K (clamped to `MediaCodecList`), H.264/HEVC, Social presets (9:16, 16:9, 1:1, 4:5), MediaStore Gallery. |
| FCP7 XML / FCPXML / OTIO / AAF / OMF / EDL | Interchange | **Drop (v1)** | Desktop NLE interchange not needed for mobile-first editing; projects use Room EDL + `.fcproj` JSON. |
| TCP Control Channel & MCP Server | Automation | **Drop** | Desktop agent automation protocol not applicable to sandboxed Android app. |

## 2. Desktop-to-Mobile Translation Table

| Desktop Pattern | Android Mobile Pattern |
|---|---|
| Menu bar & right-click context menus | Context-aware scrollable bottom toolbar, long-press context sheets, top-bar overflow |
| Multiple docked floating panels | Single Program Monitor canvas + expandable contextual bottom sheets (`ModalBottomSheet` / inline sheet) |
| Mouse drag & hover precision | Touch drag with `>= 48dp` handles, `SEEK_CLOSEST_SYNC` scrub, magnetic snap + `HapticFeedbackType` |
| Keyboard shortcuts (`J/K/L`, `⌘K`, `Q/W`) | Visible one-tap Split/Delete/Undo buttons, pinch-to-zoom, preview canvas direct manipulation |
| Native OS File Dialogs | Android Photo Picker (`PickMultipleVisualMedia`) + SAF `OpenMultipleDocuments` fallback (`content://` URIs only) |
| Hover tooltips | Long-press labels, `contentDescription` for TalkBack, and skippable first-run coach marks |
| Desktop CPU/RAM frame buffers | `Media3` `ExoPlayer` + `Transformer`, GLSL `GlEffect`, background 480p/540p proxy transcoding, bounded LRU caches, thermal/memory observers |
| Fixed desktop window | `WindowSizeClass` adaptive layouts (Phone Portrait, Phone Landscape, Foldable Tabletop, Tablet) |
