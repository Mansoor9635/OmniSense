package com.omnisense.data.repository

import android.content.Context
import android.net.Uri
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.DuplicateClassifier
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.ModelPackInfo
import com.omnisense.core.domain.ModelPackModality
import com.omnisense.core.domain.ModelPackRepository
import com.omnisense.core.domain.ModelPackSpec
import com.omnisense.core.domain.ModelPackState
import com.omnisense.core.domain.QuantizedVectorMath
import com.omnisense.core.domain.SearchQuery
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.VisualSearchMode
import com.omnisense.core.domain.VisualSearchRepository
import com.omnisense.core.domain.VisualSearchResponse
import com.omnisense.core.domain.VisualSearchResult
import com.omnisense.core.media.DocumentTextExtractor
import com.omnisense.core.media.Phase2MediaTools
import com.omnisense.core.ml.MlKitOcrAndBarcodeEngine
import com.omnisense.core.ml.OnnxEmbeddingEngine
import com.omnisense.core.parser.NaturalLanguageQueryParser
import com.omnisense.data.database.OmniSenseDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelPackRepositoryImpl @Inject constructor(
    private val onnxEngine: OnnxEmbeddingEngine,
) : ModelPackRepository {

    override fun observePacks(): Flow<List<ModelPackInfo>> {
        val builtIn = CentralModelRegistry.ALL.map { spec ->
            ModelPackInfo(
                spec = ModelPackSpec(
                    packId = spec.id,
                    displayName = spec.displayName,
                    purpose = spec.shortDescription,
                    modality = if (spec.id == CentralModelRegistry.SIGLIP_BASE_P16_224.id) {
                        ModelPackModality.VISION_LANGUAGE
                    } else {
                        ModelPackModality.TEXT_EMBEDDING
                    },
                    license = spec.licenseIdentifier,
                    version = spec.version,
                    approxSizeMb = (spec.bundledSizeBytes / (1024L * 1024L)).toInt(),
                    embeddingDim = spec.embeddingDim,
                    sourceHint = spec.sourceModelName,
                    expectedSha256Hex = spec.artifacts.firstOrNull()?.sha256Hex,
                ),
                state = if (onnxEngine.isAvailable) ModelPackState.VERIFIED else ModelPackState.IMPORTING,
                installedSizeBytes = spec.bundledSizeBytes,
                computedSha256Hex = spec.artifacts.firstOrNull()?.sha256Hex,
                statusNote = "Built into app · offline ready",
            )
        }
        return flowOf(builtIn)
    }

    override suspend fun importLocalOnnxPack(packId: String, uriString: String): Result<ModelPackInfo> =
        Result.failure(UnsupportedOperationException("All AI models are built directly into OmniSense."))

    override suspend fun removePack(packId: String): Unit = Unit
}

