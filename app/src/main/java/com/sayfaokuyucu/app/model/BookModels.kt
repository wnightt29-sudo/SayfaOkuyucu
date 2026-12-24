package com.sayfaokuyucu.app.model

enum class BookFormat(val label: String, val badgeHex: Long) {
    EPUB("EPUB", 0xFF4F46E5),
    PDF("PDF", 0xFFDC2626),
    DOCX("DOCX", 0xFF2563EB),
    TXT("TXT", 0xFF059669),
    UNKNOWN("DOSYA", 0xFF64748B)
}

enum class ReaderThemeMode(val label: String) {
    DAY("Gündüz"),
    SEPIA("Sepya"),
    NIGHT("Gece")
}

enum class ReaderFontChoice(val label: String) {
    SERIF("Kitap (Serif)"),
    SANS("Modern (Sans)"),
    MONO("Daktilo (Mono)")
}

enum class HighlightColor(val label: String, val hex: Long) {
    YELLOW("Sarı", 0x88FDE047),
    GREEN("Yeşil", 0x8086EFAC),
    PINK("Pembe", 0x80F9A8D4)
}

data class BookHighlight(
    val id: String,
    val pageIndex: Int,
    val quote: String,
    val note: String = "",
    val color: HighlightColor = HighlightColor.YELLOW,
    val createdAt: Long = System.currentTimeMillis()
)

data class BookItem(
    val id: String,
    val title: String,
    val uriString: String,
    val format: BookFormat,
    val currentPage: Int = 0,
    val totalPages: Int = 1,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val bookmarks: Set<Int> = emptySet(),
    val highlights: List<BookHighlight> = emptyList(),
    val coverColorHex: Long = 0xFF334155
) {
    val progressFraction: Float
        get() = if (totalPages <= 1) 1f else (currentPage.toFloat() / (totalPages - 1).toFloat()).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = (progressFraction * 100).toInt()
}

data class ReaderSettings(
    val themeMode: ReaderThemeMode = ReaderThemeMode.SEPIA,
    val fontChoice: ReaderFontChoice = ReaderFontChoice.SERIF,
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.6f,
    val warmthFilter: Float = 0f,       // 0f..0.6f mavi ışık filtresi
    val brightness: Float = 1f,         // 0.2f..1f ekran parlaklığı
    val ttsSpeed: Float = 1f,           // 0.75f..1.75f sesli okuma hızı
    val keepScreenOn: Boolean = true
)
