# 02 — UX Architecture & Interaction Strategy

> **Phase 0 Deliverable** — Product strategy, information architecture, journeys, navigation/state flows, empty/error states, accessibility, and adaptive layout blueprint before any UI implementation.

## 1. Core Product Promise

**Find anything accessible on your device, instantly and privately, without needing to remember where you saved it.**

Every screen must answer three questions clearly:
1. **What can I do here?**
2. **What is happening right now?**
3. **What should I do next?**

Every search result must answer four questions clearly:
1. **What is this?**
2. **Why did it match?**
3. **Where exactly is the match?**
4. **What can I do with it?**

---

## 2. Primary User Personas

| Persona | Primary Context | Top Search Tasks | Key UX Needs |
| --- | --- | --- | --- |
| **Everyday User** | Phone, one-handed, quick lookup mid-conversation | Forgotten screenshot, receipt from last month, PDF without remembering its name, photo of a specific object | Natural-language queries, recognizable thumbnails, calm zero-jargon language, minimal taps |
| **Student** | Phone + tablet, lecture halls, study sessions | Lecture notes, exam PDFs, whiteboard/formula screenshots, assignment files, recorded explanations | Internal content search, exact matching page/timestamp, clean highlight, one-tap copy excerpt |
| **Developer / Technical User** | Phone + tablet + occasional hardware keyboard | Code snippets, JSON/YAML/config files, error screenshots, archives, API docs, localhost URLs | Exact-match ranking mode, monospace line previews, paths, filter chips, keyboard shortcuts |
| **Privacy-Conscious User** | Periodic audit, before sharing screenshots | Exposed API keys/passwords/cards in screenshots, unnecessary duplicates, verifying app permissions | Transparent source toggles, masked-by-default findings, pixel-destructive redaction copy, zero cloud |
| **Power User** | Frequent daily launcher via widget / QS tile | Instant keyboard launch, custom scopes, pinned frequent files, custom ranking & quick actions | Sub-50 ms metadata feedback, pins, saved snippets, widget, Quick Settings tile, shortcuts |

---

## 3. Jobs To Be Done (JTBD)

1. **Locate by memory fragment:** *"When I only remember a phrase inside a screenshot, receipt, or PDF — not its filename or folder — let me find the exact item and jump straight to the matching page, line, or timestamp."*
2. **Find by appearance:** *"When I have a reference image or visual memory, let me find similar photos, exact duplicates, or resized copies privately on-device."*
3. **Share safely without leaking secrets:** *"Before sending a screenshot or checking old files, let me discover exposed personal or credential-like text and export a permanently redacted copy without overwriting the original."*
4. **Reclaim storage honestly:** *"Let me see exact duplicates separately from resized or merely similar photos, understand why a keep candidate is suggested, and delete safely through Android confirmation."*
5. **Control what is searchable:** *"Let me pick exact sources and folders, pause deep indexing when battery is low, understand why a file was skipped, and wipe the local index anytime."*

---

## 4. Core User Journeys (End-to-End)

### Journey A — Find a forgotten screenshot
1. Launch OmniSense (lands on Search Home, field ready).
2. Type `error 404 screenshot`.
3. Offline parser extracts scope chip `Screenshots` + query `error 404` (both editable/dismissible).
4. Tier 0/1 metadata + FTS5 results appear immediately; evidence chips read `Text in screenshot`.
5. Highlighted OCR snippet appears directly on the result row.
6. Tap result → shared-thumbnail transition to **Image Peek** with OCR overlay enabled and `error 404` highlighted accurately over rotated/scaled image coordinates.
7. User taps **Copy text**, **Redact**, or **Open in…**. Returning restores exact query, chips, and scroll offset.

### Journey B — Find a PDF without remembering its filename
1. Type `operating system notes last month`.
2. Editable filter chips appear: `PDF` · `Last month` · `operating system notes`.
3. Filename and internal-text matches render with `PDF · Page 4` evidence and highlighted excerpt.
4. Tap result → **PDF Peek** opens directly at Page 4 with genuine matched-text highlights (honestly degraded on scanned/password-protected PDFs).
5. User jumps pages, searches inside document, copies excerpt, shares, or opens externally.

### Journey C — Find visually similar photos
1. Tap image-search icon in Search field (or share an image to OmniSense).
2. Select image via Photo Picker (zero broad permission required) or optional camera reference workflow.
3. **Visual Search** shows persistent reference thumbnail + privacy note + 4 mode chips:
   - `Similar images` · `Exact copies` · `Resized copies` · `Text in image` (+ `Matching video moments` when video keyframes indexed)
