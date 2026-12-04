package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentType
import com.example.data.model.TextSegment
import com.example.data.parser.DocumentParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed interface ImportResult {
    data class Success(val documentId: Long, val title: String) : ImportResult
    data class Failure(val message: String) : ImportResult
}

class LibraryRepository(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val bookmarkDao: BookmarkDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val libraryDir: File
        get() = File(context.filesDir, "eqrali_library").apply { if (!exists()) mkdirs() }

    private val docsDir: File
        get() = File(libraryDir, "documents").apply { if (!exists()) mkdirs() }

    private val cacheDir: File
        get() = File(libraryDir, "segments").apply { if (!exists()) mkdirs() }

    val allDocuments: Flow<List<DocumentEntity>> = documentDao.observeAllDocuments()

    fun observeDocument(documentId: Long): Flow<DocumentEntity?> =
        documentDao.observeDocumentById(documentId)

    suspend fun getDocument(documentId: Long): DocumentEntity? =
        documentDao.getDocumentById(documentId)

    fun observeBookmarks(documentId: Long): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeBookmarksForDocument(documentId)

    suspend fun importDocumentFromUri(
        uri: Uri,
        category: DocumentCategory = DocumentCategory.DOCUMENT
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
            val displayName = queryDisplayName(uri) ?: "document_${System.currentTimeMillis()}"
            val docType = DocumentParser.detectDocumentType(displayName, mimeType)

            val fileId = UUID.randomUUID().toString()
            val storedFile = File(docsDir, "$fileId.${docType.extension}")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(storedFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext ImportResult.Failure("تعذر فتح الملف المختار.")

            if (storedFile.length() == 0L) {
                storedFile.delete()
                return@withContext ImportResult.Failure("الملف فارغ ولا يحتوي على بيانات.")
            }

            val parsed = DocumentParser.parseFile(storedFile, docType)
            if (parsed.segments.isEmpty()) {
                storedFile.delete()
                return@withContext ImportResult.Failure(
                    "لم يتم العثور على نص قابل للقراءة داخل الملف. قد يكون ملف PDF ممسوحاً ضوئياً كصور فقط."
                )
            }

            val segmentsFile = File(cacheDir, "$fileId.json")
            segmentsFile.writeText(json.encodeToString(parsed.segments))

            val cleanTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
            val inferredCategory = inferCategory(cleanTitle, category)

            val entity = DocumentEntity(
                title = cleanTitle,
                originalFileName = displayName,
                fileType = docType.name,
                category = inferredCategory.name,
                localFilePath = storedFile.absolutePath,
                cachedSegmentsPath = segmentsFile.absolutePath,
                fileSizeBytes = storedFile.length(),
                pageCount = parsed.pageCount,
                segmentCount = parsed.segments.size,
                lastSegmentIndex = 0,
                lastPageNumber = parsed.segments.firstOrNull()?.pageNumber ?: 1,
                preferredLanguageCode = "auto",
                detectedLanguageCode = parsed.detectedLanguageCode,
                previewExcerpt = parsed.previewExcerpt
            )
            val id = documentDao.insertDocument(entity)
            ImportResult.Success(documentId = id, title = cleanTitle)
        } catch (e: Exception) {
            ImportResult.Failure("حدث خطأ أثناء قراءة الملف: ${e.localizedMessage ?: "تنسيق غير مدعوم"}")
        }
    }

    suspend fun createDocumentFromText(
        title: String,
        bodyText: String,
        category: DocumentCategory
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            val cleanBody = bodyText.trim()
            if (cleanBody.isEmpty()) {
                return@withContext ImportResult.Failure("يرجى إدخال نص للقراءة.")
            }
            val cleanTitle = title.trim().ifBlank { "عريضة نصية" }
            val fileId = UUID.randomUUID().toString()
            val storedFile = File(docsDir, "$fileId.txt")
            storedFile.writeText(cleanBody)

            val parsed = DocumentParser.parseRawText(cleanBody)
            val segmentsFile = File(cacheDir, "$fileId.json")
            segmentsFile.writeText(json.encodeToString(parsed.segments))

            val entity = DocumentEntity(
                title = cleanTitle,
                originalFileName = "$cleanTitle.txt",
                fileType = DocumentType.TXT.name,
                category = category.name,
                localFilePath = storedFile.absolutePath,
                cachedSegmentsPath = segmentsFile.absolutePath,
                fileSizeBytes = storedFile.length(),
                pageCount = parsed.pageCount,
                segmentCount = parsed.segments.size,
                lastSegmentIndex = 0,
                lastPageNumber = 1,
                preferredLanguageCode = "auto",
                detectedLanguageCode = parsed.detectedLanguageCode,
                previewExcerpt = parsed.previewExcerpt
            )
            val id = documentDao.insertDocument(entity)
            ImportResult.Success(documentId = id, title = cleanTitle)
        } catch (e: Exception) {
            ImportResult.Failure("تعذر حفظ النص: ${e.localizedMessage ?: ""}")
        }
    }

    suspend fun loadSegments(document: DocumentEntity): List<TextSegment> = withContext(Dispatchers.IO) {
        val cacheFile = File(document.cachedSegmentsPath)
        if (cacheFile.exists()) {
            runCatching {
                json.decodeFromString<List<TextSegment>>(cacheFile.readText())
            }.getOrNull()?.let { return@withContext it }
        }
        val storedFile = File(document.localFilePath)
        if (!storedFile.exists()) return@withContext emptyList()
        val type = runCatching { DocumentType.valueOf(document.fileType) }.getOrDefault(DocumentType.TXT)
        val parsed = DocumentParser.parseFile(storedFile, type)
        runCatching { cacheFile.writeText(json.encodeToString(parsed.segments)) }
        parsed.segments
    }

    suspend fun updateReadingProgress(documentId: Long, segmentIndex: Int, pageNumber: Int) {
        documentDao.updateReadingProgress(documentId, segmentIndex, pageNumber)
    }

    suspend fun updateDocumentLanguage(documentId: Long, languageCode: String) {
        documentDao.updatePreferredLanguage(documentId, languageCode)
    }

    suspend fun toggleFavorite(documentId: Long, isFavorite: Boolean) {
        documentDao.updateFavorite(documentId, isFavorite)
    }

    suspend fun updateCategory(documentId: Long, category: DocumentCategory) {
        documentDao.updateCategory(documentId, category.name)
    }

    suspend fun renameDocument(documentId: Long, newTitle: String) {
        if (newTitle.isNotBlank()) {
            documentDao.updateTitle(documentId, newTitle.trim())
        }
    }

    suspend fun deleteDocument(document: DocumentEntity) = withContext(Dispatchers.IO) {
        File(document.localFilePath).delete()
        File(document.cachedSegmentsPath).delete()
        documentDao.deleteById(document.id)
    }

    suspend fun addBookmark(documentId: Long, segment: TextSegment, label: String) {
        bookmarkDao.insertBookmark(
            BookmarkEntity(
                documentId = documentId,
                segmentIndex = segment.index,
                pageNumber = segment.pageNumber,
                label = label.ifBlank { "فقرة ${segment.index + 1}" },
                excerpt = segment.text.take(100)
            )
        )
    }

    suspend fun deleteBookmark(bookmarkId: Long) {
        bookmarkDao.deleteBookmarkById(bookmarkId)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }

    private fun inferCategory(title: String, fallback: DocumentCategory): DocumentCategory {
        val lower = title.lowercase()
        return when {
            lower.contains("عريضة") || lower.contains("دعوى") || lower.contains("مذكرة") ||
                lower.contains("petition") || lower.contains("contract") || lower.contains("عقد") ->
                DocumentCategory.PETITION
            lower.contains("كتاب") || lower.contains("رواية") || lower.contains("book") ||
                lower.contains("novel") || lower.contains("ديوان") ->
                DocumentCategory.BOOK
            else -> fallback
        }
    }
}
