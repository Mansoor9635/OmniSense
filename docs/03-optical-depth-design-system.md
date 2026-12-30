# 03 — Optical Depth Design System

> **Phase 0 Deliverable** — Centralized Jetpack Compose tokens, programmatically verified WCAG AA contrast ratios, typography, spacing, materials, iconography, motion, haptics, and reusable component inventory.

## 1. Design Identity: Optical Depth

**Optical Depth** treats OmniSense like a calibrated optical instrument — precision glass, matte dark anodized metal, calm slate paper — never a flashy AI dashboard.

- **Do:** solid tonal layers separated by subtle luminance steps and hairline dividers; quiet, readable evidence chips; restrained accent color reserved strictly for focus, active selection, genuine match highlights, and primary CTAs.
- **Don't:** purple-blue AI gradients, neon glows, rainbow icons, floating glass on every card, sparkle glyphs, oversized marketing headers, fake holographic rings, or decorative charts.

---

## 2. Color Tokens — Programmatically Verified (WCAG AA ≥ 4.5:1)

All tokens were validated programmatically with a WCAG 2.1 relative-luminance contrast script across all four tonal surfaces (`background`, `primarySurface`, `elevatedSurface`, `secondarySurface`). **Adjustments from initial starting tokens are explicitly marked** so every text and semantic role achieves **≥ 4.5:1** on every surface it can appear on.

### 2.1 Dark Theme (`OpticalDepthDark`)

| Token | Hex | Adjusted? | Contrast vs `bg` | vs `surface` | vs `elevated` | vs `secondary` |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| `background` | `#0C0F14` | — | — | — | — | — |
| `primarySurface` | `#141923` | — | — | — | — | — |
| `elevatedSurface` | `#1C2331` | — | — | — | — | — |
| `secondarySurface` | `#222B3A` | — | — | — | — | — |
| `divider` | `#293343` | — | decorative | hairline | hairline | hairline |
| `textPrimary` | `#F2F5FA` | — | 17.56:1 | 16.11:1 | 14.40:1 | 13.03:1 |
| `textSecondary` | `#A6B1C4` | Nudged from `#9AA6BA` for clearer gap vs tertiary | 8.87:1 | 8.14:1 | 7.28:1 | 6.58:1 |
| `textTertiary` | `#8995A9` | **Fixed from `#778397`** (was 4.11:1 on elevated, 3.71:1 on secondary) | 6.34:1 | 5.81:1 | 5.20:1 | 4.70:1 |
| `accent` (Optical Teal) | `#2DD4BF` | — | 10.31:1 | 9.46:1 | 8.46:1 | 7.65:1 |
| `onAccent` | `#0C0F14` | Enforced dark ink (white was 1.86:1) | 10.31:1 on accent | — | — | — |
| `success` | `#69C89A` | — | 9.44:1 | 8.66:1 | 7.74:1 | 7.00:1 |
| `warning` | `#E7B86A` | — | 10.48:1 | 9.61:1 | 8.59:1 | 7.77:1 |
| `error` | `#F08080` | — | 7.41:1 | 6.79:1 | 6.07:1 | 5.50:1 |
| `sensitive` | `#D9A0B1` | — | 8.79:1 | 8.06:1 | 7.21:1 | 6.52:1 |
| `highlightContainer` | `#2DD4BF` @ 18% alpha | Tonal fill behind matched text | keeps `textPrimary` ≥ 12:1 | — | — | — |

### 2.2 Light Theme (`OpticalDepthLight`)

