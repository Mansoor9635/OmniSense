package com.omnisense.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.CompatibilityStatus
import com.omnisense.core.domain.CreationQuality
import com.omnisense.core.domain.CreationStyle
import com.omnisense.core.domain.DeviceCapabilitySnapshot
import com.omnisense.core.domain.DeviceCompatibilityEvaluator
import com.omnisense.core.domain.DownloadProgress
import com.omnisense.core.domain.ErrorCode
import com.omnisense.core.domain.GeneratedCreation
import com.omnisense.core.domain.GenerationUiState
import com.omnisense.core.domain.ImageGenerationRepository
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.ModelCapability
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerEntry
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.PhotoEmbeddingProgress
import com.omnisense.core.domain.QuantizedVectorMath
import com.omnisense.core.domain.UserFacingError
import com.omnisense.core.media.DocumentTextExtractor
import com.omnisense.core.ml.DeviceCapabilityProfiler
import com.omnisense.core.ml.MediaPipeImageGenEngine
import com.omnisense.core.ml.ModelDownloadManager
import com.omnisense.core.ml.OnnxEmbeddingEngine
import com.omnisense.data.database.InstalledModelEntity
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class ModelManagerRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("model_downloads_enabled") override val downloadsSupported: Boolean,
    private val dao: OmniSenseDao,
    private val capabilityProfiler: DeviceCapabilityProfiler,
    private val extractor: DocumentTextExtractor,
    private val onnxEngine: OnnxEmbeddingEngine,
    private val imageGenEngine: MediaPipeImageGenEngine,
) : ModelManagerRepository {

    private val modelsRoot: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    private val downloader by lazy {
        ModelDownloadManager(
            modelsRoot = modelsRoot,
            freeSpaceProvider = { f -> capabilityProfiler.capture(f).freeStorageBytes },
        )
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runtimeStates = MutableStateFlow<Map<String, Pair<ModelLifecycleState, DownloadProgress>>>(emptyMap())
    private val runtimeErrors = MutableStateFlow<Map<String, UserFacingError>>(emptyMap())
    private val capFlow = MutableStateFlow(capabilityProfiler.capture())
    private val _photoEmbedProgress = MutableStateFlow(PhotoEmbeddingProgress())

    @Volatile
    private var photoEmbedJob: Job? = null

    override fun observeDeviceCapabilities(): Flow<DeviceCapabilitySnapshot> = capFlow.asStateFlow()
    override fun observePhotoEmbeddingProgress(): Flow<PhotoEmbeddingProgress> = _photoEmbedProgress.asStateFlow()

    override fun observeEntries(): Flow<List<ModelManagerEntry>> =
        combine(dao.observeInstalledModels(), runtimeStates, runtimeErrors, capFlow) { dbRows, states, errors, caps ->
            val freshCaps = capabilityProfiler.capture()
            val byId = dbRows.associateBy { it.packId }
            CentralModelRegistry.ALL.map { spec ->
                val row = byId[spec.id]
                val verifiedDir = downloader.installedDirectory(spec.id, spec.version)
                val localFileOk = row != null && File(row.localPath).exists()
                val installedOk = verifiedDir != null || localFileOk
                val compat = DeviceCompatibilityEvaluator.evaluate(spec, freshCaps)

                if (installedOk && spec.capabilities.any { it == ModelCapability.TEXT_EMBEDDING || it == ModelCapability.VISION_EMBEDDING }) {
                    val path = verifiedDir?.absolutePath ?: row!!.localPath
                    val wasClipReady = onnxEngine.isClipReady
                    onnxEngine.registerInstalledPack(
                        packId = spec.id,
                        localPath = path,
                        isVision = ModelCapability.VISION_EMBEDDING in spec.capabilities,
                    )
                    if (!wasClipReady && spec.id == CentralModelRegistry.CLIP_VIT_B32.id && onnxEngine.isClipReady) {
                        triggerPhotoEmbeddingIndex()
                    }
                }

                val activeStatePair = states[spec.id]
                val state = when {
                    activeStatePair != null -> activeStatePair.first
                    installedOk -> ModelLifecycleState.Ready
                    compat.status == CompatibilityStatus.UNSUPPORTED_DEVICE -> ModelLifecycleState.UnsupportedDevice
                    compat.status == CompatibilityStatus.INSUFFICIENT_STORAGE -> ModelLifecycleState.InsufficientStorage
                    else -> ModelLifecycleState.AvailableForDownload
                }
                val installedBytes = when {
                    verifiedDir != null -> verifiedDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                    row != null && localFileOk -> row.sizeBytes
                    else -> 0L
                }
                ModelManagerEntry(
                    descriptor = spec,
                    state = state,
                    compatibility = compat,
                    progress = activeStatePair?.second ?: DownloadProgress(),
                    installedSizeBytes = installedBytes,
                    installedVersion = if (installedOk) spec.version else null,
                    verifiedSha256Hex = if (installedOk) (row?.sha256Hex ?: spec.artifacts.firstOrNull()?.sha256Hex) else null,
                    error = errors[spec.id],
                )
            }
        }

    override suspend fun startOrResumeDownload(modelId: String, allowMetered: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!downloadsSupported) {
                return@withContext Result.failure(UnsupportedOperationException("This air-gapped offline edition cannot download models automatically."))
            }
            val spec = CentralModelRegistry.findById(modelId)
                ?: return@withContext Result.failure(IllegalArgumentException("Unknown model"))

            val caps = capabilityProfiler.capture()
            capFlow.value = caps
            val compat = DeviceCompatibilityEvaluator.evaluate(spec, caps)
            if (compat.status == CompatibilityStatus.UNSUPPORTED_DEVICE) {
                setError(modelId, ModelLifecycleState.UnsupportedDevice, UserFacingError.fromCode(ErrorCode.UNSUPPORTED_HARDWARE, compat.detail))
                return@withContext Result.failure(IllegalStateException(compat.detail))
            }
            if (compat.status == CompatibilityStatus.INSUFFICIENT_STORAGE) {
                setError(modelId, ModelLifecycleState.InsufficientStorage, UserFacingError.fromCode(ErrorCode.INSUFFICIENT_STORAGE, compat.detail))
                return@withContext Result.failure(IllegalStateException(compat.detail))
            }
            if (!caps.isNetworkConnected) {
                setError(modelId, ModelLifecycleState.WaitingForNetwork, UserFacingError.fromCode(ErrorCode.NETWORK_UNAVAILABLE))
                return@withContext Result.failure(IllegalStateException("No internet connection"))
            }
            if (caps.isMeteredNetwork && !allowMetered) {
                setError(modelId, ModelLifecycleState.WaitingForWifi, UserFacingError.fromCode(ErrorCode.NETWORK_UNAVAILABLE, "Waiting for Wi-Fi. Tap Use mobile data to continue."))
                return@withContext Result.failure(IllegalStateException("Metered network"))
            }

            clearError(modelId)
            runtimeStates.update { it + (modelId to (ModelLifecycleState.Queued to DownloadProgress(0L, spec.downloadSizeBytes))) }

            val outcome = downloader.downloadAndInstall(spec) { st, prog ->
                runtimeStates.update { it + (modelId to (st to prog)) }
            }

            when (outcome) {
                is ModelDownloadManager.DownloadOutcome.Installed -> {
                    val receipt = outcome.receipt
                    dao.upsertInstalledModel(
                        InstalledModelEntity(
                            packId = modelId,
                            state = "VERIFIED",
                            localPath = receipt.installDir.absolutePath,
                            sizeBytes = receipt.totalInstalledBytes,
                            sha256Hex = receipt.primarySha256Hex,
                            installedEpochMs = System.currentTimeMillis(),
                        )
                    )
                    if (ModelCapability.TEXT_EMBEDDING in spec.capabilities || ModelCapability.VISION_EMBEDDING in spec.capabilities) {
                        onnxEngine.registerInstalledPack(modelId, receipt.installDir.absolutePath, ModelCapability.VISION_EMBEDDING in spec.capabilities)
                    }
                    if (modelId == CentralModelRegistry.CLIP_VIT_B32.id) {
                        triggerPhotoEmbeddingIndex()
                    }
                    runtimeStates.update { it - modelId }
                    Result.success(Unit)
                }
                is ModelDownloadManager.DownloadOutcome.Paused -> {
                    runtimeStates.update { it + (modelId to (ModelLifecycleState.Paused to outcome.progress)) }
                    Result.success(Unit)
                }
                ModelDownloadManager.DownloadOutcome.Cancelled -> {
                    runtimeStates.update { it - modelId }
                    Result.success(Unit)
                }
                is ModelDownloadManager.DownloadOutcome.Failed -> {
                    setError(modelId, outcome.state, outcome.error)
                    Result.failure(IllegalStateException(outcome.error.message))
                }
            }
        }

    override fun pauseDownload(modelId: String) {
        downloader.requestPause(modelId)
    }

    override fun cancelDownload(modelId: String) {
        downloader.requestCancel(modelId)
        runtimeStates.update { it - modelId }
    }

    override suspend fun removeModel(modelId: String) = withContext(Dispatchers.IO) {
        if (modelId == CentralModelRegistry.CLIP_VIT_B32.id) {
            photoEmbedJob?.cancel()
            photoEmbedJob = null
            _photoEmbedProgress.value = PhotoEmbeddingProgress()
        }
        downloader.removeInstalled(modelId)
        if (modelId == CentralModelRegistry.SD15_MEDIAPIPE.id) {
            imageGenEngine.release()
        } else {
            onnxEngine.unregisterPack(modelId)
        }
        dao.deleteInstalledModel(modelId)
        dao.clearEmbeddingsForPack(modelId)
        runtimeStates.update { it - modelId }
        clearError(modelId)
        Unit
    }

    override suspend fun importLocalFile(modelId: String, uriString: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val spec = CentralModelRegistry.findById(modelId)
                ?: return@withContext Result.failure(IllegalArgumentException("Unknown model"))
            val dir = File(modelsRoot, "installed/$modelId/${spec.version}").apply { mkdirs() }
            val temp = File(dir, "import.tmp")
            val dest = File(dir, spec.artifacts.firstOrNull()?.fileName ?: "model.onnx")
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                    temp.outputStream().buffered().use { out -> input.copyTo(out) }
                } ?: error("Couldn't read selected file")
                val sha = OnnxEmbeddingEngine.computeFileSha256Hex(temp)
                if (!dest.name.endsWith(".zip")) {
                    val valid = onnxEngine.validateOnnxFile(temp)
                    if (valid.isFailure) {
                        temp.delete()
                        error("Selected file is not a compatible model.")
                    }
                }
                if (dest.exists()) dest.delete()
                temp.renameTo(dest)
                File(dir, ".verified").writeText("$modelId:${spec.version}:$sha")
                dao.upsertInstalledModel(
                    InstalledModelEntity(modelId, "UNVERIFIED_LOCAL", dir.absolutePath, dest.length(), sha, System.currentTimeMillis())
                )
                if (ModelCapability.TEXT_EMBEDDING in spec.capabilities || ModelCapability.VISION_EMBEDDING in spec.capabilities) {
                    onnxEngine.registerInstalledPack(modelId, dir.absolutePath, ModelCapability.VISION_EMBEDDING in spec.capabilities)
                }
                runtimeStates.update { it - modelId }
            }.onFailure {
                if (temp.exists()) temp.delete()
            }
        }

    override fun getInstalledDirectory(modelId: String): String? {
        val spec = CentralModelRegistry.findById(modelId) ?: return null
        return downloader.installedDirectory(modelId, spec.version)?.absolutePath
    }

    override fun triggerPhotoEmbeddingIndex() {
        val clipDir = getInstalledDirectory(CentralModelRegistry.CLIP_VIT_B32.id) ?: return
        onnxEngine.registerInstalledPack(CentralModelRegistry.CLIP_VIT_B32.id, clipDir, isVision = true)
        if (!onnxEngine.isClipReady || photoEmbedJob?.isActive == true) return
        photoEmbedJob = repoScope.launch {
            val packId = CentralModelRegistry.CLIP_VIT_B32.id
            val existingIds = dao.getEmbeddingsForPack(packId).map { it.itemId }.toHashSet()
            val images = dao.getAllItems().filter {
                (it.kind == ItemKind.IMAGE.name || it.kind == ItemKind.SCREENSHOT.name) &&
                    !it.localUri.isNullOrBlank() &&
                    it.itemId !in existingIds
            }
            if (images.isEmpty()) {
                _photoEmbedProgress.value = PhotoEmbeddingProgress(isRunning = false, indexedCount = existingIds.size, totalCount = existingIds.size)
                return@launch
            }
            val total = existingIds.size + images.size
            var done = existingIds.size
            val t0 = System.currentTimeMillis()
            var newlyEmbedded = 0
            _photoEmbedProgress.value = PhotoEmbeddingProgress(isRunning = true, indexedCount = done, totalCount = total)
            try {
                for (ent in images) {
                    currentCoroutineContext().ensureActive()
                    val uri = runCatching { Uri.parse(ent.localUri) }.getOrNull() ?: continue
                    val bmp = extractor.decodeUprightBitmap(uri, maxDimPx = 320)
                    if (bmp != null) {
                        try {
                            val vec = onnxEngine.embedClipImage(bmp)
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
                                newlyEmbedded++
                            }
                        } finally {
                            bmp.recycle()
                        }
                    }
                    done++
                    _photoEmbedProgress.value = PhotoEmbeddingProgress(isRunning = true, indexedCount = done, totalCount = total)
                }
                val dt = System.currentTimeMillis() - t0
                val avg = if (newlyEmbedded > 0) dt / newlyEmbedded else 0L
                Log.i("OmniSenseClip", "Embedded $newlyEmbedded photos in ${dt}ms (avg ${avg}ms/photo, total=${done})")
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                _photoEmbedProgress.value = PhotoEmbeddingProgress(isRunning = false, indexedCount = done, totalCount = total)
            }
        }
    }

    private fun setError(modelId: String, state: ModelLifecycleState, error: UserFacingError) {
        runtimeStates.update { it + (modelId to (state to DownloadProgress())) }
        runtimeErrors.update { it + (modelId to error) }
    }

    private fun clearError(modelId: String) {
        runtimeErrors.update { it - modelId }
    }
}

