# 11 — Google Play Policy, Privacy Policy Draft & Store Listing Prep

> **Owner Review Required:** Privacy policy draft and Play Console declarations below must be reviewed by the app owner (and legal counsel if applicable) before public Play submission. Contact placeholders are intentionally left blank.

## 1. Google Play Policy Alignment (`targetSdk 36`, Android 16)

- **Target API requirement:** `targetSdk = 36` meets Google Play's August 31, 2026 Android 16 target requirement.
- **Photo & Video Permissions (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`):**
  - Core use case: Universal offline device search (including OCR inside screenshots, receipts, QR codes, duplicate cleanup, and sensitive-data review across the user's photo library).
  - Single-image actions (Visual Search & Redaction/Edit) use zero-permission Android **Photo Picker (`PickVisualMedia`)**.
  - **Action required in Play Console:** Submit the Photo and Video Permissions Declaration explaining OmniSense's core local-search and duplicate-organization functionality.
- **`MANAGE_EXTERNAL_STORAGE`:** **Not declared.** Document folders use scoped Storage Access Framework (`OpenDocumentTree`).
- **`QUERY_ALL_PACKAGES`:** **Not declared.** Uses targeted `<queries>` for `MAIN`/`LAUNCHER` apps only.
- **Data Safety summary (based on actual verified code):**
  - Personal files, photos, OCR text, search queries, prompts, and generated images: **Not collected, not shared, never uploaded.**
  - Analytics / advertising / crash-reporting SDKs: **None included.** `TransportBackendDiscovery` and `ai.onnxruntime.TelemetryInitializer` are explicitly removed via `tools:node="remove"`.
  - Network activity (`connected` flavor only): Strictly one-time, user-initiated HTTPS downloads of open-license AI model artifacts from `huggingface.co` (SHA-256 verified before installation). `offline` flavor declares zero `INTERNET` permission.

## 2. Draft Privacy Policy (Owner Must Supply Contact Email & Publish URL)

*Effective Date: [Insert Publication Date]*

OmniSense is designed to search and create content locally on your Android device.

1. **Data processed on your device:** When you grant access to photos, videos, audio, or selected folders, OmniSense builds a local search index stored exclusively in private app storage (`omnisense_index.db`). OCR, barcode reading, duplicate detection, and sensitive-pattern review occur locally. Raw detected secret strings are masked before storage.
2. **Optional model downloads (`connected` edition):** OmniSense does not include large AI models inside the app install. When you choose to enable smart search or on-device image creation, the app connects directly over HTTPS to Hugging Face (`huggingface.co`) solely to download the verified model files you requested. No personal files, search queries, prompts, or images are transmitted.
3. **No accounts, ads, or tracking:** OmniSense has no account system, advertising SDKs, analytics, or telemetry backends.
4. **Generated & redacted images:** Created and redacted copies are saved to device storage (e.g., `Pictures/`) only at your direction. Removing a downloaded model or clearing the search index never deletes your personal files or saved creations.
5. **Backups & deletion:** Cloud backup and device-to-device transfer of the private search index are disabled (`allowBackup="false"`, `fullBackupContent="false"`). You can clear search history, remove any indexed folder, delete downloaded models, or wipe the entire index inside **Settings**.
6. **Contact:** `[Owner Name / Email Address — supply before publishing]`

## 3. Store Listing Copy (Accurate to Verified Capabilities)

- **App Title:** `OmniSense: Offline Search & AI`
- **Short Description (≤ 80 chars):** `Private local search for files, photos, PDFs & OCR — plus on-device AI tools.`
- **Key Highlights (do not claim unsupported features):**
  - Search installed apps, settings, screenshots (OCR text inside images), PDFs, code, ZIP archives, and audio locally.
  - Natural-language filters (`tax pdf last month over 1 mb`) with transparent match labels — no fake percentages.
  - Side-by-side duplicate cleanup (`Exact`, `Resized`, `Similar`) with safe system trash confirmation.
  - Sensitive-data audit with masked previews and pixel-baked redaction copies.
  - Optional automatic model setup for semantic search (`all-MiniLM-L6-v2` / `multilingual-e5-small` / `SigLIP 2`) and on-device **Text-to-Image** creation (SD 1.5, **supported on `arm64-v8a` devices with 8 GB+ RAM recommended**).
  - **Note on limits:** AI Image-to-Image (arbitrary photo restyling via VAE encoder) is not yet available in this release. Core search works offline without downloading any AI model.
