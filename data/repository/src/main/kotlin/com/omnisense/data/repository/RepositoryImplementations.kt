package com.omnisense.data.repository

import android.content.Context
import android.net.Uri
import com.omnisense.core.domain.AccessState
import com.omnisense.core.domain.CollectionSummary
import com.omnisense.core.domain.ContentFingerprint
import com.omnisense.core.domain.ContentSource
import com.omnisense.core.domain.ContentSourceType
import com.omnisense.core.domain.DocumentPageContent
import com.omnisense.core.domain.DuplicateClassifier
import com.omnisense.core.domain.EntityCategory
import com.omnisense.core.domain.EntityHit
import com.omnisense.core.domain.EvidenceType
import com.omnisense.core.domain.FilterOperator
import com.omnisense.core.domain.FilterType
import com.omnisense.core.domain.FingerprintAlgorithm
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.IndexRunState
import com.omnisense.core.domain.IndexStatus
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.domain.ItemAvailability
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.MatchEvidence
import com.omnisense.core.domain.MatchSnippet
import com.omnisense.core.domain.MetadataMatcher
import com.omnisense.core.domain.OcrBlock
import com.omnisense.core.domain.PeekPayload
import com.omnisense.core.domain.QuantizedVectorMath
import com.omnisense.core.domain.RecentSearch
import com.omnisense.core.domain.RrfRanker
import com.omnisense.core.domain.SavedRepository
import com.omnisense.core.domain.SavedSnippet
import com.omnisense.core.domain.SearchEmission
import com.omnisense.core.domain.SearchFilter
import com.omnisense.core.domain.SearchQuery
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.SearchScope
import com.omnisense.core.domain.SkippedItem
import com.omnisense.core.domain.StorageCategorySummary
import com.omnisense.core.domain.TextRange
import com.omnisense.core.index.IndexChunkRecord
import com.omnisense.core.index.IndexPersistence
import com.omnisense.core.index.TierIndexer
import com.omnisense.core.media.DocumentTextExtractor
import com.omnisense.core.media.Phase2MediaTools
import com.omnisense.core.ml.SemanticEmbeddingEngine
import com.omnisense.core.permissions.PermissionChecker
import com.omnisense.data.database.ContentChunkEntity
import com.omnisense.data.database.ContentFtsEntity
import com.omnisense.data.database.EntityHitEntity
import com.omnisense.data.database.FtsQuerySanitizer
import com.omnisense.data.database.IndexStateEntity
import com.omnisense.data.database.ItemEntity
import com.omnisense.data.database.OmniSenseDao
import com.omnisense.data.database.RecentSearchEntity
import com.omnisense.data.database.SavedSnippetEntity
import com.omnisense.data.database.SkippedItemEntity
import com.omnisense.data.database.SourceEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val repoJson = Json { ignoreUnknownKeys = true }

internal fun SourceEntity.toDomain(): ContentSource = ContentSource(
    sourceId = sourceId,
    type = runCatching { ContentSourceType.valueOf(type) }.getOrDefault(ContentSourceType.DOCUMENT_FOLDER),
    displayName = displayName,
    accessState = runCatching { AccessState.valueOf(accessState) }.getOrDefault(AccessState.DENIED),
    enabled = enabled,
    itemCount = itemCount,
    lastCompletedEpochMs = lastCompletedEpochMs,
    excludedRelativePaths = runCatching { repoJson.decodeFromString<List<String>>(excludedPathsJson) }.getOrDefault(emptyList()),
    localHandle = localHandle,
)

internal fun ContentSource.toEntity(): SourceEntity = SourceEntity(
    sourceId = sourceId,
    type = type.name,
    displayName = displayName,
    accessState = accessState.name,
    enabled = enabled,
    itemCount = itemCount,
    lastCompletedEpochMs = lastCompletedEpochMs,
    excludedPathsJson = repoJson.encodeToString(excludedRelativePaths),
    localHandle = localHandle,
)

internal fun ItemEntity.toDomain(): IndexedItem {
    val baseMeta = runCatching { repoJson.decodeFromString<Map<String, String?>>(metadataJson) }.getOrDefault(emptyMap()).toMutableMap()
    if (blurScore != null) baseMeta["blurScore"] = blurScore.toString()
    if (isBlurry) baseMeta["isBlurry"] = "true"
    return IndexedItem(
        itemId = itemId,
        sourceId = sourceId,
        kind = runCatching { ItemKind.valueOf(kind) }.getOrDefault(ItemKind.OTHER),
        title = title,
        displayPath = displayPath,
        mimeType = mimeType,
        extension = extension,
        sizeBytes = sizeBytes,
        createdEpochMs = createdEpochMs,
        modifiedEpochMs = modifiedEpochMs,
        indexedEpochMs = indexedEpochMs,
        fingerprint = ContentFingerprint(
            algorithm = runCatching { FingerprintAlgorithm.valueOf(fpAlgorithm) }.getOrDefault(FingerprintAlgorithm.METADATA_ONLY_V1),
            fileSizeBytes = sizeBytes,
            digestHex = fpDigestHex,
            fullSha256Hex = fpFullSha256Hex,
            perceptualHashHex = fpPerceptualHashHex,
            perceptualHashAlgo = fpPerceptualHashAlgo,
        ),
        tierCompleted = tierCompleted,
        availability = runCatching { ItemAvailability.valueOf(availability) }.getOrDefault(ItemAvailability.AVAILABLE),
        isPinned = isPinned,
        localUri = localUri,
        metadata = baseMeta,
    )
}

