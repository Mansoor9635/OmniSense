package com.omnisense.core.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DuplicateClass(val label: String, val explanation: String) {
    @SerialName("exact") EXACT(
        "Exact copies",
        "Identical files with the exact same contents and size."
    ),
    @SerialName("resized") RESIZED(
        "Resized copies",
        "The same picture saved at a different size or quality."
    ),
    @SerialName("similar") SIMILAR(
        "Similar photos",
        "Photos that look alike — review carefully before removing."
    ),
}

@Serializable
data class DuplicateGroup(
    val groupId: String,
    val classification: DuplicateClass,
    val items: List<IndexedItem>,
    val suggestedKeepItemId: String,
    val keepReason: String,
    val reclaimableBytes: Long,
)

@Serializable
data class ArchiveEntry(
    val path: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
)

data class SensitiveFindingView(
    val entity: EntityHit,
    val sourceTitle: String,
    val sourceKind: ItemKind,
    val sourceModifiedMs: Long,
    val isImageSource: Boolean,
)

/**
 * Pure Kotlin/JVM perceptual-hash Hamming distance and duplicate classification helper.
 */
object DuplicateClassifier {

    const val RESIZED_MAX_DISTANCE = 4
    const val SIMILAR_MAX_DISTANCE = 9
    const val BLUR_LAPLACIAN_THRESHOLD = 45.0
    private const val MIN_ACTIVE_HASH_BITS = 6
    private const val MAX_ACTIVE_HASH_BITS = 58
    private const val MAX_ASPECT_RATIO_DIFF = 0.12

    fun hammingDistanceHex64(aHex: String, bHex: String): Int {
        if (aHex.length != 16 || bHex.length != 16) return 64
        val a = aHex.toULongOrNull(16) ?: return 64
        val b = bHex.toULongOrNull(16) ?: return 64
        return (a xor b).countOneBits()
    }

    /** Rejects nearly blank/solid-color perceptual hashes that collide arbitrarily across unrelated screenshots. */
    private fun isInformativeHash(hex: String): Boolean {
        val bits = hex.toULongOrNull(16)?.countOneBits() ?: return false
        return bits in MIN_ACTIVE_HASH_BITS..MAX_ACTIVE_HASH_BITS
    }

    private fun aspectRatio(item: IndexedItem): Double? {
        val w = item.metadata["widthPx"]?.toDoubleOrNull() ?: return null
        val h = item.metadata["heightPx"]?.toDoubleOrNull() ?: return null
        if (w <= 0.0 || h <= 0.0) return null
        return w / h
    }

    private fun aspectRatioCompatible(a: IndexedItem, b: IndexedItem): Boolean {
        val ra = aspectRatio(a) ?: return true
        val rb = aspectRatio(b) ?: return true
        val diff = kotlin.math.abs(ra - rb) / kotlin.math.max(ra, rb)
        return diff <= MAX_ASPECT_RATIO_DIFF
    }

