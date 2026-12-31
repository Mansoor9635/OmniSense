# 09 — Production Audit, Feature Truth Matrix & P0–P4 Plan

**Audit Date:** 2026-12-31  
**Baseline Commit:** `c6ba776` (`main`, clean working tree)  
**Toolchain:** Gradle `9.6.0`, AGP `9.5.3` (built-in Kotlin `2.4.21`), JDK `25.0.4.1`, `compileSdk 37.1`, `targetSdk 36`, `minSdk 26`, NDK/CMake **not installed**.

## 1. Repository Inventory & Baseline Status

- **22 Gradle modules:** `:app`, `:core:{common,domain,parser,designsystem,ui,permissions,media,ml,index}`, `:data:{database,repository,workers}`, `:feature:{onboarding,search,visualsearch,peek,explore,collections,privacy,indexing,saved,settings}`.
- **Baseline commands passing before new work:**
  - `:core:domain:test`, `:core:parser:test`, `:data:database:testDebugUnitTest` — **PASS**
  - `:app:verifyOfflineManifestNoInternet`, `:app:verifyOfflineReleaseManifestNoInternet` — **PASS** (zero `INTERNET`, zero `TransportBackendDiscovery`, zero `ai.onnxruntime.TelemetryInitializer`)
  - `:app:lintDebug` — **0 errors, 9 warnings**
  - `:app:assembleRelease` — **PASS** (signed v2 `arm64-v8a` `64.21 MB`, `universal` `220.26 MB`, `9/9` `arm64-v8a` 16 KB ELF aligned).
- **Existing gaps found by code audit:**
  1. **No automatic model acquisition:** `ModelPacksScreen` required manual `"Import .onnx"` file picking — unacceptable for consumer UX.
  2. **No `INTERNET` flavor for opted-in HTTPS model downloads:** Base manifest stripped `INTERNET`, leaving no automatic download path.
  3. **Missing ONNX text tokenizer & `embedText()`:** `OnnxEmbeddingEngine.kt` stored `textPackPath` without WordPiece tokenization or text embedding execution.
  4. **No Text-to-Image (`Create`) pipeline:** Zero `ImageGenerator` / diffusion code existed in the repository.
  5. **No Image-to-Image (`Edit with words`) AI pipeline:** No VAE encoder / img2img inference backend existed; `cuesetac/sd15-mediapipe`'s `sd15-mediapipe.zip` explicitly omits the VAE encoder (`"the VAE encoder is left out because text-to-image doesn't use it"`).
  6. **Missing structured error taxonomy, capability tier profiler (A–D), resumable download manager with state machine, and atomic install/rollback.**
  7. **Search Locations & permission recovery UX:** `IndexHubScreen` lacked provider labels, explicit `Reconnect folder`, `Remove from search` confirmation clarifying files stay on device, and in-context `PermissionDenied`/`Open Settings` recovery states.
  8. **Missing GitHub Actions CI workflows & Compose UI / download-manager / registry / capability unit test suites.**
  9. **Missing `bundleRelease` (AAB) verification and consumer Help / Privacy / Store-listing docs.**
  10. **Minor deprecation warnings:** `BasicTextField(value=...)` (`OmniComponents.kt`), `Slider(value=...)` (`MediaPeekContent.kt`), `rememberModalBottomSheetState` (`SearchScreen.kt`).

## 2. Feature Truth Matrix (Baseline — Pre-Expansion)

