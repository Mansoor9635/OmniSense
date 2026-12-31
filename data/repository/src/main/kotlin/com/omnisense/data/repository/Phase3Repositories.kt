package com.omnisense.data.repository

import android.content.Context
import android.net.Uri
import com.omnisense.core.domain.ApprovedModelCatalog
import com.omnisense.core.domain.DuplicateClassifier
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.ModelPackInfo
import com.omnisense.core.domain.ModelPackModality
import com.omnisense.core.domain.ModelPackRepository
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
import com.omnisense.data.database.InstalledModelEntity
import com.omnisense.data.database.OmniSenseDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelPackRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: OmniSenseDao,
    private val onnxEngine: OnnxEmbeddingEngine,
) : ModelPackRepository {

    private val modelsRoot: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    override fun observePacks(): Flow<List<ModelPackInfo>> =
        dao.observeInstalledModels().map { installed ->
            val byId = installed.associateBy { it.packId }
            ApprovedModelCatalog.ALL.map { spec ->
                val row = byId[spec.packId]
                if (row == null) {
                    ModelPackInfo(spec = spec, state = ModelPackState.NOT_INSTALLED)
                } else {
                    val fileExists = File(row.localPath).exists()
                    val st = if (!fileExists) {
                        ModelPackState.NOT_INSTALLED
                    } else {
                        runCatching { ModelPackState.valueOf(row.state) }.getOrDefault(ModelPackState.UNVERIFIED_LOCAL)
                    }
                    if (fileExists && (st == ModelPackState.VERIFIED || st == ModelPackState.UNVERIFIED_LOCAL)) {
                        onnxEngine.registerInstalledPack(
                            spec.packId,
                            row.localPath,
                            isVision = spec.modality == ModelPackModality.VISION_LANGUAGE,
                        )
                    }
                    ModelPackInfo(
                        spec = spec,
                        state = st,
                        installedSizeBytes = if (fileExists) row.sizeBytes else 0L,
                        computedSha256Hex = if (fileExists) row.sha256Hex else null,
                        installedEpochMs = row.installedEpochMs,
                        statusNote = when (st) {
                            ModelPackState.VERIFIED -> "SHA-256 verified offline"
                            ModelPackState.UNVERIFIED_LOCAL -> "Loaded locally (compare SHA-256 with publisher)"
                            ModelPackState.INCOMPATIBLE -> "ONNX graph could not be loaded"
                            else -> null
                        },
                    )
                }
            }
        }

    override suspend fun importLocalOnnxPack(packId: String, uriString: String): Result<ModelPackInfo> =
        withContext(Dispatchers.IO) {
            val spec = ApprovedModelCatalog.ALL.firstOrNull { it.packId == packId }
                ?: return@withContext Result.failure(IllegalArgumentException("Unknown model pack"))
            val packDir = File(modelsRoot, packId).apply { mkdirs() }
            val tempFile = File(packDir, "model.tmp")
            val destFile = File(packDir, "model.onnx")

            runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().buffered().use { out -> input.copyTo(out) }
                } ?: error("Couldn’t read selected file")

                if (tempFile.length() < 1_024L) {
                    tempFile.delete()
                    error("File is too small to be a valid ONNX model")
                }

                // Real streaming SHA-256 computation
                val sha = OnnxEmbeddingEngine.computeFileSha256Hex(tempFile)
                val expected = spec.expectedSha256Hex
                if (expected != null && !sha.equals(expected, ignoreCase = true)) {
                    tempFile.delete()
                    error("SHA-256 verification failed. Expected ${expected.take(12)}…, got ${sha.take(12)}…")
                }

                // Verify ONNX Runtime can parse the graph safely before committing
                val validation = onnxEngine.validateOnnxFile(tempFile)
                if (validation.isFailure) {
                    tempFile.delete()
                    error("Not a compatible ONNX model: ${validation.exceptionOrNull()?.message ?: "invalid format"}")
                }

                if (destFile.exists()) destFile.delete()
                tempFile.renameTo(destFile)

                val state = if (expected != null) ModelPackState.VERIFIED else ModelPackState.UNVERIFIED_LOCAL
                val now = System.currentTimeMillis()
                dao.upsertInstalledModel(
                    InstalledModelEntity(
                        packId = packId,
                        state = state.name,
                        localPath = destFile.absolutePath,
                        sizeBytes = destFile.length(),
                        sha256Hex = sha,
                        installedEpochMs = now,
                    )
                )
                onnxEngine.registerInstalledPack(
                    packId,
                    destFile.absolutePath,
                    isVision = spec.modality == ModelPackModality.VISION_LANGUAGE,
                )
                ModelPackInfo(
                    spec = spec,
                    state = state,
                    installedSizeBytes = destFile.length(),
                    computedSha256Hex = sha,
                    installedEpochMs = now,
                    statusNote = validation.getOrNull(),
                )
            }.onFailure {
                if (tempFile.exists()) tempFile.delete()
            }
        }

    override suspend fun removePack(packId: String): Unit = withContext(Dispatchers.IO) {
        onnxEngine.unregisterPack(packId)
        dao.deleteInstalledModel(packId)
        dao.clearEmbeddingsForPack(packId)
        File(modelsRoot, packId).deleteRecursively()
    }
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
                    val clipVec = if (onnxEngine.isClipReady) onnxEngine.embedClipImage(bmp) else null
                    if (clipVec != null) {
                        val stored = dao.getEmbeddingsForPack(OnnxEmbeddingEngine.CLIP_PACK_ID)
                            .map { Triple(it.itemId, it.vectorInt8, it.scale) }
                        if (stored.isNotEmpty()) {
                            val byId = allItems.associateBy { it.itemId }
                            val hits = QuantizedVectorMath.topK(clipVec, stored, limit = 40, minSimilarity = 0.55f)
                                .mapNotNull { (id, sim) ->
                                    val item = byId[id] ?: return@mapNotNull null
                                    VisualSearchResult(
                                        item = item,
                                        evidenceLabel = "Visual match",
                                        detailText = "On-device photo meaning match",
                                        sortScore = sim.toDouble(),
                                        isSemanticMatch = true,
                                    )
                                }
                            return@withContext VisualSearchResponse(hits, elapsedMs = elapsed(startMs))
                        }
                    }

                    val semanticVec = onnxEngine.embedImage(bmp)
                    if (semanticVec != null) {
                        val stored = dao.getEmbeddingsForPack("siglip2_base_int8")
                            .map { Triple(it.itemId, it.vectorInt8, it.scale) }
                        if (stored.isNotEmpty()) {
                            val byId = allItems.associateBy { it.itemId }
                            val hits = QuantizedVectorMath.topK(semanticVec, stored, limit = 40)
                                .mapNotNull { (id, sim) ->
                                    val item = byId[id] ?: return@mapNotNull null
                                    VisualSearchResult(
                                        item = item,
                                        evidenceLabel = "Visual similarity",
                                        detailText = "On-device SigLIP 2 match",
                                        sortScore = sim.toDouble(),
                                        isSemanticMatch = true,
                                    )
                                }
                            return@withContext VisualSearchResponse(hits, elapsedMs = elapsed(startMs))
                        }
                    }

                    // Honest fallback to perceptual dHash64 similarity — NEVER claims semantic AI match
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
                        modelNotice = "Showing perceptual matches only. Set up Photo Search by Description (147 MB) in AI models & storage for meaning-based visual search.",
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
