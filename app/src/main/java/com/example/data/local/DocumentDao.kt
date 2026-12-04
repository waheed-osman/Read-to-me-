package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY lastOpenedAtMillis DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeDocumentById(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getDocumentById(id: Long): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Query(
        """
        UPDATE documents
        SET lastSegmentIndex = :segmentIndex,
            lastPageNumber = :pageNumber,
            lastOpenedAtMillis = :openedAt
        WHERE id = :documentId
        """
    )
    suspend fun updateReadingProgress(
        documentId: Long,
        segmentIndex: Int,
        pageNumber: Int,
        openedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE documents SET preferredLanguageCode = :languageCode WHERE id = :documentId")
    suspend fun updatePreferredLanguage(documentId: Long, languageCode: String)

    @Query("UPDATE documents SET isFavorite = :isFavorite WHERE id = :documentId")
    suspend fun updateFavorite(documentId: Long, isFavorite: Boolean)

    @Query("UPDATE documents SET category = :category WHERE id = :documentId")
    suspend fun updateCategory(documentId: Long, category: String)

    @Query("UPDATE documents SET title = :title WHERE id = :documentId")
    suspend fun updateTitle(documentId: Long, title: String)

    @Query("DELETE FROM documents WHERE id = :documentId")
    suspend fun deleteById(documentId: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY segmentIndex ASC")
    fun observeBookmarksForDocument(documentId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmarkById(bookmarkId: Long)
}