| Feature | UI exists | Backend exists | End-to-end works | Tested | Release status (baseline) |
| --- | --- | --- | --- | --- | --- |
| Universal search (apps, settings, media, SAF) | Yes | Yes | Yes | Unit + Emu QA | Fully working |
| Natural-language query parser | Yes | Yes | Yes | Unit + JVM Bench | Fully working |
| OCR text-in-screenshot search & highlights | Yes | Yes | Yes | Emu QA | Fully working |
| QR & barcode indexing | Yes | Yes | Partial (no seeded QR QA) | Compile + code audit | Partially working |
| PDF content search & page jump | Yes | Yes | Yes (PDFBox) | Compile + code audit | Partially working |
| Code & text preview | Yes | Yes | Yes | Compile + code audit | Partially working |
| Safe bounded ZIP archive browser | Yes | Yes | Yes | Compile + code audit | Partially working |
| Audio/Video Peek (Media3) | Yes | Yes | Yes (Audio Emu QA) | Emu QA (WAV) | Fully working (Video untested on Emu) |
| Duplicate detection (Exact/Resized/Similar) | Yes | Yes | Yes | Unit + Emu QA | Fully working |
| Sensitive-data audit & pixel-baked redaction | Yes | Yes | Yes | Emu QA | Fully working |
| Automatic AI model setup & download | **No** (manual `.onnx` import) | **No** | **No** | **No** | Broken / missing for consumers |
| Device capability tiers (A–D) | **No** | **No** | **No** | **No** | Missing |
| Semantic text embeddings (`all-MiniLM-L6-v2`) | Partial | **No tokenizer** | **No** | **No** | Backend incomplete |
| Semantic visual embeddings (`SigLIP 2`) | Partial (dHash fallback) | Partial (`embedImage` only) | **No text encoder** | **No** | Partially working |
| Text-to-image (`Create`) | **No** | **No** | **No** | **No** | Missing |
| Image-to-image / AI editing | **No** | **No** | **No** | **No** | Blocked (no VAE-encoder mobile model pack) |
| Permission onboarding & recovery | Partial | Partial | Yes (`DENIED->GRANTED` fixed) | Emu QA | Partially working |
| Search locations / folder reconnect UX | Minimal | Partial | Yes (basic) | Manual code audit | Needs consumer upgrade |
| Biometric audit lock | Yes | Yes | Compile only (no HW bio) | No HW test | Partially working |
| Widget, QS Tile, Shortcuts, Share targets | Yes | Yes | Share verified on Emu | Emu QA (Share) | Partially working |
| CI/CD quality gates (`.github/workflows`) | N/A | **No** | **No** | **No** | Missing |
| Play App Bundle (`bundleRelease`) | N/A | Configured | Not run | Not run | Not tested |

## 3. Permission & Manifest Audit (Google Play Aug 31, 2026 `targetSdk 36`)

| Permission | Purpose | Core need? | Scoped alternative | API applicability | Decision |
| --- | --- | --- | --- | --- | --- |
| `INTERNET` | One-time user-approved HTTPS model downloads (`connected` flavor only) | Only for auto model download | Manual import / `offline` flavor | All APIs | **Keep in `connected` flavor ONLY; stripped in `offline` flavor** |
| `ACCESS_NETWORK_STATE` | Detect Wi-Fi vs metered before large downloads | Yes (`connected`) | N/A | All APIs | Keep in `connected` (transitive in `offline`) |
| `READ_MEDIA_IMAGES` | Universal photo/screenshot OCR, duplicate cleanup | Yes (search/audit core) | Photo Picker used for single-image Visual Search & editing | API 33+ | Keep with Play Console declaration |
| `READ_MEDIA_VIDEO` | Universal video filename/metadata search | Yes (search core) | Photo Picker where single item | API 33+ | Keep with Play Console declaration |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Partial media access support | Yes | N/A | API 34+ | Keep |
| `READ_MEDIA_AUDIO` | Universal audio search | Yes (search core) | SAF for single file | API 33+ | Keep |
| `READ_EXTERNAL_STORAGE` | Legacy media access (`maxSdkVersion="32"`) | Yes (API 26–32) | N/A | API ≤ 32 | Keep capped at 32 |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | Optional Sensitive-data audit lock | Optional | Device lock | All APIs | Keep |
| `MANAGE_EXTERNAL_STORAGE` | Not used | **No** | SAF `OpenDocumentTree` | — | **Explicitly NOT requested** |
| `QUERY_ALL_PACKAGES` | Not used | **No** | `<queries>` `MAIN`/`LAUNCHER` | — | **Explicitly NOT requested** |
| `CAMERA` / `RECORD_AUDIO` | Not used | **No** | Not needed yet | — | **Explicitly NOT requested** |
| `POST_NOTIFICATIONS` | Only if foreground download notification added | Optional | In-app download state | API 33+ | Only request in-context before background download |

## 4. Prioritized Implementation Plan (P0–P4)

