package com.example.data.parser

import android.util.Xml
import com.example.data.model.DocumentType
import com.example.data.model.TextSegment
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

data class ParsedDocumentResult(
    val pageCount: Int,
    val segments: List<TextSegment>,
    val detectedLanguageCode: String,
    val previewExcerpt: String
)

object DocumentParser {

    private const val MAX_SEGMENT_CHARS = 420

    fun detectDocumentType(fileName: String, mimeType: String?): DocumentType {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pdf") || mimeType == "application/pdf" -> DocumentType.PDF
            lower.endsWith(".docx") ||
                mimeType == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> DocumentType.DOCX
            lower.endsWith(".doc") || mimeType == "application/msword" -> DocumentType.DOC
            lower.endsWith(".rtf") || mimeType == "application/rtf" || mimeType == "text/rtf" -> DocumentType.RTF
            else -> DocumentType.TXT
        }
    }

    fun parseFile(file: File, type: DocumentType): ParsedDocumentResult {
        return when (type) {
            DocumentType.PDF -> parsePdf(file)
            DocumentType.DOCX -> parseDocx(file)
            DocumentType.DOC -> parseLegacyDoc(file)
            DocumentType.RTF -> parseRtf(file)
            DocumentType.TXT -> parsePlainText(file)
        }
    }

    fun parseRawText(rawText: String): ParsedDocumentResult {
        val segments = splitBlocksIntoSegments(
            rawText.lines().map { RawBlock(pageNumber = 1, text = it, isHeading = false) }
        )
        return finalizeResult(pageCount = 1, segments = segments)
    }

    private data class RawBlock(
        val pageNumber: Int,
        val text: String,
        val isHeading: Boolean
    )

    private fun parsePdf(file: File): ParsedDocumentResult {
        val blocks = mutableListOf<RawBlock>()
        var totalPages = 1

        PDDocument.load(file).use { document ->
            totalPages = document.numberOfPages.coerceAtLeast(1)
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            for (page in 1..totalPages) {
                stripper.startPage = page
                stripper.endPage = page
                val pageText = stripper.getText(document).orEmpty()
                val paragraphs = normalizePdfPageParagraphs(pageText)
                for (p in paragraphs) {
                    val isHeading = p.length in 3..80 && !p.endsWith(".") && !p.endsWith("،")
                    blocks.add(RawBlock(pageNumber = page, text = p, isHeading = isHeading))
                }
            }
        }

        val segments = splitBlocksIntoSegments(blocks)
        return finalizeResult(pageCount = totalPages, segments = segments)
    }

    private fun normalizePdfPageParagraphs(pageText: String): List<String> {
        val normalized = pageText.replace("\r\n", "\n").replace("\r", "\n")
        val rawParagraphs = normalized.split(Regex("\n\\s*\n"))
        val result = mutableListOf<String>()
        for (block in rawParagraphs) {
            val cleaned = block
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isNotEmpty()) {
                result.add(cleaned)
            }
        }
        if (result.isEmpty()) {
            val single = normalized.replace(Regex("\\s+"), " ").trim()
            if (single.isNotEmpty()) result.add(single)
        }
        return result
    }

    private fun parseDocx(file: File): ParsedDocumentResult {
        val blocks = mutableListOf<RawBlock>()
        var currentPage = 1

        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val parser = Xml.newPullParser()
                    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    parser.setInput(zip, "UTF-8")

                    var inParagraph = false
                    var isHeading = false
                    val paragraphBuffer = StringBuilder()

                    var eventType = parser.eventType
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        val tagName = parser.name
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                when (tagName) {
                                    "w:p" -> {
                                        inParagraph = true
                                        isHeading = false
                                        paragraphBuffer.clear()
                                    }
                                    "w:pStyle" -> {
                                        val styleVal = parser.getAttributeValue(null, "w:val").orEmpty()
                                        if (styleVal.contains("Heading", ignoreCase = true) ||
                                            styleVal.contains("Title", ignoreCase = true)
                                        ) {
                                            isHeading = true
                                        }
                                    }
                                    "w:br" -> {
                                        val brType = parser.getAttributeValue(null, "w:type")
                                        if (brType == "page") {
                                            currentPage++
                                        } else if (inParagraph) {
                                            paragraphBuffer.append('\n')
                                        }
                                    }
                                    "w:tab" -> {
                                        if (inParagraph) paragraphBuffer.append(' ')
                                    }
                                    "w:t" -> {
                                        if (inParagraph) {
                                            paragraphBuffer.append(parser.nextText())
                                        }
                                    }
                                }
                            }
                            XmlPullParser.END_TAG -> {
                                if (tagName == "w:p" && inParagraph) {
                                    val text = paragraphBuffer.toString()
                                        .replace(Regex("[ \\t]+"), " ")
                                        .trim()
                                    if (text.isNotEmpty()) {
                                        blocks.add(
                                            RawBlock(
                                                pageNumber = currentPage,
                                                text = text,
                                                isHeading = isHeading
                                            )
                                        )
                                    }
                                    inParagraph = false
                                }
                            }
                        }
                        eventType = parser.next()
                    }
                    break
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val segments = splitBlocksIntoSegments(blocks)
        val estimatedPages = if (currentPage > 1) currentPage else (segments.size / 8).coerceAtLeast(1)
        return finalizeResult(pageCount = estimatedPages, segments = segments)
    }

    private fun parseLegacyDoc(file: File): ParsedDocumentResult {
        val bytes = file.readBytes()
        // Some .doc files are actually RTF or DOCX renamed with .doc extension
        val headerStr = bytes.take(16).toByteArray().toString(StandardCharsets.US_ASCII)
        if (headerStr.startsWith("{\\rtf")) {
            return parseRtf(file)
        }
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            return parseDocx(file)
        }

        // Best-effort extraction of readable Unicode / Arabic & Latin text runs from OLE2 binary .doc
        val extracted = extractReadableRunsFromBinaryDoc(bytes)
        val blocks = extracted.lines()
            .map { it.trim() }
            .filter { it.length >= 3 }
            .map { RawBlock(pageNumber = 1, text = it, isHeading = false) }
        val segments = splitBlocksIntoSegments(blocks)
        val pageCount = (segments.size / 8).coerceAtLeast(1)
        return finalizeResult(pageCount = pageCount, segments = segments)
    }

    private fun extractReadableRunsFromBinaryDoc(bytes: ByteArray): String {
        val out = StringBuilder()
        // Scan UTF-16LE runs (common in Word binary text)
        val utf16Runs = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val codeUnit = ((bytes[i + 1].toInt() and 0xFF) shl 8) or (bytes[i].toInt() and 0xFF)
            val ch = codeUnit.toChar()
            if (isUsefulTextChar(ch)) {
                utf16Runs.append(ch)
            } else {
                if (utf16Runs.length >= 12) {
                    out.append(utf16Runs).append('\n')
                }
                utf16Runs.clear()
            }
            i += 2
        }
        if (utf16Runs.length >= 12) {
            out.append(utf16Runs).append('\n')
        }
        if (out.isNotEmpty()) return out.toString()

        // Fallback to single-byte runs (ASCII / Windows-1256)
        val decoded = String(bytes, Charset.forName("windows-1256"))
        val singleRun = StringBuilder()
        for (ch in decoded) {
            if (isUsefulTextChar(ch)) {
                singleRun.append(ch)
            } else {
                if (singleRun.length >= 12) {
                    out.append(singleRun).append('\n')
                }
                singleRun.clear()
            }
        }
        if (singleRun.length >= 12) out.append(singleRun)
        return out.toString()
    }

    private fun isUsefulTextChar(ch: Char): Boolean {
        return ch == ' ' || ch == '\n' || ch == '\t' ||
            ch in '\u0600'..'\u06FF' ||
            ch in '\u0020'..'\u007E' ||
            ch in '\u00A0'..'\u024F' ||
            ch in listOf('،', '؛', '؟', '«', '»')
    }

    private fun parseRtf(file: File): ParsedDocumentResult {
        val raw = file.readText(StandardCharsets.ISO_8859_1)
        val plain = stripRtf(raw)
        val blocks = plain.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { RawBlock(pageNumber = 1, text = it, isHeading = false) }
        val segments = splitBlocksIntoSegments(blocks)
        return finalizeResult(pageCount = (segments.size / 8).coerceAtLeast(1), segments = segments)
    }

    private fun stripRtf(rtf: String): String {
        val sb = StringBuilder()
        var i = 0
        var groupDepth = 0
        var skipGroupDepth = Int.MAX_VALUE
        while (i < rtf.length) {
            val c = rtf[i]
            when (c) {
                '{' -> {
                    groupDepth++
                    if (rtf.startsWith("{\\*", i) ||
                        rtf.startsWith("{\\fonttbl", i) ||
                        rtf.startsWith("{\\colortbl", i) ||
                        rtf.startsWith("{\\stylesheet", i) ||
                        rtf.startsWith("{\\info", i)
                    ) {
                        if (skipGroupDepth == Int.MAX_VALUE) {
                            skipGroupDepth = groupDepth
                        }
                    }
                    i++
                }
                '}' -> {
                    if (groupDepth == skipGroupDepth) {
                        skipGroupDepth = Int.MAX_VALUE
                    }
                    groupDepth = (groupDepth - 1).coerceAtLeast(0)
                    i++
                }
                '\\' -> {
                    if (i + 1 >= rtf.length) break
                    val next = rtf[i + 1]
                    if (next == '\'' && i + 3 < rtf.length) {
                        val hex = rtf.substring(i + 2, i + 4).toIntOrNull(16)
                        if (hex != null && groupDepth < skipGroupDepth) {
                            sb.append(String(byteArrayOf(hex.toByte()), Charset.forName("windows-1256")))
                        }
                        i += 4
                    } else if (next == 'u' && i + 2 < rtf.length && (rtf[i + 2].isDigit() || rtf[i + 2] == '-')) {
                        var j = i + 2
                        if (rtf[j] == '-') j++
                        while (j < rtf.length && rtf[j].isDigit()) j++
                        val code = rtf.substring(i + 2, j).toIntOrNull()
                        if (code != null && groupDepth < skipGroupDepth) {
                            val unsigned = if (code < 0) code + 65536 else code
                            sb.append(unsigned.toChar())
                        }
                        if (j < rtf.length && rtf[j] == ' ') j++
                        if (j < rtf.length && rtf[j] != '\\' && rtf[j] != '{' && rtf[j] != '}') j++
                        i = j
                    } else if (next in setOf('\\', '{', '}')) {
                        if (groupDepth < skipGroupDepth) sb.append(next)
                        i += 2
                    } else {
                        var j = i + 1
                        while (j < rtf.length && rtf[j].isLetter()) j++
                        val word = rtf.substring(i + 1, j)
                        while (j < rtf.length && (rtf[j].isDigit() || rtf[j] == '-')) j++
                        if (j < rtf.length && rtf[j] == ' ') j++
                        if (groupDepth < skipGroupDepth && (word == "par" || word == "line")) {
                            sb.append('\n')
                        }
                        i = j
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (groupDepth < skipGroupDepth) sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun parsePlainText(file: File): ParsedDocumentResult {
        val bytes = file.readBytes()
        val text = decodeBytesSmart(bytes)
        val blocks = text
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split(Regex("\n+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { RawBlock(pageNumber = 1, text = it, isHeading = false) }
        val segments = splitBlocksIntoSegments(blocks)
        return finalizeResult(pageCount = (segments.size / 8).coerceAtLeast(1), segments = segments)
    }

    private fun decodeBytesSmart(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, StandardCharsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, StandardCharsets.UTF_16BE)
            }
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        val utf8 = String(bytes, StandardCharsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            String(bytes, Charset.forName("windows-1256"))
        } else {
            utf8
        }
    }

    private fun splitBlocksIntoSegments(blocks: List<RawBlock>): List<TextSegment> {
        val segments = mutableListOf<TextSegment>()
        var idx = 0

        for (block in blocks) {
            val cleaned = block.text.replace(Regex("\\s+"), " ").trim()
            if (cleaned.isEmpty()) continue

            if (cleaned.length <= MAX_SEGMENT_CHARS) {
                segments.add(
                    TextSegment(
                        index = idx++,
                        pageNumber = block.pageNumber,
                        text = cleaned,
                        isHeading = block.isHeading
                    )
                )
            } else {
                val sentenceParts = splitIntoSentences(cleaned)
                val currentChunk = StringBuilder()
                for (sentence in sentenceParts) {
                    if (currentChunk.isNotEmpty() &&
                        currentChunk.length + sentence.length + 1 > MAX_SEGMENT_CHARS
                    ) {
                        segments.add(
                            TextSegment(
                                index = idx++,
                                pageNumber = block.pageNumber,
                                text = currentChunk.toString().trim(),
                                isHeading = false
                            )
                        )
                        currentChunk.clear()
                    }
                    if (sentence.length > MAX_SEGMENT_CHARS) {
                        var start = 0
                        while (start < sentence.length) {
                            val end = (start + MAX_SEGMENT_CHARS).coerceAtMost(sentence.length)
                            val cut = if (end < sentence.length) {
                                sentence.lastIndexOf(' ', end).takeIf { it > start + 100 } ?: end
                            } else end
                            segments.add(
                                TextSegment(
                                    index = idx++,
                                    pageNumber = block.pageNumber,
                                    text = sentence.substring(start, cut).trim(),
                                    isHeading = false
                                )
                            )
                            start = cut
                        }
                    } else {
                        if (currentChunk.isNotEmpty()) currentChunk.append(' ')
                        currentChunk.append(sentence)
                    }
                }
                if (currentChunk.isNotEmpty()) {
                    segments.add(
                        TextSegment(
                            index = idx++,
                            pageNumber = block.pageNumber,
                            text = currentChunk.toString().trim(),
                            isHeading = false
                        )
                    )
                }
            }
        }
        return segments
    }

    private fun splitIntoSentences(text: String): List<String> {
        val sentences = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            sb.append(ch)
            if (ch == '.' || ch == '!' || ch == '?' || ch == '؟' || ch == '؛') {
                val s = sb.toString().trim()
                if (s.isNotEmpty()) sentences.add(s)
                sb.clear()
            }
        }
        val rem = sb.toString().trim()
        if (rem.isNotEmpty()) sentences.add(rem)
        return sentences
    }

    private fun finalizeResult(pageCount: Int, segments: List<TextSegment>): ParsedDocumentResult {
        val sampleText = segments.take(12).joinToString(" ") { it.text }
        val detectedLang = LanguageDetector.detectLanguageCode(sampleText)
        val preview = segments.firstOrNull { it.text.length > 20 }?.text
            ?: segments.firstOrNull()?.text.orEmpty()
        return ParsedDocumentResult(
            pageCount = pageCount.coerceAtLeast(1),
            segments = segments,
            detectedLanguageCode = detectedLang,
            previewExcerpt = preview.take(180)
        )
    }
}
