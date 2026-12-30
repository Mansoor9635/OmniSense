# OmniSense

**Universal, privacy-first, offline-only Android device search engine.**

Find photos, screenshots, text inside images, PDFs, code, archives, audio, apps, and Android settings locally — with **zero `INTERNET` permission**, zero accounts, zero ads, and zero telemetry.

---

## Download (`v0.1.0`)

Install directly on Android 8.0+ (`API 26+`) phones:

| Build | Recommended For | Size | Download |
| --- | --- | ---: | --- |
| **`arm64-v8a` Release** | Modern 64-bit Android phones *(recommended)* | **64.21 MB** | [Download `app-arm64-v8a-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.1.0/app-arm64-v8a-release.apk) |
| **Universal Release** | All ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) | **220.26 MB** | [Download `app-universal-release.apk`](https://github.com/Mansoor9635/OmniSense/releases/download/v0.1.0/app-universal-release.apk) |

> Browse all release notes and checksums on the [v0.1.0 Releases page](https://github.com/Mansoor9635/OmniSense/releases/tag/v0.1.0).

### Release Signature Verification
- **Scheme:** APK Signature Scheme v2 (`apksigner verify` passed, 1 signer)
- **Certificate SHA-256:** `54:A7:D3:AB:2F:51:32:16:9E:69:63:7D:31:AE:23:4C:E5:41:FD:35:B4:41:2D:84:B5:E7:03:E2:A4:E5:38:CA`
- **64-bit 16 KB page-size alignment:** **9 / 9 PASS** (`arm64-v8a` ELF `PT_LOAD=16384`, uncompressed zip offset `0 % 16K`)

---

## Screenshots

Captured directly from the Android 17 emulator (`Medium_Phone_API_37.0`) using synthetic test data:

| Search Home (Dark) | Search Home (Light) | OCR Search Hit | Image Peek + OCR Boxes |
| :---: | :---: | :---: | :---: |
| ![Search Home Dark](docs/screenshots/search-home-dark.png) | ![Search Home Light](docs/screenshots/search-home-light.png) | ![OCR Search](docs/screenshots/search-ocr-dark.png) | ![Image Peek OCR](docs/screenshots/peek-ocr-dark.png) |

| Explore & Storage | Duplicates & Cleanup | Sensitive-Data Audit | Audio Peek (Media3) |
| :---: | :---: | :---: | :---: |
| ![Explore](docs/screenshots/explore-dark.png) | ![Duplicates](docs/screenshots/duplicates-dark.png) | ![Privacy Audit](docs/screenshots/privacy-audit-dark.png) | ![Audio Peek](docs/screenshots/audio-peek-dark.png) |

| Index & Privacy Hub | Local AI Model Packs |
| :---: | :---: |
| ![Index Hub](docs/screenshots/index-hub-dark.png) | ![Model Packs](docs/screenshots/model-packs-dark.png) |

---

## Features

- **Hybrid Local Search Engine:** Combines instant metadata/filename matching (exact, prefix, token, acronym, subsequence, bounded typo tolerance) with SQLite FTS5 (`@Fts5` + BM25 via Room 3 + `sqlite-bundled`) and Reciprocal Rank Fusion (RRF).
- **Natural-Language Query Parser:** Offline extraction of scopes, dates, file sizes, and quoted phrases (e.g., `tax pdf last month over 1 mb`) with editable filter chips — unrecognized terms are never discarded.
- **Evidence-First Results:** Every match shows why it matched (`Filename`, `Text in screenshot`, `PDF · Page 4`, `App name`, `Settings shortcut`). No fake confidence percentages or fake progress rings.
- **On-Device OCR & QR/Barcodes:** Bundled ML Kit Text Recognition & Barcode Scanning extract text, word bounding boxes, and QR payloads completely offline.
- **Universal Peek Viewer:**
  - Images with zoom/pan, orientation-safe OCR highlight boxes, text copy, and launch into the pixel-baked **Redaction Editor**.
  - PDFs with in-document search and page-number navigation (via PDFBox-Android).
  - Code & text files with monospace rendering and matching-line highlight.
  - Safe bounded ZIP folder-tree browser (never extracts the full archive just to preview).
  - Local video & audio playback with seeking via Media3 `ExoPlayer` (auto-pauses on `ON_PAUSE`/`ON_STOP`).
- **Duplicates & Cleanup:** Separates **Exact** (size + full SHA-256), **Resized** (`dHash64` + aspect-ratio compatibility, distance `≤ 4`), and **Similar** groups with keep recommendations and Android system trash confirmations (`MediaStore.createTrashRequest`).
- **Sensitive-Data Audit & Pixel-Baked Redaction:** Detects API-key-like strings, JWTs, password labels, emails, and Luhn-validated card numbers locally; masks previews by default (`API••••••test`); never stores raw secrets in the index; optional **BiometricPrompt** lock; exports flattened redacted copies to `Pictures/OmniSense Redacted`.
- **Optical Depth Design System:** Restrained Dark (`#0C0F14`) & Light (`#F6F7FA`) tonal themes, bundled Inter variable font (`SIL OFL 1.1`), 6 accent presets + Android dynamic color with automatic WCAG AA contrast clamping, adaptive phone/foldable/tablet two-pane layout, hardware keyboard shortcuts (`Ctrl+K`, `Ctrl+F`, `Ctrl+/`), and `1.5×` font scaling support.
- **Android System Integration:** Home-screen search widget, Quick Settings tile, static app shortcuts (debug & release `targetPackage` splits), and `ACTION_SEND` share targets (`image/*` → Visual Search, `text/plain` → Search).
- **Optional Local AI Model Packs (Not Bundled):** Import commercial-friendly `.onnx` weights (`SigLIP 2 Base INT8`, `multilingual-e5-small INT8`, `all-MiniLM-L6-v2 INT8`) from local storage with SHA-256 verification and graph validation. `MobileCLIP` / `MobileCLIP2` are intentionally excluded due to Apple's non-commercial license.

---

## Privacy & Zero-Network Guarantee

Enforced automatically on every build by Gradle tasks `:app:verifyOfflineManifestNoInternet` and `:app:verifyOfflineReleaseManifestNoInternet`:

- **No `android.permission.INTERNET`** (explicitly stripped from ML Kit's transitive `datatransport` dependency via `tools:node="remove"`).
- **No `TransportBackendDiscovery` / DataTransport CCT telemetry backend.**
- **No `ai.onnxruntime.TelemetryInitializer`** (explicitly stripped from `onnxruntime-android:1.32.0`).
- **No `QUERY_ALL_PACKAGES`** (uses targeted `MAIN`/`LAUNCHER` `<queries>` only).
- **No cloud backups:** `android:allowBackup="false"` and `android:fullBackupContent="false"`.
- **Zero logs in release:** `SafeLogger.sink` is gated strictly inside `if (BuildConfig.DEBUG)`.

Permissions requested only when needed:
- `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_VISUAL_USER_SELECTED` (full or Android 14+ partial access)
- `READ_MEDIA_AUDIO` (or `READ_EXTERNAL_STORAGE` on API 26–32)
- `USE_BIOMETRIC` (optional Sensitive-data audit lock)
- User-selected document folders via Storage Access Framework (`OpenDocumentTree`)

Skipping permissions during onboarding works cleanly; granting them later automatically enables and indexes those sources (`DENIED → GRANTED/PARTIAL`).

---

## Hardware & Software Requirements

| Requirement | Minimum | Recommended |
| --- | --- | --- |
| **Android OS** | Android 8.0 Oreo (`API 26`) | Android 13–16+ (`API 33–36`) |
| **CPU Architecture** | `armeabi-v7a` / `x86` / `x86_64` / `arm64-v8a` | **`arm64-v8a`** (16 KB page-size ready) |
| **RAM** | **3 GB** *(core search, OCR, PDF, duplicates)* | **4–6 GB+** *(8 GB recommended if importing optional INT8 ONNX model packs)* |
| **Free Storage (App Install)** | **~150–200 MB** *(64.21 MB APK + extracted/odex cache + local SQLite FTS5 index)* | **500 MB+** *(+25–220 MB extra if importing optional ONNX packs)* |
| **Internet Connection** | **Not required** (core app runs 100% offline) | Not required |
| **Play Services** | **Not required** (OCR & barcode models are bundled) | Not required |

> *Note: RAM estimates for optional ONNX model packs are documented in [05-architecture-and-dependencies.md](docs/05-architecture-and-dependencies.md) and have not yet been benchmarked on physical hardware.*

---

## Measured Benchmarks (vs. Unmeasured Targets)

| Metric | Measured Value | Environment |
| --- | --- | --- |
| Release `arm64-v8a` APK (R8 + shrinkResources) | **`64.21 MB`** (`67,332,009 B`) | Signed v2, includes ONNX Runtime (`36.3 MB`), ML Kit OCR (`11.1 MB`), Barcode (`4.9 MB`), SQLite (`1.3 MB`) |
| Release `universal` APK (R8) | **`220.26 MB`** (`230,961,235 B`) | Signed v2, all 4 ABIs |
| Warm search (`"display"`, Tier 0: 41 items) | `30–41 ms` | `Medium_Phone_API_37.0` emulator |
| `:app:lintDebug` | **`0 errors, 9 warnings`** | Remaining warnings are informational SDK/dependency notices |
| `NaturalLanguageQueryParser.parse` | `p50 = 0.147 ms`, `p95 = 0.665 ms` | Desktop JDK `25.0.4.1`, compiled `parser.jar` (`n=200`) |
| `EntityDetector.detect` (1 OCR block) | `p50 = 0.090 ms`, `p95 = 0.282 ms` | Desktop JDK `25.0.4.1`, compiled `parser.jar` (`n=100`) |
| `MetadataMatcher` full scan (`5,000` items) | `p50 = 23.274 ms`, `p95 = 109.041 ms` | Desktop JDK `25.0.4.1`, compiled `domain.jar` (`n=30`) |
| `QuantizedVectorMath.topK` (`10k × 384d` INT8) | `p50 = 8.388 ms`, `p95 = 17.449 ms` | Desktop JDK `25.0.4.1`, compiled `domain.jar` (`n=20`) |
| `QuantizedVectorMath.topK` (`10k × 768d` INT8) | `p50 = 16.531 ms`, `p95 = 32.293 ms` | Desktop JDK `25.0.4.1`, compiled `domain.jar` (`n=20`) |
| `DuplicateClassifier.buildGroups` (`5,000` items) | `p50 = 199.738 ms`, `p95 = 248.422 ms` | Desktop JDK `25.0.4.1`, compiled `domain.jar` (`n=5`) |

Full methodology and unmeasured physical-device targets are in [08-benchmark-and-known-limitations.md](docs/08-benchmark-and-known-limitations.md).

---

## Architecture (22 Gradle Modules)

```text
OmniSense/
├── app/                     # Entry point, NavHost, widget, QS tile, share targets, shortcuts, privacy manifest gates
├── core/
│   ├── common/              # Dispatchers, formatters, debug-gated SafeLogger
│   ├── domain/              # Pure JVM portable models, RRF ranker, DuplicateClassifier, QuantizedVectorMath
│   ├── parser/              # Pure JVM NL query parser & EntityDetector (zero android.* imports)
│   ├── designsystem/        # Optical Depth dark/light themes, contrast clamping, Inter variable font
│   ├── ui/                  # Reusable Compose components
│   ├── permissions/         # Full + Android 14+ partial media permissions & SAF checks
│   ├── media/               # PDFBox, EXIF, dHash64, blur heuristic, ZIP tree, pixel-baked redactor
│   ├── ml/                  # Bundled ML Kit OCR/Barcode & ONNX Runtime engine wrapper
│   └── index/               # Tier 0–2 indexing orchestrator (with DENIED -> GRANTED auto-enable)
├── data/
│   ├── database/            # Room 3 + sqlite-bundled FTS5, migrations v1->v2->v3, exported schemas
│   ├── repository/          # Concrete repositories & DataStore preferences
│   └── workers/             # WorkManager background indexing
└── feature/                 # onboarding, search, visualsearch, peek, explore, collections, privacy, indexing, saved, settings
```

Portable cross-platform DTO contracts for a future .NET 8 Windows companion live in [docs/cross-platform-contract.md](docs/cross-platform-contract.md).

---

## Building from Source

Requirements: JDK 17–25 (tested with Android Studio JBR OpenJDK `25.0.4.1`), Android SDK (`compileSdk 37.1`, `targetSdk 36`, `minSdk 26`).

```powershell
# PowerShell 5.1 (Windows)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\akhte\AppData\Local\Android\Sdk"

.\gradlew.bat `
  :core:domain:test `
  :core:parser:test `
  :data:database:testDebugUnitTest `
  :app:verifyOfflineManifestNoInternet `
  :app:verifyOfflineReleaseManifestNoInternet `
  :app:lintDebug `
  :app:assembleRelease `
  --console=plain
```

Release builds stay unsigned unless a gitignored `signing.properties` file exists at the repo root containing `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. Never commit keystores or `signing.properties`.

---

## Known Limitations

- **Physical hardware QA pending:** Biometric prompt hardware, home-screen widget pinning, Quick Settings tile, and real ARM64 Macrobenchmarks (cold start, RAM, battery, scroll jank) have not yet been measured on a physical phone.
- **No bundled ONNX weights / text tokenizer pending:** Visual search falls back honestly to perceptual `dHash64` layout matching until a SigLIP 2 ONNX pack is imported. Full `e5-small` / `MiniLM` text embedding inference requires wiring a companion `tokenizer.json` WordPiece/Unigram tokenizer.
- **No speech-to-text / ML video keyframes yet:** Local video/audio playback & seeking work via Media3; `whisper.cpp` transcription requires NDK/CMake.
- **Play Store distribution:** Requires switching to a signed `.aab` and completing Google Play's `READ_MEDIA_*` photo/video declaration.

---

## Documentation & Licenses

- [01 — Environment & Constraints](docs/01-environment-and-constraints.md)
- [02 — UX Architecture](docs/02-ux-architecture.md)
- [03 — Optical Depth Design System](docs/03-optical-depth-design-system.md)
- [04 — Screen Wireframes](docs/04-screen-wireframes.md)
- [05 — Architecture & Dependency Gate](docs/05-architecture-and-dependencies.md)
- [06 — Open-Source Licenses & Third-Party Notices](docs/06-open-source-licenses.md)
- [07 — Build & Release Guide](docs/07-build-and-release-guide.md)
- [08 — Measured Benchmarks & Known Limitations](docs/08-benchmark-and-known-limitations.md)
- [Cross-Platform Contract (Windows .NET 8)](docs/cross-platform-contract.md)
