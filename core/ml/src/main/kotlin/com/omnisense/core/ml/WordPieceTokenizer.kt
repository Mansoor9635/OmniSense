package com.omnisense.core.ml

import java.io.File
import java.text.Normalizer

/**
 * Pure-Kotlin BERT WordPiece tokenizer supporting standard Hugging Face vocab.txt files
 * (e.g., Xenova/all-MiniLM-L6-v2, 30,522 tokens). Zero native dependencies.
 */
class WordPieceTokenizer(
    private val vocab: Map<String, Int>,
    private val maxLength: Int = 128,
    private val doLowerCase: Boolean = true,
) {
    private val clsId: Int = vocab["[CLS]"] ?: 101
    private val sepId: Int = vocab["[SEP]"] ?: 102
    private val padId: Int = vocab["[PAD]"] ?: 0
    private val unkId: Int = vocab["[UNK]"] ?: 100

    data class EncodedText(
        val inputIds: LongArray,
        val attentionMask: LongArray,
        val tokenTypeIds: LongArray,
    )

    fun encode(text: String): EncodedText {
        val tokens = mutableListOf<Int>()
        tokens += clsId
        val limit = (maxLength - 1).coerceAtLeast(1)

        val cleaned = if (doLowerCase) stripAccents(text.lowercase()) else text
        val basicTokens = splitBasic(cleaned)
        outer@ for (word in basicTokens) {
            if (tokens.size >= limit) break
            val subIds = wordPiece(word)
            for (id in subIds) {
                if (tokens.size >= limit) break@outer
                tokens += id
            }
        }
        tokens += sepId

        val len = tokens.size
        val inputIds = LongArray(maxLength) { if (it < len) tokens[it].toLong() else padId.toLong() }
        val attentionMask = LongArray(maxLength) { if (it < len) 1L else 0L }
        val tokenTypeIds = LongArray(maxLength) { 0L }
        return EncodedText(inputIds, attentionMask, tokenTypeIds)
    }

    private fun wordPiece(word: String): List<Int> {
        if (word.isEmpty()) return emptyList()
        if (word.length > MAX_INPUT_CHARS_PER_WORD) return listOf(unkId)
        val exact = vocab[word]
        if (exact != null) return listOf(exact)

        val out = mutableListOf<Int>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var curId: Int? = null
            while (start < end) {
                val substr = if (start == 0) word.substring(start, end) else "##" + word.substring(start, end)
                val id = vocab[substr]
                if (id != null) {
                    curId = id
                    break
                }
                end--
            }
            if (curId == null) return listOf(unkId)
            out += curId
            start = end
        }
        return out
    }

    private fun splitBasic(text: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (ch in text) {
            when {
                ch.isWhitespace() || ch.isISOControl() -> {
                    if (cur.isNotEmpty()) {
                        out += cur.toString()
                        cur.setLength(0)
                    }
                }
                isPunctuation(ch) -> {
                    if (cur.isNotEmpty()) {
                        out += cur.toString()
                        cur.setLength(0)
                    }
                    out += ch.toString()
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }

    private fun isPunctuation(ch: Char): Boolean {
        val code = ch.code
        if (code in 33..47 || code in 58..64 || code in 91..96 || code in 123..126) return true
        val type = Character.getType(ch)
        return type == Character.CONNECTOR_PUNCTUATION.toInt() ||
            type == Character.DASH_PUNCTUATION.toInt() ||
            type == Character.END_PUNCTUATION.toInt() ||
            type == Character.FINAL_QUOTE_PUNCTUATION.toInt() ||
            type == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
            type == Character.OTHER_PUNCTUATION.toInt() ||
            type == Character.START_PUNCTUATION.toInt()
    }

    private fun stripAccents(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(normalized.length)
        for (ch in normalized) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    companion object {
        private const val MAX_INPUT_CHARS_PER_WORD = 100

        fun fromVocabFile(file: File, maxLength: Int = 128): WordPieceTokenizer {
            val map = HashMap<String, Int>(32_768)
            var idx = 0
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    map[line] = idx++
                }
            }
            return WordPieceTokenizer(map, maxLength = maxLength)
        }
    }
}
