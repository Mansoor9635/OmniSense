# 01 — Environment Inspection, Technical Constraints & Platform Compliance

> **Phase 0 Deliverable** — Generated before writing any production code or adding heavy dependencies.

## 1. Repository Inspection Summary

| Property | Observation |
| --- | --- |
| Workspace root | `c:/Users/akhte/OneDrive/Desktop/Omnisearch` |
| Current state | Greenfield (empty directory — no source files, Gradle scripts, or manifests) |
| Git repository | Not initialized (`.git` absent) |
| Existing dependencies / SDK config | None |
| Reusable existing components | None (clean greenfield build) |

> [!WARNING]
> **OneDrive workspace caveat:** The project sits inside `OneDrive/Desktop/`. Real-time cloud syncing of Gradle `.gradle/`, `build/`, and SQLite/AVD scratch files causes file-locking failures, slow incremental builds, and unnecessary cloud bandwidth usage. Before Phase 1 builds begin, either pause OneDrive sync for this folder / exclude `build/` and `.gradle/`, or redirect Gradle build output via `buildDir` / a local non-synced directory (and ensure `local.properties` and any signing keystores are never synced).

## 2. Verified Local Toolchain

| Component | Detected Value | Implication |
| --- | --- | --- |
| OS | Windows 10/11 (`10.0.26300`), PowerShell 5.1 | Use PowerShell scripts (not bash) and forward slashes in URIs/Gradle configs |
| `java` on `PATH` | Oracle Java `1.8.0_513` (`java8path`) | **Too old for AGP/Gradle.** Phase 1 builds must explicitly set `JAVA_HOME` to Android Studio's JBR (or install JDK 17/21) |
| Android Studio | Installed at `C:/Program Files/Android/Android Studio` | Provides JBR and Kotlin plugin |
| Studio JBR | OpenJDK `25.0.4.1` (`2026-08-18`) | Verify Gradle `9.6.0` + AGP + KSP + Kotlin compatibility with JDK 25 at Phase 1 bootstrap; pin a JDK 21 toolchain via Gradle if any annotation processor rejects JDK 25 bytecode |
| `ANDROID_HOME` / `ANDROID_SDK_ROOT` | Unset in shell env | Set via `local.properties` (`sdk.dir=...`) and/or shell env during build verification |
| Android SDK location | `C:/Users/akhte/AppData/Local/Android/Sdk` | Present |
| Installed SDK platforms | `android-35`, `android-37.0`, `android-37.1` | Can compile against API 37 (or API 35/36 if downloaded) |
| Installed Build-Tools | `34.0.0`, `35.0.0`, `36.0.0` | Ready for modern AGP |
| Platform-Tools (`adb`) | `1.0.41` / `37.0.3-16887417` | Present (no connected physical devices at inspection time) |
| Emulator & AVD | `Medium_Phone.avd` (`android-37.0`, `google_apis_playstore`, `x86_64`) | Ready for runtime UI testing and dark/light screenshot verification |
| NDK / CMake | **Not installed** | Native C++ libraries built from source (`sqlite-vec`, `whisper.cpp`, `zxing-cpp`) **cannot compile** until NDK + CMake are installed via SDK Manager |
| Cached Gradle distributions | `gradle-8.10.2-bin`, `gradle-9.6.0-bin` | `gradle-9.6.0-bin` pairs cleanly with AGP `9.x` |
| `.NET` SDK | `8.0.428` (`C:/Program Files/dotnet/dotnet.exe`) | Ready for validating future Windows companion DTO contracts (`System.Text.Json`) |
| Free disk space (`C:`) | `122.66 GB` free (`352.79 GB` used) | Sufficient for Gradle caches, NDK (if approved), model test artifacts, and emulator runs |

## 3. Target SDK & Platform Baseline

| Setting | Recommended Target | Rationale |
| --- | --- | --- |
| `compileSdk` | `37` (or `36` if dependency lint caps apply) | Matches installed `android-37.0` SDK platform and AVD |
| `targetSdk` | `36` / `37` (confirm against AGP 9.5 lint during Phase 1 bootstrap) | Full compliance with modern Play policies, predictive back, and edge-to-edge |
| `minSdk` | `26` (Android 8.0) | Covers modern `java.time`, `NotificationChannel`, adaptive icons, and `Autofill`/biometric APIs without legacy Support baggage; PDF native text search (`PdfRenderer` API 35+) falls back cleanly on API 26–34 |
| ABIs | `arm64-v8a` (primary release APK) + universal APK (`arm64-v8a`, `armeabi-v7a`, `x86_64` for emulator) | Matches release deliverables in Section 35 |

## 4. Zero-`INTERNET` Core Architecture & Optional Network Isolation

To honor Section 2.1 ("Core functionality must work without the `INTERNET` permission"):

- **Base `:app` manifest** declares **no `android.permission.INTERNET`** and **no `ACCESS_NETWORK_STATE`** (wait: note Wi-Fi-only model-pack downloads need connectivity checks only inside the optional model-downloader flavor/dynamic module).
- **Recommended packaging strategy:**
  1. **`offline` (default / core flavor & base APK):** Zero `INTERNET` permission verified by Gradle manifest-merge assertion task. Includes all local indexing, FTS5 search, OCR (if bundled/offline), barcode, archives, PDFs, duplicates, privacy audit, redaction, saved items, widgets, Quick Settings tile, and *manual local-file import* of verified AI model packs (`.omnisense-pack` with SHA-256 verification).
  2. **`connectedPacks` (optional flavor or on-demand dynamic feature module):** Adds `INTERNET` + `ACCESS_NETWORK_STATE` strictly isolated to two user-initiated flows: (a) downloading SHA-256-verified AI model packs (default Wi-Fi-only, explicit consent dialog with size and checksum), and (b) explicit manual update check. Zero background telemetry, zero auto-pings, zero personal-file networking.
