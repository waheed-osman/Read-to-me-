package com.example.data.parser

object LanguageDetector {

    fun detectLanguageCode(text: String): String {
        if (text.isBlank()) return "ar"

        var arabicCount = 0
        var urduSpecificCount = 0
        var cyrillicCount = 0
        var latinCount = 0

        for (ch in text) {
            when {
                ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF' -> {
                    arabicCount++
                    if (ch in setOf('پ', 'چ', 'ژ', 'گ', 'ٹ', 'ڈ', 'ڑ', 'ں', 'ے', 'ہ')) {
                        urduSpecificCount++
                    }
                }
                ch in '\u0400'..'\u04FF' -> cyrillicCount++
                ch in 'A'..'Z' || ch in 'a'..'z' || ch in '\u00C0'..'\u024F' -> latinCount++
            }
        }

        val total = arabicCount + cyrillicCount + latinCount
        if (total == 0) return "ar"

        if (arabicCount * 100 / total >= 20) {
            return if (urduSpecificCount > 3) "ur" else "ar"
        }

        if (cyrillicCount * 100 / total >= 25) {
            return "ru"
        }

        val sample = text.lowercase()
        return when {
            sample.any { it in setOf('ğ', 'ş', 'ı', 'İ') } -> "tr"
            sample.any { it in setOf('ä', 'ö', 'ü', 'ß') } &&
                listOf(" der ", " die ", " und ", " das ", " ist ").any { sample.contains(it) } -> "de"
            sample.any { it in setOf('ñ', '¿', '¡') } ||
                listOf(" el ", " la ", " los ", " que ", " para ").count { sample.contains(it) } >= 2 -> "es"
            sample.any { it in setOf('é', 'è', 'ê', 'à', 'ç', 'œ') } ||
                listOf(" le ", " les ", " des ", " est ", " dans ", " pour ").count { sample.contains(it) } >= 2 -> "fr"
            listOf(" il ", " che ", " per ", " con ", " una ").count { sample.contains(it) } >= 2 -> "it"
            else -> "en"
        }
    }

    fun resolveEffectiveLanguageCode(preferredCode: String, globalDefaultCode: String, text: String): String {
        return when {
            preferredCode != "auto" -> preferredCode
            globalDefaultCode != "auto" -> globalDefaultCode
            else -> detectLanguageCode(text)
        }
    }
}
