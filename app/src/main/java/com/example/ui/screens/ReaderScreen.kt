package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.BookmarkEntity
import com.example.data.model.DocumentType
import com.example.data.model.ReaderSurfaceTheme
import com.example.data.model.SupportedReadingLanguages
import com.example.ui.components.LanguageSelectionSheet
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.SepiaPaper
import com.example.ui.viewmodel.ReaderViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()

    var showLanguageSheet by remember { mutableStateOf(false) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }

    val doc = uiState.document
    val isThisDocActive = doc != null && ttsState.activeDocumentId == doc.id &&
        (ttsState.isSpeaking || ttsState.isPaused)
    val activeSegmentIndex = if (isThisDocActive) {
        ttsState.currentSegmentIndex
    } else {
        doc?.lastSegmentIndex ?: 0
    }

    val (paperBg, paperText) = when (settings.surfaceTheme) {
        ReaderSurfaceTheme.SEPIA -> SepiaPaper to SepiaInk
        ReaderSurfaceTheme.NIGHT -> Color(0xFF121A18) to Color(0xFFE1E6E3)
        ReaderSurfaceTheme.PAPER -> Color(0xFFFDFBF6) to Color(0xFF18201E)
        ReaderSurfaceTheme.SYSTEM -> MaterialTheme.colorScheme.background to MaterialTheme.colorScheme.onBackground
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeSegmentIndex, uiState.isPdfPageMode) {
        if (!uiState.isPdfPageMode && activeSegmentIndex in uiState.segments.indices) {
            listState.animateScrollToItem(activeSegmentIndex)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = paperBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = paperBg,
                    titleContentColor = paperText,
                    navigationIconContentColor = paperText,
                    actionIconContentColor = paperText
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = doc?.title ?: "جاري التحميل...",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (doc != null) {
                            val langCode = if (doc.preferredLanguageCode == "auto") {
                                doc.detectedLanguageCode
                            } else doc.preferredLanguageCode
                            val langName = SupportedReadingLanguages.findByCode(langCode).arabicName
                            Text(
                                text = "$langName • صفحة ${
                                    if (isThisDocActive) ttsState.currentPageNumber else doc.lastPageNumber
                                } من ${doc.pageCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = paperText.copy(alpha = 0.7f)
                            )
                        }
                    }
                },
                actions = {
                    if (doc?.fileType == DocumentType.PDF.name) {
                        IconButton(
                            onClick = { viewModel.togglePdfMode(!uiState.isPdfPageMode) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_pdf_mode_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isPdfPageMode) Icons.Rounded.TextFields else Icons.Rounded.PictureAsPdf,
                                contentDescription = "تبديل عرض PDF"
                            )
                        }
                    }
                    IconButton(
                        onClick = { showLanguageSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_language_button")
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = "لغة القراءة")
                    }
                    IconButton(
                        onClick = { showBookmarksSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_bookmarks_button")
                    ) {
                        Icon(Icons.Rounded.Bookmarks, contentDescription = "العلامات المرجعية")
                    }
                    IconButton(
                        onClick = { showAppearanceSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reader_appearance_button")
                    ) {
                        Icon(Icons.Rounded.FormatSize, contentDescription = "المظهر والسرعة")
                    }
                }
            )
        },
        bottomBar = {
            if (doc != null && uiState.segments.isNotEmpty()) {
                ReaderAudioDeck(
                    isSpeaking = isThisDocActive && ttsState.isSpeaking,
                    currentSegmentIndex = activeSegmentIndex,
                    totalSegments = uiState.segments.size,
                    speechRate = settings.speechRate,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onStop = viewModel::stopReading,
                    onPrevious = viewModel::previousSegment,
                    onNext = viewModel::nextSegment,
                    onSeekSegment = viewModel::jumpToSegment,
                    onAddBookmark = { viewModel.addBookmarkAtCurrentPosition() },
                    onCycleSpeed = {
                        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                        val idx = speeds.indexOfFirst { kotlin.math.abs(it - settings.speechRate) < 0.08f }
                        val next = speeds[(idx + 1) % speeds.size]
                        viewModel.setSpeechRate(next)
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.errorMessage != null -> {
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    )
                }
                uiState.isPdfPageMode -> {
                    PdfPageViewer(
                        bitmap = uiState.renderedPdfBitmap,
                        pageIndex = uiState.currentPdfPageIndex,
                        totalPages = uiState.pdfTotalPages,
                        isRendering = uiState.isRenderingPdf,
                        onPrevPage = { viewModel.renderPdfPage(uiState.currentPdfPageIndex - 1) },
                        onNextPage = { viewModel.renderPdfPage(uiState.currentPdfPageIndex + 1) },
                        onReadPageAloud = viewModel::readCurrentPdfPageAloud
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .widthIn(max = 700.dp)
                            .fillMaxSize()
                    ) {
                        if (!ttsState.errorMessage.isNullOrBlank()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = ttsState.errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        items(uiState.segments, key = { it.index }) { segment ->
                            val isActive = segment.index == activeSegmentIndex
                            val highlightBg = if (isActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else Color.Transparent

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(highlightBg)
                                    .then(
                                        if (isActive) {
                                            Modifier.border(
                                                width = 1.5.dp,
                                                color = GoldAccent,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                        } else Modifier
                                    )
                                    .clickable { viewModel.playFromSegment(segment.index) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("segment_item_${segment.index}")
                            ) {
                                Column {
                                    if (segment.isHeading) {
                                        Text(
                                            text = segment.text,
                                            fontFamily = AmiriFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = (settings.fontSizeSp + 4).sp,
                                            lineHeight = (settings.fontSizeSp + 14).sp,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else paperText
                                        )
                                    } else {
                                        Text(
                                            text = segment.text,
                                            fontFamily = CairoFontFamily,
                                            fontSize = settings.fontSizeSp.sp,
                                            lineHeight = (settings.fontSizeSp + 12).sp,
                                            color = paperText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLanguageSheet && doc != null) {
        LanguageSelectionSheet(
            selectedCode = doc.preferredLanguageCode,
            availableCodes = ttsState.availableLanguageCodes,
            title = "لغة قراءة هذا المستند",
            onSelectLanguage = viewModel::setDocumentLanguage,
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showAppearanceSheet) {
        ReaderAppearanceSheet(
            fontSizeSp = settings.fontSizeSp,
            speechRate = settings.speechRate,
            speechPitch = settings.speechPitch,
            surfaceTheme = settings.surfaceTheme,
            onFontSizeChange = viewModel::setFontSize,
            onSpeechRateChange = viewModel::setSpeechRate,
            onSpeechPitchChange = viewModel::setSpeechPitch,
            onSurfaceThemeChange = viewModel::setSurfaceTheme,
            onDismiss = { showAppearanceSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksBottomSheet(
            bookmarks = uiState.bookmarks,
            onJumpTo = { idx ->
                showBookmarksSheet = false
                viewModel.playFromSegment(idx)
            },
            onDelete = viewModel::deleteBookmark,
            onDismiss = { showBookmarksSheet = false }
        )
    }
}

@Composable
private fun PdfPageViewer(
    bitmap: android.graphics.Bitmap?,
    pageIndex: Int,
    totalPages: Int,
    isRendering: Boolean,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onReadPageAloud: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            IconButton(
                onClick = onPrevPage,
                enabled = pageIndex > 0,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "الصفحة السابقة")
            }

            Text(
                text = "صفحة ${pageIndex + 1} من $totalPages",
                style = MaterialTheme.typography.titleMedium
            )

            Button(
                onClick = onReadPageAloud,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("read_pdf_page_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("اقرأ الصفحة")
            }

            IconButton(
                onClick = onNextPage,
                enabled = pageIndex < totalPages - 1,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "الصفحة التالية")
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            if (isRendering) {
                CircularProgressIndicator()
            } else if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "صفحة PDF ${pageIndex + 1}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    }
}

@Composable
private fun ReaderAudioDeck(
    isSpeaking: Boolean,
    currentSegmentIndex: Int,
    totalSegments: Int,
    speechRate: Float,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekSegment: (Int) -> Unit,
    onAddBookmark: () -> Unit,
    onCycleSpeed: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "فقرة ${currentSegmentIndex + 1} من $totalSegments",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .clickable(onClick = onCycleSpeed)
                        .testTag("speed_cycle_chip")
                ) {
                    Text(
                        text = String.format("%.2gx", speechRate),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Slider(
                value = currentSegmentIndex.toFloat(),
                onValueChange = { onSeekSegment(it.toInt()) },
                valueRange = 0f..(totalSegments - 1).coerceAtLeast(1).toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader_progress_slider")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onAddBookmark,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_bookmark_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = stringResource(R.string.add_bookmark))
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reader_prev_button")
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.previous_paragraph))
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(56.dp)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("reader_play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isSpeaking) "إيقاف مؤقت" else "تشغيل",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reader_next_button")
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.next_paragraph))
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reader_stop_button")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.stop_reading))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderAppearanceSheet(
    fontSizeSp: Int,
    speechRate: Float,
    speechPitch: Float,
    surfaceTheme: ReaderSurfaceTheme,
    onFontSizeChange: (Int) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onSurfaceThemeChange: (ReaderSurfaceTheme) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("إعدادات القراءة والمظهر", style = MaterialTheme.typography.titleLarge)

            Text("خلفية القراءة", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderSurfaceTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = surfaceTheme == theme,
                        onClick = { onSurfaceThemeChange(theme) },
                        label = { Text(theme.displayNameAr) }
                    )
                }
            }

            Text("حجم الخط: ${fontSizeSp}sp", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = fontSizeSp.toFloat(),
                onValueChange = { onFontSizeChange(it.toInt()) },
                valueRange = 14f..30f
            )

            Text(
                text = String.format("سرعة القراءة: %.2fx", speechRate),
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = speechRate,
                onValueChange = onSpeechRateChange,
                valueRange = 0.5f..2.0f
            )

            Text(
                text = String.format("نبرة الصوت: %.2f", speechPitch),
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = speechPitch,
                onValueChange = onSpeechPitchChange,
                valueRange = 0.7f..1.4f
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookmarksBottomSheet(
    bookmarks: List<BookmarkEntity>,
    onJumpTo: (Int) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(stringResource(R.string.bookmarks_title), style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(12.dp))
            if (bookmarks.isEmpty()) {
                Text(
                    text = "لا توجد علامات مرجعية محفوظة بعد. اضغط على أيقونة الإشارة المرجعية لحفظ موضعك الحالي.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(bookmarks, key = { it.id }) { bm ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpTo(bm.segmentIndex) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${bm.label} (صفحة ${bm.pageNumber})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = bm.excerpt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(bm.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
