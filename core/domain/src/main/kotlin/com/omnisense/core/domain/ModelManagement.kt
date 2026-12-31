package com.omnisense.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ModelCapability {
    @SerialName("text_embedding") TEXT_EMBEDDING,
    @SerialName("vision_embedding") VISION_EMBEDDING,
    @SerialName("text_to_image") TEXT_TO_IMAGE,
    @SerialName("image_to_image") IMAGE_TO_IMAGE,
}

@Serializable
enum class InferenceRuntime {
    @SerialName("onnx_runtime") ONNX_RUNTIME,
    @SerialName("mediapipe_image_generator") MEDIAPIPE_IMAGE_GENERATOR,
}

@Serializable
enum class Accelerator {
    @SerialName("cpu") CPU,
    @SerialName("gpu") GPU,
    @SerialName("npu") NPU,
}

@Serializable
enum class DeviceTier(val displayLabel: String, val summary: String) {
    TIER_A_CORE(
        "Core search",
        "Instant filename, app, settings, OCR, PDF, ZIP, and duplicate search work offline.",
    ),
    TIER_B_ENHANCED(
        "Smart search",
        "Supports compact offline meaning-based search; larger packs need 4 GB+ RAM.",
    ),
    TIER_C_CREATIVE(
        "Creative AI",
        "Supports local image creation (Stable Diffusion 1.5, 512×512) with enough free storage.",
    ),
    TIER_D_ADVANCED(
        "Advanced creative",
        "Headroom for higher step counts and larger local model packs.",
    ),
}

@Serializable
data class ModelArtifact(
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256Hex: String,
    val isArchiveZip: Boolean = false,
    val required: Boolean = true,
)

@Serializable
data class CompatibilityRules(
    val minSdk: Int = 26,
    val minTotalRamBytes: Long = 3L * 1024 * 1024 * 1024,
    val recommendedRamBytes: Long = 4L * 1024 * 1024 * 1024,
    val minAvailableRamBytes: Long = 512L * 1024 * 1024,
    val supportedAbis: Set<String> = setOf("arm64-v8a", "x86_64"),
    val storageSafetyMultiplier: Double = 1.25,
)

@Serializable
data class ModelDescriptor(
    val id: String,
    val version: String,
    val displayName: String,
    val shortDescription: String,
    val capabilities: Set<ModelCapability>,
    val runtime: InferenceRuntime,
    val downloadSizeBytes: Long,
    val requiredStorageBytes: Long,
    val recommendedRamBytes: Long,
    val supportedAbis: Set<String>,
    val supportedAccelerators: Set<Accelerator>,
    val artifacts: List<ModelArtifact>,
    val licenseIdentifier: String,
    val licenseUrl: String,
    val licenseDisclosure: String? = null,
    val requiresLicenseAcceptance: Boolean = false,
    val minimumSdk: Int = 26,
    val qualityTierLabel: String = "Balanced",
    val compatibilityRules: CompatibilityRules,
)

enum class ModelLifecycleState {
    NotRequired,
    AvailableForDownload,
    CheckingCompatibility,
    CheckingStorage,
    WaitingForNetwork,
    WaitingForWifi,
    Queued,
    Downloading,
    Paused,
    Verifying,
    Installing,
    Initializing,
    Ready,
    Updating,
    Recovering,
    InsufficientStorage,
    UnsupportedDevice,
    LicenseUnavailable,
    DownloadFailed,
    VerificationFailed,
    InitializationFailed,
    Cancelled,
}

