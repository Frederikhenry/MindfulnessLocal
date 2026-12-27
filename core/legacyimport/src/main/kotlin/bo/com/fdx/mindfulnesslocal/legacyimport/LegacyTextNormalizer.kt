package bo.com.fdx.mindfulnesslocal.legacyimport

import java.text.Normalizer
import java.util.Locale

object LegacyTextNormalizer {
    private val whitespaceRegex = Regex("\\s+")
    private val diacriticsRegex = Regex("\\p{M}+")

    fun collapseWhitespace(value: String): String =
        value.trim().replace(whitespaceRegex, " ")

    fun normalizeComparable(value: String): String {
        val collapsed = collapseWhitespace(value)
        if (collapsed.isEmpty()) return ""
        val decomposed = Normalizer.normalize(collapsed, Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "").lowercase(Locale.ROOT)
    }
}
