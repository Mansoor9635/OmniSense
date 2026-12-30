# 05 — Modular Architecture, Dependency & Model Approval Gate, Benchmarks & Roadmap

> **Phase 0 Deliverable** — **NO** heavy dependencies or AI model packs have been added yet. Review and approve Sections 4–5 before Phase 1 Gradle setup and Phase 3 ML adoption.

---

## 1. Modular Gradle Architecture

```text
OmniSense/
├── app/                     # Entry point, DI root, Navigation host, Widget, QS Tile, Share targets, offline/connectedPacks flavors
├── core/
│   ├── common/              # Coroutine dispatchers, Result/Outcome, Clock, logging sanitizer (zero PII)
│   ├── domain/              # Pure Kotlin/JVM portable models (zero Android imports!), repository interfaces, use cases, RRF ranker
│   ├── parser/              # Pure Kotlin/JVM offline natural-language query parser, date/size parser, entity & secret detector
│   ├── index/               # Tier 0–3 indexing orchestrator, content fingerprinter, archive/doc/PDF extractors, checkpoint/poison-list
│   ├── ml/                  # Interfaces + optional engines: OCR, barcode, pHash/blur, embedding runtime, model-pack SHA-256 verifier
│   ├── designsystem/        # Optical Depth theme, contrast solver, typography, spacing, motion, haptics, icons
│   ├── ui/                  # Shared Search, Media, Peek, Index, and Primitive Compose components
│   ├── permissions/         # Photo/Video partial+full, Audio, SAF persistable trees, Contacts/Calendar, Camera, Notifications
│   ├── media/               # MediaStore sync, EXIF orientation, thumbnail sampler, redacted-pixel exporter, audio/video helper
│   └── security/            # Biometric gate wrapper, redaction masking utils, diagnostics sanitizer, Auto-Backup exclusion checks
├── feature/
│   ├── onboarding/          # S01–S03
│   ├── search/              # S04–S05, S18 (shortcuts help)
│   ├── visualsearch/        # S06
│   ├── peek/                # S07 (Image/OCR, PDF, Code/Doc, Archive, Video, Audio, Missing) + S08 (Redaction Editor)
│   ├── explore/             # S09
│   ├── collections/         # S10–S11 (Smart Collections + Duplicates Comparison)
│   ├── privacy/             # S12 (Sensitive-Data Audit)
│   ├── indexing/            # S14–S15, S17 (Index & Privacy Hub, Model Packs, Skipped Items)
│   ├── saved/               # S13
│   └── settings/            # S16
├── data/
│   ├── database/            # Room 3 (or 2.8) + Bundled SQLite FTS5, migrations, DAOs, vector blob storage
│   ├── repository/          # Concrete repositories implementing :core:domain interfaces
│   └── workers/             # WorkManager Tier 1–3 workers, battery/charging/thermal constraints
├── docs/                    # Phase 0 specs, cross-platform-contract.md, release & benchmark reports
└── benchmarks/              # Macrobenchmark (startup, scroll jank) & Microbenchmark (search p50/p95, RRF, parser)
```

> **Windows Companion Alignment:** `:core:domain` and `:core:parser` are pure Kotlin/JVM modules (`java-library` + `kotlin-jvm`) with **zero `android.*` imports**, ensuring 1:1 semantic parity with the future C#/.NET 8 Windows companion documented in [cross-platform-contract.md](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/docs/cross-platform-contract.md).

---

## 2. State Management & Process-Death Resilience

Every major screen exposes a sealed immutable `UiState` (never a single `isLoading: Boolean`):

```kotlin
sealed interface OmniUiState<out T> {
    data object Initial : OmniUiState<Nothing>
    data class Loading(val stageLabel: String? = null) : OmniUiState<Nothing>
    data class PartialContent<T>(val data: T, val statusBanner: StatusBanner) : OmniUiState<T>
    data class Content<T>(val data: T) : OmniUiState<T>
    data class Empty(val reason: EmptyReason) : OmniUiState<Nothing>
    data class Error(val error: UserFacingError) : OmniUiState<Nothing>
    data class PermissionRequired(val source: ContentSourceType, val partial: Boolean) : OmniUiState<Nothing>
    data class Paused(val reason: PauseReason, val partialData: Any? = null) : OmniUiState<Nothing>
    data class Unavailable(val reason: UnavailableReason) : OmniUiState<Nothing>
    data class Refreshing<T>(val data: T) : OmniUiState<T>
}
```

