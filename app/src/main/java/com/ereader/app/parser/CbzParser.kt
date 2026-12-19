package com.ereader.app.parser

import android.content.Context
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Chapter
import com.ereader.app.data.model.ChapterKind
import com.ereader.app.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/** CBZ：本质是「图片 + ZIP」，解压图片并按文件名排序，一页一章。 */
class CbzParser : BookParser {
    override val format = BookFormat.CBZ

    /** 文件名非法字符正则：逐页解压都会用到，提到类级只编译一次（上百页的漫画累计省数百次编译）。 */
    private val ILLEGAL_NAME_RE = Regex("[\\\\/:*?\"<>|]")

    override suspend fun parse(context: Context, uri: Uri): ParsedBook = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "cbz_${uri.toString().hashCode()}").apply { mkdirs() }
        val found = mutableListOf<Pair<String, String>>()
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法打开 CBZ 文件")
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && isImage(entry.name)) {
                    val simpleName = File(entry.name).name.replace(ILLEGAL_NAME_RE, "_")
                    val dest = File(dir, "${found.size.toString().padStart(5, '0')}_$simpleName")
                    FileOutputStream(dest).use { out -> zip.copyTo(out) }
                    found += entry.name to dest.absolutePath
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val pages = found.sortedBy { it.first.lowercase() }.map { it.second }
        require(pages.isNotEmpty()) { "CBZ 中没有可阅读的图片" }
        val chapters = pages.mapIndexed { i, path ->
            Chapter(i, "第 ${i + 1} 页", ChapterKind.IMAGES, pages = listOf(path))
        }
        ParsedBook(
            format = format,
            title = "",
            chapters = chapters,
            coverBytes = runCatching { File(pages.first()).readBytes() }.getOrNull(),
            wordCount = pages.size
        )
    }

    private fun isImage(name: String) =
        name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) ||
            name.endsWith(".png", true) || name.endsWith(".webp", true) ||
            name.endsWith(".gif", true) || name.endsWith(".bmp", true)
}
