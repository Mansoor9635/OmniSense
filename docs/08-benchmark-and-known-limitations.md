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

### Physical Hardware Measurements — `vivo I2304` (`v0.2.0` signed `connected` `arm64-v8a` release APK)

| Metric | Measured Value | Notes |
| --- | --- | --- |
| Device & OS | `vivo I2304` (`SM8550` / Snapdragon 8 Gen 2, Adreno 740), Android `16` (`API 36`), `arm64-v8a` | `MemTotal: 7,445,088 kB` (`7.10 GB`), `149.18 GB` free, `/vendor/lib64/libOpenCL.so` |
| Capability Tier Detected | **`TIER_C_CREATIVE`** (`Creative AI`) | All 4 model packs eligible; honest tight-RAM hint on SD 1.5 |
| Cold Start TTID (`am start -W`) | **`226 ms`** (`WaitTime: 230 ms`) | Beats `< 600 ms` flagship target by `2.6×` |
| Idle / Active RAM (`dumpsys meminfo`) | **`168.3 MB` PSS** (`285.8 MB` RSS) | Dalvik `6.3 MB`, Native `72.2 MB`, Graphics `43.0 MB` |
| Frame Timing (`dumpsys gfxinfo`, `301` frames) | `p50=5 ms`, `p90=10 ms`, `p95=11 ms`, `p99=18 ms` | `8` janky frames (`2.66%`) |
| SD 1.5 Download (`1.93 GB` over Jio 5G) | **`14.0–18.6 MB/s`**, ~`2m 40s` incl. SHA-256 + unzip | `1,041` archive entries, metered prompt respected |
| SD 1.5 Cold OpenCL Init + Weight Load | **`32.2 s`** (`35.9 s` first run) | MediaPipe `diffuser.cc` Environment/UNet/Decoder |
| SD 1.5 Denoising (`512×512`, `Fast` / `12` steps) | **`808–851 ms/step`** (`1,091 ms` step 1, `1,558 ms` step 12 + VAE) | **`10.95 s`** denoising+decode (`9.06 s` prior run) |
| SD 1.5 Peak Generation RAM | **`3,110.7 MB` PSS** (`3.04 GB`) | Single-process MediaPipe GPU allocation |
| SD 1.5 Thermal Status (back-to-back runs) | **`Thermal Status: 3`** (`THERMAL_STATUS_SEVERE` after repeated runs) | Suggest cool-down between repeated generations |
| CLIP ViT-B/32 Download (`147.0 MB`, 4 artifacts) | **`13.6 MB/s`** (~`15 s` incl. SHA-256 verification) | Non-gated MIT, exact 4-file pinned SHA-256 |
| CLIP ViT-B/32 Photo Indexing (`78` real photos) | **`8,135 ms`** (**`104 ms / photo`**), peak **`228.1 MB` PSS** | `512`-dim INT8 (~`516 B/photo`), `0` errors |
| Logcat Crash / R8 / JNI Errors (final APK) | **`0`** | Verified `onnxruntime` 1DS telemetry disabled |

#### Four Production Bugs Caught & Fixed on `vivo I2304` Release APK
1. **OpenCL linker access on Android 12–16:** Added optional `<uses-native-library android:required="false" />` entries for `libOpenCL.so`, `libOpenCL-pixel.so`, and `libOpenCL-car.so` (`app/src/main/AndroidManifest.xml`).
2. **R8 obfuscating Google Flogger:** Added `SourceFile,LineNumberTable` + `-keep class com.google.common.flogger.** { *; }` + `-keep class * extends com.google.common.flogger.backend.LoggerBackend { *; }` (`app/proguard-rules.pro`) to stop `IllegalStateException: no caller found on the stack for: og1`.
3. **MediaPipe protobuf signature mismatch:** Excluded `protobuf-javalite:4.26.1` and added `protobuf-java:4.26.1` (`gradle/libs.versions.toml`, `core/ml/build.gradle.kts`) because `ImageGeneratorOptions.convertToAnyProto()` (across `0.10.14`–`0.10.26.1`) calls `Any$Builder.build()Lcom/google/protobuf/Any;`.
4. **Missing serialization plugin in `:data:repository`:** Added `alias(libs.plugins.kotlin.serialization)` to `data/repository/build.gradle.kts` + explicit `ListSerializer(PersistedCreation.serializer())` + official kotlinx.serialization R8 keep rules.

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