4. Results stream progressively; exact duplicates, perceptual hashes, and semantic embeddings are strictly distinguished.
5. Tap to compare in Peek; returning preserves reference image, active mode, and scroll offset.

### Journey D — Search sensitive information safely
1. Open **Explore → Sensitive-data audit** (or Settings → Privacy & Security → Sensitive-data audit).
2. Calm explanation sheet clarifies what is scanned, what is excluded, that processing is local, and that hits can be false positives.
3. Findings appear **masked by default** (e.g., `sk-••••••9f2a`), grouped by category, with source location and date.
4. Explicit reveal gesture shows value temporarily (respecting biometric lock if enabled).
5. User marks false positive, excludes source/pattern, opens source in Peek, launches **Redaction Editor** (pixel-baked blackout/blur saved to a **new copy**), or deletes original only via confirmed Android dialog.

### Journey E — First-time experience
1. Launch → **Onboarding 1 (Value):** calm statement, original optical vector illustration, `Continue`.
2. **Onboarding 2 (Choose Sources):** explicit checkboxes & plain-language explanations for Photos, Videos, Audio, Document Folders (SAF), plus optional sources (default OFF). `Skip for now` always available.
3. **Onboarding 3 (Ready):** shows granted sources (or partial access notice), real Tier 0 status, `Start searching`.
4. User lands immediately on Search Home and can search apps, settings, and available Tier 0 metadata while Tier 1/2 continue in the background without blocking.

---

## 5. Information Architecture

Four primary destinations only (bottom navigation on Compact/Medium, navigation rail on Expanded):

```text
OmniSense
├── 1. Search (Default landing destination)
│   ├── Empty / Discovery state (brand, subtle status pill, search field, scopes, recent, pinned, smart shortcuts)
│   ├── Active Search state (parsed chips, grouped progressive results, list/grid toggle)
│   ├── Advanced Filters sheet (modal bottom sheet)
│   ├── Visual Search (reference image + mode switcher + progressive results)
│   └── Peek Viewer (shared-element preview: Image/OCR, PDF, Doc/Code, Archive, Video, Audio, Missing/Error)
│       └── Redaction Editor (launched from Image Peek or Sensitive Audit)
├── 2. Explore
│   ├── Indexed Storage Overview (clearly separated from device-wide storage & cleanup estimate)
│   ├── Smart Collections Grid (Receipts, Screenshots w/ text, QR/Barcodes, Large files, Blurry, Recent, etc.)
│   ├── Cleanup & Duplicates Hub (Exact / Resized / Similar / Potential + side-by-side Comparison)
│   ├── Sensitive-Data Audit (Explanation → Masked findings → Detail → Redaction Editor)
│   └── Collection Detail Screen (sort, filter, list/grid, safe multi-select, bulk actions)
├── 3. Saved
│   ├── Pinned Files
│   ├── Saved Snippets & OCR Text (live source vs retained offline indicator)
│   ├── User Collections
│   └── Recent Actions (if enabled)
└── 4. Settings
    ├── Index & Privacy Hub (persistent status card, Tier 0–3 human labels, source permissions, pause/resume, rules, skipped/failed, model packs, wipe/forget)
    ├── Appearance (theme, Optical Depth accent presets + custom picker + wallpaper dynamic, density, grid, reduced motion)
    ├── Search (ranking profile, history, default scope, suggestions, highlights, filter defaults)
    ├── Privacy & Security (sensitive audit prefs, biometric lock, clear history, wipe index, retention)
    ├── Accessibility (motion, haptics, contrast, text behavior, keyboard shortcuts reference)
    └── About & Diagnostics (version, OSS licenses, local diagnostics, sanitized export, manual update check, reset prefs)
```

---

## 6. Screen Inventory & Route Map

