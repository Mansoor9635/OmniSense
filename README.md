# OmniSense

**Universal, privacy-first, 100% offline Android device search engine with built-in AI.**

Find photos by describing them, screenshots by OCR text, PDFs and notes by meaning, code, archives, audio, apps, and Android settings locally. All AI models come **built into the app** — zero separate downloads, zero `INTERNET` permission, zero accounts, zero ads, and zero cloud uploads.

---

## Download (`v0.4.1`)

Install directly on Android 8.0+ (`API 26+`) devices (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`). All AI models (**SigLIP Base Patch16** + **BGE-small-en-v1.5** + **ML Kit**) come preloaded inside the APK with zero downloads and zero `INTERNET` permission:

| Build | Size | Download |
| --- | ---: | --- |
| **OmniSense `v0.4.1` Universal APK** *(all Android devices)* | **449.51 MB** | [Download `app-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.4.1/app-release.apk) |

> Browse release notes on the [v0.4.1 Releases page](https://github.com/Mansoor9635/OmniSense/releases/tag/v0.4.1). SHA-256: `f13bebf9f48092c28aa8c01354eeacc93f5f06ac9283591922c20fda29417900`

### Release Signature Verification (`v0.4.1`)
- **Version:** `0.4.1` (`versionCode = 5`)
- **Scheme:** APK Signature Scheme v2 (RSA-4096)
- **Certificate SHA-256:** `54:A7:D3:AB:2F:51:32:16:9E:69:63:7D:31:AE:23:4C:E5:41:FD:35:B4:41:2D:84:B5:E7:03:E2:A4:E5:38:CA`
- **Privacy Gates:** Zero `android.permission.INTERNET` verified via `aapt2 dump permissions` and Gradle manifest gates; `lintDebug`: **0 errors** (9 warnings); unit tests: **28 / 28 passed**.

---

## Screenshots

### Physical Device (`vivo I2304`, Snapdragon 8 Gen 2, Android 16) — Optical Depth 2.0
Captured directly from the signed `v0.4.x` release APK (zero personal photos or filenames included):

| Settings Hub | Appearance & Accents | On-Device Intelligence |
| :---: | :---: | :---: |
| ![Settings Hub](docs/screenshots/vivo_ux_settings.png) | ![Appearance](docs/screenshots/vivo_ux_appearance.png) | ![On-device intelligence](docs/screenshots/vivo_ux_intelligence.png) |

### Optical Depth 2.0 UI (Emulator, Synthetic Data)

| Search Home (Dark) | Search Home (Light) | Explore | Search Locations |
| :---: | :---: | :---: | :---: |
| ![Search Home Dark](docs/screenshots/v2_02_search_home_dark.png) | ![Search Home Light](docs/screenshots/v2_09_search_home_light.png) | ![Explore](docs/screenshots/v2_04_explore_dark.png) | ![Search Locations](docs/screenshots/v2_10_search_locations_fixed.png) |

| OCR Search Hit | Image Peek + OCR Boxes | Duplicates & Cleanup | Private Info Check |
| :---: | :---: | :---: | :---: |
| ![OCR Search](docs/screenshots/search-ocr-dark.png) | ![Image Peek OCR](docs/screenshots/peek-ocr-dark.png) | ![Duplicates](docs/screenshots/duplicates-dark.png) | ![Private Info Check](docs/screenshots/privacy-audit-dark.png) |

---

## What's New in `v0.4.1`

- **Fixed Back & Predictive-Back Transitions:**
  - Wired `predictivePopEnterTransition` and `predictivePopExitTransition` explicitly on `NavHost` (previously `navigation-compose:2.10.2` fell back to `DefaultNavTransitions`, shrinking pages into a centered 70% box on Back).
  - Fixed `NavigationTransitions.isTopTab()` to use exact route matching so `settings/{section}` sub-pages (`Appearance`, `Search preferences`, `Privacy & data`, `Accessibility`, `About`) slide out smoothly to the **right** at 100% opacity over a `22%` parallax underlying screen.
  - Moved the bottom `NavigationBar` into a measured overlay (`onSizeChanged`) so detail pages stay full-height with zero vertical chop on Back.
  - Added `BackHandler` in `SearchScreen` (Back clears search focus/query before exiting) and `OnboardingScreen` (Back steps back cleanly instead of closing the app).
- **Unified Floating Toast Notifications (`OmniToastHost`):** Replaced 4 separate unstyled per-screen `SnackbarHostState`s with one app-wide Optical Depth 2.0 toast controller (`LocalOmniToast`) that survives navigation pops, replaces previous messages instead of queuing, and supports **`Undo`** (remove recent search, unpin, remove snippet, mark `"Not sensitive"`).
- **Cleaner, Zero-Learning-Curve UI:**
  - Removed the visible keyboard-shortcuts button on touch phones (physical keyboard shortcuts still work silently when attached).
  - Removed the dead `"Pause heavy indexing on battery"` setting, the misaligned rainbow HSL slider in `Appearance`, `· X ms` timers in Search/Visual Search, and the idle status pill on Search Home.
  - Consolidated `On-device intelligence` to a single **`Scan for new items`** action (`Rebuild search index` tucked inside `Advanced information`).
  - Replaced remaining technical jargon (`IMG`/`Shot`, `SHA-256`, `perceptual hash`, `Low Laplacian sharpness score`, `OCR highlights`, `JWT-like`, `MediaStore`, `Retained copy`, library lists in `About`) with plain everyday language.
- **Bug Fixes:** `Duplicates` now displays **all** copies in groups with 3+ files (removed `.take(2)`); `Redaction` now resets saved state on Undo/Redo; `Private info check` adds `Undo` via `restoreEntity`/`restoreFinding`.

### Previous Highlights (`v0.4.0` / `v0.3.0`)
- **Optical Depth 2.0 Redesign & Optical Motion**, 8 WCAG-verified accent presets + dynamic wallpaper color, and **Room schema v4** (`MIGRATION_3_4` composite PK `(itemId, packId)` preventing `BGE-small` from overwriting `SigLIP` vectors).
- Built-in uncompressed ONNX models (**`google/siglip-base-patch16-224`**, `Apache-2.0`, `196.5 MB` + **`BAAI/bge-small-en-v1.5`**, `MIT`, `32.4 MB`) — zero separate downloads, zero `INTERNET` permission.

---

## Core Search & Privacy Features

- **Hybrid 3-Layer Local Search Engine:** Instant metadata/filename matching + SQLite FTS5 (`@Fts5` + BM25 via Room 3 + `sqlite-bundled`) + Layer 3 **SigLIP Base Patch16** & **BGE-small-en-v1.5** semantic retrieval fused via Reciprocal Rank Fusion (RRF).
- **Natural-Language Query Parser:** Offline extraction of scopes, dates, sizes, and quoted phrases (e.g., `tax pdf last month over 1 mb`) with editable filter chips.
- **On-Device OCR & QR/Barcodes:** Bundled ML Kit Text Recognition & Barcode Scanning extract text, word boxes, and QR payloads offline.
- **Universal Peek Viewer:** Zoomable images with orientation-safe text boxes, PDFs with page navigation (PDFBox-Android), monospace code/text preview, bounded ZIP tree browser, and local audio/video playback (Media3 `ExoPlayer`).
- **Duplicates & Cleanup:** Separated **Exact**, **Resized**, and **Similar** groups with `MediaStore.createTrashRequest`.
- **Private Info Check & Pixel-Baked Redaction:** Masks access keys, login tokens, passwords, emails, and Luhn-validated card numbers locally; optional **BiometricPrompt** lock; saves flattened copies to `Pictures/OmniSense Redacted`.
- **Optical Depth 2.0 Design System:** Dark (`#0D1015`) & Light (`#F8F9FC`) themes, Inter variable font (`SIL OFL 1.1`), 8 WCAG-verified accents + dynamic wallpaper color, adaptive two-pane tablet layout, widget, QS tile, and `ACTION_SEND` share targets.

---

## Privacy Guarantee

- **Zero `android.permission.INTERNET`:** Explicitly removed with `tools:node="remove"` and enforced automatically on both debug and release merged manifests by `:app:verifyOfflineManifestNoInternet` and `:app:verifyOfflineReleaseManifestNoInternet`.
- **Zero telemetry, ads, accounts, or cloud backups:** `TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`, and `ai.onnxruntime.TelemetryInitializer` are stripped; `allowBackup="false"`, `fullBackupContent="false"`.
- **Zero unused `libOpenCL` declarations.**

---

## Hardware & Software Requirements

| Requirement | OmniSense `v0.4.1` (Full Built-In AI) |
| --- | --- |
| **Android OS** | Android 8.0+ (`API 26+`) |
| **CPU Architecture** | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |
| **RAM** | **3 GB+** (`4 GB+` recommended for smooth background indexing) |
| **Storage** | **~1 GB** total (APK + first-run unpacked `228.9 MB` models + local index) |

---

## Measured Benchmarks

### Physical Device — `vivo I2304` (Snapdragon 8 Gen 2 / Adreno 740, Android 16 / API 36, `7.10 GB` RAM)
Measured via `adb` on the `v0.4.1` codebase immediately prior to the `versionCode 5` metadata bump:

| Metric | Measured Value | Notes |
| --- | --- | --- |
| Cold Start TTID (`am start -W`) | **`198–207 ms`** | Beats `< 600 ms` flagship target |
| Install Time (`adb install -r`) | **`27.4 s`** | `449.51 MB` universal APK, index preserved |
| Live QA Suite (`TEST_01`–`TEST_29`) | **`29 / 29` passed** | Back animation, edge-swipe back, toasts, jargon cleanup & persistence |
| Frame Timing (`dumpsys gfxinfo`, 1,284 frames) | **`p50=5 ms`, `p90=9 ms`, `p95=11 ms`, `p99=25 ms`** | **`35` janky (`2.73%`)**, `Missed Vsync: 1` |
| Memory (`dumpsys meminfo`) | **`107.3 MB` PSS** idle post-nav (`223.6 MB` RSS) | Room v4 eliminates startup re-embedding |
| Persisted Indexing (Room v4) | **`88 / 88` photos + `37 / 37` docs/notes** | Both stayed `Ready` offline, **`0` crashes** |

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
