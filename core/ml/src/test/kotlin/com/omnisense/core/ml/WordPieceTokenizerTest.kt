package com.omnisense.core.ml

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WordPieceTokenizerTest {

    private val vocab = mapOf(
        "[PAD]" to 0,
        "[UNK]" to 100,
        "[CLS]" to 101,
        "[SEP]" to 102,
        "hello" to 200,
        "world" to 201,
        "cafe" to 202,
        "play" to 203,
        "##ing" to 204,
        "," to 205,
        "!" to 206,
    )

    @Test
    fun encodesCaseAccentsPunctuationAndSubwords() {
        val tok = WordPieceTokenizer(vocab, maxLength = 10)
        val enc = tok.encode("Hello, café playing!")
        // [CLS], hello, ,, cafe, play, ##ing, !, [SEP], [PAD], [PAD]
        assertThat(enc.inputIds.toList()).containsExactly(101L, 200L, 205L, 202L, 203L, 204L, 206L, 102L, 0L, 0L).inOrder()
        assertThat(enc.attentionMask.toList()).containsExactly(1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 0L, 0L).inOrder()
    }

    @Test
    fun mapsUnknownWordsAndTruncatesCleanlyAtMaxLength() {
        val tok = WordPieceTokenizer(vocab, maxLength = 5)
        val enc = tok.encode("zzzz hello world playing")
        assertThat(enc.inputIds.toList()).containsExactly(101L, 100L, 200L, 201L, 102L).inOrder()
        assertThat(enc.attentionMask.sum()).isEqualTo(5L)
    }

    @Test
    fun handlesEmptyAndWhitespacePrompts() {
        val tok = WordPieceTokenizer(vocab, maxLength = 4)
        val enc = tok.encode("   ")
        assertThat(enc.inputIds.toList()).containsExactly(101L, 102L, 0L, 0L).inOrder()
        assertThat(enc.attentionMask.sum()).isEqualTo(2L)
    }
}
