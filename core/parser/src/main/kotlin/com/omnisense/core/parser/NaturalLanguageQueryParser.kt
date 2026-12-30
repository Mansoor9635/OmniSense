package com.omnisense.core.parser

import com.omnisense.core.domain.FilterOperator
import com.omnisense.core.domain.FilterSource
import com.omnisense.core.domain.FilterType
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.RankingProfile
import com.omnisense.core.domain.SearchFilter
import com.omnisense.core.domain.SearchQuery
import com.omnisense.core.domain.SearchScope
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Offline natural-language query parser matching /docs/cross-platform-contract.md Section 3.
 * Never discards unrecognized text — all remaining words stay in residualTerms.
 */
class NaturalLanguageQueryParser(
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) {
    fun parse(
        rawQuery: String,
        activeScope: SearchScope = SearchScope.ALL,
        userFilters: List<SearchFilter> = emptyList(),
        rankingProfile: RankingProfile = RankingProfile.BALANCED,
        queryId: String = "q_${UUID.randomUUID().toString().take(8)}",
        includeSemantic: Boolean = true,
    ): SearchQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return SearchQuery(
                queryId = queryId,
                rawQuery = rawQuery,
                scope = activeScope,
                rankingProfile = rankingProfile,
                filters = userFilters,
                includeSemantic = includeSemantic,
            )
        }

        val parsedFilters = mutableListOf<SearchFilter>()
        val exactPhrases = mutableListOf<String>()

        // 1. Extract quoted exact phrases first and replace with spaces
        var working = QUOTED_PHRASE.replace(trimmed) { m ->
            val phrase = m.groupValues[1].trim()
            if (phrase.isNotEmpty()) exactPhrases += phrase
            " "
        }

        // 2. Extract size expressions (e.g. "over 500 mb", "under 100 kb", ">5mb", "< 2 gb")
        working = SIZE_REGEX.replace(working) { m ->
            val opRaw = (m.groupValues[1].ifEmpty { m.groupValues[2] }).lowercase()
            val num = m.groupValues[3].toDoubleOrNull() ?: return@replace m.value
            val unit = m.groupValues[4].lowercase()
            val multiplier = when (unit) {
                "b" -> 1L
                "kb" -> 1024L
                "mb" -> 1024L * 1024L
                "gb" -> 1024L * 1024L * 1024L
                else -> 1024L * 1024L
            }
            val bytes = (num * multiplier).toLong()
            val isGte = opRaw in setOf("over", "above", ">", ">=", "larger than", "bigger than", "more than")
            val op = if (isGte) FilterOperator.GTE else FilterOperator.LTE
            val numLabel = if (num % 1.0 == 0.0) num.toInt().toString() else num.toString()
            val prefix = if (isGte) "Over" else "Under"
            parsedFilters += SearchFilter(
                id = "p_size_${bytes}_${op.name}",
                type = FilterType.SIZE_BYTES,
                operator = op,
                values = listOf(bytes.toString()),
                label = "$prefix $numLabel ${unit.uppercase()}",
                source = FilterSource.PARSED,
            )
            " "
        }

        // 3. Extract date expressions
        val today = todayProvider()
        for ((regex, builder) in dateRules(today)) {
            working = regex.replace(working) { m ->
                val (start, end, label) = builder(m)
                parsedFilters += SearchFilter(
                    id = "p_date_${start}_${end}",
                    type = FilterType.DATE_RANGE,
                    operator = FilterOperator.BETWEEN,
                    values = listOf(start.toString(), end.toString()),
                    label = label,
                    source = FilterSource.PARSED,
                )
                " "
            }
        }

        // 4. Extract type/collection keywords while stripping only recognized tokens + trivial filler ("from", "in") when a filter was parsed
        val tokens = working.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val residual = mutableListOf<String>()
        var extractedFilterCount = parsedFilters.size

        for (rawTok in tokens) {
            val tok = rawTok.lowercase().trim(',', ';', ':')
            val kindHit = TYPE_TOKENS[tok]
            when {
                kindHit != null -> {
                    parsedFilters += SearchFilter(
                        id = "p_kind_${kindHit.first.name}",
                        type = FilterType.KIND,
                        operator = FilterOperator.IN,
                        values = kindHit.second.map { it.name },
                        label = kindHit.third,
                        source = FilterSource.PARSED,
                    )
                    extractedFilterCount++
                }
                tok == "receipt" || tok == "receipts" || tok == "invoice" || tok == "invoices" -> {
                    // Keep keyword in residual so FTS matches receipt/invoice content, AND add friendly context filter
                    residual += rawTok
                    parsedFilters += SearchFilter(
                        id = "p_has_text_receipt",
                        type = FilterType.HAS_TEXT,
                        operator = FilterOperator.EQ,
                        values = listOf("true"),
                        label = "Has text",
                        source = FilterSource.PARSED,
                    )
                }
                tok == "qr" || tok == "barcode" || tok == "barcodes" -> {
                    parsedFilters += SearchFilter(
                        id = "p_has_barcode",
                        type = FilterType.HAS_BARCODE,
                        operator = FilterOperator.EQ,
                        values = listOf("true"),
                        label = "Has QR / barcode",
                        source = FilterSource.PARSED,
                    )
                    extractedFilterCount++
                }
                tok == "duplicate" || tok == "duplicates" -> {
                    parsedFilters += SearchFilter(
                        id = "p_dup_exact",
                        type = FilterType.DUPLICATE_CLASS,
                        operator = FilterOperator.EQ,
                        values = listOf("exact"),
                        label = "Duplicates",
                        source = FilterSource.PARSED,
                    )
                    extractedFilterCount++
                }
                tok == "large" || tok == "big" -> {
                    parsedFilters += SearchFilter(
                        id = "p_size_large",
                        type = FilterType.SIZE_BYTES,
                        operator = FilterOperator.GTE,
                        values = listOf((10L * 1024L * 1024L).toString()),
                        label = "Over 10 MB",
                        source = FilterSource.PARSED,
                    )
                    extractedFilterCount++
                }
                else -> residual += rawTok
            }
        }

        // Remove dangling connector words ONLY if at least one filter was parsed AND other residual words exist
        val cleanedResidual = if (extractedFilterCount > 0 && residual.size > 1) {
            residual.filterNot { it.lowercase() in FILLER_WORDS }.ifEmpty { residual }
        } else {
            residual
        }

        // Deduplicate parsed filters by id and merge with user filters (user chips take precedence)
        val mergedFilters = LinkedHashMap<String, SearchFilter>()
        for (f in userFilters) mergedFilters[f.id] = f
        for (f in parsedFilters) {
            val dupType = mergedFilters.values.any { it.type == f.type && it.source != FilterSource.PARSED }
            if (!dupType) mergedFilters.putIfAbsent(f.id, f)
        }

        // Guard: if all words were parsed as filler/type (e.g. user literally typed "pdf"), keep residual empty so filter-browse works cleanly
        return SearchQuery(
            queryId = queryId,
            rawQuery = rawQuery,
            residualTerms = cleanedResidual,
            exactPhrases = exactPhrases,
            scope = activeScope,
            rankingProfile = rankingProfile,
            filters = mergedFilters.values.toList(),
            includeSemantic = includeSemantic,
        )
    }

    private fun dateRules(today: LocalDate): List<Pair<Regex, (MatchResult) -> Triple<LocalDate, LocalDate, String>>> = listOf(
        Regex("\\btoday\\b", RegexOption.IGNORE_CASE) to {
            Triple(today, today, "Today")
        },
        Regex("\\byesterday\\b", RegexOption.IGNORE_CASE) to {
            val y = today.minusDays(1)
            Triple(y, y, "Yesterday")
        },
        Regex("\\blast\\s+(\\d{1,3})\\s+days?\\b", RegexOption.IGNORE_CASE) to { m ->
            val days = m.groupValues[1].toLongOrNull()?.coerceIn(1, 365) ?: 7L
            Triple(today.minusDays(days - 1), today, "Last $days days")
        },
        Regex("\\blast\\s+week\\b", RegexOption.IGNORE_CASE) to {
            Triple(today.minusDays(6), today, "Last 7 days")
        },
        Regex("\\bthis\\s+month\\b", RegexOption.IGNORE_CASE) to {
            val ym = YearMonth.from(today)
            Triple(ym.atDay(1), ym.atEndOfMonth(), "This month")
        },
        Regex("\\blast\\s+month\\b", RegexOption.IGNORE_CASE) to {
            val ym = YearMonth.from(today).minusMonths(1)
            Triple(ym.atDay(1), ym.atEndOfMonth(), "Last month")
        },
        Regex("\\bthis\\s+year\\b", RegexOption.IGNORE_CASE) to {
            Triple(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year, 12, 31), "This year")
        },
        Regex("\\blast\\s+year\\b", RegexOption.IGNORE_CASE) to {
            val yr = today.year - 1
            Triple(LocalDate.of(yr, 1, 1), LocalDate.of(yr, 12, 31), "Last year")
        },
        Regex("\\b(\\d{4}-\\d{2}-\\d{2})\\b") to { m ->
            val d = runCatching { LocalDate.parse(m.groupValues[1]) }.getOrElse { today }
            Triple(d, d, d.toString())
        },
    )

    companion object {
        private val QUOTED_PHRASE = Regex("\"([^\"]+)\"")
        private val SIZE_REGEX = Regex(
            "(?:\\b(over|above|under|below|larger\\s+than|bigger\\s+than|more\\s+than|smaller\\s+than|less\\s+than)\\s+|(>=|<=|>|<)\\s*)(\\d+(?:\\.\\d+)?)\\s*(gb|mb|kb|b)\\b",
            RegexOption.IGNORE_CASE,
        )
        private val FILLER_WORDS = setOf("from", "in", "on", "the", "my", "with", "files", "file", "of", "for", "and")

        private val TYPE_TOKENS: Map<String, Triple<ItemKind, List<ItemKind>, String>> = mapOf(
            "pdf" to Triple(ItemKind.PDF, listOf(ItemKind.PDF), "PDF"),
            "pdfs" to Triple(ItemKind.PDF, listOf(ItemKind.PDF), "PDF"),
            "screenshot" to Triple(ItemKind.SCREENSHOT, listOf(ItemKind.SCREENSHOT), "Screenshots"),
            "screenshots" to Triple(ItemKind.SCREENSHOT, listOf(ItemKind.SCREENSHOT), "Screenshots"),
            "photo" to Triple(ItemKind.IMAGE, listOf(ItemKind.IMAGE, ItemKind.SCREENSHOT), "Photos"),
            "photos" to Triple(ItemKind.IMAGE, listOf(ItemKind.IMAGE, ItemKind.SCREENSHOT), "Photos"),
            "image" to Triple(ItemKind.IMAGE, listOf(ItemKind.IMAGE, ItemKind.SCREENSHOT), "Images"),
            "images" to Triple(ItemKind.IMAGE, listOf(ItemKind.IMAGE, ItemKind.SCREENSHOT), "Images"),
            "video" to Triple(ItemKind.VIDEO, listOf(ItemKind.VIDEO), "Videos"),
            "videos" to Triple(ItemKind.VIDEO, listOf(ItemKind.VIDEO), "Videos"),
            "audio" to Triple(ItemKind.AUDIO, listOf(ItemKind.AUDIO), "Audio"),
            "recording" to Triple(ItemKind.AUDIO, listOf(ItemKind.AUDIO), "Audio"),
            "recordings" to Triple(ItemKind.AUDIO, listOf(ItemKind.AUDIO), "Audio"),
            "code" to Triple(ItemKind.CODE, listOf(ItemKind.CODE), "Code"),
            "zip" to Triple(ItemKind.ARCHIVE, listOf(ItemKind.ARCHIVE), "Archives"),
            "archive" to Triple(ItemKind.ARCHIVE, listOf(ItemKind.ARCHIVE), "Archives"),
            "archives" to Triple(ItemKind.ARCHIVE, listOf(ItemKind.ARCHIVE), "Archives"),
            "doc" to Triple(ItemKind.OFFICE_DOC, listOf(ItemKind.OFFICE_DOC, ItemKind.TEXT, ItemKind.PDF), "Documents"),
            "docs" to Triple(ItemKind.OFFICE_DOC, listOf(ItemKind.OFFICE_DOC, ItemKind.TEXT, ItemKind.PDF), "Documents"),
            "app" to Triple(ItemKind.APP, listOf(ItemKind.APP), "Apps"),
            "apps" to Triple(ItemKind.APP, listOf(ItemKind.APP), "Apps"),
            "setting" to Triple(ItemKind.SETTING, listOf(ItemKind.SETTING), "Settings"),
            "settings" to Triple(ItemKind.SETTING, listOf(ItemKind.SETTING), "Settings"),
        )
    }
}
