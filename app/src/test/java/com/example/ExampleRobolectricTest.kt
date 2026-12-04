package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DocumentType
import com.example.data.parser.DocumentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("اقرألي", appName)
    }

    @Test
    fun `parse docx file extracts Arabic paragraphs and headings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDocx = File(context.cacheDir, "sample_petition.docx")
        val xmlContent = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>عريضة طلب رسمية</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>نتقدم إلى سيادتكم بهذه العريضة للنظر في الموضوع المذكور.</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(tempDocx)).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(xmlContent.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val parsed = DocumentParser.parseFile(tempDocx, DocumentType.DOCX)
        tempDocx.delete()

        assertEquals("ar", parsed.detectedLanguageCode)
        assertEquals(2, parsed.segments.size)
        assertTrue(parsed.segments[0].isHeading)
        assertEquals("عريضة طلب رسمية", parsed.segments[0].text)
    }
}
