package com.sayfaokuyucu.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sayfaokuyucu.app.model.*
import com.sayfaokuyucu.app.parser.DocumentParser
import com.sayfaokuyucu.app.ui.theme.paletteFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: BookItem,
    settings: ReaderSettings,
    onBack: () -> Unit,
    onProgressChanged: (currentPage: Int, totalPages: Int) -> Unit,
    onToggleBookmark: (pageIndex: Int) -> Unit,
    onAddHighlight: (BookHighlight) -> Unit,
    onDeleteHighlight: (String) -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val palette = paletteFor(settings.themeMode)
    val uri = remember(book.uriString) { Uri.parse(book.uriString) }
    val scope = rememberCoroutineScope()

    var chromeVisible by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var noteQuoteDraft by remember { mutableStateOf("") }
    var noteBodyDraft by remember { mutableStateOf("") }
    var noteColorDraft by remember { mutableStateOf(HighlightColor.YELLOW) }

    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var textPages by remember { mutableStateOf<List<String>>(emptyList()) }
    var pdfPageCount by remember { mutableIntStateOf(1) }

    // Ekran parlaklığı uygulaması
    LaunchedEffect(settings.brightness) {
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = settings.brightness.coerceIn(0.15f, 1f)
            win.attributes = lp
        }
    }

    // Sesli okuma (TTS)
    var isSpeaking by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale("tr", "TR")
                ttsReady = true
            }
        }
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
            activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = -1f
                win.attributes = lp
            }
        }
    }

    LaunchedEffect(book.id, settings.fontSizeSp, settings.lineHeightMultiplier) {
        loading = true
        errorText = null
        try {
            if (book.format == BookFormat.PDF) {
                pdfPageCount = withContext(Dispatchers.IO) {
                    DocumentParser.getPdfPageCount(context, uri)
                }
            } else {
                val fullText = withContext(Dispatchers.IO) {
                    DocumentParser.extractFullText(context, uri, book.format)
                }
                val charsPerPage = (1350 * (18f / settings.fontSizeSp) * (1.6f / settings.lineHeightMultiplier)).toInt()
                textPages = withContext(Dispatchers.Default) {
                    DocumentParser.paginateText(fullText, charsPerPage)
                }
            }
        } catch (e: Exception) {
            errorText = "Dosya okunamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}"
        } finally {
            loading = false
        }
    }

    val totalPages = if (book.format == BookFormat.PDF) pdfPageCount else textPages.size.coerceAtLeast(1)
    val initialPage = book.currentPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { totalPages })

    LaunchedEffect(pagerState.currentPage, totalPages) {
        if (!loading && errorText == null) {
            onProgressChanged(pagerState.currentPage, totalPages)
        }
    }

    fun toggleSpeak() {
        if (isSpeaking) {
            tts.stop()
            isSpeaking = false
        } else if (ttsReady && book.format != BookFormat.PDF) {
            val content = textPages.getOrNull(pagerState.currentPage).orEmpty()
            if (content.isNotBlank()) {
                tts.setSpeechRate(settings.ttsSpeed)
                tts.speak(content, TextToSpeech.QUEUE_FLUSH, null, "page_${pagerState.currentPage}")
                isSpeaking = true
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
                    Button(onClick = onBack) { Text("Kütüphaneye Dön") }
                }
            }
            else -> {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { chromeVisible = !chromeVisible }
                ) { pageIndex ->
                    if (book.format == BookFormat.PDF) {
                        var bitmap by remember(uri, pageIndex) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(uri, pageIndex) {
                            bitmap = withContext(Dispatchers.IO) {
                                DocumentParser.renderPdfPage(context, uri, pageIndex)
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = bitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Sayfa ${pageIndex + 1}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(6.dp, RoundedCornerShape(6.dp))
                                        .background(Color.White, RoundedCornerShape(6.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                CircularProgressIndicator(color = palette.accent)
                            }
                        }
                    } else {
                        val content = textPages.getOrNull(pageIndex).orEmpty()
                        val pageHighlights = book.highlights.filter { it.pageIndex == pageIndex }
                        val annotated = remember(content, pageHighlights) {
                            buildAnnotatedString {
                                append(content)
                                pageHighlights.forEach { hl ->
                                    if (hl.quote.isNotBlank()) {
                                        val start = content.indexOf(hl.quote)
                                        if (start >= 0) {
                                            addStyle(
                                                style = SpanStyle(background = Color(hl.color.hex)),
                                                start = start,
                                                end = (start + hl.quote.length).coerceAtMost(content.length)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(4.dp, RoundedCornerShape(10.dp))
                                    .background(palette.pageSurface, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 24.dp, vertical = 28.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = annotated,
                                    color = palette.textPrimary,
                                    fontFamily = fontFamily,
                                    fontSize = settings.fontSizeSp.sp,
                                    lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                                    textAlign = TextAlign.Start
                                )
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

        // Mavi Işık Filtresi (Sıcaklık Katmanı)
        if (settings.warmthFilter > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFF9123).copy(alpha = settings.warmthFilter * 0.45f))
            )
        }

        // Üst Araç Çubuğu
        AnimatedVisibility(visible = chromeVisible, modifier = Modifier.align(Alignment.TopCenter)) {
            Surface(color = palette.pageSurface.copy(alpha = 0.96f), shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        tts.stop()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri", tint = palette.textPrimary)
                    }
                    Text(
                        text = book.title,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { toggleSpeak() }) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.RecordVoiceOver,
                            contentDescription = "Sesli Okuma",
                            tint = if (isSpeaking) palette.accent else palette.textPrimary
                        )
                    }
                    IconButton(onClick = { showNotesSheet = true }) {
                        Icon(Icons.Rounded.EditNote, contentDescription = "Vurgular ve Notlar", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { onToggleBookmark(pagerState.currentPage) }) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Yer İmi",
                            tint = if (isBookmarked) palette.accent else palette.textPrimary
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Rounded.FormatSize, contentDescription = "Görünüm Ayarları", tint = palette.textPrimary)
                    }
                }
            }
        }

        // Alt Sayfa Çubuğu
        AnimatedVisibility(visible = chromeVisible && !loading && errorText == null, modifier = Modifier.align(Alignment.BottomCenter)) {
            Surface(color = palette.pageSurface.copy(alpha = 0.96f), shadowElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sayfa ${pagerState.currentPage + 1} / $totalPages", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.textPrimary)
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
    }

    // Okuma Ayarları Paneli
    if (showSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }, containerColor = palette.pageSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Okuma Ayarları", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(14.dp))

                Text("Tema", fontSize = 13.sp, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings(settings.copy(themeMode = mode)) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Yazı Tipi", fontSize = 13.sp, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderFontChoice.entries.forEach { font ->
                        FilterChip(
                            selected = settings.fontChoice == font,
                            onClick = { onUpdateSettings(settings.copy(fontChoice = font)) },
                            label = { Text(font.label, fontSize = 12.sp) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Yazı Boyutu: ${settings.fontSizeSp.toInt()} sp", fontSize = 13.sp, color = palette.textSecondary)
                Slider(value = settings.fontSizeSp, onValueChange = { onUpdateSettings(settings.copy(fontSizeSp = it)) }, valueRange = 13f..28f)

                Text("Satır Aralığı: ${String.format("%.1f", settings.lineHeightMultiplier)}x", fontSize = 13.sp, color = palette.textSecondary)
                Slider(value = settings.lineHeightMultiplier, onValueChange = { onUpdateSettings(settings.copy(lineHeightMultiplier = it)) }, valueRange = 1.3f..2.1f)

                Text("Mavi Işık Filtresi (Sıcaklık): %${(settings.warmthFilter * 100).toInt()}", fontSize = 13.sp, color = palette.textSecondary)
                Slider(value = settings.warmthFilter, onValueChange = { onUpdateSettings(settings.copy(warmthFilter = it)) }, valueRange = 0f..0.6f)

                Text("Ekran Parlaklığı: %${(settings.brightness * 100).toInt()}", fontSize = 13.sp, color = palette.textSecondary)
                Slider(value = settings.brightness, onValueChange = { onUpdateSettings(settings.copy(brightness = it)) }, valueRange = 0.2f..1f)

                Text("Sesli Okuma Hızı: ${String.format("%.2f", settings.ttsSpeed)}x", fontSize = 13.sp, color = palette.textSecondary)
                Slider(value = settings.ttsSpeed, onValueChange = { onUpdateSettings(settings.copy(ttsSpeed = it)) }, valueRange = 0.75f..1.75f)
            }
        }
    }

    // Vurgular ve Notlar Paneli
    if (showNotesSheet) {
        ModalBottomSheet(onDismissRequest = { showNotesSheet = false }, containerColor = palette.pageSurface) {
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
                    Text("Vurgular ve Notlar", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    TextButton(onClick = {
                        noteQuoteDraft = ""
                        noteBodyDraft = ""
                        showAddNoteDialog = true
                    }) {
                        Text("+ Not Ekle")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (book.highlights.isEmpty()) {
                    Text(
                        "Bu kitapta henüz vurgu veya not yok. '+ Not Ekle' ile bu sayfa için alıntı veya not kaydedebilirsiniz.",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 320.dp)) {
                        items(book.highlights, key = { it.id }) { hl ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = palette.background),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(hl.color.hex))
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Sayfa ${hl.pageIndex + 1}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                        }
                                        Row {
                                            TextButton(onClick = {
                                                scope.launch { pagerState.animateScrollToPage(hl.pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))) }
                                                showNotesSheet = false
                                            }) { Text("Git", fontSize = 12.sp) }
                                            IconButton(onClick = { onDeleteHighlight(hl.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Sil", tint = palette.textSecondary)
                                            }
                                        }
                                    }
                                    if (hl.quote.isNotBlank()) {
                                        Text("“${hl.quote}”", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = palette.textPrimary)
                                    }
                                    if (hl.note.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(hl.note, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddNoteDialog) {
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            title = { Text("Vurgu veya Not Ekle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteQuoteDraft,
                        onValueChange = { noteQuoteDraft = it },
                        label = { Text("Vurgulanacak cümle (isteğe bağlı)") },
                        singleLine = false,
                        maxLines = 3
                    )
                    OutlinedTextField(
                        value = noteBodyDraft,
                        onValueChange = { noteBodyDraft = it },
                        label = { Text("Notunuz") },
                        singleLine = false,
                        maxLines = 4
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HighlightColor.entries.forEach { color ->
                            FilterChip(
                                selected = noteColorDraft == color,
                                onClick = { noteColorDraft = color },
                                label = { Text(color.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (noteQuoteDraft.isNotBlank() || noteBodyDraft.isNotBlank()) {
                        onAddHighlight(
                            BookHighlight(
                                id = UUID.randomUUID().toString(),
                                pageIndex = pagerState.currentPage,
                                quote = noteQuoteDraft.trim(),
                                note = noteBodyDraft.trim(),
                                color = noteColorDraft
                            )
                        )
                    }
                    showAddNoteDialog = false
                }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) { Text("İptal") }
            }
        )
    }
}
