package com.omnisense.data.repository

import com.omnisense.core.domain.DuplicateClassifier
import com.omnisense.core.domain.DuplicateGroup
import com.omnisense.core.domain.DuplicatesRepository
import com.omnisense.core.domain.EntityHit
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.PrivacyAuditRepository
import com.omnisense.core.domain.SensitiveFindingView
import com.omnisense.core.index.TierIndexer
import com.omnisense.data.database.OmniSenseDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrivacyAuditRepositoryImpl @Inject constructor(
    private val dao: OmniSenseDao,
) : PrivacyAuditRepository {

    override fun observeFindings(): Flow<List<SensitiveFindingView>> = combine(
        dao.observeActiveSensitiveEntities(),
        dao.observeAllItems(),
    ) { entities, items ->
        val byId = items.associateBy { it.itemId }
        entities.mapNotNull { ent ->
            val src = byId[ent.itemId] ?: return@mapNotNull null
            val kind = runCatching { ItemKind.valueOf(src.kind) }.getOrDefault(ItemKind.OTHER)
            SensitiveFindingView(
                entity = ent.toDomain(),
                sourceTitle = src.title,
                sourceKind = kind,
                sourceModifiedMs = src.modifiedEpochMs,
                isImageSource = kind == ItemKind.IMAGE || kind == ItemKind.SCREENSHOT,
            )
        }.sortedByDescending { it.sourceModifiedMs }
    }.flowOn(Dispatchers.IO)

    override suspend fun dismissFinding(entityId: String) {
        dao.dismissEntity(entityId)
    }

    override suspend fun restoreFinding(entityId: String) {
        dao.restoreEntity(entityId)
    }

    /**
     * Reads live indexed chunk line strictly on explicit Reveal tap.
     * Raw values are never persisted in entity_hits.
     */
    override suspend fun revealFindingLiveText(entity: EntityHit): String? = withContext(Dispatchers.IO) {
        val chunks = dao.getChunksForItem(entity.itemId)
        val combined = chunks.joinToString("\n") { it.body }
        val head = entity.maskedPreview.substringBefore("••••••")
        val tail = entity.maskedPreview.substringAfter("••••••", "")
        combined.lines().firstOrNull { line ->
            (head.isEmpty() || line.contains(head, ignoreCase = true)) &&
                (tail.isEmpty() || line.contains(tail, ignoreCase = true))
        }?.trim()?.take(180)
    }
}

@Singleton
class DuplicatesRepositoryImpl @Inject constructor(
    private val dao: OmniSenseDao,
    private val indexer: TierIndexer,
    private val persistence: RoomIndexPersistence,
) : DuplicatesRepository {

    override fun observeDuplicateGroups(): Flow<List<DuplicateGroup>> =
        dao.observeAllItems()
            .map { rows -> DuplicateClassifier.buildGroups(rows.map { it.toDomain() }) }
            .flowOn(Dispatchers.IO)

    override suspend fun scanTier2VisualAndExactHashes() {
        indexer.runTier2VisualAndExactHashes(persistence)
    }

    override suspend fun refreshAfterDeletion(deletedIds: List<String>) {
        deletedIds.forEach { id ->
            val oldChunks = dao.getChunkRowIdsForItem(id)
            if (oldChunks.isNotEmpty()) dao.deleteFtsRows(oldChunks)
            dao.deleteChunksForItem(id)
            dao.deleteEntitiesForItem(id)
            dao.deleteItem(id)
        }
    }
}
