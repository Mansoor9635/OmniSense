package com.omnisense.core.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ModelManagementTest {

    @Test
    fun builtInRegistryContainsSiglipAndBgeWithPinnedSha256AndCommercialLicenses() {
        val ids = CentralModelRegistry.ALL.map { it.id }
        assertThat(ids).containsExactly("siglip_base_p16_224", "bge_small_en_v15")
        val hex64 = Regex("^[0-9a-f]{64}$")
        for (model in CentralModelRegistry.ALL) {
            assertThat(model.artifacts).isNotEmpty()
            assertThat(model.bundledSizeBytes).isEqualTo(model.artifacts.sumOf { it.sizeBytes })
            assertThat(model.licenseIdentifier).isIn(listOf("Apache-2.0", "MIT"))
            assertThat(model.licenseUrl).startsWith("https://")
            for (art in model.artifacts) {
                assertThat(art.assetPath).startsWith("models/")
                assertThat(art.sizeBytes).isGreaterThan(0L)
                assertThat(art.sha256Hex).matches(hex64.pattern)
            }
        }
    }

    @Test
    fun mobileClipAndSd15AreExcludedFromBuiltInRegistry() {
        assertThat(CentralModelRegistry.ALL.none { it.id.contains("mobileclip", ignoreCase = true) }).isTrue()
        assertThat(CentralModelRegistry.ALL.none { it.id.contains("sd15", ignoreCase = true) }).isTrue()
    }

    @Test
    fun capabilityEvaluatorHandlesLowRamLowStorageAndFlagship() {
        val gb = 1024L * 1024L * 1024L
        val lowRam = DeviceCapabilitySnapshot(
            sdkInt = 34, primaryAbi = "arm64-v8a", supportedAbis = listOf("arm64-v8a"),
            totalRamBytes = 2L * gb, availableRamBytes = 512L * 1024 * 1024, freeStorageBytes = 20L * gb,
            isLowRamDevice = true,
        )
        assertThat(DeviceCompatibilityEvaluator.classifyTier(lowRam)).isEqualTo(DeviceTier.TIER_A_CORE)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SIGLIP_BASE_P16_224, lowRam).status)
            .isEqualTo(CompatibilityStatus.SUPPORTED_WITH_WARNING)

        val lowStorage = lowRam.copy(totalRamBytes = 8L * gb, availableRamBytes = 3L * gb, isLowRamDevice = false, freeStorageBytes = 50L * 1024L * 1024L)
        val storageVerdict = DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SIGLIP_BASE_P16_224, lowStorage)
        assertThat(storageVerdict.status).isEqualTo(CompatibilityStatus.INSUFFICIENT_STORAGE)
        assertThat(storageVerdict.missingStorageBytes).isGreaterThan(0L)

        val flagship = DeviceCapabilitySnapshot(
            sdkInt = 36, primaryAbi = "arm64-v8a", supportedAbis = listOf("arm64-v8a"),
            totalRamBytes = 8L * gb, availableRamBytes = 4L * gb, freeStorageBytes = 64L * gb,
            isLowRamDevice = false,
        )
        assertThat(DeviceCompatibilityEvaluator.classifyTier(flagship)).isEqualTo(DeviceTier.TIER_D_ADVANCED)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.SIGLIP_BASE_P16_224, flagship).status)
            .isEqualTo(CompatibilityStatus.SUPPORTED)
        assertThat(DeviceCompatibilityEvaluator.evaluate(CentralModelRegistry.BGE_SMALL_EN_V15, flagship).status)
            .isEqualTo(CompatibilityStatus.SUPPORTED)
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
