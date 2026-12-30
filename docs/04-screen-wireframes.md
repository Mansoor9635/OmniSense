# 04 — Dark & Light Screen Wireframes (Optical Depth)

> **Phase 0 Deliverable** — Structural wireframes for every primary surface with explicit **Dark (`#0C0F14`)** and **Light (`#F6F7FA`)** token annotations. No placeholder metrics are implied in production — counts/dates below illustrate *layout geometry only*.

---

## Legend: Surface & Ink Mapping

| Layer Tag | Dark Token | Light Token |
| --- | --- | --- |
| `[BG]` | `#0C0F14` (base canvas) | `#F6F7FA` (base canvas) |
| `[S1]` | `#141923` (cards, rows, bars) | `#FFFFFF` (cards, rows, bars) |
| `[S2]` | `#1C2331` (chips, active dock, sheets) | `#EBEEF5` (chips, active dock, sheets) |
| `[S3]` | `#222B3A` (selected chip, pressed row) | `#E5EAF1` (selected chip, pressed row) |
| `[DIV]` | `#293343` (1dp hairline) | `#DCE2EB` (1dp hairline) |
| `[T1]` | `#F2F5FA` (primary text) | `#11151E` (primary text) |
| `[T2]` | `#A6B1C4` (secondary text) | `#475166` (secondary text) |
| `[T3]` | `#8995A9` (tertiary / captions) | `#5E687A` (tertiary / captions) |
| `[ACC]` | `#2DD4BF` (onAccent `#0C0F14`) | `#0F766E` (onAccent `#FFFFFF`) |
| `[OK]`/`[WRN]`/`[ERR]`/`[SEN]` | `#69C89A`/`#E7B86A`/`#F08080`/`#D9A0B1` | `#236E4B`/`#86560B`/`#B93B42`/`#9A4761` |

---

## S04 — Search Home (Compact Phone: Empty & Active)

```text
╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Search Home — Empty State     ║   ║ [BG] Search Home — Active Query    ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [T1] OmniSense    [S2·[OK] 3,482]  ║   ║ ╭─[S1·border[ACC]]───────────────╮ ║
║ [T3] On-device only  (status pill) ║   ║ │ 🔍 error 404 screenshot  [×] ▧ │ ║
║                                    ║   ║ ╰────────────────────────────────╯ ║
║ ╭─[S1·border[DIV]·radius 26dp]───╮ ║   ║ [S3·[ACC]] Screenshots ×   [⚙ 2]  ║
║ │ 🔍 Find anything on this device│ ║   ║ [S2] error 404 ×  (editable chips) ║
║ │                      [ ▧ Img ] │ ║   ║ ──────────────[DIV]─────────────── ║
║ ╰────────────────────────────────╯ ║   ║ [T3] Best matches       (2 · All▸) ║
║                                    ║   ║ ┌─[S1·radius 14dp]───────────────┐ ║
║ [S3·[ACC]] All  [S2] Photos  [S2]  ║   ║ │ ┌────┐ [T1] Screenshot_0412.png│ ║
║  Documents  [S2] Videos  [S2] Apps ║   ║ │ │img │ [T2] “…HTTP [ACC]404[/]  │ ║
║                                    ║   ║ │ └────┘      not found…”        │ ║
║ [T2] Recent searches      [Clear]  ║   ║ │ [S2·Text in screenshot] 12 Apr⋮│ ║
║ [S1] ⏱ tax pdf last month     [×]  ║   ║ └────────────────────────────────┘ ║
║ [DIV]                              ║   ║ [T3] Documents & PDFs   (1)        ║
║ [S1] ⏱ docker notes           [×]  ║   ║ ┌─[S1·radius 14dp]───────────────┐ ║
║                                    ║   ║ │ [PDF] api_errors.pdf           │ ║
║ [T2] Explore your device           ║   ║ │ [T2] “…returns [ACC]error 404[/]”│ ║
║ ┌─[S1]──────────┐ ┌─[S1]─────────┐ ║   ║ │ [S2·PDF · Page 12]   1.2 MB  ⋮ │ ║
║ │ Receipts      │ │ Screenshots  │ ║   ║ └────────────────────────────────┘ ║
║ │ [T3] local    │ │ w/ text      │ ║   ║ [S2] Still checking deeper content ║
║ └───────────────┘ └──────────────┘ ║   ║  (calm inline strip, no spinner   ║
║ ──────────[DIV]─────────────────── ║   ║   blocking results)                ║
║ [S1] Search*  Explore  Saved  Sett ║   ║  [Keyboard open — bottom nav hidden]║
╚════════════════════════════════════╝   ╚════════════════════════════════════╝
```