| Token | Hex | Adjusted? | Contrast vs `bg` | vs `surface` | vs `elevated` | vs `secondary` |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| `background` | `#F6F7FA` | — | — | — | — | — |
| `primarySurface` | `#FFFFFF` | — | — | — | — | — |
| `elevatedSurface` | `#EBEEF5` | — | — | — | — | — |
| `secondarySurface` | `#E5EAF1` | — | — | — | — | — |
| `divider` | `#DCE2EB` | — | decorative | hairline | hairline | hairline |
| `textPrimary` | `#11151E` | — | 17.05:1 | 18.26:1 | 15.72:1 | 15.11:1 |
| `textSecondary` | `#475166` | **Nudged from `#5A6478`** for crisp hierarchy over fixed tertiary | 7.43:1 | 7.96:1 | 6.86:1 | 6.59:1 |
| `textTertiary` | `#5E687A` | **Fixed from `#6D7789`** (was 4.22/3.89/3.74:1 on bg/elev/sec) | 5.25:1 | 5.62:1 | 4.84:1 | 4.65:1 |
| `accent` (Optical Teal) | `#0F766E` | — | 5.11:1 | 5.47:1 | 4.71:1 | 4.53:1 |
| `onAccent` | `#FFFFFF` | Verified light ink | 5.47:1 on accent | — | — | — |
| `success` | `#236E4B` | **Fixed from `#287D55`** (was 4.35/4.18:1 on elev/sec) | 5.76:1 | 6.17:1 | 5.31:1 | 5.10:1 |
| `warning` | `#86560B` | **Fixed from `#94600F`** (was 4.41:1 on sec) | 5.85:1 | 6.27:1 | 5.40:1 | 5.19:1 |
| `error` | `#B93B42` | — | 5.20:1 | 5.57:1 | 4.80:1 | 4.61:1 |
| `sensitive` | `#9A4761` | — | 5.69:1 | 6.09:1 | 5.24:1 | 5.04:1 |
| `highlightContainer` | `#0F766E` @ 14% alpha | Tonal fill behind matched text | keeps `textPrimary` ≥ 12:1 | — | — | — |

### 2.3 Custom Accent Presets (All Verified ≥ 4.5:1 on All 4 Surfaces)

| Preset | Dark Accent | Dark Min CR | Dark `onAccent` | Light Accent | Light Min CR | Light `onAccent` |
| --- | --- | ---: | --- | --- | ---: | --- |
| **Optical Teal** *(default)* | `#2DD4BF` | 7.65:1 | `#0C0F14` (10.31:1) | `#0F766E` | 4.53:1 | `#FFFFFF` (5.47:1) |
| **Cool Blue** | `#60A5FA` | 5.60:1 | `#0C0F14` (7.55:1) | `#1D4ED8` | 5.54:1 | `#FFFFFF` (6.70:1) |
| **Soft Violet** | `#A78BFA` | 5.23:1 | `#0C0F14` (7.05:1) | `#6D28D9` | 5.88:1 | `#FFFFFF` (7.10:1) |
| **Amber** | `#F2BD5B` | 8.28:1 | `#0C0F14` (11.16:1) | `#8F5508` | 5.00:1 | `#FFFFFF` (6.05:1) |
| **Rose** | `#F48FB1` | 6.38:1 | `#0C0F14` (8.60:1) | `#A32E59` | 5.62:1 | `#FFFFFF` (6.79:1) |
| **Monochrome** | `#D5DCE6` | 10.31:1 | `#0C0F14` (13.90:1) | `#2B3342` | 10.50:1 | `#FFFFFF` (12.69:1) |

- **Custom Color Picker & Wallpaper Dynamic Color (`Material You`, API 31+):** Run the selected seed color through a deterministic HCT/luminance clamping solver (`ensureAccentContrast()`) that adjusts tone until contrast vs `secondarySurface` ≥ `4.5:1` and selects `#0C0F14` vs `#FFFFFF` for `onAccent` (whichever yields higher contrast). Semantic colors (`success`, `warning`, `error`, `sensitive`) are **never** overridden by the custom accent.
- **Live preview before apply** inside Settings > Appearance, with `Reset to default` always visible.

---

## 3. Typography Tokens

- **Primary family:** **Inter** (SIL OFL 1.1, commercial-friendly variable/static weights 400/500/600; ~250–350 KB subsetted for Latin/common symbols, or fallback cleanly to Android system variable sans-serif if keeping APK ultra-lean). Confirm bundling choice in the Dependency Gate.
- **Monospace family:** Platform `FontFamily.Monospace` (or JetBrains Mono OFL only if explicitly approved) — used **strictly** for file paths, source code previews, timestamps, hashes, checksums, and file sizes.

