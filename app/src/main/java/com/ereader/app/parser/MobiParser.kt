package com.ereader.app.parser

import android.content.Context
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Chapter
import com.ereader.app.data.model.ChapterKind
import com.ereader.app.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * MOBI / AZW3：解析 Palm 数据库结构 + PalmDOC(LZ77) 解压。
 * 对 KF8 联合文件（含 BOUNDARY）提取其 MOBI7 兼容正文；
 * 纯 HUFF/CDIC 压缩的 AZW3 会给出明确提示，可用 Calibre 转 EPUB/MOBI 后导入。
 */
class MobiParser(private val targetFormat: BookFormat = BookFormat.MOBI) : BookParser {
    override val format = targetFormat

    // 【消除重复编译】extractText 递归对每层 DOM 调用，旧写法每层现造 Regex，深层文档累计可观。
    private val multiNewlineRe = Regex("\n{3,}")
    /** extractText 递归每层都会用块级标签集合，提到类级避免逐层重建。 */
    private val blockTags = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "div")

    override suspend fun parse(context: Context, uri: Uri): ParsedBook = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法打开 MOBI 文件")
        require(bytes.size > 78) { "文件过小，不是有效的 MOBI" }

        val numRecords = u16be(bytes, 76)
        require(numRecords > 1) { "无效的 Palm 数据库" }
        // 【损坏文件防护】每条记录偏移占 8 字节，伪造的 numRecords 会让 u32be 越界崩溃。
        // 解析表必须完整落在文件内，否则直接判定为无效文件。
        require(78L + numRecords.toLong() * 8L <= bytes.size) { "记录表损坏，不是有效的 MOBI" }
        val offsets = (0 until numRecords).map { i -> u32be(bytes, 78 + i * 8).toLong() and 0xFFFFFFFF }
        fun record(i: Int): ByteArray {
            val start = offsets[i].toInt()
            val end = if (i + 1 < offsets.size) offsets[i + 1].toInt() else bytes.size
            if (start < 0 || end > bytes.size || start >= end) return ByteArray(0)
            return bytes.copyOfRange(start, end)
        }

        val rec0 = record(0)
        // 【损坏文件防护】record(0) 在偏移非法时返回空数组，直接索引会越界崩溃。
        require(rec0.size >= 10) { "首记录损坏，不是有效的 MOBI" }
        var compression = u16be(rec0, 0)
        val textLength = u32be(rec0, 4).toLong() and 0xFFFFFFFFL
        val textRecordCount = u16be(rec0, 8)
        val encoding = if (rec0.size >= 32) u32be(rec0, 28) else 1252
        val charset: Charset = when (encoding) {
            65001 -> Charsets.UTF_8
            1252 -> Charset.forName("windows-1252")
            else -> Charset.forName("windows-1252")
        }

        var fullName = ""
        val nameOffset = if (rec0.size >= 92) u32be(rec0, 84) else -1
        val nameLength = if (rec0.size >= 92) u32be(rec0, 88) else 0
        if (nameOffset >= 0 && nameLength > 0 && nameOffset + nameLength <= rec0.size) {
            fullName = String(rec0, nameOffset, nameLength, charset)
        }
        val author = runCatching { readExthAuthor(rec0, charset) }.getOrDefault("")

        // KF8/AZW3（HUFF/CDIC）：尝试用联合文件中的 MOBI7 兼容部分读取正文
        if (compression == 17480) {
            val boundary = offsets.indices.firstOrNull { i ->
                i > 0 && String(record(i).take(512).toByteArray(), Charsets.ISO_8859_1).contains("BOUNDARY")
            }
            require(boundary != null) {
                "该 AZW3 使用 HUFF/CDIC 压缩，阅读器暂无法直接解码。请用 Calibre 转换为 EPUB 或 MOBI 后导入。"
            }
            compression = 2
        }
        require(compression == 1 || compression == 2) { "不支持的压缩方式：$compression" }

        // 【漏读末章修复】textRecordCount = 正文记录条数，正文位于 PDB 记录 1..textRecordCount
        // （记录 0 是 PalmDOC 头）。旧代码 limit=min(textRecordCount,numRecords) 后 `1 until limit`
        // 只取到 textRecordCount-1，恒丢最后一条正文记录；N=1 时一条都不读、整本空白。
        // +1 后上界为 textRecordCount，仍以 numRecords 夹紧防止越界。
        val limit = minOf(textRecordCount + 1, numRecords)
        val raw = ByteArrayOutputStream()
        for (i in 1 until limit) {
            val rec = record(i)
            if (rec.isEmpty()) continue
            val chunk = when (compression) {
                1 -> rec
                else -> palmDocDecompress(rec, 2, Int.MAX_VALUE)
            }
            raw.write(chunk)
        }
        val allBytes = raw.toByteArray()
        val take = minOf(allBytes.size, if (textLength > 0 && textLength <= Int.MAX_VALUE) textLength.toInt() else allBytes.size)
        val html = String(allBytes, 0, take, charset)
        val doc = Jsoup.parse(html)
        doc.select("script, style").remove()
        val plain = extractText(doc.body())
        val title = Jsoup.parse(fullName).text().trim()
        val chapters = splitChapters(plain)

        ParsedBook(
            format = targetFormat,
            title = title,
            author = author,
            chapters = chapters,
            wordCount = plain.length
        )
    }

    private fun readExthAuthor(rec0: ByteArray, charset: Charset): String {
        val headerLength = u32be(rec0, 20)
        val exthOffset = 16 + headerLength
        if (rec0.size < 132 || u32be(rec0, 16 + 112) and 0x40 == 0 || exthOffset + 12 > rec0.size) return ""
        if (String(rec0, exthOffset, 4, Charsets.US_ASCII) != "EXTH") return ""
        val count = u32be(rec0, exthOffset + 8)
        var pos = exthOffset + 12
        repeat(count) {
            if (pos + 8 > rec0.size) return ""
            val type = u32be(rec0, pos)
            val len = u32be(rec0, pos + 4)
            if (len < 8 || pos + len > rec0.size) return ""
            if (type == 100) return String(rec0, pos + 8, len - 8, charset).trim()
            pos += len
        }
        return ""
    }

    /**
     * PalmDOC (LZ77) 解压。
     * 【正文截断修复】旧实现用固定 data.size*3 输出缓冲：LZ77 匹配（0x80-0xBF）用 2 字节
     * 可产出最多 10 字节、压缩比达 5:1，高重复正文（整段重复字/空白填充）会超出 3 倍上限，
     * 循环 `n < out.size` 静默截断、尾部正文凭空消失。改为按 expected 预分配并支持按需扩容，
     * 彻底消除容量上限。LZ77 反查读取已解压字节，故扩容时必须保留已有内容。
     */
    private fun palmDocDecompress(data: ByteArray, start: Int, expected: Int): ByteArray {
        var out = ByteArray(
            if (expected in 1 until Int.MAX_VALUE) expected else (data.size.toLong() * 4).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        )
        var n = 0
        // 按需扩容：至少再容纳 need 字节，翻倍增长；上限保护防止恶意文件撑爆内存。
        fun ensure(need: Int) {
            if (n + need <= out.size) return
            val want = (n.toLong() + need).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            var cap = out.size.coerceAtLeast(256)
            while (cap < want) cap = (cap.toLong() * 2).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            out = out.copyOf(cap)
        }
        var i = start
        while (i < data.size) {
            val c = data[i++].toInt() and 0xFF
            when {
                c == 0 || c in 9..127 -> {
                    ensure(1); out[n++] = c.toByte()
                }
                c in 1..8 -> {
                    repeat(c) {
                        if (i >= data.size) return@repeat
                        ensure(1); out[n++] = data[i++]
                    }
                }
                c in 0x80..0xBF -> {
                    if (i >= data.size) break
                    val next = data[i++].toInt() and 0xFF
                    val distance = ((c and 0x3F) shl 5) or (next shr 3)
                    val length = (next and 0x07) + 3
                    if (distance == 0 || distance > n) continue
                    ensure(length)
                    val from = n - distance
                    repeat(length) { k -> out[n++] = out[from + (k % distance)] }
                }
                c >= 0xC0 -> {
                    ensure(2)
                    out[n++] = ' '.code.toByte()
                    out[n++] = (c xor 0x80).toByte()
                }
            }
        }
        return out.copyOf(n)
    }

    private fun extractText(element: org.jsoup.nodes.Element): String {
        val children = element.children().toList().filter { it.tagName() in blockTags }
        return if (children.isEmpty()) element.text().trim()
        else children.joinToString("\n\n") { extractText(it) }.replace(multiNewlineRe, "\n\n").trim()
    }

    private fun splitChapters(text: String): List<Chapter> {
        if (text.length < 200) return listOf(Chapter(0, "正文", ChapterKind.TEXT, text))
        val regex = Regex(
            """^\s*(第[零〇一二三四五六七八九十百千两0-9]+[章节回卷部篇集].{0,40}|Chapter\s+\d+.{0,40})\s*$""",
            RegexOption.MULTILINE
        )
        val matches = regex.findAll(text).toList()
        val ranges = if (matches.size in 2..500 && text.length / matches.size >= 400) {
            matches.mapIndexed { i, m ->
                m.range.first to (if (i + 1 < matches.size) matches[i + 1].range.first else text.length)
            }
        } else {
            val chunks = mutableListOf<Pair<Int, Int>>()
            var s = 0
            while (s < text.length) {
                val e = (s + 6000).coerceAtMost(text.length)
                chunks += s to e
                s = e
            }
            chunks
        }
        return ranges.mapIndexed { i, (s, e) ->
            val body = text.substring(s, e).trim()
            val title = if (matches.size in 2..500 && text.length / matches.size >= 400)
                matches[i].value.trim().take(40) else "第 ${i + 1} 页"
            Chapter(i, title.ifBlank { "第 ${i + 1} 章" }, ChapterKind.TEXT, body, charOffset = s)
        }
    }

    private fun u16be(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun u32be(b: ByteArray, off: Int): Int =
        (u16be(b, off) shl 16) or u16be(b, off + 2)
}