- **P0 (Release-blocking architecture & honesty):**
  - Introduce `connected` (default consumer build: HTTPS model downloads strictly allowlisted to `huggingface.co` / `cdn-lfs*.hf.co`, zero upload/telemetry) and `offline` (zero `INTERNET`) product flavors.
  - Build central `ModelDescriptor` registry with **real, verified, non-gated Hugging Face URLs + pinned SHA-256 checksums + licenses** (`all-MiniLM-L6-v2` Apache 2.0, `multilingual-e5-small` MIT, `siglip2-base-patch16-224` vision Apache 2.0, `sd15-mediapipe` CreativeML OpenRAIL-M).
  - Build conservative `DeviceCapabilityProfiler` (Tiers A–D using `ActivityManager.MemoryInfo`, `StatFs`, `Build.SUPPORTED_ABIS`, `Build.VERSION.SDK_INT`, thermal/battery checks).
  - Build resumable HTTPS `ModelDownloadManager` with explicit state machine, byte-accurate progress, HTTP `Range` resume, bounded retry, streaming SHA-256 verification, atomic temp→installed rename, rollback, cancellation, cleanup, and removal.
- **P1 (Real AI features & WordPiece tokenizer):**
  - Implement pure-Kotlin WordPiece tokenizer (`vocab.txt`) + real ONNX Runtime `embedText()` for `all-MiniLM-L6-v2` and wire semantic document search end-to-end (tested on real downloaded artifact on emulator!).
  - Integrate **MediaPipe `tasks-vision-image-generator:0.10.26.1`** in `Create` screen for **real on-device Text-to-Image (SD 1.5)** with `GenerationUiState`, honest stage progress, CreativeML OpenRAIL-M acceptance disclosure, MediaStore PNG/JPEG/WebP saving, Library/Recent Creations, and cancellation — guarded by conservative RAM/ABI checks (8 GB+ RAM recommended; never fakes images!).
  - Keep **Image-to-Image AI editing** honestly gated (do **not** fake with color filters!) with clear explanation that the bundled-free `sd15-mediapipe` SD 1.5 model omits the VAE encoder, while providing real non-destructive local image tools (Photo Picker, redaction/blur/pixelate, zoom/pan, comparison).
- **P2 (Permissions, Search Locations, Navigation & Consumer UX Polish):**
  - Upgrade `IndexHubScreen` into a consumer-friendly **Search locations** manager with provider labels, status (`Accessible`, `Partial`, `Access changed`, `Disabled`), Reconnect folder, Remove from search (files stay safe on device), and in-context denial recovery.
  - Add top-level `Create` destination (4 or 5 concise tabs: `Search`, `Create`, `Explore`, `Saved`, `Settings` — keeping clean navigation with adaptive rail on tablets) and consumer-friendly Help & Privacy sheet.
  - Apply unified error taxonomy & consumer microcopy table across all screens.
- **P3 (Automated Tests, CI & Release Engineering):**
  - Unit tests for: `ModelRegistry`, `DeviceCapabilityProfiler`, `ModelStateMachine`, `ModelDownloadManager` (using local `com.sun.net.httpserver.HttpServer` — covering success, HTTP Range resume, no-range fallback, checksum mismatch, timeout, insufficient storage, cancellation, duplicate prevention, rollback!), `WordPieceTokenizer`, `GenerationUiState`, and permission recovery logic.
  - Add `.github/workflows/android-ci.yml` PR quality gate (`assembleConnectedDebug`, `lintConnectedDebug`, unit tests, `verifyOfflineManifestNoInternet`).
- **P4 (Verification, Store Docs & Final Verdict):**
  - Verify `bundleConnectedRelease` (AAB), `assembleConnectedRelease`, `assembleOfflineRelease`, 16 KB ELF alignment check (including MediaPipe `.so` libraries!), Compose/emulator QA of `Create` + automatic `all-MiniLM-L6-v2` download & real inference, Play Data Safety / privacy policy draft / store listing doc, and honest final acceptance matrix.

## 5. Final Verified v0.2.0 Feature Acceptance Matrix