@Singleton
class VisualSearchRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: OmniSenseDao,
    private val extractor: DocumentTextExtractor,
    private val mlEngine: MlKitOcrAndBarcodeEngine,
    private val onnxEngine: OnnxEmbeddingEngine,
    private val searchRepository: SearchRepository,
) : VisualSearchRepository {

    private val parser = NaturalLanguageQueryParser()

    override suspend fun searchByReferenceUri(
        referenceUri: String,
        mode: VisualSearchMode,
    ): VisualSearchResponse = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val uri = Uri.parse(referenceUri)
        val allItems = dao.getAllItems().map { it.toDomain() }
        val images = allItems.filter { it.kind == ItemKind.IMAGE || it.kind == ItemKind.SCREENSHOT }

        when (mode) {
            VisualSearchMode.EXACT -> {
                val refSha = Phase2MediaTools.computeFullSha256(context, uri)
                if (refSha == null) {
                    return@withContext VisualSearchResponse(emptyList(), modelNotice = "Couldn’t read the reference image.", elapsedMs = elapsed(startMs))
                }
                val matches = images.filter { item ->
                    val existing = item.fingerprint.fullSha256Hex
                    val computed = existing ?: item.localUri?.let { Phase2MediaTools.computeFullSha256(context, Uri.parse(it)) }
                    computed == refSha
                }.map {
                    VisualSearchResult(it, "Exact copy", "Identical SHA-256 fingerprint", sortScore = 1.0)
                }
                VisualSearchResponse(matches, elapsedMs = elapsed(startMs))
            }

            VisualSearchMode.RESIZED -> {
                val bmp = extractor.decodeUprightBitmap(uri, maxDimPx = 512)
                    ?: return@withContext VisualSearchResponse(emptyList(), modelNotice = "Couldn’t decode reference image.", elapsedMs = elapsed(startMs))
                val refHash = Phase2MediaTools.computeDHash64Hex(bmp)
                val refRatio = bmp.width.toDouble() / bmp.height.coerceAtLeast(1)
                bmp.recycle()

                val matches = images.mapNotNull { item ->
                    val otherHash = item.fingerprint.perceptualHashHex ?: return@mapNotNull null
                    val w = item.metadata["widthPx"]?.toDoubleOrNull()
                    val h = item.metadata["heightPx"]?.toDoubleOrNull()
                    if (w != null && h != null && h > 0) {
                        val r = w / h
                        val diff = kotlin.math.abs(refRatio - r) / kotlin.math.max(refRatio, r)
                        if (diff > 0.12) return@mapNotNull null
                    }
                    val dist = DuplicateClassifier.hammingDistanceHex64(refHash, otherHash)
                    if (dist <= DuplicateClassifier.RESIZED_MAX_DISTANCE) {
                        VisualSearchResult(
                            item = item,
                            evidenceLabel = if (dist == 0) "Identical layout" else "Resized copy",
                            detailText = "Perceptual distance $dist of 64 bits",
                            sortScore = (64 - dist).toDouble(),
                        )
                    } else null
                }.sortedByDescending { it.sortScore }
                VisualSearchResponse(
                    results = matches,
                    modelNotice = if (matches.isEmpty()) "Tip: Run a duplicate scan in Explore → Duplicates to hash older photos." else null,
                    elapsedMs = elapsed(startMs),
                )
            }

            VisualSearchMode.TEXT_INSIDE -> {
                val bmp = extractor.decodeUprightBitmap(uri, maxDimPx = 1400)
                    ?: return@withContext VisualSearchResponse(emptyList(), modelNotice = "Couldn’t decode reference image.", elapsedMs = elapsed(startMs))
                val ocr = try {
                    mlEngine.extractText(bmp, "ref")
                } finally {
                    bmp.recycle()
                }
                if (ocr.fullText.isBlank()) {
                    return@withContext VisualSearchResponse(
                        results = emptyList(),
                        extractedText = "",
                        modelNotice = "No readable text found inside this image.",
                        elapsedMs = elapsed(startMs),
                    )
                }
                val keywords = ocr.fullText.split(Regex("\\s+"))
                    .map { it.trim(',', '.', ':', ';', '!', '?') }
                    .filter { it.length >= 3 }
                    .distinct()
                    .take(6)
                    .joinToString(" ")
                val q: SearchQuery = parser.parse(keywords)
                val emission = searchRepository.searchProgressive(q).firstOrNull()
                val hits = emission?.results.orEmpty().map { sr ->
                    VisualSearchResult(
                        item = sr.item,
                        evidenceLabel = sr.evidences.firstOrNull()?.label ?: "Text match",
                        detailText = sr.snippet?.text,
                        sortScore = sr.rrfScore,
                    )
                }
                VisualSearchResponse(
                    results = hits,
                    extractedText = ocr.fullText,
                    elapsedMs = elapsed(startMs),
                )
            }

            VisualSearchMode.SIMILAR -> {
                val bmp = extractor.decodeUprightBitmap(uri, maxDimPx = 512)
                    ?: return@withContext VisualSearchResponse(emptyList(), modelNotice = "Couldn’t decode reference image.", elapsedMs = elapsed(startMs))
                try {
                    val siglipVec = onnxEngine.embedPhotoImage(bmp)
                    if (siglipVec != null) {
                        val stored = dao.getEmbeddingsForPack(OnnxEmbeddingEngine.SIGLIP_PACK_ID)
                            .map { Triple(it.itemId, it.vectorInt8, it.scale) }
                        if (stored.isNotEmpty()) {
                            val byId = allItems.associateBy { it.itemId }
                            // Calibrated in Python onnxruntime: SigLIP i2i similar ~0.95 vs unrelated ~0.79
                            val hits = QuantizedVectorMath.topK(siglipVec, stored, limit = 40, minSimilarity = 0.80f)
                                .mapNotNull { (id, sim) ->
                                    val item = byId[id] ?: return@mapNotNull null
                                    VisualSearchResult(
                                        item = item,
                                        evidenceLabel = "Visual match",
                                        detailText = "On-device SigLIP similarity",
                                        sortScore = sim.toDouble(),
                                        isSemanticMatch = true,
                                    )
                                }
                            return@withContext VisualSearchResponse(hits, elapsedMs = elapsed(startMs))
                        }
                    }

                    // Perceptual dHash64 fallback only while initial SigLIP indexing is still finishing
                    val refHash = Phase2MediaTools.computeDHash64Hex(bmp)
                    val matches = images.mapNotNull { item ->
                        val otherHash = item.fingerprint.perceptualHashHex ?: return@mapNotNull null
                        val bits = otherHash.toULongOrNull(16)?.countOneBits() ?: return@mapNotNull null
                        if (bits !in 6..58) return@mapNotNull null
                        val dist = DuplicateClassifier.hammingDistanceHex64(refHash, otherHash)
                        if (dist <= DuplicateClassifier.SIMILAR_MAX_DISTANCE) {
                            VisualSearchResult(
                                item = item,
                                evidenceLabel = "Perceptual match",
                                detailText = "Layout distance $dist of 64 bits",
                                sortScore = (64 - dist).toDouble(),
                                isSemanticMatch = false,
                            )
                        } else null
                    }.sortedByDescending { it.sortScore }
                    VisualSearchResponse(
                        results = matches,
                        modelNotice = "Built-in visual index is still warming up. Showing perceptual matches for now.",
                        elapsedMs = elapsed(startMs),
                    )
                } finally {
                    bmp.recycle()
                }
            }
        }
    }

    private fun elapsed(startMs: Long): Long = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
}
