package com.ereader.app.parser

import android.content.Context
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 导入时需要的轻量元数据——书架只展示这些，无需解析全书正文。
 * 对齐主流阅读器「导入时只建轻量书本结构、正文按章加载」的思路：导入秒级完成，
 * 正文全量解析延后到首次打开（并在后台预热写缓存），避免导入卡在 865 章 Jsoup 解析上。
 */
data class BookMeta(
    val title: String = "",
    val author: String = "",
    val coverBytes: ByteArray? = null,
    val chapterCount: Int = 0
)

interface BookParser {
    val format: BookFormat
    suspend fun parse(context: Context, uri: Uri): ParsedBook

    /**
     * 轻量元数据探测：只读文件头/目录，不解析正文。默认走完整 parse（TXT/PDF/CBZ/MOBI
     * 本身很快），EPUB 重写为只读 OPF/NCX（865 章全量 Jsoup 解析是导入慢的主因）。
     */
    suspend fun peek(context: Context, uri: Uri): BookMeta {
        val p = parse(context, uri)
        return BookMeta(p.title, p.author, p.coverBytes, p.chapters.size)
    }
}

/**
 * 渐进打开的首屏结果。
 * [book] 可立即显示（EPUB 为骨架 + 首屏章正文；其他格式为完整书）。
 * [epubHead] 非空表示还有后台补全阶段，打开完成后应调用 [ParserFactory.parseRest]。
 */
data class ProgressiveBook(
    val book: ParsedBook,
    val epubHead: EpubParser.HeadResult? = null
)

object ParserFactory {
    fun parserFor(format: BookFormat): BookParser = when (format) {
        BookFormat.TXT -> TxtParser()
        BookFormat.EPUB -> EpubParser()
        BookFormat.PDF -> PdfParser()
        BookFormat.CBZ -> CbzParser()
        BookFormat.MOBI -> MobiParser(BookFormat.MOBI)
        BookFormat.AZW3 -> MobiParser(BookFormat.AZW3)
        BookFormat.UNKNOWN -> throw IllegalArgumentException("未知图书格式")
    }

    /**
     * 统一解析入口：先查落盘缓存（导入时写入，打开时命中），命中直接返回，秒开；
     * 未命中才真正解析并回填缓存。消除「导入解析一次 + 打开再解析一次」的重复全量劳动。
     */
    suspend fun parse(context: Context, uri: Uri, format: BookFormat): ParsedBook =
        withContext(Dispatchers.IO) {
            // 【主线程卡顿修复】ParseCache.get/put 是 Java 对象序列化/反序列化（百万字书数 MB、数十万对象），
            // 必须在 IO 线程。parseHead 非 EPUB 分支与后台兜底都可能从主线程/任意协程进来，统一在此切 IO，
            // 避免首次打开非 EPUB 时磁盘反序列化卡 UI。各 parser.parse() 内部自带的 withContext(IO) 嵌套无害。
            ParseCache.get(context, uri, format)?.let { return@withContext it }
            val result = parserFor(format).parse(context, uri)
            ParseCache.put(context, uri, format, result)
            result
        }

    /**
     * 渐进打开第一步：优先返回可立即显示的书。
     *
     * 【二次打开秒开的关键】EPUB 不再先反序列化整本 ParseCache（那是 36MB / 数十万对象的
     * Java 序列化大对象，手机上反序列化 1~3 秒，比重新按需解析首屏还慢，正是"二次打开慢"的
     * 元凶）。改为与首次打开完全相同的渐进路径：ZipFile 随机访问只读结构 + 首屏几章，
     * 毫秒级返回可显示文本；全书在后台 parseRest 补全。缓存仅保留给 parseRest 完成后写入，
     * 供目录/搜索/进度跳转等需要全书数据的场景复用，绝不在打开首屏的主路径上读取。
     * - EPUB：parseHead 只解析结构 + 首屏几章，骨架其余章，极快返回。
     * - 其他格式：本身很快，仍走缓存命中 / 完整 parse。
     */
    suspend fun parseHead(
        context: Context, uri: Uri, format: BookFormat, startChapter: Int
    ): ProgressiveBook {
        if (format == BookFormat.EPUB) {
            // 【二次打开秒开·零成本通道】同进程内已解析过的书，内存命中直接返回完整书：
            // 跳过 parseHead 结构+首屏章 Jsoup 解析、骨架首屏分页、parseRest 磁盘反序列化，
            // 切书返回时真正瞬间打开且零 CPU/IO。
            ParseCache.getIfMemory(uri, format)?.let { cached ->
                if (cached.chapters.isNotEmpty()) return ProgressiveBook(cached)
            }
            // 【二次打开·磁盘直达通道·根治"切书回来又重新解析"】
            // 旧逻辑内存 miss 后无条件走 parseHead 骨架首屏：解析结构+24 章 → 显示"正在排版"占位页
            // → 后台 parseRest 再读磁盘缓存反序列化 → 跳变到完整书 → 全书重新分页。用户看到的就是
            // "明明解析过、再进来还要等、还跳一下"。若磁盘已有上次解析好的完整书（绝大多数二次打开
            // 都属于此），这里直接在 IO 线程反序列化整本返回，跳过骨架阶段与后台二次分页，一次到位、
            // 无跳变。只有磁盘也无缓存（首次打开）才走渐进骨架路径，保持首屏毫秒级呈现。
            withContext(Dispatchers.IO) {
                ParseCache.get(context, uri, format)?.let { cached ->
                    if (cached.chapters.isNotEmpty()) return@withContext ProgressiveBook(cached)
                }
                null
            }?.let { return it }
            val parser = parserFor(format) as EpubParser
            val head = parser.parseHead(context, uri, startChapter)
            return ProgressiveBook(head.book, head)
        }
        // 走 parse()：其内部已统一切到 IO 线程做缓存读写，避免主线程 Java 序列化卡顿。
        return ProgressiveBook(parse(context, uri, format))
    }