- `SavedStateHandle` persists: raw query, active editable filter chips, selected scope, visual search reference URI & mode, Peek item ID + page/line/timestamp, list/grid mode, and active tab.
- `LazyListState` / `LazyGridState` keys use stable `itemId`s so streaming semantic results merge without jump-scrolling or losing focus.

---

## 3. Hybrid Search Engine, RRF & Tier 0–3 Indexing Pipeline

### Three Independent Search Layers
1. **Layer 1 — Instant Metadata & Filename (in-memory trie/index + SQLite B-tree):**
   - Exact match → Prefix → Token → Acronym (`"osn"` → `OperatingSystemNotes.pdf`) → Subsequence → Bounded typo tolerance (Damerau–Levenshtein ≤ 1 for len ≥ 4, ≤ 2 for len ≥ 7) → Normalized path match.
   - Exact filename/app matches receive safeguarded priority boost.
2. **Layer 2 — Full-Text Search (SQLite FTS5 via `androidx.sqlite:sqlite-bundled`):**
   - Virtual tables using `unicode61` tokenizer (with diacritic stripping) + optional `trigram` auxiliary index for substring code/path matching.
   - Indexes: PDF page text, DOCX/PPTX/XLSX/EPUB/TXT/MD/JSON/CSV/XML/HTML/source code, OCR text (with block/line IDs mapped to normalized bounding boxes), archive member paths, QR payloads, speech transcripts, saved snippets.
   - Uses `bm25()` with field weights (title > heading > body > path) and `snippet()` for genuine match spans + page/line/timestamp evidence.
3. **Layer 3 — Local Semantic & Visual Search (Phase 3, opt-in model packs):**
   - Text-to-image & image-to-image (joint vision-language embeddings).
   - Meaning-based document search & video-keyframe matching.
   - Quantized INT8/FP16 normalized vectors stored in compact memory-mapped/binary shards (or `sqlite-vec` if NDK approved). Brute-force dot product over 25k–50k 512d–768d INT8 vectors runs in tens of milliseconds on ARM64 without heavy HNSW graph RAM overhead.

### Reciprocal Rank Fusion (RRF) & Ranking Profiles
$$\text{score}(d) = \text{exactSafeguard}(d) + \sum_{l \in \{L1, L2, L3\}} w_l \cdot \frac{1}{k + \text{rank}_l(d)}$$
- Default `k = 60`.
- Ranking profiles:
  - **Balanced:** `(w1=1.2, w2=1.0, w3=0.7)`
  - **Exact-first:** `(w1=1.8, w2=1.1, w3=0.25)`
  - **Semantic emphasis:** `(w1=0.9, w2=0.8, w3=1.3)`
- **Deterministic tie-breaking:** higher exact tier → newer `modifiedEpochMs` → shorter normalized title → lexicographic `itemId`.
- **Deduplication:** merged by `itemId`, preserving the **union of MatchEvidence** entries so the best snippet and all matching layers remain explainable.
- **No fake confidence percentages:** UI shows human labels (`Filename`, `PDF · Page 4`, `Text in screenshot`, `Visual match`, `Exact copy`, `Resized copy`). Raw cosine/BM25 scores appear only inside an optional "Match details" sheet with plain explanations.

### Tier 0–3 Indexing Pipeline
- **Tier 0 — Instant (target < 2 s):** Launcher apps, verified Settings intents, MediaStore photo/video/audio metadata, SAF folder shallow listing.
- **Tier 1 — Recent content:** Last 30–90 days screenshots/photos OCR + QR, recent Downloads/Documents PDF & text extraction.
- **Tier 2 — Deep indexing:** Full-library OCR, archive entries (bounded: max depth 3, max entries 50k, max header budget, zero full extraction), perceptual hashes (`dHash`/`pHash`), blur heuristic (Laplacian variance), dominant colors, duplicate grouping, embeddings.
- **Tier 3 — Advanced media (opt-in, charging-only default):** Sparse video keyframes (scene-change or 1 frame / 5–10 s capped), optional speech/video transcription via `whisper.cpp` (only if approved).
- **Resilience:** Checkpoint row per source/batch, retry cap = 3, poison-file skip list (viewable in S17), chunked transactions (100–250 rows), thermal status listener (`PowerManager.addThermalStatusListener` API 29+), battery level & charging rules, low-storage guard (< 500 MB free pauses Tier 2/3).

---

## 4. Dependency & AI Model Approval Gate

