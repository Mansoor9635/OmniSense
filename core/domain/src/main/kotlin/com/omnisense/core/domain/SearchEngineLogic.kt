package com.omnisense.core.domain

import kotlin.math.min

/**
 * Layer 1 instant metadata & filename matcher:
 * exact -> prefix -> token -> acronym -> subsequence -> bounded Damerau-Levenshtein typo tolerance.
 * Pure Kotlin/JVM with deterministic scoring and genuine matched character ranges.
 */
object MetadataMatcher {

    data class MatchOutcome(
        val score: Double,
        val isExact: Boolean,
        val evidence: MatchEvidence,
        val matchedRanges: List<TextRange>,
    )

    fun match(item: IndexedItem, queryText: String): MatchOutcome? {
        val q = queryText.trim().lowercase()
        if (q.isEmpty()) return null

        val titleLower = item.title.lowercase()
        val stem = titleLower.substringBeforeLast('.', titleLower)
        val pathLower = item.displayPath.lowercase()
        val defaultEvidence = when (item.kind) {
            ItemKind.APP -> EvidenceType.APP_NAME to "App name"
            ItemKind.SETTING -> EvidenceType.SETTINGS_SHORTCUT to "Settings shortcut"
            else -> EvidenceType.FILENAME to "Filename"
        }

        // 1. Exact match on full title or filename stem
        if (titleLower == q || stem == q) {
            return MatchOutcome(
                score = 100.0,
                isExact = true,
                evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                matchedRanges = listOf(TextRange(0, min(q.length, item.title.length))),
            )
        }

        // 2. Prefix match
        if (titleLower.startsWith(q)) {
            return MatchOutcome(
                score = 80.0 - (titleLower.length - q.length).coerceAtMost(20) * 0.2,
                isExact = false,
                evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                matchedRanges = listOf(TextRange(0, q.length)),
            )
        }

        // 3. Direct substring in title
        val subIdx = titleLower.indexOf(q)
        if (subIdx >= 0) {
            return MatchOutcome(
                score = 65.0 - subIdx.coerceAtMost(20) * 0.3,
                isExact = false,
                evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                matchedRanges = listOf(TextRange(subIdx, subIdx + q.length)),
            )
        }

        // 4. Token-all match in title
        val qTokens = q.split(TOKEN_SPLIT).filter { it.isNotEmpty() }
        if (qTokens.size > 1 && qTokens.all { titleLower.contains(it) }) {
            val ranges = qTokens.mapNotNull { tok ->
                val idx = titleLower.indexOf(tok)
                if (idx >= 0) TextRange(idx, idx + tok.length) else null
            }
            return MatchOutcome(
                score = 58.0,
                isExact = false,
                evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                matchedRanges = ranges.sortedBy { it.start },
            )
        }

        // 5. Acronym match (e.g., "osn" -> "OperatingSystemNotes.pdf")
        if (q.length in 2..8 && !q.contains(' ')) {
            val acronym = buildAcronym(item.title.substringBeforeLast('.', item.title))
            if (acronym.startsWith(q)) {
                return MatchOutcome(
                    score = 50.0,
                    isExact = false,
                    evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                    matchedRanges = emptyList(),
                )
            }
        }

        // 6. Substring in display path
        val pathIdx = pathLower.indexOf(q)
        if (pathIdx >= 0) {
            return MatchOutcome(
                score = 42.0,
                isExact = false,
                evidence = MatchEvidence(EvidenceType.PATH, "Folder path"),
                matchedRanges = emptyList(),
            )
        }

        // 7. Bounded typo tolerance on title tokens
        val titleTokens = stem.split(TOKEN_SPLIT).filter { it.length >= 3 }
        for (qt in qTokens) {
            if (qt.length < 4) continue
            val maxDist = if (qt.length >= 7) 2 else 1
            for (tt in titleTokens) {
                if (kotlin.math.abs(qt.length - tt.length) > maxDist) continue
                val dist = damerauLevenshtein(qt, tt)
                if (dist in 1..maxDist) {
                    val idx = titleLower.indexOf(tt)
                    val ranges = if (idx >= 0) listOf(TextRange(idx, idx + tt.length)) else emptyList()
                    return MatchOutcome(
                        score = 34.0 - dist * 6.0,
                        isExact = false,
                        evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                        matchedRanges = ranges,
                    )
                }
            }
        }

        // 8. Subsequence fallback for compact non-space queries
        if (q.length in 3..12 && !q.contains(' ') && isSubsequence(q, stem)) {
            return MatchOutcome(
                score = 22.0,
                isExact = false,
                evidence = MatchEvidence(defaultEvidence.first, defaultEvidence.second),
                matchedRanges = emptyList(),
            )
        }

        return null
    }