- **No `Coil` network fetcher:** Only register local `content://`, `file://`, `android.resource://`, and app-icon fetchers (`coil-compose` **without** `coil-network-okhttp`).

> [!NOTE]
> Even inside the `connectedPacks` variant, the user should be able to verify in Settings > Privacy & Security that **zero personal files or queries ever leave the device**. For Play distribution, evaluate whether Play Feature Delivery / Android App Bundle on-demand asset packs can deliver optional models without adding `INTERNET` to the base manifest at all.

## 5. Android 14–17 Storage, Permissions & Play Policy Constraints

| Capability | Platform Mechanism | Distribution / Play Policy Impact | OmniSense Compliance Approach |
| --- | --- | --- | --- |
| Photos & videos (full library) | `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO` + `READ_MEDIA_VISUAL_USER_SELECTED` (API 34+) | **High scrutiny.** Since May 28, 2025, Google Play restricts broad media access to apps whose core function requires persistent device-wide discovery/indexing (file managers, galleries, backup, offline search engines). Requires a Play Console Photo & Video Permissions Declaration. | Support **three modes** seamlessly: (1) Zero-permission Photo Picker (`PickVisualMedia`) for one-off visual search, (2) Partial access (`READ_MEDIA_VISUAL_USER_SELECTED`) with re-select flow and honest partial-library indicator, (3) Full library access with pre-prompt explanation and clear revocation handling. |
| Audio files | `READ_MEDIA_AUDIO` (API 33+) / `READ_EXTERNAL_STORAGE` (≤ API 32) | Allowed when core feature searches audio recordings/transcripts. | Optional toggle, off by default until user enables Audio source. |
| Documents, PDFs, code, archives | Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) + `takePersistableUriPermission` | **Preferred Play-compliant path.** Zero broad-storage permission required. | Default mechanism for Documents/Folders source. Users pick specific folders (e.g., `Downloads`, `Documents`, project directories). |
| Broad all-files access (`MANAGE_EXTERNAL_STORAGE`) | `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` | **Strictly restricted on Google Play.** Rejected unless the app is a core file manager/search/antivirus passing manual Play review. | **Do not declare in the Play-compliant base build.** Document an optional sideload/GitHub "Power User" build flavor only if explicitly approved later. |
| Installed apps | `<queries>` with `MAIN`/`LAUNCHER` intent filter (NOT `QUERY_ALL_PACKAGES`) | `QUERY_ALL_PACKAGES` is Play-restricted; targeted `<queries>` for launcher activities is fully compliant and covers launcher-visible apps. | Use targeted `<queries>` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`). |
| Settings shortcuts | Static verified allowlist of Android `Settings.ACTION_*` intents resolved via `PackageManager.resolveActivity` | Zero permission required. | Validate every shortcut resolves on the current OEM/API level before surfacing it. |
| Contacts (optional, default OFF) | `READ_CONTACTS` | Runtime permission; sensitive data policy disclosure required. | Default OFF; never requested in onboarding unless user toggles Contacts on. |
| Calendar (optional, default OFF) | `READ_CALENDAR` | Runtime permission; sensitive data policy disclosure required. | Default OFF; never requested in onboarding unless user toggles Calendar on. |
| Camera reference (optional) | `CAMERA` | Runtime permission only when user taps "Use camera" in Visual Search. | Optional; visual search works primarily via Photo Picker / Share target. |
| Notifications | `POST_NOTIFICATIONS` (API 33+) | Runtime permission for optional indexing progress/completion notification. | Never required for foreground indexing; only prompt if user enables background indexing notifications. Never place private filenames or sensitive findings in notification text. |
| Trash / delete | `MediaStore.createTrashRequest` / `createDeleteRequest` (API 30+), `DocumentsContract.deleteDocument` | Platform-enforced user confirmation dialog for non-owned media. | Never delete silently. Support per-item partial failure reporting and refresh index post-operation. |
| 16 KB memory page sizes | ELF `.so` segment alignment `16384` bytes | Mandatory for Play apps targeting API 35+ since Nov 1, 2025; universal 64-bit enforcement Feb 1, 2027. | Pure Kotlin/Java code is unaffected. **Every** `.so` pulled in (SQLite bundled, ML Kit, ONNX Runtime, LiteRT, native OCR/whisper/sqlite-vec) must be audited with `llvm-objdump` / APK Analyzer for 16 KB alignment in Phase 5 (and checked before approving dependencies). |
| Backup of private index | `android:allowBackup="false"` + `data_extraction_rules.xml` | Prevents cloud backup (Google Drive) from silently uploading indexed OCR/transcript/sensitive-finding DBs. | Exclude index database, thumbnails cache, saved snippets (unless user exports), and audit records from Auto Backup and device-to-device transfer. |
| Predictive Back & Edge-to-Edge | `enableOnBackInvokedCallback="true"`, `enableEdgeToEdge()` | Enforced by default on API 35–37. | Design every screen with proper window insets (`ime`, `systemBars`, `displayCutout`) and predictive back handling from Day 1. |
| Foreground Service types | `dataSync` / `shortService` (API 34+); `dataSync` has 6-hour timeout per 24h on API 35+ | Long-running deep indexing must use `WorkManager` with constraints (`requiresCharging`, `requiresBatteryNotLow`) rather than indefinite foreground services. | Run Tier 0/1 inline/coroutines when app is open; schedule Tier 2/3 via constrained `WorkManager` workers with checkpoint/resume. |
