package com.omnisense.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

data class FtsChunkHit(
    val rowId: Long,
    val itemId: String,
    val evidenceType: String,
    val evidenceLabel: String,
    val pageNumber: Int?,
    val lineNumber: Int?,
    val timestampMs: Long?,
    val body: String,
    val boxesJson: String,
    val rankScore: Double,
)

data class KindStorageRow(
    val kind: String,
    val count: Int,
    val totalBytes: Long,
)

@Dao
interface OmniSenseDao {

    // Sources
    @Query("SELECT * FROM sources ORDER BY displayName ASC")
    fun observeSources(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources")
    suspend fun getAllSources(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE sourceId = :sourceId LIMIT 1")
    suspend fun getSource(sourceId: String): SourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: SourceEntity)

    @Query("UPDATE sources SET enabled = :enabled WHERE sourceId = :sourceId")
    suspend fun setSourceEnabled(sourceId: String, enabled: Boolean)

    @Query("UPDATE sources SET itemCount = (SELECT COUNT(*) FROM items WHERE items.sourceId = sources.sourceId), lastCompletedEpochMs = :completedMs WHERE sourceId = :sourceId")
    suspend fun refreshSourceStats(sourceId: String, completedMs: Long)

    @Query("DELETE FROM sources WHERE sourceId = :sourceId")
    suspend fun deleteSource(sourceId: String)

    // Items
    @Query("SELECT COUNT(*) FROM items")
    fun observeItemCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM items")
    suspend fun getItemCount(): Int

    @Query("SELECT * FROM items")
    suspend fun getAllItems(): List<ItemEntity>

    @Query("SELECT * FROM items WHERE itemId = :itemId LIMIT 1")
    suspend fun getItemById(itemId: String): ItemEntity?

    @Query("SELECT * FROM items WHERE sourceId = :sourceId")
    suspend fun getItemsForSource(sourceId: String): List<ItemEntity>

    @Query("SELECT * FROM items WHERE kind IN (:kinds) AND tierCompleted < :targetTier ORDER BY modifiedEpochMs DESC LIMIT :limit")
    suspend fun getItemsNeedingTier(kinds: List<String>, targetTier: Int, limit: Int): List<ItemEntity>

    @Query("SELECT * FROM items WHERE isPinned = 1 ORDER BY modifiedEpochMs DESC")
    fun observePinnedItems(): Flow<List<ItemEntity>>

    @Query("UPDATE items SET isPinned = :pinned WHERE itemId = :itemId")
    suspend fun setItemPinned(itemId: String, pinned: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<ItemEntity>)

    @Query("UPDATE items SET tierCompleted = :tier, hasText = :hasText, hasBarcode = :hasBarcode, hasSensitiveFlag = :hasSensitive WHERE itemId = :itemId")
    suspend fun updateItemTierFlags(itemId: String, tier: Int, hasText: Boolean, hasBarcode: Boolean, hasSensitive: Boolean)

    @Query("DELETE FROM items WHERE itemId = :itemId")
    suspend fun deleteItem(itemId: String)

    @Query("DELETE FROM items WHERE sourceId = :sourceId")
    suspend fun deleteItemsBySource(sourceId: String)

    @Query("SELECT kind, COUNT(*) AS count, COALESCE(SUM(sizeBytes), 0) AS totalBytes FROM items GROUP BY kind")
    fun observeStorageBreakdown(): Flow<List<KindStorageRow>>

    @Query("SELECT COUNT(*) FROM items WHERE kind = 'SCREENSHOT' AND hasText = 1")
    fun observeScreenshotsWithTextCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM items WHERE hasBarcode = 1")
    fun observeBarcodeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM items WHERE hasSensitiveFlag = 1")
    fun observeSensitiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM items WHERE sizeBytes >= :minBytes")
    fun observeLargeFilesCount(minBytes: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM items WHERE kind = 'PDF'")
    fun observePdfCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM items WHERE indexedEpochMs >= :sinceMs")
    fun observeRecentIndexedCount(sinceMs: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM items WHERE isBlurry = 1")
    fun observeBlurryCount(): Flow<Int>

    @Query("SELECT * FROM items")
    fun observeAllItems(): Flow<List<ItemEntity>>

    @Query("UPDATE items SET fpAlgorithm = :fpAlgo, fpFullSha256Hex = :fullSha WHERE itemId = :itemId")
    suspend fun updateItemFullSha(itemId: String, fpAlgo: String, fullSha: String)

    @Query("UPDATE items SET fpPerceptualHashHex = :dHashHex, fpPerceptualHashAlgo = :algo, blurScore = :blurScore, isBlurry = :isBlurry, tierCompleted = :tier WHERE itemId = :itemId")
    suspend fun updateItemVisualMetrics(itemId: String, dHashHex: String, algo: String, blurScore: Double, isBlurry: Boolean, tier: Int)

    // Entity hits (masked sensitive findings)
    @Query("SELECT * FROM entity_hits WHERE isSensitive = 1 AND isDismissedFalsePositive = 0")
    fun observeActiveSensitiveEntities(): Flow<List<EntityHitEntity>>

    @Query("SELECT * FROM entity_hits WHERE itemId = :itemId AND isDismissedFalsePositive = 0")
    suspend fun getEntitiesForItem(itemId: String): List<EntityHitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntities(entities: List<EntityHitEntity>)

    @Query("DELETE FROM entity_hits WHERE itemId = :itemId")
    suspend fun deleteEntitiesForItem(itemId: String)

    @Query("DELETE FROM entity_hits")
    suspend fun clearAllEntities()

    @Query("UPDATE entity_hits SET isDismissedFalsePositive = 1 WHERE entityId = :entityId")
    suspend fun dismissEntity(entityId: String)

    @Query("UPDATE entity_hits SET isDismissedFalsePositive = 0 WHERE entityId = :entityId")
    suspend fun restoreEntity(entityId: String)

    // Phase 3: INT8 Embeddings & Installed Model Packs
    @Query("SELECT * FROM item_embeddings WHERE packId = :packId")
    suspend fun getEmbeddingsForPack(packId: String): List<ItemEmbeddingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmbedding(entry: ItemEmbeddingEntity)

    @Query("DELETE FROM item_embeddings WHERE packId = :packId")
    suspend fun clearEmbeddingsForPack(packId: String)

    @Query("DELETE FROM item_embeddings")
    suspend fun clearAllEmbeddings()

    @Query("SELECT * FROM installed_models")
    fun observeInstalledModels(): Flow<List<InstalledModelEntity>>

    @Query("SELECT * FROM installed_models WHERE packId = :packId LIMIT 1")
    suspend fun getInstalledModel(packId: String): InstalledModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstalledModel(entry: InstalledModelEntity)

    @Query("DELETE FROM installed_models WHERE packId = :packId")
    suspend fun deleteInstalledModel(packId: String)

    // Chunks + FTS5
    @Query("SELECT rowId FROM content_chunks WHERE itemId = :itemId")
    suspend fun getChunkRowIdsForItem(itemId: String): List<Long>

    @Query("SELECT rowId FROM content_chunks WHERE sourceId = :sourceId")
    suspend fun getChunkRowIdsForSource(sourceId: String): List<Long>

    @Query("SELECT * FROM content_chunks WHERE itemId = :itemId ORDER BY pageNumber ASC, lineNumber ASC, rowId ASC")
    suspend fun getChunksForItem(itemId: String): List<ContentChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunk(chunk: ContentChunkEntity): Long

    @Query("DELETE FROM content_chunks WHERE itemId = :itemId")
    suspend fun deleteChunksForItem(itemId: String)

    @Query("DELETE FROM content_chunks WHERE sourceId = :sourceId")
    suspend fun deleteChunksForSource(sourceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFts(entry: ContentFtsEntity)

    @Query("DELETE FROM content_fts WHERE rowid IN (:rowIds)")
    suspend fun deleteFtsRows(rowIds: List<Long>)

    @Query("DELETE FROM content_fts")
    suspend fun clearAllFts()

    @Query("DELETE FROM content_chunks")
    suspend fun clearAllChunks()

    @Query("DELETE FROM items")
    suspend fun clearAllItems()

    @Query(
        """
        SELECT c.rowId, c.itemId, c.evidenceType, c.evidenceLabel, c.pageNumber, c.lineNumber, c.timestampMs, c.body, c.boxesJson,
               bm25(content_fts, 2.0, 1.0) AS rankScore
        FROM content_fts
        INNER JOIN content_chunks c ON c.rowId = content_fts.rowid
        WHERE content_fts MATCH :ftsQuery
        ORDER BY rankScore ASC
        LIMIT :limit
        """
    )
    suspend fun searchFts(ftsQuery: String, limit: Int): List<FtsChunkHit>

    @Query("SELECT COUNT(DISTINCT c.itemId) FROM content_fts INNER JOIN content_chunks c ON c.rowId = content_fts.rowid WHERE content_fts MATCH :ftsQuery")
    fun observeFtsItemCount(ftsQuery: String): Flow<Int>

    // Recent searches
    @Query("SELECT * FROM recent_searches ORDER BY lastUsedEpochMs DESC LIMIT 12")
    fun observeRecentSearches(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentSearch(entry: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun deleteRecentSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearRecentSearches()

    // Saved snippets
    @Query("SELECT * FROM saved_snippets ORDER BY savedEpochMs DESC")
    fun observeSavedSnippets(): Flow<List<SavedSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedSnippet(snippet: SavedSnippetEntity)

    @Query("DELETE FROM saved_snippets WHERE savedId = :savedId")
    suspend fun deleteSavedSnippet(savedId: String)

    // Skipped items
    @Query("SELECT * FROM skipped_items ORDER BY lastAttemptEpochMs DESC")
    fun observeSkippedItems(): Flow<List<SkippedItemEntity>>

    @Query("SELECT COUNT(*) FROM skipped_items")
    fun observeSkippedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkippedItem(item: SkippedItemEntity)

    @Query("DELETE FROM skipped_items")
    suspend fun clearSkippedItems()

    // Index state
    @Query("SELECT * FROM index_state WHERE `key` = 'global' LIMIT 1")
    fun observeIndexState(): Flow<IndexStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIndexState(state: IndexStateEntity)
}