| Feature | Implemented | End-to-end verified | Unit tests | Integration tests | UI tests | Real device | Release build | Known limitations |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Universal search (apps, settings, media, SAF) | PASS | PASS | PASS | PARTIAL | NOT TESTED | NOT TESTED | PASS | Emu QA only |
| Natural-language query parser | PASS | PASS | PASS | PARTIAL | NOT TESTED | NOT TESTED | PASS | JVM benchmarked |
| OCR text-in-screenshot & highlights | PASS | PASS | PARTIAL | PARTIAL | NOT TESTED | NOT TESTED | PASS | Emu QA only |
| QR & barcode indexing | PASS | PARTIAL | NOT TESTED | NOT TESTED | NOT TESTED | NOT TESTED | PASS | Needs seeded QR QA |
| PDF search & page jump | PASS | PARTIAL | NOT TESTED | NOT TESTED | NOT TESTED | NOT TESTED | PASS | Needs multi-page Emu QA |
| ZIP archive tree browser | PASS | PARTIAL | NOT TESTED | NOT TESTED | NOT TESTED | NOT TESTED | PASS | Bounded preview only |
| Audio/Video Peek (Media3) | PASS | PARTIAL (WAV) | NOT TESTED | NOT TESTED | NOT TESTED | NOT TESTED | PASS | Video playback untested |
| Duplicates (Exact/Resized/Similar) | PASS | PASS | PASS | PARTIAL | NOT TESTED | NOT TESTED | PASS | Emu QA verified |
| Sensitive-data audit & redaction | PASS | PASS | PASS | PARTIAL | NOT TESTED | NOT TESTED | PASS | Emu QA verified |
| Automatic model registry & capability tiers | PASS | PASS | PASS | PASS | NOT TESTED | **PASS (`vivo I2304`)** | PASS | `TIER_C_CREATIVE` detected on 7.1 GB SM8550; `TIER_B_ENHANCED` copy clarified |
| Resumable HTTPS model download + SHA-256 | PASS | PASS (MiniLM + SD 1.5) | PASS (9 HTTP tests) | PASS | NOT TESTED | **PASS (`1.93 GB` Jio 5G)** | PASS | `14.0–18.6 MB/s`, metered prompt + SHA-256 + safe unzip (`1,041` entries) verified |
| WordPiece tokenizer + ONNX `embedText()` | PASS | PARTIAL | PASS | NOT TESTED | NOT TESTED | NOT TESTED | PASS | Tokenizer & download verified; semantic ranking E2E on corpus pending |
| Text-to-image photo retrieval (`CLIP ViT-B/32`) | PASS | **PASS** | PASS (`ClipBpeTokenizer` + registry) | PASS | NOT TESTED | **PASS (`vivo I2304`)** | PASS | `147.0 MB` MIT pack verified; `78` real photos embedded in `8.14 s` (`104 ms/photo`, `228.1 MB` PSS); progressive Layer 3 **`Visual match`** fusion in Search + Visual Search |
| Text-to-image (`Create`, MediaPipe SD 1.5) | PASS | **PASS** | PASS (state/compat) | PASS | NOT TESTED | **PASS (`vivo I2304`)** | PASS | `512×512` `12`-step OpenCL: `32.2 s` cold init, `10.95 s` denoise+VAE, `3.04 GB` peak PSS, `Thermal Status: 3` on repeat runs. Note: upstream MediaPipe `#6212` deprecated task; OpenCL, Flogger, `protobuf-java`, & serialization plugin fixes applied |
| Image-to-image (AI VAE restyling) | BLOCKED | BLOCKED | NOT APPLICABLE | NOT APPLICABLE | NOT APPLICABLE | NOT TESTED | NOT APPLICABLE | `sd15-mediapipe.zip` omits VAE encoder; honest local redaction offered instead |
| Local photo editing (zero-perm Photo Picker) | PASS | PARTIAL | NOT TESTED | NOT TESTED | NOT TESTED | NOT TESTED | PASS | Blackout/pixelate copy; needs Emu pick flow |
| Search locations & permission recovery | PASS | PASS | PARTIAL | PARTIAL | NOT TESTED | **PASS (`vivo I2304`)** | PASS | `170` items indexed on phone (`68` apps, `15` settings, `78` photos, `9` audio) |
| Offline air-gapped flavor (`offline`) | PASS | PASS (manifest) | PASS | NOT APPLICABLE | NOT TESTED | NOT TESTED | PASS | Zero `INTERNET`, zero telemetry |
| Play App Bundle (`bundleConnectedRelease`) | PASS | PASS | NOT APPLICABLE | NOT APPLICABLE | NOT TESTED | NOT TESTED | PASS | Signed `118.96 MB` `.aab` |
| CI workflow (`.github/workflows/android-ci.yml`) | PASS | NOT TESTED | NOT APPLICABLE | NOT APPLICABLE | NOT APPLICABLE | NOT APPLICABLE | NOT APPLICABLE | Ready for next GitHub push |

**Final Verdict:** **READY FOR CLOSED / INTERNAL TESTING** (real `arm64-v8a` SD 1.5 generation, `1.93 GB` download, cold start `226 ms`, `168.3 MB` idle PSS, and R8 release execution are all verified on `vivo I2304`; complete `Save PNG` MediaStore verification, biometric prompt, widget, QS tile, QR, multi-page PDF, video Peek, and Play Console photo/video declaration before public production release).
