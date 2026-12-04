package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.EqraliApplication
import com.example.data.local.DocumentEntity
import com.example.data.local.ReaderSettings
import com.example.data.model.DocumentCategory
import com.example.data.repository.ImportResult
import com.example.service.TtsPlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryFilter(val labelAr: String) {
    ALL("الكل"),
    BOOK("كتب"),
    PETITION("عرائض"),
    DOCUMENT("مستندات"),
    FAVORITES("المفضلة")
}

data class LibraryUiState(
    val documents: List<DocumentEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val lastImportedDocumentId: Long? = null
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as EqraliApplication).container
    private val repository = container.repository
    private val preferences = container.preferences
    val ttsManager = container.ttsManager

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    private val isImporting = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val lastImportedDocumentId = MutableStateFlow<Long?>(null)

    val ttsState: StateFlow<TtsPlaybackState> = ttsManager.state

    val settingsState: StateFlow<ReaderSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allDocuments,
        searchQuery,
        selectedFilter,
        isImporting,
        combine(statusMessage, lastImportedDocumentId) { msg, id -> msg to id }
    ) { docs, query, filter, importing, (msg, importedId) ->
        val filtered = docs.filter { doc ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.BOOK -> doc.category == DocumentCategory.BOOK.name
                LibraryFilter.PETITION -> doc.category == DocumentCategory.PETITION.name
                LibraryFilter.DOCUMENT -> doc.category == DocumentCategory.DOCUMENT.name
                LibraryFilter.FAVORITES -> doc.isFavorite
            }
            val q = query.trim()
            val matchesQuery = q.isEmpty() ||
                doc.title.contains(q, ignoreCase = true) ||
                doc.originalFileName.contains(q, ignoreCase = true) ||
                doc.previewExcerpt.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
        LibraryUiState(
            documents = filtered,
            searchQuery = query,
            selectedFilter = filter,
            isImporting = importing,
            statusMessage = msg,
            lastImportedDocumentId = importedId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onFilterChange(filter: LibraryFilter) {
        selectedFilter.value = filter
    }

    fun importFile(uri: Uri, category: DocumentCategory) {
        viewModelScope.launch {
            isImporting.value = true
            when (val result = repository.importDocumentFromUri(uri, category)) {
                is ImportResult.Success -> {
                    statusMessage.value = "تم حفظ «${result.title}» داخل المكتبة بنجاح"
                    lastImportedDocumentId.value = result.documentId
                }
                is ImportResult.Failure -> {
                    statusMessage.value = result.message
                }
            }
            isImporting.value = false
        }
    }

    fun createTextDocument(title: String, body: String, category: DocumentCategory) {
        viewModelScope.launch {
            isImporting.value = true
            when (val result = repository.createDocumentFromText(title, body, category)) {
                is ImportResult.Success -> {
                    statusMessage.value = "تم حفظ «${result.title}» بنجاح"
                    lastImportedDocumentId.value = result.documentId
                }
                is ImportResult.Failure -> {
                    statusMessage.value = result.message
                }
            }
            isImporting.value = false
        }
    }

    fun quickPlayDocument(document: DocumentEntity) {
        viewModelScope.launch {
            val segments = repository.loadSegments(document)
            if (segments.isEmpty()) {
                statusMessage.value = "لا يوجد نص مقروء داخل هذا المستند."
                return@launch
            }
            val settings = settingsState.value
            ttsManager.playDocument(
                documentId = document.id,
                title = document.title,
                docSegments = segments,
                startIndex = document.lastSegmentIndex,
                documentLangCode = document.preferredLanguageCode,
                globalDefaultLangCode = settings.defaultLanguageCode,
                rate = settings.speechRate,
                pitch = settings.speechPitch
            )
        }
    }

    fun toggleFavorite(document: DocumentEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(document.id, !document.isFavorite)
        }
    }

    fun updateCategory(document: DocumentEntity, category: DocumentCategory) {
        viewModelScope.launch {
            repository.updateCategory(document.id, category)
        }
    }

    fun renameDocument(document: DocumentEntity, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(document.id, newTitle)
        }
    }

    fun deleteDocument(document: DocumentEntity) {
        viewModelScope.launch {
            if (ttsManager.state.value.activeDocumentId == document.id) {
                ttsManager.stop()
            }
            repository.deleteDocument(document)
            statusMessage.value = "تم حذف «${document.title}»"
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun clearLastImportedId() {
        lastImportedDocumentId.value = null
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                LibraryViewModel(app)
            }
        }
    }
}
