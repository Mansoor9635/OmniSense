package com.omnisense.core.ml

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.io.StringReader

class SiglipUnigramTokenizerTest {

    @Test
    fun viterbiPrefersHigherProbabilityWholeWordsAndPadsWithEos() {
        val tsv = listOf(
            "<pad>\t0.0",
            "</s>\t0.0",
            "<unk>\t0.0",
            "\u2581a\t-2.0",
            "\u2581red\t-4.0",
            "\u2581cat\t-3.5",
            "\u2581\t-5.0",
            "c\t-6.0",
            "a\t-6.0",
            "t\t-6.0",
        ).joinToString("\n")

        val tok = SiglipUnigramTokenizer.fromTsvReader(StringReader(tsv), maxLength = 8)
        val ids = tok.encode("  A  CAT ")
        assertThat(ids.size).isEqualTo(8)
        assertThat(ids.toList()).isEqualTo(listOf(3L, 5L, 1L, 1L, 1L, 1L, 1L, 1L))
    }

    @Test
    fun emptyOrWhitespaceReturnsAllEosPad() {
        val tsv = "<pad>\t0.0\n</s>\t0.0\n<unk>\t0.0\n\u2581hi\t-1.0\n"
        val tok = SiglipUnigramTokenizer.fromTsvReader(StringReader(tsv), maxLength = 6)
        assertThat(tok.encode("   ").toList()).isEqualTo(listOf(1L, 1L, 1L, 1L, 1L, 1L))
    }

    @Test
    fun unknownCharacterUsesByteFallbackOrUnk() {
        val tsv = "<pad>\t0.0\n</s>\t0.0\n<unk>\t0.0\n<0x40>\t0.0\n\u2581\t-5.0\n"
        val tok = SiglipUnigramTokenizer.fromTsvReader(StringReader(tsv), maxLength = 6)
        val ids = tok.encode("@")
        assertThat(ids[0]).isEqualTo(4L) // ▁
        assertThat(ids[1]).isEqualTo(3L) // <0x40>
        assertThat(ids[2]).isEqualTo(1L) // </s>
    }

    @Test
    fun realSiglipVocabMatchesPythonCalibrationIdsWhenPresent() {
        val candidates = listOf(
            File("app/src/main/assets/models/siglip_b16/siglip_vocab.tsv"),
            File("../../app/src/main/assets/models/siglip_b16/siglip_vocab.tsv"),
        )
        val vocabFile = candidates.firstOrNull { it.isFile } ?: return
        val tok = SiglipUnigramTokenizer.fromTsvFile(vocabFile, maxLength = 64)
        val ids = tok.encode("this is a photo of a red square.")
        assertThat(ids.size).isEqualTo(64)
        assertThat(ids.take(14)).isEqualTo(
            listOf(291L, 269L, 262L, 266L, 1304L, 267L, 262L, 266L, 1226L, 2393L, 259L, 1L, 1L, 1L)
        )
    }
}
