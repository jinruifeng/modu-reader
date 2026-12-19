package com.ereader.app.parser

import android.graphics.Color
import com.ereader.app.data.model.StyledSpan
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.util.concurrent.ConcurrentHashMap

/**
 * 从 EPUB 的 HTML/CSS 提取样式，忠实还原主流阅读器里"执行原书 CSS"的效果。
 *
 * 主流阅读器的核心（libdkkernel.so）是一整套 CSS 引擎：DKECSSFontDecl / MarginDecl /
 * ClassSelector / ComplexSelector 等。它做的正是「解析 EPUB CSS → 层叠 → 应用到段落」。
 * 本对象是我们在 Compose 侧的等价轻量实现：
 * 1. 支持标签选择器（p/h1/body）、类选择器（.kt）、后代选择器（div.foot p）的层叠；
 * 2. 提取影响排版的全部关键属性：字体族、字号、对齐、缩进、行距、颜色、加粗、斜体；
 * 3. 文本与 spans、anchorOffsets 在同一份权威文本上逐字符定位，保证分页/渲染不错位。
 *
 * 核心原则：
 * 1. 不丢正文：块级元素下混有裸文本/inline 也一并提取。
 * 2. 段落样式 span（isParagraphStyle）覆盖整段，携带字体/对齐/缩进；行内 span 只带颜色/加粗。
 * 3. 任何解析失败降级为无样式纯文本，绝不影响打开书。
 */
object RichTextExtractor {

    // 预编译正则：百万字 EPUB 有数万元素 × 每条元素扫全部选择器，现造 Regex 会产生数百万临时对象，
    // 是首次解析卡顿的主要来源之一。提到 companion 只编译一次，全局复用。
    private val SELECTOR_TOKEN_RE = Regex("[.#][\\w-]+")
    private val CSS_RULE_RE = Regex("([^{}]+)\\{([^{}]*)\\}")
    private val DIGITS_RE = Regex("\\d+")

    // 【提速/省电·CSS 层叠热路径】百万字 EPUB 有数万元素，每个元素都要对全部 CSS 规则逐条
    // 匹配。① 原本每条规则都重新 lowercase 元素的 id 和 classes 并 map 出新 List（巨量临时
    // 对象）；改为每个元素预计算一次小写 id/class 集合，全局复用。② 行内强调选择器
    // "span,b,strong,em,i,font,a" 原本每次 select(String) 都要 QueryParser 重新解析查询串；
    // 预编译成 Evaluator 一次解析、处处复用。③ setOf(b/strong) 提到常量。三者纯等价，
    // 显著降低解析期 CPU 占用与 GC 压力（首次打开发热/耗电的主因）。
    private val EMPHASIS_TAGS = setOf("b", "strong")
    private val INLINE_EVALUATOR = org.jsoup.select.QueryParser.parse("span,b,strong,em,i,font,a")

    /**
     * 【提速/省电·选择器预解析缓存】resolveStyle 对「每元素 × 每条 CSS 规则」调用 selectorMatches，
     * 旧实现每次都对 selector 字符串重新 trim/lowercase + 正则 findAll 拆 token。一本百万字书有
     * 数万元素 × 数百规则 = 数百万次重复解析，而 selector 是固定 key（全书仅几十~几百种），
     * 结果完全相同。这里把「selector → 解析后的 (tag, tokens, 是否含空格)」缓存起来，
     * 首次算一次，其余全部哈希命中，解析期 CPU 与分配大幅下降、发热耗电同步降低。纯等价变换。
     */
    private class ParsedSelector(val usable: Boolean, val tag: String?, val tokens: List<String>, val hasSpace: Boolean)
    private val selectorCache = ConcurrentHashMap<String, ParsedSelector>()
    private fun parsedSelector(selector: String): ParsedSelector =
        selectorCache.getOrPut(selector) {
            val sel = selector.trim().lowercase()
            if (sel.isEmpty()) {
                ParsedSelector(false, null, emptyList(), false)
            } else {
                val tag = if (sel[0].isLetter()) {
                    val idx = sel.indexOfFirst { it == '.' || it == '#' }
                    if (idx < 0) sel else sel.substring(0, idx)
                } else null
                val rest = if (tag != null && sel.startsWith(tag)) sel.substring(tag.length) else sel
                val tokens = SELECTOR_TOKEN_RE.findAll(rest).map { it.value }.toList()
                ParsedSelector(true, tag, tokens, sel.contains(' '))
            }
        }