    /**
     * 渐进打开第二步：后台补全 EPUB 剩余章节，返回完整书。
     *
     * 【省电/不发热核心】先查完整解析缓存：
     * - 命中：直接反序列化复用，彻底跳过全书 Jsoup+CSS 全量重解析（数百~上千章 DOM 重建
     *   是 CPU 满载、发热、耗电的真正根源）。首屏秒开靠独立分页缓存，与本步骤互不干扰；
     *   本步骤只服务目录/搜索/字数统计等低频操作，在 IO 线程进行、不阻塞 UI。
     * - 未命中：才真正全量解析一次，并把结果写回缓存，供此后每次打开复用。
     * 这样全书解析从「每次打开都跑」降为「仅首次一次」，根治发热与重复劳动。
     *
     * 非 EPUB（epubHead=null）无需调用，直接返回 null。
     */
    suspend fun parseRest(context: Context, uri: Uri, format: BookFormat, head: EpubParser.HeadResult): ParsedBook? {
        val parser = parserFor(format) as? EpubParser ?: return null
        // 缓存命中：完整书直接复用，跳过全量 Jsoup 解析。
        ParseCache.get(context, uri, format)?.let { cached ->
            if (cached.chapters.isNotEmpty()) {
                // parseHead 持有的 ZipFile/Archive 必须关闭，避免句柄泄漏（缓存命中不走 parseRest 的 finally）。
                runCatching { head.archive.close() }
                return cached
            }
        }
        // 未命中：全量解析一次（parseRest 内部 finally 会关闭 archive），写回缓存供后续复用。
        val full = parser.parseRest(head)
        if (full.chapters.isNotEmpty()) {
            ParseCache.put(context, uri, format, full)
        }
        return full
    }

    /**
     * 导入用轻量探测：不解析正文、不写 ParseCache，秒级返回书架所需元数据。
     * 正文的全量解析交给首次打开（ParserFactory.parse），并可后台预热。
     */
    suspend fun peek(context: Context, uri: Uri, format: BookFormat): BookMeta =
        parserFor(format).peek(context, uri)

    /**
     * 后台预热：提前全量解析并写 ParseCache，让首次打开也能命中缓存秒开。
     * 【EPUB 跳过·按需解析更省电】EPUB 首屏由 parseHead 毫秒级呈现。若在导入后预热，
     * 批量导入几十本时会并发全量解析上千章 + 序列化，造成持续发热/耗电，而用户往往只读
     * 其中几本。改为「按需」：第一次真正打开某本书时由 parseRest 全量解析一次并落盘，
     * 之后每次打开都命中缓存、不再跑 Jsoup 全量解析。既满足首屏秒开，又把一次性成本
     * 控制在用户确实要读的那本书上，整体最省电。
     * [uri] 必须是内部文件的 file:// URI（指纹稳定）。失败静默，不影响主流程。
     */
    suspend fun warmup(context: Context, uri: Uri, format: BookFormat) {
        if (format == BookFormat.EPUB) return
        runCatching {
            if (ParseCache.get(context, uri, format) == null) {
                ParseCache.put(context, uri, format, parserFor(format).parse(context, uri))
            }
        }
    }
}