**Dark vs Light Notes:**
- **Dark:** Search pill sits on `#141923` over `#0C0F14` with subtle `#293343` border; focus switches border cleanly to `#2DD4BF` (no neon outer glow). Matched spans use `#2DD4BF` @ 18% fill behind `#F2F5FA`.
- **Light:** Search pill sits on crisp `#FFFFFF` over `#F6F7FA` with `#DCE2EB` hairline border; focus switches border to `#0F766E`. Matched spans use `#0F766E` @ 14% fill behind `#11151E`.

---

## S04 (Expanded Tablet ≥ 840dp — Two-Pane List–Detail)

```text
╔════╦══════════════════════════════╦════════════════════════════════════════╗
║Rail║ [BG] Search Results (400dp)  ║ [BG] Live Peek Pane (flexible)         ║
║[S1]╠══════════════════════════════╬════════════════════════════════════════╣
║    ║ ╭─[S1]─────────────────────╮ ║ [S1] api_errors.pdf   Page 12 of 48 [⋮]║
║[🔍]║ │ 🔍 error 404         [×] │ ║ ──────────[DIV]────────────────────────║
║    ║ ╰──────────────────────────╯ ║ [S1] ┌──────────────────────────────┐  ║
║[⊞] ║ [S3] All  [S2] Docs  [⚙]     ║      │  4.2 Client Errors           │  ║
║    ║ ──────────────────────────── ║      │  When a route is missing,    │  ║
║[★] ║ [S3] api_errors.pdf   (sel)  ║      │  return [ACC]error 404[/].   │  ║
║    ║      [S2·PDF · Page 12]      ║      │                              │  ║
║[⚙] ║ [DIV]                        ║      └──────────────────────────────┘  ║
║    ║ [S1] Screenshot_0412.png     ║ ────────────────────────────────────── ║
║    ║      [S2·Text in screenshot] ║ [S2·blur] Copy snippet · Share · Open  ║
╚════╩══════════════════════════════╩════════════════════════════════════════╝
```

---

## S05 — Advanced Filters Sheet & S06 — Visual Search

```text
╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [S2·modal sheet·radius 24dp top]   ║   ║ [BG] Visual Search                 ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║         ─── handle ───             ║   ║ [←] Visual search    [Pick another]║
║ [T1] Filters             [Reset]   ║   ║ ┌─[S1]───────────────────────────┐ ║
║ [T3] Active: PDF · Last month      ║   ║ │ ┌──────┐ [T1] IMG_2091.jpg     │ ║
║ ──────────────[DIV]─────────────── ║   ║ │ │ ref  │ [T2] 3024×4032 · 3.1MB│ ║
║ [T2] File type                     ║   ║ │ └──────┘ [T3] On-device only   │ ║
║ [S3·[ACC]] PDF  [S2] Image  [S2].. ║   ║ └────────────────────────────────┘ ║
║ [T2] Date range                    ║   ║ [S3·[ACC]] Similar [S2] Exact [S2] ║
║ [S2] Today [S3·[ACC]] Last month   ║   ║  Resized [S2] Text inside  [⊞|≡]   ║
║ [T2] Size                          ║   ║ [T3] Visual similarity (local)     ║
║ [S2] Any  [S2] > 1 MB  [S2] > 100  ║   ║ ┌────┐ ┌────┐ ┌────┐               ║
║ [T2] Flags                         ║   ║ │img1│ │img2│ │img3│  (3-col grid)║
║ [ ] Has text   [ ] Has QR/barcode  ║   ║ │    │ │    │ │    │  minimal     ║
║ [ ] Duplicates [ ] Sensitive flag  ║   ║ └────┘ └────┘ └────┘  overlay      ║
║ [T2] Match mode                    ║   ║ [S2] Exact copies checked separately║
║ (•) Balanced  ( ) Exact  ( ) Sem.  ║   ║ (If model missing → calm banner    ║
║ [S1] ┌──────────────────────────┐  ║   ║  explaining OCR/Exact still work   ║
║      │ [ACC] Show 18 results    │  ║   ║  + [Manage models] button)         ║
╚══════┴──────────────────────────┴══╝   ╚════════════════════════════════════╝
```