| Role | Size | Line Height | Weight | Tracking | Usage |
| --- | ---: | ---: | --- | ---: | --- |
| `display` | 32sp | 38sp | SemiBold (600) | `-0.5sp` | Onboarding hero title only |
| `largeTitle` | 28sp | 34sp | SemiBold (600) | `-0.3sp` | Empty Search Home headline (compact) |
| `screenTitle` | 24sp | 30sp | SemiBold (600) | `-0.2sp` | Explore, Saved, Settings, Hub headers |
| `sectionTitle` | 18sp | 24sp | Medium (500) | `0sp` | Result group headers, collection titles |
| `resultTitle` | 16sp | 22sp | Medium (500) | `0sp` | File/app/setting title |
| `body` | 14sp | 20sp | Regular (400) | `0.1sp` | Snippets, explanations, body prose |
| `secondary` | 13sp | 18sp | Regular (400) | `0.1sp` | Paths, metadata subtitles |
| `caption` | 12sp | 16sp | Regular (400) | `0.2sp` | Timestamps, counts, helper text |
| `evidence` | 12sp | 14sp | Medium (500) | `0.1sp` | Quiet evidence chip labels |
| `technical` | 13sp | 19sp | Regular (400) | `0sp` | Code preview, hashes, sizes, timestamps (Mono) |

- Zero all-caps section headers.
- Must render without clipping or overlap at `fontScale = 1.5f`.
- Tabular numerals (`fontFeatureSettings = "tnum"`) for counts, sizes, durations, and timestamps so lists don't jitter while updating.

---

## 4. Spacing, Shape & Geometry Tokens

| Token | Value | Usage |
| --- | ---: | --- |
| `space4` | `4.dp` | Micro gap (icon-to-badge, line gap) |
| `space8` | `8.dp` | Compact gap (chips, thumbnail padding) |
| `space12` | `12.dp` | Internal card padding, row icon-to-text |
| `space16` | `16.dp` | Standard spacing, list item horizontal padding |
| `space20` | `20.dp` | Comfortable section spacing |
| `space24` | `24.dp` | Screen horizontal margins (phone) |
| `space32` | `32.dp` | Major vertical section separation |
| `minTouchTarget` | `48.dp` | Enforced minimum hit target |

| Corner Token | Value | Component |
| --- | ---: | --- |
| `radiusSm` | `8.dp` | Small controls, checkboxes, inline highlights |
| `radiusChip` | `10.dp` | Evidence chips, filter chips, scope chips |
| `radiusCard` | `14.dp` | Standard cards, collection tiles, index rows |
| `radiusCardLg` | `16.dp` | Storage overview card, comparison cards |
| `radiusSheet` | `24.dp` | Modal bottom sheets (top corners) |
| `radiusSearch` | `26.dp` | Primary search pill |
| `radiusFull` | `CircleShape` | Circular icon buttons, avatars |

---

## 5. Elevation & Materials

- **90% solid tonal surfaces:** `background` → `primarySurface` (cards, rows) → `elevatedSurface` (chips, active dock, sheets) → `secondarySurface` (pressed/selected chips, nested controls), edged with `1.dp` `divider` hairlines where needed. Zero heavy drop shadows.
- **Selective translucent blur (API 31+ `RenderEffect` / `Modifier.blur` backing):**
  - Strictly limited to: **(1) Floating search dock** (when scrolled), **(2) Peek bottom action bar**, **(3) Select modal sheets**.
  - **Degradation on API 26–30 or low-RAM / battery-saver / reduced-transparency devices:** automatically swaps to opaque `primarySurface` / `elevatedSurface` at 96–100% alpha with a `1.dp` `divider` top/outer stroke so text contrast never drops and scrolling stays locked at 60–120 Hz.

---

## 6. Iconography & File-Type Language

- Single cohesive vector family: **Material Symbols Rounded / Outlined** (bundled selectively as `ImageVector` drawables — zero mixed icon packs, zero emoji UI icons).
- Uniform `24.dp` container, `20.dp` optical stroke weight (`1.75–2.0.dp` visual stroke).
- Outlined for inactive nav/controls; Filled for active nav tab, pinned state, selected chip.