internal fun EntityHitEntity.toDomain(): EntityHit = EntityHit(
    entityId = entityId,
    itemId = itemId,
    category = runCatching { EntityCategory.valueOf(category) }.getOrDefault(EntityCategory.CUSTOM_PATTERN),
    maskedPreview = maskedPreview,
    isSensitive = isSensitive,
    locationLabel = locationLabel,
    detectorRuleId = detectorRuleId,
    confidenceNote = confidenceNote,
    isDismissedFalsePositive = isDismissedFalsePositive,
)

internal fun IndexedItem.toEntity(
    hasText: Boolean = false,
    hasBarcode: Boolean = false,
    hasSensitiveFlag: Boolean = false,
): ItemEntity = ItemEntity(
    itemId = itemId,
    sourceId = sourceId,
    kind = kind.name,
    title = title,
    titleLower = title.lowercase(),
    displayPath = displayPath,
    mimeType = mimeType,
    extension = extension,
    sizeBytes = sizeBytes,
    createdEpochMs = createdEpochMs,
    modifiedEpochMs = modifiedEpochMs,
    indexedEpochMs = indexedEpochMs,
    fpAlgorithm = fingerprint.algorithm.name,
    fpDigestHex = fingerprint.digestHex,
    fpFullSha256Hex = fingerprint.fullSha256Hex,
    tierCompleted = tierCompleted,
    availability = availability.name,
    isPinned = isPinned,
    localUri = localUri,
    metadataJson = repoJson.encodeToString(metadata),
    hasText = hasText,
    hasBarcode = hasBarcode,
    hasSensitiveFlag = hasSensitiveFlag,
)

