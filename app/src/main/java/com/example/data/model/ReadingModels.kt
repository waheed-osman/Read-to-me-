package com.example.data.model

import kotlinx.serialization.Serializable

enum class DocumentType(val extension: String, val displayNameAr: String) {
    PDF("pdf", "PDF"),
    DOCX("docx", "Word (.docx)"),
    DOC("doc", "Word (.doc)"),
    RTF("rtf", "RTF"),
    TXT("txt", "نص")
}

enum class DocumentCategory(val displayNameAr: String) {
    BOOK("كتاب"),
    PETITION("عريضة"),
    DOCUMENT("مستند")
}

enum class ReaderSurfaceTheme(val displayNameAr: String) {
    SYSTEM("تلقائي"),
    PAPER("ورقي دافئ"),
    SEPIA("سيبيا مريح"),
    NIGHT("ليلي")
}

@Serializable
data class TextSegment(
    val index: Int,
    val pageNumber: Int = 1,
    val text: String,
    val isHeading: Boolean = false
)

data class ReadingLanguageOption(
    val code: String,
    val localeTag: String,
    val nativeName: String,
    val arabicName: String
)

object SupportedReadingLanguages {
    val ALL = listOf(
        ReadingLanguageOption("auto", "auto", "Auto-Detect", "تلقائي حسب النص"),
        ReadingLanguageOption("ar", "ar-SA", "العربية", "العربية"),
        ReadingLanguageOption("en", "en-US", "English", "الإنجليزية"),
        ReadingLanguageOption("fr", "fr-FR", "Français", "الفرنسية"),
        ReadingLanguageOption("es", "es-ES", "Español", "الإسبانية"),
        ReadingLanguageOption("de", "de-DE", "Deutsch", "الألمانية"),
        ReadingLanguageOption("tr", "tr-TR", "Türkçe", "التركية"),
        ReadingLanguageOption("it", "it-IT", "Italiano", "الإيطالية"),
        ReadingLanguageOption("ru", "ru-RU", "Русский", "الروسية"),
        ReadingLanguageOption("ur", "ur-PK", "اردو", "الأردية")
    )

    fun findByCode(code: String): ReadingLanguageOption =
        ALL.firstOrNull { it.code == code } ?: ALL.first()
}
