package com.ereader.app.parser

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Chapter
import com.ereader.app.data.model.ChapterKind
import com.ereader.app.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** PDF：按页建模，页面在阅读时通过 PdfRendererHelper 按需渲染。 */
class PdfParser : BookParser {
    override val format = BookFormat.PDF

    override suspend fun parse(context: Context, uri: Uri): ParsedBook = withContext(Dispatchers.IO) {
        val count = context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                renderer.pageCount
            } finally {
                renderer.close()
            }
        } ?: throw IllegalStateException("无法打开 PDF 文件")

        val chapters = (0 until count).map { i ->
            Chapter(i, "第 ${i + 1} 页", ChapterKind.IMAGES)
        }
        val coverBytes = if (count > 0) {
            runCatching { File(PdfRendererHelper.ensurePage(context, uri, 0)).readBytes() }.getOrNull()
        } else null

        ParsedBook(format = format, title = "", chapters = chapters, coverBytes = coverBytes, wordCount = count)
    }
}
