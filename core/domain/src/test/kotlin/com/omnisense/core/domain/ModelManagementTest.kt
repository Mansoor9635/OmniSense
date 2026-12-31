package com.omnisense.core.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ModelManagementTest {

    @Test
    fun registryHasUniqueIdsVerifiedHttpsUrlsAndSha256() {
        val ids = CentralModelRegistry.ALL.map { it.id }
        assertThat(ids).containsNoDuplicates()
        val hex64 = Regex("^[0-9a-f]{64}$")
        for (model in CentralModelRegistry.ALL) {
            assertThat(model.artifacts).isNotEmpty()
            assertThat(model.downloadSizeBytes).isGreaterThan(0L)
            assertThat(model.requiredStorageBytes).isAtLeast(model.downloadSizeBytes)
            assertThat(model.licenseIdentifier).isNotEmpty()
            assertThat(model.licenseUrl).startsWith("https://")
            for (art in model.artifacts) {
                assertThat(art.url).startsWith("https://huggingface.co/")
                assertThat(art.sizeBytes).isGreaterThan(0L)
                assertThat(art.sha256Hex).matches(hex64.pattern)
            }
        }
    }

    @Test
    fun mobileClipIsExcludedFromCentralRegistry() {
        assertThat(CentralModelRegistry.ALL.none { it.id.contains("mobileclip", ignoreCase = true) }).isTrue()
    }

    @Test
    fun stateMachineAllowsValidLifecycleAndRejectsCorruptJumps() {
        assertThat(ModelStateMachine.canTransition(ModelLifecycleState.AvailableForDownload, ModelLifecycleState.CheckingCompatibility)).isTrue()
        assertThat(ModelStateMachine.canTransition(ModelLifecycleState.Downloading, ModelLifecycleState.Verifying)).isTrue()
        assertThat(ModelStateMachine.canTransition(ModelLifecycleState.Verifying, ModelLifecycleState.Installing)).isTrue()
        assertThat(ModelStateMachine.canTransition(ModelLifecycleState.Installing, ModelLifecycleState.Ready)).isTrue()
        // Never allow jumping straight from Downloading -> Ready without verification!
        assertThat(ModelStateMachine.canTransition(ModelLifecycleState.Downloading, ModelLifecycleState.Ready)).isFalse()
        assertThat(ModelStateMachine.canTransition(ModelLifecycleState.VerificationFailed, ModelLifecycleState.Ready)).isFalse()
    }

    @Test
    fun capabilityEvaluatorHandlesLowRamInsufficientStorageUnsupportedAbiAndHighEnd() {
        val gb = 1024L * 1024L * 1024L
        val lowRam = DeviceCapabilitySnapshot(
            sdkInt = 34, primaryAbi = "arm64-v8a", supportedAbis = listOf("arm64-v8a"),
            totalRamBytes = 2L * gb, availableRamBytes = 512L * 1024 * 1024, freeStorageBytes = 20L * gb,
            isLowRamDevice = true,
        )
        assertThat(DeviceCompatibilityEvaluator.classifyTier(lowRam)).isEqualTo(DeviceTier.TIER_A_CORE)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SD15_MEDIAPIPE, lowRam).status)
            .isEqualTo(CompatibilityStatus.UNSUPPORTED_DEVICE)

        val lowStorage = lowRam.copy(totalRamBytes = 8L * gb, availableRamBytes = 3L * gb, isLowRamDevice = false, freeStorageBytes = 1L * gb)
        val storageVerdict = DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SD15_MEDIAPIPE, lowStorage)
        assertThat(storageVerdict.status).isEqualTo(CompatibilityStatus.INSUFFICIENT_STORAGE)
        assertThat(storageVerdict.missingStorageBytes).isGreaterThan(0L)

        val x86 = lowStorage.copy(primaryAbi = "x86_64", supportedAbis = listOf("x86_64"), freeStorageBytes = 20L * gb)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SD15_MEDIAPIPE, x86).status)
            .isEqualTo(CompatibilityStatus.UNSUPPORTED_DEVICE)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.ALL_MINILM_L6_V2, x86).status)
            .isEqualTo(CompatibilityStatus.SUPPORTED)

        val flagship = DeviceCapabilitySnapshot(
            sdkInt = 36, primaryAbi = "arm64-v8a", supportedAbis = listOf("arm64-v8a"),
            totalRamBytes = 12L * gb, availableRamBytes = 5L * gb, freeStorageBytes = 64L * gb,
            isLowRamDevice = false,
        )
        assertThat(DeviceCompatibilityEvaluator.classifyTier(flagship)).isEqualTo(DeviceTier.TIER_D_ADVANCED)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SD15_MEDIAPIPE, flagship).status)
            .isEqualTo(CompatibilityStatus.SUPPORTED)
        assertThat(DeviceCompatibilityEvaluator.recommendTextPack(flagship)?.id)
            .isEqualTo(CentralModelRegistry.ALL_MINILM_L6_V2.id)
    }

    @Test
    fun errorTaxonomyAlwaysProducesConsumerCopyWithoutStackTraces() {
        for (code in ErrorCode.entries) {
            val e = UserFacingError.fromCode(code)
            assertThat(e.title).isNotEmpty()
            assertThat(e.message).isNotEmpty()
            assertThat(e.message).doesNotContain("Exception")
            assertThat(e.message).doesNotContain("NullPointer")
        }
    }
}