object ModelStateMachine {
    private val validTransitions: Map<ModelLifecycleState, Set<ModelLifecycleState>> = mapOf(
        ModelLifecycleState.AvailableForDownload to setOf(
            ModelLifecycleState.CheckingCompatibility,
            ModelLifecycleState.CheckingStorage,
            ModelLifecycleState.UnsupportedDevice,
            ModelLifecycleState.LicenseUnavailable,
            ModelLifecycleState.Queued,
        ),
        ModelLifecycleState.CheckingCompatibility to setOf(
            ModelLifecycleState.CheckingStorage,
            ModelLifecycleState.UnsupportedDevice,
            ModelLifecycleState.LicenseUnavailable,
        ),
        ModelLifecycleState.CheckingStorage to setOf(
            ModelLifecycleState.InsufficientStorage,
            ModelLifecycleState.WaitingForNetwork,
            ModelLifecycleState.WaitingForWifi,
            ModelLifecycleState.Queued,
            ModelLifecycleState.Downloading,
        ),
        ModelLifecycleState.WaitingForNetwork to setOf(
            ModelLifecycleState.Queued, ModelLifecycleState.Downloading, ModelLifecycleState.Cancelled,
        ),
        ModelLifecycleState.WaitingForWifi to setOf(
            ModelLifecycleState.Queued, ModelLifecycleState.Downloading, ModelLifecycleState.Cancelled,
        ),
        ModelLifecycleState.Queued to setOf(
            ModelLifecycleState.Downloading, ModelLifecycleState.WaitingForNetwork, ModelLifecycleState.WaitingForWifi,
            ModelLifecycleState.Paused, ModelLifecycleState.Cancelled,
        ),
        ModelLifecycleState.Downloading to setOf(
            ModelLifecycleState.Paused, ModelLifecycleState.Verifying, ModelLifecycleState.WaitingForNetwork,
            ModelLifecycleState.InsufficientStorage, ModelLifecycleState.DownloadFailed, ModelLifecycleState.Cancelled,
        ),
        ModelLifecycleState.Paused to setOf(
            ModelLifecycleState.Queued, ModelLifecycleState.Downloading, ModelLifecycleState.Cancelled,
            ModelLifecycleState.AvailableForDownload,
        ),
        ModelLifecycleState.Verifying to setOf(
            ModelLifecycleState.Installing, ModelLifecycleState.VerificationFailed, ModelLifecycleState.Cancelled,
        ),
        ModelLifecycleState.Installing to setOf(
            ModelLifecycleState.Initializing, ModelLifecycleState.Ready, ModelLifecycleState.InitializationFailed,
            ModelLifecycleState.Recovering,
        ),
        ModelLifecycleState.Initializing to setOf(
            ModelLifecycleState.Ready, ModelLifecycleState.InitializationFailed, ModelLifecycleState.Recovering,
        ),
        ModelLifecycleState.Ready to setOf(
            ModelLifecycleState.Updating, ModelLifecycleState.AvailableForDownload, ModelLifecycleState.Recovering,
            ModelLifecycleState.InitializationFailed,
        ),
        ModelLifecycleState.Updating to setOf(
            ModelLifecycleState.Downloading, ModelLifecycleState.Verifying, ModelLifecycleState.Installing,
            ModelLifecycleState.Ready, ModelLifecycleState.DownloadFailed, ModelLifecycleState.VerificationFailed,
            ModelLifecycleState.Recovering,
        ),
        ModelLifecycleState.Recovering to setOf(
            ModelLifecycleState.Ready, ModelLifecycleState.AvailableForDownload, ModelLifecycleState.InitializationFailed,
        ),
        ModelLifecycleState.InsufficientStorage to setOf(
            ModelLifecycleState.CheckingStorage, ModelLifecycleState.AvailableForDownload,
        ),
        ModelLifecycleState.DownloadFailed to setOf(
            ModelLifecycleState.CheckingStorage, ModelLifecycleState.Queued, ModelLifecycleState.Downloading,
            ModelLifecycleState.AvailableForDownload,
        ),
        ModelLifecycleState.VerificationFailed to setOf(
            ModelLifecycleState.CheckingStorage, ModelLifecycleState.Queued, ModelLifecycleState.AvailableForDownload,
        ),
        ModelLifecycleState.InitializationFailed to setOf(
            ModelLifecycleState.Recovering, ModelLifecycleState.Initializing, ModelLifecycleState.AvailableForDownload,
        ),
        ModelLifecycleState.Cancelled to setOf(
            ModelLifecycleState.CheckingStorage, ModelLifecycleState.Queued, ModelLifecycleState.Downloading,
            ModelLifecycleState.AvailableForDownload,
        ),
        ModelLifecycleState.UnsupportedDevice to setOf(ModelLifecycleState.CheckingCompatibility),
        ModelLifecycleState.LicenseUnavailable to setOf(ModelLifecycleState.CheckingCompatibility),
        ModelLifecycleState.NotRequired to emptySet(),
    )

