package com.ereader.app.parser

/**
 * 章节标题智能识别器（纯 Kotlin，无 Android 依赖，可独立单测）。
 *
 * 目标：把网络小说千奇百怪的章节标题，从正文里准确认出来、洗干净、提取序号，
 * 供 TXT 分章与目录显示使用；EPUB 无目录时也可用它清洗兜底标题。
 *
 * 覆盖的命名格式：
 * - 第X章 / 第X回 / 第X节 / 第X卷 / 第X部 / 第X篇 / 第X集 / 第X话 / 第X幕
 *   其中 X 可为阿拉伯数字(第123章)、中文数字(第一百零八章)、全角数字(第１２章)；
 *   标题后可带分隔符：第X章：标题 / 第X章.标题 / 第X章 标题。
 * - 装饰括号：【第X章 标题】、[第X章]、（第X回）、「第X章」。
 * - 英文/罗马：Chapter 12: Title、Part One、Vol.3、Section IV、Act II。
 * - 纯数字编号：1. 标题、001、12、3、2024 标题（数字后必须带分隔符+文字，防误判正文）。
 * - 特殊章名：楔子、序言、序章、引子、尾声、后记、番外、番外篇、终章、大结局、外传等。
 *
 * 设计理念：
 * 1) 宁缺毋滥——单行超过 [MAX_LINE_LEN] 一律不认，避免把正文首句当标题；
 * 2) 可信度分级——带序号的"第X章"最可信，纯数字编号较低，全文分析时按序号递增比例、
 *    标题间距做整体校验，避免误把正文中偶尔出现的"第一章"当成章标题；
 * 3) 清洗——去水印网址、乱码替换符、装饰符、首尾标点，得到干净的显示名。
 */
object ChapterTitleRecognizer {

    /** 单行标题的最大长度。超过基本可判定为正文，不让"章节名显示成一大段话"。 */
    const val MAX_LINE_LEN = 80

    /** 识别结果。 */
    data class RecognizedTitle(
        /** 清洗后的显示标题，如「第一章 初见」「Chapter 12 The End」。 */
        val displayTitle: String,
        /** 章节序号（能解析出时），用于全文连续性校验与排序；无序号为 null。 */
        val ordinal: Int?,
        /** 可信度 0-100，越高越像真标题。 */
        val confidence: Int
    )

    /** 全文分析中命中的一条标题。 */
    data class TitleMatch(
        val lineIndex: Int,
        /** 标题行在全文中的字符偏移，作为分章起点。 */
        val charOffset: Int,
        /** 原始标题行（trim 后），供正文剥离重复标题用。 */
        val lineText: String,
        val displayTitle: String,
        val ordinal: Int?
    )

    /** 全文分析结果。 */
    data class AnalysisResult(
        val titles: List<TitleMatch>,
        /** 整体可信：标题数量足够、序号大致递增、间距合理，才允许据此分章。 */
        val confident: Boolean
    )

