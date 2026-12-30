package com.omnisense.core.parser

import com.google.common.truth.Truth.assertThat
import com.omnisense.core.domain.EntityCategory
import com.omnisense.core.domain.FilterOperator
import com.omnisense.core.domain.FilterType
import org.junit.Test
import java.time.LocalDate

class ParserAndEntityTest {

    private val parser = NaturalLanguageQueryParser { LocalDate.of(2026, 12, 31) }

    @Test
    fun parsesTaxPdfLastMonthOverOneMb() {
        val q = parser.parse("tax pdf from last month over 1 mb")
        assertThat(q.residualTerms).containsExactly("tax")
        assertThat(q.filters.any { it.type == FilterType.KIND && it.values.contains("PDF") }).isTrue()
        assertThat(q.filters.any { it.type == FilterType.DATE_RANGE && it.values == listOf("2026-11-01", "2026-11-30") }).isTrue()
        assertThat(q.filters.any { it.type == FilterType.SIZE_BYTES && it.operator == FilterOperator.GTE && it.values == listOf("1048576") }).isTrue()
    }

    @Test
    fun parsesScreenshotError404AndQuotedPhrase() {
        val q = parser.parse("screenshot \"error 404\" api")
        assertThat(q.exactPhrases).containsExactly("error 404")
        assertThat(q.residualTerms).containsExactly("api")
        assertThat(q.filters.any { it.label == "Screenshots" }).isTrue()
    }

    @Test
    fun preservesUnrecognizedWordsAndUnicode() {
        val q = parser.parse("résumé量子 notes")
        assertThat(q.residualTerms).containsExactly("résumé量子", "notes").inOrder()
        assertThat(q.filters).isEmpty()
    }

    @Test
    fun entityDetector_masksSecretsAndNeverLeaksFullToken() {
        val fakeKey = "sk-test_9876543210abcdef12345"
        val hits = EntityDetector.detect("itm_1", "token=$fakeKey email=dev@example.com http://localhost:8080/api #2DD4BF", "Line 1")
        val keyHit = hits.first { it.category == EntityCategory.API_KEY_LIKE }
        assertThat(keyHit.isSensitive).isTrue()
        assertThat(keyHit.maskedPreview).doesNotContain("9876543210")
        assertThat(keyHit.maskedPreview).contains("••••••")
        assertThat(hits.any { it.category == EntityCategory.EMAIL }).isTrue()
        assertThat(hits.any { it.category == EntityCategory.LOCALHOST_URL }).isTrue()
        assertThat(hits.any { it.category == EntityCategory.HEX_COLOR }).isTrue()
    }
}
