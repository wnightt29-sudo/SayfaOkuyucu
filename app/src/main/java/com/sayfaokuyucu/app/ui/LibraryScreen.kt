package com.sayfaokuyucu.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sayfaokuyucu.app.model.*
import com.sayfaokuyucu.app.parser.DocumentParser
import com.sayfaokuyucu.app.ui.theme.paletteFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    books: List<BookItem>,
    settings: ReaderSettings,
    onCycleTheme: () -> Unit,
    onAddBookClick: () -> Unit,
    onOpenBook: (BookItem, Int?, String?) -> Unit,
    onDeleteBook: (BookItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = paletteFor(settings.themeMode)
    val lastRead = books.firstOrNull()

    var showGlobalSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<SearchHit>>(emptyList()) }

    fun runGlobalSearch() {
        val q = searchQuery.trim()
        if (q.length < 2) {
            searchResults = emptyList()
            return
        }
        scope.launch {
            isSearching = true
            val found = withContext(Dispatchers.IO) {
                val all = mutableListOf<SearchHit>()
                val tr = Locale("tr", "TR")
                val charsPerPage = (1300 * (18f / settings.fontSizeSp.coerceIn(12f, 32f)) * (1.6f / settings.lineHeightMultiplier.coerceIn(1.25f, 2.2f))).toInt()
                for (book in books) {
                    if (book.title.lowercase(tr).contains(q.lowercase(tr))) {
                        all.add(
                            SearchHit(
                                bookId = book.id,
                                bookTitle = book.title,
                                pageIndex = book.currentPage,
                                snippet = "Kitap başlığında eşleşti: ${book.title}",
                                query = q
                            )
                        )
                    }
                    if (book.format != BookFormat.PDF) {
                        runCatching {
                            val text = DocumentParser.extractFullText(context, Uri.parse(book.uriString), book.format)
                            val pages = DocumentParser.paginateText(text, charsPerPage)
                            all.addAll(DocumentParser.searchInPages(book.id, book.title, pages, q, maxResults = 25))
                        }
                    }
                    if (all.size >= 80) break
                }
                all
            }
            searchResults = found
            isSearching = false
        }
    }

    Scaffold(
        containerColor = palette.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddBookClick,
                containerColor = palette.accent,
                contentColor = Color.White,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Kitap Ekle", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Kütüphanem",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showGlobalSearch = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Tüm Kitaplarda Ara",
                            tint = palette.textPrimary
                        )
                    }
                    IconButton(onClick = onCycleTheme) {
                        Icon(
                            imageVector = if (palette.isDark) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                            contentDescription = "Tema Değiştir",
                            tint = palette.textPrimary
                        )
                    }
                }
            }

            Text(
                text = "EPUB, PDF, Word (DOCX) ve TXT dosyalarınızı ekleyin",
                fontSize = 13.sp,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
            )

            if (lastRead != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp)
                        .clickable { onOpenBook(lastRead, null, null) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.pageSurface)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "KALDIĞIN YERDEN DEVAM ET",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = palette.accent
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = lastRead.title,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sayfa ${lastRead.currentPage + 1} / ${lastRead.totalPages}  •  %${lastRead.progressPercent} tamamlandı",
                            fontSize = 13.sp,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { lastRead.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = palette.accent,
                            trackColor = palette.border
                        )
                    }
                }
            }

            if (books.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(bottom = 96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = null,
                            tint = palette.textSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text("Kütüphaneniz henüz boş", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text("Sağ alttaki 'Kitap Ekle' butonuyla ilk dosyanızı seçin.", fontSize = 14.sp, color = palette.textSecondary)
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(books, key = { it.id }) { book ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.pageSurface)
                                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                .clickable { onOpenBook(book, null, null) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(book.coverColorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(book.format.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = book.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Sayfa ${book.currentPage + 1}/${book.totalPages}  •  %${book.progressPercent}",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { book.progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = Color(book.format.badgeHex),
                                    trackColor = palette.border
                                )
                            }
                            IconButton(onClick = { onDeleteBook(book) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Sil", tint = palette.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGlobalSearch) {
        ModalBottomSheet(onDismissRequest = { showGlobalSearch = false }, containerColor = palette.pageSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Kütüphanede İçerik Ara", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Kelime veya ifade yazın…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { runGlobalSearch() }) {
                        Text("Ara")
                    }
                }
                Spacer(Modifier.height(12.dp))
                when {
                    isSearching -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                    searchResults.isEmpty() && searchQuery.trim().length >= 2 -> Text(
                        "Eşleşen sonuç bulunamadı (PDF içerik araması yalnızca metin tabanlı EPUB/DOCX/TXT kitaplarda çalışır).",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    else -> LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 360.dp)
                    ) {
                        items(searchResults) { hit ->
                            val highlighted = remember(hit.snippet, hit.query) {
                                buildHighlightedSnippet(hit.snippet, hit.query, palette.accent)
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val book = books.firstOrNull { it.id == hit.bookId }
                                        if (book != null) {
                                            showGlobalSearch = false
                                            onOpenBook(book, hit.pageIndex, hit.query)
                                        }
                                    },
                                colors = CardDefaults.cardColors(containerColor = palette.background),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(
                                        text = "${hit.bookTitle}  •  Sayfa ${hit.pageIndex + 1}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accent
                                    )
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
}

fun buildHighlightedSnippet(snippet: String, query: String, highlightColor: Color) = buildAnnotatedString {
    append(snippet)
    val tr = Locale("tr", "TR")
    val lower = snippet.lowercase(tr)
    val qLower = query.lowercase(tr)
    if (qLower.isNotEmpty()) {
        var idx = lower.indexOf(qLower)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(
                    background = highlightColor.copy(alpha = 0.28f),
                    fontWeight = FontWeight.Bold
                ),
                start = idx,
                end = (idx + qLower.length).coerceAtMost(snippet.length)
            )
            idx = lower.indexOf(qLower, idx + qLower.length)
        }
    }
}