---

## S07 — Peek Viewer Variants (Compact Full-Screen)

```text
╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Image Peek (OCR Overlay)      ║   ║ [BG] Code / Doc / Archive Peek     ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [←] Screenshot_0412.png  [OCR] [⋮] ║   ║ [←] AuthClient.kt   [Wrap] [⋮]   ║
║ ┌────────────────────────────────┐ ║   ║ [S2] Code · Line 86     [Copy ln]  ║
║ │                                │ ║   ║ ┌─[S1·Monospace 13sp]────────────┐ ║
║ │   [Zoomable image w/ EXIF]     │ ║   ║ │ 84  val code = resp.code()     │ ║
║ │      ┌──────────────────┐      │ ║   ║ │ 85  if (code == 404) {         │ ║
║ │      │[ACC]error 404[/] │      │ ║   ║ │[S3]86  throw NotFound("...")  │ ║
║ │      └──────────────────┘      │ ║   ║ │ 87  }                          │ ║
║ │      (exact mapped box)        │ ║   ║ └────────────────────────────────┘ ║
║ │                  [−] [1×] [+]  │ ║   ║ — Archive variant: —               ║
║ └────────────────────────────────┘ ║   ║ [S1] 🔍 Filter inside zip…         ║
║ [S2] Matched: Text in screenshot   ║   ║  ▾ src/                            ║
║ ────────────────────────────────── ║   ║    • [ACC]config.json[/]    4.1 KB ║
║ [S2·blur] [Copy text] [Redact] [↗] ║   ║    • README.md              2.3 KB ║
╚════════════════════════════════════╝   ╚════════════════════════════════════╝

╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Audio / Video Peek            ║   ║ [BG] Missing / Moved File Peek     ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [←] Lecture_07.mp4             [⋮] ║   ║ [←] old_receipt.pdf            [⋮] ║
║ ┌────────────────────────────────┐ ║   ║                                    ║
║ │   [Video player / thumbnail]   │ ║   ║            (file-off icon)         ║
║ │   ●────────▲───────── 42:10    │ ║   ║ [T1] File isn’t at saved location  ║
║ │         [02:14]  [▶]           │ ║   ║ [T2] It may have been moved or     ║
║ └────────────────────────────────┘ ║   ║      deleted. Saved info below.    ║
║ [S2] Speech · 02:14  (or Keyframe) ║   ║ [S1] [Refresh index] [Remove entry]║
║ ┌─[S1]───────────────────────────┐ ║   ║ ┌─[S1·Metadata]──────────────────┐ ║
║ │ 02:10 “…and the [ACC]kernel[/] │ ║   ║ │ Last path: /Download/…         │ ║
║ │        scheduler chooses…”     │ ║   ║ │ Size: 412 KB · Indexed: 3 May  │ ║
║ └────────────────────────────────┘ ║   ║ └────────────────────────────────┘ ║
║ [S2·blur] [Copy] [Share] [Open in] ║   ║                                    ║
╚════════════════════════════════════╝   ╚════════════════════════════════════╝
```

---

## S09 — Explore & Smart Collections + S11 — Duplicates Comparison

