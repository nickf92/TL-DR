package it.tldl.app.core.stt

/**
 * Rule-based Italian text cleaner: removes non-lexical hesitations,
 * fixes spacing around punctuation and capitalizes sentences.
 */
class TextCleaner : TextCleanerEngine {
    companion object {
        // Only non-lexical hesitations: words like "tipo", "senta" or "cioè" carry meaning and must stay.
        private val FILLER_REGEX = Regex("(?i)(?<=^|[\\s,.?!])(e+h+m*|u+h*m+|m{2,})(?=$|[\\s,.?!])[\\s,]*")
        private val PUNCT_SPACE_REMOVE_REGEX = Regex("\\s+([,.?!])")
        // A period is followed by a space only before an uppercase letter, so "...", URLs and emails stay intact.
        private val PUNCT_SPACE_ADD_REGEX = Regex("([,?!])(\\p{L})|(\\.)(\\p{Lu})")
        private val CAPITALIZATION_REGEX = Regex("(^|[.?!]\\s+)([a-zàèéìòù])")
        private val DOUBLE_SPACE_REGEX = Regex("\\s+")
    }

    override fun cleanText(rawText: String): String = cleanRuleBased(rawText)

    private fun cleanRuleBased(rawText: String): String {
        if (rawText.isBlank()) return rawText

        var cleaned = rawText

        // 1. Remove common Italian spoken filler words
        cleaned = cleaned.replace(FILLER_REGEX, "")

        // 2. Fix spaces around punctuation (, . ? !)
        cleaned = cleaned.replace(PUNCT_SPACE_REMOVE_REGEX, "$1")
        cleaned = cleaned.replace(PUNCT_SPACE_ADD_REGEX) { match ->
            val (comma, commaNext, dot, dotNext) = match.destructured
            if (comma.isNotEmpty()) "$comma $commaNext" else "$dot $dotNext"
        }

        // 3. Capitalize first letter of sentences
        cleaned = cleaned.replace(CAPITALIZATION_REGEX) { match ->
            match.groupValues[1] + match.groupValues[2].uppercase()
        }

        // 4. Normalize double spaces and trim
        cleaned = cleaned.replace(DOUBLE_SPACE_REGEX, " ").trim()

        return cleaned
    }
}
