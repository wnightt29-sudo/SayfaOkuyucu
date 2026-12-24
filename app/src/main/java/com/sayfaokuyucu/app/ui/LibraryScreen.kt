package com.sayfaokuyucu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sayfaokuyucu.app.model.BookItem
import com.sayfaokuyucu.app.model.ReaderThemeMode
import com.sayfaokuyucu.app.ui.theme.paletteFor

@Composable
fun LibraryScreen(
    books: List<BookItem>,
    themeMode: ReaderThemeMode,
    onCycleTheme: () -> Unit,
    onAddBookClick: () -> Unit,
    onOpenBook: (BookItem) -> Unit,
    onDeleteBook: (BookItem) -> Unit
) {
    val palette = paletteFor(themeMode)
    val lastRead = books.firstOrNull()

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
                IconButton(onClick = onCycleTheme) {
                    Icon(
                        imageVector = if (palette.isDark) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay,
                        contentDescription = "Tema Değiştir",
                        tint = palette.textPrimary
                    )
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
                        .clickable { onOpenBook(lastRead) },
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
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 96.dp),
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
                        Text(
                            text = "Kütüphaneniz henüz boş",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Sağ alttaki 'Kitap Ekle' butonuyla ilk dosyanızı seçin.",
                            fontSize = 14.sp,
                            color = palette.textSecondary
                        )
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
                                .clickable { onOpenBook(book) }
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
                                Text(
                                    text = book.format.label,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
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
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Sil",
                                    tint = palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