```text
╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Explore                       ║   ║ [BG] Duplicates Comparison         ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [T1] Explore                       ║   ║ [←] Exact duplicates (2 copies)    ║
║ [T3] Indexed sources on this device║   ║ [S2] Identical SHA-256 fingerprint ║
║ ┌─[S1·radius 16dp]───────────────┐ ║   ║ ┌─[S1]──────────┐ ┌─[S1]─────────┐ ║
║ │ Indexed storage       14.2 GB  │ ║   ║ │ [Photo A]     │ │ [Photo B]    │ ║
║ │ [====Photos===|=Docs=|Vid|..]  │ ║   ║ │ 4032×3024     │ │ 4032×3024    │ ║
║ │ [T3] Device free: 122 GB (OS)  │ ║   ║ │ 3.8 MB · DCIM │ │ 3.8 MB · DL  │ ║
║ │ [T3] Cleanup candidates: 1.4GB │ ║   ║ │ [OK] Keep     │ │ [ ] Trash    │ ║
║ └────────────────────────────────┘ ║   ║ └───────────────┘ └──────────────┘ ║
║ [T2] Smart collections             ║   ║ [S2] Suggested to keep: original   ║
║ ┌─[S1]──────────┐ ┌─[S1]─────────┐ ║   ║      camera copy in DCIM/Camera.   ║
║ │ Receipts      │ │ Screenshots  │ ║   ║ [T2] Also check separately:        ║
║ │ 48 items      │ │ 182 items    │ ║   ║   Resized copies · Similar photos  ║
║ └───────────────┘ └──────────────┘ ║   ║ ────────────────────────────────── ║
║ ┌─[S1]──────────┐ ┌─[S1]─────────┐ ║   ║ [S1] 1 selected · 3.8 MB           ║
║ │ QR & Barcodes │ │ Sensitive    │ ║   ║      [ERR] Move to trash (confirm) ║
║ │ 19 items      │ │ [SEN] Review │ ║   ║                                    ║
║ └───────────────┘ └──────────────┘ ║   ║                                    ║
║ [S1] Search  Explore*  Saved  Sett ║   ║                                    ║
╚════════════════════════════════════╝   ╚════════════════════════════════════╝
```

---

## S12 — Sensitive-Data Audit & S08 — Redaction Editor

```text
╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Sensitive-Data Audit          ║   ║ [BG] Redaction Editor              ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [←] Sensitive-data audit       [⚙] ║   ║ [←] Redact copy  [↶][↷] [Save copy]║
║ ┌─[S2·calm, neutral — NOT alarm]─┐ ║   ║ ┌────────────────────────────────┐ ║
║ │ [SEN] Scanned locally only.    │ ║   ║ │   [Zoomable image canvas]      │ ║
║ │ Results may include false      │ ║   ║ │   ████████ (blackout/blur)     │ ║
║ │ positives. Masked by default.  │ ║   ║ │   [suggested box highlighted]  │ ║
║ └────────────────────────────────┘ ║   ║ │                                │ ║
║ ┌─[S1]───────────────────────────┐ ║   ║ └────────────────────────────────┘ ║
║ │ API-key-like · Screenshot_03   │ ║   ║ [S2] Original is never overwritten ║
║ │ [T1·Mono] sk-••••••9f2a        │ ║   ║ ────────────────────────────────── ║
║ │ [T3] Line 4 · 19 Mar  [Reveal] │ ║   ║ [S3] Rect  [S2] Brush  |  ●■  ◐blur║
║ │ [Open] [Redact copy] [Ignore]  │ ║   ║ [Preview]  [Save copy]  [Share]    ║
║ └────────────────────────────────┘ ║   ╚════════════════════════════════════╝
╚════════════════════════════════════╝
```

---

## S13 — Saved, S14 — Index & Privacy Hub, S16 — Settings & Onboarding (S01–S03)

