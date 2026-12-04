package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentType

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val originalFileName: String,
    val fileType: String = DocumentType.TXT.name,
    val category: String = DocumentCategory.DOCUMENT.name,
    val localFilePath: String,
    val cachedSegmentsPath: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val segmentCount: Int,
    val lastSegmentIndex: Int = 0,
    val lastPageNumber: Int = 1,
    val preferredLanguageCode: String = "auto",
    val detectedLanguageCode: String = "ar",
    val previewExcerpt: String = "",
    val isFavorite: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis(),
    val lastOpenedAtMillis: Long = System.currentTimeMillis()
)
