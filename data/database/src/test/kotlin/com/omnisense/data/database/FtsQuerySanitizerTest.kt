package com.omnisense.data.database

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FtsQuerySanitizerTest {

    @Test
    fun quotesTermsAndStripsSyntaxBreakingPunctuation() {
        val q = FtsQuerySanitizer.buildQuery(listOf("error-404", "C++:", "(auth)"), listOf("not found"))
        assertThat(q).isNotNull()
        assertThat(q).contains("\"not found\"")
        assertThat(q).contains("\"error-404\"*")
        assertThat(q).doesNotContain("(")
        assertThat(q).doesNotContain(")")
    }

    @Test
    fun returnsNullWhenOnlyPunctuation() {
        assertThat(FtsQuerySanitizer.buildQuery(listOf(":::", "\"\""), emptyList())).isNull()
    }
}
