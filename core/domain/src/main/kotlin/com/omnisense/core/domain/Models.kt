package com.omnisense.core.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val CONTRACT_VERSION = "1.0.0"

@Serializable
enum class PlatformType {
    @SerialName("android") ANDROID,
    @SerialName("windows") WINDOWS,
}

@Serializable
enum class ContentSourceType {
    @SerialName("photos") PHOTOS,
    @SerialName("videos") VIDEOS,
    @SerialName("audio") AUDIO,
    @SerialName("document_folder") DOCUMENT_FOLDER,
    @SerialName("downloads") DOWNLOADS,
    @SerialName("archives") ARCHIVES,
    @SerialName("apps") APPS,
    @SerialName("settings") SETTINGS,
    @SerialName("contacts") CONTACTS,
    @SerialName("calendar") CALENDAR,
    @SerialName("snippets") SNIPPETS,
}

@Serializable
enum class AccessState {
    @SerialName("granted") GRANTED,
    @SerialName("partial") PARTIAL,
    @SerialName("denied") DENIED,
    @SerialName("revoked") REVOKED,
    @SerialName("missing") MISSING,
    @SerialName("disabled") DISABLED,
}

@Serializable
enum class ItemKind {
    @SerialName("image") IMAGE,
    @SerialName("screenshot") SCREENSHOT,
    @SerialName("video") VIDEO,
    @SerialName("audio") AUDIO,
    @SerialName("pdf") PDF,
    @SerialName("office_doc") OFFICE_DOC,
    @SerialName("text") TEXT,
    @SerialName("code") CODE,
    @SerialName("archive") ARCHIVE,
    @SerialName("app") APP,
    @SerialName("setting") SETTING,
    @SerialName("contact") CONTACT,
    @SerialName("calendar_event") CALENDAR_EVENT,
    @SerialName("snippet") SNIPPET,
    @SerialName("other") OTHER,
}

@Serializable
enum class ItemAvailability {
    @SerialName("available") AVAILABLE,
    @SerialName("missing") MISSING,
    @SerialName("moved") MOVED,
    @SerialName("permission_revoked") PERMISSION_REVOKED,
    @SerialName("password_protected") PASSWORD_PROTECTED,
    @SerialName("corrupt") CORRUPT,
    @SerialName("unsupported") UNSUPPORTED,
}

@Serializable
enum class FingerprintAlgorithm {
    @SerialName("partial_head_tail_sha256_v1") PARTIAL_HEAD_TAIL_SHA256_V1,
    @SerialName("sha256_full_v1") SHA256_FULL_V1,
    @SerialName("metadata_only_v1") METADATA_ONLY_V1,
}

@Serializable
data class ContentFingerprint(
    val contractVersion: String = CONTRACT_VERSION,
    val algorithm: FingerprintAlgorithm = FingerprintAlgorithm.METADATA_ONLY_V1,
    val fileSizeBytes: Long = 0L,
    val headSampleBytes: Int = 65_536,
    val tailSampleBytes: Int = 65_536,
    val digestHex: String? = null,
    val fullSha256Hex: String? = null,
    val perceptualHashHex: String? = null,
    val perceptualHashAlgo: String? = null,
)

@Serializable
data class ContentSource(
    val sourceId: String,
    val platform: PlatformType = PlatformType.ANDROID,
    val type: ContentSourceType,
    val displayName: String,
    val accessState: AccessState,
    val enabled: Boolean,
    val itemCount: Int = 0,
    val lastCompletedEpochMs: Long? = null,
    val excludedRelativePaths: List<String> = emptyList(),
    /** Platform-local handle (e.g., persisted SAF tree URI). Never broadcast cross-device. */
    val localHandle: String? = null,
)