    fun canTransition(from: ModelLifecycleState, to: ModelLifecycleState): Boolean {
        if (from == to) return true
        return validTransitions[from]?.contains(to) == true
    }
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
    val isOnWifi: Boolean = false,
    val isMeteredNetwork: Boolean = false,
    val isNetworkConnected: Boolean = false,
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
            snapshot.totalRamBytes >= 10L * GB && snapshot.availableRamBytes >= 3L * GB -> DeviceTier.TIER_D_ADVANCED
            snapshot.totalRamBytes >= 7L * GB && snapshot.sdkInt >= 28 -> DeviceTier.TIER_C_CREATIVE
            else -> DeviceTier.TIER_B_ENHANCED
        }
    }

    fun evaluate(descriptor: ModelDescriptor, snapshot: DeviceCapabilitySnapshot): CompatibilityVerdict {
        val tier = classifyTier(snapshot)
        val rules = descriptor.compatibilityRules
        if (snapshot.sdkInt < maxOf(descriptor.minimumSdk, rules.minSdk)) {
            return CompatibilityVerdict(
                CompatibilityStatus.UNSUPPORTED_DEVICE,
                tier,
                "This device can't run this feature reliably",
                "Requires Android 8.0+ (API ${maxOf(descriptor.minimumSdk, rules.minSdk)}). Other OmniSense features remain available.",
            )
        }
        val matchingAbi = snapshot.supportedAbis.any { it in rules.supportedAbis }
        if (!matchingAbi) {
            return CompatibilityVerdict(
                CompatibilityStatus.UNSUPPORTED_DEVICE,
                tier,
                "This device can't run this feature reliably",
                "This processor architecture isn't supported for this pack. Core search, OCR, and duplicates remain available.",
            )
        }
        if (snapshot.isLowRamDevice || snapshot.totalRamBytes < rules.minTotalRamBytes) {
            val needGb = (rules.minTotalRamBytes + GB - 1) / GB
            return CompatibilityVerdict(
                CompatibilityStatus.UNSUPPORTED_DEVICE,
                tier,
                "Needs more memory on this device",
                "This feature needs at least ~$needGb GB of device memory to stay stable. Core search and OCR work normally.",
            )
        }
        val requiredWithBuffer = descriptor.requiredStorageBytes
        if (snapshot.freeStorageBytes < requiredWithBuffer) {
            val missing = requiredWithBuffer - snapshot.freeStorageBytes
            return CompatibilityVerdict(
                CompatibilityStatus.INSUFFICIENT_STORAGE,
                tier,
                "Not enough storage",
                "Free up additional space to finish setup cleanly without risking partial downloads.",
                missingStorageBytes = missing,
            )
        }
        if (snapshot.totalRamBytes < rules.recommendedRamBytes || snapshot.availableRamBytes < rules.minAvailableRamBytes) {
            return CompatibilityVerdict(
                CompatibilityStatus.SUPPORTED_WITH_WARNING,
                tier,
                "Works best with other apps closed",
                "Memory is tight on this device. Processing may be slower; close heavy apps before running.",
            )
        }
        if (snapshot.isThermalThrottling) {
            return CompatibilityVerdict(
                CompatibilityStatus.SUPPORTED_WITH_WARNING,
                tier,
                "Device is warm",
                "Let your phone cool down for faster and smoother local processing.",
            )
        }
        return CompatibilityVerdict(
            CompatibilityStatus.SUPPORTED,
            tier,
            "Ready for this device",
            "Runs privately on your device after a one-time setup download.",
        )
    }

    /** Recommends the lightest stable text-embedding pack matching this device tier. */
    fun recommendTextPack(snapshot: DeviceCapabilitySnapshot): ModelDescriptor? {
        val eligible = CentralModelRegistry.ALL.filter {
            ModelCapability.TEXT_EMBEDDING in it.capabilities &&
                evaluate(it, snapshot).status in setOf(CompatibilityStatus.SUPPORTED, CompatibilityStatus.SUPPORTED_WITH_WARNING)
        }
        return eligible.minByOrNull { it.downloadSizeBytes }
    }
}

/**
 * Verified non-gated Hugging Face model registry (retrieved & HEAD/SHA-256 verified 2026-12-31).
 * MobileCLIP / MobileCLIP2 are excluded due to Apple's non-commercial research license.
 */
object CentralModelRegistry {
    private const val GB = 1024L * 1024L * 1024L
    private const val MB = 1024L * 1024L

