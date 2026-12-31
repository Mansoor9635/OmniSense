package com.omnisense.core.ml

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ClipBpeTokenizerTest {

    @Test
    fun encodesWordsMergesAndPadsWithEot() {
        val vocab = mapOf(
            "<|startoftext|>" to 49406,
            "<|endoftext|>" to 49407,
            "a</w>" to 320,
            "dog</w>" to 1929,
            "un" to 10,
            "ic" to 11,
            "orn</w>" to 12,
            "unic" to 13,
            "unicorn</w>" to 14,
            "red</w>" to 736,
        )
        val ranks = mapOf(
            ("d" to "o") to 0,
            ("do" to "g</w>") to 1,
            ("u" to "n") to 2,
            ("i" to "c") to 3,
            ("o" to "r") to 4,
            ("or" to "n</w>") to 5,
            ("un" to "ic") to 6,
            ("unic" to "orn</w>") to 7,
            ("r" to "e") to 8,
            ("re" to "d</w>") to 9,
        )
        val tok = ClipBpeTokenizer(vocab, ranks, maxLength = 77)
        val ids = tok.encode("A red dog unicorn!")
        assertThat(ids.size).isEqualTo(77)
        assertThat(ids.take(6)).containsExactly(
            49406L, 320L, 736L, 1929L, 14L, 49407L
        ).inOrder()
        assertThat(ids[76]).isEqualTo(49407L)
    }

    @Test
    fun parsesFlatJsonVocabWithEscapes() {
        val map = ClipBpeTokenizer.parseFlatJsonStringIntMap(
            """{"a</w>": 320, "<|startoftext|>": 49406, "\"": 2, "\u00e9</w>": 99}"""
        )
        assertThat(map["a</w>"]).isEqualTo(320)
        assertThat(map["<|startoftext|>"]).isEqualTo(49406)
        assertThat(map["\""]).isEqualTo(2)
        assertThat(map["é</w>"]).isEqualTo(99)
    }

    @Test
    fun byteEncoderProducesUnique256EntryBijection() {
        val enc = ClipBpeTokenizer.buildByteEncoder()
        assertThat(enc.size).isEqualTo(256)
        assertThat(enc.values.toSet().size).isEqualTo(256)
    }
}
