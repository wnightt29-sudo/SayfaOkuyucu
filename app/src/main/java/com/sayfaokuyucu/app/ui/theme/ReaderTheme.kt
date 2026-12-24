package com.sayfaokuyucu.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.sayfaokuyucu.app.model.ReaderThemeMode

data class ReaderPalette(
    val background: Color,
    val pageSurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val border: Color,
    val isDark: Boolean
)

fun paletteFor(mode: ReaderThemeMode): ReaderPalette = when (mode) {
    ReaderThemeMode.DAY -> ReaderPalette(
        background = Color(0xFFF1F5F9),
        pageSurface = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF64748B),
        accent = Color(0xFF4F46E5),
        border = Color(0xFFE2E8F0),
        isDark = false
    )
    ReaderThemeMode.SEPIA -> ReaderPalette(
        background = Color(0xFFEAE0CF),
        pageSurface = Color(0xFFF8F1E3),
        textPrimary = Color(0xFF3E2C1C),
        textSecondary = Color(0xFF7C634A),
        accent = Color(0xFF9A5B25),
        border = Color(0xFFDCCBB1),
        isDark = false
    )
    ReaderThemeMode.NIGHT -> ReaderPalette(
        background = Color(0xFF0B1120),
        pageSurface = Color(0xFF151E31),
        textPrimary = Color(0xFFE2E8F0),
        textSecondary = Color(0xFF94A3B8),
        accent = Color(0xFF818CF8),
        border = Color(0xFF26334A),
        isDark = true
    )
}