> [!IMPORTANT]
> **Approval Required:** None of the heavy libraries or AI model packs below have been added to any Gradle file yet. Please review licenses, size impacts, GMS dependencies, and NDK requirements before approving Phase 1 / Phase 3 adoption.

### 4.1 Core Build & Jetpack Stack (Phase 1 Foundation)

| Candidate | Version | License | Purpose | Size Impact | Min API / Offline | Security & Notes |
| --- | --- | --- | --- | --- | --- | --- |
| AGP / Gradle | `9.5.0` / `9.6.0` (cached) | Apache 2.0 | Build system | Build-time only | JDK 17–21 (verify Studio JBR JDK 25) | Pin JDK 21 toolchain if KSP/Hilt flags JDK 25 |
| Kotlin + Serialization + Coroutines | `2.5.0` | Apache 2.0 | Language, JSON DTOs, structured concurrency | ~1.5 MB post-R8 | API 26+, 100% offline | Verify KSP compatibility with Kotlin 2.5.0 at bootstrap |
| Jetpack Compose BOM + Material 3 | `2026.11.01` / `1.5.0` | Apache 2.0 | UI framework | ~3–4 MB post-R8 | API 26+, 100% offline | Material 3 Expressive stable; custom Optical Depth overrides defaults |
| Material 3 Adaptive | `1.3.0` | Apache 2.0 | WindowSizeClass, foldable hinge, two-pane | ~0.3 MB | API 26+, 100% offline | Required for tablet/foldable spec |
| Navigation Compose | `2.10.2` | Apache 2.0 | Type-safe navigation + predictive back | ~0.25 MB | API 26+, 100% offline | Avoid alpha Nav3 for production stability |
| Hilt (Dagger) | `2.61.4` | Apache 2.0 | DI | ~0.2 MB | API 26+, 100% offline | Compile-time verified graph |
| Lifecycle / Activity / Core KTX | `2.10.0` / `1.11.0` | Apache 2.0 | Lifecycle-aware Flows, edge-to-edge, Photo Picker | ~0.4 MB | API 26+, 100% offline | Standard baseline |
| DataStore Preferences | `1.3.0` | Apache 2.0 | User settings & theme prefs | ~0.2 MB | API 26+, 100% offline | Excluded from cloud backup if sensitive |
| WorkManager | `2.12.0` | Apache 2.0 | Tier 1–3 constrained background indexing | ~0.35 MB | API 26+, 100% offline | Supports charging/battery/storage constraints |
| Coil 3 (`coil-compose` only) | `3.7.0` | Apache 2.0 | Local thumbnails (**NO** `coil-network-okhttp`) | ~0.4 MB | API 26+, 100% offline | Strictly local URI fetchers only |
| ExifInterface | `1.4.2` | Apache 2.0 | Orientation, capture date, EXIF metadata | ~0.15 MB | API 26+, 100% offline | Essential for accurate OCR box rotation |
| Biometric (`biometric-compose`) | `1.4.0` | Apache 2.0 | Optional app/audit lock | ~0.2 MB | API 26+, 100% offline | Device credential / Class 3 biometric |
| Glance AppWidget | `1.2.0` | Apache 2.0 | Home-screen search widget | ~0.4 MB | API 26+, 100% offline | Phase 4 |
| Media3 (`exoplayer`, `ui`) | `1.9.5` | Apache 2.0 | Local audio/video Peek + seeking | ~1.5–2.5 MB | API 26+, 100% offline | Phase 4; no network datasource modules |
| Inter font (optional) | Variable / 400–600 | SIL OFL 1.1 | Optical Depth typography | ~0.3 MB subsetted | 100% offline | Alt: system variable sans-serif (0 MB) |

### 4.2 Database & Full-Text Search (Decision Needed)

| Option | Version | License | APK Impact | 16 KB Status | Trade-off |
| --- | --- | --- | --- | --- | --- |
| **A. Room 3 + `sqlite-bundled` *(Recommended)*** | `3.0.3` + `2.7.1` | Apache 2.0 | ~1.5–2.2 MB (`arm64-v8a` `.so`) | Verify ELF alignment on `libsqliteJni.so` during build | **Native `@Fts5` annotation**, consistent SQLite 3.x + FTS5 + BM25 across API 26–37, KMP-aligned with Windows SQLite FTS5 |
| B. Room 2.8.5 + `sqlite-bundled` | `2.8.5` + `2.7.1` | Apache 2.0 | ~1.5–2.2 MB | Verify ELF alignment | More battle-tested ecosystem w/ Hilt, **no `@Fts5` annotation** (requires manual FTS5 virtual table DDL via driver) |

