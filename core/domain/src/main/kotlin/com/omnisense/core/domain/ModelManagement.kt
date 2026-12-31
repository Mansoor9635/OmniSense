package com.omnisense.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ModelCapability {
    @SerialName("text_embedding") TEXT_EMBEDDING,
    @SerialName("vision_embedding") VISION_EMBEDDING,
}

@Serializable
enum class InferenceRuntime {
    @SerialName("onnx_runtime") ONNX_RUNTIME,
}

@Serializable
enum class Accelerator {
    @SerialName("cpu") CPU,
}

@Serializable
enum class DeviceTier(val displayLabel: String, val summary: String) {
    TIER_A_CORE(
        "Core offline search",
        "Filename, app, settings, OCR, PDF, ZIP, and duplicate search work completely offline.",
    ),
    TIER_B_ENHANCED(
        "Full built-in AI search",
        "Built-in photo description search and smart meaning search run locally on your device.",
    ),
    TIER_D_ADVANCED(
        "High-headroom AI search",
        "Plenty of memory for fast local photo, screenshot, and document understanding.",
    ),
}

@Serializable
data class ModelArtifact(
    val fileName: String,
    val assetPath: String,
    val sizeBytes: Long,
    val sha256Hex: String,
)

@Serializable
data class CompatibilityRules(
    val minSdk: Int = 26,
    val minTotalRamBytes: Long = 2L * 1024 * 1024 * 1024,
    val recommendedRamBytes: Long = 4L * 1024 * 1024 * 1024,
    val supportedAbis: Set<String> = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"),
)

@Serializable
data class ModelDescriptor(
    val id: String,
    val version: String,
    val displayName: String,
    val shortDescription: String,
    val capabilities: Set<ModelCapability>,
    val runtime: InferenceRuntime,
    val bundledSizeBytes: Long,
    val embeddingDim: Int,
    val licenseIdentifier: String,
    val licenseUrl: String,
    val sourceModelName: String,
    val artifacts: List<ModelArtifact>,
    val compatibilityRules: CompatibilityRules = CompatibilityRules(),
)

enum class ModelLifecycleState {
    Initializing,
    Ready,
    InsufficientStorage,
    UnsupportedDevice,
    InitializationFailed,
}

data class DeviceCapabilitySnapshot(
    val sdkInt: Int,
    val primaryAbi: String,
    val supportedAbis: List<String>,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val freeStorageBytes: Long,
    val isLowRamDevice: Boolean,
    val isThermalThrottling: Boolean = false,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
)

enum class CompatibilityStatus {
    SUPPORTED,
    SUPPORTED_WITH_WARNING,
    INSUFFICIENT_STORAGE,
    UNSUPPORTED_DEVICE,
}

data class CompatibilityVerdict(
    val status: CompatibilityStatus,
    val deviceTier: DeviceTier,
    val headline: String,
    val detail: String,
    val missingStorageBytes: Long = 0L,
)

object DeviceCompatibilityEvaluator {
    private const val GB = 1024L * 1024L * 1024L

    fun classifyTier(snapshot: DeviceCapabilitySnapshot): DeviceTier {
        val has64Bit = snapshot.supportedAbis.any { it == "arm64-v8a" || it == "x86_64" }
        return when {
            !has64Bit || snapshot.isLowRamDevice || snapshot.totalRamBytes < 3L * GB -> DeviceTier.TIER_A_CORE
            snapshot.totalRamBytes >= 8L * GB && snapshot.availableRamBytes >= 2L * GB -> DeviceTier.TIER_D_ADVANCED
            else -> DeviceTier.TIER_B_ENHANCED
        }
    }

