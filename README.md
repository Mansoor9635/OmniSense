# OmniSense

**Universal, privacy-first, offline-first Android device search & on-device AI workspace.**

Find photos by describing them, screenshots by OCR text, PDFs, code, archives, audio, apps, and Android settings locally — plus optional on-device **Stable Diffusion 1.5** image creation. Zero accounts, zero ads, zero tracking, and zero cloud uploads.

---

## Download (`v0.2.0`)

Install directly on Android 8.0+ (`API 26+`) phones (`Create` / SD 1.5 requires `arm64-v8a`, Android 9+, ~7–8 GB RAM):

| Build | Flavor | Recommended For | Size | Download |
| --- | --- | --- | ---: | --- |
| **`connected` `arm64-v8a` APK** | Auto HTTPS model setup | Modern 64-bit Android phones *(recommended)* | **108.55 MB** | [Download `app-connected-arm64-v8a-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.2.0/app-connected-arm64-v8a-release.apk) |
| **`connected` Universal APK** | Auto HTTPS model setup | All ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) | **264.60 MB** | [Download `app-connected-universal-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.2.0/app-connected-universal-release.apk) |
| **`offline` `arm64-v8a` APK** | Zero `INTERNET` permission | Strict air-gapped offline phones | **108.55 MB** | [Download `app-offline-arm64-v8a-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.2.0/app-offline-arm64-v8a-release.apk) |
| **Play App Bundle (`.aab`)** | `connected` release | Google Play Internal / Closed Testing | **118.98 MB** | [Download `app-connected-release.aab`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.2.0/app-connected-release.aab) |

> Browse release notes and older versions on the [v0.2.0 Releases page](https://github.com/Mansoor9635/OmniSense/releases/tag/v0.2.0) (previous release: [v0.1.0](https://github.com/Mansoor9635/OmniSense/releases/tag/v0.1.0)).

### Release Signature & Alignment Verification
- **Scheme:** Signed release builds (APK Signature Scheme v2 / signed `.aab`)
- **Certificate SHA-256:** `54:A7:D3:AB:2F:51:32:16:9E:69:63:7D:31:AE:23:4C:E5:41:FD:35:B4:41:2D:84:B5:E7:03:E2:A4:E5:38:CA`
- **64-bit 16 KB page-size alignment:** **12 / 12 PASS** on `arm64-v8a` (including all 3 MediaPipe `.so` libraries)

---

## Screenshots

### Physical Device (`vivo I2304`, Snapdragon 8 Gen 2, Android 16) — `v0.2.0`
Captured directly from the signed `app-connected-arm64-v8a-release.apk` (zero personal photos included):

| Photo Search by Description (CLIP Ready) | Create Tab (SD 1.5 Ready) | Real On-Device SD 1.5 Output (`512×512`) |
| :---: | :---: | :---: |
| ![Photo Search Ready](docs/screenshots/v020_photo_search_ready.png) | ![Create Ready](docs/screenshots/v020_create_ready.png) | ![SD 1.5 Output](docs/screenshots/v020_sd15_generated.png) |

### Core Offline Search & Privacy UI (Emulator, Synthetic Data)

| Search Home (Dark) | Search Home (Light) | OCR Search Hit | Image Peek + OCR Boxes |
| :---: | :---: | :---: | :---: |
| ![Search Home Dark](docs/screenshots/search-home-dark.png) | ![Search Home Light](docs/screenshots/search-home-light.png) | ![OCR Search](docs/screenshots/search-ocr-dark.png) | ![Image Peek OCR](docs/screenshots/peek-ocr-dark.png) |

| Explore & Storage | Duplicates & Cleanup | Sensitive-Data Audit | Audio Peek (Media3) |
| :---: | :---: | :---: | :---: |
| ![Explore](docs/screenshots/explore-dark.png) | ![Duplicates](docs/screenshots/duplicates-dark.png) | ![Privacy Audit](docs/screenshots/privacy-audit-dark.png) | ![Audio Peek](docs/screenshots/audio-peek-dark.png) |

---

## What's New in `v0.2.0`

- **Offline Text-to-Image Photo Retrieval (`CLIP ViT-B/32`, MIT, `147.0 MB`):** Search photos just by describing them (e.g., `"sunset mountains"`, `"dog on beach"`, `"red car"`). Pure-Kotlin Byte-Level BPE tokenizer (`ClipBpeTokenizer`), dual ONNX Runtime encoders (`vision_model_uint8.onnx` + `text_model_uint8.onnx`), automatic background photo embedding into Room (`512`-dim INT8, `~516 B/photo`), and progressive Layer 3 **`Visual match`** fusion right inside **Search** and **Visual Search → Similar**.
- **Automatic AI Model Manager (No Manual File Picking):** One-tap setup from **Settings → Index & Privacy Hub → AI models & storage** with conservative device capability tiers (`A`–`D`), HTTP `Range` resume, streaming SHA-256 verification before install, metered-network confirmation, atomic swap/rollback, Pause/Resume/Cancel, and clean removal preserving creations.
- **Verified Non-Gated Hugging Face Registry (all pinned SHA-256):**
  1. **Photo Search by Description** — `Xenova/clip-vit-base-patch32` (`147.0 MB`, MIT)
  2. **Smart Search (English)** — `Xenova/all-MiniLM-L6-v2` (`22.1 MB`, Apache-2.0, WordPiece + ONNX masked mean pooling)
  3. **Smart Search (100+ Languages)** — `Xenova/multilingual-e5-small` (`128.9 MB`, MIT)
  4. **Visual Similarity** — `onnx-community/siglip2-base-patch16-224-ONNX` (`90.2 MB`, Apache-2.0)
  5. **Image Creation (SD 1.5)** — `cuesetac/sd15-mediapipe` (`1.93 GB`, CreativeML OpenRAIL-M, OpenRAIL-M license acceptance dialog)
  *(Apple `MobileCLIP` / `MobileCLIP2` are intentionally excluded due to non-commercial licensing.)*
- **On-Device Image Creation (`:feature:create`, MediaPipe SD 1.5):** Real `512×512` generation with step-by-step progress, `Fast` (12) / `Balanced` (20) / `High quality` (28) presets, seed reuse, style chips, local creation gallery, PNG/JPEG export to `Pictures/OmniSense`, and honest Photo Picker redaction gating (no fake AI image-to-image filters).
- **Dual Distribution Flavors (`connected` / `offline`):** `connected` strictly allowlists HTTPS model downloads to `huggingface.co` / `hf.co` (`cleartextTrafficPermitted="false"`); `offline` strips `android.permission.INTERNET` completely.
- **Four Real-Device Production Fixes Caught on `vivo I2304`:**
  1. Added optional `<uses-native-library android:required="false" />` entries for `libOpenCL.so`, `libOpenCL-pixel.so`, and `libOpenCL-car.so` (Android 12–16 linker namespace access).
  2. Kept Google Flogger (`com.google.common.flogger.**`) + `SourceFile,LineNumberTable` in R8 so MediaPipe `Graph.<clinit>` succeeds.
  3. Excluded `protobuf-javalite:4.26.1` in favor of `protobuf-java:4.26.1` to satisfy MediaPipe `ImageGeneratorOptions.convertToAnyProto()`.
  4. Enabled `kotlin.serialization` plugin in `:data:repository` with explicit `ListSerializer(PersistedCreation.serializer())`.
- **CI Workflow & Store Docs:** Added `.github/workflows/android-ci.yml`, production audit & acceptance matrix, competitor research, and Play Store policy / Data Safety / privacy policy drafts.

---

## Core Search & Privacy Features

- **Hybrid Local Search Engine:** Instant metadata/filename matching + SQLite FTS5 (`@Fts5` + BM25 via Room 3 + `sqlite-bundled`) + Layer 3 CLIP visual retrieval fused via Reciprocal Rank Fusion (RRF).
- **Natural-Language Query Parser:** Offline extraction of scopes, dates, sizes, and quoted phrases (e.g., `tax pdf last month over 1 mb`) with editable filter chips.
- **On-Device OCR & QR/Barcodes:** Bundled ML Kit Text Recognition & Barcode Scanning extract text, word boxes, and QR payloads offline.
- **Universal Peek Viewer:** Zoomable images with orientation-safe OCR boxes, PDFs with page navigation (PDFBox-Android), monospace code/text preview, bounded ZIP tree browser, and local audio/video playback (Media3 `ExoPlayer`).
- **Duplicates & Cleanup:** Separated **Exact** (SHA-256), **Resized** (`dHash64` + aspect ratio), and **Similar** groups with `MediaStore.createTrashRequest`.
- **Sensitive-Data Audit & Pixel-Baked Redaction:** Masks API keys, JWTs, passwords, emails, and Luhn-validated cards locally; optional **BiometricPrompt** lock; saves flattened copies to `Pictures/OmniSense Redacted`.
- **Optical Depth Design System:** Dark (`#0C0F14`) & Light (`#F6F7FA`) themes, Inter variable font (`SIL OFL 1.1`), 6 WCAG-clamped accents + dynamic color, adaptive two-pane tablet layout, keyboard shortcuts (`Ctrl+K`, `Ctrl+F`, `Ctrl+/`), `Palette` nav icon, widget, QS tile, and `ACTION_SEND` share targets.

---

## Privacy Guarantee

- **Zero accounts, zero ads, zero tracking SDKs, zero analytics, zero cloud backups** (`allowBackup="false"`, `fullBackupContent="false"`).
- **Telemetry stripped in both flavors:** `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`, and `ai.onnxruntime.TelemetryInitializer` are removed via `tools:node="remove"` and enforced automatically by `:app:verifyOfflineManifestNoInternet` and `:app:verifyOfflineReleaseManifestNoInternet`.
- **`connected` flavor:** `INTERNET` is restricted via `network_security_config.xml` (`cleartextTrafficPermitted="false"`) exclusively to user-initiated HTTPS downloads from Hugging Face (`huggingface.co` / `hf.co`). Prompts, photos, filenames, and search queries **never** leave the device.
- **`offline` flavor:** Zero `android.permission.INTERNET` permission.

---

## Hardware & Software Requirements

| Requirement | Core Search & OCR | Photo Search (`CLIP ViT-B/32`) | Image Creation (`SD 1.5`) |
| --- | --- | --- | --- |
| **Android OS** | Android 8.0+ (`API 26+`) | Android 8.0+ (`API 26+`) | Android 9.0+ (`API 28+`) |
| **CPU Architecture** | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` | `arm64-v8a` or `x86_64` | **`arm64-v8a` only** (OpenCL GPU recommended) |
| **RAM** | **3 GB+** | **3 GB+** (4 GB recommended) | **7–8 GB+ recommended** (~3.04 GB peak PSS) |
| **Free Storage** | ~200 MB | **+210 MB** (`147.0 MB` download) | **+4.8 GB** (`1.93 GB` zip + unpacked) |

---

## Measured Benchmarks

### Physical Device — `vivo I2304` (Snapdragon 8 Gen 2 / Adreno 740, Android 16 / API 36, `7.10 GB` RAM)
Signed `app-connected-arm64-v8a-release.apk`:

| Metric | Measured Value | Notes |
| --- | --- | --- |
| Cold Start TTID (`am start -W`) | **`226 ms`** (`WaitTime: 230 ms`) | Beats `< 600 ms` flagship target |
| Idle / Active RAM (`dumpsys meminfo`) | **`168.3 MB` PSS** (`285.8 MB` RSS) | Dalvik `6.3 MB`, Native `72.2 MB`, Graphics `43.0 MB` |
| Frame Timing (`dumpsys gfxinfo`, 301 frames) | **`p50=5 ms`, `p90=10 ms`, `p95=11 ms`, `p99=18 ms`** | `8` janky frames (`2.66%`) |
| CLIP ViT-B/32 Download (`147.0 MB`) | **`13.6 MB/s`** (~`15 s` incl. SHA-256) | Over Jio 5G |
| CLIP Photo Indexing (`78` real photos) | **`8,135 ms`** (**`104 ms / photo`**), **`228.7 MB` PSS** | `512`-dim INT8 (~`516 B/photo`), `0` errors |
| SD 1.5 Download (`1.93 GB`, `1,041` entries) | **`14.0–18.6 MB/s`** (~`2m 40s` incl. SHA-256 + unzip) | Over Jio 5G |
| SD 1.5 Cold OpenCL Init + Weight Load | **`32.2 s`** (`35.9 s` first run) | MediaPipe `diffuser.cc` |
| SD 1.5 Denoising (`512×512`, `12` steps) | **`808–851 ms / step`** (**`10.95 s`** total w/ VAE) | Peak **`3,110.7 MB` PSS** (`3.04 GB`); `Thermal Status: 3` on repeat runs |

### Pure-JVM Microbenchmarks (JDK `25.0.4.1`, Windows 11 `amd64`)

| Operation | p50 | p95 | Iterations |
| --- | ---: | ---: | ---: |
| `NaturalLanguageQueryParser.parse` | `0.147 ms` | `0.665 ms` | `200` |
| `EntityDetector.detect` (1 OCR block) | `0.090 ms` | `0.282 ms` | `100` |
| `MetadataMatcher` full scan (`5,000` items) | `23.274 ms` | `109.041 ms` | `30` |
| `QuantizedVectorMath.topK` (`10k × 384d` INT8) | `8.388 ms` | `17.449 ms` | `20` |
| `DuplicateClassifier.buildGroups` (`5,000` items) | `199.738 ms` | `248.422 ms` | `5` |

Full details: [08-benchmark-and-known-limitations.md](docs/08-benchmark-and-known-limitations.md).

---

## Architecture (23 Gradle Modules)

```text
OmniSense/
├── app/                     # Entry point, dual flavors (connected/offline), widget, QS tile, share targets, manifest gates
├── core/
│   ├── common/              # Dispatchers, formatters, debug-gated SafeLogger
│   ├── domain/              # Pure JVM models, ModelRegistry, RRF ranker, DuplicateClassifier, QuantizedVectorMath
│   ├── parser/              # Pure JVM NL query parser & EntityDetector
│   ├── designsystem/        # Optical Depth dark/light themes, contrast clamping, Inter variable font
│   ├── ui/                  # Reusable Compose components
│   ├── permissions/         # Full + Android 14+ partial media permissions & SAF checks
│   ├── media/               # PDFBox, EXIF, dHash64, blur heuristic, ZIP tree, pixel-baked redactor
│   ├── ml/                  # ML Kit OCR/Barcode, ONNX Runtime (CLIP/MiniLM/SigLIP2), ClipBpeTokenizer, WordPiece, ModelDownloadManager, MediaPipeImageGenEngine
│   └── index/               # Tier 0–2 indexing orchestrator
├── data/
│   ├── database/            # Room 3 + sqlite-bundled FTS5, schema v3
│   ├── repository/          # Search, CLIP embedding, model manager, SD 1.5, privacy, duplicates, settings
│   └── workers/             # WorkManager background indexing
└── feature/                 # onboarding, search, create, visualsearch, peek, explore, collections, privacy, indexing, saved, settings
```

---

## Building from Source

```powershell
# PowerShell 5.1 (Windows)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\akhte\AppData\Local\Android\Sdk"

.\gradlew.bat `
  :core:domain:test `
  :core:parser:test `
  :core:ml:testDebugUnitTest `
  :data:database:testDebugUnitTest `
  :app:verifyOfflineManifestNoInternet `
  :app:verifyOfflineReleaseManifestNoInternet `
  :app:lintConnectedDebug `
  :app:assembleConnectedRelease `
  :app:assembleOfflineRelease `
  --console=plain
```

Run `:app:bundleConnectedRelease` as a **separate** Gradle command (ABI splits are automatically disabled when `"bundle"` is in the task list). Release signing uses an optional gitignored `signing.properties` at repo root.

---

## Known Limitations

- **MediaPipe Image Generator deprecation:** Google stated in `google-ai-edge/mediapipe#6212` that `tasks-vision-image-generator` is deprecated upstream and no longer receives GPU fixes; future releases should migrate to LiteRT/ExecuTorch or `stable-diffusion.cpp`.
- **Image-to-image restyling unavailable:** `cuesetac/sd15-mediapipe.zip` omits the VAE encoder; **Create** honestly offers zero-permission local Photo Picker redaction instead of fake filters.
- **No `whisper.cpp` / speech-to-text yet:** Requires NDK/CMake (local audio/video playback & seeking work via Media3).
- **Thermal load on repeated SD 1.5 runs:** Back-to-back OpenCL generations reached Android `Thermal Status: 3` on `vivo I2304`.
- **Remaining physical-device checks before public Play launch:** `Save PNG` MediaStore verification, `BiometricPrompt`, widget pinning, Quick Settings tile, seeded QR scanning, multi-page PDF highlights, video Peek, and Google Play `READ_MEDIA_*` declaration.

---

## Documentation

- [01 — Environment & Constraints](docs/01-environment-and-constraints.md)
- [02 — UX Architecture](docs/02-ux-architecture.md)
- [03 — Optical Depth Design System](docs/03-optical-depth-design-system.md)
- [04 — Screen Wireframes](docs/04-screen-wireframes.md)
- [05 — Architecture & Dependency Gate](docs/05-architecture-and-dependencies.md)
- [06 — Open-Source Licenses & Third-Party Notices](docs/06-open-source-licenses.md)
- [07 — Build & Release Guide](docs/07-build-and-release-guide.md)
- [08 — Measured Benchmarks & Known Limitations](docs/08-benchmark-and-known-limitations.md)
- [09 — Production Audit & Feature Truth Matrix](docs/09-production-audit-and-feature-matrix.md)
- [10 — Competitor Research](docs/10-competitor-research.md)
- [11 — Play Policy, Privacy & Store Listing](docs/11-play-policy-privacy-and-store-listing.md)
- [Cross-Platform Contract (Windows .NET 8)](docs/cross-platform-contract.md)