### 4.3 PDF Parsing & Rendering (Decision Needed)

| Option | Version | License | APK Impact | Trade-off |
| --- | --- | --- | --- | --- |
| **A. Native `PdfRenderer` / `androidx.pdf` + PDFBox-Android (hybrid) *(Recommended)*** | OS API 35+ / `1.0.0-beta01` + `2.0.27.0` | Apache 2.0 | ~4–8 MB (PDFBox fonts/CMaps) | Zero-bloat native rendering + search on API 35+; reliable offline background text extraction & page mapping on API 26–34 via PDFBox-Android |
| B. Native `PdfRenderer` / `androidx.pdf` only | OS / `1.0.0-beta01` | Apache 2.0 | ~0.5 MB | Ultra-lean, **but no text extraction/search on API 26–34** without Mainline backport |
| C. Pdfium (`pdfium-android`) | Community wrapper | BSD | ~8–15 MB native `.so` | Heavy native binaries; older wrappers lag on 16 KB page-size alignment |

### 4.4 Office Documents, EPUB & Archives (Decision Needed)

| Category | Recommended | Version | License | Size | Alternative & Why Rejected |
| --- | --- | --- | --- | --- | --- |
| DOCX / PPTX / XLSX | **Custom streaming `ZipFile` + `XmlPullParser`** | Built-in | Apache 2.0 (platform) | **0 MB** | **Reject Apache POI** — adds multi-MB bloat, huge DEX count, high RAM on large spreadsheets; OOXML text extraction only needs bounded XML streaming |
| HTML / XML / EPUB chapters | `org.jsoup:jsoup` | latest stable (`1.18+`/`1.19+`) | MIT | ~0.4 MB | Safe, zero-dep HTML text extractor; EPUB container parsed via `ZipFile` + `XmlPullParser` (avoids LGPL `epublib` + SLF4J baggage) |
| ZIP (advanced/AES/Zip64) | `net.lingala.zip4j:zip4j` | `2.12.0` | Apache 2.0 | ~0.2 MB | Optional over `java.util.zip` for encrypted/Zip64 header listing |
| 7Z / TAR / XZ / GZ | `org.apache.commons:commons-compress` + `org.tukaani:xz` | `1.28.0` / `1.10+` | Apache 2.0 / 0BSD | ~1.2 MB | Pure Java/Kotlin — zero `.so` / 16 KB page-size headaches; bounded listing prevents zip-bomb DoS |

### 4.5 On-Device OCR & Barcode Scanning (Decision Needed)

| Capability | Option | Version | License | APK Impact | Model Size | GMS Required? | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **OCR** | A. ML Kit Text Recognition **Bundled** *(Recommended for true Day-1 offline)* | `16.0.1` | Proprietary Google ToS | ~4 MB (`arm64`) | Bundled | No (works offline immediately) | High accuracy + word/line bounding boxes; force `androidx.camera:camera-core:1.4.2+` for 16 KB `libimage_processing_util_jni.so` alignment; audit `.so` files |
| **OCR** | B. ML Kit Text Recognition **Unbundled** | `19.0.2` (Play Svcs) | Proprietary Google ToS | ~0.3 MB | ~4 MB via Play Svcs | **Yes** | Needs Play Svcs download; breaks pure AOSP / offline-first Day-1 promise |
| **OCR** | C. Tesseract (`tess-two`) | Community | Apache 2.0 | ~20–40 MB native | 4–50 MB/lang | No | Pure FOSS / AOSP-safe, but much heavier APK, slower, and weaker on noisy screenshots |
| **Barcode/QR** | A. ML Kit Barcode **Bundled** | `17.3.0` | Proprietary Google ToS | ~2.2–3 MB | Bundled | No | Best accuracy on blurry/angled codes; verify 16 KB `.so` alignment |
| **Barcode/QR** | B. `zxing-cpp` | Upstream NDK | Apache 2.0 | ~0.5–1.2 MB | None | No | Requires installing **NDK + CMake**; FOSS & 16 KB compliant when compiled with modern NDK flags |

### 4.6 Phase 3 ML Runtimes & Downloadable AI Model Packs (Opt-In Only)

