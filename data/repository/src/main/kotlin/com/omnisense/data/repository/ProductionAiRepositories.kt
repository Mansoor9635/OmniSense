package com.omnisense.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.DeviceCapabilitySnapshot
import com.omnisense.core.domain.DeviceCompatibilityEvaluator
import com.omnisense.core.domain.ErrorCode
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerEntry
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.QuantizedVectorMath
import com.omnisense.core.domain.SmartIndexProgress
import com.omnisense.core.domain.UserFacingError
import com.omnisense.core.media.DocumentTextExtractor
import com.omnisense.core.ml.DeviceCapabilityProfiler
import com.omnisense.core.ml.OnnxEmbeddingEngine
import com.omnisense.data.database.ItemEmbeddingEntity
import com.omnisense.data.database.OmniSenseDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelManagerRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: OmniSenseDao,
    private val capabilityProfiler: DeviceCapabilityProfiler,
    private val extractor: DocumentTextExtractor,
    private val onnxEngine: OnnxEmbeddingEngine,
) : ModelManagerRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val capFlow = MutableStateFlow(capabilityProfiler.capture())
    private val _progress = MutableStateFlow(SmartIndexProgress())
    private val initErrorFlow = MutableStateFlow<UserFacingError?>(null)

    @Volatile
    private var indexJob: Job? = null

    @Volatile
    private var cleanedLegacyClip = false

    override fun observeDeviceCapabilities(): Flow<DeviceCapabilitySnapshot> = capFlow.asStateFlow()
    override fun observeSmartIndexProgress(): Flow<SmartIndexProgress> = _progress.asStateFlow()

    override fun observeEntries(): Flow<List<ModelManagerEntry>> =
        combine(_progress, initErrorFlow, capFlow) { prog, initErr, _ ->
            val freshCaps = capabilityProfiler.capture()
            CentralModelRegistry.ALL.map { spec ->
                val compat = DeviceCompatibilityEvaluator.evaluate(spec, freshCaps)
                val ready = when (spec.id) {
                    CentralModelRegistry.SIGLIP_BASE_P16_224.id -> onnxEngine.isPhotoSearchReady
                    CentralModelRegistry.BGE_SMALL_EN_V15.id -> onnxEngine.isTextSearchReady
                    else -> false
                }
                val state = when {
                    ready -> ModelLifecycleState.Ready
                    initErr != null -> ModelLifecycleState.InitializationFailed
                    else -> ModelLifecycleState.Initializing
                }
                val (indexed, total) = when (spec.id) {
                    CentralModelRegistry.SIGLIP_BASE_P16_224.id -> prog.photosIndexed to prog.photosTotal
                    CentralModelRegistry.BGE_SMALL_EN_V15.id -> prog.textsIndexed to prog.textsTotal
                    else -> 0 to 0
                }
                ModelManagerEntry(
                    descriptor = spec,
                    state = state,
                    compatibility = compat,
                    installedSizeBytes = if (ready) spec.bundledSizeBytes else 0L,
                    indexedCount = indexed,
                    totalEligibleCount = total,
                    error = if (state == ModelLifecycleState.InitializationFailed) initErr else null,
                )
            }
        }

    override fun ensureBuiltInModelsAndIndex(forceRescan: Boolean) {
        if (indexJob?.isActive == true && !forceRescan) return
        if (forceRescan) indexJob?.cancel()
        indexJob = repoScope.launch {
            try {
                if (!onnxEngine.isPhotoSearchReady || !onnxEngine.isTextSearchReady) {
                    _progress.value = _progress.value.copy(isPreparingEngine = true)
                    val ok = onnxEngine.ensureBundledModelsReady()
                    if (!ok) {
                        initErrorFlow.value = UserFacingError.fromCode(
                            ErrorCode.MODEL_INIT_FAILED,
                            onnxEngine.lastInitError?.let { "Built-in engine unavailable ($it)." },
                        )
                        _progress.value = _progress.value.copy(isPreparingEngine = false)
                        return@launch
                    }
                    initErrorFlow.value = null
                    _progress.value = _progress.value.copy(isPreparingEngine = false)
                }

                if (!cleanedLegacyClip) {
                    cleanedLegacyClip = true
                    runCatching { dao.clearEmbeddingsForPack("clip_vit_b32_uint8") }
                    runCatching { dao.clearEmbeddingsForPack("all_minilm_l6_v2_int8") }
                    runCatching { dao.deleteInstalledModel("sd15_mediapipe_fp16") }
                    runCatching { dao.deleteInstalledModel("clip_vit_b32_uint8") }
                }

                indexPhotosWithSiglip(forceRescan)
                indexDocumentsWithBge(forceRescan)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Smart indexing failed: ${t::class.java.simpleName}: ${t.message}")
            } finally {
                val cur = _progress.value
                _progress.value = cur.copy(
                    isPreparingEngine = false,
                    isPhotoIndexing = false,
                    isTextIndexing = false,
                )
            }
        }
    }

    private suspend fun indexPhotosWithSiglip(forceRescan: Boolean) {
        val packId = OnnxEmbeddingEngine.SIGLIP_PACK_ID
        val existingIds = if (forceRescan) {
            dao.clearEmbeddingsForPack(packId)
            emptySet()
        } else {
            dao.getEmbeddingsForPack(packId).map { it.itemId }.toHashSet()
        }
        val images = dao.getAllItems().filter {
            (it.kind == ItemKind.IMAGE.name || it.kind == ItemKind.SCREENSHOT.name) &&
                !it.localUri.isNullOrBlank()
        }
        val pending = images.filter { it.itemId !in existingIds }
        val total = images.size
        var done = existingIds.intersect(images.map { it.itemId }.toSet()).size
        if (pending.isEmpty()) {
            _progress.value = _progress.value.copy(isPhotoIndexing = false, photosIndexed = done, photosTotal = total)
            return
        }
        val t0 = System.currentTimeMillis()
        var added = 0
        _progress.value = _progress.value.copy(isPhotoIndexing = true, photosIndexed = done, photosTotal = total)
        for (ent in pending) {
            currentCoroutineContext().ensureActive()
            val uri = runCatching { Uri.parse(ent.localUri) }.getOrNull() ?: continue
            val bmp = extractor.decodeUprightBitmap(uri, maxDimPx = 320)
            if (bmp != null) {
                try {
                    val vec = onnxEngine.embedPhotoImage(bmp)
                    if (vec != null) {
                        val q = QuantizedVectorMath.quantizeInt8(vec)
                        dao.upsertEmbedding(
                            ItemEmbeddingEntity(
                                itemId = ent.itemId,
                                packId = packId,
                                dim = vec.size,
                                vectorInt8 = q.data,
                                scale = q.scale,
                                createdEpochMs = System.currentTimeMillis(),
                            )
                        )
                        added++
                    }
                } finally {
                    bmp.recycle()
                }
            }
            done++
            _progress.value = _progress.value.copy(isPhotoIndexing = true, photosIndexed = done, photosTotal = total)
        }
        val dt = System.currentTimeMillis() - t0
        val avg = if (added > 0) dt / added else 0L
        Log.i(TAG, "SigLIP indexed $added photos in ${dt}ms (avg ${avg}ms/photo, total=$done/$total)")
        _progress.value = _progress.value.copy(isPhotoIndexing = false, photosIndexed = done, photosTotal = total)
    }

    private suspend fun indexDocumentsWithBge(forceRescan: Boolean) {
        val packId = OnnxEmbeddingEngine.BGE_PACK_ID
        val existingIds = if (forceRescan) {
            dao.clearEmbeddingsForPack(packId)
            emptySet()
        } else {
            dao.getEmbeddingsForPack(packId).map { it.itemId }.toHashSet()
        }
        val docs = dao.getAllItems().filter { ent ->
            when (ent.kind) {
                ItemKind.PDF.name,
                ItemKind.OFFICE_DOC.name,
                ItemKind.TEXT.name,
                ItemKind.CODE.name,
                ItemKind.SNIPPET.name -> true
                ItemKind.SCREENSHOT.name, ItemKind.IMAGE.name -> ent.hasText || ent.hasBarcode
                else -> false
            }
        }
        val pending = docs.filter { it.itemId !in existingIds }
        val total = docs.size
        var done = existingIds.intersect(docs.map { it.itemId }.toSet()).size
        if (pending.isEmpty()) {
            _progress.value = _progress.value.copy(isTextIndexing = false, textsIndexed = done, textsTotal = total)
            return
        }
        val t0 = System.currentTimeMillis()
        var added = 0
        _progress.value = _progress.value.copy(isTextIndexing = true, textsIndexed = done, textsTotal = total)
        for (ent in pending) {
            currentCoroutineContext().ensureActive()
            val bodySnippet = dao.getChunksForItem(ent.itemId)
                .joinToString("\n") { it.body }
                .take(1_200)
            val combined = buildString {
                append(ent.title)
                if (bodySnippet.isNotBlank()) {
                    append('\n')
                    append(bodySnippet)
                }
            }.trim()
            if (combined.length >= 4) {
                val vec = onnxEngine.embedBgeText(combined, isQuery = false)
                if (vec != null) {
                    val q = QuantizedVectorMath.quantizeInt8(vec)
                    dao.upsertEmbedding(
                        ItemEmbeddingEntity(
                            itemId = ent.itemId,
                            packId = packId,
                            dim = vec.size,
                            vectorInt8 = q.data,
                            scale = q.scale,
                            createdEpochMs = System.currentTimeMillis(),
                        )
                    )
                    added++
                }
            }
            done++
            _progress.value = _progress.value.copy(isTextIndexing = true, textsIndexed = done, textsTotal = total)
        }
        val dt = System.currentTimeMillis() - t0
        val avg = if (added > 0) dt / added else 0L
        Log.i(TAG, "BGE-small indexed $added items in ${dt}ms (avg ${avg}ms/item, total=$done/$total)")
        _progress.value = _progress.value.copy(isTextIndexing = false, textsIndexed = done, textsTotal = total)
    }

    companion object {
        private const val TAG = "OmniSenseAI"
    }
}
