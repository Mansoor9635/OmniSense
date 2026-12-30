package com.omnisense.core.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DuplicateClassifierTest {

    private fun img(
        id: String,
        size: Long,
        sha: String? = null,
        dHash: String? = null,
        w: Int = 1000,
        h: Int = 1000,
        path: String = "Pictures/$id.jpg",
    ) = IndexedItem(
        itemId = id,
        sourceId = "src_photos",
        kind = ItemKind.IMAGE,
        title = "$id.jpg",
        displayPath = path,
        sizeBytes = size,
        fingerprint = ContentFingerprint(
            fileSizeBytes = size,
            fullSha256Hex = sha,
            perceptualHashHex = dHash,
            perceptualHashAlgo = if (dHash != null) "dhash64_v1" else null,
        ),
        metadata = mapOf("widthPx" to w.toString(), "heightPx" to h.toString()),
    )

    @Test
    fun separatesExactDuplicatesFromResizedAndSimilarPhotos() {
        val exactA = img("a", size = 500_000, sha = "deadbeef", dHash = "000000000000ff0f", path = "DCIM/Camera/a.jpg")
        val exactB = img("b", size = 500_000, sha = "deadbeef", dHash = "000000000000ff0f", path = "Download/b.jpg")
        // Hamming distance = 2 (resized copy, same aspect ratio, informative hash)
        val resA = img("r1", size = 900_000, dHash = "0000000000ff00ff", w = 2000, h = 2000)
        val resB = img("r2", size = 300_000, dHash = "0000000000ff00fc", w = 800, h = 800)
        // Hamming distance = 6 (similar, NOT duplicate): 0xff^0xfc = 2 bits, 0xff^0xc3 = 4 bits
        val simB = img("s1", size = 400_000, dHash = "0000000000fc00c3", w = 1000, h = 1000)
        // Different aspect ratio (should NOT cluster as resized copy)
        val wrongAspect = img("wa", size = 300_000, dHash = "0000000000ff00ff", w = 1080, h = 2400)
        // Flat blank-white hash (should be rejected)
        val blank1 = img("bl1", size = 10_000, dHash = "0000000000000001", w = 1000, h = 1000)
        val blank2 = img("bl2", size = 11_000, dHash = "0000000000000000", w = 1000, h = 1000)

        val groups = DuplicateClassifier.buildGroups(listOf(exactA, exactB, resA, resB, simB, wrongAspect, blank1, blank2))
        val exact = groups.first { it.classification == DuplicateClass.EXACT }
        val resized = groups.first { it.classification == DuplicateClass.RESIZED }
        val similar = groups.first { it.classification == DuplicateClass.SIMILAR }

        assertThat(exact.suggestedKeepItemId).isEqualTo("a")
        assertThat(exact.reclaimableBytes).isEqualTo(500_000L)
        assertThat(resized.items.map { it.itemId }).containsExactly("r1", "r2")
        assertThat(resized.suggestedKeepItemId).isEqualTo("r1")
        assertThat(resized.keepReason).contains("highest resolution")
        assertThat(similar.reclaimableBytes).isEqualTo(0L)
    }

    @Test
    fun hammingDistanceCalculatesExactBitDifference() {
        assertThat(DuplicateClassifier.hammingDistanceHex64("0000000000000000", "000000000000000f")).isEqualTo(4)
        assertThat(DuplicateClassifier.hammingDistanceHex64("ffffffffffffffff", "ffffffffffffffff")).isEqualTo(0)
    }
}
