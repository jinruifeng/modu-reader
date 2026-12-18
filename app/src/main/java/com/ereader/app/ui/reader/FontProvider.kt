package com.ereader.app.ui.reader

import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ereader.app.data.model.ReaderFont
import com.ereader.app.data.model.ReadingSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** 字体资源的导入与 FontFamily 构建，供阅读页与设置页共用。 */
object FontProvider {

    private fun fontsDir(context: Context): File =
        File(context.filesDir, "fonts").apply { if (!exists()) mkdirs() }

    /** 导入外部 TTF/OTF 字体到应用内部，返回持久化用的文件名。 */
    suspend fun importFont(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val name = queryName(context, uri)
                ?.takeIf { it.endsWith(".ttf", true) || it.endsWith(".otf", true) }
                ?: throw IllegalArgumentException("请选择 TTF 或 OTF 字体文件")
            val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val dest = File(fontsDir(context), "${System.currentTimeMillis()}_$safe")
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "无法读取字体文件" }
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            require(dest.length() > 0) { "字体文件为空" }
            dest.name
        }
    }

    fun customFontFiles(context: Context): List<File> =
        fontsDir(context).listFiles { f -> f.isFile && (f.name.endsWith(".ttf", true) || f.name.endsWith(".otf", true)) }
            ?.toList().orEmpty().sortedByDescending { it.lastModified() }

    fun deleteFont(context: Context, fileName: String) {
        runCatching { File(fontsDir(context), fileName).delete() }
    }

    /** 根据设置构建正文 FontFamily。CUSTOM 文件缺失时安全回退到系统默认。 */
    fun fontFamily(context: Context, s: ReadingSettings): FontFamily = when (s.font) {
        ReaderFont.SYSTEM -> FontFamily.Default
        ReaderFont.SERIF -> FontFamily.Serif
        ReaderFont.SANS -> FontFamily.SansSerif
        ReaderFont.MONO -> FontFamily.Monospace
        ReaderFont.CUSTOM -> {
            val name = s.customFontName
            if (name.isNotBlank()) {
                val file = File(fontsDir(context), name)
                if (file.exists()) FontFamily(Font(file)) else FontFamily.Default
            } else FontFamily.Default
        }
    }

    fun fontWeight(s: ReadingSettings): FontWeight = when (s.fontWeight) {
        in 0..299 -> FontWeight.Light
        in 300..449 -> FontWeight.Normal
        in 450..649 -> FontWeight.Medium
        in 650..749 -> FontWeight.Bold
        else -> FontWeight.ExtraBold
    }

    private fun queryName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else uri.lastPathSegment }
            ?: uri.lastPathSegment
    }
}