| ID | Screen | Route / Entry | Primary Goal | Supported States (10-state contract) |
| --- | --- | --- | --- | --- |
| S01 | Onboarding — Value | `onboarding/value` | Communicate offline promise & zero account | Content |
| S02 | Onboarding — Choose Sources | `onboarding/sources` | Grant only desired permissions/folders | Content, Permission required, Partial content |
| S03 | Onboarding — Ready | `onboarding/ready` | Show real initial source status & enter search | Loading (Tier 0), Content, Paused, Partial |
| S04 | Search Home | `search` | Find anything on the device immediately | Initial, Loading, Partial, Content, Empty, Error, Permission required, Paused, Refreshing |
| S05 | Advanced Filters Sheet | Modal on `search` | Refine by type/date/size/folder/match/flags | Content, Empty |
| S06 | Visual Search | `visual_search` | Image-to-image, copy, OCR, video-frame search | Initial, Loading, Partial, Content, Empty, Unavailable (model missing), Permission required, Error |
| S07 | Peek Viewer | `peek/{itemId}` | Understand, verify evidence & act on result | Loading, Content, Partial (large file stream), Error (corrupt/password), Unavailable (missing/moved) |
| S08 | Redaction Editor | `redact/{itemId}` | Export permanently redacted copy | Content, Loading (saving), Error |
| S09 | Explore Hub | `explore` | Storage breakdown & smart collection entry | Initial, Loading, Partial, Content, Empty, Paused, Refreshing |
| S10 | Collection Detail | `collection/{id}` | Browse, filter, and safely act on collection | Loading, Partial, Content, Empty, Permission required, Error |
| S11 | Duplicates Comparison | `duplicates/compare/{groupId}` | Compare copies & choose keep candidate honestly | Content, Loading, Error, Refreshing |
| S12 | Sensitive-Data Audit | `privacy/audit` | Review masked potential findings safely | Initial (explanation gate), Loading, Partial, Content, Empty, Paused, Error |
| S13 | Saved & Pinned | `saved` | Revisit pinned files, snippets & OCR notes | Content, Empty, Unavailable (moved source) |
| S14 | Index & Privacy Hub | `settings/indexing` | Control sources, indexing rules, skipped items & models | Content, Loading, Paused, Refreshing, Error |
| S15 | Model Pack Manager | `settings/models` | Inspect, verify SHA-256, import/download/remove packs | Content, Unavailable (offline core flavor), Loading, Error |
| S16 | Settings Root & Sub-screens | `settings/{section}` | Customize theme, accent, search, privacy, a11y, about | Content, Error |
| S17 | Skipped / Failed Items | `settings/indexing/skipped` | Inspect poison files, errors, retry or forget | Content, Empty |
| S18 | Keyboard Shortcuts Help | Modal on `search`/`settings` | Discover hardware keyboard actions | Content |
| S19 | Share Target Trampoline | `ACTION_SEND` intent | Route shared image → Visual Search, text → Search/Save | Content, Permission required |
| S20 | Widget & QS Tile | System surfaces | 1-tap launch to Search / Visual Search | Static themed + live accessible targets |

---

## 7. Navigation & State Flows

```mermaid
flowchart TD
    Launch["App Launch / Intent"] --> FirstRun{"Onboarding Done?"}
    FirstRun -- No --> O1["S01 Value"] --> O2["S02 Choose Sources"] --> O3["S03 Ready"] --> Search["S04 Search Home"]
    FirstRun -- Yes --> Intent{"Entry Intent"}
    Intent -- Default / Widget / QS --> Search
    Intent -- "Share Image" --> VS["S06 Visual Search"]
    Intent -- "Share Text" --> Search

    Search --> Filters["S05 Filter Sheet"]
    Search --> VS
    Search --> Peek["S07 Peek Viewer"]
    Explore["S09 Explore"] --> Col["S10 Collection Detail"] --> Peek
    Explore --> Dup["S11 Duplicates Compare"] --> Peek
    Explore --> Audit["S12 Sensitive Audit"] --> Peek
    Audit --> Redact["S08 Redaction Editor"]
    Peek --> Redact
    Saved["S13 Saved"] --> Peek
    Settings["S16 Settings"] --> Hub["S14 Index & Privacy Hub"]
    Hub --> Models["S15 Model Packs"]
    Hub --> Skipped["S17 Skipped Items"]
```

### Search-State Transition Machine

```mermaid
stateDiagram-v2
    [*] --> Initial
    Initial --> QueryingLexical: Keystroke / Scope / Filter
    QueryingLexical --> PartialResults: "Metadata + FTS5 emitted (previous stays visible)"
    QueryingLexical --> EmptyResults: "Confirmed 0 lexical AND semantic unavailable/done"
    PartialResults --> StreamingSemantic: Semantic layer starts async
    StreamingSemantic --> FullResults: Merged via RRF without resetting scroll
    PartialResults --> FullResults: Semantic layer off/unavailable
    QueryingLexical --> QueryingLexical: New keystroke cancels prior Job
    PartialResults --> QueryingLexical: New keystroke cancels prior Job
    StreamingSemantic --> QueryingLexical: New keystroke cancels prior Job
    FullResults --> Initial: Clear query (focus retained)
    QueryingLexical --> ErrorState: DB/IO failure (retry action)
```

