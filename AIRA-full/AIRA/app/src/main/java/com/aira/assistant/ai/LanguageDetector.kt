package com.aira.assistant.ai

enum class DetectedLanguage { English, Telugu, Hindi }

/** Detects the language of recognised/typed text from its script. */
object LanguageDetector {
    fun detect(text: String): DetectedLanguage? {
        var te = 0
        var hi = 0
        var en = 0
        for (c in text) {
            when {
                c.code in 0x0C00..0x0C7F -> te++
                c.code in 0x0900..0x097F -> hi++
                c in 'a'..'z' || c in 'A'..'Z' -> en++
            }
        }
        val total = te + hi + en
        if (total == 0) return null
        val (best, count) = listOf(
            DetectedLanguage.Telugu to te,
            DetectedLanguage.Hindi to hi,
            DetectedLanguage.English to en
        ).maxByOrNull { it.second }!!
        return if (count * 10 >= total * 6) best else null
    }
}
