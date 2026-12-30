# 08 — Measured Benchmarks & Known Limitations

> Every figure in **Section 1** is directly measured on this workspace and `Medium_Phone_API_37.0` emulator (headless SwiftShader). Targets that have **not** been measured on physical hardware are explicitly marked **Not measured** in **Section 2**.

## 1. Measured Results

| Metric | Measured Value | Environment / Notes |
| --- | --- | --- |
| Debug cold start (`TotalTime`, `am start -W`) | `6,673 ms` | Cold boot on headless `Medium_Phone_API_37.0` (SwiftShader software rendering, debug unminified APK; not representative of physical ARM64 release) |
| Warm search latency (`"display"`, Tier 0: 41 items) | `30 ms` (Phase 1) / `41 ms` (Phase 4 share intent) | Emulator UI `elapsedMs` shown live in Search screen |
| Tier 0 indexed count (fresh emulator) | `41 items` (`26` apps + `15` settings) | Live `PackageManager` + verified Settings intents |
| Debug universal APK size (Phase 1–2, pre-ONNX) | `100 MB` | Unstripped debug, all 4 ABIs |
| Debug universal APK size (Phase 3+, with ONNX Runtime) | `244.27 MB` | Unstripped debug, all 4 ABIs |
| Release `arm64-v8a` APK size (R8 + shrinkResources) | **`64.20 MB`** (`67,315,625 B`) | Unsigned; includes `libonnxruntime.so` (`36.3 MB`), `libmlkit_google_ocr_pipeline.so` (`11.1 MB`), `libbarhopper_v3.so` (`4.9 MB`), `libsqliteJni.so` (`1.3 MB`) |
| Release `armeabi-v7a` APK size (R8) | **`48.40 MB`** (`50,749,983 B`) | Unsigned |
| Release universal APK size (R8) | **`220.25 MB`** (`230,944,851 B`) | Unsigned, all 4 ABIs |
| 64-bit 16 KB ELF + zip alignment (`arm64-v8a` & `x86_64`) | **18 / 18 PASS** (`PT_LOAD=16384`, `zip%16K=0`) | Verified via Python ELF + local file header inspection on `app-arm64-v8a-release-unsigned.apk` and `app-universal-release-unsigned.apk` |
| `:app:lintDebug` | **`0 errors, 9 warnings`** | Remaining warnings are informational (SDK/Gradle newer-version notices, `OldTargetApi`, `ObsoleteSdkInt` on `mipmap-anydpi-v26`, transitive BouncyCastle X509 unused by offline PDFBox) |
| Offline manifest audit (debug & release) | **PASS** | Zero `android.permission.INTERNET`, zero `TransportBackendDiscovery`, zero `ai.onnxruntime.TelemetryInitializer` |

### Pure-JVM Core Engine Microbenchmarks (JDK `25.0.4.1`, Windows 11 `amd64`, 12 CPUs)

Measured directly against the compiled `:core:domain` (`domain.jar`) and `:core:parser` (`parser.jar`) artifacts via `System.nanoTime()` with warmup:

| Operation | p50 | p95 | max | Iterations |
| --- | ---: | ---: | ---: | ---: |
| `NaturalLanguageQueryParser.parse` | `0.147 ms` | `0.665 ms` | `16.617 ms` | `200` |
| `EntityDetector.detect` (1 OCR block) | `0.090 ms` | `0.282 ms` | `6.215 ms` | `100` |
| `MetadataMatcher` full scan (`5,000` items) | `23.274 ms` | `109.041 ms` | `110.917 ms` | `30` |
| `QuantizedVectorMath.topK` (`10,000 × 384d` INT8) | `8.388 ms` | `17.449 ms` | `29.107 ms` | `20` |
| `QuantizedVectorMath.topK` (`10,000 × 768d` INT8) | `16.531 ms` | `32.293 ms` | `44.400 ms` | `20` |
| `DuplicateClassifier.buildGroups` (`5,000` items) | `199.738 ms` | `248.422 ms` | `248.422 ms` | `5` |

> Desktop JVM figures confirm algorithmic headroom only; physical ARM64 Android latency will differ and must be measured separately.

## 2. Not Yet Measured (Requires Physical Hardware / Large Dataset / Approved Models)

- **Physical mid-range / flagship ARM64 cold-start TTID** (Macrobenchmark target: `< 900 ms` / `< 600 ms`).
- **5,000- and 25,000-item search p50/p95, Tier 0 throughput, idle RAM, indexing peak RAM, battery drain, and 60/120 Hz scroll `FrameTimingMetric`**.
- **ONNX semantic inference latency & Recall@10** (no `.onnx` model weights are bundled in this repo).

## 3. Known Limitations & Honest Gaps

1. **Release APKs are unsigned:** No signing keystore is present; sign before device installation or store upload.
2. **ONNX model packs not bundled & text tokenization pending:** Users can import local `.onnx` files with SHA-256 verification and graph validation in `ModelPacksScreen`, and visual embeddings run when a SigLIP 2 ONNX pack is imported. Full multilingual/MiniLM text embedding inference additionally requires importing/wiring the companion `tokenizer.json` WordPiece/Unigram tokenizer.
3. **No `whisper.cpp` / speech transcription or sparse video-keyframe ML extraction:** Deferred because NDK/CMake are not installed on the host. Local audio and video playback with seeking work via Media3 `ExoPlayer` inside Peek.
4. **32-bit native library alignment:** On 32-bit `armeabi-v7a` and `x86`, `libbarhopper_v3.so` and `libmlkit_google_ocr_pipeline.so` have `PT_LOAD = 4096` (32-bit ABIs are not subject to Android's 16 KB 64-bit page-size requirement; all 18 64-bit `.so` entries are 16 KB aligned).
5. **Emulator & end-to-end QA status:** Dark-theme end-to-end QA on `Medium_Phone_API_37.0` (`app-x86_64-debug.apk`, clean `DENIED → GRANTED` post-onboarding transition) verified `200 items indexed` (`157` photos/screenshots + `26` apps + `15` settings + `1` video + `1` audio), live Media3 `AudioPeekContent` WAV playback (`test_tone_440hz.wav` progressing cleanly), post-scan duplicate groups (`Exact (8)`, `Resized (15)`, `Similar (43)`), `Sensitive-data audit` masked detection (`API••••••test` on `Screenshot_api_debug_padded.png`), and `RedactionScreen` auto-suggested blackout region (with descender padding fix applied). Smoke-test biometric prompt hardware, widget pinning, Quick Settings tile, and physical camera/file workflows on a physical Android device before store launch.
6. **Non-deprecated Compose API polish:** Three minor Kotlin deprecation warnings remain (`BasicTextField(value=...)` in `OmniComponents.kt`, `Slider(value=...)` in `MediaPeekContent.kt`, `rememberModalBottomSheetState` in `SearchScreen.kt`); all compile cleanly and behave properly on Compose BOM `2026.12.00`.
7. **Target SDK 36 & `READ_MEDIA_*` Play policy:** `targetSdk = 36` (`compileSdk = 37.1`); Google Play distribution requires completing the Photo/Video permissions declaration.
8. **Git commits:** Repository files are staged (`git add .`) but uncommitted because `git config user.name` and `user.email` are unset on the host.
9. **Windows companion UI:** Only portable contracts ([cross-platform-contract.md](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/docs/cross-platform-contract.md)) and pure-JVM `:core:domain` / `:core:parser` modules exist; no .NET 8 Windows UI is implemented.
10. **Backup & cloud transfer:** `android:allowBackup="false"` and `android:fullBackupContent="false"` protect local indexed metadata from cloud backup.
