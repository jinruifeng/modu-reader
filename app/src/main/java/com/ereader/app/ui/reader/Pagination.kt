package com.ereader.app.ui.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import java.io.Serializable

/**
 * 把 EPUB CSS 提取的字体族提示映射到 Compose 内置字体族。
 * serif/kaiti→Serif（宋体/楷体在 Android 上映射为衬线体），sans→SansSerif（黑体），mono→Monospace。
 * 分页测量与渲染都调用本函数，保证换行点严格一致。null 表示未声明，调用方用全局字体。
 */
fun epubFontFamily(hint: String?): FontFamily? = when (hint) {
    "sans" -> FontFamily.SansSerif
    "mono" -> FontFamily.Monospace
    "serif", "kaiti" -> FontFamily.Serif
    else -> null
}

/** sp 数值构造 TextUnit（不依赖扩展函数，避免 import 冲突）。 */
fun spUnit(value: Float): TextUnit = TextUnit(value, TextUnitType.Sp)

/**
 * 鲜艳色判定：区分「语义标题色」（深绿/紫罗兰/橙红等）与正文中性黑白灰。
 * 近黑/近白/灰不还原为字色，避免散落中性色 span 造成的字体/字色突变。
 * 分页层（字体归一）与渲染层（字色上色）共用同一判定，规则严格对称。
 */
fun isVividTextColor(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    // 【浅字看不清修复】原书正文若为浅色（如浅黄 #E8DCB0），旧规则 mx-mn≥30 且 mn≤210
    // 会把它误判成「语义标题色」上屏，护眼浅底上几乎不可见。深绿/紫/橙红标题亮度都较低，
    // 这里增加亮度上限：过亮的颜色视为浅色正文/高亮，不作为标题色上屏，回退到主题字色
    // （护眼主题深墨、夜间主题浅灰，均可读）。夜读浅字本就可靠 onBg 呈现，不受影响。
    val luminance = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    // 【浅字看不清根治·按对比度判定】绝对亮度阈值（0.66）不可靠：原书正文浅黄绿
    // （截图实测 #C0C050 一档，亮度≈0.62）恰好低于阈值漏网，被当"语义标题色"上屏，
    // 落到米黄护眼底(#F0ECE1)上对比度仅≈1.4，整段正文几乎消失。
    // 改为按"与浅色护眼背景的对比度"判定：语义标题色（深绿/紫/橙红）对比度 ≥1.9，
    // 浅色正文 ≈1.3。以固定浅底基准计算，与当前主题无关地拦下所有"浅底浅字"。
    val bgLum = 0.925f // 护眼浅底 #F0ECE1 的相对亮度
    val contrast = (bgLum + 0.05f) / (luminance + 0.05f)
    // 实测对比度：浅黄绿正文≈1.3；语义标题色 深绿2.11/橙红1.92/深橄榄1.90/宝蓝2.08/紫3.79。
    // 阈值取 1.6：稳稳拦下浅底浅字，完整保留所有语义标题色（均≥1.9）。
    return mx - mn >= 30 && mx >= 70 && mn <= 210 && luminance <= 0.66f && contrast >= 1.6f
}

/**
 * 上屏文字色的最终对比度保护：若给定颜色与当前背景对比度不足（浅字浅底），
 * 自动加深到可读色，保留原色相但压低亮度，直到对比度 >= 2.6。
 * 用于兜底所有上色路径（标题色/章主色兜底/行内色），彻底杜绝"背景色和字体色相近看不清"。
 * @param argb 待上屏颜色；@param bgColor 当前页面背景色；返回校正后的颜色。
 */