### Navigation Guarantees
- Back-stack saves and restores exact query, editable filter chips, selected scope, list/grid mode, and `LazyListState`/`LazyGridState` scroll position across Peek, Visual Search, theme switch, rotation, and process death.
- Predictive back (`BackHandler` / predictive scale-out) works consistently on Peek, sheets, and nested sub-screens.
- Returning from Android System Settings (permission grant/revoke) triggers `ON_RESUME` source re-verification and resumes the interrupted workflow cleanly.
- Keyboard appearance adjusts bottom padding (`imePadding`) so primary search controls and the bottom sheet actions are never obscured; bottom nav hides gracefully when IME is open on Compact phones so vertical result space stays generous.

---

## 8. One-Handed Interaction Strategy

- **Primary reach zone (lower 55% of viewport):** On Compact phones, bottom navigation stays pinned low; scope chips, primary Peek action dock, and filter/sort triggers are anchored within thumb reach.
- **Search field positioning:** Prominent upper-middle placement in Empty state (keeps comfortable brand breathing room without wasted giant header); glides cleanly to top pinned position when focused/active so results fill the space above the keyboard.
- **Optional floating search dock / pill behavior:** On large phones, users keep thumb access via quick-focus FAB/action inside Search/Explore or bottom-sheet filters.
- **Minimum touch target:** Every interactive icon button, chip close icon, overflow menu, and switch enforces `>= 48.dp` layout bounds even if visual glyph is `20–24.dp`.

---

## 9. Adaptive Layouts (WindowSizeClass)

| Class | Breakpoint | Navigation | Search Layout | Peek Viewer | Explore Grid |
| --- | --- | --- | --- | --- | --- |
| **Compact** (phones) | `< 600.dp` width | Bottom navigation bar (4 tabs, hidden on keyboard open) | Single column; optional 2–3 col grid for Photos scope | Full-screen modal/route | 2-column collection grid |
| **Medium** (large phones / foldables) | `600–839.dp` | Compact Navigation Rail or centered Bottom Bar (`maxWidth = 720.dp`) | Constrained max-width list; 3–4 col photo grid | Full-screen with wider margins & adaptive toolbar | 2–3 column grid |
| **Expanded** (tablets / unfolded foldables) | `>= 840.dp` | Persistent Navigation Rail (4 destinations) | **Two-pane List–Detail:** Results left (`380–440.dp`), persistent **live Peek pane** right | Inline right pane (expandable to fullscreen) | 3–4 column responsive grid |

- **Foldable hinge awareness:** Query `WindowInfoTracker` / `FoldingFeature` (via Material 3 Adaptive) so panes split cleanly across vertical hinges and avoid placing text/buttons over the fold crease.

---

## 10. Complete Empty, Edge & Error State Matrix

