package com.sayfaokuyucu.app.parser

import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.sayfaokuyucu.app.model.BookFormat
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

object DocumentParser {

    private val pdfLock = Any()

    fun detectFormat(context: Context, uri: Uri): BookFormat {
        val name = getDisplayName(context, uri).lowercase()
        return when {
            name.endsWith(".epub") -> BookFormat.EPUB
            name.endsWith(".pdf") -> BookFormat.PDF
            name.endsWith(".docx") -> BookFormat.DOCX
            name.endsWith(".txt") || name.endsWith(".md") -> BookFormat.TXT
            else -> {
                val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
                when {
                    mime.contains("epub") -> BookFormat.EPUB
                    mime.contains("pdf") -> BookFormat.PDF
                    mime.contains("wordprocessingml") -> BookFormat.DOCX
                    mime.startsWith("text/") -> BookFormat.TXT
                    else -> BookFormat.UNKNOWN
                }
            }
        }
    }

    fun getDisplayName(context: Context, uri: Uri): String {
        var cursor: Cursor? = null
        return try {
            cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                cursor.getString(0) ?: "Kitap"
            } else {
                uri.lastPathSegment?.substringAfterLast('/') ?: "Kitap"
            }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Kitap"
        } finally {
            cursor?.close()
        }
    }

    fun cleanTitle(fileName: String): String {
        return fileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifEmpty { "İsimsiz Kitap" }
    }

    fun extractFullText(context: Context, uri: Uri, format: BookFormat): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Dosya açılamadı. Dosya taşınmış veya silinmiş olabilir.")
        return stream.use { input ->
            when (format) {
                BookFormat.TXT -> readPlainTextSmart(input)
                BookFormat.DOCX -> readDocxText(input)
                BookFormat.EPUB -> readEpubText(input)
                else -> ""
            }
        }
    }

    fun paginateText(text: String, charsPerPage: Int): List<String> {
        val normalized = text
            .replace("\r\n", "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        if (normalized.isEmpty()) return listOf("Bu dosyada okunabilir metin bulunamadı.")

        val target = charsPerPage.coerceIn(320, 2400)
        val paragraphs = normalized.split(Regex("\n\\s*\n"))
        val pages = mutableListOf<String>()
        val current = StringBuilder()

        for (rawPara in paragraphs) {
            val para = rawPara.trim()
            if (para.isEmpty()) continue
            if (current.isNotEmpty() && current.length + para.length + 2 > target) {
                pages.add(current.toString().trim())
                current.clear()
            }
            if (para.length <= target) {
                if (current.isNotEmpty()) current.append("\n\n")
                current.append(para)
            } else {
                var start = 0
                while (start < para.length) {
                    val remaining = target - current.length - if (current.isNotEmpty()) 2 else 0
                    val chunkMax = if (remaining > 140) remaining else target
                    if (remaining <= 140 && current.isNotEmpty()) {
                        pages.add(current.toString().trim())
                        current.clear()
                    }
                    var end = (start + chunkMax).coerceAtMost(para.length)
                    if (end < para.length) {
                        val lastSpace = para.lastIndexOf(' ', end)
                        if (lastSpace > start + chunkMax / 2) end = lastSpace
                    }
                    if (current.isNotEmpty()) current.append("\n\n")
                    current.append(para.substring(start, end).trim())
                    start = end
                    if (start < para.length) {
                        pages.add(current.toString().trim())
                        current.clear()
                    }
                }
            }
        }
        if (current.isNotEmpty()) pages.add(current.toString().trim())
        return if (pages.isEmpty()) listOf(normalized) else pages
    }

    fun getPdfPageCount(context: Context, uri: Uri): Int = synchronized(pdfLock) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return 1
        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer -> renderer.pageCount.coerceAtLeast(1) }
        }
    }

    fun renderPdfPage(context: Context, uri: Uri, pageIndex: Int, targetWidthPx: Int = 1600): Bitmap? = synchronized(pdfLock) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                if (pageIndex !in 0 until renderer.pageCount) return null
                renderer.openPage(pageIndex).use { page ->
                    val scale = targetWidthPx.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val bmpWidth = (page.width * scale).toInt().coerceAtLeast(1)
                    val bmpHeight = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }

    private fun readPlainTextSmart(input: InputStream): String {
        val bytes = input.readBytes()
        val utf8 = String(bytes, Charsets.UTF_8)
        // Bozuk Türkçe karakter varsa Windows-1254 dene
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, Charset.forName("windows-1254")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }

    private fun readDocxText(input: InputStream): String {
        val zip = ZipInputStream(input)
        var entry = zip.nextEntry
        var documentXml = ""
        while (entry != null) {
            if (entry.name == "word/document.xml") {
                documentXml = zip.bufferedReader(Charsets.UTF_8).readText()
                break
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
        if (documentXml.isEmpty()) return "DOCX içeriği okunamadı."
        return parseWordXml(documentXml)
    }

    private fun parseWordXml(xml: String): String {
        val out = StringBuilder()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when {
                        parser.name == "t" || parser.name.endsWith(":t") -> out.append(parser.nextText())
                        parser.name == "tab" || parser.name.endsWith(":tab") -> out.append("    ")
                        parser.name == "br" || parser.name.endsWith(":br") -> out.append("\n")
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "p" || parser.name.endsWith(":p")) {
                        out.append("\n\n")
                    }
                }
            }
            event = parser.next()
        }
        return out.toString().trim()
    }

    private fun readEpubText(input: InputStream): String {
        val chapters = mutableListOf<Pair<String, String>>()
        val zip = ZipInputStream(input)
        var entry = zip.nextEntry
        while (entry != null) {
            val lower = entry.name.lowercase()
            if (!entry.isDirectory && (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))) {
                val html = zip.bufferedReader(Charsets.UTF_8).readText()
                val text = stripHtmlToText(html)
                if (text.isNotBlank()) {
                    chapters.add(entry.name to text)
                }
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
        if (chapters.isEmpty()) return "EPUB içeriği okunamadı."
        return chapters.sortedBy { it.first }.joinToString("\n\n") { it.second }
    }

    private fun stripHtmlToText(html: String): String {
        return html
            .replace(Regex("(?is)<script.*?>.*?</script>"), "")
            .replace(Regex("(?is)<style.*?>.*?</style>"), "")
            .replace(Regex("(?i)<(br|hr)\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h1|h2|h3|h4|li|blockquote)>"), "\n\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun searchInPages(
        bookId: String,
        bookTitle: String,
        pages: List<String>,
        query: String,
        maxResults: Int = 60
    ): List<com.sayfaokuyucu.app.model.SearchHit> {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return emptyList()
        val tr = java.util.Locale("tr", "TR")
        val lowerQuery = cleanQuery.lowercase(tr)
        val results = mutableListOf<com.sayfaokuyucu.app.model.SearchHit>()

        for ((pageIdx, pageText) in pages.withIndex()) {
            val lowerText = pageText.lowercase(tr)
            var searchFrom = 0
            while (results.size < maxResults) {
                val found = lowerText.indexOf(lowerQuery, searchFrom)
                if (found < 0) break
                val start = (found - 42).coerceAtLeast(0)
                val end = (found + cleanQuery.length + 58).coerceAtMost(pageText.length)
                val prefix = if (start > 0) "…" else ""
                val suffix = if (end < pageText.length) "…" else ""
                val snippet = (prefix + pageText.substring(start, end).replace("\n", " ") + suffix).trim()
                results.add(
                    com.sayfaokuyucu.app.model.SearchHit(
                        bookId = bookId,
                        bookTitle = bookTitle,
                        pageIndex = pageIdx,
                        snippet = snippet,
                        query = cleanQuery
                    )
                )
                searchFrom = found + cleanQuery.length
            }
            if (results.size >= maxResults) break
        }
        return results
    }

    fun splitIntoSentences(text: String): List<String> {
        return text
            .split(Regex("(?<=[.!?…])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
}