    val ALL_MINILM_L6_V2 = ModelDescriptor(
        id = "all_minilm_l6_v2_int8",
        version = "1.0.0",
        displayName = "Smart Search (English)",
        shortDescription = "Find notes, PDFs, and snippets by meaning — compact and fast.",
        capabilities = setOf(ModelCapability.TEXT_EMBEDDING),
        runtime = InferenceRuntime.ONNX_RUNTIME,
        downloadSizeBytes = 22_972_370L + 231_508L,
        requiredStorageBytes = 64L * MB,
        recommendedRamBytes = 3L * GB,
        supportedAbis = setOf("arm64-v8a", "x86_64"),
        supportedAccelerators = setOf(Accelerator.CPU),
        artifacts = listOf(
            ModelArtifact(
                fileName = "model.onnx",
                url = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/onnx/model_quantized.onnx",
                sizeBytes = 22_972_370L,
                sha256Hex = "afdb6f1a0e45b715d0bb9b11772f032c399babd23bfc31fed1c170afc848bdb1",
            ),
            ModelArtifact(
                fileName = "vocab.txt",
                url = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/vocab.txt",
                sizeBytes = 231_508L,
                sha256Hex = "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3",
            ),
        ),
        licenseIdentifier = "Apache-2.0",
        licenseUrl = "https://huggingface.co/Xenova/all-MiniLM-L6-v2",
        minimumSdk = 26,
        qualityTierLabel = "Fast",
        compatibilityRules = CompatibilityRules(
            minSdk = 26,
            minTotalRamBytes = 3L * GB,
            recommendedRamBytes = 4L * GB,
            minAvailableRamBytes = 256L * MB,
            supportedAbis = setOf("arm64-v8a", "x86_64"),
        ),
    )

    val MULTILINGUAL_E5_SMALL = ModelDescriptor(
        id = "multilingual_e5_small_int8",
        version = "1.0.0",
        displayName = "Smart Search (100+ Languages)",
        shortDescription = "Meaning-based search across multilingual documents and notes.",
        capabilities = setOf(ModelCapability.TEXT_EMBEDDING),
        runtime = InferenceRuntime.ONNX_RUNTIME,
        downloadSizeBytes = 118_054_593L + 17_082_730L,
        requiredStorageBytes = 220L * MB,
        recommendedRamBytes = 4L * GB,
        supportedAbis = setOf("arm64-v8a", "x86_64"),
        supportedAccelerators = setOf(Accelerator.CPU),
        artifacts = listOf(
            ModelArtifact(
                fileName = "model.onnx",
                url = "https://huggingface.co/Xenova/multilingual-e5-small/resolve/main/onnx/model_int8.onnx",
                sizeBytes = 118_054_593L,
                sha256Hex = "4d24e2bc01a447951524466ef533e52944bf48509e6552810bcee1a2711cb02c",
            ),
            ModelArtifact(
                fileName = "tokenizer.json",
                url = "https://huggingface.co/Xenova/multilingual-e5-small/resolve/main/tokenizer.json",
                sizeBytes = 17_082_730L,
                sha256Hex = "0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39",
            ),
        ),
        licenseIdentifier = "MIT",
        licenseUrl = "https://huggingface.co/intfloat/multilingual-e5-small",
        minimumSdk = 26,
        qualityTierLabel = "Balanced",
        compatibilityRules = CompatibilityRules(
            minSdk = 26,
            minTotalRamBytes = 4L * GB,
            recommendedRamBytes = 6L * GB,
            minAvailableRamBytes = 450L * MB,
            supportedAbis = setOf("arm64-v8a", "x86_64"),
        ),
    )

