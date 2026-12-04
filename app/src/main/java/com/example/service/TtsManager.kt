package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.example.data.model.SupportedReadingLanguages
import com.example.data.model.TextSegment
import com.example.data.parser.LanguageDetector
import com.example.data.repository.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class PlaybackMode {
    IDLE,
    DOCUMENT,
    SCREEN_READ
}

data class TtsPlaybackState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val mode: PlaybackMode = PlaybackMode.IDLE,
    val activeDocumentId: Long? = null,
    val activeTitle: String = "",
    val currentSegmentIndex: Int = 0,
    val totalSegments: Int = 0,
    val currentPageNumber: Int = 1,
    val activeLanguageCode: String = "ar",
    val availableLanguageCodes: Set<String> = emptySet(),
    val lastCapturedScreenPreview: String = "",
    val errorMessage: String? = null
)

class TtsManager(
    private val context: Context,
    private val repository: LibraryRepository
) : TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var segments: List<TextSegment> = emptyList()
    private var preferredLangCode: String = "auto"
    private var globalLangCode: String = "auto"
    private var speechRate: Float = 1.0f
    private var speechPitch: Float = 1.0f
    private var currentUtteranceToken: Long = 0L

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    init {
        initEngine()
    }

    fun initEngine() {
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    val expectedToken = utteranceId?.substringAfter(":")?.toLongOrNull() ?: return
                    scope.launch {
                        if (expectedToken != currentUtteranceToken) return@launch
                        val st = _state.value
                        if (!st.isSpeaking || st.isPaused) return@launch
                        val nextIdx = st.currentSegmentIndex + 1
                        if (nextIdx < segments.size) {
                            speakSegmentAt(nextIdx)
                        } else {
                            finishPlayback()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handleTtsError()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleTtsError()
                }
            })

            val available = computeAvailableLanguages()
            _state.update {
                it.copy(
                    isReady = true,
                    availableLanguageCodes = available,
                    errorMessage = null
                )
            }
        } else {
            _state.update {
                it.copy(
                    isReady = false,
                    errorMessage = "تعذر تهيئة محرك تحويل النص إلى كلام على الجهاز."
                )
            }
        }
    }

    private fun handleTtsError() {
        scope.launch {
            val st = _state.value
            val nextIdx = st.currentSegmentIndex + 1
            if (st.isSpeaking && !st.isPaused && nextIdx < segments.size) {
                speakSegmentAt(nextIdx)
            } else {
                _state.update {
                    it.copy(
                        isSpeaking = false,
                        isPaused = false,
                        errorMessage = "تأكد من تثبيت حزمة الصوت للغة المختارة في إعدادات النظام."
                    )
                }
            }
        }
    }

    fun refreshAvailableLanguages() {
        val available = computeAvailableLanguages()
        _state.update { it.copy(availableLanguageCodes = available) }
    }

    private fun computeAvailableLanguages(): Set<String> {
        val engine = tts ?: return emptySet()
        val available = mutableSetOf<String>()
        for (option in SupportedReadingLanguages.ALL) {
            if (option.code == "auto") {
                available.add("auto")
                continue
            }
            val locale = Locale.forLanguageTag(option.localeTag)
            val availability = runCatching { engine.isLanguageAvailable(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                available.add(option.code)
            }
        }
        return available
    }

    fun playDocument(
        documentId: Long,
        title: String,
        docSegments: List<TextSegment>,
        startIndex: Int,
        documentLangCode: String,
        globalDefaultLangCode: String,
        rate: Float,
        pitch: Float
    ) {
        if (docSegments.isEmpty()) return
        initEngine()
        segments = docSegments
        preferredLangCode = documentLangCode
        globalLangCode = globalDefaultLangCode
        speechRate = rate
        speechPitch = pitch

        val safeIndex = startIndex.coerceIn(0, docSegments.lastIndex)
        _state.update {
            it.copy(
                mode = PlaybackMode.DOCUMENT,
                activeDocumentId = documentId,
                activeTitle = title,
                currentSegmentIndex = safeIndex,
                totalSegments = docSegments.size,
                currentPageNumber = docSegments[safeIndex].pageNumber,
                isSpeaking = true,
                isPaused = false,
                errorMessage = null
            )
        }
        startPlaybackForegroundService(title)
        speakSegmentAt(safeIndex)
    }

    fun readWholeScreenText(
        chunks: List<String>,
        title: String,
        languageCode: String,
        rate: Float,
        pitch: Float
    ) {
        val cleanChunks = chunks.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanChunks.isEmpty()) {
            _state.update {
                it.copy(errorMessage = "لم يتم العثور على نص ظاهر للقراءة في هذه الشاشة.")
            }
            return
        }
        initEngine()
        segments = cleanChunks.mapIndexed { index, text ->
            TextSegment(index = index, pageNumber = 1, text = text)
        }
        preferredLangCode = languageCode
        globalLangCode = languageCode
        speechRate = rate
        speechPitch = pitch

        _state.update {
            it.copy(
                mode = PlaybackMode.SCREEN_READ,
                activeDocumentId = null,
                activeTitle = title,
                currentSegmentIndex = 0,
                totalSegments = segments.size,
                currentPageNumber = 1,
                isSpeaking = true,
                isPaused = false,
                lastCapturedScreenPreview = cleanChunks.joinToString("\n\n").take(1500),
                errorMessage = null
            )
        }
        startPlaybackForegroundService(title)
        speakSegmentAt(0)
    }

    fun pause() {
        currentUtteranceToken++
        tts?.stop()
        _state.update { it.copy(isSpeaking = false, isPaused = true) }
        updateNotificationState()
    }

    fun resume() {
        if (segments.isEmpty()) return
        val idx = _state.value.currentSegmentIndex.coerceIn(0, segments.lastIndex)
        _state.update { it.copy(isSpeaking = true, isPaused = false, errorMessage = null) }
        startPlaybackForegroundService(_state.value.activeTitle)
        speakSegmentAt(idx)
    }

    fun togglePlayPause() {
        val st = _state.value
        if (st.isSpeaking) {
            pause()
        } else if (st.isPaused && segments.isNotEmpty()) {
            resume()
        }
    }

    fun stop() {
        currentUtteranceToken++
        tts?.stop()
        segments = emptyList()
        _state.update {
            it.copy(
                isSpeaking = false,
                isPaused = false,
                mode = PlaybackMode.IDLE,
                activeDocumentId = null,
                activeTitle = "",
                currentSegmentIndex = 0,
                totalSegments = 0
            )
        }
        stopPlaybackForegroundService()
    }

    fun jumpToSegment(index: Int) {
        if (segments.isEmpty()) return
        val safeIdx = index.coerceIn(0, segments.lastIndex)
        if (_state.value.isSpeaking) {
            speakSegmentAt(safeIdx)
        } else {
            val seg = segments[safeIdx]
            _state.update {
                it.copy(currentSegmentIndex = safeIdx, currentPageNumber = seg.pageNumber)
            }
            persistDocumentProgress(safeIdx, seg.pageNumber)
        }
    }

    fun nextSegment() {
        if (segments.isEmpty()) return
        val next = (_state.value.currentSegmentIndex + 1).coerceAtMost(segments.lastIndex)
        jumpToSegment(next)
    }

    fun previousSegment() {
        if (segments.isEmpty()) return
        val prev = (_state.value.currentSegmentIndex - 1).coerceAtLeast(0)
        jumpToSegment(prev)
    }

    fun updateLanguage(languageCode: String) {
        preferredLangCode = languageCode
        globalLangCode = languageCode
        if (_state.value.isSpeaking && segments.isNotEmpty()) {
            speakSegmentAt(_state.value.currentSegmentIndex)
        }
    }

    fun updateRateAndPitch(rate: Float, pitch: Float) {
        speechRate = rate
        speechPitch = pitch
        if (_state.value.isSpeaking && segments.isNotEmpty()) {
            speakSegmentAt(_state.value.currentSegmentIndex)
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun speakSegmentAt(index: Int) {
        val engine = tts
        if (engine == null || !_state.value.isReady) {
            _state.update {
                it.copy(
                    isSpeaking = false,
                    errorMessage = "محرك القراءة الصوتية قيد التجهيز، يرجى المحاولة بعد لحظات."
                )
            }
            return
        }
        val segment = segments.getOrNull(index) ?: return
        val effectiveCode = LanguageDetector.resolveEffectiveLanguageCode(
            preferredCode = preferredLangCode,
            globalDefaultCode = globalLangCode,
            text = segment.text
        )
        val option = SupportedReadingLanguages.findByCode(effectiveCode)
        val targetLocale = Locale.forLanguageTag(option.localeTag)

        val langStatus = runCatching { engine.setLanguage(targetLocale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)

        val warningMsg = if (langStatus < TextToSpeech.LANG_AVAILABLE) {
            "صوت اللغة (${option.arabicName}) غير مثبت بالكامل؛ قد يستخدم النظام صوتاً بديلاً."
        } else null

        engine.setSpeechRate(speechRate)
        engine.setPitch(speechPitch)

        currentUtteranceToken++
        val utteranceId = "eqrali:$currentUtteranceToken"
        val params = Bundle()
        engine.speak(segment.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)

        _state.update {
            it.copy(
                isSpeaking = true,
                isPaused = false,
                currentSegmentIndex = index,
                currentPageNumber = segment.pageNumber,
                activeLanguageCode = effectiveCode,
                errorMessage = warningMsg
            )
        }
        persistDocumentProgress(index, segment.pageNumber)
        updateNotificationState()
    }

    private fun persistDocumentProgress(segmentIndex: Int, pageNumber: Int) {
        val docId = _state.value.activeDocumentId ?: return
        scope.launch {
            repository.updateReadingProgress(docId, segmentIndex, pageNumber)
        }
    }

    private fun finishPlayback() {
        _state.update {
            it.copy(
                isSpeaking = false,
                isPaused = false
            )
        }
        stopPlaybackForegroundService()
    }

    private fun startPlaybackForegroundService(title: String) {
        val intent = Intent(context, ReaderPlaybackService::class.java).apply {
            action = ReaderPlaybackService.ACTION_START_OR_UPDATE
            putExtra(ReaderPlaybackService.EXTRA_TITLE, title)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.startService(intent)
        }
    }

    private fun updateNotificationState() {
        if (_state.value.mode == PlaybackMode.IDLE) return
        val intent = Intent(context, ReaderPlaybackService::class.java).apply {
            action = ReaderPlaybackService.ACTION_START_OR_UPDATE
            putExtra(ReaderPlaybackService.EXTRA_TITLE, _state.value.activeTitle)
        }
        runCatching { context.startService(intent) }
    }

    private fun stopPlaybackForegroundService() {
        val intent = Intent(context, ReaderPlaybackService::class.java).apply {
            action = ReaderPlaybackService.ACTION_STOP
        }
        runCatching { context.startService(intent) }
    }
}