| Content Type | Vector Silhouette | Dark Subtle Tint | Light Subtle Tint | Text/Badge Pairing |
| --- | --- | --- | --- | --- |
| PDF | Document with fold + page lines | `#E5989B` (muted coral) | `#A3484C` | `PDF` |
| Image / Screenshot | Frame with mountain/sun (or crop-frame) | `#2DD4BF` (muted teal) | `#0F766E` | Thumbnail / `IMG` |
| Video | Play frame | `#7FA7E8` (muted blue) | `#2F5FA8` | Duration badge `02:14` |
| Audio | Waveform bars | `#B49CE6` (muted violet) | `#5E4299` | Duration badge |
| Code / Config | Angle brackets `< >` | `#96AABF` (blue-grey) | `#445A72` | Extension `.kt`, `.json` |
| Archive | Box with zip seam | `#D9B26F` (muted amber) | `#855A10` | `ZIP`, `7Z`, `TAR` |
| Office Doc | Lines/sheet/slide glyph | `#7FA7E8` (muted blue) | `#2F5FA8` | `DOCX`, `XLSX`, `PPTX` |
| App | Actual system launcher icon | Original icon | Original icon | App label |
| Setting | Sliders / gear glyph | `#A6B1C4` (neutral) | `#475166` | `Setting` |

---

## 7. Motion & Haptics Tokens

| Token | Duration | Easing / Spring | Purpose |
| --- | ---: | --- | --- |
| `motionPress` | 90 ms | Fast-out, slow-in | Scale `0.98f` / tonal press feedback |
| `motionIcon` | 140 ms | Cubic `(0.2, 0, 0, 1)` | Pin fill, copy checkmark, clear button fade |
| `motionChip` | 175 ms | Spring `(damping = 0.85f, stiffness = 600f)` | Scope/filter chip select & dismiss |
| `motionContent` | 190 ms | Linear-out-slow-in | Thumbnail crossfade, evidence chip swap, empty→results |
| `motionSheet` | 250 ms | Emphasized decelerate | Filter sheet, Metadata sheet, Shortcuts modal |
| `motionShared` | 260 ms | Emphasized `(0.2, 0, 0, 1)` | Shared thumbnail / container transform Result → Peek |
| `motionNav` | 240 ms | Fade-through / subtle slide | Tab and screen transitions + predictive back |

- **No continuous pulsing**, **no spinning decorative rings**, **no per-keystroke list-item entrance animations**.
- **Reduced motion:** Reads `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` AND OmniSense's explicit toggle. Collapses non-essential transforms/slides to instant state swaps or `80 ms` alpha crossfades while preserving genuine indeterminate progress bars.
- **Haptics** (respecting system `HapticFeedbackConstants`):
  - `CONFIRM` / `LONG_PRESS` sparingly for Copy, Pin, Multi-select enter, Redaction export completed, Destructive confirmation.

---

## 8. Reusable Component Inventory (`:core:designsystem` & `:core:ui`)

| Group | Components |
| --- | --- |
| **Search** | `OmniSearchField`, `SearchScopeChip`, `FilterChip`, `SearchResultRow`, `SearchResultGroup`, `EvidenceChip`, `MatchSnippet`, `SearchSuggestionRow`, `SearchEmptyState`, `SearchLoadingIndicator` |
| **Media** | `MediaThumbnail`, `ImageResultCard`, `VideoResultRow`, `AudioResultRow`, `DuplicateComparisonCard`, `ReferenceImagePreview` |
| **Preview** | `PeekScaffold`, `PeekTopBar`, `PeekActionDock`, `MetadataSheet`, `OcrOverlay`, `PdfPreview`, `CodePreview`, `ArchiveTree`, `TranscriptViewer`, `RedactionCanvas` |
| **Index & Privacy** | `IndexStatusCard`, `SourcePermissionRow`, `IndexProgressRow`, `ModelPackCard`, `StorageBreakdown`, `ProcessingStatusBanner`, `MaskedFindingRow` |
| **Shared** | `OmniButton`, `OmniIconButton`, `OmniCard`, `OmniListItem`, `OmniSectionHeader`, `OmniBottomSheet`, `OmniDialog`, `OmniSnackbar`, `OmniEmptyState`, `OmniErrorState`, `OmniLoadingState`, `OmniToggle`, `OmniSegmentedControl` |

Every component enforces: Dark + Light previews, disabled state, `>= 48.dp` touch target, TalkBack semantics, `1.5×` font-scale resilience, and reduced-motion compliance.