@Singleton
class RoomIndexPersistence @Inject constructor(
    private val dao: OmniSenseDao,
) : IndexPersistence {
    override suspend fun getAllSources(): List<ContentSource> = dao.getAllSources().map { it.toDomain() }

    override suspend fun upsertSource(source: ContentSource) {
        dao.upsertSource(source.toEntity())
    }

    override suspend fun refreshSourceStats(sourceId: String, completedMs: Long) {
        dao.refreshSourceStats(sourceId, completedMs)
    }

    override suspend fun upsertItems(items: List<IndexedItem>) {
        if (items.isEmpty()) return
        val existingFlags = items.associate { it.itemId to dao.getItemById(it.itemId) }
        val entities = items.map { item ->
            val prev = existingFlags[item.itemId]
            item.toEntity(
                hasText = prev?.hasText ?: false,
                hasBarcode = prev?.hasBarcode ?: false,
                hasSensitiveFlag = prev?.hasSensitiveFlag ?: false,
            ).copy(
                isPinned = prev?.isPinned ?: item.isPinned,
                tierCompleted = maxOf(prev?.tierCompleted ?: 0, item.tierCompleted),
            )
        }
        dao.upsertItems(entities)
    }

    override suspend fun replaceChunksForItem(itemId: String, chunks: List<IndexChunkRecord>) {
        val oldIds = dao.getChunkRowIdsForItem(itemId)
        if (oldIds.isNotEmpty()) {
            dao.deleteFtsRows(oldIds)
        }
        dao.deleteChunksForItem(itemId)
        for (chunk in chunks) {
            val rowId = dao.insertChunk(
                ContentChunkEntity(
                    itemId = chunk.itemId,
                    sourceId = chunk.sourceId,
                    evidenceType = chunk.evidenceType.name,
                    evidenceLabel = chunk.evidenceLabel,
                    pageNumber = chunk.pageNumber,
                    lineNumber = chunk.lineNumber,
                    timestampMs = chunk.timestampMs,
                    title = chunk.title,
                    body = chunk.body,
                    boxesJson = repoJson.encodeToString(chunk.ocrBlocks),
                )
            )
            dao.upsertFts(ContentFtsEntity(rowId = rowId, title = chunk.title, body = chunk.body))
        }
    }

    override suspend fun replaceEntitiesForItem(itemId: String, entities: List<EntityHit>) {
        dao.deleteEntitiesForItem(itemId)
        if (entities.isEmpty()) return
        dao.upsertEntities(
            entities.map { e ->
                EntityHitEntity(
                    entityId = e.entityId,
                    itemId = e.itemId,
                    category = e.category.name,
                    maskedPreview = e.maskedPreview,
                    isSensitive = e.isSensitive,
                    locationLabel = e.locationLabel,
                    detectorRuleId = e.detectorRuleId,
                    confidenceNote = e.confidenceNote,
                    isDismissedFalsePositive = e.isDismissedFalsePositive,
                )
            }
        )
    }

    override suspend fun updateItemTier(itemId: String, tier: Int, hasText: Boolean, hasBarcode: Boolean, hasSensitive: Boolean) {
        dao.updateItemTierFlags(itemId, tier, hasText, hasBarcode, hasSensitive)
    }

    override suspend fun updateItemVisualMetrics(itemId: String, dHashHex: String, blurScore: Double, isBlurry: Boolean) {
        dao.updateItemVisualMetrics(itemId, dHashHex, "dhash64_v1", blurScore, isBlurry, tier = 2)
    }

    override suspend fun updateItemFullSha(itemId: String, fullShaHex: String) {
        dao.updateItemFullSha(itemId, FingerprintAlgorithm.SHA256_FULL_V1.name, fullShaHex)
    }

    override suspend fun getAllItemsSnapshot(): List<IndexedItem> = dao.getAllItems().map { it.toDomain() }

    override suspend fun getItemsNeedingTier1(limit: Int): List<IndexedItem> =
        dao.getItemsNeedingTier(
            kinds = listOf(
                ItemKind.PDF.name,
                ItemKind.TEXT.name,
                ItemKind.CODE.name,
                ItemKind.OFFICE_DOC.name,
                ItemKind.ARCHIVE.name,
                ItemKind.SCREENSHOT.name,
                ItemKind.IMAGE.name,
            ),
            targetTier = 1,
            limit = limit,
        ).map { it.toDomain() }

    override suspend fun getItemById(itemId: String): IndexedItem? = dao.getItemById(itemId)?.toDomain()

    override suspend fun recordSkipped(item: SkippedItem) {
        dao.upsertSkippedItem(
            SkippedItemEntity(
                itemKey = item.itemKey,
                displayName = item.displayName,
                sourceId = item.sourceId,
                reason = item.reason,
                retryCount = item.retryCount,
                lastAttemptEpochMs = item.lastAttemptEpochMs,
            )
        )
    }

    override suspend fun setIndexState(state: IndexRunState, tier: Int, stageLabel: String, pauseReason: String?, completedMs: Long?) {
        dao.upsertIndexState(
            IndexStateEntity(
                key = "global",
                state = state.name,
                activeTier = tier,
                activeStageLabel = stageLabel,
                pauseReason = pauseReason,
                lastCompletedEpochMs = completedMs,
            )
        )
    }

    override suspend fun getExistingModifiedMap(sourceId: String): Map<String, Long> =
        dao.getItemsForSource(sourceId).associate { it.itemId to it.modifiedEpochMs }
}

