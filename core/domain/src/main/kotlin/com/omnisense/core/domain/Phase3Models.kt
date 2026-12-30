package com.omnisense.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Serializable
enum class ModelPackModality {
    @SerialName("vision_language") VISION_LANGUAGE,
    @SerialName("text_embedding") TEXT_EMBEDDING,
}

@Serializable
enum class ModelPackState {
    @SerialName("not_installed") NOT_INSTALLED,
    @SerialName("importing") IMPORTING,
    @SerialName("verified") VERIFIED,
    @SerialName("unverified_local") UNVERIFIED_LOCAL,
    @SerialName("incompatible") INCOMPATIBLE,
}

@Serializable
data class ModelPackSpec(
    val packId: String,
    val displayName: String,
    val purpose: String,
    val modality: ModelPackModality,
    val license: String,
    val version: String,
    val approxSizeMb: Int,
    val embeddingDim: Int,
    val sourceHint: String,
    /** Expected SHA-256 hex when distributed via signed catalog; null permits local user-verified import with warning. */
    val expectedSha256Hex: String? = null,
)

data class ModelPackInfo(
    val spec: ModelPackSpec,
    val state: ModelPackState = ModelPackState.NOT_INSTALLED,
    val installedSizeBytes: Long = 0L,
    val computedSha256Hex: String? = null,
    val installedEpochMs: Long? = null,
    val statusNote: String? = null,
)

/**
 * Approved commercial-friendly model catalog (zero non-commercial research weights).
 * MobileCLIP / MobileCLIP2 are intentionally excluded due to Apple ML Research non-commercial license.
 */
object ApprovedModelCatalog {
    val ALL: List<ModelPackSpec> = listOf(
        ModelPackSpec(
            packId = "siglip2_base_int8",
            displayName = "SigLIP 2 Base (INT8)",
            purpose = "Text-to-image and image-to-image meaning search",
            modality = ModelPackModality.VISION_LANGUAGE,
            license = "Apache 2.0",
            version = "1.0.0",
            approxSizeMb = 105,
            embeddingDim = 768,
            sourceHint = "google/siglip2-base-patch16-224 (ONNX q8)",
        ),
        ModelPackSpec(
            packId = "multilingual_e5_small_int8",
            displayName = "multilingual-e5-small (INT8)",
            purpose = "Meaning-based search across 100+ document languages",
            modality = ModelPackModality.TEXT_EMBEDDING,
            license = "MIT",
            version = "1.0.0",
            approxSizeMb = 112,
            embeddingDim = 384,
            sourceHint = "intfloat/multilingual-e5-small (ONNX INT8)",
        ),
        ModelPackSpec(
            packId = "all_minilm_l6_v2_int8",
            displayName = "all-MiniLM-L6-v2 (INT8)",
            purpose = "Compact English meaning search for notes and PDFs",
            modality = ModelPackModality.TEXT_EMBEDDING,
            license = "Apache 2.0",
            version = "1.0.0",
            approxSizeMb = 24,
            embeddingDim = 384,
            sourceHint = "sentence-transformers/all-MiniLM-L6-v2 (ONNX INT8)",
        ),
    )
}

enum class VisualSearchMode(val label: String, val explanation: String) {
    SIMILAR("Similar", "Matches meaning (when visual pack installed) or perceptual layout locally."),
    EXACT("Exact copies", "Identical file size and full SHA-256 fingerprint."),
    RESIZED("Resized", "Same visual layout and aspect ratio via perceptual hash (distance ≤ 4)."),
    TEXT_INSIDE("Text inside", "Reads text in this image and searches matching local items."),
}

data class VisualSearchResult(
    val item: IndexedItem,
    val evidenceLabel: String,
    val detailText: String? = null,
    val sortScore: Double,
    val isSemanticMatch: Boolean = false,
)

/**
 * Pure Kotlin/JVM symmetric INT8 vector quantization & cosine similarity.
 * Cuts RAM and SQLite blob storage 4× vs FP32 while keeping quantization error minimal.
 */
object QuantizedVectorMath {

    data class QuantizedEmbedding(
        val data: ByteArray,
        val scale: Float,
    ) {
        override fun equals(other: Any?): Boolean =
            other is QuantizedEmbedding && scale == other.scale && data.contentEquals(other.data)
        override fun hashCode(): Int = 31 * data.contentHashCode() + scale.hashCode()
    }

    fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq).toFloat()
        if (norm <= 1e-8f) return FloatArray(vec.size)
        return FloatArray(vec.size) { vec[it] / norm }
    }

    fun quantizeInt8(vec: FloatArray): QuantizedEmbedding {
        val norm = l2Normalize(vec)
        var maxAbs = 0f
        for (v in norm) {
            val a = abs(v)
            if (a > maxAbs) maxAbs = a
        }
        val scale = if (maxAbs <= 1e-8f) 1f else maxAbs / 127f
        val bytes = ByteArray(norm.size) { i ->
            (norm[i] / scale).roundToInt().coerceIn(-127, 127).toByte()
        }
        return QuantizedEmbedding(bytes, scale)
    }

    /** Computes cosine similarity between a normalized FP32 query vector and an INT8 quantized embedding. */
    fun cosineSimilarity(queryNorm: FloatArray, storedBytes: ByteArray, storedScale: Float): Float {
        if (queryNorm.isEmpty() || queryNorm.size != storedBytes.size) return 0f
        var dot = 0f
        var storedNormSq = 0f
        for (i in queryNorm.indices) {
            val v = storedBytes[i].toFloat() * storedScale
            dot += queryNorm[i] * v
            storedNormSq += v * v
        }
        val denom = sqrt(storedNormSq)
        return if (denom <= 1e-8f) 0f else (dot / denom).coerceIn(-1f, 1f)
    }

    /** Returns Top-K itemIds sorted by cosine similarity descending with deterministic itemId tie-break. */
    fun topK(
        query: FloatArray,
        candidates: List<Triple<String, ByteArray, Float>>,
        limit: Int = 40,
        minSimilarity: Float = 0.18f,
    ): List<Pair<String, Float>> {
        val qNorm = l2Normalize(query)
        return candidates
            .mapNotNull { (id, bytes, scale) ->
                val sim = cosineSimilarity(qNorm, bytes, scale)
                if (sim >= minSimilarity) id to sim else null
            }
            .sortedWith(compareByDescending<Pair<String, Float>> { it.second }.thenBy { it.first })
            .take(limit)
    }
}

interface ModelPackRepository {
    fun observePacks(): Flow<List<ModelPackInfo>>
    suspend fun importLocalOnnxPack(packId: String, uriString: String): Result<ModelPackInfo>
    suspend fun removePack(packId: String)
}

interface VisualSearchRepository {
    suspend fun searchByReferenceUri(
        referenceUri: String,
        mode: VisualSearchMode,
    ): VisualSearchResponse
}

data class VisualSearchResponse(
    val results: List<VisualSearchResult>,
    val extractedText: String? = null,
    val modelNotice: String? = null,
    val elapsedMs: Long = 0L,
)
