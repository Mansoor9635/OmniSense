# OmniSense

**Universal, privacy-first, 100% offline Android device search engine with built-in AI.**

Find photos by describing them, screenshots by OCR text, PDFs and notes by meaning, code, archives, audio, apps, and Android settings locally. All AI models come **built into the app** — zero separate downloads, zero `INTERNET` permission, zero accounts, zero ads, and zero cloud uploads.

---

## Download

Latest published GitHub Release asset (single universal APK for Android 8.0+ / `API 26+` devices covering `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`):

| Build | Size | Download |
| --- | ---: | --- |
| **OmniSense `v0.2.0` Universal APK** *(previous release with separate downloads)* | **264.60 MB** | [Download `app-connected-universal-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.2.0/app-connected-universal-release.apk) |

> On `main`, **`v0.3.0` (`versionCode = 3`)** removes Image Creation and bundles **SigLIP Base Patch16** + **BGE-small-en-v1.5** directly into a single offline universal APK (`449.47 MB`, SHA-256 `230dbbac6c19b4808d91c0fc0fca09675bce3a40634287c110a8c3df16d4ae27`) with zero `INTERNET` permission. See [Building from Source](#building-from-source) below or check the [Releases page](https://github.com/Mansoor9635/OmniSense/releases).

### Release Signature & Alignment Verification (`v0.3.0`)
- **Scheme:** APK Signature Scheme v2 (RSA-4096)
- **Certificate SHA-256:** `54:A7:D3:AB:2F:51:32:16:9E:69:63:7D:31:AE:23:4C:E5:41:FD:35:B4:41:2D:84:B5:E7:03:E2:A4:E5:38:CA`
- **64-bit 16 KB page-size alignment:** **9 / 9 PASS** on `arm64-v8a`

---

## Screenshots

### Physical Device (`vivo I2304`, Snapdragon 8 Gen 2, Android 16) — `v0.3.0`
Captured directly from the signed `app-release.apk` (zero personal photos included):

| Built-in AI Engine (Ready Offline) |
| :---: |
| ![Built-in AI engine](docs/screenshots/v030_builtin_ai_engine.png) |

### Core Offline Search & Privacy UI (Emulator, Synthetic Data)

| Search Home (Dark) | Search Home (Light) | OCR Search Hit | Image Peek + OCR Boxes |
| :---: | :---: | :---: | :---: |
| ![Search Home Dark](docs/screenshots/search-home-dark.png) | ![Search Home Light](docs/screenshots/search-home-light.png) | ![OCR Search](docs/screenshots/search-ocr-dark.png) | ![Image Peek OCR](docs/screenshots/peek-ocr-dark.png) |

| Explore & Storage | Duplicates & Cleanup | Sensitive-Data Audit | Audio Peek (Media3) |
| :---: | :---: | :---: | :---: |
| ![Explore](docs/screenshots/explore-dark.png) | ![Duplicates](docs/screenshots/duplicates-dark.png) | ![Privacy Audit](docs/screenshots/privacy-audit-dark.png) | ![Audio Peek](docs/screenshots/audio-peek-dark.png) |

---

## What's New in `v0.3.0`

- **All AI Models Built Directly Into the App (Zero Downloads, Zero `INTERNET`):** Removed the separate in-app model downloader and dual `connected`/`offline` flavors. Both ONNX models ship uncompressed (`noCompress`) inside the APK (`228.9 MB`) and unpack once on first launch into app-private storage (`filesDir/models/bundled_v1/`).
- **Removed Image Creation (SD 1.5 / MediaPipe):** Deleted `:feature:create`, `MediaPipeImageGenEngine`, `protobuf-java`, Flogger ProGuard rules, and `libOpenCL*.so` declarations. Navigation is back to **4 clean tabs**: `Search`, `Explore`, `Saved`, `Settings`.
- **Upgraded Photo Search by Description — `google/siglip-base-patch16-224` (`Apache-2.0`, `196.5 MB`):**
  - Replaces `clip-vit-base-patch32` with **Patch16** (4× finer visual patch grid, `768`-dim `pooler_output`).
  - Pure-Kotlin SentencePiece Unigram Viterbi tokenizer (`SiglipUnigramTokenizer` + compact `siglip_vocab.tsv`, verified against Python calibration token IDs).
  - Powers both **Search** (`Visual match`, calibrated `minSimilarity = 0.045f`, relative margin `0.055f`) and **Visual Search → Similar** (`minSimilarity = 0.80f`).
- **Upgraded Smart Document, PDF, Note & OCR Search — `BAAI/bge-small-en-v1.5` (`MIT`, `32.4 MB`):**
  - Replaces `all-MiniLM-L6-v2` and wires **Layer 3 semantic text indexing & retrieval** directly into progressive hybrid search (`Meaning match`).
  - Uses official **CLS pooling** (`last_hidden_state[0][0]`, `384`-dim) and query prefix `"Represent this sentence for searching relevant passages: "` (calibrated `minSimilarity = 0.56f`, relative margin `0.09f`).
- **Built-in AI Engine Status Screen:** Displays real offline readiness, live indexed counts for photos and documents/notes, `Index new items` / `Rebuild index`, and collapsed diagnostics & license info.

---

## Core Search & Privacy Features

- **Hybrid 3-Layer Local Search Engine:** Instant metadata/filename matching + SQLite FTS5 (`@Fts5` + BM25 via Room 3 + `sqlite-bundled`) + Layer 3 **SigLIP Base Patch16** & **BGE-small-en-v1.5** semantic retrieval fused via Reciprocal Rank Fusion (RRF).
- **Natural-Language Query Parser:** Offline extraction of scopes, dates, sizes, and quoted phrases (e.g., `tax pdf last month over 1 mb`) with editable filter chips.
- **On-Device OCR & QR/Barcodes:** Bundled ML Kit Text Recognition & Barcode Scanning extract text, word boxes, and QR payloads offline.
- **Universal Peek Viewer:** Zoomable images with orientation-safe OCR boxes, PDFs with page navigation (PDFBox-Android), monospace code/text preview, bounded ZIP tree browser, and local audio/video playback (Media3 `ExoPlayer`).
- **Duplicates & Cleanup:** Separated **Exact** (SHA-256), **Resized** (`dHash64` + aspect ratio), and **Similar** groups with `MediaStore.createTrashRequest`.
- **Sensitive-Data Audit & Pixel-Baked Redaction:** Masks API keys, JWTs, passwords, emails, and Luhn-validated cards locally; optional **BiometricPrompt** lock; saves flattened copies to `Pictures/OmniSense Redacted`.
- **Optical Depth Design System:** Dark (`#0C0F14`) & Light (`#F6F7FA`) themes, Inter variable font (`SIL OFL 1.1`), 6 WCAG-clamped accents + dynamic color, adaptive two-pane tablet layout, keyboard shortcuts (`Ctrl+K`, `Ctrl+F`, `Ctrl+/`), widget, QS tile, and `ACTION_SEND` share targets.

---

## Privacy Guarantee

- **Zero `android.permission.INTERNET`:** Explicitly removed with `tools:node="remove"` and enforced automatically on both debug and release merged manifests by `:app:verifyOfflineManifestNoInternet` and `:app:verifyOfflineReleaseManifestNoInternet`.
- **Zero telemetry, ads, accounts, or cloud backups:** `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`, and `ai.onnxruntime.TelemetryInitializer` are stripped; `allowBackup="false"`, `fullBackupContent="false"`.
- **Zero unused `libOpenCL` declarations.**

---

## Hardware & Software Requirements

| Requirement | OmniSense `v0.3.0` (Full Built-In AI) |
| --- | --- |
| **Android OS** | Android 8.0+ (`API 26+`) |
| **CPU Architecture** | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |
| **RAM** | **3 GB+** (`4 GB+` recommended for smooth background indexing) |
| **Storage** | **~1 GB** total (APK + first-run unpacked `228.9 MB` models + local index) |

---

## Measured Benchmarks

### Physical Device — `vivo I2304` (Snapdragon 8 Gen 2 / Adreno 740, Android 16 / API 36, `7.10 GB` RAM)
Signed `app-release.apk` (`v0.3.0`, `versionCode = 3`):

| Metric | Measured Value | Notes |
| --- | --- | --- |
| Cold Start TTID (`am start -W`) | **`224 ms`** (`WaitTime: 234 ms`) | Beats `< 600 ms` flagship target |
| Install Time (`adb install -r`) | **`21.7 s`** | `449.47 MB` universal APK |
| Active RAM (`dumpsys meminfo`) | **`302.5–309.4 MB` PSS** (`408.2–415.5 MB` RSS) | Both SigLIP Base Patch16 & BGE-small loaded |
| Thermal Status (`thermalservice`) | **`0`** | Zero heating during indexing |
| Built-in Indexing | **`78 / 78` photos + `31 / 31` docs/notes** | Both ready offline, `ZERO_CRASHES` |
| Frame Timing (`dumpsys gfxinfo`, 196 frames) | **`p50=5 ms`, `p90=11 ms`, `p95=14 ms`, `p99=46 ms`** | `25` janky (`12.76%`) during background indexing |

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

## Architecture (22 Gradle Modules)

```text
OmniSense/
├── app/                     # Single offline-only APK, bundled assets/models/, widget, QS tile, share targets, manifest gates
├── core/
│   ├── common/              # Dispatchers, formatters, debug-gated SafeLogger
│   ├── domain/              # Pure JVM models, built-in CentralModelRegistry, RRF ranker, DuplicateClassifier, QuantizedVectorMath
│   ├── parser/              # Pure JVM NL query parser & EntityDetector
│   ├── designsystem/        # Optical Depth dark/light themes, contrast clamping, Inter variable font
│   ├── ui/                  # Reusable Compose components
│   ├── permissions/         # Full + Android 14+ partial media permissions & SAF checks
│   ├── media/               # PDFBox, EXIF, dHash64, blur heuristic, ZIP tree, pixel-baked redactor
│   ├── ml/                  # ML Kit OCR/Barcode, ONNX Runtime (SigLIP Base Patch16 + BGE-small), SiglipUnigramTokenizer, WordPiece
│   └── index/               # Tier 0–2 indexing orchestrator
├── data/
│   ├── database/            # Room 3 + sqlite-bundled FTS5, schema v3
│   ├── repository/          # Search (L1+L2+L3 SigLIP+BGE), visual search, privacy, duplicates, settings
│   └── workers/             # WorkManager background indexing
├── feature/                 # onboarding, search, visualsearch, peek, explore, collections, privacy, indexing, saved, settings
└── scripts/                 # fetch-bundled-models.ps1 (SHA-256 pinned fetcher for built-in ONNX models)
```

---

## Building from Source

Because `siglip_b16/text_model.onnx` (`110,982,791 B`) exceeds GitHub's `100 MB` single-file Git limit, `app/src/main/assets/models/` is gitignored. Fetch and SHA-256 verify the built-in models once before building:

```powershell
# PowerShell 5.1 (Windows)
.\scripts\fetch-bundled-models.ps1

$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\akhte\AppData\Local\Android\Sdk"

.\gradlew.bat `
  :core:domain:test `
  :core:parser:test `
  :core:ml:testDebugUnitTest `
  :data:database:testDebugUnitTest `
  :app:verifyOfflineManifestNoInternet `
  :app:verifyOfflineReleaseManifestNoInternet `
  :app:lintDebug `
  :app:assembleRelease `
  --console=plain
```

Release signing uses an optional gitignored `signing.properties` at repo root.

---

## Known Limitations

- **No `whisper.cpp` / speech-to-text yet:** Requires NDK/CMake (local audio/video playback & seeking work via Media3).
- **Large universal APK (`449.47 MB`):** Includes uncompressed built-in models (`228.9 MB`) plus all 4 native ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
- **Remaining physical-device checks before public Play launch:** `BiometricPrompt`, widget pinning, Quick Settings tile, seeded QR scanning, multi-page PDF highlights, video Peek, and Google Play `READ_MEDIA_*` declaration.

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