@Serializable
data class IndexedItem(
    val itemId: String,
    val sourceId: String,
    val originPlatform: PlatformType = PlatformType.ANDROID,
    val kind: ItemKind,
    val title: String,
    val displayPath: String,
    val mimeType: String? = null,
    val extension: String? = null,
    val sizeBytes: Long = 0L,
    val createdEpochMs: Long = 0L,
    val modifiedEpochMs: Long = 0L,
    val indexedEpochMs: Long = 0L,
    val fingerprint: ContentFingerprint = ContentFingerprint(),
    val tierCompleted: Int = 0,
    val availability: ItemAvailability = ItemAvailability.AVAILABLE,
    val isPinned: Boolean = false,
    /** Platform-local URI / packageName / settings action. Never broadcast cross-device. */
    val localUri: String? = null,
    val metadata: Map<String, String?> = emptyMap(),
)

@Serializable
enum class SearchScope(val displayLabel: String) {
    @SerialName("all") ALL("All"),
    @SerialName("photos") PHOTOS("Photos"),
    @SerialName("documents") DOCUMENTS("Documents"),
    @SerialName("videos") VIDEOS("Videos"),
    @SerialName("audio") AUDIO("Audio"),
    @SerialName("apps") APPS("Apps"),
    @SerialName("settings") SETTINGS("Settings"),
    @SerialName("archives") ARCHIVES("Archives"),
}

@Serializable
enum class RankingProfile(val displayLabel: String, val description: String, val wL1: Double, val wL2: Double, val wL3: Double) {
    @SerialName("balanced") BALANCED("Balanced", "Mixes exact matches with relevant results.", 1.2, 1.0, 0.7),
    @SerialName("exact_first") EXACT_FIRST("Exact first", "Prioritizes direct keyword and filename matches.", 1.8, 1.1, 0.25),
    @SerialName("semantic_emphasis") SEMANTIC_EMPHASIS("Broader discovery", "Surfaces more meaning-based photo and note matches.", 0.9, 0.8, 1.3),
}

@Serializable
enum class FilterType {
    @SerialName("kind") KIND,
    @SerialName("scope") SCOPE,
    @SerialName("date_range") DATE_RANGE,
    @SerialName("size_bytes") SIZE_BYTES,
    @SerialName("source_id") SOURCE_ID,
    @SerialName("folder_prefix") FOLDER_PREFIX,
    @SerialName("duration_ms") DURATION_MS,
    @SerialName("has_text") HAS_TEXT,
    @SerialName("has_barcode") HAS_BARCODE,
    @SerialName("match_mode") MATCH_MODE,
    @SerialName("duplicate_class") DUPLICATE_CLASS,
    @SerialName("has_sensitive_flag") HAS_SENSITIVE_FLAG,
    @SerialName("is_blurry") IS_BLURRY,
}

@Serializable
enum class FilterOperator {
    @SerialName("in") IN,
    @SerialName("between") BETWEEN,
    @SerialName("gte") GTE,
    @SerialName("lte") LTE,
    @SerialName("eq") EQ,
}

@Serializable
enum class FilterSource {
    @SerialName("parsed") PARSED,
    @SerialName("user_chip") USER_CHIP,
    @SerialName("sheet") SHEET,
}

@Serializable
data class SearchFilter(
    val id: String,
    val type: FilterType,
    val operator: FilterOperator,
    val values: List<String>,
    val label: String,
    val source: FilterSource = FilterSource.USER_CHIP,
)

@Serializable
data class SearchQuery(
    val contractVersion: String = CONTRACT_VERSION,
    val queryId: String,
    val rawQuery: String,
    val residualTerms: List<String> = emptyList(),
    val exactPhrases: List<String> = emptyList(),
    val scope: SearchScope = SearchScope.ALL,
    val rankingProfile: RankingProfile = RankingProfile.BALANCED,
    val filters: List<SearchFilter> = emptyList(),
    val limit: Int = 60,
    val offset: Int = 0,
    val includeSemantic: Boolean = true,
)

