package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.EqraliApplication
import com.example.data.local.BookmarkEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.ReaderSettings
import com.example.data.model.DocumentType
import com.example.data.model.ReaderSurfaceTheme
import com.example.data.model.TextSegment
import com.example.service.TtsPlaybackState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ReaderUiState(
    val isLoading: Boolean = true,
    val document: DocumentEntity? = null,
    val segments: List<TextSegment> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val isPdfPageMode: Boolean = false,
    val currentPdfPageIndex: Int = 0,
    val pdfTotalPages: Int = 1,
    val renderedPdfBitmap: Bitmap? = null,
    val isRenderingPdf: Boolean = false,
    val errorMessage: String? = null
)

class ReaderViewModel(
    application: Application,
    private val documentId: Long
) : AndroidViewModel(application) {

    private val container = (application as EqraliApplication).container
    private val repository = container.repository
    private val preferences = container.preferences
    val ttsManager = container.ttsManager

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    val ttsState: StateFlow<TtsPlaybackState> = ttsManager.state

    val settingsState: StateFlow<ReaderSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    init {
        loadDocumentAndObserve()
    }

    private fun loadDocumentAndObserve() {
        viewModelScope.launch {
            val doc = repository.getDocument(documentId)
            if (doc == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "تعذر العثور على المستند") }
                return@launch
            }
            val segments = repository.loadSegments(doc)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    document = doc,
                    segments = segments,
                    currentPdfPageIndex = (doc.lastPageNumber - 1).coerceAtLeast(0),
                    pdfTotalPages = doc.pageCount.coerceAtLeast(1)
                )
            }
        }

        viewModelScope.launch {
            repository.observeDocument(documentId).collect { updated ->
                if (updated != null) {
                    _uiState.update { it.copy(document = updated) }
                }
            }
        }

        viewModelScope.launch {
            repository.observeBookmarks(documentId).collect { list ->
                _uiState.update { it.copy(bookmarks = list) }
            }
        }
    }

    fun playFromSegment(index: Int) {
        val st = _uiState.value
        val doc = st.document ?: return
        if (st.segments.isEmpty()) return
        val settings = settingsState.value
        ttsManager.playDocument(
            documentId = doc.id,
            title = doc.title,
            docSegments = st.segments,
            startIndex = index.coerceIn(0, st.segments.lastIndex),
            documentLangCode = doc.preferredLanguageCode,
            globalDefaultLangCode = settings.defaultLanguageCode,
            rate = settings.speechRate,
            pitch = settings.speechPitch
        )
    }

    fun togglePlayPause() {
        val tts = ttsState.value
        val doc = _uiState.value.document ?: return
        if (tts.activeDocumentId == doc.id && (tts.isSpeaking || tts.isPaused)) {
            ttsManager.togglePlayPause()
        } else {
            playFromSegment(doc.lastSegmentIndex)
        }
    }

    fun stopReading() {
        ttsManager.stop()
    }

    fun nextSegment() {
        val tts = ttsState.value
        val doc = _uiState.value.document ?: return
        if (tts.activeDocumentId == doc.id) {
            ttsManager.nextSegment()
        } else {
            val next = (doc.lastSegmentIndex + 1).coerceAtMost(_uiState.value.segments.lastIndex)
            jumpToSegment(next)
        }
    }

    fun previousSegment() {
        val tts = ttsState.value
        val doc = _uiState.value.document ?: return
        if (tts.activeDocumentId == doc.id) {
            ttsManager.previousSegment()
        } else {
            val prev = (doc.lastSegmentIndex - 1).coerceAtLeast(0)
            jumpToSegment(prev)
        }
    }

    fun jumpToSegment(index: Int) {
        val st = _uiState.value
        val doc = st.document ?: return
        val safeIdx = index.coerceIn(0, st.segments.lastIndex.coerceAtLeast(0))
        val seg = st.segments.getOrNull(safeIdx)
        val page = seg?.pageNumber ?: 1

        if (ttsState.value.activeDocumentId == doc.id &&
            (ttsState.value.isSpeaking || ttsState.value.isPaused)
        ) {
            ttsManager.jumpToSegment(safeIdx)
        } else {
            viewModelScope.launch {
                repository.updateReadingProgress(doc.id, safeIdx, page)
            }
        }
    }

    fun setDocumentLanguage(code: String) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            repository.updateDocumentLanguage(doc.id, code)
            if (ttsState.value.activeDocumentId == doc.id) {
                ttsManager.updateLanguage(code)
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            preferences.setSpeechRate(rate)
            ttsManager.updateRateAndPitch(rate, settingsState.value.speechPitch)
        }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch {
            preferences.setSpeechPitch(pitch)
            ttsManager.updateRateAndPitch(settingsState.value.speechRate, pitch)
        }
    }

    fun setFontSize(sizeSp: Int) {
        viewModelScope.launch { preferences.setFontSizeSp(sizeSp) }
    }

    fun setSurfaceTheme(theme: ReaderSurfaceTheme) {
        viewModelScope.launch { preferences.setSurfaceTheme(theme) }
    }

    fun addBookmarkAtCurrentPosition(customLabel: String = "") {
        val st = _uiState.value
        val doc = st.document ?: return
        val currentIdx = if (ttsState.value.activeDocumentId == doc.id) {
            ttsState.value.currentSegmentIndex
        } else {
            doc.lastSegmentIndex
        }
        val segment = st.segments.getOrNull(currentIdx) ?: return
        viewModelScope.launch {
            repository.addBookmark(doc.id, segment, customLabel)
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmarkId)
        }
    }

    fun togglePdfMode(enablePdf: Boolean) {
        _uiState.update { it.copy(isPdfPageMode = enablePdf) }
        if (enablePdf) {
            val doc = _uiState.value.document ?: return
            val targetPage = ((ttsState.value.takeIf { it.activeDocumentId == doc.id }?.currentPageNumber
                ?: doc.lastPageNumber) - 1).coerceAtLeast(0)
            renderPdfPage(targetPage)
        }
    }

    fun renderPdfPage(pageIndex: Int) {
        val doc = _uiState.value.document ?: return
        if (doc.fileType != DocumentType.PDF.name) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRenderingPdf = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(doc.localFilePath)
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val total = renderer.pageCount.coerceAtLeast(1)
                            val safeIndex = pageIndex.coerceIn(0, total - 1)
                            renderer.openPage(safeIndex).use { page ->
                                val scale = 2.0f
                                val width = (page.width * scale).toInt().coerceIn(400, 1800)
                                val height = (page.height * scale).toInt().coerceIn(400, 2600)
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                Triple(bitmap, safeIndex, total)
                            }
                        }
                    }
                }
            }
            result.onSuccess { (bitmap, safeIndex, total) ->
                _uiState.update {
                    it.copy(
                        renderedPdfBitmap = bitmap,
                        currentPdfPageIndex = safeIndex,
                        pdfTotalPages = total,
                        isRenderingPdf = false
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isRenderingPdf = false) }
            }
        }
    }

    fun readCurrentPdfPageAloud() {
        val st = _uiState.value
        val pageNum = st.currentPdfPageIndex + 1
        val firstSegmentOnPage = st.segments.indexOfFirst { it.pageNumber == pageNum }
        if (firstSegmentOnPage >= 0) {
            playFromSegment(firstSegmentOnPage)
        }
    }

    companion object {
        fun provideFactory(documentId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                ReaderViewModel(app, documentId)
            }
        }
    }
}
