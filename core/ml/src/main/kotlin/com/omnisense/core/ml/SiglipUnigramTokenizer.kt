package com.omnisense.core.ml

import java.io.File
import java.io.Reader
import java.text.Normalizer

/**
 * Pure-Kotlin SentencePiece Unigram Viterbi tokenizer matching Xenova/siglip-base-patch16-224
 * (`google/siglip-base-patch16-224`):
 * - NFKC normalize + lowercase + collapse whitespace
 * - Metaspace '▁' prepend scheme ("always")
 * - Optimal Viterbi segmentation using exact Unigram log-probabilities
 * - Byte fallback (<0xXX>) or <unk> (2)
 * - Appends </s> (1) and pads with </s> (1) to fixed length 64 (required by SigLIP text encoder!)
 */
class SiglipUnigramTokenizer(
    private val pieces: Map<String, Pair<Int, Float>>,
    private val byteTokenIds: IntArray,
    private val maxPieceLen: Int,
    private val maxLength: Int = DEFAULT_MAX_LENGTH,
    private val eosId: Int = EOS_ID,
    private val padId: Int = PAD_ID,
    private val unkId: Int = UNK_ID,
) {
    fun encode(text: String): LongArray {
        val out = LongArray(maxLength) { padId.toLong() }
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase()
            .trim()
            .replace(WHITESPACE_REGEX, " ")
        if (normalized.isEmpty()) {
            out[0] = eosId.toLong()
            return out
        }

        val metaspace = METASPACE + normalized.replace(' ', METASPACE)
        val n = metaspace.length
        val bestScore = DoubleArray(n + 1) { NEG_INF }
        val bestLen = IntArray(n + 1)
        val bestId = IntArray(n + 1) { unkId }
        bestScore[0] = 0.0

        for (i in 0 until n) {
            if (bestScore[i] <= NEG_INF_GUARD) continue
            val limit = minOf(n, i + maxPieceLen)
            var matched = false
            for (j in i + 1..limit) {
                val entry = pieces[metaspace.substring(i, j)]
                if (entry != null) {
                    val cand = bestScore[i] + entry.second.toDouble()
                    if (cand > bestScore[j]) {
                        bestScore[j] = cand
                        bestLen[j] = j - i
                        bestId[j] = entry.first
                    }
                    matched = true
                }
            }
            if (!matched) {
                val cand = bestScore[i] - 100.0
                if (cand > bestScore[i + 1]) {
                    bestScore[i + 1] = cand
                    bestLen[i + 1] = 1
                    val utf8 = metaspace[i].toString().toByteArray(Charsets.UTF_8)
                    val byteId = if (utf8.size == 1) byteTokenIds[utf8[0].toInt() and 0xFF] else -1
                    bestId[i + 1] = if (byteId >= 0) byteId else unkId
                }
            }
        }

        val reversed = IntArray(n)
        var count = 0
        var pos = n
        while (pos > 0) {
            val step = bestLen[pos].coerceAtLeast(1)
            reversed[count++] = bestId[pos]
            pos -= step
        }

        val usable = minOf(count, maxLength - 1)
        for (k in 0 until usable) {
            out[k] = reversed[count - 1 - k].toLong()
        }
        out[usable] = eosId.toLong()
        return out
    }

    companion object {
        const val DEFAULT_MAX_LENGTH = 64
        const val PAD_ID = 1 // SigLIP tokenizer_config.json: pad_token = "</s>" = 1
        const val EOS_ID = 1
        const val UNK_ID = 2
        private const val METASPACE = '\u2581'
        private const val NEG_INF = -1e30
        private const val NEG_INF_GUARD = -1e29
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun fromTsvFile(file: File, maxLength: Int = DEFAULT_MAX_LENGTH): SiglipUnigramTokenizer {
            return file.bufferedReader(Charsets.UTF_8).use { fromTsvReader(it, maxLength) }
        }

        fun fromTsvReader(reader: Reader, maxLength: Int = DEFAULT_MAX_LENGTH): SiglipUnigramTokenizer {
            val map = HashMap<String, Pair<Int, Float>>(36_000)
            val byteIds = IntArray(256) { -1 }
            var maxLen = 1
            var idx = 0
            reader.forEachLine { rawLine ->
                if (rawLine.isEmpty()) return@forEachLine
                val tab = rawLine.indexOf('\t')
                if (tab <= 0) return@forEachLine
                val piece = unescape(rawLine.substring(0, tab))
                val score = rawLine.substring(tab + 1).toFloatOrNull() ?: 0f
                if (piece.length == 6 && piece.startsWith("<0x") && piece.endsWith(">")) {
                    val b = piece.substring(3, 5).toIntOrNull(16)
                    if (b != null && b in 0..255) byteIds[b] = idx
                } else if (idx >= 3) {
                    map[piece] = idx to score
                    if (piece.length > maxLen) maxLen = piece.length
                }
                idx++
            }
            return SiglipUnigramTokenizer(map, byteIds, maxLen, maxLength)
        }

        private fun unescape(s: String): String {
            if (!s.contains('\\')) return s
            val sb = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        '\\' -> sb.append('\\')
                        't' -> sb.append('\t')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        else -> {
                            sb.append(c)
                            sb.append(s[i + 1])
                        }
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }
    }
}
