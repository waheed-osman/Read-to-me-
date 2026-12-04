package com.example

import com.example.data.parser.DocumentParser
import com.example.data.parser.LanguageDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun languageDetector_identifiesArabicAndEuropeanLanguages() {
        assertEquals("ar", LanguageDetector.detectLanguageCode("مرحبا بكم في قارئ الكتب والعرائض"))
        assertEquals("en", LanguageDetector.detectLanguageCode("Hello world, this is an English book."))
        assertEquals("fr", LanguageDetector.detectLanguageCode("Bonjour, le livre est dans la bibliothèque pour vous."))
    }

    @Test
    fun parseRawText_splitsLongParagraphsIntoSegments() {
        val longText = List(12) { "هذه جملة طويلة لاختبار تقسيم النص العربي إلى فقرات مناسبة للقراءة الصوتية." }
            .joinToString(" ")
        val result = DocumentParser.parseRawText(longText)
        assertTrue(result.segments.size > 1)
        assertEquals("ar", result.detectedLanguageCode)
    }
}
