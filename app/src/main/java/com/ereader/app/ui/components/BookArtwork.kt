package com.ereader.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.ereader.app.data.model.Book
import androidx.compose.foundation.Canvas

private val palettes = listOf(
    Color(0xFF8DA399) to Color(0xFFC9D6C3),
    Color(0xFFC9A27E) to Color(0xFFE6CDB0),
    Color(0xFF8C9BB5) to Color(0xFFC2CADB),
    Color(0xFFA88B9F) to Color(0xFFD9C3D2),
    Color(0xFF7FA0A8) to Color(0xFFBFD6DA),
    Color(0xFFB59A7E) to Color(0xFFE3D3BC)
)

/**
 * 主流阅读器风格书架卡片（按截图还原）：
 * 直角硬边封面（约 2:3 比例、无圆角无投影）+ 封面下方单行书名。
 * 封面占满列宽，书名单行省略，整体紧凑留白小。
 * 书名不加对勾图标、封面不加圆形阴影装饰（用户要求清爽）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookCard(book: Book, onClick: () -> Unit, onLongClick: () -> Unit) {
    val palette = remember(book.themeSeed) {
        // 用位掩码清符号位而非 abs()：abs(Int.MIN_VALUE) 仍为负，% size 会得到负索引崩溃。
        palettes[(book.themeSeed and 0x7FFFFFFF) % palettes.size]
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        // 封面：占满列宽，约 2:3 瘦长比例，直角硬边（实测截图无圆角无阴影）。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.66f)
        ) {
            if (!book.coverPath.isNullOrBlank()) {
                Image(
                    painter = rememberAsyncImagePainter(book.coverPath),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // 无封面：纯柔和渐变底色 + 居中书名，不加圆形装饰阴影。
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(brush = Brush.linearGradient(listOf(palette.first, palette.second)))
                }
                Text(
                    text = book.title,
                    color = Color.White,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 8.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // 书名在封面下方（主流阅读器样式）：单行省略、粗体、居中，无对勾图标。
        Text(
            text = book.title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // 阅读进度（主流阅读器样式）：书名下方一行浅灰小字「已读 xx%」，保留一位小数。
        Spacer(Modifier.height(2.dp))
        Text(
            text = formatReadProgress(book.progress),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            fontSize = 11.sp,
            lineHeight = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 书架进度文案：已读0% / 已读0.1% / 已读62.8%，整数不带小数。 */
fun formatReadProgress(progress: Float): String {
    val pct = (progress * 100f).coerceIn(0f, 100f)
    val tenths = kotlin.math.round(pct * 10f).toInt()
    val intPart = tenths / 10
    val decPart = tenths % 10
    return if (decPart == 0) "已读${intPart}%" else "已读${intPart}.${decPart}%"
}