    val SIGLIP2_BASE_VISION = ModelDescriptor(
        id = "siglip2_base_int8",
        version = "1.0.0",
        displayName = "Visual Similarity",
        shortDescription = "Match photos by look and subject locally on your device.",
        capabilities = setOf(ModelCapability.VISION_EMBEDDING),
        runtime = InferenceRuntime.ONNX_RUNTIME,
        downloadSizeBytes = 94_553_333L,
        requiredStorageBytes = 160L * MB,
        recommendedRamBytes = 4L * GB,
        supportedAbis = setOf("arm64-v8a", "x86_64"),
        supportedAccelerators = setOf(Accelerator.CPU),
        artifacts = listOf(
            ModelArtifact(
                fileName = "model.onnx",
                url = "https://huggingface.co/onnx-community/siglip2-base-patch16-224-ONNX/resolve/main/onnx/vision_model_uint8.onnx",
                sizeBytes = 94_553_333L,
                sha256Hex = "5f2b401c1a4fc095702a5d45348e17ad46c4f87064085365b43c6e8eaa5c0070",
            ),
        ),
        licenseIdentifier = "Apache-2.0",
        licenseUrl = "https://huggingface.co/onnx-community/siglip2-base-patch16-224-ONNX",
        minimumSdk = 26,
        qualityTierLabel = "Balanced",
        compatibilityRules = CompatibilityRules(
            minSdk = 26,
            minTotalRamBytes = 4L * GB,
            recommendedRamBytes = 6L * GB,
            minAvailableRamBytes = 450L * MB,
            supportedAbis = setOf("arm64-v8a", "x86_64"),
        ),
    )

    val SD15_MEDIAPIPE = ModelDescriptor(
        id = "sd15_mediapipe_fp16",
        version = "1.0.0",
        displayName = "Image Creation (SD 1.5)",
        shortDescription = "Create 512×512 images privately on-device using Stable Diffusion 1.5.",
        capabilities = setOf(ModelCapability.TEXT_TO_IMAGE),
        runtime = InferenceRuntime.MEDIAPIPE_IMAGE_GENERATOR,
        downloadSizeBytes = 2_067_658_596L,
        requiredStorageBytes = 4_800L * MB, // ~1.93 GB zip + ~2.3 GB unpacked + headroom
        recommendedRamBytes = 8L * GB,
        supportedAbis = setOf("arm64-v8a"),
        supportedAccelerators = setOf(Accelerator.CPU, Accelerator.GPU),
        artifacts = listOf(
            ModelArtifact(
                fileName = "sd15-mediapipe.zip",
                url = "https://huggingface.co/cuesetac/sd15-mediapipe/resolve/main/sd15-mediapipe.zip",
                sizeBytes = 2_067_658_596L,
                sha256Hex = "b8de2f5c339b63d9b9fb6c17d56b73128597e1189bda43965d86bc829b3cfc96",
                isArchiveZip = true,
            ),
        ),
        licenseIdentifier = "CreativeML-OpenRAIL-M",
        licenseUrl = "https://huggingface.co/spaces/CompVis/stable-diffusion-license",
        licenseDisclosure = "This model uses the CreativeML OpenRAIL-M license. You must not use it to generate harmful, illegal, or deceptive content. Prompts and generated images stay on this device.",
        requiresLicenseAcceptance = true,
        minimumSdk = 28,
        qualityTierLabel = "High resource",
        compatibilityRules = CompatibilityRules(
            minSdk = 28,
            minTotalRamBytes = 7L * GB,
            recommendedRamBytes = 8L * GB,
            minAvailableRamBytes = 2L * GB,
            supportedAbis = setOf("arm64-v8a"),
        ),
    )

