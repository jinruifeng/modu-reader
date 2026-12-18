package com.ereader.app.data.model

import java.io.Serializable

/** 支持的图书格式。 */
enum class BookFormat(val ext: String) {
    TXT("txt"), EPUB("epub"), PDF("pdf"), CBZ("cbz"), MOBI("mobi"), AZW3("azw3"), UNKNOWN("");

    companion object {
        fun fromFileName(name: String): BookFormat {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { it.ext == ext } ?: UNKNOWN
        }

        fun fromMime(mime: String?): BookFormat = when (mime?.lowercase()) {
            "application/epub+zip" -> EPUB
            "text/plain", "application/txt" -> TXT
            "application/pdf" -> PDF
            "application/x-mobipocket-ebook", "application/vnd.amazon.ebook" -> MOBI
            "application/zip", "application/x-cbz", "image/vnd.comic-archive+zip" -> CBZ
            else -> UNKNOWN
        }
    }
}

enum class ChapterKind { TEXT, HTML, IMAGES }

/**
 * 一段带样式的文本区间，用于还原 EPUB 内嵌的彩色标题/强调。
 * [start]/[end] 为该区间在 [Chapter.text] 中的字符下标（[start] 含、[end] 不含）。
 * 只承载颜色/背景/加粗这类不改变换行位置的样式，分页测量仍用纯文本，避免错位。
 */
data class StyledSpan(
    val start: Int,
    val end: Int,
    val color: Int? = null,
    val background: Int? = null,
    val bold: Boolean = false,
    /** 标签块：带背景色的短标题，渲染为圆角色块（如「挑选机制」）。 */
    val isBlock: Boolean = false,

    // ===== 段落级样式（EPUB CSS 执行）=====
    // 仅「覆盖整个段落」的 span 携带这些字段；行内强调 span 全部为 null。
    // 字体族提示：serif(宋体) / sans(黑体) / mono / kaiti(楷体，映射为 serif)。
    val fontFamilyHint: String? = null,
    val italic: Boolean = false,
    /** text-align: justify / center / left / right。 */
    val textAlign: String? = null,
    /** text-indent 的 em 倍数（如 2em=2f，0=0f）。null 表示不覆盖。 */
    val textIndentEm: Float? = null,
    /** 是否为整个段落的样式声明（用于分页/渲染快速识别段落样式）。 */
    val isParagraphStyle: Boolean = false
) : Serializable {
    fun intersects(rangeStart: Int, rangeEnd: Int): Boolean =
        start < rangeEnd && end > rangeStart
}

/**
 * 章节/页的统一表示。文字书一章一条；PDF/CBZ 以页为单位，pages 为图片路径。
 */
data class Chapter(
    val index: Int,
    val title: String,
    val kind: ChapterKind = ChapterKind.TEXT,
    val text: String = "",
    val html: String = "",
    val pages: List<String> = emptyList(),
    val charOffset: Int = 0,
    /** 富文本样式区间（相对 text）。EPUB 解析产生，TXT 等其他格式为空。 */
    val styledSpans: List<StyledSpan> = emptyList(),
    /**
     * 章首装饰图（定制 EPUB 的 topimg，如《深海余烬》每章的六边形 logo）本地路径。
     * 这类图是章标题的点缀，应显示在扉页标题上方的小尺寸位置，绝不能当正文插图满页独占。
     */
    val decorImage: String? = null
) : Serializable

/** 解析结果（中间态，落盘缓存以加速二次打开；不入库）。 */
data class ParsedBook(
    val format: BookFormat,
    val title: String,
    val author: String = "",
    val chapters: List<Chapter> = emptyList(),
    val coverBytes: ByteArray? = null,
    val wordCount: Int = 0
) : Serializable
