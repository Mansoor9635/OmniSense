# 06 — Open-Source Licenses & Third-Party Notices

This document records the exact shipped dependencies declared in [libs.versions.toml](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/gradle/libs.versions.toml) and bundled assets in OmniSense.

> [!NOTE]
> Verify full license texts and redistribution notices inside each dependency's upstream repository or Maven POM prior to public store distribution.

## 1. Bundled Typography

| Asset | Location | License | Notes |
| --- | --- | --- | --- |
| Inter Variable (`inter_variable.ttf`) | `core/designsystem/src/main/res/font/inter_variable.ttf` | **SIL Open Font License 1.1** | Full license text bundled at [INTER_OFL.txt](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/core/designsystem/INTER_OFL.txt). |

## 2. Core Runtime Libraries

| Library | Version | License | Role | Network / Telemetry Controls |
| --- | --- | --- | --- | --- |
| Kotlin stdlib, Coroutines, Serialization | `2.4.21` / `1.11.0` / `1.13.0` | Apache 2.0 | Language, concurrency, JSON DTOs | Offline |
| AndroidX Core, SplashScreen, Activity, Lifecycle, Window | `1.20.0` / `1.2.0` / `1.13.1` / `2.11.1` / `1.5.1` | Apache 2.0 | Platform core, edge-to-edge, adaptive window metrics | Offline |
| Jetpack Compose BOM + Material 3 + Icons + Adaptive | `2026.12.00` / `1.7.8` / `1.3.0` | Apache 2.0 | Optical Depth UI & adaptive layouts | Offline |
| Navigation Compose | `2.10.2` | Apache 2.0 | Navigation & state preservation | Offline |
| Dagger Hilt & AndroidX Hilt | `2.61` / `1.4.0` | Apache 2.0 | Dependency injection & WorkManager factory | Offline |
| Room 3 + `sqlite-bundled` | `3.0.3` / `2.7.1` | Apache 2.0 | Local database, `@Fts5`, BM25 | Offline (`libsqliteJni.so` 16 KB aligned) |
| DataStore Preferences | `1.3.0` | Apache 2.0 | User preferences & theme settings | Offline |
| WorkManager | `2.12.0` | Apache 2.0 | Battery/charging-aware background indexing | Offline |
| Coil 3 (`coil-compose` only) | `3.7.0` | Apache 2.0 | Local image thumbnail loading | **No `coil-network-*` module** |
| ExifInterface | `1.4.2` | Apache 2.0 | Orientation & metadata reading | Offline |
| CameraX Core (`camera-core`) | `1.7.0` | Apache 2.0 | Forced for 16 KB alignment of `libimage_processing_util_jni.so` | Offline |
| PDFBox-Android | `2.0.27.0` | Apache 2.0 | Offline PDF page text extraction | Offline (transitive BouncyCastle JAR is not used for TLS) |
| Media3 (`exoplayer`, `ui`) | `1.11.2` | Apache 2.0 | Local audio & video Peek playback | Offline local URI playback only |
| AndroidX Biometric | `1.4.0` | Apache 2.0 | Optional Sensitive-data audit lock | Offline |
| **ONNX Runtime Android** | `1.32.0` | **MIT** | Optional local semantic/visual inference | **`ai.onnxruntime.TelemetryInitializer` explicitly removed via `tools:node="remove"`** |
| **ML Kit Text Recognition (bundled)** | `16.0.1` | **Google ML Kit Terms of Service (proprietary)** | On-device OCR + bounding boxes | **Transitive `INTERNET` + Google DataTransport CCT backend (`TransportBackendDiscovery`, `JobInfoSchedulerService`, `AlarmManagerSchedulerBroadcastReceiver`) explicitly removed and verified absent** |
| **ML Kit Barcode Scanning (bundled)** | `17.3.0` | **Google ML Kit Terms of Service (proprietary)** | On-device QR & barcode extraction | Same offline manifest stripping & verification |

## 3. Optional User-Imported Model Packs (NOT Bundled in APK)

OmniSense ships **zero** `.onnx` model weights inside the APK. Users may optionally import locally verified files via `ModelPacksScreen`:

| Model Pack | License | Commercial Use |
| --- | --- | --- |
| `google/siglip2-base-patch16-224` (INT8 ONNX) | Apache 2.0 | Permitted |
| `intfloat/multilingual-e5-small` (INT8 ONNX) | MIT | Permitted |
| `sentence-transformers/all-MiniLM-L6-v2` (INT8 ONNX) | Apache 2.0 | Permitted |
| ~~`MobileCLIP` / `MobileCLIP2`~~ | Apple ML Research License | **Explicitly excluded (non-commercial research license)** |

## 4. Test Dependencies (Not Shipped in Release)

- JUnit 4 (`4.13.2`, EPL 1.0)
- Google Truth (`1.4.5`, Apache 2.0)
- Turbine (`1.2.1`, Apache 2.0)
- AndroidX Test Ext JUnit / Runner / Espresso (`1.3.0` / `1.7.0` / `3.7.0`, Apache 2.0)