fun ensureReadableTextColor(argb: Int, bgColor: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color {
    val fg = androidx.compose.ui.graphics.Color(argb)
    fun lum(c: androidx.compose.ui.graphics.Color) =
        0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
    val lBg = lum(bgColor)
    val lFg = lum(fg)
    val hi = maxOf(lBg, lFg); val lo = minOf(lBg, lFg)
    val contrast = (hi + 0.05f) / (lo + 0.05f)
    // 【黄绿正文看不清根治·阈值对齐目标】旧阈值 1.6 与加深目标 3.0 不一致：对比度落在
    // 1.6~3.0 的颜色（实测《万历十五年》黄绿正文 ≈1.89）被原样返回、从不加深，
    // 护眼米底(#F0ECE1)上发虚看不清。阈值抬到 3.0（大字可读线），让所有未达标彩色
    // 按比例压暗到 3.0：黄绿正文→深橄榄、深绿/橙红标题→更沉稳的同色相，兼顾清晰与
    // 主流阅读器「深字大字」观感。加深只压亮度、保留色相，标题层次不丢。标签块(isBlock)不走此函数。
    if (contrast >= 3.0f) return fg
    // 背景为浅色（护眼主题）：把字色按比例压暗；背景为深色（夜间主题）：把字色提亮。
    return if (lBg > 0.5f) {
        // 目标字色亮度：使对比度达到 ≈3.0。
        val targetLum = ((lBg + 0.05f) / 3.0f - 0.05f).coerceIn(0f, 0.35f)
        val scale = if (lFg > 0.001f) targetLum / lFg else 0f
        androidx.compose.ui.graphics.Color(
            red = (fg.red * scale).coerceIn(0f, 1f),
            green = (fg.green * scale).coerceIn(0f, 1f),
            blue = (fg.blue * scale).coerceIn(0f, 1f),
            alpha = fg.alpha
        )
    } else {
        val targetLum = (3.0f * (lBg + 0.05f) - 0.05f).coerceIn(0.65f, 0.95f)
        val scale = targetLum / lFg.coerceAtLeast(0.001f)
        androidx.compose.ui.graphics.Color(
            red = (fg.red * scale).coerceIn(0f, 1f),
            green = (fg.green * scale).coerceIn(0f, 1f),
            blue = (fg.blue * scale).coerceIn(0f, 1f),
            alpha = fg.alpha
        )
    }
}

/**
 * 分页引擎：用 Compose 的 TextMeasurer 按「屏幕宽度 + 字号 + 行距」把正文精确切成固定页。
 * 保留三类信息供渲染使用：段落来源下标（搜索高亮）、段内字符区间（命中定位）、段落首行标记（缩进）。
 */

/** 分页输入：标题、文字段落、插图。
 *  [isFullPage] 为 true 的插图独占整页、满屏显示（主流阅读器风格的大图）；false 为行内小图。 */
sealed class SourceBlock {
    /**
     * [decorImage] 为章首装饰图（如EPUB 的六边形 logo），随标题一起显示在扉页顶部。
     * [isEpub] 为 true 时按原书居中样式渲染标题，false（TXT）用玫红标签智能排版样式。
     */
    data class Title(val text: String, val decorImage: String? = null, val isEpub: Boolean = false) : SourceBlock()
    data class Text(val text: String, val paragraphIndex: Int) : SourceBlock()
    /**
     * [isFullPage] 为 true 时强制独占整页（PDF/CBZ 扫描页，每页即一图）。
     * [aspectRatio] 为图片宽/高比；>0 时启用「自动大小判断」：按页宽等比缩放后的高度
     * 达到内容区一半以上视为大图（独占整页），否则视为小图（行内排版，可与标题同页）。
     * 这样 EPUB 章标题下的小插图与标题排在同一页，大插图才独占整页。
     */
    data class Image(
        val path: String,
        val isFullPage: Boolean = false,
        val aspectRatio: Float = 0f
    ) : SourceBlock()
}

/** 已测量的一行文字。charStart/charEnd 为段内字符区间，供搜索高亮精确定位。
 *  [fontFamilyHint]/[textAlign] 为 EPUB CSS 提取的段落样式，渲染层据此还原原书排版。 */
data class LaidLine(
    val text: String,
    val paragraphIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val indentFirst: Boolean,
    val endsParagraph: Boolean,
    /** EPUB 段落字体族提示（serif/sans/kaiti/mono），null=用全局字体。 */
    val fontFamilyHint: String? = null,
    /** EPUB 段落对齐（justify/center/left/right），null=用全局对齐。 */
    val textAlign: String? = null,
    /** EPUB 段落首行缩进 em 倍数，null=用全局缩进设置。 */
    val textIndentEm: Float? = null,
    /**
     * 【两端对齐】该行需额外增加的字符间距（sp）。中文等宽字体下，
     * 一行若比满行少一个字，右侧会空一格；Compose 的 TextAlign.Justify
     * 对单行（被视为末行）不拉伸，故这里在分页测量时算出补偿字距，
     * 渲染时叠加到 letterSpacing，实现正文右边缘严格对齐（主流阅读器效果）。
     * 段末行/居中标题为 0，不做拉伸。
     */
    val justifyExtraSp: Float = 0f
) : Serializable

/** 页内渲染单元。 */
sealed class PageBlock : Serializable {
    /** [decorImage] 为章首装饰图，渲染在扉页标题上方（小尺寸居中，不满页）。[isEpub] 决定标题渲染样式。 */
    data class Title(val text: String, val decorImage: String? = null, val isEpub: Boolean = false) : PageBlock()
    data class Line(val line: LaidLine) : PageBlock()
    /** [isFullPage] 为 true 时该插图独占整页，按原图比例完整显示（大图不再被压进小框）。 */
    data class Image(val path: String, val heightPx: Int, val isFullPage: Boolean = false) : PageBlock()
}

/**
 * 一页内容，以及它所属的章节元信息。
 * 全书连续分页后，每一页都携带自己来自哪一章，渲染页眉、搜索高亮、书签定位都据此取，
 * 这样 Pager 只需按「全书页序号」翻页，跨章自然过渡，不再有"章末点一下跳章"的割裂感。
 */
data class BookPage(
    val blocks: List<PageBlock>,
    /** 本页所属章节下标。 */
    val chapterIndex: Int = 0,
    /** 本页所属章节标题（页眉直接取用，与章切换解耦）。 */
    val chapterTitle: String = "",
    /** 该章段落原文起始偏移，供搜索高亮把段内坐标换算成章内全局坐标。 */
    val paragraphStarts: List<Int> = emptyList(),
    /** 该章富文本样式区间（章内全局坐标）。 */
    val styledSpans: List<com.ereader.app.data.model.StyledSpan> = emptyList()
) : Serializable

object Paginator {
    /**
     * 单章独立分页：一章排完即 flush，章首另起新页、章内页尽量铺满、
     * 只有该章最后一页才可能留白（内容不足一整页时）。这是主流阅读器的标准模型。
     *
     * @param style 正文样式，必须包含 textIndent（首行缩进），测量与渲染共用同一份。
     * @param contentWidthPx 正文可用宽度（像素）
     * @param contentHeightPx 正文可用高度（像素）
     * @param lineHeightPx 单行高度（像素），与 style.lineHeight 一致
     * @param titleHeightPx 章节标题扉页高度
     * @param imageHeightPx 行内小插图高度
     * @param paragraphGapPx 段落间距（像素）
     */
    fun paginate(
        sources: List<SourceBlock>,
        measurer: TextMeasurer,
        style: TextStyle,
        contentWidthPx: Int,
        contentHeightPx: Int,
        lineHeightPx: Float,
        titleHeightPx: Float,
        imageHeightPx: Float,
        paragraphGapPx: Float,
        chapterIndex: Int = 0,
        chapterTitle: String = "",
        paragraphStarts: List<Int> = emptyList(),
        styledSpans: List<com.ereader.app.data.model.StyledSpan> = emptyList(),
        /** 全局字体族——EPUB 段落样式可覆盖它（serif 宋体 / sans 黑体 / kaiti 楷体）。 */
        baseFontFamily: androidx.compose.ui.text.font.FontFamily? = null,
        /** 全局首行缩进 sp——EPUB text-indent:2em 会覆盖它。 */
        baseIndentSp: Float = 0f
    ): List<BookPage> {
        val pages = mutableListOf<BookPage>()
        val current = mutableListOf<PageBlock>()
        var usedPx = 0f

        // 【字体一致性】本章「主字体」= 出现最多的段落字体提示。原书偶尔把个别短句
        // （如「请勿商业传播！」里的「传播」）拆成带特殊字体（宋体 serif）的独立 span，
        // 夹在黑体正文里形成突兀的字体碎片。主字体用于识别并归队这类少数派短段落。
        val dominantFont = styledSpans.asSequence()
            .filter { it.isParagraphStyle && it.fontFamilyHint != null }
            .groupingBy { it.fontFamilyHint }.eachCount()
            .maxByOrNull { it.value }?.key

        fun flush() {
            if (current.isNotEmpty()) {
                pages += BookPage(
                    blocks = current.toList(),
                    chapterIndex = chapterIndex,
                    chapterTitle = chapterTitle,
                    paragraphStarts = paragraphStarts,
                    styledSpans = styledSpans
                )
                current.clear()
                usedPx = 0f
            }
        }

        fun ensureRoom(need: Float) {
            if (current.isNotEmpty() && usedPx + need > contentHeightPx) flush()
        }

        sources.forEach { src ->
            when (src) {
                is SourceBlock.Title -> {
                    if (src.text.isBlank()) return@forEach
                    // 章标题扉页：始终放在新页顶部（当前页已有内容则换页）。
                    // 装饰图随标题同块透传，与标题共用预留高度，不额外占页。
                    ensureRoom(titleHeightPx)
                    current += PageBlock.Title(src.text, src.decorImage, src.isEpub)
                    usedPx += titleHeightPx
                }
                is SourceBlock.Image -> {
                    // 判定是否「大图需独占整页」：
                    //  1) isFullPage 强制（PDF/CBZ 扫描页）→ 一定独占；
                    //  2) EPUB 插图按原图宽高比估算按页宽铺满时的高度 scaledH，
                    //     若 scaledH 达到内容区一半及以上（占大半页或一页）→ 独占整页；
                    //     否则是小插图 → 行内排版，与章标题/正文同页，不再无谓独占。
                    val scaledH = if (src.aspectRatio > 0f) contentWidthPx / src.aspectRatio else Float.MAX_VALUE
                    val treatAsFull = src.isFullPage || scaledH >= contentHeightPx * 0.5f
                    if (treatAsFull) {
                        // 大图独占整页：清掉当前页 → 单独成页 → 再 flush，满屏显示。
                        flush()
                        current += PageBlock.Image(src.path, contentHeightPx.toInt(), isFullPage = true)
                        usedPx = contentHeightPx.toFloat() + 1f // 触发随后的 flush
                        flush()
                    } else {
                        // 行内小图：按原图比例铺满页宽后的真实高度参与排版，放不下才换页。
                        // 高度必须与渲染层 heightIn(max = block.heightPx) 完全一致——渲染时图片
                        // 按页宽 Fit 缩放后的高度恰为 scaledH，故这里直接用 scaledH，不用
                        // imageHeightPx 截断（否则图被压小、两侧留白、分页/渲染错位）。
                        val h = if (scaledH > 0f && scaledH != Float.MAX_VALUE) {
                            scaledH.coerceAtMost(contentHeightPx * 0.6f)
                        } else {
                            imageHeightPx.coerceAtMost(contentHeightPx * 0.6f)
                        }
                        if (usedPx + h > contentHeightPx && current.isNotEmpty()) flush()
                        current += PageBlock.Image(src.path, h.toInt(), isFullPage = false)
                        usedPx += h + paragraphGapPx
                    }
                }
                is SourceBlock.Text -> {
                    if (src.text.isEmpty()) return@forEach
                    // 找该段落在原文中的起点，取覆盖它的段落样式 span（EPUB CSS 执行结果）。
                    val paraGlobalStart = paragraphStarts.getOrNull(src.paragraphIndex)
                    val paraStyle = if (paraGlobalStart != null) {
                        styledSpans.firstOrNull {
                            it.isParagraphStyle && it.start <= paraGlobalStart && it.end > paraGlobalStart
                        }
                    } else null

                    // 字体族：EPUB 段落样式覆盖全局（宋体=serif / 黑体=sans / 楷体≈serif / 等宽=mono）。
                    // 【字体突变修复】原书常把个别短句（如「请勿商业传播！」里的「传播」）拆成带
                    // 特殊字体的独立 span，夹在正文里形成突兀的字体碎片。两种归队规则：
                    //  ① 中性色（黑白灰/非鲜艳）段落样式——渲染层本就不上色，其字体同属噪声，
                    //     跟随全局正文；鲜艳色标题（深绿/紫/橙红）字体照常保留，精排不受影响。
                    //  ② 极短段落（≤6字）且字体是本章少数派——归队到主字体（dominantFont），
                    //     避免「传播」宋体夹在黑体正文里。
                    val rawFontHint = paraStyle?.fontFamilyHint
                    val fontHint = when {
                        rawFontHint == null -> null
                        paraStyle.color != null && !isVividTextColor(paraStyle.color) -> null
                        dominantFont != null && rawFontHint != dominantFont && src.text.trim().length <= 6 ->
                            dominantFont
                        else -> rawFontHint
                    }
                    val resolvedFontFamily = epubFontFamily(fontHint)
                        ?: baseFontFamily ?: style.fontFamily

                    // 对齐：EPUB 段落覆盖（justify/center/left/right）。
                    // 【正文统一两端对齐】中文小说正文默认两端对齐；原书 CSS 里写 text-align:left
                    // 的正文段若照搬会导致行尾参差（用户截图所见宋体书右边缘不齐）。这里把
                    // justify/left/未声明 一律按两端对齐处理，仅 center/right（标题/落款/诗歌）
                    // 保留原书排版。测量侧与渲染侧 ReaderScreen 的 align 判定严格同源。
                    val paraAlign = when (paraStyle?.textAlign) {
                        "center" -> androidx.compose.ui.text.style.TextAlign.Center
                        "right" -> androidx.compose.ui.text.style.TextAlign.Right
                        else -> androidx.compose.ui.text.style.TextAlign.Justify
                    }
                    val effectiveAlign = paraAlign
                    // 居中/右对齐的标题行不做首行缩进：否则换行测量会因首行少一个缩进量而
                    // 与渲染不一致，且渲染侧视觉中心右移导致"标题不居中"。与渲染侧同规则。
                    val suppressIndent = effectiveAlign ==
                        androidx.compose.ui.text.style.TextAlign.Center ||
                        effectiveAlign == androidx.compose.ui.text.style.TextAlign.Right

                    // 首行缩进：EPUB text-indent:Nem → N * 字号；否则用全局 baseIndentSp。
                    // 【防掉字/防出屏】负缩进钳到 0（版权页"书名"不再掉"书"），超大缩进截到 3em
                    // （封面页整列不再右移出屏）。与渲染侧同规则，换行点严格一致。
                    // 【顶格修复】多数网络小说 EPUB 的 CSS 写死 text-indent:0（正文靠两个全角空格
                    // 手动缩进，而解析器会 trim 掉段首空格），旧逻辑把 em=0 当"已显式设置"→
                    // 缩进 0，覆盖了全局 2 字符设置导致整段顶格。这里 em<=0 视为"无有效缩进"，
                    // 回退到全局 baseIndentSp（首行空两格）；仅 em>0 的显式正缩进才覆盖。
                    val indentSp = if (suppressIndent) {
                        0f
                    } else paraStyle?.textIndentEm?.let { em ->
                        if (em > 0f) (em.coerceIn(0f, 3f) * style.fontSize.value).toFloat()
                        else baseIndentSp
                    } ?: baseIndentSp

                    // 【两端对齐】测量时用 Left 而非 Justify：Compose 的 Justify 会把测量布局里
                    // 的非末行 glyph 拉伸到满宽（getLineWidth 变成 contentWidth），拿不到自然宽度；
                    // 而换行点（getLineStart/getLineEnd）与对齐方式无关，故改用 Left 后换行点不变，
                    // 却能得到每行自然宽度，据此算出补偿字距交由渲染层叠加。
                    // 仅对需要两端对齐的段落（effectiveAlign==Justify）改 Left；EPUB 显式居中/
                    // 右对齐段落保持原对齐测量，避免破坏原书排版。
                    val measureAlign = if (effectiveAlign == androidx.compose.ui.text.style.TextAlign.Justify)
                        androidx.compose.ui.text.style.TextAlign.Left else effectiveAlign
                    val paraStyleText = style.copy(
                        fontFamily = resolvedFontFamily,
                        textAlign = measureAlign,
                        textIndent = androidx.compose.ui.text.style.TextIndent(
                            firstLine = spUnit(indentSp)
                        )
                    )

                    val layout = measurer.measure(
                        text = AnnotatedString(src.text),
                        style = paraStyleText,
                        constraints = Constraints(maxWidth = contentWidthPx)
                    )
                    // px/sp 换算：lineHeightPx 与 style.lineHeight(sp) 同源，比值即每 sp 的像素数。
                    val pxPerSp = if (style.lineHeight.isSp && style.lineHeight.value > 0f)
                        lineHeightPx / style.lineHeight.value else 1f
                    val indentPx = indentSp * pxPerSp
                    val count = layout.lineCount
                    for (i in 0 until count) {
                        val s = layout.getLineStart(i)
                        val e = layout.getLineEnd(i)
                        val lineText = src.text.substring(s, e).trimEnd('\n', '\r')
                        if (lineText.isEmpty()) continue
                        // 【两端对齐·末字边缘闭环根治】目标：右边缘严格对齐 + 末字绝不被裁，同时成立。
                        //
                        // ===== 上一版"整齐了却仍差一截"的真正根因 =====
                        // 判据选错了：用 getLineRight(0)-getLineLeft(0) 量"整行 advance 宽度"。
                        // 但 Compose 的 letterSpacing 加在【每个字符后面，含末字符】——末字符后那段
                        // spacing 视觉上不可见，却被 getLineRight 计入宽度。于是闭环收敛到
                        // "整行宽度=可用宽度" 时，末字【视觉墨迹右边缘】其实还差 1~2 个字符间距
                        // （2~4px），表现就是"字完整、右边空一截、看着仍不齐"。
                        //
                        // ===== 本版根治 =====
                        // 判据改为 getBoundingBox(lastChar).right：直接测【末字符真实右边缘】，
                        // 与 letterSpacing 的末字符空白无关。迭代收紧/放大该值到"可用右边界 - 0.6px"，
                        // 0.6px 仅防字形取整越界（渲染侧 TextOverflow.Visible + softWrap=false 兜底，
                        // 任何微差都不裁字），视觉上与顶到边界无异。间隙数用 N-1（末字前才有间隙）。
                        // 【省电/秒开·头号优化】两端对齐补偿字距：末字墨迹右缘直接取自主 layout。
                        // 主 layout 已在上方用 Left 对齐测过整段（见 measureAlign），它每一行的
                        // getBoundingBox(末字).right 与旧代码「对每行再单独 measure 一次」得到的
                        // 视觉右缘在数学上完全相等——同一文字/字体/字号/letterSpacing，段内行
                        // 起点 x=0、首行起点 x=indent，减去 getLineLeft(i) 后都是「从文字起点到
                        // 末字墨迹右缘」的同一坐标系，判据逐像素一致，排版观感零变化。
                        // 收益：全书数十万行，每行省掉 1 次（旧实现还需迭代 1~2 次）
                        // TextMeasurer.measure——这是首次打开 CPU 满载、发热耗电的头号元凶，现归零。
                        val justifyExtraSp = if (effectiveAlign == androidx.compose.ui.text.style.TextAlign.Justify && i < count - 1) {
                            val availableW = (if (i == 0) contentWidthPx.toFloat() - indentPx else contentWidthPx.toFloat())
                            val gaps = (lineText.length - 1).coerceAtLeast(1)
                            // ===== 【根治·对齐判据】用「留白字数」而非「字距 em」判断该不该拉满 =====
                            // 上一版用固定字距上限 0.12em，只要补偿超过它就整行放弃对齐——这误伤了
                            // 正常断行行：满行只少 1~2 字（下一字是标点放不下）时所需补偿常达
                            // 0.18~0.24em > 0.12em，被误判"短行"放弃，右端就短一截（实测段首行、
                            // 含标点行右端比满行短约 2 字，正是用户所见"还是没对齐"）。
                            // 正确判据：看这一行【留白相当于几个字】。满行少 1~2 字是断行常态，必须
                            // 拉满以严格对齐右端；只有留白 > 约 2.8 字的真·短行（段末孤行/半行）才
                            // 放弃，避免字距爆炸。一个全角字像素宽 = 字号(sp) × 每 sp 像素。
                            val charWpx = style.fontSize.value * pxPerSp
                            // 字距增量硬上限 0.35em：真正防稀疏靠的是上面的「留白 > 2.8 字即放弃」，
                            // 半行已被判据拦下不会走到这里；此上限只需容纳正常满行的补偿即可，
                            // 设太低会让满行也拉不满（右端差一点），故放宽到字宽 1/3 略多。
                            val maxExtraSp = style.fontSize.value * 0.35f
                            // 视觉末字右边缘目标：距可用右边界 0.6px（防取整裁字，视觉上等同贴边）。
                            val targetVisualRight = availableW - 0.6f
                            // getBoundingBox 参数是【字符 offset】（非行号，见 Compose 源码
                            // TextLayoutResult.getBoundingBox(offset)），返回该字符墨迹右缘的
                            // 全局 x。第 i 行末字符 offset = s + lineText.length - 1。
                            // 减去该行文字起点 x（首行有 textIndent=indentPx、段内行 Left 对齐
                            // 为 0），即「从文字起点到末字墨迹右缘」的宽度——与旧实现「对无缩进
                            // 单行 lineText 单独 measure」得到的同一物理量逐像素等价，判据不变。
                            // 不依赖 getLineLeft（其首行是否含缩进因版本而异），显式扣缩进最稳。
                            val lastCharOffset = s + lineText.length - 1
                            val lineStartX = if (i == 0) indentPx else 0f
                            val naturalW = if (layout.lineCount > 0 && lastCharOffset in s until e) {
                                layout.getBoundingBox(lastCharOffset).right - lineStartX
                            } else 0f
                            val need = targetVisualRight - naturalW
                            // letterSpacing 对末字墨迹右缘严格线性：每单位间隙末字右移 gaps px，
                            // 故一次解出 extra 即可；旧实现的 repeat 迭代测量系多余开销，已移除。
                            if (need <= 0.8f) {
                                0f
                            } else {
                                val idealSp = need / gaps / pxPerSp
                                // 【根治·放弃判据】按留白字数决定，不再按字距 em 决定：
                                //  · 留白 ≤ 2.6 字：这是断行常态（满行只差 1~2 字），按需拉满，
                                //    字距增量被 maxExtraSp 封顶，既对齐又不爆炸。
                                //  · 留白 > 2.6 字：真·短行（段末孤行/半行），放弃两端对齐，
                                //    保持左对齐自然留白，宁可右端不齐也不要稀疏的大字距。
                                if (need > charWpx * 2.6f) 0f else idealSp.coerceIn(0f, maxExtraSp)
                            }
                        } else 0f
                        // 【孤行控制 widow control】段落末行只剩 1~2 个字（如「影。」）时，
                        // 标准中文排版不允许它单独落到下一页顶部——那既难看又浪费整行。
                        // 分页器此前用统一 ensureRoom 判断：正文区只差几像素不足一个行高，
                        // 就把孤字推走，而该行文字本身只占行高的一部分（行距留白还在），
                        // 挤入当前页不会裁字。这里对「段末孤字行」放宽上限半个行高：
                        // 既能容纳「差一点点」的孤字，又不会让文字溢出正文区。
                        // 仅对段末孤字生效，正常行仍走严格 ensureRoom，满页排版不受影响。
                        val isWidowTail = (i == count - 1) && lineText.trim().length <= 2
                        if (isWidowTail && current.isNotEmpty()) {
                            if (usedPx + lineHeightPx > contentHeightPx + lineHeightPx * 0.5f) flush()
                        } else {
                            ensureRoom(lineHeightPx)
                        }
                        current += PageBlock.Line(
                            LaidLine(
                                text = lineText,
                                paragraphIndex = src.paragraphIndex,
                                charStart = s,
                                charEnd = e,
                                indentFirst = (i == 0),
                                endsParagraph = (i == count - 1),
                                fontFamilyHint = fontHint,
                                textAlign = paraStyle?.textAlign,
                                textIndentEm = paraStyle?.textIndentEm,
                                justifyExtraSp = justifyExtraSp
                            )
                        )
                        usedPx += lineHeightPx
                    }
                    usedPx += paragraphGapPx
                }
            }
        }
        flush()
        return pages.ifEmpty { listOf(BookPage(emptyList(), chapterIndex, chapterTitle, paragraphStarts, styledSpans)) }
    }
}