| Component | Version / Source | License | Commercial OK? | Runtime APK Impact | Download / Installed Size | Est. RAM | Notes / Risks |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **LiteRT** (Google AI Edge) | latest stable | Apache 2.0 | **Yes** | ~2–6 MB (`arm64`) | — | Runtime | Best for Android GPU/NPU delegates + `.tflite` models |
| **ONNX Runtime Android** | `1.32.0` | MIT | **Yes** | ~5–15 MB (`arm64`; smaller w/ selective build) | — | Runtime | Broadest ecosystem for HuggingFace INT8 ONNX models; **recommend over shipping both** |
| **sqlite-vec** | latest source | MIT / Apache-2.0 | **Yes** | < 1 MB `.so` | Data-only | Low | **Needs NDK + CMake** to compile w/ 16 KB alignment; alternative: Kotlin/NEON INT8 brute-force cosine |
| **`google/siglip2-base-patch16-224`** *(Recommended vision-language)* | ONNX INT8 (`q8`) | **Apache 2.0** | **Yes** | 0 MB (pack) | **~100–110 MB** (FP32 ~390–412 MB) | ~350–550 MB peak | Strong zero-shot photo search & image-to-image; must benchmark INT8 export quality on mobile |
| ~~`MobileCLIP` / `MobileCLIP2`~~ | Apple ML | **Apple ML Research License** | **NO (Research Only!)** | — | ~70–150 MB | — | **REJECTED for commercial product** unless separate Apple license obtained |
| **`multilingual-e5-small`** *(Recommended multilingual text)* | ONNX INT8 | **MIT** | **Yes** | 0 MB (pack) | **~112 MB** (FP32 ~450 MB) | ~250–400 MB peak | 100+ languages, strong semantic doc search |
| **`BAAI/bge-small-en-v1.5`** | ONNX INT8 | **MIT** | **Yes** | 0 MB (pack) | **~32–35 MB** | ~120–200 MB peak | Compact English-only alternative |
| **`all-MiniLM-L6-v2`** | ONNX INT8 | **Apache 2.0** | **Yes** | 0 MB (pack) | **~22–25 MB** | ~100–160 MB peak | Ultra-lean English-only pack |
| **`whisper.cpp` (`tiny` / `base` INT5)** *(Phase 4 optional)* | GGML/GGUF | **MIT** | **Yes** | ~1–2 MB `.so` | **~31 MB** (`tiny`) / **~57 MB** (`base`) | ~150–350 MB peak | **Needs NDK + CMake**; opt-in charging-only audio/video transcript pack |

> [!TIP]
> **Recommended Approval Bundle for Lowest Risk & Best Craft:**
> - **Phase 1–2 Base APK (`arm64-v8a`):** Room 3 (`3.0.3`) + `sqlite-bundled`, native `PdfRenderer`/`androidx.pdf` + `PDFBox-Android`, streaming `XmlPullParser` Office/EPUB + `jsoup`, `commons-compress` + `xz` (+ `zip4j`), Coil 3 (local only), **Inter** subsetted (or system sans), plus **ML Kit OCR & Barcode Bundled** *(confirm if proprietary Google ToS is acceptable vs pure-FOSS Tesseract/`zxing-cpp`)*.
> - **Phase 3 Optional Model Packs (downloaded or imported separately with SHA-256 verification):** `ONNX Runtime Android` (or `LiteRT`), **`SigLIP 2 Base INT8`** (Apache 2.0 — **not** MobileCLIP), and **`multilingual-e5-small INT8`** (MIT) or **`all-MiniLM-L6-v2 INT8`** (Apache 2.0).

---

## 5. Estimated APK & Storage Footprint (`arm64-v8a` Release, R8 Enabled)

*Estimates only — actual measured values will replace these after Phase 1 and Phase 5 builds.*

| Configuration | Est. `arm64-v8a` APK | Est. Universal APK | Est. Downloaded Packs |
| --- | ---: | ---: | ---: |
| **Core Base (FOSS-only, no bundled OCR/ML)** | ~14–22 MB | ~28–42 MB | 0 MB |
| **Phase 1–2 Recommended Base (+ Bundled SQLite, PDFBox, Commons Compress, ML Kit OCR & Barcode)** | **~24–34 MB** | **~45–65 MB** | 0 MB |
| **+ Phase 3 Runtime (`ONNX Runtime` or `LiteRT`)** | +5–15 MB | +12–30 MB | +135–225 MB (`SigLIP 2` + `e5-small` INT8) or +55–135 MB (`bge`/`MiniLM`) |
| **+ Phase 4 Speech Pack (`whisper.cpp` tiny/base)** | +1–2 MB | +3–5 MB | +31–57 MB |

