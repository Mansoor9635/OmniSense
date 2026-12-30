# Cross-Platform Companion Contract (Android ↔ Windows .NET 8)

> **Contract Version:** `1.0.0` (Draft — Phase 0)  
> **Scope:** Portable domain models, JSON DTOs, fingerprinting, filter grammar, ranking semantics, and future encrypted local-network search rules.  
> **Strict Rule:** Zero `android.*` or `System.Windows.*` types appear in this contract. Both Kotlin (`kotlinx.serialization`, `:core:domain`) and C#/.NET 8 (`System.Text.Json`) MUST round-trip these DTOs losslessly.

---

## 1. Versioning & Evolution Policy

- Envelope field `contractVersion` follows SemVer (`MAJOR.MINOR.PATCH`).
- **Additive optional fields** (with defaults) increment `MINOR`. Unknown JSON properties MUST be ignored by readers (`ignoreUnknownKeys = true` / default `System.Text.Json` behavior).
- **Breaking field renames/removals/type changes** increment `MAJOR`.
- Enum values serialize as lowercase `snake_case` strings. Readers MUST handle unknown enum values gracefully via an `unknown` fallback.

---

## 2. Canonical JSON DTOs

### 2.1 `ContentFingerprint`
> [!IMPORTANT]
> A `partial_head_tail` fingerprint is a fast change-detection/candidate key — **never present it to users as a full-file cryptographic hash** or proof of exact duplication. Exact duplicate confirmation requires `sha256_full`.

```json
{
  "contractVersion": "1.0.0",
  "algorithm": "partial_head_tail_sha256_v1",
  "fileSizeBytes": 3981240,
  "headSampleBytes": 65536,
  "tailSampleBytes": 65536,
  "digestHex": "a4f9c2...64hex",
  "fullSha256Hex": null,
  "perceptualHashHex": "8f3c21a0b74e9d12",
  "perceptualHashAlgo": "dhash64_v1"
}
```
- `algorithm` enum: `partial_head_tail_sha256_v1`, `sha256_full_v1`, `metadata_only_v1`.
- For files `<= headSampleBytes + tailSampleBytes` (`<= 131,072` bytes), `partial_head_tail_sha256_v1` hashes the entire file — still only promote to `fullSha256Hex` when computed explicitly as `sha256_full_v1`.
- Exact duplicate classification requires **equal `fileSizeBytes` AND equal non-null `fullSha256Hex`**.

### 2.2 `ContentSource`
```json
{
  "sourceId": "src_android_saf_01",
  "platform": "android",
  "type": "document_folder",
  "displayName": "University Notes",
  "accessState": "granted",
  "enabled": true,
  "itemCount": 412,
  "lastCompletedEpochMs": 1798680000000,
  "excludedRelativePaths": [".git", "node_modules", ".thumbnails"]
}
```
- `platform`: `android` | `windows`
- `type`: `photos` | `videos` | `audio` | `document_folder` | `downloads` | `archives` | `apps` | `settings` | `contacts` | `calendar` | `snippets`
- `accessState`: `granted` | `partial` | `denied` | `revoked` | `missing` | `disabled`

### 2.3 `IndexedItem`
```json
{
  "itemId": "itm_01j8x2k9...",
  "sourceId": "src_android_saf_01",
  "originPlatform": "android",
  "kind": "pdf",
  "title": "Operating_Systems_Lecture_04.pdf",
  "displayPath": "University Notes/CS301/Operating_Systems_Lecture_04.pdf",
  "mimeType": "application/pdf",
  "extension": "pdf",
  "sizeBytes": 1248512,
  "createdEpochMs": 1796000000000,
  "modifiedEpochMs": 1796100000000,
  "indexedEpochMs": 1798680005000,
  "fingerprint": { "...ContentFingerprint..." },
  "tierCompleted": 2,
  "availability": "available",
  "isPinned": false,
  "metadata": {
    "pageCount": "48",
    "widthPx": null,
    "heightPx": null,
    "durationMs": null
  }
}
```
- `kind`: `image` | `screenshot` | `video` | `audio` | `pdf` | `office_doc` | `text` | `code` | `archive` | `app` | `setting` | `contact` | `calendar_event` | `snippet` | `other`
- `availability`: `available` | `missing` | `moved` | `permission_revoked` | `password_protected` | `corrupt` | `unsupported`
- **Privacy rule:** Raw `content://` URIs, Windows drive letters containing usernames, or full secret payloads MUST NOT be broadcast across devices unless explicitly shared.

### 2.4 `SearchQuery` & `SearchFilter`
```json
{
  "contractVersion": "1.0.0",
  "queryId": "q_918273",
  "rawQuery": "tax pdf last month over 1 mb",
  "residualTerms": ["tax"],
  "exactPhrases": [],
  "scope": "all",
  "rankingProfile": "balanced",
  "filters": [
    { "id": "f1", "type": "kind", "operator": "in", "values": ["pdf"], "label": "PDF", "source": "parsed" },
    { "id": "f2", "type": "date_range", "operator": "between", "values": ["2026-11-01", "2026-11-30"], "label": "Last month", "source": "parsed" },
    { "id": "f3", "type": "size_bytes", "operator": "gte", "values": ["1048576"], "label": "Over 1 MB", "source": "parsed" }
  ],
  "limit": 50,
  "offset": 0,
  "includeSemantic": true
}
```
- `rankingProfile`: `balanced` | `exact_first` | `semantic_emphasis`
- `filter.type`: `kind` | `scope` | `date_range` | `size_bytes` | `source_id` | `folder_prefix` | `duration_ms` | `has_text` | `has_barcode` | `match_mode` | `duplicate_class` | `has_sensitive_flag` | `visual_similarity`
- `filter.source`: `parsed` | `user_chip` | `sheet` (so dismissing one parsed chip leaves the rest of the query intact).