@Serializable
enum class EvidenceType {
    @SerialName("filename") FILENAME,
    @SerialName("path") PATH,
    @SerialName("app_name") APP_NAME,
    @SerialName("settings_shortcut") SETTINGS_SHORTCUT,
    @SerialName("ocr_text") OCR_TEXT,
    @SerialName("screenshot_text") SCREENSHOT_TEXT,
    @SerialName("pdf_page") PDF_PAGE,
    @SerialName("doc_section") DOC_SECTION,
    @SerialName("code_line") CODE_LINE,
    @SerialName("archive_entry") ARCHIVE_ENTRY,
    @SerialName("qr_payload") QR_PAYLOAD,
    @SerialName("speech_timestamp") SPEECH_TIMESTAMP,
    @SerialName("video_keyframe") VIDEO_KEYFRAME,
    @SerialName("visual_similarity") VISUAL_SIMILARITY,
    @SerialName("semantic_text") SEMANTIC_TEXT,
    @SerialName("exact_copy") EXACT_COPY,
    @SerialName("resized_copy") RESIZED_COPY,
    @SerialName("entity_hit") ENTITY_HIT,
    @SerialName("saved_snippet") SAVED_SNIPPET,
}

@Serializable
data class NormalizedBox(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

@Serializable
data class MatchEvidence(
    val type: EvidenceType,
    val label: String,
    val pageNumber: Int? = null,
    val lineNumber: Int? = null,
    val timestampMs: Long? = null,
    val archiveEntryPath: String? = null,
    val normalizedBoxes: List<NormalizedBox> = emptyList(),
)

@Serializable
data class TextRange(val start: Int, val end: Int)

@Serializable
data class MatchSnippet(
    val text: String,
    val matchedRanges: List<TextRange> = emptyList(),
)

@Serializable
data class ScoreBreakdown(
    val layer1Metadata: Double = 0.0,
    val layer2Fts5: Double = 0.0,
    val layer3Semantic: Double = 0.0,
    val exactSafeguardApplied: Boolean = false,
)

@Serializable
enum class EntityCategory {
    @SerialName("email") EMAIL,
    @SerialName("phone") PHONE,
    @SerialName("url") URL,
    @SerialName("localhost_url") LOCALHOST_URL,
    @SerialName("ip_address") IP_ADDRESS,
    @SerialName("date") DATE,
    @SerialName("currency") CURRENCY,
    @SerialName("hex_color") HEX_COLOR,
    @SerialName("qr_payload") QR_PAYLOAD,
    @SerialName("reference_id") REFERENCE_ID,
    @SerialName("api_key_like") API_KEY_LIKE,
    @SerialName("token_like") TOKEN_LIKE,
    @SerialName("jwt_like") JWT_LIKE,
    @SerialName("password_label") PASSWORD_LABEL,
    @SerialName("card_like") CARD_LIKE,
    @SerialName("personal_id_like") PERSONAL_ID_LIKE,
    @SerialName("custom_pattern") CUSTOM_PATTERN,
}

@Serializable
data class EntityHit(
    val entityId: String,
    val itemId: String,
    val category: EntityCategory,
    val maskedPreview: String,
    val isSensitive: Boolean,
    val locationLabel: String,
    val detectorRuleId: String,
    val confidenceNote: String = "Pattern match — verify before acting",
    val isDismissedFalsePositive: Boolean = false,
)

@Serializable
data class SearchResult(
    val item: IndexedItem,
    val rank: Int,
    val rrfScore: Double,
    val scoreBreakdown: ScoreBreakdown,
    val snippet: MatchSnippet? = null,
    val evidences: List<MatchEvidence> = emptyList(),
    val entities: List<EntityHit> = emptyList(),
)

@Serializable
enum class IndexRunState {
    @SerialName("idle") IDLE,
    @SerialName("indexing") INDEXING,
    @SerialName("paused") PAUSED,
    @SerialName("error") ERROR,
    @SerialName("migrating") MIGRATING,
}

@Serializable
data class IndexStatus(
    val state: IndexRunState = IndexRunState.IDLE,
    val activeTier: Int = 0,
    val activeStageLabel: String = "Ready",
    val indexedItemCount: Int = 0,
    val skippedItemCount: Int = 0,
    val pauseReason: String? = null,
    val lastCompletedEpochMs: Long? = null,
    val isTotalKnown: Boolean = false,
)

@Serializable
data class StorageCategorySummary(
    val kind: ItemKind,
    val count: Int,
    val totalBytes: Long,
)

@Serializable
data class CollectionSummary(
    val collectionId: String,
    val title: String,
    val subtitle: String,
    val detectionMethod: String,
    val itemCount: Int,
    val totalBytes: Long = 0L,
    val isUserCreated: Boolean = false,
)

@Serializable
data class RecentSearch(
    val query: String,
    val lastUsedEpochMs: Long,
)

@Serializable
data class SavedSnippet(
    val savedId: String,
    val itemId: String?,
    val sourceTitle: String,
    val excerpt: String,
    val evidenceLabel: String,
    val savedEpochMs: Long,
    val isSourceLive: Boolean,
)

@Serializable
data class SkippedItem(
    val itemKey: String,
    val displayName: String,
    val sourceId: String,
    val reason: String,
    val retryCount: Int,
    val lastAttemptEpochMs: Long,
)

@Serializable
data class OcrBlock(
    val blockId: String,
    val text: String,
    val normalizedBox: NormalizedBox,
)

@Serializable
data class DocumentPageContent(
    val pageNumber: Int,
    val text: String,
)

data class PeekPayload(
    val item: IndexedItem,
    val ocrBlocks: List<OcrBlock> = emptyList(),
    val fullOcrText: String? = null,
    val pages: List<DocumentPageContent> = emptyList(),
    val textContent: String? = null,
    val qrPayloads: List<String> = emptyList(),
    val archiveEntries: List<ArchiveEntry> = emptyList(),
    val sensitiveEntities: List<EntityHit> = emptyList(),
    val isTruncated: Boolean = false,
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class AccentPreset(val label: String, val darkHex: Long, val lightHex: Long) {
    OPTICAL_TEAL("Mint", 0xFF72E5D0, 0xFF0D7366),
    COOL_BLUE("Ocean", 0xFF7BB6FA, 0xFF1D56B8),
    SOFT_VIOLET("Lavender", 0xFFBBA3FA, 0xFF643EC4),
    ROSE("Rose", 0xFFF29EB8, 0xFFA83259),
    AMBER("Amber", 0xFFF2C068, 0xFF8C5A08),
    CORAL("Coral", 0xFFF49A82, 0xFFB2442D),
    LIME("Lime", 0xFFAEE07A, 0xFF4A7418),
    MONOCHROME("Graphite", 0xFFD4DCE6, 0xFF2A3340),
}

enum class ResultDensity(val label: String) {
    COMFORTABLE("Comfortable"),
    COMPACT("Compact"),
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.OPTICAL_TEAL,
    val customAccentArgb: Long? = null,
    val useDynamicColor: Boolean = false,
    val density: ResultDensity = ResultDensity.COMFORTABLE,
    val mediaGridMode: Boolean = false,
    val reduceMotion: Boolean = false,
    val rankingProfile: RankingProfile = RankingProfile.BALANCED,
    val searchHistoryEnabled: Boolean = true,
    val defaultScope: SearchScope = SearchScope.ALL,
    val chargingOnlyDeepIndex: Boolean = true,
    val biometricLockAudit: Boolean = false,
)

sealed interface OmniUiState<out T> {
    data object Initial : OmniUiState<Nothing>
    data class Loading(val stageLabel: String? = null) : OmniUiState<Nothing>
    data class PartialContent<T>(val data: T, val bannerText: String? = null) : OmniUiState<T>
    data class Content<T>(val data: T) : OmniUiState<T>
    data class Empty(val title: String, val message: String) : OmniUiState<Nothing>
    data class Error(val title: String, val message: String) : OmniUiState<Nothing>
    data class PermissionRequired(val source: ContentSourceType, val isPartial: Boolean = false) : OmniUiState<Nothing>
    data class Paused(val reason: String) : OmniUiState<Nothing>
    data class Unavailable(val reason: String) : OmniUiState<Nothing>
    data class Refreshing<T>(val data: T) : OmniUiState<T>
}