    fun evaluate(descriptor: ModelDescriptor, snapshot: DeviceCapabilitySnapshot): CompatibilityVerdict {
        val tier = classifyTier(snapshot)
        val rules = descriptor.compatibilityRules
        if (snapshot.sdkInt < rules.minSdk) {
            return CompatibilityVerdict(
                CompatibilityStatus.UNSUPPORTED_DEVICE,
                tier,
                "Requires a newer Android version",
                "Requires Android 8.0+ (API ${rules.minSdk}).",
            )
        }
        val requiredBytes = descriptor.bundledSizeBytes + 32L * 1024L * 1024L
        if (snapshot.freeStorageBytes < requiredBytes) {
            return CompatibilityVerdict(
                CompatibilityStatus.INSUFFICIENT_STORAGE,
                tier,
                "Low storage for local search cache",
                "Free up a bit of space so OmniSense can unpack its built-in offline engine.",
                missingStorageBytes = requiredBytes - snapshot.freeStorageBytes,
            )
        }
        if (snapshot.isLowRamDevice || snapshot.totalRamBytes < rules.minTotalRamBytes) {
            return CompatibilityVerdict(
                CompatibilityStatus.SUPPORTED_WITH_WARNING,
                tier,
                "Limited memory on this device",
                "Background visual indexing may run slower; filename, OCR, and PDF search stay fast.",
            )
        }
        if (snapshot.isThermalThrottling) {
            return CompatibilityVerdict(
                CompatibilityStatus.SUPPORTED_WITH_WARNING,
                tier,
                "Device is warm",
                "Background indexing slows down automatically while your phone cools off.",
            )
        }
        return CompatibilityVerdict(
            CompatibilityStatus.SUPPORTED,
            tier,
            "Built in · Ready offline",
            "Preloaded inside OmniSense with zero downloads and zero internet access.",
        )
    }
}

/**
 * Built-in commercial-safe offline AI models preloaded inside app/src/main/assets/models/.
 * Zero separate downloads, zero internet permission, zero non-commercial weights.
 */
object CentralModelRegistry {
    val SIGLIP_BASE_P16_224 = ModelDescriptor(
        id = "siglip_base_p16_224",
        version = "1.0.0",
        displayName = "Photo Search by Description",
        shortDescription = "Find photos and screenshots by describing them (e.g. “dog on beach”, “receipt”, “sunset mountains”) — 4× finer Patch16 detail than CLIP ViT-B/32.",
        capabilities = setOf(ModelCapability.VISION_EMBEDDING, ModelCapability.TEXT_EMBEDDING),
        runtime = InferenceRuntime.ONNX_RUNTIME,
        bundledSizeBytes = 94_098_362L + 110_982_791L + 928_069L,
        embeddingDim = 768,
        licenseIdentifier = "Apache-2.0",
        licenseUrl = "https://huggingface.co/google/siglip-base-patch16-224",
        sourceModelName = "google/siglip-base-patch16-224 (ONNX uint8)",
        artifacts = listOf(
            ModelArtifact(
                fileName = "vision_model.onnx",
                assetPath = "models/siglip_b16/vision_model.onnx",
                sizeBytes = 94_098_362L,
                sha256Hex = "ee55b2cf8a596650a2912b9e564ff4b50119228e19ae68d6fb93ca932fb782be",
            ),
            ModelArtifact(
                fileName = "text_model.onnx",
                assetPath = "models/siglip_b16/text_model.onnx",
                sizeBytes = 110_982_791L,
                sha256Hex = "b671f0b2147f4830ea60ec1094b41c3e0551b475f28a5d4b5fb91e6778109f86",
            ),
            ModelArtifact(
                fileName = "siglip_vocab.tsv",
                assetPath = "models/siglip_b16/siglip_vocab.tsv",
                sizeBytes = 928_069L,
                sha256Hex = "07aa6f9d76c3f171ba134ae4d4b12bbe13ea510d2aa4697a806a52d340dab99d",
            ),
        ),
    )

    val BGE_SMALL_EN_V15 = ModelDescriptor(
        id = "bge_small_en_v15",
        version = "1.0.0",
        displayName = "Smart Document & Note Search",
        shortDescription = "Find PDFs, notes, code, and screenshot text by meaning even when exact words differ.",
        capabilities = setOf(ModelCapability.TEXT_EMBEDDING),
        runtime = InferenceRuntime.ONNX_RUNTIME,
        bundledSizeBytes = 33_760_831L + 231_508L,
        embeddingDim = 384,
        licenseIdentifier = "MIT",
        licenseUrl = "https://huggingface.co/BAAI/bge-small-en-v1.5",
        sourceModelName = "BAAI/bge-small-en-v1.5 (ONNX int8)",
        artifacts = listOf(
            ModelArtifact(
                fileName = "model.onnx",
                assetPath = "models/bge_small/model.onnx",
                sizeBytes = 33_760_831L,
                sha256Hex = "bf64d05457cb391fa88d045faf5927a15ea36d96228ddf23ea970087afdc1197",
            ),
            ModelArtifact(
                fileName = "vocab.txt",
                assetPath = "models/bge_small/vocab.txt",
                sizeBytes = 231_508L,
                sha256Hex = "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3",
            ),
        ),
    )

