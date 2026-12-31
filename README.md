# OmniSense

**Universal, privacy-first, 100% offline Android device search engine with built-in AI.**

Find photos by describing them, screenshots by OCR text, PDFs and notes by meaning, code, archives, audio, apps, and Android settings locally. All AI models come **built into the app** — zero separate downloads, zero `INTERNET` permission, zero accounts, zero ads, and zero cloud uploads.

---

## Download (`v0.4.0`)

Install directly on Android 8.0+ (`API 26+`) devices (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`). All AI models (**SigLIP Base Patch16** + **BGE-small-en-v1.5** + **ML Kit**) come preloaded inside the APK with zero downloads and zero `INTERNET` permission:

| Build | Size | Download |
| --- | ---: | --- |
| **OmniSense `v0.4.0` Universal APK** *(all Android devices)* | **449.51 MB** | [Download `app-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.4.0/app-release.apk) |

> Browse release notes on the [v0.4.0 Releases page](https://github.com/Mansoor9635/OmniSense/releases/tag/v0.4.0). SHA-256: `0954f9b71a2ae55bbb2e9b81fab2043bdc843c11f46b6a6f8dfeb3a9674ec6f6`

### Release Signature Verification (`v0.4.0`)
- **Version:** `0.4.0` (`versionCode = 4`)
- **Scheme:** APK Signature Scheme v2 (RSA-4096)
- **Certificate SHA-256:** `54:A7:D3:AB:2F:51:32:16:9E:69:63:7D:31:AE:23:4C:E5:41:FD:35:B4:41:2D:84:B5:E7:03:E2:A4:E5:38:CA`
- **Privacy Gates:** Zero `android.permission.INTERNET` verified via `aapt2 dump permissions` and Gradle manifest gates; `lintDebug`: **0 errors**; unit tests: **28 / 28 passed**.

---

## Screenshots

### Physical Device (`vivo I2304`, Snapdragon 8 Gen 2, Android 16) — Optical Depth 2.0
Captured directly from the signed release APK (zero personal photos or filenames included):

| Settings Hub | Appearance & Custom Accents | On-Device Intelligence |
| :---: | :---: | :---: |
| ![Settings Hub](docs/screenshots/vivo_od2_settings.png) | ![Appearance](docs/screenshots/vivo_od2_appearance.png) | ![On-device intelligence](docs/screenshots/vivo_od2_intelligence.png) |

### Optical Depth 2.0 UI (Emulator, Synthetic Data)

| Search Home (Dark) | Search Home (Light) | Explore | Search Locations |
| :---: | :---: | :---: | :---: |
| ![Search Home Dark](docs/screenshots/v2_02_search_home_dark.png) | ![Search Home Light](docs/screenshots/v2_09_search_home_light.png) | ![Explore](docs/screenshots/v2_04_explore_dark.png) | ![Search Locations](docs/screenshots/v2_10_search_locations_fixed.png) |

| OCR Search Hit | Image Peek + OCR Boxes | Duplicates & Cleanup | Sensitive-Data Audit |
| :---: | :---: | :---: | :---: |
| ![OCR Search](docs/screenshots/search-ocr-dark.png) | ![Image Peek OCR](docs/screenshots/peek-ocr-dark.png) | ![Duplicates](docs/screenshots/duplicates-dark.png) | ![Privacy Audit](docs/screenshots/privacy-audit-dark.png) |

---

## What's New in `v0.4.0`

- **Optical Depth 2.0 Product Redesign:** Complete visual and UX overhaul across every reachable screen — open borderless search results, editorial Search Home, calm Explore coverage overview, redesigned Saved workspace, grouped Settings hub (`Appearance`, `Search preferences`, `Search locations`, `On-device intelligence`, `Privacy & data`, `Accessibility`, `About`), cleaner Onboarding, Visual Search, Duplicates, Privacy Audit, and Universal Peek.
- **Expanded Theme & Accent Personalization:** Layered dark (`#0D1015`) & light (`#F8F9FC`) palettes with WCAG AA verified contrast, **8 curated accent presets** (`Mint`, `Ocean`, `Lavender`, `Rose`, `Amber`, `Coral`, `Lime`, `Graphite`), a custom accent color picker, and optional Android dynamic wallpaper color.
- **Optical Motion — Responsive Intelligence:** Centralized motion tokens, curves, springs (`OmniSpring`), draw-layer press scales (`omniPressScale`), restrained haptics (`OmniHaptics`), and direction-aware `NavigationTransitions` (tab order slide+fade, mirrored predictive-back transitions, Universal Peek rise+scale, swipe-to-dismiss, `animateItem()` list updates, and icon morphs) — fully honoring both in-app and Android `Reduce motion`.
- **Room Schema v4 Embedding Persistence Fix (`MIGRATION_3_4`):** Changed `item_embeddings` from single-column `@PrimaryKey itemId` to composite `primaryKeys = ["itemId", "packId"]`, fixing an issue where `BGE-small` overwrote `SigLIP` vectors on OCR screenshots every launch. Both photo and document indexes now stay `Ready` across restarts with zero re-embedding.

### Previous Highlights (`v0.3.0`)
- Built-in uncompressed ONNX models (**`google/siglip-base-patch16-224`**, `Apache-2.0`, `196.5 MB` + **`BAAI/bge-small-en-v1.5`**, `MIT`, `32.4 MB`) — zero separate downloads, zero `INTERNET` permission.
- Image Creation (SD 1.5 / MediaPipe) removed; focused **4-tab navigation** (`Search`, `Explore`, `Saved`, `Settings`).

---

## Core Search & Privacy Features

- **Hybrid 3-Layer Local Search Engine:** Instant metadata/filename matching + SQLite FTS5 (`@Fts5` + BM25 via Room 3 + `sqlite-bundled`) + Layer 3 **SigLIP Base Patch16** & **BGE-small-en-v1.5** semantic retrieval fused via Reciprocal Rank Fusion (RRF).
- **Natural-Language Query Parser:** Offline extraction of scopes, dates, sizes, and quoted phrases (e.g., `tax pdf last month over 1 mb`) with editable filter chips.
- **On-Device OCR & QR/Barcodes:** Bundled ML Kit Text Recognition & Barcode Scanning extract text, word boxes, and QR payloads offline.
- **Universal Peek Viewer:** Zoomable images with orientation-safe OCR boxes, PDFs with page navigation (PDFBox-Android), monospace code/text preview, bounded ZIP tree browser, and local audio/video playback (Media3 `ExoPlayer`).
- **Duplicates & Cleanup:** Separated **Exact** (SHA-256), **Resized** (`dHash64` + aspect ratio), and **Similar** groups with `MediaStore.createTrashRequest`.
- **Sensitive-Data Audit & Pixel-Baked Redaction:** Masks API keys, JWTs, passwords, emails, and Luhn-validated cards locally; optional **BiometricPrompt** lock; saves flattened copies to `Pictures/OmniSense Redacted`.
- **Optical Depth 2.0 Design System:** Dark (`#0D1015`) & Light (`#F8F9FC`) themes, Inter variable font (`SIL OFL 1.1`), 8 WCAG-verified accents + custom picker + dynamic color, adaptive two-pane tablet layout, keyboard shortcuts (`Ctrl+K`, `Ctrl+F`, `Ctrl+/`), widget, QS tile, and `ACTION_SEND` share targets.

---

## Privacy Guarantee

- **Zero `android.permission.INTERNET`:** Explicitly removed with `tools:node="remove"` and enforced automatically on both debug and release merged manifests by `:app:verifyOfflineManifestNoInternet` and `:app:verifyOfflineReleaseManifestNoInternet`.
- **Zero telemetry, ads, accounts, or cloud backups:** `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`, and `ai.onnxruntime.TelemetryInitializer` are stripped; `allowBackup="false"`, `fullBackupContent="false"`.
- **Zero unused `libOpenCL` declarations.**

---

## Hardware & Software Requirements

| Requirement | OmniSense `v0.4.0` (Full Built-In AI) |
| --- | --- |
| **Android OS** | Android 8.0+ (`API 26+`) |
| **CPU Architecture** | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |
| **RAM** | **3 GB+** (`4 GB+` recommended for smooth background indexing) |
| **Storage** | **~1 GB** total (APK + first-run unpacked `228.9 MB` models + local index) |

---

## Measured Benchmarks

### Physical Device — `vivo I2304` (Snapdragon 8 Gen 2 / Adreno 740, Android 16 / API 36, `7.10 GB` RAM)
Measured via `adb` on the Optical Depth 2.0 + Optical Motion release build (`versionCode = 3` immediately prior to the `0.4.0` version-label bump):

| Metric | Measured Value | Notes |
| --- | --- | --- |
| Cold Start TTID (`am start -W`) | **`186 ms`** (`WaitTime: 189 ms`) | Beats `< 600 ms` flagship target |
| Install Time (`adb install -r`) | **`21.8 s`** | `449.51 MB` universal APK, index preserved |
| Frame Timing (`dumpsys gfxinfo`, 672 frames) | **`p50=6 ms`, `p90=9 ms`, `p95=10 ms`, `p99=27 ms`** | **`14` janky (`2.08%`)** across tab switches, Explore scroll & sub-screens (down from `3.15%` before Optical Motion) |
| Memory (`dumpsys meminfo`) | **`106.8 MB` PSS** idle post-nav · **`319.2 MB` PSS** w/ both models active | Room v4 eliminates startup re-embedding |
| Thermal Status (`thermalservice`) | **`0`** | Zero heating |
| Persisted Indexing (Room v4) | **`78 / 78` photos + `31 / 31` docs/notes** | Both stayed `Ready` instantly across cold restart, **`0` crashes** |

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
├── app/                     # Single offline-only APK, NavigationTransitions, bundled assets/models/, widget, QS tile, share targets, manifest gates
├── core/
│   ├── common/              # Dispatchers, formatters, debug-gated SafeLogger
│   ├── domain/              # Pure JVM models, built-in CentralModelRegistry, RRF ranker, DuplicateClassifier, QuantizedVectorMath
│   ├── parser/              # Pure JVM NL query parser & EntityDetector
│   ├── designsystem/        # Optical Depth 2.0 themes, Optical Motion tokens/springs/haptics, Inter variable font
│   ├── ui/                  # Reusable Compose components
│   ├── permissions/         # Full + Android 14+ partial media permissions & SAF checks
│   ├── media/               # PDFBox, EXIF, dHash64, blur heuristic, ZIP tree, pixel-baked redactor
│   ├── ml/                  # ML Kit OCR/Barcode, ONNX Runtime (SigLIP Base Patch16 + BGE-small), SiglipUnigramTokenizer, WordPiece
│   └── index/               # Tier 0–2 indexing orchestrator
├── data/
│   ├── database/            # Room 3 + sqlite-bundled FTS5, schema v4 (MIGRATION_3_4 composite PK)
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
- **Large universal APK (`449.51 MB`):** Includes uncompressed built-in models (`228.9 MB`) plus all 4 native ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
- **Remaining physical-device checks before public Play launch:** `BiometricPrompt`, widget pinning, Quick Settings tile, seeded QR scanning, multi-page PDF highlights, video Peek, accent-swatch UI check, Macrobenchmark/TalkBack pass, and Google Play `READ_MEDIA_*` declaration.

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