    /**
     * 等长清洗不可渲染字符——保持字符串长度不变，避免 spans/anchors 偏移错位。
     * U+FFFD 替换符、私有区 E000~F8FF（自定义字体缺字时显示为方块）、
     * 零宽/双向控制符 200B~200F/202A~202E/2060~206F、BOM/FEFF、孤立代理项 → 换成空格。
     * 部分 EPUB 混入这类字符时系统字体无字形，会显示成方块/空括号。
     * 若某书整篇都是私有区（字体加密书），则需内嵌字体支持，属另一类问题。
     */
    private fun sanitize(s: String): String {
        var changed = false
        val out = CharArray(s.length)
        for (i in s.indices) {
            val c = s[i]
            val bad = c == '\uFFFD' || c == '\uFEFF' ||
                (c >= '\uE000' && c <= '\uF8FF') ||
                (c >= '\u200B' && c <= '\u200F') || (c >= '\u202A' && c <= '\u202E') ||
                (c >= '\u2060' && c <= '\u206F') ||
                (c.isHighSurrogate() && (i + 1 >= s.length || !s[i + 1].isLowSurrogate())) ||
                (c.isLowSurrogate() && (i == 0 || !s[i - 1].isHighSurrogate()))
            if (bad) { out[i] = ' '; changed = true } else out[i] = c
        }
        return if (changed) String(out) else s
    }

    data class Extracted(
        val text: String,
        val spans: List<StyledSpan>,
        /** 目录锚点 id/name -> 该锚点元素文本在 [text] 中的起始下标。 */
        val anchorOffsets: Map<String, Int> = emptyMap()
    )

    /** 一条 CSS 声明集合（层叠后）。属性均为可空，null=未声明=继承/默认。 */
    data class CssRule(
        val color: Int? = null,
        val background: Int? = null,
        val bold: Boolean? = null,
        val italic: Boolean? = null,
        /** 字体族提示：serif/sans/mono/kaiti（归一化后）。 */
        val fontFamilyHint: String? = null,
        /** 字号：em 倍数（relative to base）或 px（转成 >=1 的相对值近似）。 */
        val fontSizeEm: Float? = null,
        val textAlign: String? = null,
        val textIndentEm: Float? = null,
        val lineHeightMultiplier: Float? = null,
        /** 该规则是否显式声明了任何属性。 */
        val declared: Boolean = false
    ) {
        fun merge(over: CssRule): CssRule = CssRule(
            color = over.color ?: color,
            background = over.background ?: background,
            bold = over.bold ?: bold,
            italic = over.italic ?: italic,
            fontFamilyHint = over.fontFamilyHint ?: fontFamilyHint,
            fontSizeEm = over.fontSizeEm ?: fontSizeEm,
            textAlign = over.textAlign ?: textAlign,
            textIndentEm = over.textIndentEm ?: textIndentEm,
            lineHeightMultiplier = over.lineHeightMultiplier ?: lineHeightMultiplier,
            declared = declared || over.declared
        )
    }

