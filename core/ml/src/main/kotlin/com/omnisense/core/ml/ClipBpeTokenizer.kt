package com.omnisense.core.ml

import java.io.File

/**
 * Pure-Kotlin OpenAI CLIP Byte-Level BPE tokenizer (max length 77).
 * Loads standard Hugging Face `vocab.json` (49,408 entries) and `merges.txt`
 * (`#version: 0.2`, 48,894 merges). Zero Android or native dependencies.
 */
class ClipBpeTokenizer(
    private val encoder: Map<String, Int>,
    private val bpeRanks: Map<Pair<String, String>, Int>,
    private val maxLength: Int = MAX_CONTEXT_LENGTH,
) {
    private val byteEncoder: Map<Int, Char> = buildByteEncoder()
    private val sotId: Int = encoder["<|startoftext|>"] ?: 49406
    private val eotId: Int = encoder["<|endoftext|>"] ?: 49407
    private val cache = HashMap<String, List<String>>()

    fun encode(text: String): LongArray {
        val cleaned = text.trim().lowercase().replace(WHITESPACE_REGEX, " ")
        val ids = ArrayList<Int>(maxLength)
        ids.add(sotId)
        val limit = (maxLength - 1).coerceAtLeast(1)

        if (cleaned.isNotEmpty()) {
            for (match in TOKEN_REGEX.findAll(cleaned)) {
                val raw = match.value
                val encoded = buildString {
                    for (b in raw.toByteArray(Charsets.UTF_8)) {
                        append(byteEncoder[b.toInt() and 0xFF] ?: ' ')
                    }
                }
                val bpeTokens = bpe(encoded)
                for (tok in bpeTokens) {
                    val id = encoder[tok] ?: continue
                    if (ids.size >= limit) break
                    ids.add(id)
                }
                if (ids.size >= limit) break
            }
        }
        ids.add(eotId)

        // CLIP pads the remainder of the 77-token context with EOT (49407).
        return LongArray(maxLength) { idx ->
            if (idx < ids.size) ids[idx].toLong() else eotId.toLong()
        }
    }

    private fun bpe(token: String): List<String> {
        cache[token]?.let { return it }
        if (token.isEmpty()) return emptyList()
        var word = ArrayList<String>(token.length)
        for (i in 0 until token.lastIndex) {
            word.add(token[i].toString())
        }
        word.add(token.last() + "</w>")

        while (word.size > 1) {
            var bestPair: Pair<String, String>? = null
            var bestRank = Int.MAX_VALUE
            for (i in 0 until word.lastIndex) {
                val pair = word[i] to word[i + 1]
                val rank = bpeRanks[pair]
                if (rank != null && rank < bestRank) {
                    bestRank = rank
                    bestPair = pair
                }
            }
            val (first, second) = bestPair ?: break
            val next = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.lastIndex && word[i] == first && word[i + 1] == second) {
                    next.add(first + second)
                    i += 2
                } else {
                    next.add(word[i])
                    i += 1
                }
            }
            word = next
        }
        if (cache.size < 4_096) cache[token] = word
        return word
    }

    companion object {
        const val MAX_CONTEXT_LENGTH = 77
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val TOKEN_REGEX = Regex(
            "<\\|startoftext\\|>|<\\|endoftext\\|>|'s|'t|'re|'ve|'m|'ll|'d|[\\p{L}]+|[\\p{N}]|[^\\s\\p{L}\\p{N}]+"
        )

        fun fromFiles(vocabJsonFile: File, mergesFile: File, maxLength: Int = MAX_CONTEXT_LENGTH): ClipBpeTokenizer {
            val encoder = parseFlatJsonStringIntMap(vocabJsonFile.readText(Charsets.UTF_8))
            val ranks = HashMap<Pair<String, String>, Int>(50_000)
            var rank = 0
            mergesFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val parts = line.split(' ')
                    if (parts.size == 2) {
                        ranks[parts[0] to parts[1]] = rank++
                    }
                }
            }
            return ClipBpeTokenizer(encoder, ranks, maxLength)
        }

        /** OpenAI GPT-2 / CLIP byte-to-printable-Unicode bijection. */
        internal fun buildByteEncoder(): Map<Int, Char> {
            val bs = ArrayList<Int>(256)
            for (b in '!'.code..'~'.code) bs.add(b)
            for (b in '¡'.code..'¬'.code) bs.add(b)
            for (b in '®'.code..'ÿ'.code) bs.add(b)
            val cs = ArrayList<Int>(bs)
            var n = 0
            for (b in 0..255) {
                if (b !in bs) {
                    bs.add(b)
                    cs.add(256 + n)
                    n++
                }
            }
            return HashMap<Int, Char>(256).apply {
                for (i in bs.indices) put(bs[i], cs[i].toChar())
            }
        }

        /** Minimal pure-JVM parser for flat JSON object {"token": 123, ...}. */
        internal fun parseFlatJsonStringIntMap(raw: String): Map<String, Int> {
            val out = HashMap<String, Int>(52_000)
            var i = 0
            val len = raw.length
            while (i < len && raw[i] != '{') i++
            i++ // skip '{'
            val sb = StringBuilder(32)
            while (i < len) {
                while (i < len && (raw[i].isWhitespace() || raw[i] == ',')) i++
                if (i >= len || raw[i] == '}') break
                if (raw[i] != '"') {
                    i++
                    continue
                }
                i++ // skip opening quote
                sb.setLength(0)
                while (i < len) {
                    val ch = raw[i++]
                    if (ch == '"') break
                    if (ch == '\\' && i < len) {
                        val esc = raw[i++]
                        when (esc) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 <= len) {
                                    val hex = raw.substring(i, i + 4)
                                    val code = hex.toIntOrNull(16)
                                    if (code != null) sb.append(code.toChar())
                                    i += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                while (i < len && raw[i] != ':') i++
                i++ // skip ':'
                while (i < len && raw[i].isWhitespace()) i++
                var num = 0
                var neg = false
                if (i < len && raw[i] == '-') {
                    neg = true
                    i++
                }
                while (i < len && raw[i].isDigit()) {
                    num = num * 10 + (raw[i] - '0')
                    i++
                }
                out[sb.toString()] = if (neg) -num else num
            }
            return out
        }
    }
}