---

## 6. Benchmark Datasets & Acceptance Targets

All targets below are **acceptance goals** — never fabricate measured results.

### Representative Synthetic Test Datasets (stored outside repo in benchmark harness)
1. **Small (Smoke):** 500 items (150 photos/screenshots w/ synthetic OCR text & QR, 50 PDFs, 100 code/docs, 10 archives, 100 apps/settings, 50 exact/resized duplicates, 15 seeded fake secrets).
2. **Medium (Typical Phone):** 5,000 items (3,000 media, 800 docs/PDFs, 500 code, 50 archives, 100 apps/settings, 550 misc + 200 duplicate pairs + 50 audio/video clips).
3. **Large (Stress):** 25,000 items (18,000 media, 3,500 docs/PDFs, 2,500 code/config, 200 archives, 100 corrupt/password/zip-bomb edge files).

### Acceptance Targets

| Metric | Target | Measurement Tool |
| --- | --- | --- |
| Cold start (TTID) | < 900 ms (mid-range), < 600 ms (flagship) | Jetpack Macrobenchmark |
| Tier 0 instant index (5k items) | < 2,000 ms | Microbenchmark / Instrumentation |
| Layer 1 + FTS5 search p50 / p95 (5k items) | < 25 ms / < 50 ms | Microbenchmark + Perfetto |
| Vector search latency (10k × 768d INT8) | < 60 ms | Phase 3 Microbenchmark |
| Scrolling frame timing | 99%+ frames < 16.6 ms (60 Hz) / < 8.3 ms (120 Hz) | Macrobenchmark `FrameTimingMetric` |
| Idle RAM / Indexing peak RAM (no ML) | < 80 MB / < 250 MB | `dumpsys meminfo` / Profiler |
| Query cancellation | Zero stale emissions across 20 rapid keystroke bursts | Unit + Integration test |
| Retrieval quality (Phase 3) | Precision@5 & Recall@10 measured on labeled 100-query test set | Offline eval harness |

---

## 7. Phased Implementation Roadmap

| Phase | Scope | Exit Gate |
| --- | --- | --- |
| **Phase 0 *(Current)*** | Env inspection, UX architecture, Optical Depth design system + verified contrast, wireframes, dependency/license gate, cross-platform contract, roadmap | **Explicit user approval** of dependencies, OCR/FOSS choice, and build settings |
| **Phase 1 — Flagship Search MVP** | Gradle modular scaffold, `offline` zero-`INTERNET` manifest check, design tokens & theme/accent solver, adaptive nav, Onboarding S01–S03, Search Home S04–S05, Tier 0/1 indexing, Metadata + FTS5, NL parser, RRF, evidence chips, basic previews, state restoration, a11y, unit/UI tests + emulator dark/light screenshots | Clean build, tests passing, verified screenshots |
| **Phase 2 — Peek, Collections & Privacy** | Full Peek Viewer (Image/OCR w/ rotated bbox mapping, PDF page nav, Code line preview, Archive tree), Explore & Storage Breakdown, Smart Collections, Duplicates Comparison, Sensitive-Data Audit, pixel-baked Redaction Editor, Saved & Pinned, Index & Privacy Hub, Skipped Items, missing-file states, full visual consistency audit | All journeys A–E working end-to-end; zero fake controls |
| **Phase 3 — Local Semantic & Visual Intelligence** | Approved runtime (`ONNX Runtime` / `LiteRT`), Model Pack Manager w/ SHA-256 verification & manual import (+ optional `connectedPacks`), `SigLIP 2 Base INT8`, `multilingual-e5-small`/`MiniLM`, Visual Search S06, progressive RRF streaming, quality eval benchmark | Measured recall/latency report + offline verification |
| **Phase 4 — Advanced Media & System Integration** | Sparse video-keyframe indexing, optional `whisper.cpp` transcripts, Audio/Video Peek (Media3), Glance widget, Quick Settings tile, Share target, App shortcuts, Biometric lock, hardware keyboard shortcuts, expanded tablet polish | Tested across API 26–37 emulator / device |
| **Phase 5 — Final Polish & Release Hardening** | Full UI/UX/motion/a11y/privacy/permission/security/error-state audit, 16 KB ELF alignment audit, process-death testing, R8 release builds (`arm64-v8a` + universal APK), Macrobenchmarks, OSS license bundle, build/architecture/benchmark/known-limitations reports | Release artifacts verified on disk |