## 2. Not Yet Measured (Requires Large Dataset / Additional Devices)

- **5,000- and 25,000-item on-device search p50/p95, Tier 0 throughput, indexing peak RAM, and battery drain** on physical hardware.
- **ONNX semantic inference latency & Recall@10** on an indexed multilingual corpus (downloads verified; corpus ranking E2E not yet benchmarked).
- **Save PNG MediaStore write on `vivo I2304`** (USB dropped to `unauthorized` right before tapping `Save PNG`; `Recent creations (1)` local PNG persistence inside `filesDir/creations/` is verified and rendered).

## 3. Known Limitations & Honest Gaps

1. **MediaPipe Image Generator upstream deprecation:** Google's MediaPipe team stated in `google-ai-edge/mediapipe#6212` that `tasks-vision-image-generator` is deprecated and no longer receiving GPU fixes. It currently runs smoothly on Adreno 740 (`vivo I2304`), but future releases should plan a migration to an actively maintained runtime (e.g., LiteRT/ExecuTorch or `stable-diffusion.cpp` once NDK/CMake are added).
2. **Image-to-image (AI restyling) unavailable with SD 1.5 pack:** `cuesetac/sd15-mediapipe.zip` omits the VAE encoder; `Create` honestly offers zero-permission local Photo Picker redaction instead of fake filters.
3. **No `whisper.cpp` / speech transcription or sparse video-keyframe ML extraction:** Deferred because NDK/CMake are not installed on the host. Local audio and video playback with seeking work via Media3 `ExoPlayer` inside Peek.
4. **32-bit native library alignment:** On 32-bit `armeabi-v7a` and `x86`, `libbarhopper_v3.so` and `libmlkit_google_ocr_pipeline.so` have `PT_LOAD = 4096` (32-bit ABIs are not subject to Android's 16 KB 64-bit page-size requirement; all `arm64-v8a` `.so` libraries including MediaPipe are 16 KB aligned).
5. **Biometric / widget / QS tile / QR / multi-page PDF / video Peek:** Smoke-test biometric prompt hardware, widget pinning, Quick Settings tile, seeded QR scanning, multi-page PDF highlighting, and MP4 video playback on physical Android hardware before public store launch.
6. **Non-deprecated Compose API polish:** Three minor Kotlin deprecation warnings remain (`BasicTextField(value=...)` in `OmniComponents.kt`, `Slider(value=...)` in `MediaPeekContent.kt`, `rememberModalBottomSheetState` in `SearchScreen.kt`); all compile cleanly and behave properly on Compose BOM `2026.12.00`.
7. **Target SDK 36 & `READ_MEDIA_*` Play policy:** `targetSdk = 36` (`compileSdk = 37.1`); Google Play distribution requires completing the Photo/Video permissions declaration.
8. **Thermal load on repeated SD 1.5 runs:** Back-to-back OpenCL SD 1.5 generations reached Android `Thermal Status: 3` on `vivo I2304` (~`3.04 GB` peak PSS). Users should allow cool-down between repeated runs on phones.
9. **Windows companion UI:** Only portable contracts ([cross-platform-contract.md](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/docs/cross-platform-contract.md)) and pure-JVM `:core:domain` / `:core:parser` modules exist; no .NET 8 Windows UI is implemented.
10. **Backup & cloud transfer:** `android:allowBackup="false"` and `android:fullBackupContent="false"` protect local indexed metadata from cloud backup.