    fun recommendKeep(items: List<IndexedItem>): Pair<String, String> {
        val sorted = items.sortedWith(
            compareByDescending<IndexedItem> { pixels(it) }
                .thenByDescending { it.displayPath.contains("DCIM/Camera", ignoreCase = true) }
                .thenByDescending { it.metadata["blurScore"]?.toDoubleOrNull() ?: 0.0 }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.createdEpochMs }
        )
        val best = sorted.first()
        val others = sorted.drop(1)
        val reason = when {
            others.isNotEmpty() && pixels(best) > pixels(others.first()) ->
                "Suggested to keep: highest resolution"
            best.displayPath.contains("DCIM/Camera", ignoreCase = true) ->
                "Suggested to keep: original camera copy in DCIM/Camera"
            (best.metadata["blurScore"]?.toDoubleOrNull() ?: 0.0) > (others.firstOrNull()?.metadata?.get("blurScore")?.toDoubleOrNull() ?: 0.0) + 15.0 ->
                "Suggested to keep: sharper image"
            else -> "Suggested to keep: oldest original copy"
        }
        return best.itemId to reason
    }

    private fun pixels(item: IndexedItem): Long {
        val w = item.metadata["widthPx"]?.toLongOrNull() ?: 0L
        val h = item.metadata["heightPx"]?.toLongOrNull() ?: 0L
        return w * h
    }

    fun buildGroups(items: List<IndexedItem>): List<DuplicateGroup> {
        val groups = mutableListOf<DuplicateGroup>()
        val exactAssigned = mutableSetOf<String>()

        // 1. Exact duplicates: equal sizeBytes > 0 AND equal non-null fullSha256Hex
        val exactBuckets = items
            .filter { it.sizeBytes > 0L && !it.fingerprint.fullSha256Hex.isNullOrBlank() }
            .groupBy { "${it.sizeBytes}:${it.fingerprint.fullSha256Hex}" }
            .filter { it.value.size >= 2 }

        for ((key, bucket) in exactBuckets) {
            val (keepId, reason) = recommendKeep(bucket)
            val reclaimable = bucket.filter { it.itemId != keepId }.sumOf { it.sizeBytes }
            groups += DuplicateGroup(
                groupId = "dup_exact_${key.hashCode().toUInt().toString(16)}",
                classification = DuplicateClass.EXACT,
                items = bucket.sortedBy { if (it.itemId == keepId) 0 else 1 },
                suggestedKeepItemId = keepId,
                keepReason = reason,
                reclaimableBytes = reclaimable,
            )
            bucket.forEach { exactAssigned += it.itemId }
        }

        // 2. Perceptual hash groups (resized vs similar) — never lump into Exact
        val visualCandidates = items.filter {
            val ph = it.fingerprint.perceptualHashHex
            (it.kind == ItemKind.IMAGE || it.kind == ItemKind.SCREENSHOT) &&
                ph != null && ph.length == 16 &&
                isInformativeHash(ph) &&
                it.itemId !in exactAssigned
        }
        val usedResized = mutableSetOf<String>()
        for (i in visualCandidates.indices) {
            val anchor = visualCandidates[i]
            if (anchor.itemId in usedResized) continue
            val anchorHash = anchor.fingerprint.perceptualHashHex ?: continue
            val resizedCluster = mutableListOf(anchor)
            val similarCluster = mutableListOf(anchor)
            for (j in (i + 1) until visualCandidates.size) {
                val other = visualCandidates[j]
                if (!aspectRatioCompatible(anchor, other)) continue
                val otherHash = other.fingerprint.perceptualHashHex ?: continue
                val dist = hammingDistanceHex64(anchorHash, otherHash)
                if (dist <= RESIZED_MAX_DISTANCE && other.itemId !in usedResized) {
                    resizedCluster += other
                } else if (dist in (RESIZED_MAX_DISTANCE + 1)..SIMILAR_MAX_DISTANCE) {
                    similarCluster += other
                }
            }
            if (resizedCluster.size >= 2) {
                val (keepId, reason) = recommendKeep(resizedCluster)
                val reclaimable = resizedCluster.filter { it.itemId != keepId }.sumOf { it.sizeBytes }
                groups += DuplicateGroup(
                    groupId = "dup_resized_${anchor.itemId}",
                    classification = DuplicateClass.RESIZED,
                    items = resizedCluster.sortedBy { if (it.itemId == keepId) 0 else 1 },
                    suggestedKeepItemId = keepId,
                    keepReason = reason,
                    reclaimableBytes = reclaimable,
                )
                resizedCluster.forEach { usedResized += it.itemId }
            }
            if (similarCluster.size >= 2) {
                val (keepId, reason) = recommendKeep(similarCluster)
                groups += DuplicateGroup(
                    groupId = "dup_similar_${anchor.itemId}",
                    classification = DuplicateClass.SIMILAR,
                    items = similarCluster.sortedBy { if (it.itemId == keepId) 0 else 1 },
                    suggestedKeepItemId = keepId,
                    keepReason = reason,
                    reclaimableBytes = 0L, // Never promise savings on merely similar photos
                )
            }
        }
        return groups
    }
}

interface PrivacyAuditRepository {
    fun observeFindings(): kotlinx.coroutines.flow.Flow<List<SensitiveFindingView>>
    suspend fun dismissFinding(entityId: String)
    suspend fun restoreFinding(entityId: String)
    suspend fun revealFindingLiveText(entity: EntityHit): String?
}

interface DuplicatesRepository {
    fun observeDuplicateGroups(): kotlinx.coroutines.flow.Flow<List<DuplicateGroup>>
    suspend fun scanTier2VisualAndExactHashes()
    suspend fun refreshAfterDeletion(deletedIds: List<String>)
}
