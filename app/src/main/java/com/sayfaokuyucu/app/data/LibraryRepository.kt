package com.sayfaokuyucu.app.data

import android.content.Context
import com.sayfaokuyucu.app.model.*
import org.json.JSONArray
import org.json.JSONObject

class LibraryRepository(context: Context) {
    private val prefs = context.getSharedPreferences("sayfa_okuyucu_prefs_v2", Context.MODE_PRIVATE)

    fun loadBooks(): List<BookItem> {
        val raw = prefs.getString(KEY_BOOKS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val bmArray = obj.optJSONArray("bookmarks") ?: JSONArray()
                    val bookmarks = buildSet {
                        for (j in 0 until bmArray.length()) add(bmArray.getInt(j))
                    }
                    val qArray = obj.optJSONArray("quotes") ?: obj.optJSONArray("highlights") ?: JSONArray()
                    val quotes = buildList {
                        for (j in 0 until qArray.length()) {
                            val qObj = qArray.getJSONObject(j)
                            add(
                                BookQuote(
                                    id = qObj.getString("id"),
                                    pageIndex = qObj.optInt("pageIndex", 0),
                                    text = qObj.optString("text", qObj.optString("quote", "")),
                                    note = qObj.optString("note", ""),
                                    color = QuoteColor.entries.firstOrNull { it.name == qObj.optString("color") } ?: QuoteColor.YELLOW,
                                    createdAt = qObj.optLong("createdAt", 0L)
                                )
                            )
                        }
                    }
                    add(
                        BookItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            uriString = obj.getString("uriString"),
                            format = BookFormat.entries.firstOrNull { it.name == obj.optString("format") } ?: BookFormat.UNKNOWN,
                            currentPage = obj.optInt("currentPage", 0).coerceAtLeast(0),
                            totalPages = obj.optInt("totalPages", 1).coerceAtLeast(1),
                            lastOpenedAt = obj.optLong("lastOpenedAt", 0L),
                            bookmarks = bookmarks,
                            quotes = quotes,
                            coverColorHex = obj.optLong("coverColorHex", 0xFF334155)
                        )
                    )
                }
            }.sortedByDescending { it.lastOpenedAt }
        }.getOrDefault(emptyList())
    }

    fun saveBooks(books: List<BookItem>) {
        val array = JSONArray()
        books.forEach { book ->
            val qArray = JSONArray()
            book.quotes.forEach { q ->
                qArray.put(
                    JSONObject().apply {
                        put("id", q.id)
                        put("pageIndex", q.pageIndex)
                        put("text", q.text)
                        put("note", q.note)
                        put("color", q.color.name)
                        put("createdAt", q.createdAt)
                    }
                )
            }
            val obj = JSONObject().apply {
                put("id", book.id)
                put("title", book.title)
                put("uriString", book.uriString)
                put("format", book.format.name)
                put("currentPage", book.currentPage)
                put("totalPages", book.totalPages)
                put("lastOpenedAt", book.lastOpenedAt)
                put("coverColorHex", book.coverColorHex)
                put("bookmarks", JSONArray(book.bookmarks.toList()))
                put("quotes", qArray)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_BOOKS, array.toString()).apply()
    }

    fun loadSettings(): ReaderSettings {
        val theme = ReaderThemeMode.entries.firstOrNull {
            it.name == prefs.getString(KEY_THEME, ReaderThemeMode.SEPIA.name)
        } ?: ReaderThemeMode.SEPIA
        val font = ReaderFontChoice.entries.firstOrNull {
            it.name == prefs.getString(KEY_FONT, ReaderFontChoice.SERIF.name)
        } ?: ReaderFontChoice.SERIF
        return ReaderSettings(
            themeMode = theme,
            fontChoice = font,
            fontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 18f).coerceIn(12f, 32f),
            lineHeightMultiplier = prefs.getFloat(KEY_LINE_HEIGHT, 1.6f).coerceIn(1.25f, 2.2f),
            warmthFilter = prefs.getFloat(KEY_WARMTH, 0f).coerceIn(0f, 0.6f),
            brightness = prefs.getFloat(KEY_BRIGHTNESS, 0.8f).coerceIn(0.15f, 1f),
            useCustomBrightness = prefs.getBoolean(KEY_USE_CUSTOM_BRIGHTNESS, false),
            ttsSpeed = prefs.getFloat(KEY_TTS_SPEED, 0.92f).coerceIn(0.75f, 1.6f),
            ttsPitch = prefs.getFloat(KEY_TTS_PITCH, 0.97f).coerceIn(0.85f, 1.15f),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        )
    }

    fun saveSettings(settings: ReaderSettings) {
        prefs.edit()
            .putString(KEY_THEME, settings.themeMode.name)
            .putString(KEY_FONT, settings.fontChoice.name)
            .putFloat(KEY_FONT_SIZE, settings.fontSizeSp.coerceIn(12f, 32f))
            .putFloat(KEY_LINE_HEIGHT, settings.lineHeightMultiplier.coerceIn(1.25f, 2.2f))
            .putFloat(KEY_WARMTH, settings.warmthFilter.coerceIn(0f, 0.6f))
            .putFloat(KEY_BRIGHTNESS, settings.brightness.coerceIn(0.15f, 1f))
            .putBoolean(KEY_USE_CUSTOM_BRIGHTNESS, settings.useCustomBrightness)
            .putFloat(KEY_TTS_SPEED, settings.ttsSpeed.coerceIn(0.75f, 1.6f))
            .putFloat(KEY_TTS_PITCH, settings.ttsPitch.coerceIn(0.85f, 1.15f))
            .putBoolean(KEY_KEEP_SCREEN_ON, settings.keepScreenOn)
            .apply()
    }

    companion object {
        private const val KEY_BOOKS = "books_json"
        private const val KEY_THEME = "reader_theme"
        private const val KEY_FONT = "reader_font"
        private const val KEY_FONT_SIZE = "reader_font_size"
        private const val KEY_LINE_HEIGHT = "reader_line_height"
        private const val KEY_WARMTH = "reader_warmth"
        private const val KEY_BRIGHTNESS = "reader_brightness"
        private const val KEY_USE_CUSTOM_BRIGHTNESS = "use_custom_brightness"
        private const val KEY_TTS_SPEED = "reader_tts_speed"
        private const val KEY_TTS_PITCH = "reader_tts_pitch"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    }
}