### 2.5 `MatchEvidence` & `SearchResult`
```json
{
  "item": { "...IndexedItem..." },
  "rank": 1,
  "rrfScore": 0.0412,
  "scoreBreakdown": {
    "layer1Metadata": 0.0164,
    "layer2Fts5": 0.0161,
    "layer3Semantic": 0.0087,
    "exactSafeguardApplied": false
  },
  "snippet": {
    "text": "...total operating tax due for November...",
    "matchedRanges": [{ "start": 16, "end": 19 }]
  },
  "evidences": [
    {
      "type": "pdf_page",
      "label": "PDF · Page 4",
      "pageNumber": 4,
      "lineNumber": null,
      "timestampMs": null,
      "archiveEntryPath": null,
      "normalizedBoxes": []
    }
  ],
  "entities": []
}
```
- `evidence.type` taxonomy:
  `filename`, `path`, `app_name`, `settings_shortcut`, `ocr_text`, `screenshot_text`, `pdf_page`, `doc_section`, `code_line`, `archive_entry`, `qr_payload`, `speech_timestamp`, `video_keyframe`, `visual_similarity`, `semantic_text`, `exact_copy`, `resized_copy`, `entity_hit`, `saved_snippet`.
- `normalizedBoxes`: array of `{ "x": 0.12, "y": 0.44, "w": 0.31, "h": 0.05 }` in **unrotated display-upright `[0, 1]` coordinates** so highlights survive rotation, zoom, and multi-device preview rendering.

### 2.6 `EntityHit`
```json
{
  "entityId": "ent_01...",
  "itemId": "itm_01...",
  "category": "api_key_like",
  "maskedPreview": "sk-••••••9f2a",
  "isSensitive": true,
  "locationLabel": "Screenshot · Line 4",
  "detectorRuleId": "rule_secret_prefix_v1",
  "confidenceNote": "Pattern match — verify before acting",
  "isDismissedFalsePositive": false
}
```
- `category`: `email` | `phone` | `url` | `localhost_url` | `ip_address` | `date` | `currency` | `hex_color` | `qr_payload` | `reference_id` | `api_key_like` | `token_like` | `jwt_like` | `password_label` | `card_like` | `personal_id_like` | `custom_pattern`.
- **Never** transmit unmasked sensitive values in cross-device payloads by default.

### 2.7 `Collection` & `IndexStatus`
```json
{
  "collectionId": "col_receipts",
  "title": "Receipts & invoices",
  "detectionMethod": "ocr_keyword_and_currency_v1",
  "itemCount": 48,
  "totalBytes": 92481200,
  "isUserCreated": false
}
```
```json
{
  "state": "indexing",
  "activeTier": 2,
  "activeStageLabel": "Checking PDF pages",
  "indexedItemCount": 3482,
  "skippedItemCount": 4,
  "pauseReason": null,
  "lastCompletedEpochMs": 1798679000000,
  "isTotalKnown": false
}
```
- `IndexStatus.state`: `idle` | `indexing` | `paused` | `error` | `migrating`.
- `isTotalKnown = false` instructs both Android and Windows UIs to render **indeterminate** progress with real counts (no fake percentages).

---

## 3. Shared Ranking, Tie-Breaking & Filter Grammar

- **RRF formula:** `k = 60`, weights defined by `rankingProfile`:
  - `balanced`: `L1=1.2, L2=1.0, L3=0.7`
  - `exact_first`: `L1=1.8, L2=1.1, L3=0.25`
  - `semantic_emphasis`: `L1=0.9, L2=0.8, L3=1.3`
- **Deterministic tie-breakers:** (1) `exactSafeguardApplied == true`, (2) `modifiedEpochMs DESC`, (3) `title.lowercase().length ASC`, (4) `itemId ASC`.
- **Portable filter grammar (human + optional power syntax):**
  - Quoted exact phrase: `"error 404"`
  - Size expressions: `over 500 mb`, `under 100 kb`, `>5mb`, `<2gb` (binary MiB = `1,048,576` bytes; clarify unit in chip label)
  - Date expressions: `today`, `yesterday`, `last 7 days`, `last month`, `this month`, `this year`, `YYYY-MM-DD`, `YYYY`
  - Type tokens: `pdf`, `screenshot(s)`, `photo(s)`, `image(s)`, `video(s)`, `audio`, `voice`, `code`, `zip`/`archive(s)`, `doc(s)`, `app(s)`, `setting(s)`, `duplicate(s)`, `receipt(s)`, `qr`
  - Unrecognized tokens ALWAYS remain in `residualTerms` — never silently discarded.

---

## 4. Future Encrypted Local-Network Search Considerations (Not Implemented Yet)

When Windows Companion (.NET 8) launches in a future phase:
- **Zero cloud relay:** Discovery strictly on LAN via mDNS (`_omnisense._tcp.local`).
- **Mutual authenticated encryption:** Explicit QR-code/PIN pairing exchanging Ed25519 identity keys; transport encrypted with TLS 1.3 (mutual cert pinning) or Noise_IK.
- **Query-only default:** Devices share compact `SearchQuery` / `SearchResult` DTOs (metadata + masked snippet + evidence), **never** mirroring entire file libraries or transferring raw files without explicit per-item user approval.
- **Explicit kill switch & pairing revocation** on both platforms.
- **Schema parity test:** A shared JSON golden-fixture suite in `/docs/fixtures/` will be validated by both Kotlin (`kotlinx.serialization`) and C# `.NET 8` (`System.Text.Json`) unit tests once Phase 1 scaffolds `:core:domain`.