@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val dao: OmniSenseDao,
    private val extractor: DocumentTextExtractor,
    private val semanticEngine: SemanticEmbeddingEngine,
    @ApplicationContext private val context: Context,
) : SearchRepository {

    override fun searchProgressive(query: SearchQuery): Flow<SearchEmission> = flow {
        val startMs = System.currentTimeMillis()
        val allEntities = dao.getAllItems()
        val enabledSources = dao.getAllSources().filter { it.enabled }.map { it.sourceId }.toSet()
        val eligible = allEntities.filter { ent ->
            ent.sourceId in enabledSources && matchesScopeAndFilters(ent, query.scope, query.filters)
        }
        val eligibleMap = eligible.associateBy { it.itemId }

        val textParts = buildList {
            addAll(query.residualTerms)
            addAll(query.exactPhrases)
        }
        val combinedText = textParts.joinToString(" ").trim()

        if (combinedText.isEmpty()) {
            // Filter-only browse mode (e.g. tapped "PDF documents" or "Large files" or scope filter)
            val browsed = eligible.sortedByDescending { it.modifiedEpochMs }.take(query.limit).mapIndexed { idx, ent ->
                val item = ent.toDomain()
                RrfRanker.LayerHit(
                    item = item,
                    rank = idx + 1,
                    evidences = listOf(browseEvidenceFor(ent)),
                )
            }
            val fused = RrfRanker.fuse(browsed, emptyList(), emptyList(), query.rankingProfile)
            emit(
                SearchEmission(
                    queryId = query.queryId,
                    results = fused,
                    isSemanticComplete = true,
                    semanticUnavailableReason = null,
                    elapsedMs = System.currentTimeMillis() - startMs,
                )
            )
            return@flow
        }

        // Layer 1 — Instant metadata & filename matching
        val l1Scored = eligible.mapNotNull { ent ->
            val item = ent.toDomain()
            val match = MetadataMatcher.match(item, combinedText) ?: return@mapNotNull null
            match to item
        }.sortedByDescending { it.first.score }
            .take(query.limit)

        val l1Hits = l1Scored.mapIndexed { idx, (match, item) ->
            RrfRanker.LayerHit(
                item = item,
                rank = idx + 1,
                isExact = match.isExact,
                snippet = if (match.matchedRanges.isNotEmpty() && item.displayPath.isNotBlank()) {
                    MatchSnippet(item.displayPath, emptyList())
                } else null,
                evidences = listOf(match.evidence),
            )
        }

        // Layer 2 — SQLite FTS5 content matching with BM25 ranking
        val ftsQuery = FtsQuerySanitizer.buildQuery(query.residualTerms, query.exactPhrases)
        val l2Hits = if (ftsQuery != null) {
            runCatching { dao.searchFts(ftsQuery, limit = 120) }.getOrDefault(emptyList())
                .filter { it.itemId in eligibleMap }
                .distinctBy { it.itemId }
                .mapIndexed { idx, hit ->
                    val ent = eligibleMap.getValue(hit.itemId)
                    val evType = runCatching { EvidenceType.valueOf(hit.evidenceType) }.getOrDefault(EvidenceType.DOC_SECTION)
                    val blocks = runCatching { repoJson.decodeFromString<List<OcrBlock>>(hit.boxesJson) }.getOrDefault(emptyList())
                    val matchingBoxes = blocks.filter { b ->
                        textParts.any { term -> term.length >= 2 && b.text.contains(term, ignoreCase = true) }
                    }.map { it.normalizedBox }
                    val snippet = buildGenuineSnippet(hit.body, textParts)
                    RrfRanker.LayerHit(
                        item = ent.toDomain(),
                        rank = idx + 1,
                        snippet = snippet,
                        evidences = listOf(
                            MatchEvidence(
                                type = evType,
                                label = hit.evidenceLabel,
                                pageNumber = hit.pageNumber,
                                lineNumber = hit.lineNumber,
                                timestampMs = hit.timestampMs,
                                normalizedBoxes = matchingBoxes,
                            )
                        ),
                    )
                }
        } else emptyList()

        val fused = RrfRanker.fuse(l1Hits, l2Hits, emptyList(), query.rankingProfile).take(query.limit)
        val canRunPhotoSemantic = query.includeSemantic &&
            semanticEngine.isPhotoSearchReady &&
            (query.scope == SearchScope.ALL || query.scope == SearchScope.PHOTOS)
        val canRunTextSemantic = query.includeSemantic &&
            semanticEngine.isTextSearchReady &&
            (query.scope == SearchScope.ALL || query.scope == SearchScope.DOCUMENTS || query.scope == SearchScope.PHOTOS)
        val canRunAnySemantic = canRunPhotoSemantic || canRunTextSemantic
        emit(
            SearchEmission(
                queryId = query.queryId,
                results = fused,
                isSemanticComplete = !canRunAnySemantic,
                semanticUnavailableReason = if (query.includeSemantic && !canRunAnySemantic) semanticEngine.unavailableReason else null,
                elapsedMs = System.currentTimeMillis() - startMs,
            )
        )

        // Layer 3 — Progressive built-in semantic retrieval:
        //   3a) SigLIP Base Patch16 (768-dim) for natural-language photo/screenshot retrieval
        //   3b) BGE-small-en-v1.5 (384-dim) for meaning-based PDF/doc/note/code/OCR retrieval
        if (canRunAnySemantic) {
            val l3Hits = mutableListOf<RrfRanker.LayerHit>()
            val seenL3 = HashSet<String>()

            if (canRunPhotoSemantic) {
                val photoPackId = semanticEngine.photoPackId
                val queryVec = if (photoPackId != null) semanticEngine.embedPhotoQuery(combinedText) else null
                val stored = if (photoPackId != null && queryVec != null) {
                    dao.getEmbeddingsForPack(photoPackId)
                        .filter { it.itemId in eligibleMap }
                        .map { Triple(it.itemId, it.vectorInt8, it.scale) }
                } else emptyList()
                if (queryVec != null && stored.isNotEmpty()) {
                    // Calibrated via Python onnxruntime on Xenova/siglip-base-patch16-224 (pad=1, len=64):
                    // unrelated ~ -0.05..+0.02, genuine matches ~ +0.05..+0.18
                    val scored = QuantizedVectorMath.topK(queryVec, stored, limit = 30, minSimilarity = 0.045f)
                    val topScore = scored.firstOrNull()?.second ?: 0f
                    val cutoff = maxOf(0.045f, topScore - 0.055f)
                    scored.filter { it.second >= cutoff }.take(24).forEachIndexed { idx, (id, _) ->
                        val ent = eligibleMap.getValue(id)
                        seenL3 += id
                        l3Hits += RrfRanker.LayerHit(
                            item = ent.toDomain(),
                            rank = idx + 1,
                            evidences = listOf(
                                MatchEvidence(
                                    type = EvidenceType.VISUAL_SIMILARITY,
                                    label = "Visual match",
                                )
                            ),
                        )
                    }
                }
            }

            if (canRunTextSemantic) {
                val textPackId = semanticEngine.textPackId
                val queryVec = if (textPackId != null) semanticEngine.embedDocumentQuery(combinedText) else null
                val stored = if (textPackId != null && queryVec != null) {
                    dao.getEmbeddingsForPack(textPackId)
                        .filter { it.itemId in eligibleMap }
                        .map { Triple(it.itemId, it.vectorInt8, it.scale) }
                } else emptyList()
                if (queryVec != null && stored.isNotEmpty()) {
                    // Calibrated via Python onnxruntime on Xenova/bge-small-en-v1.5 (CLS + query prefix):
                    // unrelated ~ 0.39..0.54, genuine matches ~ 0.60..0.75
                    val scored = QuantizedVectorMath.topK(queryVec, stored, limit = 24, minSimilarity = 0.56f)
                    val topScore = scored.firstOrNull()?.second ?: 0f
                    val cutoff = maxOf(0.56f, topScore - 0.09f)
                    scored.filter { it.second >= cutoff }.take(18).forEachIndexed { idx, (id, _) ->
                        val ent = eligibleMap.getValue(id)
                        if (id !in seenL3) {
                            l3Hits += RrfRanker.LayerHit(
                                item = ent.toDomain(),
                                rank = idx + 1,
                                evidences = listOf(
                                    MatchEvidence(
                                        type = EvidenceType.SEMANTIC_TEXT,
                                        label = "Meaning match",
                                    )
                                ),
                            )
                        }
                    }
                }
            }

            val fusedSemantic = if (l3Hits.isNotEmpty()) {
                RrfRanker.fuse(l1Hits, l2Hits, l3Hits, query.rankingProfile).take(query.limit)
            } else fused
            emit(
                SearchEmission(
                    queryId = query.queryId,
                    results = fusedSemantic,
                    isSemanticComplete = true,
                    semanticUnavailableReason = null,
                    elapsedMs = System.currentTimeMillis() - startMs,
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    override fun observeRecentSearches(): Flow<List<RecentSearch>> =
        dao.observeRecentSearches().map { list -> list.map { RecentSearch(it.query, it.lastUsedEpochMs) } }

    override suspend fun recordRecentSearch(rawQuery: String) {
        val clean = rawQuery.trim()
        if (clean.length < 2) return
        dao.upsertRecentSearch(RecentSearchEntity(clean, System.currentTimeMillis()))
    }

    override suspend fun removeRecentSearch(rawQuery: String) {
        dao.deleteRecentSearch(rawQuery)
    }

    override suspend fun clearRecentSearches() {
        dao.clearRecentSearches()
    }

    override suspend fun getItemById(itemId: String): IndexedItem? = dao.getItemById(itemId)?.toDomain()

    override suspend fun getPeekPayload(itemId: String): PeekPayload? = withContext(Dispatchers.IO) {
        val entity = dao.getItemById(itemId) ?: return@withContext null
        val item = entity.toDomain()
        val chunks = dao.getChunksForItem(itemId)
        val ocrBlocks = chunks.flatMap { ch ->
            runCatching { repoJson.decodeFromString<List<OcrBlock>>(ch.boxesJson) }.getOrDefault(emptyList())
        }
        val fullOcr = chunks.filter { it.evidenceType == EvidenceType.OCR_TEXT.name || it.evidenceType == EvidenceType.SCREENSHOT_TEXT.name }
            .joinToString("\n\n") { it.body }
            .ifBlank { null }
        val qrPayloads = chunks.filter { it.evidenceType == EvidenceType.QR_PAYLOAD.name }
            .flatMap { it.body.lines() }
            .filter { it.isNotBlank() }
        val pages = chunks.filter { it.pageNumber != null }.map {
            DocumentPageContent(it.pageNumber!!, it.body)
        }
        var textContent: String? = null
        var truncated = false
        if ((item.kind == ItemKind.CODE || item.kind == ItemKind.TEXT) && !item.localUri.isNullOrBlank()) {
            val extracted = extractor.extractPlainText(Uri.parse(item.localUri), maxBytes = 256 * 1024)
            if (!extracted.isCorrupt) {
                textContent = extracted.fullText
                truncated = extracted.isTruncated
            }
        }
        if (textContent == null && chunks.isNotEmpty() && (item.kind == ItemKind.CODE || item.kind == ItemKind.TEXT || item.kind == ItemKind.ARCHIVE)) {
            textContent = chunks.joinToString("\n") { it.body }
        }
        val archiveEntries = if (item.kind == ItemKind.ARCHIVE && item.extension?.lowercase() == "zip" && !item.localUri.isNullOrBlank()) {
            Phase2MediaTools.listZipTree(context, Uri.parse(item.localUri))
        } else emptyList()
        val sensitiveEntities = dao.getEntitiesForItem(itemId).map { it.toDomain() }
        PeekPayload(
            item = item,
            ocrBlocks = ocrBlocks,
            fullOcrText = fullOcr,
            pages = pages,
            textContent = textContent,
            qrPayloads = qrPayloads,
            archiveEntries = archiveEntries,
            sensitiveEntities = sensitiveEntities,
            isTruncated = truncated,
        )
    }

    override fun observeStorageBreakdown(): Flow<List<StorageCategorySummary>> =
        dao.observeStorageBreakdown().map { rows ->
            rows.map {
                StorageCategorySummary(
                    kind = runCatching { ItemKind.valueOf(it.kind) }.getOrDefault(ItemKind.OTHER),
                    count = it.count,
                    totalBytes = it.totalBytes,
                )
            }.sortedByDescending { it.totalBytes }
        }

    override fun observeSmartCollections(): Flow<List<CollectionSummary>> {
        val sevenDaysAgo = System.currentTimeMillis() - 7L * 24L * 3600L * 1000L
        return combine(
            dao.observeScreenshotsWithTextCount(),
            dao.observeFtsItemCount("\"receipt\"* OR \"invoice\"* OR \"total\"*"),
            dao.observeBarcodeCount(),
            dao.observeLargeFilesCount(10L * 1024L * 1024L),
            dao.observePdfCount(),
            dao.observeRecentIndexedCount(sevenDaysAgo),
            dao.observeSensitiveCount(),
            dao.observeBlurryCount(),
            dao.observeAllItems().map { rows -> DuplicateClassifier.buildGroups(rows.map { it.toDomain() }).size },
        ) { arr ->
            val shots = arr[0]
            val receipts = arr[1]
            val qr = arr[2]
            val large = arr[3]
            val pdfs = arr[4]
            val recent = arr[5]
            val sensitive = arr[6]
            val blurry = arr[7]
            val dupGroups = arr[8]
            listOf(
                CollectionSummary("col_duplicates", "Duplicates & cleanup", "Exact, resized & similar separated", "sha256_and_dhash64_v1", dupGroups),
                CollectionSummary("col_sensitive", "Sensitive-data audit", "Masked local pattern review", "entity_detector_v1", sensitive),
                CollectionSummary("col_screenshots_text", "Screenshots with text", "Recognized text inside captures", "mlkit_ocr_v1", shots),
                CollectionSummary("col_receipts", "Receipts & invoices", "Text matching totals or receipts", "fts_receipt_keywords_v1", receipts),
                CollectionSummary("col_qr", "QR & barcodes", "Decoded codes inside images", "mlkit_barcode_v1", qr),
                CollectionSummary("col_pdfs", "PDF documents", "Indexed files with page text", "pdfbox_and_metadata_v1", pdfs),
                CollectionSummary("col_blurry", "Blurry photos", "Low Laplacian sharpness score", "laplacian_var_v1", blurry),
                CollectionSummary("col_large", "Large files", "Items 10 MB and larger", "size_gte_10mb", large),
                CollectionSummary("col_recent", "Recently indexed", "Added in the last 7 days", "indexed_last_7d", recent),
            )
        }
    }

    private fun browseEvidenceFor(ent: ItemEntity): MatchEvidence = when {
        ent.hasBarcode -> MatchEvidence(EvidenceType.QR_PAYLOAD, "QR / barcode")
        ent.kind == ItemKind.SCREENSHOT.name && ent.hasText -> MatchEvidence(EvidenceType.SCREENSHOT_TEXT, "Text in screenshot")
        ent.kind == ItemKind.PDF.name -> MatchEvidence(EvidenceType.FILENAME, "PDF document")
        ent.kind == ItemKind.APP.name -> MatchEvidence(EvidenceType.APP_NAME, "App name")
        ent.kind == ItemKind.SETTING.name -> MatchEvidence(EvidenceType.SETTINGS_SHORTCUT, "Settings shortcut")
        else -> MatchEvidence(EvidenceType.FILENAME, "Indexed")
    }

    private fun matchesScopeAndFilters(ent: ItemEntity, scope: SearchScope, filters: List<SearchFilter>): Boolean {
        val kind = runCatching { ItemKind.valueOf(ent.kind) }.getOrDefault(ItemKind.OTHER)
        val inScope = when (scope) {
            SearchScope.ALL -> true
            SearchScope.PHOTOS -> kind == ItemKind.IMAGE || kind == ItemKind.SCREENSHOT
            SearchScope.DOCUMENTS -> kind == ItemKind.PDF || kind == ItemKind.OFFICE_DOC || kind == ItemKind.TEXT || kind == ItemKind.CODE
            SearchScope.VIDEOS -> kind == ItemKind.VIDEO
            SearchScope.AUDIO -> kind == ItemKind.AUDIO
            SearchScope.APPS -> kind == ItemKind.APP
            SearchScope.SETTINGS -> kind == ItemKind.SETTING
            SearchScope.ARCHIVES -> kind == ItemKind.ARCHIVE
        }
        if (!inScope) return false

        val zone = ZoneId.systemDefault()
        for (f in filters) {
            when (f.type) {
                FilterType.KIND -> {
                    if (f.values.isNotEmpty() && ent.kind !in f.values) return false
                }
                FilterType.SIZE_BYTES -> {
                    val target = f.values.firstOrNull()?.toLongOrNull() ?: continue
                    if (f.operator == FilterOperator.GTE && ent.sizeBytes < target) return false
                    if (f.operator == FilterOperator.LTE && ent.sizeBytes > target) return false
                }
                FilterType.DATE_RANGE -> {
                    val startStr = f.values.getOrNull(0) ?: continue
                    val endStr = f.values.getOrNull(1) ?: startStr
                    val startMs = runCatching { LocalDate.parse(startStr).atStartOfDay(zone).toInstant().toEpochMilli() }.getOrNull() ?: continue
                    val endMs = runCatching { LocalDate.parse(endStr).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1 }.getOrNull() ?: continue
                    if (ent.modifiedEpochMs !in startMs..endMs) return false
                }
                FilterType.HAS_TEXT -> {
                    if (!ent.hasText) return false
                }
                FilterType.HAS_BARCODE -> {
                    if (!ent.hasBarcode) return false
                }
                FilterType.HAS_SENSITIVE_FLAG -> {
                    if (!ent.hasSensitiveFlag) return false
                }
                FilterType.IS_BLURRY -> {
                    if (!ent.isBlurry) return false
                }
                else -> Unit
            }
        }
        return true
    }

    private fun buildGenuineSnippet(body: String, terms: List<String>): MatchSnippet {
        val normalized = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return MatchSnippet("")
        val lower = normalized.lowercase()
        var firstHit = -1
        for (t in terms) {
            if (t.isBlank()) continue
            val idx = lower.indexOf(t.lowercase())
            if (idx >= 0 && (firstHit < 0 || idx < firstHit)) firstHit = idx
        }
        val windowStart = if (firstHit > 40) firstHit - 36 else 0
        val windowEnd = (windowStart + 140).coerceAtMost(normalized.length)
        val prefix = if (windowStart > 0) "…" else ""
        val suffix = if (windowEnd < normalized.length) "…" else ""
        val slice = prefix + normalized.substring(windowStart, windowEnd) + suffix
        val sliceLower = slice.lowercase()
        val ranges = mutableListOf<TextRange>()
        for (t in terms) {
            if (t.length < 2) continue
            val tl = t.lowercase()
            var from = 0
            while (from < sliceLower.length) {
                val found = sliceLower.indexOf(tl, from)
                if (found < 0) break
                ranges += TextRange(found, found + tl.length)
                from = found + tl.length
            }
        }
        return MatchSnippet(slice, ranges.sortedBy { it.start })
    }
}

@Singleton
class IndexRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: OmniSenseDao,
    private val indexer: TierIndexer,
    private val persistence: RoomIndexPersistence,
    private val permissions: PermissionChecker,
) : IndexRepository {

    override fun observeStatus(): Flow<IndexStatus> = combine(
        dao.observeIndexState(),
        dao.observeItemCount(),
        dao.observeSkippedCount(),
    ) { state, count, skipped ->
        IndexStatus(
            state = runCatching { IndexRunState.valueOf(state?.state ?: "IDLE") }.getOrDefault(IndexRunState.IDLE),
            activeTier = state?.activeTier ?: 0,
            activeStageLabel = state?.activeStageLabel ?: "Ready",
            indexedItemCount = count,
            skippedItemCount = skipped,
            pauseReason = state?.pauseReason,
            lastCompletedEpochMs = state?.lastCompletedEpochMs,
            isTotalKnown = false,
        )
    }

    override fun observeSources(): Flow<List<ContentSource>> =
        dao.observeSources().map { list -> list.map { it.toDomain() } }

    override fun observeSkippedItems(): Flow<List<SkippedItem>> =
        dao.observeSkippedItems().map { list ->
            list.map {
                SkippedItem(it.itemKey, it.displayName, it.sourceId, it.reason, it.retryCount, it.lastAttemptEpochMs)
            }
        }

    override suspend fun ensureTier0Indexed() {
        indexer.runTier0(persistence)
    }

    override suspend fun triggerTier1Indexing() {
        indexer.runTier1(persistence, batchLimit = 60)
    }

    override suspend fun toggleSourceEnabled(sourceId: String, enabled: Boolean) {
        dao.setSourceEnabled(sourceId, enabled)
        if (enabled) indexer.runTier0(persistence)
    }

    override suspend fun addSafFolder(treeUri: String, displayName: String): ContentSource {
        val sourceId = "src_saf_${UUID.randomUUID().toString().take(8)}"
        val src = ContentSource(
            sourceId = sourceId,
            type = ContentSourceType.DOCUMENT_FOLDER,
            displayName = displayName.ifBlank { "Selected folder" },
            accessState = AccessState.GRANTED,
            enabled = true,
            localHandle = treeUri,
        )
        dao.upsertSource(src.toEntity())
        indexer.runTier0(persistence)
        return dao.getSource(sourceId)?.toDomain() ?: src
    }

    override suspend fun forgetSource(sourceId: String) {
        val chunkIds = dao.getChunkRowIdsForSource(sourceId)
        if (chunkIds.isNotEmpty()) dao.deleteFtsRows(chunkIds)
        dao.deleteChunksForSource(sourceId)
        dao.deleteItemsBySource(sourceId)
        dao.deleteSource(sourceId)
    }

    override suspend fun pauseIndexing(reason: String) {
        indexer.isPaused = true
        persistence.setIndexState(IndexRunState.PAUSED, tier = 1, stageLabel = "Deep search paused", pauseReason = reason)
    }

    override suspend fun resumeIndexing() {
        indexer.isPaused = false
        indexer.runTier0(persistence)
        indexer.runTier1(persistence, batchLimit = 60)
    }

    override suspend fun retrySkippedItems() {
        dao.clearSkippedItems()
        indexer.runTier1(persistence, batchLimit = 60)
    }

    override suspend fun removeStaleItem(itemId: String) {
        val oldIds = dao.getChunkRowIdsForItem(itemId)
        if (oldIds.isNotEmpty()) dao.deleteFtsRows(oldIds)
        dao.deleteChunksForItem(itemId)
        dao.deleteItem(itemId)
    }

    override suspend fun wipeAllIndexData() {
        dao.clearAllFts()
        dao.clearAllChunks()
        dao.clearAllEntities()
        dao.clearAllItems()
        dao.clearSkippedItems()
        dao.clearRecentSearches()
        persistence.setIndexState(IndexRunState.IDLE, tier = 0, stageLabel = "Local index cleared")
    }

    override suspend fun refreshSourcePermissions() {
        val snap = permissions.snapshot()
        dao.getAllSources().forEach { src ->
            val newAccess = when (runCatching { ContentSourceType.valueOf(src.type) }.getOrNull()) {
                ContentSourceType.PHOTOS -> snap.photos
                ContentSourceType.VIDEOS -> snap.videos
                ContentSourceType.AUDIO -> snap.audio
                else -> null
            } ?: return@forEach
            val wasDenied = src.accessState == AccessState.DENIED.name
            val newlyGranted = wasDenied && newAccess != AccessState.DENIED
            val updated = src.copy(
                accessState = newAccess.name,
                enabled = if (newlyGranted) true else src.enabled,
            )
            if (updated != src) dao.upsertSource(updated)
        }
    }
}

@Singleton
class SavedRepositoryImpl @Inject constructor(
    private val dao: OmniSenseDao,
) : SavedRepository {
    override fun observePinnedItems(): Flow<List<IndexedItem>> =
        dao.observePinnedItems().map { list -> list.map { it.toDomain() } }

    override fun observeSavedSnippets(): Flow<List<SavedSnippet>> =
        dao.observeSavedSnippets().map { list ->
            list.map { ent ->
                val live = ent.itemId?.let { id -> dao.getItemById(id) != null } ?: false
                SavedSnippet(
                    savedId = ent.savedId,
                    itemId = ent.itemId,
                    sourceTitle = ent.sourceTitle,
                    excerpt = ent.excerpt,
                    evidenceLabel = ent.evidenceLabel,
                    savedEpochMs = ent.savedEpochMs,
                    isSourceLive = live,
                )
            }
        }

    override suspend fun togglePin(itemId: String): Boolean {
        val item = dao.getItemById(itemId) ?: return false
        val next = !item.isPinned
        dao.setItemPinned(itemId, next)
        return next
    }

    override suspend fun saveSnippet(itemId: String?, sourceTitle: String, excerpt: String, evidenceLabel: String) {
        val id = "sav_${UUID.randomUUID().toString().take(8)}"
        dao.upsertSavedSnippet(
            SavedSnippetEntity(
                savedId = id,
                itemId = itemId,
                sourceTitle = sourceTitle,
                excerpt = excerpt.take(1_500),
                evidenceLabel = evidenceLabel,
                savedEpochMs = System.currentTimeMillis(),
            )
        )
    }

    override suspend fun removeSnippet(savedId: String) {
        dao.deleteSavedSnippet(savedId)
    }
}