    val ALL: List<ModelDescriptor> = listOf(
        SIGLIP_BASE_P16_224,
        BGE_SMALL_EN_V15,
    )

    fun findById(id: String): ModelDescriptor? = ALL.firstOrNull { it.id == id }
}

enum class ErrorCode {
    INSUFFICIENT_STORAGE,
    UNSUPPORTED_HARDWARE,
    MODEL_INIT_FAILED,
    PERMISSION_DENIED,
    ACCESS_REVOKED,
    FILE_MISSING,
    UNSUPPORTED_FILE,
    INVALID_INPUT,
    EXPORT_FAILED,
    DATABASE_ERROR,
    INDEXING_FAILED,
    CANCELLED,
    UNKNOWN,
}

data class UserFacingError(
    val code: ErrorCode,
    val title: String,
    val message: String,
    val recoveryLabel: String? = null,
    val retryable: Boolean = false,
) {
    companion object {
        fun fromCode(code: ErrorCode, detail: String? = null): UserFacingError = when (code) {
            ErrorCode.INSUFFICIENT_STORAGE -> UserFacingError(code, "Not enough storage", detail ?: "Free up space on this device and try again.", "Check storage", true)
            ErrorCode.UNSUPPORTED_HARDWARE -> UserFacingError(code, "Limited support on this device", detail ?: "Filename, OCR, and PDF search remain available.", null, false)
            ErrorCode.MODEL_INIT_FAILED -> UserFacingError(code, "Couldn't prepare built-in search", detail ?: "Try restarting OmniSense or refreshing the index.", "Retry", true)
            ErrorCode.PERMISSION_DENIED -> UserFacingError(code, "Access wasn't granted", detail ?: "You can continue using OmniSense or choose specific files instead.", "Choose files", false)
            ErrorCode.ACCESS_REVOKED -> UserFacingError(code, "Access to this folder has changed", detail ?: "Reconnect the folder to continue searching its contents.", "Reconnect folder", true)
            ErrorCode.FILE_MISSING -> UserFacingError(code, "File not found", detail ?: "This file may have been moved or deleted.", "Refresh", true)
            ErrorCode.UNSUPPORTED_FILE -> UserFacingError(code, "Unsupported file format", detail ?: "This file type can't be previewed here.", null, false)
            ErrorCode.INVALID_INPUT -> UserFacingError(code, "Check your input", detail ?: "Enter a short query to continue.", null, false)
            ErrorCode.EXPORT_FAILED -> UserFacingError(code, "Couldn't save the image", detail ?: "Check available storage and try saving again.", "Try again", true)
            ErrorCode.DATABASE_ERROR -> UserFacingError(code, "Your search index couldn't be updated", detail ?: "Try refreshing the index in Search locations.", "Refresh", true)
            ErrorCode.INDEXING_FAILED -> UserFacingError(code, "Some content couldn't be analyzed", detail ?: "Other files remain searchable.", "Retry", true)
            ErrorCode.CANCELLED -> UserFacingError(code, "Cancelled", detail ?: "Stopped before finishing.", "Start again", true)
            ErrorCode.UNKNOWN -> UserFacingError(code, "Something went wrong", detail ?: "Try again in a moment.", "Try again", true)
        }
    }
}

data class ModelManagerEntry(
    val descriptor: ModelDescriptor,
    val state: ModelLifecycleState,
    val compatibility: CompatibilityVerdict,
    val installedSizeBytes: Long = 0L,
    val indexedCount: Int = 0,
    val totalEligibleCount: Int = 0,
    val error: UserFacingError? = null,
)

data class SmartIndexProgress(
    val isPreparingEngine: Boolean = false,
    val isPhotoIndexing: Boolean = false,
    val photosIndexed: Int = 0,
    val photosTotal: Int = 0,
    val isTextIndexing: Boolean = false,
    val textsIndexed: Int = 0,
    val textsTotal: Int = 0,
) {
    val isRunning: Boolean
        get() = isPreparingEngine || isPhotoIndexing || isTextIndexing
}

interface ModelManagerRepository {
    fun observeEntries(): Flow<List<ModelManagerEntry>>
    fun observeDeviceCapabilities(): Flow<DeviceCapabilitySnapshot>
    fun observeSmartIndexProgress(): Flow<SmartIndexProgress>
    fun ensureBuiltInModelsAndIndex(forceRescan: Boolean = false)
}