    private fun buildAcronym(name: String): String {
        val sb = StringBuilder()
        var prevWasSepOrLower = true
        for (c in name) {
            when {
                c == '_' || c == '-' || c == ' ' || c == '.' -> prevWasSepOrLower = true
                c.isUpperCase() -> {
                    sb.append(c.lowercaseChar())
                    prevWasSepOrLower = false
                }
                prevWasSepOrLower && c.isLetterOrDigit() -> {
                    sb.append(c.lowercaseChar())
                    prevWasSepOrLower = false
                }
                else -> prevWasSepOrLower = false
            }
        }
        return sb.toString()
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        var i = 0
        var j = 0
        while (i < needle.length && j < haystack.length) {
            if (needle[i] == haystack[j]) i++
            j++
        }
        return i == needle.length
    }

    internal fun damerauLevenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }

    private val TOKEN_SPLIT = Regex("[\\s_\\-./()\\[\\]]+")
}

/**
 * Reciprocal Rank Fusion (k = 60) matching /docs/cross-platform-contract.md Section 3.
 * Preserves deterministic tie-breaking, exact-match safeguards, and deduplicated evidence union.
 */
object RrfRanker {
    const val DEFAULT_K = 60.0
    private const val EXACT_SAFEGUARD_BOOST = 0.05

    data class LayerHit(
        val item: IndexedItem,
        val rank: Int, // 1-indexed within layer
        val isExact: Boolean = false,
        val snippet: MatchSnippet? = null,
        val evidences: List<MatchEvidence> = emptyList(),
        val entities: List<EntityHit> = emptyList(),
    )

    fun fuse(
        layer1: List<LayerHit>,
        layer2: List<LayerHit>,
        layer3: List<LayerHit> = emptyList(),
        profile: RankingProfile = RankingProfile.BALANCED,
        k: Double = DEFAULT_K,
    ): List<SearchResult> {
        data class Acc(
            var item: IndexedItem,
            var s1: Double = 0.0,
            var s2: Double = 0.0,
            var s3: Double = 0.0,
            var exact: Boolean = false,
            var bestSnippet: MatchSnippet? = null,
            val evidences: LinkedHashMap<String, MatchEvidence> = LinkedHashMap(),
            val entities: LinkedHashMap<String, EntityHit> = LinkedHashMap(),
        )

        val map = HashMap<String, Acc>(layer1.size + layer2.size + layer3.size)

        fun addLayer(hits: List<LayerHit>, weight: Double, slot: Int) {
            for (hit in hits) {
                val contrib = weight / (k + hit.rank.coerceAtLeast(1))
                val acc = map.getOrPut(hit.item.itemId) { Acc(hit.item) }
                when (slot) {
                    1 -> if (contrib > acc.s1) acc.s1 = contrib
                    2 -> if (contrib > acc.s2) acc.s2 = contrib
                    3 -> if (contrib > acc.s3) acc.s3 = contrib
                }
                if (hit.isExact) acc.exact = true
                if (hit.snippet != null && (acc.bestSnippet == null || slot == 2)) {
                    acc.bestSnippet = hit.snippet
                }
                val isContentEvidence = slot == 2
                if (isContentEvidence) {
                    val existing = acc.evidences.values.toList()
                    acc.evidences.clear()
                    for (ev in hit.evidences) {
                        acc.evidences.putIfAbsent("${ev.type}:${ev.label}:${ev.pageNumber}:${ev.lineNumber}:${ev.timestampMs}", ev)
                    }
                    for (ev in existing) {
                        acc.evidences.putIfAbsent("${ev.type}:${ev.label}:${ev.pageNumber}:${ev.lineNumber}:${ev.timestampMs}", ev)
                    }
                } else {
                    for (ev in hit.evidences) {
                        acc.evidences.putIfAbsent("${ev.type}:${ev.label}:${ev.pageNumber}:${ev.lineNumber}:${ev.timestampMs}", ev)
                    }
                }
                for (ent in hit.entities) {
                    acc.entities.putIfAbsent(ent.entityId, ent)
                }
            }
        }

        addLayer(layer1, profile.wL1, 1)
        addLayer(layer2, profile.wL2, 2)
        addLayer(layer3, profile.wL3, 3)

        val ordered = map.values.sortedWith(
            compareByDescending<Acc> { it.s1 + it.s2 + it.s3 + if (it.exact) EXACT_SAFEGUARD_BOOST else 0.0 }
                .thenByDescending { it.exact }
                .thenByDescending { it.item.modifiedEpochMs }
                .thenBy { it.item.title.lowercase().length }
                .thenBy { it.item.itemId }
        )

        return ordered.mapIndexed { idx, acc ->
            val total = acc.s1 + acc.s2 + acc.s3 + if (acc.exact) EXACT_SAFEGUARD_BOOST else 0.0
            SearchResult(
                item = acc.item,
                rank = idx + 1,
                rrfScore = total,
                scoreBreakdown = ScoreBreakdown(
                    layer1Metadata = acc.s1,
                    layer2Fts5 = acc.s2,
                    layer3Semantic = acc.s3,
                    exactSafeguardApplied = acc.exact,
                ),
                snippet = acc.bestSnippet,
                evidences = acc.evidences.values.toList(),
                entities = acc.entities.values.toList(),
            )
        }
    }
}