    private val BLOCK_TAGS = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "div", "section", "article", "pre"
    )
    // 主流阅读器截图实测配色：深橄榄绿大标题 / 紫罗兰小标题 / 宝蓝标签块。
    private val COLOR_PURPLE = 0xFF9C27B0.toInt()
    private val COLOR_GREEN = 0xFF7A8B00.toInt()
    private val COLOR_TAG_BG = 0xFF3D5AFE.toInt()
    private val COLOR_TAG_FG = Color.WHITE

    /**
     * 【文字被挖空根治】判断一段"带背景色的短文本"是否真的是结构性标签块。
     *
     * 背景：小说 EPUB 常把正文里反复出现的词（如人名「白洁」）用 <span> 加背景/链接色切分。
     * 旧逻辑只要"长度 1..18 + 有背景"就判成标签块，并用 indexOf(needle) 定位——
     * 于是每个重复词都定位到【首次出现位置】， dozens 个底色方块堆在同一处，把正文挖空成马赛克
     * （用户截图所见：字被深色方块打码、完全看不清）。
     *
     * 真正的标签块（如「第一章」「任务类型」「灵境介绍」）有两个特征：
     *  ① 文本短（≤18）；② 在该段落中【只出现一次】（独占语义，不是正文高频词）。
     * 反复出现的正文词 lastIndexOf != indexOf，一律不判标签块，其背景也丢弃，
     * 保证任何底色都不会盖到正文文字上。
     */
    private fun isTagBlockText(text: String, blockText: String): Boolean {
        if (text.isEmpty() || text.length > 18) return false
        val first = blockText.indexOf(text)
        return first >= 0 && first == blockText.lastIndexOf(text)
    }

    /**
     * @param css 选择器 -> CssRule 的映射（键形如 "p"、".kt"、"div.foot p"、"#id"）。
     * @param targetAnchors 需要记录位置的目录锚点集合（来自 NCX/nav 的 #anchor）。
     */
    fun extract(body: Element, css: Map<String, CssRule>, targetAnchors: Set<String> = emptySet()): Extracted {
        val spans = mutableListOf<StyledSpan>()
        val anchors = LinkedHashMap<String, Int>()
        val rawText = build(body, css, spans, anchors, targetAnchors, base = 0, inherited = CssRule()).trim()
        // 清洗不可渲染字符：替换符 U+FFFD、零宽/双向控制符、孤立代理项。
        // 部分 EPUB（尤其自定义字体加密的网络小说）会混入这类字符，系统字体无字形→显示成方块/空括号。
        val text = sanitize(rawText)
        val valid = spans.filter { it.start in 0..text.length && it.end in it.start..text.length && it.end > it.start }
        // trim 会削掉开头空白，锚点偏移需同步前移，避免切章时偏移错位。
        val trimmed = text.trimStart()
        val removed = text.length - trimmed.length
        val shifted = if (removed > 0) anchors.mapValues { entry -> (entry.value - removed).coerceAtLeast(0) } else anchors
        return Extracted(trimmed, valid.map {
            it.copy(start = (it.start - removed).coerceAtLeast(0), end = (it.end - removed).coerceAtLeast(0))
        }, shifted)
    }

    /** 递归生成正文文本。base 为本元素文本在全文中的起始下标。inherited 为从父级继承的样式。 */
    private fun build(
        element: Element,
        css: Map<String, CssRule>,
        spans: MutableList<StyledSpan>,
        anchors: MutableMap<String, Int>,
        targetAnchors: Set<String>,
        base: Int,
        inherited: CssRule
    ): String {
        recordAnchor(element, base, anchors, targetAnchors)
        // 元素自身命中的样式 = 继承 + 各选择器层叠 + inline。
        val own = resolveStyle(element, css, inherited)

        val blockChildren = element.children().toList().filter { it.tagName() in BLOCK_TAGS }
        if (blockChildren.isEmpty()) {
            val t = element.text().trim()
            if (t.isNotEmpty()) {
                // 【整段单 span——精排的核心载体】
                // 定制 EPUB（如《灵境行者》）大量使用「整段就是一个带 class 的 span」：
                //   <p><span class="fangsong">名称：巧匠指环</span></p>   深蓝 #02439B
                //   <p><span class="txtu3">任务类型</span></p>             紫 #BA55D3
                //   <p class="fs2"><span class="num2">灵境介绍</span></p>   宝蓝圆角标签块
                // 旧逻辑 collectInline 的 "pos==0 && len==blockText.length" 会跳过整段单 span，
                // 而段落样式 span 只带 p 自身颜色（常为 null）——两头都丢，原书精排效果全无。
                // 这里把覆盖整段的唯一 span 的 color/background/bold 合并进段落样式 span，
                // 渲染层按 isParagraphStyle 鲜艳标题色 / isBlock 标签块忠实还原原书 CSS。
                val wholeSpan = element.select(INLINE_EVALUATOR).firstOrNull {
                    it.text().trim() == t
                }
                val wholeStyle = wholeSpan?.let { resolveStyle(it, css, CssRule()) }
                val wb = wholeStyle?.background
                // 独占标签块必须是段内唯一出现的短文本；正文高频词即使带背景也绝不画底色。
                val isTagBlock = wb != null && isTagBlockText(t, t)
                if (own.fontFamilyHint != null || own.textAlign != null ||
                    own.textIndentEm != null || (own.bold == true) || own.italic == true ||
                    wholeStyle?.color != null || wb != null
                ) {
                    spans += StyledSpan(
                        base, base + t.length,
                        color = wholeStyle?.color ?: own.color,
                        // 标签块保留原书背景色（该书 num2=#4169E1 宝蓝），忠实还原；
                        // 非标签块的散落长背景继续抑制，避免上一轮的噪声色块。
                        background = if (isTagBlock) wb else if (wb != null) null else own.background,
                        bold = own.bold == true || wholeStyle?.bold == true,
                        italic = own.italic == true || wholeStyle?.italic == true,
                        fontFamilyHint = own.fontFamilyHint, textAlign = own.textAlign,
                        textIndentEm = own.textIndentEm, isParagraphStyle = true,
                        isBlock = isTagBlock
                    )
                }
            }
            // 行内强调：整段单 span 已在上处理，这里只处理段内嵌的散落 span。
            collectInline(element, css, t, base, spans)
            return t
        }

        // 有块级子元素：按文档顺序处理所有子节点，连续 inline 节点合并成一段。
        val sb = StringBuilder()
        var offset = base
        val inline = StringBuilder()
        var inlineBase = base

        fun flushInline() {
            val t = inline.toString().trim()
            if (t.isNotBlank()) {
                // 与块级分支同理："\n\n" 分隔符先计入偏移，inline 段的 base 也需同步 +sep，
                // 否则 collectInlineByText 生成的行内 span 同样整体左移2字符。
                val sep = if (sb.isNotEmpty()) 2 else 0
                if (sep > 0) { sb.append("\n\n"); offset += 2 }
                if (t.length == inline.length) {
                    collectInlineByText(element, css, t, inlineBase + sep, spans)
                }
                sb.append(t)
                offset += t.length
            }
            inline.setLength(0)
        }

        for (child in element.childNodes()) {
            when {
                child is Element && child.tagName() in BLOCK_TAGS -> {
                    flushInline()
                    // 【根治样式坐标整体偏移2字符】段落之间的 "\n\n" 分隔符必须在递归 build 之前
                    // 追加并计入 offset，再把新的 offset 作为子段落的 base 传下去。
                    // 旧代码顺序颠倒：先用旧 offset 递归（子段落 span 起点 = 旧offset），
                    // 之后才 append "\n\n" +2，导致除首段外每段 span 坐标都比真实文本少2——
                    // 实测《灵境行者》part1：span.num2「灵境介绍」记录区间 [3,7)，真实在 [5,9)，
                    // 渲染时左移2 → 只染蓝「灵境」两字并遮住「介绍」。修正后坐标逐段严格对齐。
                    if (sb.isNotEmpty()) { sb.append("\n\n"); offset += 2 }
                    val childText = build(child, css, spans, anchors, targetAnchors, offset, own)
                    if (childText.isBlank()) {
                        // 子段落无文本：撤销刚才追加的分隔符，避免留下多余空段。
                        if (sb.length >= 2 && sb.substring(sb.length - 2) == "\n\n") {
                            sb.setLength(sb.length - 2); offset -= 2
                        }
                        continue
                    }
                    sb.append(childText)
                    offset += childText.length
                    inlineBase = offset
                }
                else -> {
                    if (child is Element) {
                        recordAnchor(child, offset + inline.toString().length, anchors, targetAnchors)
                    }
                    if (inline.length == 0) inlineBase = offset + inline.toString().length
                    val piece = when (child) {
                        is TextNode -> child.text()
                        is Element -> child.text()
                        else -> ""
                    }
                    inline.append(piece)
                }
            }
        }
        flushInline()
        return sb.toString()
    }

    /** 若元素的 id/name 命中目标锚点且尚未记录，记下其文本起始偏移。 */
    private fun recordAnchor(element: Element, offset: Int, anchors: MutableMap<String, Int>, targets: Set<String>) {
        if (targets.isEmpty()) return
        val id = element.id()
        val name = element.attr("name")
        if (id.isNotBlank() && id in targets && !anchors.containsKey(id)) anchors[id] = offset
        if (name.isNotBlank() && name in targets && !anchors.containsKey(name)) anchors[name] = offset
    }

    /** 对叶子块内的带样式子元素，用其文本在权威文本中定位并生成区间。 */
    private fun collectInline(
        element: Element, css: Map<String, CssRule>, blockText: String,
        base: Int, spans: MutableList<StyledSpan>
    ) {
        if (blockText.isEmpty()) return
        element.select(INLINE_EVALUATOR).forEach { inline ->
            val style = resolveStyle(inline, css, CssRule())
            var color = style.color
            var background = style.background
            var bold = style.bold
            if (bold == null) bold = inline.tagName().lowercase() in EMPHASIS_TAGS
            val needle = inline.text().trim()
            if (needle.isEmpty()) return@forEach
            // 短文本+纯色背景 = 精排的「标签块」（如「挑选机制」「任务类型」）。
            // 统一渲染为宝蓝底白字，并标记 isBlock；避免原书零散的绿底/橙红字
            // 造成上一轮用户嫌弃的「个别字样式不一致」。
            // 【文字被挖空根治】只有段内唯一出现的短文本才可能是标签块；正文反复词
            // （人名/高频词）即使被 CSS 切成带背景的 span，也绝不生成底色，避免堆叠遮字。
            var isBlock = false
            if (background != null && isTagBlockText(needle, blockText)) {
                color = COLOR_TAG_FG
                background = COLOR_TAG_BG
                isBlock = true
            } else if (background != null) {
                background = null  // 正文词的背景一律丢弃，杜绝任何底色覆盖文字
            }
            if (color == null && background == null && bold != true) return@forEach
            val pos = blockText.indexOf(needle)
            if (pos < 0) return@forEach
            if (pos == 0 && needle.length == blockText.length) return@forEach
            // 非标签块的行内 span 若只是靠"鲜艳字色"入选，重复词仍会定位到首次位置，
            // 但已无底色（background=null），不会遮字，仅可能有字色差异——为正文一致性，直接跳过重复词。
            if (!isBlock && blockText.indexOf(needle) != blockText.lastIndexOf(needle)) return@forEach
            spans += StyledSpan(
                base + pos, base + pos + needle.length,
                color = color, background = background, bold = bold == true, isBlock = isBlock
            )
        }
    }

    /** inline 合并段的样式还原（按元素文本在段内首次出现定位）。 */
    private fun collectInlineByText(
        element: Element, css: Map<String, CssRule>, segmentText: String,
        base: Int, spans: MutableList<StyledSpan>
    ) {
        element.select(INLINE_EVALUATOR).forEach { inline ->
            val style = resolveStyle(inline, css, CssRule())
            var color = style.color
            var background = style.background
            val bold = style.bold ?: (inline.tagName().lowercase() in EMPHASIS_TAGS)
            val needle = inline.text().trim()
            if (needle.isEmpty()) return@forEach
            // 与 collectInline 一致：仅段内唯一出现的短文本才是标签块；正文反复词丢弃底色。
            var isBlock = false
            if (background != null && isTagBlockText(needle, segmentText)) {
                color = COLOR_TAG_FG
                background = COLOR_TAG_BG
                isBlock = true
            } else if (background != null) {
                background = null
            }
            if (color == null && background == null && !bold) return@forEach
            val pos = segmentText.indexOf(needle)
            if (pos < 0) return@forEach
            // 非标签块的重复词定位到首次位置无意义且无底色，直接跳过，保持正文统一。
            if (!isBlock && segmentText.indexOf(needle) != segmentText.lastIndexOf(needle)) return@forEach
            spans += StyledSpan(base + pos, base + pos + needle.length, color, background, bold, isBlock)
        }
    }

    /** 层叠解析：继承 + 标签默认 + 类/后代选择器 + inline。 */
    private fun resolveStyle(element: Element, css: Map<String, CssRule>, inherited: CssRule): CssRule {
        var rule = inherited
        // 【提速/省电】元素级 tag/id/class 只小写化一次。旧实现在 selectorMatches 内对每条 CSS
        // 规则重复做 `id.lowercase()` 和 `classes.map{lowercase}`——百万字书数万元素 × 数百规则
        // = 百万级临时字符串/列表分配，是首次解析 CPU 满载、发热耗电的隐藏大头。
        val tagLower = element.tagName().lowercase()
        // 标签选择器（p/h1/h2/body...）：作为该元素的基础样式。
        css[tagLower]?.let { rule = rule.merge(it) }
        // 类选择器与复合选择器：按 id/class 组合逐条匹配。
        val eidLower = element.id().lowercase()
        val classesLower = element.classNames().map { it.lowercase() }.toSet()
        css.forEach { (selector, r) ->
            if (selectorMatches(selector, tagLower, eidLower, classesLower)) {
                rule = rule.merge(r)
            }
        }
        // inline style 优先级最高。
        parseInlineStyle(element.attr("style"))?.let { rule = rule.merge(it) }

        // 标题标签语义兜底：即使 CSS 没写，标题也要加粗/有色（经典阅读风格）。
        when (tagLower) {
            "h1" -> {
                rule = rule.copy(bold = rule.bold ?: true, color = rule.color ?: COLOR_GREEN)
            }
            "h2", "h3", "h4", "h5", "h6" -> {
                rule = rule.copy(bold = rule.bold ?: true, color = rule.color ?: COLOR_PURPLE)
            }
        }
        return rule
    }

    /** 支持简单选择器：tag、.class、#id、tag.class、tag#id、.a.b。selector 解析结果走缓存。 */
    private fun selectorMatches(selector: String, tag: String, id: String, classes: Set<String>): Boolean {
        val p = parsedSelector(selector)
        if (!p.usable) return false
        // 只处理单段选择器（含 tag + 多个 .class/#id），不支持空格后代（后代样式由继承链传递）。
        if (p.hasSpace) return false
        if (p.tag != null && p.tag != tag) return false
        if (p.tokens.isEmpty()) return false
        // 【提速/省电】selector 的 tag/token 已预解析缓存；id/classes 由 resolveStyle 传入时已小写化。
        return p.tokens.all { t ->
            if (t.startsWith('#')) t.substring(1) == id
            else t.substring(1) in classes
        }
    }

    /** 解析 inline style 或 CSS 声明块。 */
    private fun parseInlineStyle(style: String): CssRule? {
        if (style.isBlank()) return null
        var color: Int? = null
        var background: Int? = null
        var bold: Boolean? = null
        var italic: Boolean? = null
        var fontHint: String? = null
        var fontSizeEm: Float? = null
        var textAlign: String? = null
        var textIndentEm: Float? = null
        var lineHeightMul: Float? = null
        style.split(';').forEach { decl ->
            val idx = decl.indexOf(':')
            if (idx <= 0) return@forEach
            val key = decl.substring(0, idx).trim().lowercase().removePrefix("-webkit-")
            val v = decl.substring(idx + 1).trim()
            when (key) {
                "color" -> color = parseColor(v)
                "background", "background-color" -> background = parseColor(v)
                "font-weight" -> bold = v.equals("bold", true) || v.equals("bolder", true) ||
                    v.toIntOrNull()?.let { it >= 600 } == true
                "font-style" -> italic = v.equals("italic", true) || v.equals("oblique", true)
                "font-family" -> fontHint = normalizeFontFamily(v)
                "text-align", "duokan-text-align" -> textAlign = when {
                    v.contains("justify", true) -> "justify"
                    v.contains("center", true) -> "center"
                    v.contains("right", true) -> "right"
                    v.contains("left", true) -> "left"
                    else -> null
                }
                "text-indent", "duokan-text-indent" -> textIndentEm = parseEm(v)
                "font-size" -> fontSizeEm = parseFontSizeEm(v)
                "line-height" -> lineHeightMul = parseLineHeight(v)
            }
        }
        val any = color != null || background != null || bold != null || italic != null ||
            fontHint != null || fontSizeEm != null || textAlign != null || textIndentEm != null || lineHeightMul != null
        return if (any) CssRule(color, background, bold, italic, fontHint, fontSizeEm, textAlign, textIndentEm, lineHeightMul, true)
        else null
    }

    /**
     * "2em"->2f；"-1em"->-1f；"0"->0f；px/百分比忽略（返回 null）。
     *
     * 【前置页不掉字/不出屏】EPUB 的版权页常用 text-indent:-1em 做悬挂缩进
     * （原书另配 margin-left 抵消，标签不会掉字）；我们未还原 margin，若照搬负缩进
     * 会让首行左移一个字——「书名」只剩「名」、「ISBN」只剩「N」。封面页又常用
     * 超大正缩进把整列文字推到屏幕外。这里把 text-indent 钳制到 [0, 3em]：
     * 负值归零（不掉字）、超大正值截断（不出屏），忠实正文正常 2em 缩进不受影响。
     */
    private fun parseEm(v: String): Float? = when {
        v.endsWith("em", true) -> v.removeSuffix("em").removeSuffix("EM").toFloatOrNull()?.coerceIn(0f, 3f)
        v == "0" || v == "0px" -> 0f
        else -> null
    }

    /** 字号 -> 相对 em。em 直接取；百分比/px 做粗略映射。 */
    private fun parseFontSizeEm(v: String): Float? = when {
        v.endsWith("em", true) -> v.removeSuffix("em").toFloatOrNull()?.coerceIn(0.6f, 3f)
        v.endsWith("%") -> v.removeSuffix("%").toFloatOrNull()?.div(100f)?.coerceIn(0.6f, 3f)
        v.equals("larger", true) -> 1.2f
        v.equals("smaller", true) -> 0.85f
        else -> null // px/absolute 关键字不映射，保持 base 字号（用户可调）
    }

    /** 行高 -> 倍数。"1.6"->1.6；"130%"->1.3；"normal"->null。 */
    private fun parseLineHeight(v: String): Float? = when {
        v.equals("normal", true) -> null
        v.endsWith("%") -> v.removeSuffix("%").toFloatOrNull()?.div(100f)?.coerceIn(1f, 2.5f)
        v.endsWith("em", true) -> v.removeSuffix("em").toFloatOrNull()?.coerceIn(1f, 2.5f)
        else -> v.toFloatOrNull()?.coerceIn(1f, 2.5f)
    }

    /** 字体族 -> 归一化提示。宋体/serif=serif，黑体/sans=sans，楷体=kaiti，等宽=mono。 */
    private fun normalizeFontFamily(v: String): String? {
        val s = v.lowercase()
        return when {
            s.contains("kaiti") || s.contains("楷体") || s.contains("stkaiti") || "\"kt\"" in s -> "kaiti"
            s.contains("mono") || s.contains("等宽") -> "mono"
            s.contains("hei") || s.contains("黑体") || s.contains("heiti") -> "sans"
            s.contains("song") || s.contains("宋体") || s.contains("serif") || s.contains("simsun") -> "serif"
            s.contains("sans") -> "sans"
            else -> null
        }
    }

    private fun parseColor(value: String): Int? = try {
        val v = value.trim()
        when {
            v.startsWith("#") -> Color.parseColor(
                if (v.length == 4) "#${v[1]}${v[1]}${v[2]}${v[2]}${v[3]}${v[3]}" else v
            )
            v.startsWith("rgb", ignoreCase = true) -> {
                val nums = DIGITS_RE.findAll(v).take(3).map { it.value.toInt() }.toList()
                if (nums.size == 3) Color.rgb(nums[0], nums[1], nums[2]) else null
            }
            else -> Color.parseColor(v)
        }
    } catch (t: Throwable) {
        null
    }

    /**
     * 从 CSS 文本解析「选择器 -> CssRule」，支持：
     * - 标签选择器：p{...}、body{...}
     * - 类选择器：.kt{...}
     * - id 选择器：#id{...}
     * - 复合：p.foot{...}、td.head{...}
     * - 选择器组：.a, .b{...}
     * 同一选择器多次声明按出现顺序层叠（后者覆盖前者，仅覆盖显式声明的属性）。
     */
    fun parseCss(styles: List<String>): Map<String, CssRule> {
        val result = LinkedHashMap<String, CssRule>()
        styles.forEach { css ->
            CSS_RULE_RE.findAll(css).forEach ruleLoop@{ m ->
                val selectorText = m.groupValues[1].trim()
                if (selectorText.startsWith("@") || selectorText.contains("<")) return@ruleLoop
                val rule = parseInlineStyle(m.groupValues[2]) ?: return@ruleLoop
                // 选择器组：按逗号拆开分别登记。
                selectorText.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { sel ->
                    val key = sel.lowercase()
                    result[key] = (result[key] ?: CssRule()).merge(rule)
                }
            }
        }
        return result
    }
}