    val CLIP_VIT_B32 = ModelDescriptor(
        id = "clip_vit_b32_uint8",
        version = "1.0.0",
        displayName = "Photo Search by Description",
        shortDescription = "Find photos by describing them (e.g. “dog on beach”, “sunset mountains”, “red car”) — offline on-device.",
        capabilities = setOf(ModelCapability.VISION_EMBEDDING, ModelCapability.TEXT_EMBEDDING),
        runtime = InferenceRuntime.ONNX_RUNTIME,
        downloadSizeBytes = 88_648_915L + 64_070_835L + 862_328L + 524_619L,
        requiredStorageBytes = 210L * MB,
        recommendedRamBytes = 4L * GB,
        supportedAbis = setOf("arm64-v8a", "x86_64"),
        supportedAccelerators = setOf(Accelerator.CPU),
        artifacts = listOf(
            ModelArtifact(
                fileName = "vision_model.onnx",
                url = "https://huggingface.co/Xenova/clip-vit-base-patch32/resolve/main/onnx/vision_model_uint8.onnx",
                sizeBytes = 88_648_915L,
                sha256Hex = "b95448754a6ae56964ec80c570c80bb9863787ee85f51b664abed8c0e5f22a7a",
            ),
            ModelArtifact(
                fileName = "text_model.onnx",
                url = "https://huggingface.co/Xenova/clip-vit-base-patch32/resolve/main/onnx/text_model_uint8.onnx",
                sizeBytes = 64_070_835L,
                sha256Hex = "cbe64fd9eaa6324d49006ce99c104107fdf6b26d25bebff96ecbb5d8a24c5e54",
            ),
            ModelArtifact(
                fileName = "vocab.json",
                url = "https://huggingface.co/Xenova/clip-vit-base-patch32/resolve/main/vocab.json",
                sizeBytes = 862_328L,
                sha256Hex = "5047b556ce86ccaf6aa22b3ffccfc52d391ea4accdab9c2f2407da5b742d4363",
            ),
            ModelArtifact(
                fileName = "merges.txt",
                url = "https://huggingface.co/Xenova/clip-vit-base-patch32/resolve/main/merges.txt",
                sizeBytes = 524_619L,
                sha256Hex = "9fd691f7c8039210e0fced15865466c65820d09b63988b0174bfe25de299051a",
            ),
        ),
        licenseIdentifier = "MIT",
        licenseUrl = "https://huggingface.co/Xenova/clip-vit-base-patch32",
        minimumSdk = 26,
        qualityTierLabel = "Fast · Recommended",
        compatibilityRules = CompatibilityRules(
            minSdk = 26,
            minTotalRamBytes = 3L * GB,
            recommendedRamBytes = 4L * GB,
            minAvailableRamBytes = 350L * MB,
            supportedAbis = setOf("arm64-v8a", "x86_64"),
        ),
    )

    val ALL: List<ModelDescriptor> = listOf(
        CLIP_VIT_B32,
        ALL_MINILM_L6_V2,
        MULTILINGUAL_E5_SMALL,
        SIGLIP2_BASE_VISION,
        SD15_MEDIAPIPE,
    )

    fun findById(id: String): ModelDescriptor? = ALL.firstOrNull { it.id == id }
}

enum class ErrorCode {
    NETWORK_UNAVAILABLE,
    DOWNLOAD_INTERRUPTED,
    INTEGRITY_FAILED,
    INSUFFICIENT_STORAGE,
    UNSUPPORTED_HARDWARE,
    MODEL_INIT_FAILED,
    INFERENCE_FAILED,
    OUT_OF_MEMORY,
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
            ErrorCode.NETWORK_UNAVAILABLE -> UserFacingError(code, "No internet connection", detail ?: "Connect to Wi-Fi or mobile data to finish this one-time download.", "Try again", true)
            ErrorCode.DOWNLOAD_INTERRUPTED -> UserFacingError(code, "The download stopped early", detail ?: "Your progress is saved. Resume whenever you're ready.", "Resume", true)
            ErrorCode.INTEGRITY_FAILED -> UserFacingError(code, "Download verification failed", detail ?: "The downloaded file did not match its expected signature and was removed safely.", "Download again", true)
            ErrorCode.INSUFFICIENT_STORAGE -> UserFacingError(code, "Not enough storage", detail ?: "Free up space on this device and try again.", "Check storage", true)
            ErrorCode.UNSUPPORTED_HARDWARE -> UserFacingError(code, "This device can't run this feature reliably", detail ?: "Other OmniSense features remain available.", null, false)
            ErrorCode.MODEL_INIT_FAILED -> UserFacingError(code, "Couldn't get this feature ready", detail ?: "Try repairing or reinstalling the local pack.", "Retry", true)
            ErrorCode.INFERENCE_FAILED -> UserFacingError(code, "Couldn't create the image", detail ?: "Your prompt is still saved. Try again or use fewer steps.", "Try again", true)
            ErrorCode.OUT_OF_MEMORY -> UserFacingError(code, "This image needs more available memory", detail ?: "Close other apps or choose Fast quality and try again.", "Retry", true)
            ErrorCode.PERMISSION_DENIED -> UserFacingError(code, "Access wasn't granted", detail ?: "You can continue using OmniSense or choose specific files instead.", "Choose files", false)
            ErrorCode.ACCESS_REVOKED -> UserFacingError(code, "Access to this folder has changed", detail ?: "Reconnect the folder to continue searching its contents.", "Reconnect folder", true)
            ErrorCode.FILE_MISSING -> UserFacingError(code, "File not found", detail ?: "This file may have been moved or deleted.", "Refresh", true)
            ErrorCode.UNSUPPORTED_FILE -> UserFacingError(code, "Unsupported file format", detail ?: "This file type can't be previewed here.", null, false)
            ErrorCode.INVALID_INPUT -> UserFacingError(code, "Check your input", detail ?: "Enter a short description to continue.", null, false)
            ErrorCode.EXPORT_FAILED -> UserFacingError(code, "Couldn't save the image", detail ?: "Check available storage and try saving again.", "Try again", true)
            ErrorCode.DATABASE_ERROR -> UserFacingError(code, "Your search index couldn't be updated", detail ?: "Try refreshing the index in Search locations.", "Refresh", true)
            ErrorCode.INDEXING_FAILED -> UserFacingError(code, "Some content couldn't be analyzed", detail ?: "Other files remain searchable.", "Retry", true)
            ErrorCode.CANCELLED -> UserFacingError(code, "Cancelled", detail ?: "Stopped before finishing.", "Start again", true)
            ErrorCode.UNKNOWN -> UserFacingError(code, "Something went wrong", detail ?: "Try again in a moment.", "Try again", true)
        }
    }
}