| State | Short Calm Title | Clear Explanation | Next Action |
| --- | --- | --- | --- |
| First launch | `Search starts with what you choose` | `Nothing leaves this device. Pick sources to begin.` | `Choose sources` |
| No permissions | `No folders or photos selected` | `Apps and settings are ready to search. Add media or folders anytime.` | `Add sources` |
| Partial photo access | `Searching selected photos only` | `You granted access to {N} photos. Add more whenever you like.` | `Manage photos` |
| Permission denied | `Photo access is turned off` | `OmniSense won’t read photos without permission. You can still pick one image to search.` | `Pick one image` / `Open settings` |
| Permission revoked | `Access to {source} changed` | `Previously indexed items stay paused until access is restored.` | `Restore access` / `Forget source` |
| No indexed sources | `Nothing to search yet` | `Enable a source in Index & Privacy to start finding files and text.` | `Open Index Hub` |
| Indexing in progress | `Searching {N} items — still indexing` | `{Stage}. New matches appear automatically.` | `View progress` |
| Indexing paused | `Deep search is paused` | `{Reason: e.g., to save battery}. Instant search still works.` | `Resume` |
| AI model unavailable | `Visual meaning search isn’t installed` | `Filename, text-in-image, and exact-copy search still work offline.` | `Manage models` |
| Model download pending | `Model ready when connected` | `Waiting for Wi-Fi to verify and install {Name} ({Size}).` | `Pause` / `Use mobile data` |
| No search results | `No matches found` | `Context-aware: e.g., No PDFs matched “…” in the last month.` | `Remove {filter}` / `Search all` |
| Unsupported file | `Preview not available for this format` | `Filename and metadata are indexed. Open in another app to view.` | `Open in…` |
| Corrupt file | `Couldn’t read this file` | `The file may be damaged or incomplete.` | `Open in…` / `Ignore` |
| Password-protected file | `This file is locked` | `Protected content isn’t indexed. Open externally to enter its password.` | `Open in…` |
| Missing file | `This file isn’t at its saved location` | `It may have been moved or deleted. Saved details remain below.` | `Refresh index` / `Remove entry` |
| Moved file | `File location changed` | `Updated path found if matched; otherwise refresh this folder.` | `Locate` / `Refresh` |
| Low storage | `Low device storage` | `Deep indexing paused so OmniSense doesn’t fill your remaining space.` | `Review cleanup` |
| Low battery | `Paused to save battery` | `Deep indexing resumes automatically when charging or above 20%.` | `Resume anyway` |
| Thermal throttling | `Cooling down` | `Heavy processing paused briefly to keep your device comfortable.` | *(auto-resumes)* |
| No duplicates | `No duplicates found` | `Scanned {N} indexed photos and files with no exact or resized matches.` | `Check similar photos` |
| No sensitive findings | `No potential matches found` | `Local rules checked {N} indexed items. Always review before sharing.` | `Adjust patterns` |
| No saved items | `Nothing saved yet` | `Pin files or save text snippets from Peek to keep them handy here.` | `Go to Search` |
| Failed operation | `Couldn’t complete that action` | `Plain explanation of what failed without internal stack traces.` | `Try again` |
| Partial operation failure | `{X} of {Y} items updated` | `{Z} items couldn’t be changed because the source refused access.` | `View details` |
| Search cancellation | *(silent — no error flash)* | Obsolete job cancelled cleanly; latest query wins. | *(none)* |
| Database migration | `Updating your local index` | `One-time update for faster search. Your files are untouched.` | *(indeterminate bar)* |
| Model incompatibility | `This model pack isn’t compatible` | `Expected version {V}. Core offline search continues normally.` | `Remove pack` |

---

## 11. Accessibility & Keyboard Shortcut Map

### TalkBack & Accessibility Rules
- Every icon-only control has a concise `contentDescription` (no "icon", no "button" suffix).
- Evidence chips announce human-readable semantics: e.g., `"Matched inside PDF, page 4"`.
- Debounced polite `liveRegion` announces result counts only once typing pauses (~600 ms): `"14 results across 3 categories"`. Never announce per keystroke.
- Focus never jumps off the search field when results stream in.
- Every gesture has a non-gesture control:
  - Pinch-zoom → `-` / `+` / `Reset zoom` buttons (in Peek overflow/bar)
  - Swipe-dismiss → explicit `Close` / `Back` button
  - Long-press context → `More actions` (`⋮`) overflow button
  - Drag selection → explicit `Select` mode button + checkboxes
- Verified at `1.5×` font scale, RTL (`ar`/`he` mirrored icons where directional), reduced motion, and high contrast.
- Color is never the sole indicator (file-type badges pair distinct vector silhouettes + labels + subtle hue).

### Hardware Keyboard Shortcuts (discoverable in S18)

| Shortcut | Action | Scope |
| --- | --- | --- |
| `Ctrl + K` or `/` | Focus search field | Global |
| `Esc` | Clear query (if active) / close sheet / navigate back | Global |
| `↑` / `↓` | Move selection across results | Search / Lists |
| `Enter` | Open selected result in Peek | Search / Lists |
| `Ctrl + F` | Toggle Advanced Filters sheet | Search |
| `Ctrl + C` | Copy highlighted snippet / OCR text | Peek / Selected |
| `Ctrl + P` | Pin / unpin selected item | Peek / Selected |
| `Alt + 1..4` | Switch primary tab (Search, Explore, Saved, Settings) | Global |
| `Alt + Left` | Navigate back | Global |
| `Ctrl + /` | Open Keyboard Shortcuts help | Global |
