package com.sayfaokuyucu.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import com.sayfaokuyucu.app.data.LibraryRepository
import com.sayfaokuyucu.app.model.BookItem
import com.sayfaokuyucu.app.model.ReaderThemeMode
import com.sayfaokuyucu.app.parser.DocumentParser
import com.sayfaokuyucu.app.ui.LibraryScreen
import com.sayfaokuyucu.app.ui.ReaderScreen
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = LibraryRepository(applicationContext)

        setContent {
            var books by remember { mutableStateOf(repository.loadBooks()) }
            var settings by remember { mutableStateOf(repository.loadSettings()) }
            var activeBookId by remember { mutableStateOf<String?>(null) }
            var initialJumpPage by remember { mutableStateOf<Int?>(null) }
            var initialHighlightQuery by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(settings.keepScreenOn, activeBookId) {
                if (activeBookId != null && settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            fun addUriToLibrary(uri: Uri, openImmediately: Boolean = true) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val existing = books.firstOrNull { it.uriString == uri.toString() }
                if (existing != null) {
                    if (openImmediately) {
                        initialJumpPage = null
                        initialHighlightQuery = null
                        activeBookId = existing.id
                    }
                    return
                }
                val fileName = DocumentParser.getDisplayName(this, uri)
                val format = DocumentParser.detectFormat(this, uri)
                val coverColors = listOf(0xFF334155, 0xFF4F46E5, 0xFF0F766E, 0xFF9A3412, 0xFF6D28D9)
                val newBook = BookItem(
                    id = UUID.randomUUID().toString(),
                    title = DocumentParser.cleanTitle(fileName),
                    uriString = uri.toString(),
                    format = format,
                    coverColorHex = coverColors[books.size % coverColors.size]
                )
                books = listOf(newBook) + books
                repository.saveBooks(books)
                if (openImmediately) {
                    initialJumpPage = null
                    initialHighlightQuery = null
                    activeBookId = newBook.id
                }
            }

            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) addUriToLibrary(uri, openImmediately = false)
            }

            LaunchedEffect(intent?.data) {
                intent?.data?.let { incomingUri ->
                    addUriToLibrary(incomingUri, openImmediately = true)
                }
            }

            MaterialTheme {
                val currentBook = books.firstOrNull { it.id == activeBookId }
                if (currentBook != null) {
                    ReaderScreen(
                        book = currentBook,
                        settings = settings,
                        initialJumpPage = initialJumpPage,
                        initialHighlightQuery = initialHighlightQuery,
                        onBack = {
                            initialJumpPage = null
                            initialHighlightQuery = null
                            activeBookId = null
                        },
                        onProgressChanged = { currentPage, totalPages ->
                            books = books.map {
                                if (it.id == currentBook.id) {
                                    it.copy(
                                        currentPage = currentPage,
                                        totalPages = totalPages,
                                        lastOpenedAt = System.currentTimeMillis()
                                    )
                                } else it
                            }.sortedByDescending { it.lastOpenedAt }
                            repository.saveBooks(books)
                        },
                        onToggleBookmark = { pageIndex ->
                            books = books.map {
                                if (it.id == currentBook.id) {
                                    val next = if (it.bookmarks.contains(pageIndex)) it.bookmarks - pageIndex else it.bookmarks + pageIndex
                                    it.copy(bookmarks = next)
                                } else it
                            }
                            repository.saveBooks(books)
                        },
                        onAddQuote = { quote ->
                            books = books.map {
                                if (it.id == currentBook.id) it.copy(quotes = listOf(quote) + it.quotes)
                                else it
                            }
                            repository.saveBooks(books)
                        },
                        onDeleteQuote = { quoteId ->
                            books = books.map {
                                if (it.id == currentBook.id) it.copy(quotes = it.quotes.filterNot { q -> q.id == quoteId })
                                else it
                            }
                            repository.saveBooks(books)
                        },
                        onUpdateSettings = { updated ->
                            settings = updated
                            repository.saveSettings(updated)
                        }
                    )
                } else {
                    LibraryScreen(
                        books = books,
                        settings = settings,
                        onCycleTheme = {
                            val nextTheme = when (settings.themeMode) {
                                ReaderThemeMode.DAY -> ReaderThemeMode.SEPIA
                                ReaderThemeMode.SEPIA -> ReaderThemeMode.NIGHT
                                ReaderThemeMode.NIGHT -> ReaderThemeMode.DAY
                            }
                            settings = settings.copy(themeMode = nextTheme)
                            repository.saveSettings(settings)
                        },
                        onAddBookClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "application/epub+zip",
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain",
                                    "application/octet-stream"
                                )
                            )
                        },
                        onOpenBook = { book, jumpPage, highlight ->
                            initialJumpPage = jumpPage
                            initialHighlightQuery = highlight
                            activeBookId = book.id
                        },
                        onDeleteBook = { book ->
                            books = books.filterNot { it.id == book.id }
                            repository.saveBooks(books)
                        }
                    )
                }
            }
        }
    }
}
