# 07 — Build & Release Guide

## 1. Environment Requirements

| Requirement | Verified Host Value |
| --- | --- |
| JDK | OpenJDK `25.0.4.1` via `C:\Program Files\Android\Android Studio\jbr` (do **not** use system Oracle Java `1.8`) |
| Android SDK | `C:\Users\akhte\AppData\Local\Android\Sdk` (`compileSdk 37.1`, `targetSdk 36`, `minSdk 26`) |
| Build System | Gradle `9.6.0` wrapper + AGP `9.5.3` (built-in Kotlin `2.4.21`) |
| NDK / CMake | Not required (and not installed) |
| Workspace Note | Project lives inside OneDrive; pause OneDrive sync on `build/` and `.gradle/` if Windows file locks occur |

## 2. Standard Verification Commands (PowerShell 5.1)

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\akhte\AppData\Local\Android\Sdk"

# Unit tests, offline privacy checks (debug & release), lint, and release APKs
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

## 3. Verified Output Artifacts (Unsigned Release)

R8 minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and ABI splits are enabled in [app/build.gradle.kts](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/app/build.gradle.kts).

> [!IMPORTANT]
> No release keystore is configured in this repository. All generated release APKs are **unsigned** and must be signed with your own keystore via `apksigner` or Gradle `signingConfigs` before installing on devices or publishing.

| Artifact | Size (bytes) | Size (MB) | 64-bit 16 KB Alignment |
| --- | ---: | ---: | --- |
| `app-arm64-v8a-release-unsigned.apk` | `67,315,625` | `64.20 MB` | **9 / 9 PASS** |
| `app-armeabi-v7a-release-unsigned.apk` | `50,749,983` | `48.40 MB` | N/A (32-bit) |
| `app-x86-release-unsigned.apk` | `75,850,551` | `72.34 MB` | N/A (32-bit) |
| `app-x86_64-release-unsigned.apk` | `77,408,158` | `73.82 MB` | **9 / 9 PASS** |
| `app-universal-release-unsigned.apk` | `230,944,851` | `220.25 MB` | **18 / 18 PASS** |

Artifacts are located under `app/build/outputs/apk/release/`.

## 4. Offline Privacy & Zero-Telemetry Gates

Both `:app:verifyOfflineManifestNoInternet` and `:app:verifyOfflineReleaseManifestNoInternet` fail the build if any of the following appear in the merged manifest:

- `android.permission.INTERNET`
- `com.google.android.datatransport.runtime.backends.TransportBackendDiscovery`
- `ai.onnxruntime.TelemetryInitializer`

All three are stripped explicitly via `tools:node="remove"` in [AndroidManifest.xml](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/app/src/main/AndroidManifest.xml).
`SafeLogger.sink` in [OmniSenseApp.kt](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/app/src/main/kotlin/com/omnisense/app/OmniSenseApp.kt) is gated strictly inside `if (BuildConfig.DEBUG)`.

## 5. Signing Example (External Keystore)

```powershell
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" sign `
  --ks "C:\path\to\release.jks" `
  --out "app-arm64-v8a-release-signed.apk" `
  "app\build\outputs\apk\release\app-arm64-v8a-release-unsigned.apk"
```

## 6. Architecture Overview

- **22 Gradle modules**: `:app`, `:core:{common,domain,parser,designsystem,ui,permissions,media,ml,index}`, `:data:{database,repository,workers}`, `:feature:{onboarding,search,visualsearch,peek,explore,collections,privacy,indexing,saved,settings}`.
- **Pure JVM portable core**: `:core:domain` and `:core:parser` contain zero `android.*` imports, aligned with [cross-platform-contract.md](file:///c:/Users/akhte/OneDrive/Desktop/Omnisearch/docs/cross-platform-contract.md) for the future .NET 8 Windows companion.
- **Database**: Room `3.0.3` + `sqlite-bundled` `2.7.1` (`@Fts5`, BM25), schema v3 with `MIGRATION_1_2` and `MIGRATION_2_3`.
- **Entry points**: Launcher, home-screen search widget (`OmniSearchWidgetProvider`), Quick Settings tile (`OmniSearchTileService`), static app shortcuts (debug + release `targetPackage` split), and `ACTION_SEND` share targets (`image/*` → Visual Search, `text/plain` → Search).
