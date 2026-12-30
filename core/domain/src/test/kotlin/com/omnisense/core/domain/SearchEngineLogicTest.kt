package com.omnisense.core.domain

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Test

class SearchEngineLogicTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun sampleItem(
        id: String,
        title: String,
        path: String = "/Docs/$title",
        kind: ItemKind = ItemKind.PDF,
        modified: Long = 1_000L,
    ) = IndexedItem(
        itemId = id,
        sourceId = "src_1",
        kind = kind,
        title = title,
        displayPath = path,
        modifiedEpochMs = modified,
    )

    @Test
    fun metadataMatcher_prioritizesExactOverPrefixOverSubstringOverTypo() {
        val exact = sampleItem("1", "notes.pdf")
        val prefix = sampleItem("2", "notes_2026.pdf")
        val sub = sampleItem("3", "lecture_notes.pdf")
        val typo = sampleItem("4", "noets_draft.pdf")

        val sExact = MetadataMatcher.match(exact, "notes")!!
        val sPrefix = MetadataMatcher.match(prefix, "notes")!!
        val sSub = MetadataMatcher.match(sub, "notes")!!
        val sTypo = MetadataMatcher.match(typo, "notes")!!

        assertThat(sExact.isExact).isTrue()
        assertThat(sExact.score).isGreaterThan(sPrefix.score)
        assertThat(sPrefix.score).isGreaterThan(sSub.score)
        assertThat(sSub.score).isGreaterThan(sTypo.score)
    }

    @Test
    fun metadataMatcher_matchesAcronymAndSubsequence() {
        val osn = sampleItem("1", "OperatingSystemNotes.pdf")
        val hit = MetadataMatcher.match(osn, "osn")
        assertThat(hit).isNotNull()
        assertThat(hit!!.evidence.type).isEqualTo(EvidenceType.FILENAME)
    }

    @Test
    fun rrfRanker_deduplicatesAndPreservesEvidenceUnionAndDeterministicTieBreak() {
        val a = sampleItem("a", "alpha.pdf", modified = 5_000L)
        val b = sampleItem("b", "beta.pdf", modified = 4_000L)
        val exactApp = sampleItem("c", "Camera", kind = ItemKind.APP, modified = 1_000L)

        val l1 = listOf(
            RrfRanker.LayerHit(a, rank = 1, evidences = listOf(MatchEvidence(EvidenceType.FILENAME, "Filename"))),
            RrfRanker.LayerHit(exactApp, rank = 2, isExact = true, evidences = listOf(MatchEvidence(EvidenceType.APP_NAME, "App name"))),
        )
        val l2 = listOf(
            RrfRanker.LayerHit(a, rank = 1, snippet = MatchSnippet("matched text"), evidences = listOf(MatchEvidence(EvidenceType.PDF_PAGE, "PDF · Page 4", pageNumber = 4))),
            RrfRanker.LayerHit(b, rank = 2, snippet = MatchSnippet("other")),
        )

        val fused = RrfRanker.fuse(l1, l2, profile = RankingProfile.BALANCED)
        assertThat(fused).hasSize(3)
        // Exact safeguard puts exactApp at rank 1
        assertThat(fused[0].item.itemId).isEqualTo("c")
        // 'a' appears only once with both evidences preserved
        val fusedA = fused.first { it.item.itemId == "a" }
        assertThat(fusedA.evidences.map { it.label }).containsExactly("Filename", "PDF · Page 4")
        assertThat(fusedA.snippet?.text).isEqualTo("matched text")
    }

    @Test
    fun dtoContract_roundTripsCleanly() {
        val item = sampleItem("itm_1", "tax_2026.pdf").copy(
            fingerprint = ContentFingerprint(
                algorithm = FingerprintAlgorithm.PARTIAL_HEAD_TAIL_SHA256_V1,
                fileSizeBytes = 123_456L,
                digestHex = "abcd1234",
            )
        )
        val encoded = json.encodeToString(item)
        assertThat(encoded).contains("\"kind\":\"pdf\"")
        assertThat(encoded).contains("\"partial_head_tail_sha256_v1\"")
        val decoded = json.decodeFromString<IndexedItem>(encoded)
        assertThat(decoded).isEqualTo(item)
    }
}