    // ===== 预编译正则（避免逐行重复编译）=====
    private val NUM = "[零〇一二三四五六七八九十百千万两0-9０-９]+"
    private val RE_NUM_UNIT = Regex(
        """^第\s*($NUM)\s*([章节回卷部篇集话幕折出])\s*[：:．.、·\-—_~～]?\s*(.*)$"""
    )
    /**
     * 【章节名混正文修复】网文 TXT 常见「正文第001章卿少经理」「正文 第001章 卿少经理」
     * 这类带"正文/正文卷"等分区前缀、章号后直接跟标题（无分隔符）的标题行。
     * 旧版 RE_NUM_UNIT 要求行首即"第"，导致整行被当正文，全书降级按字数切"第 N 节"，
     * 真标题反而混在正文里。这里单独识别"前缀 + 第N章/节 + 标题"。
     */
    private val RE_SECTION_PREFIX = Regex(
        """^(?:正文|正文卷|正文篇|正文部|正篇|正文集|正文节|text|chapter)\s*第\s*($NUM)\s*([章节回卷部篇集话幕折出])\s*[：:．.、·\-—_~～]?\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )
    /** 「[第12回] 相逢」这类编号带装饰括号、标题在括号外的格式。 */
    private val RE_DECOR_PREFIX = Regex(
        """^[【\[（(]\s*第\s*($NUM)\s*([章节回卷部篇集话幕折出])\s*[】\]）)]\s*[：:．.、·\-—_~～]?\s*(.*)$"""
    )
    private val RE_EN = Regex(
        """^(chapter|part|volume|vol|section|book|episode|act)\.?\s*(one|two|three|four|five|six|seven|eight|nine|ten|[0-9]+|[ivxlcdm]+)\s*[：:．.、·\-—]?\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val RE_PURE_NUM = Regex("""^([0-9]{1,4})\s*[.．、:：]\s*(.+)$""")
    /** 「001 序」「12 标题」这类数字与标题间只有空格的格式（排除年份）。 */
    private val RE_PURE_NUM_SPACE = Regex("""^([0-9]{1,4})\s+(.+)$""")
    private val EN_NUM = mapOf(
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
    )
    private val RE_ROMAN = Regex("""^([IVXLCDM]{1,8})\s*[.．、]\s+(.+)$""")
    private val RE_URL = Regex("""(https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
    private val RE_SITE = Regex(
        """[A-Za-z0-9][A-Za-z0-9.\-]*\.(com|cn|net|org|info|cc|me|xyz|top|co)\b""",
        RegexOption.IGNORE_CASE
    )
    private val RE_WATERMARK = Regex("""(请收藏|最新网址|最新地址|全文阅读|免费阅读|手机阅读)\S*""")
    private val RE_SPACES = Regex("""\s+""")

    /** 特殊章名：整行即标题，或"特殊名 + 短后缀"（如「番外·婚后」）。 */
    private val SPECIAL = setOf(
        "楔子", "序言", "序章", "前言", "引子", "引言", "序幕", "开篇", "卷首",
        "尾声", "后记", "后序", "结语", "终章", "终曲", "大结局", "完结",
        "番外", "番外篇", "外传", "别传", "补记", "题记", "自序"
    )

    /** 识别单行。命中返回结构化结果，否则 null。 */
    fun recognizeLine(raw: String): RecognizedTitle? {
        val line = raw.trim().replace("\u3000", " ")
        if (line.isEmpty() || line.length > MAX_LINE_LEN) return null

        // 0) 编号带装饰括号、标题在括号外：「[第12回] 相逢」「【第3章】暗流」
        RE_DECOR_PREFIX.matchEntire(line)?.let { m ->
            val numStr = m.groupValues[1]
            val unit = m.groupValues[2]
            val rest = cleanRest(m.groupValues[3])
            val display = if (rest.isEmpty()) "第${numStr}${unit}" else "第${numStr}${unit} $rest"
            return RecognizedTitle(display, chineseNumberToInt(numStr), 90)
        }

        val core = stripDecor(line)
        if (core.isEmpty() || core.length > MAX_LINE_LEN) return null

        // 0b) 【章节名混正文修复】带"正文"等分区前缀的章标题：正文第001章卿少经理。
        // 仅当标题部分（章号之后）较短（<=24 字）才认定——避免把"正文第1章之后的正文首句"
        // 这种长句误判。命中后去掉分区前缀，显示成规范的「第N章 标题」。
        RE_SECTION_PREFIX.matchEntire(core)?.let { m ->
            val numStr = m.groupValues[1]
            val unit = m.groupValues[2]
            val rest = cleanRest(m.groupValues[3])
            if (rest.length <= 24) {
                val display = if (rest.isEmpty()) "第${numStr}${unit}" else "第${numStr}${unit} $rest"
                return RecognizedTitle(display, chineseNumberToInt(numStr), 92)
            }
        }

        // 1) 特殊章名
        if (isSpecial(core)) return RecognizedTitle(core, null, 95)

        // 2) 第X章 / 第X回 …（中文数字、阿拉伯数字、全角数字）
        RE_NUM_UNIT.matchEntire(core)?.let { m ->
            val numStr = m.groupValues[1]
            val unit = m.groupValues[2]
            val rest = cleanRest(m.groupValues[3])
            val display = if (rest.isEmpty()) "第${numStr}${unit}" else "第${numStr}${unit} $rest"
            return RecognizedTitle(display, chineseNumberToInt(numStr), 90)
        }

        // 3) Chapter / Part / Vol … + 数字或罗马数字
        RE_EN.matchEntire(core)?.let { m ->
            val word = m.groupValues[1].replaceFirstChar { it.uppercase() }
            val numStr = m.groupValues[2]
            val ordinal = numStr.toIntOrNull() ?: EN_NUM[numStr.lowercase()] ?: romanToInt(numStr)
            val rest = cleanRest(m.groupValues[3])
            val display = if (rest.isEmpty()) "$word $numStr" else "$word $numStr $rest"
            return RecognizedTitle(display, ordinal, 85)
        }

        // 4) 纯数字编号：1. 标题 / 001 标题
        RE_PURE_NUM.matchEntire(core)?.let { m ->
            val numStr = m.groupValues[1]
            val ordinal = numStr.toIntOrNull() ?: return@let
            val rest = cleanRest(m.groupValues[2])
            if (rest.isEmpty()) return@let
            return RecognizedTitle("$numStr. $rest", ordinal, 70)
        }
        // 4b) 数字 + 空格 + 标题：001 序 / 12 标题（排除 1900-2100 年份与过长数字串）
        RE_PURE_NUM_SPACE.matchEntire(core)?.let { m ->
            val numStr = m.groupValues[1]
            val ordinal = numStr.toIntOrNull() ?: return@let
            if (ordinal in 1900..2100) return@let
            val rest = cleanRest(m.groupValues[2])
            if (rest.isEmpty()) return@let
            return RecognizedTitle("$ordinal. $rest", ordinal, 68)
        }

        // 5) 罗马数字编号：I. Title / IV. Title
        RE_ROMAN.matchEntire(core)?.let { m ->
            val numStr = m.groupValues[1]
            val ordinal = romanToInt(numStr) ?: return@let
            val rest = cleanRest(m.groupValues[2])
            if (rest.isEmpty()) return@let
            return RecognizedTitle("$numStr. $rest", ordinal, 70)
        }

        return null
    }

    /**
     * 全文扫描 + 整体可信度校验。
     * 逐行识别（长行直接跳过），再按「序号递增比例」和「相邻标题最小间距」判断是否真为章节结构。
     */
    fun analyze(text: String): AnalysisResult {
        val titles = mutableListOf<TitleMatch>()
        var lineStart = 0
        var lineIndex = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                collect(text.substring(lineStart, i), lineStart, lineIndex, titles)
                lineStart = i + 1
                lineIndex++
            }
        }
        if (lineStart < text.length) collect(text.substring(lineStart), lineStart, lineIndex, titles)

        if (titles.size < 2) return AnalysisResult(titles, false)

        // 序号递增比例：真章节的序号应基本递增；正文里偶然出现的"第一章"不会成片递增。
        val numbered = titles.mapNotNull { it.ordinal }
        var increasing = 0
        for (i in 1 until numbered.size) if (numbered[i] > numbered[i - 1]) increasing++
        val incRatio = if (numbered.size >= 2) increasing.toFloat() / (numbered.size - 1) else 1f

        // 相邻标题最小间距：真章节之间至少有几十字正文，连续的短标题行多为误判。
        var minGap = Int.MAX_VALUE
        for (i in 1 until titles.size) minGap = minOf(minGap, titles[i].charOffset - titles[i - 1].charOffset)

        val confident = titles.size in 2..2000 &&
            incRatio >= 0.5f &&
            minGap >= 60

        return AnalysisResult(titles, confident)
    }

    private fun collect(line: String, offset: Int, index: Int, out: MutableList<TitleMatch>) {
        val r = recognizeLine(line) ?: return
        if (r.confidence < 65) return
        out += TitleMatch(index, offset, line.trim(), r.displayTitle, r.ordinal)
    }

    /** 去掉成对的装饰括号/引号，可嵌套多层。 */
    private fun stripDecor(input: String): String {
        var r = input.trim()
        val pairs = charArrayOf(
            '【', '】', '[', ']', '（', '）', '(', ')', '「', '」', '『', '』', '“', '”', '\"', '\''
        )
        var changed = true
        while (changed && r.length >= 2) {
            changed = false
            val first = r.first()
            val idx = pairs.indexOf(first)
            if (idx >= 0 && idx % 2 == 0) {
                val close = pairs[idx + 1]
                // 允许引号类首尾相同（如 "xxx" / 'xxx'）
                val matched = (r.last() == close) ||
                    ((first == '\"' || first == '\'') && r.last() == first)
                if (matched) {
                    r = r.substring(1, r.length - 1).trim()
                    changed = true
                }
            }
        }
        return r
    }

    private fun isSpecial(core: String): Boolean {
        if (core in SPECIAL) return true
        // 「番外·婚后」「楔子 十年」这类：特殊名 + 短后缀
        for (s in SPECIAL) {
            if (core.startsWith(s) && core.length <= s.length + 12) return true
        }
        return false
    }

    /** 清洗标题正文部分：去水印/乱码/多余空白/首尾分隔标点。 */
    private fun cleanRest(rest: String): String {
        var r = rest.trim()
        r = RE_URL.replace(r, "")
        r = RE_SITE.replace(r, "")
        r = RE_WATERMARK.replace(r, "")
        r = r.replace("\uFFFD", "")
        r = r.filter { !it.isISOControl() }
        r = RE_SPACES.replace(r, " ").trim()
        r = r.trim('：', ':', '·', '-', '—', '.', '。', '，', ',', '、', '~', '～')
        return r.trim()
    }

    /** 全角数字归一为半角，再按中文数字规则换算。解析失败返回 null（标题仍可正常显示）。 */
    private fun chineseNumberToInt(raw: String): Int? {
        val s = raw.map { c ->
            if (c in '０'..'９') ('0'.code + (c.code - '０'.code)).toChar() else c
        }.joinToString("")
        val digit = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        if (s.all { it.isDigit() }) return s.toIntOrNull()
        var total = 0
        var section = 0
        var number = 0
        for (c in s) {
            when (c) {
                in digit -> number = digit[c]!!
                '十' -> { section += (if (number == 0) 1 else number) * 10; number = 0 }
                '百' -> { section += (if (number == 0) 1 else number) * 100; number = 0 }
                '千' -> { section += (if (number == 0) 1 else number) * 1000; number = 0 }
                '万' -> { total += (section + number) * 10000; section = 0; number = 0 }
                else -> return null
            }
        }
        val result = total + section + number
        return if (result > 0) result else null
    }

    private fun romanToInt(s: String): Int? {
        val map = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        val chars = s.uppercase()
        if (chars.any { it !in map }) return null
        var total = 0
        var prev = 0
        for (c in chars.reversed()) {
            val v = map[c]!!
            if (v < prev) total -= v else { total += v; prev = v }
        }
        return if (total > 0) total else null
    }
}
