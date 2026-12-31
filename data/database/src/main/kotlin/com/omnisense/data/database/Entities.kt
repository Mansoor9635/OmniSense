package com.omnisense.data.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Fts5
import androidx.room3.FtsOptions
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val sourceId: String,
    val type: String,
    val displayName: String,
    val accessState: String,
    val enabled: Boolean,
    val itemCount: Int,
    val lastCompletedEpochMs: Long?,
    val excludedPathsJson: String,
    val localHandle: String?,
)

@Entity(
    tableName = "items",
    indices = [
        Index(value = ["sourceId"]),
        Index(value = ["kind"]),
        Index(value = ["modifiedEpochMs"]),
        Index(value = ["isPinned"]),
        Index(value = ["sizeBytes"]),
    ],
)
data class ItemEntity(
    @PrimaryKey val itemId: String,
    val sourceId: String,
    val kind: String,
    val title: String,
    val titleLower: String,
    val displayPath: String,
    val mimeType: String?,
    val extension: String?,
    val sizeBytes: Long,
    val createdEpochMs: Long,
    val modifiedEpochMs: Long,
    val indexedEpochMs: Long,
    val fpAlgorithm: String,
    val fpDigestHex: String?,
    val fpFullSha256Hex: String?,
    val fpPerceptualHashHex: String? = null,
    val fpPerceptualHashAlgo: String? = null,
    val blurScore: Double? = null,
    val isBlurry: Boolean = false,
    val tierCompleted: Int,
    val availability: String,
    val isPinned: Boolean,
    val localUri: String?,
    val metadataJson: String,
    val hasText: Boolean,
    val hasBarcode: Boolean,
    val hasSensitiveFlag: Boolean,
)

@Entity(
    tableName = "content_chunks",
    indices = [
        Index(value = ["itemId"]),
    ],
)
data class ContentChunkEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val itemId: String,
    val sourceId: String,
    val evidenceType: String,
    val evidenceLabel: String,
    val pageNumber: Int?,
    val lineNumber: Int?,
    val timestampMs: Long?,
    val title: String,
    val body: String,
    val boxesJson: String,
)

@Fts5(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "content_fts")
data class ContentFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Long,
    val title: String,
    val body: String,
)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val lastUsedEpochMs: Long,
)

@Entity(tableName = "saved_snippets")
data class SavedSnippetEntity(
    @PrimaryKey val savedId: String,
    val itemId: String?,
    val sourceTitle: String,
    val excerpt: String,
    val evidenceLabel: String,
    val savedEpochMs: Long,
)

@Entity(tableName = "skipped_items")
data class SkippedItemEntity(
    @PrimaryKey val itemKey: String,
    val displayName: String,
    val sourceId: String,
    val reason: String,
    val retryCount: Int,
    val lastAttemptEpochMs: Long,
)

@Entity(tableName = "index_state")
data class IndexStateEntity(
    @PrimaryKey val key: String = "global",
    val state: String,
    val activeTier: Int,
    val activeStageLabel: String,
    val pauseReason: String?,
    val lastCompletedEpochMs: Long?,
)

/**
 * Persists detected structured/sensitive findings with MASKED preview ONLY.
 * Raw secret payloads are never written to SQLite.
 */
@Entity(
    tableName = "entity_hits",
    indices = [
        Index(value = ["itemId"]),
        Index(value = ["category"]),
    ],
)
data class EntityHitEntity(
    @PrimaryKey val entityId: String,
    val itemId: String,
    val category: String,
    val maskedPreview: String,
    val isSensitive: Boolean,
    val locationLabel: String,
    val detectorRuleId: String,
    val confidenceNote: String,
    val isDismissedFalsePositive: Boolean,
)

@Entity(
    tableName = "item_embeddings",
    primaryKeys = ["itemId", "packId"],
    indices = [
        Index(value = ["packId"]),
    ],
)
data class ItemEmbeddingEntity(
    val itemId: String,
    val packId: String,
    val dim: Int,
    val vectorInt8: ByteArray,
    val scale: Float,
    val createdEpochMs: Long,
) {
    override fun equals(other: Any?): Boolean =
        other is ItemEmbeddingEntity && itemId == other.itemId && packId == other.packId && vectorInt8.contentEquals(other.vectorInt8)
    override fun hashCode(): Int = 31 * (31 * itemId.hashCode() + packId.hashCode()) + vectorInt8.contentHashCode()
}

@Entity(tableName = "installed_models")
data class InstalledModelEntity(
    @PrimaryKey val packId: String,
    val state: String,
    val localPath: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val installedEpochMs: Long,
)