data class DownloadProgress(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val activeFileName: String? = null,
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

data class ModelManagerEntry(
    val descriptor: ModelDescriptor,
    val state: ModelLifecycleState,
    val compatibility: CompatibilityVerdict,
    val progress: DownloadProgress = DownloadProgress(),
    val installedSizeBytes: Long = 0L,
    val installedVersion: String? = null,
    val verifiedSha256Hex: String? = null,
    val error: UserFacingError? = null,
)

data class PhotoEmbeddingProgress(
    val isRunning: Boolean = false,
    val indexedCount: Int = 0,
    val totalCount: Int = 0,
)

interface ModelManagerRepository {
    val downloadsSupported: Boolean
    fun observeEntries(): Flow<List<ModelManagerEntry>>
    fun observeDeviceCapabilities(): Flow<DeviceCapabilitySnapshot>
    fun observePhotoEmbeddingProgress(): Flow<PhotoEmbeddingProgress>
    suspend fun startOrResumeDownload(modelId: String, allowMetered: Boolean = false): Result<Unit>
    fun pauseDownload(modelId: String)
    fun cancelDownload(modelId: String)
    suspend fun removeModel(modelId: String)
    suspend fun importLocalFile(modelId: String, uriString: String): Result<Unit>
    fun getInstalledDirectory(modelId: String): String?
    fun triggerPhotoEmbeddingIndex()
}

enum class CreationStyle(val label: String, val promptSuffix: String) {
    NONE("Natural", ""),
    CINEMATIC("Cinematic", ", cinematic lighting, shallow depth of field, high detail"),
    ILLUSTRATION("Illustration", ", clean editorial illustration, balanced colors"),
    WATERCOLOR("Watercolor", ", soft watercolor painting, textured paper"),
    MINIMAL("Minimal", ", minimal composition, clean studio lighting, restrained palette"),
    PRODUCT("Product", ", studio product photography, soft rim lighting, neutral backdrop"),
    ANIME("Anime", ", detailed anime illustration, crisp line art"),
    THREE_D("3D", ", smooth 3D render, soft global illumination"),
}

enum class CreationQuality(val label: String, val steps: Int, val summary: String) {
    FAST("Fast", 12, "Quicker preview · 12 steps"),
    BALANCED("Balanced", 20, "Good detail · 20 steps"),
    HIGH("High quality", 28, "More detail, longer wait · 28 steps"),
}

data class GeneratedCreation(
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

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Preparing(val message: String) : GenerationUiState
    data class Running(val stage: String, val progress: Float?) : GenerationUiState
    data class Success(val creation: GeneratedCreation) : GenerationUiState
    data class Error(val error: UserFacingError) : GenerationUiState
    data object Cancelled : GenerationUiState
}

interface ImageGenerationRepository {
    val isEngineCompiled: Boolean
    val isModelReady: Boolean
    fun observeState(): Flow<GenerationUiState>
    fun observeRecentCreations(): Flow<List<GeneratedCreation>>
    suspend fun generate(prompt: String, style: CreationStyle, quality: CreationQuality, seed: Int?): Result<GeneratedCreation>
    fun cancel()
    suspend fun deleteCreation(id: String)
}
