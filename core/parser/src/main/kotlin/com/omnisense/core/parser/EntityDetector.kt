package com.omnisense.core.parser

import com.omnisense.core.domain.EntityCategory
import com.omnisense.core.domain.EntityHit

/**
 * Local structured-entity and potential-secret detector.
 * Sensitive matches are ALWAYS masked before leaving the detector.
 */
object EntityDetector {

    fun detect(itemId: String, text: String, locationLabel: String): List<EntityHit> {
        if (text.isBlank()) return emptyList()
        val hits = mutableListOf<EntityHit>()
        var idx = 0

        fun addHit(cat: EntityCategory, raw: String, sensitive: Boolean, ruleId: String) {
            val masked = if (sensitive) maskSecret(raw) else raw.take(64)
            hits += EntityHit(
                entityId = "${itemId}_${ruleId}_$idx",
                itemId = itemId,
                category = cat,
                maskedPreview = masked,
                isSensitive = sensitive,
                locationLabel = locationLabel,
                detectorRuleId = ruleId,
            )
            idx++
        }

        API_KEY_REGEX.findAll(text).forEach { addHit(EntityCategory.API_KEY_LIKE, it.value, true, "rule_secret_prefix_v1") }
        JWT_REGEX.findAll(text).forEach { addHit(EntityCategory.JWT_LIKE, it.value, true, "rule_jwt_v1") }
        EMAIL_REGEX.findAll(text).forEach { addHit(EntityCategory.EMAIL, it.value, true, "rule_email_v1") }
        CARD_CANDIDATE_REGEX.findAll(text).forEach { m ->
            val digits = m.value.filter { it.isDigit() }
            if (digits.length in 13..19 && luhnCheck(digits)) {
                addHit(EntityCategory.CARD_LIKE, m.value, true, "rule_luhn_card_v1")
            }
        }
        LOCALHOST_REGEX.findAll(text).forEach { addHit(EntityCategory.LOCALHOST_URL, it.value, false, "rule_localhost_v1") }
        HEX_COLOR_REGEX.findAll(text).forEach { addHit(EntityCategory.HEX_COLOR, it.value, false, "rule_hex_v1") }
        CURRENCY_REGEX.findAll(text).forEach { addHit(EntityCategory.CURRENCY, it.value, false, "rule_currency_v1") }
        PASSWORD_LABEL_REGEX.findAll(text).forEach { addHit(EntityCategory.PASSWORD_LABEL, it.value, true, "rule_pw_label_v1") }

        return hits.distinctBy { "${it.category}:${it.maskedPreview}" }
    }

    fun maskSecret(raw: String): String {
        val clean = raw.trim()
        if (clean.length <= 6) return "••••••"
        val head = clean.take(3)
        val tail = clean.takeLast(4)
        return "$head••••••$tail"
    }

    internal fun luhnCheck(digits: String): Boolean {
        var sum = 0
        var doubleNext = false
        for (i in digits.lastIndex downTo 0) {
            var d = digits[i] - '0'
            if (doubleNext) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleNext = !doubleNext
        }
        return sum % 10 == 0
    }

    private val API_KEY_REGEX = Regex("\\b(?:sk-[A-Za-z0-9_\\-]{16,}|ghp_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_\\-]{30,})\\b")
    private val JWT_REGEX = Regex("\\beyJ[A-Za-z0-9_\\-]{10,}\\.eyJ[A-Za-z0-9_\\-]{10,}\\.[A-Za-z0-9_\\-]{10,}\\b")
    private val EMAIL_REGEX = Regex("\\b[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}\\b")
    private val CARD_CANDIDATE_REGEX = Regex("\\b(?:\\d[ -]*?){13,19}\\b")
    private val LOCALHOST_REGEX = Regex("https?://(?:localhost|127\\.0\\.0\\.1)(?::\\d{2,5})?(?:/[^\\s]*)?")
    private val HEX_COLOR_REGEX = Regex("#[0-9A-Fa-f]{6}\\b")
    private val CURRENCY_REGEX = Regex("(?:\\$|€|£|₹)\\s?\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?\\b")
    private val PASSWORD_LABEL_REGEX = Regex("(?i)\\b(?:password|passcode|api[_\\s]?key)\\s*[:=]\\s*\\S{4,}")
}