@Serializable
private data class PersistedCreation(
    val id: String,
    val prompt: String,
    val styleLabel: String,
    val seed: Int,
    val steps: Int,
    val width: Int,
    val height: Int,
    val filePath: String,
    val createdEpochMs: Long,
    val modelId: String,
)

@Singleton
class ImageGenerationRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelManager: ModelManagerRepository,
    private val imageGenEngine: MediaPipeImageGenEngine,
) : ImageGenerationRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private val creationsDir: File
        get() = File(context.filesDir, "creations").apply { mkdirs() }
    private val manifestFile: File
        get() = File(creationsDir, "manifest.json")

    private val _state = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    private val _creations = MutableStateFlow(loadCreations())

    @Volatile
    private var activeJob: Job? = null

    override val isEngineCompiled: Boolean
        get() = imageGenEngine.isAbiSupported

    override val isModelReady: Boolean
        get() = modelManager.getInstalledDirectory(CentralModelRegistry.SD15_MEDIAPIPE.id) != null

    override fun observeState(): Flow<GenerationUiState> = _state.asStateFlow()
    override fun observeRecentCreations(): Flow<List<GeneratedCreation>> = _creations.asStateFlow()

    override suspend fun generate(
        prompt: String,
        style: CreationStyle,
        quality: CreationQuality,
        seed: Int?,
    ): Result<GeneratedCreation> {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            val err = UserFacingError.fromCode(ErrorCode.INVALID_INPUT, "Describe what you want to create.")
            _state.value = GenerationUiState.Error(err)
            return Result.failure(IllegalArgumentException(err.message))
        }
        val modelDir = modelManager.getInstalledDirectory(CentralModelRegistry.SD15_MEDIAPIPE.id)
        if (modelDir == null) {
            val err = UserFacingError.fromCode(ErrorCode.MODEL_INIT_FAILED, "Set up image creation first.")
            _state.value = GenerationUiState.Error(err)
            return Result.failure(IllegalStateException(err.message))
        }
        if (activeJob?.isActive == true) {
            return Result.failure(IllegalStateException("An image is already being created."))
        }

        val fullPrompt = trimmed + style.promptSuffix
        val resolvedSeed = seed ?: Random.nextInt(1, Int.MAX_VALUE)

        activeJob = currentCoroutineContext()[Job]
        _state.value = GenerationUiState.Preparing("Getting everything ready")
        return try {
            val res = imageGenEngine.generate(
                installRoot = File(modelDir),
                prompt = fullPrompt,
                steps = quality.steps,
                seed = resolvedSeed,
                onStage = { stage, prog -> _state.value = GenerationUiState.Running(stage, prog) },
            )
            val bmp = res.getOrElse { throw it }
            _state.value = GenerationUiState.Running("Saving your creation", 1f)
            val saved = withContext(Dispatchers.IO) {
                val id = UUID.randomUUID().toString().take(12)
                val outFile = File(creationsDir, "creation_$id.png")
                outFile.outputStream().buffered().use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                val item = GeneratedCreation(
                    id = id,
                    prompt = trimmed,
                    styleLabel = style.label,
                    seed = resolvedSeed,
                    steps = quality.steps,
                    width = bmp.width,
                    height = bmp.height,
                    filePath = outFile.absolutePath,
                    createdEpochMs = System.currentTimeMillis(),
                    modelId = CentralModelRegistry.SD15_MEDIAPIPE.id,
                )
                bmp.recycle()
                val updated = listOf(item) + _creations.value
                persistCreations(updated)
                _creations.value = updated
                item
            }
            _state.value = GenerationUiState.Success(saved)
            Result.success(saved)
        } catch (ce: CancellationException) {
            _state.value = GenerationUiState.Cancelled
            throw ce
        } catch (oom: OutOfMemoryError) {
            Log.e("OmniSenseImageGen", "Out of memory during generation", oom)
            val err = UserFacingError.fromCode(ErrorCode.OUT_OF_MEMORY)
            _state.value = GenerationUiState.Error(err)
            Result.failure(oom)
        } catch (t: Throwable) {
            Log.e("OmniSenseImageGen", "Generation repository error: ${t::class.java.name}: ${t.message}", t)
            val err = UserFacingError.fromCode(ErrorCode.INFERENCE_FAILED)
            _state.value = GenerationUiState.Error(err)
            Result.failure(t)
        } finally {
            activeJob = null
        }
    }

    override fun cancel() {
        activeJob?.cancel()
    }

    override suspend fun deleteCreation(id: String) = withContext(Dispatchers.IO) {
        val current = _creations.value
        val target = current.firstOrNull { it.id == id } ?: return@withContext
        File(target.filePath).delete()
        val updated = current.filterNot { it.id == id }
        persistCreations(updated)
        _creations.value = updated
        if ((_state.value as? GenerationUiState.Success)?.creation?.id == id) {
            _state.value = GenerationUiState.Idle
        }
    }

    private fun loadCreations(): List<GeneratedCreation> {
        if (!manifestFile.isFile) return emptyList()
        return runCatching {
            val raw = json.decodeFromString(ListSerializer(PersistedCreation.serializer()), manifestFile.readText())
            raw.filter { File(it.filePath).isFile }.map {
                GeneratedCreation(it.id, it.prompt, it.styleLabel, it.seed, it.steps, it.width, it.height, it.filePath, it.createdEpochMs, it.modelId)
            }
        }.getOrDefault(emptyList())
    }

    private fun persistCreations(list: List<GeneratedCreation>) {
        val tmp = File(creationsDir, "manifest.tmp")
        val payload = list.map {
            PersistedCreation(it.id, it.prompt, it.styleLabel, it.seed, it.steps, it.width, it.height, it.filePath, it.createdEpochMs, it.modelId)
        }
        tmp.writeText(json.encodeToString(ListSerializer(PersistedCreation.serializer()), payload))
        if (!tmp.renameTo(manifestFile)) {
            tmp.copyTo(manifestFile, overwrite = true)
            tmp.delete()
        }
    }
}
