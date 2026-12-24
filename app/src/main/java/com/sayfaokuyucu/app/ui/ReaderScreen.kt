package com.sayfaokuyucu.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sayfaokuyucu.app.model.*
import com.sayfaokuyucu.app.parser.DocumentParser
import com.sayfaokuyucu.app.ui.theme.paletteFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: BookItem,
    settings: ReaderSettings,
    initialJumpPage: Int? = null,
    initialHighlightQuery: String? = null,
    onBack: () -> Unit,
    onProgressChanged: (currentPage: Int, totalPages: Int) -> Unit,
    onToggleBookmark: (pageIndex: Int) -> Unit,
    onAddQuote: (BookQuote) -> Unit,
    onDeleteQuote: (String) -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val palette = paletteFor(settings.themeMode)
    val uri = remember(book.uriString) { Uri.parse(book.uriString) }
    val scope = rememberCoroutineScope()

    var chromeVisible by remember { mutableStateOf(true) }
    var showSettingsPanel by remember { mutableStateOf(false) }
    var showQuotesSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showAddQuoteDialog by remember { mutableStateOf(false) }
    var quoteDraft by remember { mutableStateOf("") }
    var noteDraft by remember { mutableStateOf("") }
    var quoteColorDraft by remember { mutableStateOf(QuoteColor.YELLOW) }

    var searchQuery by remember { mutableStateOf(initialHighlightQuery.orEmpty()) }
    var activeSearchHighlight by remember { mutableStateOf(initialHighlightQuery.orEmpty()) }
    var searchResults by remember { mutableStateOf<List<SearchHit>>(emptyList()) }

    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var cachedFullText by remember { mutableStateOf("") }
    var textPages by remember { mutableStateOf<List<String>>(emptyList()) }
    var pdfPageCount by remember { mutableIntStateOf(1) }

    // PDF yakınlaştırma + her yöne kaydırma (pan) durumu
    var pdfScale by remember { mutableFloatStateOf(1f) }
    var pdfOffset by remember { mutableStateOf(Offset.Zero) }
    var pdfViewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampPdfOffset(offset: Offset, scale: Float): Offset {
        if (scale <= 1.01f || pdfViewportSize.width == 0 || pdfViewportSize.height == 0) return Offset.Zero
        val maxX = (pdfViewportSize.width * (scale - 1f)) / 2f
        val maxY = (pdfViewportSize.height * (scale - 1f)) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY)
        )
    }

    fun applyBrightnessIfActive() {
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = if (settings.useCustomBrightness) {
                settings.brightness.coerceIn(0.15f, 1f)
            } else {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            win.attributes = lp
        }
    }

    fun restoreSystemBrightness() {
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            win.attributes = lp
        }
    }

    LaunchedEffect(settings.brightness, settings.useCustomBrightness) {
        applyBrightnessIfActive()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> applyBrightnessIfActive()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> restoreSystemBrightness()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            restoreSystemBrightness()
        }
    }

    var isSpeaking by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = instance
                if (engine != null) {
                    engine.language = Locale("tr", "TR")
                    val bestTurkishVoice = engine.voices
                        ?.filter { it.locale.language.equals("tr", ignoreCase = true) }
                        ?.sortedWith(
                            compareByDescending<android.speech.tts.Voice> { it.quality }
                                .thenByDescending { !it.isNetworkConnectionRequired }
                        )
                        ?.firstOrNull()
                    if (bestTurkishVoice != null) engine.voice = bestTurkishVoice
                    ttsReady = true
                }
            }
        }
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    BackHandler {
        when {
            showAddQuoteDialog -> showAddQuoteDialog = false
            showSettingsPanel -> showSettingsPanel = false
            showQuotesSheet -> showQuotesSheet = false
            showSearchSheet -> showSearchSheet = false
            pdfScale > 1.05f -> {
                pdfScale = 1f
                pdfOffset = Offset.Zero
            }
            else -> {
                tts.stop()
                isSpeaking = false
                restoreSystemBrightness()
                onBack()
            }
        }
    }

    LaunchedEffect(book.id) {
        loading = true
        errorText = null
        try {
            if (book.format == BookFormat.PDF) {
                pdfPageCount = withContext(Dispatchers.IO) {
                    DocumentParser.getPdfPageCount(context, uri)
                }.coerceAtLeast(1)
            } else {
                val loadedText = withContext(Dispatchers.IO) {
                    DocumentParser.extractFullText(context, uri, book.format)
                }
                cachedFullText = loadedText
                val charsPerPage = (1300 * (18f / settings.fontSizeSp.coerceIn(12f, 32f)) * (1.6f / settings.lineHeightMultiplier.coerceIn(1.25f, 2.2f))).toInt()
                textPages = withContext(Dispatchers.Default) {
                    DocumentParser.paginateText(loadedText, charsPerPage)
                }
            }
        } catch (e: SecurityException) {
            errorText = "Bu dosyaya erişim izni yenilenmeli. Kütüphaneden kitabı silip tekrar ekleyin."
        } catch (e: Exception) {
            errorText = "Dosya açılamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}"
        } finally {
            loading = false
        }
    }

    val totalPages = (if (book.format == BookFormat.PDF) pdfPageCount else textPages.size).coerceAtLeast(1)
    val startPage = (initialJumpPage ?: book.currentPage).coerceIn(0, totalPages - 1)
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { totalPages })

    LaunchedEffect(pagerState.currentPage) {
        // Sayfa değişince PDF yakınlaştırma/kaydırma konumunu sıfırla
        if (book.format == BookFormat.PDF) {
            pdfScale = 1f
            pdfOffset = Offset.Zero
        }
    }

    LaunchedEffect(settings.fontSizeSp, settings.lineHeightMultiplier, cachedFullText) {
        if (book.format == BookFormat.PDF || cachedFullText.isEmpty() || loading) return@LaunchedEffect
        val oldTotal = textPages.size.coerceAtLeast(1)
        val progressRatio = pagerState.currentPage.toFloat() / oldTotal.toFloat()
        delay(120)
        val charsPerPage = (1300 * (18f / settings.fontSizeSp.coerceIn(12f, 32f)) * (1.6f / settings.lineHeightMultiplier.coerceIn(1.25f, 2.2f))).toInt()
        val repaginated = withContext(Dispatchers.Default) {
            DocumentParser.paginateText(cachedFullText, charsPerPage)
        }
        textPages = repaginated
        val safeTarget = (progressRatio * repaginated.size).toInt().coerceIn(0, (repaginated.size - 1).coerceAtLeast(0))
        runCatching { pagerState.scrollToPage(safeTarget) }
    }

    LaunchedEffect(pagerState.currentPage, totalPages, loading) {
        if (!loading && errorText == null) {
            onProgressChanged(pagerState.currentPage.coerceIn(0, totalPages - 1), totalPages)
        }
    }

    fun speakPage(pageIdx: Int) {
        if (!ttsReady || book.format == BookFormat.PDF) return
        val content = textPages.getOrNull(pageIdx).orEmpty()
        val sentences = DocumentParser.splitIntoSentences(content)
        if (sentences.isEmpty()) return

        tts.stop()
        tts.setSpeechRate(settings.ttsSpeed.coerceIn(0.75f, 1.6f))
        tts.setPitch(settings.ttsPitch.coerceIn(0.85f, 1.15f))

        val lastUtteranceId = "page_${pageIdx}_end"
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onError(utteranceId: String?) { isSpeaking = false }
            override fun onDone(utteranceId: String?) {
                if (utteranceId == lastUtteranceId && isSpeaking) {
                    val next = pageIdx + 1
                    if (next < totalPages) {
                        scope.launch {
                            runCatching { pagerState.animateScrollToPage(next) }
                            speakPage(next)
                        }
                    } else {
                        isSpeaking = false
                    }
                }
            }
        })

        sentences.forEachIndexed { idx, sentence ->
            val uid = if (idx == sentences.lastIndex) lastUtteranceId else "page_${pageIdx}_$idx"
            tts.speak(sentence, if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, uid)
            if (idx < sentences.lastIndex) {
                tts.playSilentUtterance(280L, TextToSpeech.QUEUE_ADD, "pause_${pageIdx}_$idx")
            }
        }
        isSpeaking = true
    }

    fun toggleSpeak() {
        if (isSpeaking) {
            tts.stop()
            isSpeaking = false
        } else {
            speakPage(pagerState.currentPage)
        }
    }

    val defaultTextToolbar = LocalTextToolbar.current
    val quoteAwareToolbar = remember(defaultTextToolbar, clipboard) {
        object : TextToolbar {
            override val status: TextToolbarStatus get() = defaultTextToolbar.status
            override fun hide() = defaultTextToolbar.hide()
            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?
            ) {
                defaultTextToolbar.showMenu(
                    rect = rect,
                    onCopyRequested = {
                        onCopyRequested?.invoke()
                        val copied = clipboard.getText()?.text?.trim().orEmpty()
                        if (copied.isNotEmpty()) {
                            quoteDraft = copied.take(500)
                            noteDraft = ""
                            showAddQuoteDialog = true
                        }
                    },
                    onPasteRequested = onPasteRequested,
                    onCutRequested = onCutRequested,
                    onSelectAllRequested = onSelectAllRequested
                )
            }
        }
    }

    val fontFamily = when (settings.fontChoice) {
        ReaderFontChoice.SERIF -> FontFamily.Serif
        ReaderFontChoice.SANS -> FontFamily.SansSerif
        ReaderFontChoice.MONO -> FontFamily.Monospace
    }

    val isBookmarked = book.bookmarks.contains(pagerState.currentPage)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .pointerInput(book.format, settings.fontSizeSp) {
                if (book.format != BookFormat.PDF) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.size >= 2) {
                                val zoom = event.calculateZoom()
                                if (kotlin.math.abs(zoom - 1f) > 0.015f) {
                                    val nextSize = (settings.fontSizeSp * zoom).coerceIn(12f, 32f)
                                    onUpdateSettings(settings.copy(fontSizeSp = nextSize))
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
            }
    ) {
        when {
            loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = palette.accent)
            }
            errorText != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(errorText.orEmpty(), color = palette.textPrimary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { restoreSystemBrightness(); onBack() }) { Text("Kütüphaneye Dön") }
                }
            }
            else -> {
                HorizontalPager(
                    state = pagerState,
                    // PDF yakınlaştırıldığında tek parmak sürükleme sayfa çevirmek yerine sayfayı her yöne kaydırır!
                    userScrollEnabled = book.format != BookFormat.PDF || pdfScale <= 1.01f,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    if (book.format == BookFormat.PDF) {
                        var bitmap by remember(uri, pageIndex) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(uri, pageIndex) {
                            bitmap = withContext(Dispatchers.IO) {
                                runCatching { DocumentParser.renderPdfPage(context, uri, pageIndex, targetWidthPx = 1600) }.getOrNull()
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .onSizeChanged { pdfViewportSize = it }
                                .pointerInput(pageIndex) {
                                    detectTapGestures(
                                        onTap = { chromeVisible = !chromeVisible },
                                        onDoubleTap = {
                                            if (pdfScale > 1.2f) {
                                                pdfScale = 1f
                                                pdfOffset = Offset.Zero
                                            } else {
                                                pdfScale = 2.2f
                                            }
                                        }
                                    )
                                }
                                .pointerInput(pageIndex, pdfScale) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val pressedCount = event.changes.count { it.pressed }
                                            if (pressedCount >= 2) {
                                                val zoom = event.calculateZoom()
                                                val pan = event.calculatePan()
                                                val newScale = (pdfScale * zoom).coerceIn(1f, 4f)
                                                val newOffset = clampPdfOffset(pdfOffset + pan, newScale)
                                                pdfScale = newScale
                                                pdfOffset = newOffset
                                                event.changes.forEach { it.consume() }
                                            } else if (pressedCount == 1 && pdfScale > 1.01f) {
                                                val pan = event.calculatePan()
                                                if (pan != Offset.Zero) {
                                                    pdfOffset = clampPdfOffset(pdfOffset + pan, pdfScale)
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = bitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Sayfa ${pageIndex + 1}",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 12.dp)
                                        .graphicsLayer {
                                            scaleX = pdfScale
                                            scaleY = pdfScale
                                            translationX = pdfOffset.x
                                            translationY = pdfOffset.y
                                        }
                                        .shadow(4.dp, RoundedCornerShape(4.dp))
                                        .background(Color.White, RoundedCornerShape(4.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                CircularProgressIndicator(color = palette.accent)
                            }
                        }
                    } else {
                        val content = textPages.getOrNull(pageIndex).orEmpty()
                        val pageQuotes = book.quotes.filter { it.pageIndex == pageIndex }
                        val annotated = remember(content, pageQuotes, activeSearchHighlight) {
                            buildAnnotatedString {
                                append(content)
                                pageQuotes.forEach { q ->
                                    if (q.text.isNotBlank()) {
                                        val start = content.indexOf(q.text)
                                        if (start >= 0) {
                                            addStyle(
                                                style = SpanStyle(background = Color(q.color.hex)),
                                                start = start,
                                                end = (start + q.text.length).coerceAtMost(content.length)
                                            )
                                        }
                                    }
                                }
                                if (activeSearchHighlight.length >= 2) {
                                    val tr = Locale("tr", "TR")
                                    val lower = content.lowercase(tr)
                                    val qLower = activeSearchHighlight.lowercase(tr)
                                    var idx = lower.indexOf(qLower)
                                    while (idx >= 0) {
                                        addStyle(
                                            style = SpanStyle(
                                                background = Color(0x9938BDF8),
                                                fontWeight = FontWeight.Bold
                                            ),
                                            start = idx,
                                            end = (idx + qLower.length).coerceAtMost(content.length)
                                        )
                                        idx = lower.indexOf(qLower, idx + qLower.length)
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { chromeVisible = !chromeVisible }
                                .padding(horizontal = 14.dp, vertical = 22.dp)
                                .padding(top = if (chromeVisible) 56.dp else 8.dp, bottom = if (chromeVisible) 52.dp else 8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(4.dp, RoundedCornerShape(10.dp))
                                    .background(palette.pageSurface, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 22.dp, vertical = 26.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                CompositionLocalProvider(LocalTextToolbar provides quoteAwareToolbar) {
                                    SelectionContainer {
                                        Text(
                                            text = annotated,
                                            color = palette.textPrimary,
                                            fontFamily = fontFamily,
                                            fontSize = settings.fontSizeSp.sp,
                                            lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                                            textAlign = TextAlign.Start
                                        )
                                    }
                                }
                                Spacer(Modifier.height(24.dp))
                                Text(
                                    text = "— ${pageIndex + 1} / $totalPages —",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // Mavi Işık Filtresi
        if (settings.warmthFilter > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFF9123).copy(alpha = settings.warmthFilter * 0.45f))
            )
        }

        // Üst Araç Çubuğu
        AnimatedVisibility(visible = chromeVisible, modifier = Modifier.align(Alignment.TopCenter)) {
            Surface(color = palette.pageSurface.copy(alpha = 0.97f), shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        tts.stop()
                        isSpeaking = false
                        restoreSystemBrightness()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri", tint = palette.textPrimary)
                    }
                    Text(
                        text = book.title,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        searchResults = if (searchQuery.trim().length >= 2 && book.format != BookFormat.PDF) {
                            DocumentParser.searchInPages(book.id, book.title, textPages, searchQuery)
                        } else emptyList()
                        showSearchSheet = true
                    }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Kitapta Ara", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { toggleSpeak() }) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.RecordVoiceOver,
                            contentDescription = "Sesli Okuma",
                            tint = if (isSpeaking) palette.accent else palette.textPrimary
                        )
                    }
                    IconButton(onClick = { showQuotesSheet = true }) {
                        Icon(Icons.Rounded.FormatQuote, contentDescription = "Alıntılar", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { onToggleBookmark(pagerState.currentPage) }) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Yer İmi",
                            tint = if (isBookmarked) palette.accent else palette.textPrimary
                        )
                    }
                    IconButton(onClick = { showSettingsPanel = !showSettingsPanel }) {
                        Icon(Icons.Rounded.FormatSize, contentDescription = "Görünüm Ayarları", tint = palette.textPrimary)
                    }
                }
            }
        }

        // Alt Sayfa Çubuğu
        AnimatedVisibility(visible = chromeVisible && !loading && errorText == null, modifier = Modifier.align(Alignment.BottomCenter)) {
            Surface(color = palette.pageSurface.copy(alpha = 0.97f), shadowElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (book.format == BookFormat.PDF && pdfScale > 1.05f) {
                                "Sayfa ${pagerState.currentPage + 1} / $totalPages  •  ${(pdfScale * 100).toInt()}% (sürükleyerek gezinin)"
                            } else {
                                "Sayfa ${pagerState.currentPage + 1} / $totalPages"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary
                        )
                        val pct = if (totalPages <= 1) 100 else ((pagerState.currentPage.toFloat() / (totalPages - 1)) * 100).toInt()
                        Text("%$pct", fontSize = 12.sp, color = palette.textSecondary)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { if (totalPages <= 1) 1f else pagerState.currentPage.toFloat() / (totalPages - 1).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.accent,
                        trackColor = palette.border
                    )
                }
            }
        }

        // Sağ Taraftan Açılan Canlı Önizlemeli Okuma Ayarları Paneli
        if (showSettingsPanel) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showSettingsPanel = false }
            )
        }
        AnimatedVisibility(
            visible = showSettingsPanel,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                color = palette.pageSurface,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 260.dp, max = 305.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Okuma Ayarları", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                        IconButton(onClick = { showSettingsPanel = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Kapat", tint = palette.textPrimary)
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    Text("Tema", fontSize = 12.sp, color = palette.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReaderThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
                                label = { Text(mode.label, fontSize = 12.sp) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Yazı Tipi", fontSize = 12.sp, color = palette.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReaderFontChoice.entries.forEach { font ->
                            FilterChip(
                                selected = settings.fontChoice == font,
                                onClick = { onUpdateSettings(settings.copy(fontChoice = font)) },
                                label = { Text(font.label, fontSize = 12.sp) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Yazı Boyutu: ${settings.fontSizeSp.toInt()} sp", fontSize = 12.sp, color = palette.textSecondary)
                    Slider(
                        value = settings.fontSizeSp,
                        onValueChange = { onUpdateSettings(settings.copy(fontSizeSp = it.coerceIn(12f, 32f))) },
                        valueRange = 12f..32f
                    )

                    Text("Satır Aralığı: ${String.format("%.1f", settings.lineHeightMultiplier)}x", fontSize = 12.sp, color = palette.textSecondary)
                    Slider(
                        value = settings.lineHeightMultiplier,
                        onValueChange = { onUpdateSettings(settings.copy(lineHeightMultiplier = it.coerceIn(1.25f, 2.2f))) },
                        valueRange = 1.25f..2.2f
                    )

                    Text("Mavi Işık Filtresi: %${(settings.warmthFilter * 100).toInt()}", fontSize = 12.sp, color = palette.textSecondary)
                    Slider(
                        value = settings.warmthFilter,
                        onValueChange = { onUpdateSettings(settings.copy(warmthFilter = it)) },
                        valueRange = 0f..0.6f
                    )

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Özel Parlaklık", fontSize = 12.sp, color = palette.textPrimary)
                        Switch(
                            checked = settings.useCustomBrightness,
                            onCheckedChange = { onUpdateSettings(settings.copy(useCustomBrightness = it)) }
                        )
                    }
                    if (settings.useCustomBrightness) {
                        Text("Parlaklık: %${(settings.brightness * 100).toInt()}", fontSize = 12.sp, color = palette.textSecondary)
                        Slider(
                            value = settings.brightness,
                            onValueChange = { onUpdateSettings(settings.copy(brightness = it)) },
                            valueRange = 0.15f..1f
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Sesli Okuma Hızı: ${String.format("%.2f", settings.ttsSpeed)}x", fontSize = 12.sp, color = palette.textSecondary)
                    Slider(
                        value = settings.ttsSpeed,
                        onValueChange = { onUpdateSettings(settings.copy(ttsSpeed = it)) },
                        valueRange = 0.75f..1.6f
                    )
                }
            }
        }
    }

    // Kitap İçi Arama Paneli
    if (showSearchSheet) {
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }, containerColor = palette.pageSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Bu Kitapta Ara", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            if (book.format != BookFormat.PDF) {
                                searchResults = DocumentParser.searchInPages(book.id, book.title, textPages, it)
                            }
                        },
                        placeholder = { Text("Aranacak kelime…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotEmpty()) {
                        TextButton(onClick = {
                            searchQuery = ""
                            activeSearchHighlight = ""
                            searchResults = emptyList()
                        }) { Text("Temizle") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (book.format == BookFormat.PDF) {
                    Text(
                        "Metin içi arama şimdilik EPUB, DOCX ve TXT kitaplarda desteklenir.",
                        fontSize = 13.sp,
                        color = palette.textSecondary
                    )
                } else if (searchResults.isEmpty() && searchQuery.trim().length >= 2) {
                    Text("Sonuç bulunamadı.", fontSize = 13.sp, color = palette.textSecondary)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 320.dp)) {
                        items(searchResults) { hit ->
                            val highlighted = remember(hit.snippet, hit.query) {
                                buildHighlightedSnippet(hit.snippet, hit.query, palette.accent)
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeSearchHighlight = hit.query
                                        showSearchSheet = false
                                        scope.launch {
                                            runCatching {
                                                pagerState.animateScrollToPage(hit.pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
                                            }
                                        }
                                    },
                                colors = CardDefaults.cardColors(containerColor = palette.background),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("Sayfa ${hit.pageIndex + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                                    Spacer(Modifier.height(4.dp))
                                    Text(text = highlighted, fontSize = 13.sp, color = palette.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Alıntılar Paneli
    if (showQuotesSheet) {
        ModalBottomSheet(onDismissRequest = { showQuotesSheet = false }, containerColor = palette.pageSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Alıntılar", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    TextButton(onClick = {
                        quoteDraft = ""
                        noteDraft = ""
                        showAddQuoteDialog = true
                    }) { Text("+ Alıntı Ekle") }
                }
                Text(
                    "İpucu: Okurken bir kelime veya cümleye basılı tutup 'Kopyala' dediğinizde doğrudan 'Alıntılara Ekle' penceresi açılır.",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                if (book.quotes.isEmpty()) {
                    Text("Bu kitapta henüz alıntı yok.", fontSize = 13.sp, color = palette.textSecondary, modifier = Modifier.padding(vertical = 18.dp))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 320.dp)) {
                        items(book.quotes, key = { it.id }) { q ->
                            Card(colors = CardDefaults.cardColors(containerColor = palette.background), shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(q.color.hex)))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Sayfa ${q.pageIndex + 1}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                        }
                                        Row {
                                            TextButton(onClick = {
                                                scope.launch {
                                                    runCatching { pagerState.animateScrollToPage(q.pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))) }
                                                }
                                                showQuotesSheet = false
                                            }) { Text("Metne git", fontSize = 12.sp) }
                                            IconButton(onClick = { onDeleteQuote(q.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Sil", tint = palette.textSecondary)
                                            }
                                        }
                                    }
                                    if (q.text.isNotBlank()) {
                                        Text("“${q.text}”", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = palette.textPrimary)
                                    }
                                    if (q.note.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(q.note, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddQuoteDialog) {
        AlertDialog(
            onDismissRequest = { showAddQuoteDialog = false },
            title = { Text("Alıntılara Ekle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = quoteDraft,
                        onValueChange = { quoteDraft = it },
                        label = { Text("Alıntılanan metin") },
                        singleLine = false,
                        maxLines = 4
                    )
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text("Notunuz (isteğe bağlı)") },
                        singleLine = false,
                        maxLines = 3
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuoteColor.entries.forEach { color ->
                            FilterChip(
                                selected = quoteColorDraft == color,
                                onClick = { quoteColorDraft = color },
                                label = { Text(color.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (quoteDraft.isNotBlank() || noteDraft.isNotBlank()) {
                        onAddQuote(
                            BookQuote(
                                id = UUID.randomUUID().toString(),
                                pageIndex = pagerState.currentPage,
                                text = quoteDraft.trim(),
                                note = noteDraft.trim(),
                                color = quoteColorDraft
                            )
                        )
                    }
                    showAddQuoteDialog = false
                }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { showAddQuoteDialog = false }) { Text("İptal") }
            }
        )
    }
}