```text
╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Saved                         ║   ║ [BG] Index & Privacy Hub           ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [T1] Saved                [🔍]     ║   ║ [←] Index & Privacy                ║
║ [S3·[ACC]] All  [S2] Pins [S2] Clip║   ║ ┌─[S1·radius 16dp]───────────────┐ ║
║ ┌─[S1]───────────────────────────┐ ║   ║ │ [OK] Deep search active        │ ║
║ │ ★ api_errors.pdf  [PDF · p.12] │ ║   ║ │ 3,482 items indexed · 10:14 AM │ ║
║ └────────────────────────────────┘ ║   ║ │ Stage: Checking PDF pages      │ ║
║ ┌─[S1]───────────────────────────┐ ║   ║ │ [Pause]     [Skipped items: 4] │ ║
║ │ Saved OCR snippet              │ ║   ║ └────────────────────────────────┘ ║
║ │ [T2] “Order #88412 total…”     │ ║   ║ [T2] Search sources                ║
║ │ [T3] Live source · [Copy] [↗]  │ ║   ║ [S1] Photos   Full     1,840  [▸]  ║
║ └────────────────────────────────┘ ║   ║ [S1] Folders  2 picked   412  [▸]  ║
║ (If moved: “Retained snippet only”)║   ║ [S1] Apps     Allowed   64  [▸]  ║
║ [S1] Search  Explore  Saved*  Sett ║   ║ [S1] Contacts Off        —  [▸]  ║
╚════════════════════════════════════╝   ║ [T2] Rules & Model packs           ║
                                         ║ [S1] Charging-only deep index  [●] ║
                                         ║ [S1] Model packs (0 installed) [▸] ║
                                         ║ [S1] [ERR] Wipe local index    [▸] ║
                                         ╚════════════════════════════════════╝

╔════════════════════════════════════╗   ╔════════════════════════════════════╗
║ [BG] Settings                      ║   ║ [BG] Onboarding (S01 → S02 → S03)  ║
╠════════════════════════════════════╣   ╠════════════════════════════════════╣
║ [T1] Settings                      ║   ║ S01: [Minimal concentric lens svg] ║
║ [S1] Index & Privacy           [▸] ║   ║  Everything you need, already on   ║
║ [T2] Appearance                    ║   ║  your device.                      ║
║ [S1] Theme       Dark / System [▸] ║   ║  Find files, photos, documents and ║
║ [S1] Accent  [● Teal]          [▸] ║   ║  text privately, completely offline║
║ [S1] Density     Comfortable   [▸] ║   ║           [ACC] Continue           ║
║ [T2] Search                        ║   ║                                    ║
║ [S1] Ranking     Balanced      [▸] ║   ║ S02: Choose sources  [Skip]        ║
║ [S1] Search history            [●] ║   ║  [ ] Photos & screenshots (explain)║
║ [T2] Privacy & security            ║   ║  [ ] Document folders (SAF picker) ║
║ [S1] Biometric lock            [ ] ║   ║  [ ] Videos   [ ] Audio            ║
║ [T2] Accessibility & About         ║   ║  Optional (off): Contacts/Calendar ║
║ [S1] Shortcuts, Motion, About  [▸] ║   ║                                    ║
║ [S1] Search  Explore  Saved  Sett* ║   ║ S03: Ready · 2 sources chosen      ║
╚════════════════════════════════════╝   ║  [ACC] Start searching             ║
                                         ╚════════════════════════════════════╝
```

---

## S20 — Home Widget & Quick Settings Tile

```text
Widget (4×1 responsive pill, dynamic dark/light):
╭─[S1·stroke[DIV]·radius 28dp]────────────────────────────────────╮
│  🔍  [T2] Search this device...                          [ ▧ ]  │
╰─────────────────────────────────────────────────────────────────╯
  • Tapping pill launches S04 focused with IME ready.
  • Tapping [▧] launches S06 Visual Search directly.

Quick Settings Tile:
┌──────────────────┐
│  [🔍] OmniSense  │  Active/tap launches S04 directly (no dashboard).
└──────────────────┘
```

**Theme Parity Check:** Every wireframe uses the exact same `8dp` grid, `14/16/24/26dp` corner tokens, tonal surfaces (`BG`/`S1`/`S2`/`S3`), `1dp` hairlines, quiet evidence chips, and verified WCAG AA inks in **both** Dark and Light modes.
