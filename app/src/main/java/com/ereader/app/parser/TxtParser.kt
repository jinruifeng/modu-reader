package com.ereader.app.parser

import android.content.Context
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Chapter
import com.ereader.app.data.model.ChapterKind
import com.ereader.app.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/** TXT：自动识别 UTF-8 / UTF-16 / GB18030，按标题或字数智能分章。 */
class TxtParser : BookParser {
    override val format = BookFormat.TXT

    // 【消除重复编译】normalizeInline 对每个段落调用（百万字书数千段），旧写法逐段现造 Regex。
    private val cnSpaceRe = Regex("(?<=[\\u4e00-\\u9fa5]) +(?=[\\u4e00-\\u9fa5])")

    override suspend fun parse(context: Context, uri: Uri): ParsedBook = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取 TXT 文件")
        val raw = decodeSmart(bytes)
            .replace("\r\n", "\n").replace('\r', '\n')
        // 智能段落重排：合并被硬换行割裂的段落，再规范化标点。
        val text = reflowParagraphs(raw)
        val chapters = splitChapters(text)
        ParsedBook(
            format = format,
            title = "",
            chapters = chapters,
            wordCount = text.filter { !it.isWhitespace() }.length
        )
    }

    /**
     * 智能解码：先看 BOM；无 BOM 时【逐行】判定编码。
     *
     * 为什么不再整本统一判：很多网络小说 TXT 是拼接产物——前半 UTF-8、后半 GBK，
     * 或个别章节从别处复制导致编码不同。整本只挑一种编码时，编码不符的那些页面
     * 就会解码成乱码方块 / 替换字符（用户看到的"乱码、模糊、() "就是它）。
     * 逐行判定能让每一行都用正确的编码，混合编码文件也能正常显示。
     *
     * UTF-8 / GBK 的多字节序列都不含 0x0A（换行）字节，按 0x0A 切行是安全的。
     */
    private fun decodeSmart(bytes: ByteArray): String {
        // 1) BOM 优先，整本按声明编码解。
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
            return cleanText(StandardCharsets.UTF_8.decode(ByteBuffer.wrap(bytes, 3, bytes.size - 3)).toString())
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
            return cleanText(StandardCharsets.UTF_16LE.decode(ByteBuffer.wrap(bytes, 2, bytes.size - 2)).toString())
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())
            return cleanText(StandardCharsets.UTF_16BE.decode(ByteBuffer.wrap(bytes, 2, bytes.size - 2)).toString())

        // 2) 无 BOM：整本先试 UTF-8 严格解码，全通过就直接返回（绝大多数文件走这条，最快）。
        val wholeUtf8 = runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()
        if (wholeUtf8 != null) return cleanText(wholeUtf8)

        // 3) 整本 UTF-8 失败 → 说明是 GBK 系或混合编码：按行逐段判定。
        val gb18030 = Charset.forName("GB18030")
        val out = StringBuilder()
        var lineStart = 0
        for (i in bytes.indices) {
            if (bytes[i] == 0x0A.toByte()) {
                out.append(decodeSegment(bytes, lineStart, i, gb18030)).append('\n')
                lineStart = i + 1
            }
        }
        if (lineStart < bytes.size) out.append(decodeSegment(bytes, lineStart, bytes.size, gb18030))
        return cleanText(out.toString())
    }

    /** 单个片段：UTF-8 严格解码成功用 UTF-8，否则回退 GB18030。 */
    private fun decodeSegment(bytes: ByteArray, from: Int, to: Int, gb18030: Charset): String {
        if (to <= from) return ""
        val buf = ByteBuffer.wrap(bytes, from, to - from)
        val utf8 = runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(buf).toString()
        }.getOrNull()
        if (utf8 != null) return utf8
        return gb18030.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .decode(ByteBuffer.wrap(bytes, from, to - from)).toString()
    }

    /**
     * 清理解码后的异常字符：
     * - \uFFFD 替换字符：解码失败的残骸，显示为方块/问号，正是"乱码模糊"的来源；
     * - 控制字符（换行/制表除外）：不可见或显示为异常方框，可能表现为"一对 ()"；
     * - 连续的替换字符折叠，避免残留空括号样的乱码块。
     */
    private fun cleanText(s: String): String {
        val sb = StringBuilder(s.length)
        var lastWasReplacement = false
        for (c in s) {
            when {
                c == '\uFFFD' -> {
                    if (!lastWasReplacement) sb.append(' ')
                    lastWasReplacement = true
                }
                c == '\n' || c == '\t' -> { sb.append(c); lastWasReplacement = false }
                c.isISOControl() -> { /* 丢弃不可见控制字符 */ }
                else -> { sb.append(c); lastWasReplacement = false }
            }
        }
        return sb.toString()
    }

    /**
     * 智能段落重排（吸收主流阅读器的处理思路）：
     * 很多网络小说 TXT 用「每行末尾硬换行」排版，直接显示会出现大量半行碎片。
     * 规则：
     * - 空行（连续换行）是真正的段落分隔，保留为 \n\n；
     * - 非空行若以「段落结束标点」结尾（。！？!?…"）』】等），视为完整段落，保留换行；
     * - 否则与下一行拼接（中文之间不留空格），直到遇到结束标点或空行；
     * - 行首的空格/全角缩进统一去掉，交给排版引擎做首行缩进，避免出现双重缩进。
     * - 同时把行内多余空格、全角空格清理掉。
     */
    private fun reflowParagraphs(text: String): String {
        val endPunct = setOf('。', '！', '？', '!', '?', '…', '”', '"', '』', '】', '》', '）', ')', '；', ';', '：', ':')
        val lines = text.split('\n')
        val out = StringBuilder()
        var pending = StringBuilder()

        fun flush() {
            if (pending.isNotEmpty()) {
                val p = normalizeInline(pending.toString())
                if (p.isNotBlank()) {
                    if (out.isNotEmpty()) out.append("\n\n")
                    out.append(p)
                }
                pending.setLength(0)
            }
        }

        for (rawLine in lines) {
            val line = rawLine.trim().replace("\u3000", "") // 去全角空格
            if (line.isEmpty()) {
                flush() // 空行 = 段落结束
                continue
            }
            // 章标题行（第X章/番外等）单独成段，保留标题内空格，不参与折行拼接
            if (isChapterTitleLine(line)) {
                flush()
                if (out.isNotEmpty()) out.append("\n\n")
                out.append(line)
                continue
            }
            pending.append(line)
            val last = line.lastOrNull()
            // 段落收尾：以结束标点结尾，且不在引号中间
            if (last != null && last in endPunct && !insideOpenQuote(pending.toString())) {
                flush()
            }
        }
        flush()
        return out.toString()
    }

    /** 清理行内多余空白：去掉汉字/标点之间因折行产生的空格，连续空格压成一个。 */
    private fun normalizeInline(s: String): String {
        val sb = StringBuilder()
        var lastWasSpace = false
        for (c in s) {
            if (c == ' ' || c == '\t') {
                if (!lastWasSpace && sb.isNotEmpty()) { sb.append(' '); lastWasSpace = true }
            } else {
                sb.append(c); lastWasSpace = false
            }
        }
        // 中文字符之间的单个空格通常是折行残留，去掉
        return sb.toString().replace(cnSpaceRe, "")
    }

    private fun insideOpenQuote(s: String): Boolean {
        var q = 0
        for (c in s) {
            if (c == '“' || c == '『' || c == '《' || c == '（') q++
            else if (c == '”' || c == '』' || c == '》' || c == '）') q--
        }
        return q > 0
    }

    private fun isChapterTitleLine(line: String): Boolean =
        ChapterTitleRecognizer.recognizeLine(line) != null

    private data class ChapRange(val start: Int, val end: Int, val title: String?, val lineText: String?)

    private fun splitChapters(text: String): List<Chapter> {
        if (text.length < 200) return listOf(Chapter(0, "正文", ChapterKind.TEXT, text))

        // 智能识别：全文扫描标题行 + 序号递增/间距校验，避免把正文误判成章，也避免长标题漏识别。
        val analysis = ChapterTitleRecognizer.analyze(text)
        val titles = analysis.titles
        val useTitles = analysis.confident && titles.size in 2..2000

        val ranges = mutableListOf<ChapRange>()
        if (useTitles) {
            // 【章节名混正文修复】保留首个标题之前的序言/引子（如诗词、楔子），
            // 否则从第一个"第N章"开始切会把前面的正文整段丢弃。仅当前言有实质内容
            // （>=40 字）时才单列"序"章，避免把版权页/空行当一章。
            val firstOffset = titles.first().charOffset
            if (firstOffset >= 40) {
                ranges += ChapRange(0, firstOffset, "序", null)
            }
            titles.forEachIndexed { i, t ->
                val end = if (i + 1 < titles.size) titles[i + 1].charOffset else text.length
                ranges += ChapRange(t.charOffset, end, t.displayTitle, t.lineText)
            }
        } else {
            // 没识别到章节结构：按字数切块，均匀分节。
            val chunk = 4000
            var start = 0
            while (start < text.length) {
                var end = (start + chunk).coerceAtMost(text.length)
                if (end < text.length) {
                    val paragraph = text.indexOf("\n\n", start + chunk / 2)
                    if (paragraph in (start + chunk / 2)..(start + chunk + 600)) end = paragraph + 2
                }
                ranges += ChapRange(start, end, null, null)
                start = end
            }
        }

        return ranges.mapIndexed { index, r ->
            var body = text.substring(r.start, r.end).trim()
            // 识别到标题时，从正文首行剥离标题行，避免标题在正文里重复出现一次。
            // 没识别到时统一用「第 N 节」短占位名，绝不把正文第一句话整句当标题（历史 bug）。
            if (r.lineText != null && body.startsWith(r.lineText)) {
                body = body.removePrefix(r.lineText).trimStart('\n', '\r', ' ', '\u3000').trim()
            }
            Chapter(
                index,
                r.title?.takeIf { it.isNotBlank() } ?: "第 ${index + 1} 节",
                ChapterKind.TEXT,
                body.ifBlank { text.substring(r.start, r.end).trim() },
                charOffset = r.start
            )
        }
    }
}
