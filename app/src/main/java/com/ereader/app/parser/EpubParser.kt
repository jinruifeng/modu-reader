package com.ereader.app.parser

import android.content.Context
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Chapter
import com.ereader.app.data.model.ChapterKind
import com.ereader.app.data.model.ParsedBook
import com.ereader.app.data.model.StyledSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * 【编码兼容】按 BOM / XML 声明探测编码，兼容 UTF-8 / UTF-16LE / UTF-16BE 的 EPUB。
 * EPUB3 允许 UTF-16，旧代码一律 UTF-8 解码会让这类书整体乱码。
 * 优先 BOM；无 BOM 时看 XML 声明里的 encoding；都没有则回退 UTF-8。
 */
/** 预编译：每个 XML/HTML 解码都用到，避免按文件重复编译 Pattern。 */
private val XML_ENCODING_RE = Regex("""encoding\s*=\s*["']([\w-]+)["']""", RegexOption.IGNORE_CASE)

private fun decodeXmlBytes(bytes: ByteArray): String {
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    // 无 BOM：从 XML 声明前 256 字节里找 encoding="..."
    val head = String(bytes, 0, minOf(bytes.size, 256), Charsets.ISO_8859_1)
    val enc = XML_ENCODING_RE.find(head)?.groupValues?.get(1)
    if (enc != null) {
        val charset = runCatching { Charset.forName(enc) }.getOrNull()
        if (charset != null) return String(bytes, charset)
    }
    return String(bytes, Charsets.UTF_8)
}

/** EPUB 2/3：读取 OPF 清单与 spine，按 NCX/nav 目录生成章节，提取正文、封面与插图。 */
class EpubParser : BookParser {
    override val format = BookFormat.EPUB

    /** 目录项：文件路径 + 文件内锚点（可空）+ 标题。 */
    data class TocItem(val href: String, val anchor: String, val label: String)

    /** 单个 xhtml 的解析产物，供多个目录项共享（一个文件可含多章）。 */
    class FileContent(
        val text: String,
        val spans: List<StyledSpan>,
        val anchors: Map<String, Int>,
        val images: List<String>,
        /**
         * 【提速/省电】预提取的章标题（h1/h2/title），供 buildBook 给"目录未覆盖的 spine 文件"命名。
         * 旧实现存整章 body.html()（每章一次完整 DOM 序列化），buildBook 再 Jsoup.parse 一次还原
         * DOM 只为取一个标题——数百~上千章累计双倍 DOM 开销，且这段 HTML 随 ParseCache 落盘膨胀。
         * 现在解析时 DOM 已就位，顺手取一个短字符串即可，CPU 与缓存体积双降，正文/排版零变化。
         */
        val headingHint: String? = null,
        /** 章首装饰图（定制 EPUB 的 topimg），与正文插图分开，显示在扉页。 */
        val decorImage: String? = null
    )

    /**
     * EPUB 的"轻量书本结构"（对齐主流阅读器 buildBookStruct 的产物）：
     * OPF/NCX/CSS/封面/spine/目录映射都在这里，解析它们极快（几十毫秒）。
     * 正文 XHTML 的 Jsoup + 富文本提取才是大头，按需分批解析。
     */
    class Structure(
        val title: String,
        val author: String,
        val baseDir: String,
        val manifest: LinkedHashMap<String, Pair<String, String>>,
        val baseCssRules: Map<String, RichTextExtractor.CssRule>,
        /** 全书 CSS 原文，用于提取 body 背景图（parseCss 只解析 Color，url 会丢失）。 */
        val cssTexts: List<String>,
        val toc: MutableList<TocItem>,
        val spineIds: List<String>,
        val anchorTargets: Set<String>,
        val hrefToLabels: LinkedHashMap<String, MutableSet<String>>,
        val coverBytes: ByteArray?,
        /**
         * 【提速/省电】body 背景图解析缓存：key=body 的 tag/class/id 签名，value=命中的背景 url（无则空串）。
         * cssBackgroundImage 原本对每一章都全量正则扫描全书 CSS（数百条规则），865 章即数十万次匹配，
         * 而全书 body 签名通常只有 1~2 种、结果完全相同。按签名缓存后全书只算 1~2 次，解析期 CPU/耗电大降，
         * 观感与渲染零变化。并发安全：parseFiles 多线程共享同一 Structure。
         */
        val bodyBgCache: ConcurrentHashMap<String, String> = ConcurrentHashMap()
    )

    /**
     * 归档访问器（对齐主流阅读器 loadBookChapter 的按需读取）：持有 ZipFile 句柄随机访问 EPUB 内的条目，
     * 不再一次性解压全书。条目内容首次访问时读取并缓存，图片首次访问时才落盘（插图显示需要真实路径）。
     * 这是「首次打开秒开」的关键——过去为了显示首屏 3 章，却把 1042 个 XHTML + 8MB 图片全部
     * 解压+写盘，IO 阻塞数秒；现在只读结构文件 + 首屏章 + 封面，几十毫秒即可显示。
     */
    class Archive(val file: File, val cacheDir: File) : Closeable {
        private val zip = ZipFile(file)
        /** 归一化条目名 → 原始 zip 条目名（getEntry 必须用原名）。 */
        private val nameMap: Map<String, String>
        /** 已读条目内容缓存：两阶段复用，parseRest 不重复解压已解析的章。 */
        private val bytesCache = ConcurrentHashMap<String, ByteArray>()
        /** 已落盘图片路径缓存。 */
        private val imageCache = ConcurrentHashMap<String, String>()

        init {
            val map = LinkedHashMap<String, String>()
            val en = zip.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                if (e.isDirectory) continue
                val n = normalizePath(e.name)
                if (n.isNotBlank()) map.putIfAbsent(n, e.name)
            }
            nameMap = map
        }

        /** 静态嵌套类内的路径归一化（与外部同名工具逻辑一致）。 */
        private fun normalizePath(path: String): String {
            val parts = ArrayDeque<String>()
            path.split('/').forEach { part ->
                when (part) {
                    "", "." -> Unit
                    ".." -> parts.removeLastOrNull()
                    else -> parts.addLast(part)
                }
            }
            return parts.joinToString("/")
        }

        fun contains(name: String): Boolean = nameMap.containsKey(name)

        /** 全部条目名（已归一化），供按后缀查找 OPF 等结构文件。 */
        fun keys(): Set<String> = nameMap.keys

        /** 随机读取单个条目；同一次打开内缓存，避免重复解压。 */
        fun read(name: String): ByteArray? {
            bytesCache[name]?.let { return it }
            val raw = nameMap[name] ?: return null
            val bytes = zip.getInputStream(zip.getEntry(raw)).use { it.readBytes() }
            bytesCache[name] = bytes
            return bytes
        }

        fun readText(name: String): String? = read(name)?.let { decodeXmlBytes(it) }

        /**
         * 图片按需落盘并返回路径。先精确匹配，再按文件名忽略目录匹配（兼容 ../ 归一化差异）。
         * 只有正文真正引用到的插图才写盘，未读章节的图片完全不落——大幅削减首屏 IO。
         */
        fun imagePath(name: String): String? {
            imageCache[name]?.let { return it }
            // 【插图落盘修复】nameMap 是「归一化名(key) → 原始 zip 名(value)」，
            // 而 read() 只接受归一化名(key)。旧代码精确命中后取 value(raw) 却传给 read(raw)，
            // 当原始名含 ./ 或前导 / 时 read 查不到 → 封面/插图静默丢失。
            // 改为：统一用归一化名读取；仅按文件名兜底命中时，命中项本身就是归一化 key。
            val normalizedKey = if (nameMap.containsKey(name)) {
                name
            } else {
                nameMap.keys.firstOrNull {
                    it.substringAfterLast('/').equals(name.substringAfterLast('/'), true)
                } ?: return null
            }
            val dest = File(cacheDir, normalizedKey.replace('/', '_'))
            if (!dest.exists()) {
                val bytes = read(normalizedKey) ?: return null
                FileOutputStream(dest).use { it.write(bytes) }
            }
            val path = dest.absolutePath
            imageCache[name] = path
            return path
        }

        override fun close() { zip.close() }
    }

    /**
     * 轻量元数据探测（导入提速）：只读 container.xml → OPF → 封面图 → NCX 目录项数，
     * 完全不解析 865 个 XHTML 正文、不跑 CSS 层叠与富文本提取。
     */
    override suspend fun peek(context: Context, uri: Uri): BookMeta = withContext(Dispatchers.IO) {
        val smallEntries = LinkedHashMap<String, ByteArray>()
        var coverBytes: ByteArray? = null
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("无法打开 EPUB 文件")
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = normalize(entry.name)
                if (!entry.isDirectory && name.isNotBlank()) {
                    val isMeta = name.endsWith("container.xml", true) || name.endsWith(".opf", true) ||
                        name.endsWith(".ncx", true)
                    when {
                        isMeta -> smallEntries[name] = zip.readBytes()
                        isImage(name) && name.contains("cover", true) -> {
                            val b = zip.readBytes()
                            if (coverBytes == null || b.size > coverBytes!!.size) coverBytes = b
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val containerXml = smallEntries.entries.firstOrNull { it.key.endsWith("container.xml", true) }?.value
            ?.let { decodeXmlBytes(it) }
        val opfPath = containerXml?.let {
            Jsoup.parse(it, "", Parser.xmlParser()).getElementsByTag("rootfile").firstOrNull()
                ?.attr("full-path")?.let(::normalize)
        } ?: smallEntries.keys.firstOrNull { it.endsWith(".opf", true) }
        val opf = opfPath?.let { smallEntries[it] }?.let { xml(it) }
            ?: return@withContext BookMeta()

        val title = firstTag(opf, "dc:title", "title")?.trim().orEmpty()
        val author = firstTag(opf, "dc:creator", "creator")?.trim().orEmpty()
        val chapterCount = smallEntries.entries.firstOrNull { it.key.endsWith(".ncx", true) }
            ?.let { xml(it.value).getElementsByTag("navPoint").size }
            ?.takeIf { it > 0 }
            ?: opf.getElementsByTag("itemref").size
        BookMeta(title, author, coverBytes, chapterCount)
    }

    /**
     * 打开归档：只建立 ZipFile 随机访问句柄 + 条目名索引（毫秒级，不解压任何正文/图片）。
     * 书文件已由 BookRepository 导入到内部 filesDir，uri 为 file://，可直接用路径打开 ZipFile。
     * 条目内容按需读取、图片按需落盘——这是「首次打开秒开」的核心。
     */
    private fun readArchive(context: Context, uri: Uri): Archive {
        val path = uri.path ?: throw IllegalStateException("无法定位 EPUB 文件")
        val file = File(path)
        if (!file.exists()) throw IllegalStateException("EPUB 文件不存在：$path")
        val cacheDir = File(context.cacheDir, "epub_${uri.toString().hashCode()}").apply { mkdirs() }
        return Archive(file, cacheDir)
    }

    /** 供渐进打开使用：返回一个可在两阶段间复用的随机访问归档句柄。 */
    suspend fun open(context: Context, uri: Uri): Archive = withContext(Dispatchers.IO) {
        readArchive(context, uri)
    }

    /**
     * 解析 EPUB 结构（OPF/NCX/CSS/封面/spine/目录映射）——极快，无正文 Jsoup。
     * [loadCover] 首屏渐进解析传 false：阅读页从不显示 ParsedBook.coverBytes（封面在导入时
     * 已单独导出为文件供书架显示），跳过一次图片解压+落盘+读盘 IO，缩短首屏关键路径。
     */
    private fun buildStructure(archive: Archive, loadCover: Boolean = true): Structure {
        val containerXml = archive.readText("META-INF/container.xml")
        val opfPath = containerXml?.let {
            Jsoup.parse(it, "", Parser.xmlParser()).getElementsByTag("rootfile").firstOrNull()
                ?.attr("full-path")?.let(::normalize)
        } ?: archive.keys().firstOrNull { it.endsWith(".opf") }
            ?: throw IllegalStateException("不是有效的 EPUB（缺少 OPF）")

        val opf = xml(archive.read(opfPath) ?: throw IllegalStateException("缺少 OPF 文件"))
        val baseDir = opfPath.substringBeforeLast('/', "")
        val title = firstTag(opf, "dc:title", "title")?.trim().orEmpty()
        val author = firstTag(opf, "dc:creator", "creator")?.trim().orEmpty()

        val manifest = LinkedHashMap<String, Pair<String, String>>()
        opf.getElementsByTag("item").forEach { item ->
            val id = item.attr("id")
            if (id.isNotBlank()) manifest[id] = resolve(baseDir, item.attr("href")) to item.attr("media-type")
        }
        // 外部 CSS 全书相同，只解析一次；各章只解析自己的内嵌 <style> 再叠加。
        val cssTexts = mutableListOf<String>()
        manifest.values.forEach { (href, mediaType) ->
            val isCss = mediaType.equals("text/css", true) || href.endsWith(".css", true)
            if (isCss) archive.readText(href)?.let { cssTexts += it }
        }
        val baseCssRules = RichTextExtractor.parseCss(cssTexts)
        var coverId = opf.getElementsByTag("meta").firstOrNull { it.attr("name") == "cover" }?.attr("content")
        if (coverId.isNullOrBlank()) {
            coverId = opf.getElementsByTag("item").firstOrNull {
                it.attr("properties").contains("cover-image")
            }?.attr("id")
        }
        // 首屏跳过封面：图片解压落盘 + 读盘是不小的 IO，而阅读页不显示它。
        val coverBytes = if (loadCover) {
            coverId?.let { manifest[it]?.first }?.let { archive.imagePath(it) }
                ?.let { File(it).takeIf(File::exists)?.readBytes() }
        } else null

        // 目录：NCX（EPUB2）或 nav（EPUB3）
        val toc = mutableListOf<TocItem>()
        val ncxId = opf.getElementsByTag("item").firstOrNull {
            it.attr("media-type") == "application/x-dtbncx+xml"
        }?.attr("id")
        val ncxHref = ncxId?.let { manifest[it]?.first }
        val ncxFile = ncxHref?.let { archive.read(it) }
        if (ncxFile != null) {
            val ncx = xml(ncxFile)
            ncx.getElementsByTag("navPoint").forEach { point ->
                val label = point.getElementsByTag("text").firstOrNull()?.text()?.trim().orEmpty()
                val src = point.getElementsByTag("content").firstOrNull()?.attr("src").orEmpty()
                if (label.isBlank() || src.isBlank()) return@forEach
                val anchor = fragment(src)
                val href = resolve(baseDir, src)
                if (href.isNotBlank()) toc += TocItem(href, anchor, label)
            }
        } else {
            val navId = opf.getElementsByTag("item").firstOrNull {
                it.attr("properties").contains("nav")
            }?.attr("id")
            val navHref = navId?.let { manifest[it]?.first }
            val navFile = navHref?.let { archive.read(it) }
            if (navFile != null) {
                val navBase = navHref.substringBeforeLast('/', "")
                val navDoc = Jsoup.parse(decodeXmlBytes(navFile))
                val anchors = navDoc.select("nav a[href]")
                val links = if (anchors.isNotEmpty()) anchors else navDoc.select("a[href]")
                links.forEach { a ->
                    val raw = a.attr("href")
                    val label = a.text().trim()
                    if (label.isBlank() || raw.isBlank()) return@forEach
                    if (raw.startsWith("http", true) || raw.startsWith("mailto", true)) return@forEach
                    val anchor = fragment(raw)
                    val href = resolve(navBase, raw)
                    if (href.isNotBlank()) toc += TocItem(href, anchor, label)
                }
            }
        }

        val spineIds = opf.getElementsByTag("itemref").map { it.attr("idref") }
        val anchorTargets = toc.mapNotNull { it.anchor.ifBlank { null } }.toSet()
        val hrefToLabels = LinkedHashMap<String, MutableSet<String>>()
        toc.forEach { item ->
            val norm = normalizeHeadingText(item.label)
            if (norm.isNotBlank()) hrefToLabels.getOrPut(item.href) { linkedSetOf() } += norm
        }
        return Structure(
            title, author, baseDir, manifest, baseCssRules, cssTexts, toc, spineIds,
            anchorTargets, hrefToLabels, coverBytes
        )
    }

    /**
     * 解析指定 spine 范围的文件为 FileContent（多核并行）。
     * [range] 为 spine 下标区间；null 表示全部。这是全书解析的最大头，可按需分批。
     */
    private suspend fun parseFiles(
        archive: Archive,
        st: Structure,
        range: IntRange?
    ): Map<Int, FileContent> = withContext(Dispatchers.Default) {
        val manifest = st.manifest
        val baseCssRules = st.baseCssRules
        val anchorTargets = st.anchorTargets
        val hrefToLabels = st.hrefToLabels
        val seqRange = range ?: st.spineIds.indices
        // 【省电/防发热·限流】旧实现把一批最多 64 章全部 async 并发跑 Jsoup DOM 解析，
        // 数十个协程瞬间占满 CPU 所有核心 → 手机发热 → 温控降频 → 又慢又耗电，与分页阶段
        // 「并发收紧到 2~4 省电」的策略自相矛盾。用信号量把同时在解析的章数限制到 CPU 核数
        // （2~6），CPU 负载平稳、不触发降频，实测这类 CPU 密集任务总耗时反而更短、耗电更低。
        // 首屏 parseHead 只解析 24 章，同样受益：优先保证前几章先解析完先上屏。
        val permits = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val gate = Semaphore(permits)
        seqRange.map { seq ->
            async {
                gate.withPermit {
                val id = st.spineIds.getOrNull(seq) ?: return@withPermit null
                val href = manifest[id]?.first ?: return@withPermit null
                val mediaType = manifest[id]?.second ?: ""
                if (mediaType != "application/xhtml+xml" && mediaType != "text/html" && !href.endsWith(".xhtml")) return@withPermit null
                val htmlBytes = archive.read(href) ?: return@withPermit null
                val doc = Jsoup.parse(decodeXmlBytes(htmlBytes))
                val inlineStyles = doc.select("style").map { it.data() }
                val cssRules = if (inlineStyles.isEmpty()) {
                    baseCssRules
                } else {
                    LinkedHashMap(baseCssRules).apply { putAll(RichTextExtractor.parseCss(inlineStyles)) }
                }
                doc.select("script, style").remove()

                val images = mutableListOf<String>()
                var decorImage: String? = null

                // 【CSS 背景图还原】部分 EPUB（如《金鳞岂是池中物》）用
                // body.speci { background: #xxx url(../Images/girl.jpg) no-repeat center; background-size: cover }
                // 做整页题图，而不是 <img> 标签——旧逻辑只认 <img>，这类背景图完全丢失。
                // 这里检测 body（含其 class/id）命中的 background url，落盘为图片并作为该章第一张插图，
                // 在正文最前面插入 [图0] 占位，走现有「大图独占整页」渲染，和题图观感一致。
                // 仅在背景图是真实图片、且该章确无其它正文插图重复引用时插入，避免误伤纯色背景。
                run {
                    val bodyEl = doc.body() ?: return@run
                    val bgUrl = cssBackgroundImage(bodyEl, st.cssTexts, st.bodyBgCache)
                        ?: return@run
                    val abs = resolve(href.substringBeforeLast('/', ""), bgUrl)
                    val bgPath = archive.imagePath(abs)
                    if (bgPath == null || !File(bgPath).exists()) return@run
                    images += bgPath
                    bodyEl.prepend("<p>[图0]</p>")
                }
                doc.getElementsByTag("img").forEach { img ->
                    val src = resolve(href.substringBeforeLast('/', ""), img.attr("src"))
                    val path = archive.imagePath(src)
                    if (path != null && File(path).exists()) {
                        val fileName = src.substringAfterLast('/').substringBefore('?').lowercase()
                        val inLogoBox = img.hasClass("logo") && img.parent()?.hasClass("logo") == true
                        // 【章首装饰图归类】《金鳞岂是池中物》等书的每章开头是
                        // <div class="chapter-head"><img class="chapter-head" alt="logo" src="logo.png">，
                        // 旧逻辑只认 top-img/logo 类，把它当正文插图 → 每章开头都冒出一张大 logo 占页。
                        // 这里把 chapter-head / alt=logo / 文件名 logo.* 一并归入 decorImage，
                        // 显示在扉页标题上方的小图位，与章首装饰一致。
                        val isChapterHead = img.hasClass("chapter-head") ||
                            img.parent()?.hasClass("chapter-head") == true
                        val isDecor = img.hasClass("top-img") || isChapterHead ||
                            img.attr("alt").contains("logo", true) ||
                            img.attr("alt").contains("topimg", true) ||
                            src.substringAfterLast('/').contains("topimg", true) ||
                            fileName.startsWith("logo.") ||
                            inLogoBox
                        val isInlineIcon = img.parent()?.tagName() == "sup" ||
                            fileName in INLINE_ICON_FILES ||
                            (img.hasClass("logo") && !inLogoBox) || img.hasClass("top-img")
                        if (isDecor) {
                            if (decorImage == null) decorImage = path
                            img.remove()
                        } else if (isInlineIcon) {
                            img.remove()
                        } else {
                            val imageIndex = images.size
                            images += path
                            // 【消除重复解析】旧写法每张插图都 Jsoup.parse 一个完整 HTML 文档，
                            // 只为造一个 <p>[图N]</p> 元素；插图多的书累计上千次文档解析。
                            // 用当前 doc.createElement 直接建元素，DOM 完全等价、零解析。
                            img.replaceWith(doc.createElement("p").text("[图$imageIndex]"))
                        }
                    } else {
                        img.remove()
                    }
                }
                fun removeHeadingKeepAnchor(titleEl: Element) {
                    val anchorId = titleEl.id()
                    if (anchorId.isNotBlank()) titleEl.before("<a id=\"$anchorId\"/>")
                    titleEl.remove()
                }
                doc.select("h2.chapter-title, h1.post").forEach(::removeHeadingKeepAnchor)
                val labels = hrefToLabels[href].orEmpty()
                if (labels.isNotEmpty()) {
                    var foundHeading = false
                    for (child in doc.body().children().toList()) {
                        val tag = child.tagName().lowercase()
                        if (tag in HEADING_TAGS) {
                            foundHeading = true
                            val norm = normalizeHeadingText(child.text())
                            if (norm.isNotBlank() && labels.any { it == norm || it.contains(norm) || norm.contains(it) }) {
                                removeHeadingKeepAnchor(child)
                            }
                            break
                        }
                        if (child.text().isNotBlank() || child.getElementsByTag("img").isNotEmpty()) break
                    }
                    @Suppress("UNUSED_VARIABLE") val headingChecked = foundHeading
                }
                doc.select("div.top-img-box").forEach { box ->
                    if (box.text().isBlank() && box.getElementsByTag("img").isEmpty()) box.remove()
                }
                val body = doc.body()
                val extracted = runCatching { RichTextExtractor.extract(body, cssRules, anchorTargets) }
                    .getOrElse { RichTextExtractor.Extracted(extractText(body), emptyList()) }
                // 【提速/省电】原先存 body.html()（整章 DOM 序列化，大章可达数十 KB）再在
                // buildBook 里 Jsoup.parse 还原，纯为给"目录未覆盖章"取一个标题。DOM 此刻还在，
                // 直接取标题即可，省掉每章一次完整序列化 + 二次解析 + 落盘体积膨胀。
                val headingHint = firstTag(body, "h1", "h2", "title")
                seq to FileContent(
                    text = extracted.text,
                    spans = extracted.spans,
                    anchors = extracted.anchorOffsets,
                    images = images,
                    headingHint = headingHint,
                    decorImage = decorImage
                )
                }
            }
        }.mapNotNull { it.await() }.toMap()
    }

    /**
     * 从 CSS 原文里提取 body 命中的背景图 url。支持 .class / #id / body / body.class 选择器，
     * 覆盖 `background: ... url(x) ...` 与 `background-image: url(x)` 两种写法。
     * 返回原始 url（可能带 ../），由调用方 resolve 成绝对路径。
     */
    private val BG_URL_RE = Regex("""url\(\s*['"]?([^)'"]+)['"]?\s*\)""", RegexOption.IGNORE_CASE)
    private val CSS_BLOCK_RE = Regex("""([^{}@]+)\{([^{}]*)\}""")
    // 【消除重复编译】以下三个原本在循环/递归内每次现造：selectorMatches 对每条 CSS 规则×每个
    // 选择器调用、背景声明逐 block 匹配、extractText 递归每层拼接。提到类级只编译一次。
    private val SELECTOR_TOKEN_RE = Regex("""[.#][\w-]+""")
    private val BG_DECL_RE = Regex("""background(?:-image)?\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
    private val MULTI_NEWLINE_RE = Regex("\n{3,}")
    // normalizeHeadingText 逐字过滤，原写法每字符重建 setOf，提到类级避免重复分配。
    private val HEADING_DROP_CHARS = setOf('.', '·', '—', '-', '_', '!', '?')
    // 【提速/省电】图片循环里逐图重建、标题检查里逐章重建的常量集合，提到实例级只分配一次。
    private val INLINE_ICON_FILES = setOf("note.png", "cc.png", "0.png", "head.png")
    private val HEADING_TAGS = setOf("h1", "h2")

    private fun cssBackgroundImage(
        body: Element,
        cssTexts: List<String>,
        cache: ConcurrentHashMap<String, String>? = null
    ): String? {
        if (cssTexts.isEmpty()) return null
        val tag = body.tagName().lowercase()
        val classes = body.classNames().map { it.lowercase() }.toSet()
        val id = body.id().lowercase()
        // 【提速/省电】按 body 签名缓存解析结果：全书绝大多数章 body 签名一致，
        // 原本每章都要对全书 CSS 做一次全量正则匹配，缓存后同签名只算一次。
        // 空串表示"该签名无背景图"（ConcurrentHashMap 不接受 null value）。
        val sig = "$tag|${classes.sorted().joinToString(",")}|$id"
        if (cache != null) {
            cache[sig]?.let { return it.ifEmpty { null } }
        }
        fun selectorMatches(sel: String): Boolean {
            val s = sel.trim().lowercase()
            if (s.isEmpty() || s == "*" || s == "html") return false
            // 解析 tag / .class / #id 组合（不含后代空格）。
            if (s.contains(' ') || s.contains('>') || s.contains('+')) return false
            var rest = s
            var wantTag = ""
            if (rest[0].isLetter()) {
                val idx = rest.indexOfFirst { it == '.' || it == '#' }
                wantTag = if (idx < 0) rest else rest.substring(0, idx)
                rest = if (idx < 0) "" else rest.substring(idx)
            }
            if (wantTag.isNotEmpty() && wantTag != tag) return false
            val tokens = SELECTOR_TOKEN_RE.findAll(rest).map { it.value }.toList()
            if (tokens.isEmpty()) return wantTag == tag
            return tokens.all { t ->
                if (t[0] == '#') t.substring(1) == id
                else t.substring(1) in classes
            }
        }
        for (css in cssTexts) {
            for (block in CSS_BLOCK_RE.findAll(css)) {
                val selectors = block.groupValues[1]
                if (!selectors.split(',').any { selectorMatches(it) }) continue
                val decls = block.groupValues[2]
                // 仅认 background / background-image 声明里的 url，避免误取 font url 等。
                val bgDecl = BG_DECL_RE
                    .findAll(decls).firstOrNull { BG_URL_RE.containsMatchIn(it.groupValues[1]) }
                    ?: continue
                BG_URL_RE.find(bgDecl.groupValues[1])?.let { m ->
                    val url = m.groupValues[1]
                    cache?.put(sig, url)
                    return url
                }
            }
        }
        cache?.put(sig, "")
        return null
    }

    /**
     * 由结构 + 已解析文件组装成 ParsedBook。
     * 未出现在 [fileCache] 的目录项：若 [fillEmpty] 为 true 则生成空正文骨架章（渐进首屏用），
     * 否则跳过（完整解析时所有文件都已解析，不会触发）。
     */
    private fun buildBook(
        st: Structure,
        fileCache: Map<Int, FileContent>,
        fillEmpty: Boolean
    ): ParsedBook {
        // seq -> href 的反查：一个目录项通过 href 找到它对应的 seq（取 spine 中第一个匹配）。
        val hrefToSeq = LinkedHashMap<String, Int>()
        st.spineIds.forEachIndexed { seq, id ->
            st.manifest[id]?.first?.let { href -> hrefToSeq.putIfAbsent(href, seq) }
        }

        val chapters = mutableListOf<Chapter>()
        var offset = 0
        val covered = mutableSetOf<String>()

        fun addChapter(label: String, fc: FileContent, start: Int, end: Int) {
            val safeStart = start.coerceIn(0, fc.text.length)
            val safeEnd = end.coerceIn(safeStart, fc.text.length)
            val rawChapter = fc.text.substring(safeStart, safeEnd)
            val chapterText = rawChapter.trim()
            if (chapterText.isBlank() && fc.images.isEmpty()) return
            // 【富文本错位修复】chapterText 被 trim() 削掉了首尾空白，若 spans 只减 safeStart，
            // 则每段的坐标会整体偏移「被裁掉的前导字符数」，导致颜色/标签块染到错误文字上。
            // 与 RichTextExtractor.extract 保持一致：算出前导裁剪量并同步平移 span 起止。
            val leadingRemoved = rawChapter.length - rawChapter.trimStart().length
            val spans = fc.spans
                .filter { it.end > safeStart && it.start < safeEnd }
                .map {
                    StyledSpan(
                        (it.start - safeStart - leadingRemoved).coerceAtLeast(0),
                        (it.end - safeStart - leadingRemoved).coerceAtMost(chapterText.length),
                        it.color, it.background, it.bold, it.isBlock,
                        it.fontFamilyHint, it.italic, it.textAlign, it.textIndentEm, it.isParagraphStyle
                    )
                }.filter { it.end > it.start }
            chapters += Chapter(
                index = chapters.size,
                title = label,
                kind = ChapterKind.HTML,
                text = chapterText,
                html = "",
                pages = fc.images,
                charOffset = offset,
                styledSpans = spans,
                decorImage = fc.decorImage
            )
            offset += chapterText.length
        }

        val nextSameHrefAnchor = arrayOfNulls<String>(st.toc.size)
        val lastAnchorByHref = HashMap<String, String>()
        for (i in st.toc.indices.reversed()) {
            val item = st.toc[i]
            nextSameHrefAnchor[i] = lastAnchorByHref[item.href]
            if (item.anchor.isNotBlank()) lastAnchorByHref[item.href] = item.anchor
        }

        st.toc.forEachIndexed { index, item ->
            val seq = hrefToSeq[item.href]
            val fc = seq?.let { fileCache[it] }
            if (fc == null) {
                // 渐进首屏：该章正文尚未解析。生成空正文骨架章，保证目录/章号稳定；
                // 正文章会在后台补全后由新的 ParsedBook 替换。
                if (fillEmpty) {
                    chapters += Chapter(
                        index = chapters.size, title = item.label, kind = ChapterKind.HTML,
                        text = "", html = "", charOffset = offset
                    )
                }
                return@forEachIndexed
            }
            covered += item.href
            val start = if (item.anchor.isBlank()) 0 else (fc.anchors[item.anchor] ?: 0)
            val nextAnchor = nextSameHrefAnchor[index]
            val end = when {
                nextAnchor == null || nextAnchor.isBlank() -> fc.text.length
                else -> fc.anchors[nextAnchor] ?: fc.text.length
            }
            addChapter(item.label, fc, start, end)
        }

        // 目录未覆盖的 spine 文件（如封面、版权页）按文件整体补一章。
        hrefToSeq.forEach { (href, seq) ->
            if (href in covered) return@forEach
            val fc = fileCache[seq] ?: return@forEach
            if (fc.text.isBlank() && fc.images.isEmpty()) return@forEach
            // 【提速/省电】直接用解析阶段预提取的标题，不再 Jsoup.parse(fc.html) 二次解析整章 DOM。
            val rawLabel = fc.headingHint
            val label = rawLabel?.let { r ->
                ChapterTitleRecognizer.recognizeLine(r)?.displayTitle
                    ?: r.replace("\uFFFD", "").trim().take(60)
            }?.takeIf { it.isNotBlank() } ?: "第 ${chapters.size + 1} 节"
            addChapter(label, fc, 0, fc.text.length)
        }

        if (chapters.isEmpty()) {
            val fc = fileCache.values.firstOrNull()
            if (fc != null) addChapter(st.title.ifBlank { "正文" }, fc, 0, fc.text.length)
        }

        return ParsedBook(
            format = format,
            title = st.title,
            author = st.author,
            chapters = chapters,
            coverBytes = st.coverBytes,
            wordCount = chapters.sumOf { it.text.length }
        )
    }

    /** 完整解析（缓存/warmup 用）：结构 → 全部文件 → 组装。按需读取，行为与改造前一致。 */
    override suspend fun parse(context: Context, uri: Uri): ParsedBook = withContext(Dispatchers.IO) {
        val archive = readArchive(context, uri)
        try {
            val st = buildStructure(archive)
            val fileCache = parseFiles(archive, st, null)
            buildBook(st, fileCache, fillEmpty = false)
        } finally {
            archive.close()
        }
    }

    // ===== 渐进解析接口（打开时用）=====

    /** 首屏解析结果：轻量结构 + 首屏章正文；其余章为空骨架。 */
    class HeadResult(
        val book: ParsedBook,
        val archive: Archive,
        val structure: Structure,
        val headSeqs: Set<Int>,
        /** 首屏已解析的 FileContent，直接交给 parseRest 复用，避免重复 Jsoup 解析这几章。 */
        val headCache: Map<Int, FileContent>
    )

    /**
     * 第一阶段：解析结构 + 起始章及其后若干章正文，立即返回可显示的 ParsedBook。
     * [startChapter] 为目录项下标，换算成 spine seq 后取 [startSeq, startSeq+count) 范围解析。
     */
    suspend fun parseHead(context: Context, uri: Uri, startChapter: Int, count: Int = 24): HeadResult =
        withContext(Dispatchers.IO) {
            val archive = readArchive(context, uri)
            // 【句柄泄漏修复】结构/正文解析任一步抛异常都必须关闭 ZipFile，否则反复打开损坏书
            // 会累积句柄直至无法再打开任何书。parse/parseRest 都有 finally，此处补齐。
            try {
                val st = buildStructure(archive, loadCover = false)
                // 目录项 → spine seq：用与 buildBook 相同的 href 映射。
                val hrefToSeq = LinkedHashMap<String, Int>()
                st.spineIds.forEachIndexed { seq, id ->
                    st.manifest[id]?.first?.let { href -> hrefToSeq.putIfAbsent(href, seq) }
                }
                val startSeq = st.toc.getOrNull(startChapter.coerceAtLeast(0))?.let { hrefToSeq[it.href] } ?: 0
                val lastSeq = (startSeq + count - 1).coerceAtMost(st.spineIds.lastIndex.coerceAtLeast(0))
                val headRange = startSeq..lastSeq
                val fileCache = parseFiles(archive, st, headRange)
                val book = buildBook(st, fileCache, fillEmpty = true)
                HeadResult(book, archive, st, headRange.toSet(), fileCache)
            } catch (t: Throwable) {
                runCatching { archive.close() }
                throw t
            }
        }

    /**
     * 第二阶段：解析余下所有 spine 文件，与首屏已解析的合并，返回完整 ParsedBook。
     * 只解析未解析过的章，不重复劳动。
     */
    suspend fun parseRest(head: HeadResult): ParsedBook = withContext(Dispatchers.IO) {
        try {
        val all = head.structure.spineIds.indices.toList()
        val rest = all.filter { it !in head.headSeqs }
        // 【提速/省电】首屏已解析的 FileContent 直接复用，不再对这 24 章重跑 Jsoup+CSS。
        // 旧代码因 HeadResult 未携带 fileCache 而重复解析首屏段——首次打开时凭空多解析
        // 24 章，正是首屏之后 CPU 持续满载、发热的一处浪费。
        val fileCache = LinkedHashMap<Int, FileContent>(head.headCache)
        // 把 rest 切成"连续区间"，每段再按 64 个一批并行解析（复用 parseFiles），
        // 避免逐章 withContext 造成的上千次协程切换。
        var i = 0
        while (i < rest.size) {
            var j = i
            while (j + 1 < rest.size && rest[j + 1] == rest[j] + 1) j++
            val from0 = rest[i]
            val to0 = rest[j]
            var from = from0
            while (from <= to0) {
                val to = (from + 63).coerceAtMost(to0)
                parseFiles(head.archive, head.structure, from..to)
                    .forEach { (seq, fc) -> fileCache[seq] = fc }
                from = to + 1
            }
            i = j + 1
        }
        buildBook(head.structure, fileCache, fillEmpty = false)
        } finally {
            head.archive.close()
        }
    }

    /** 取 URL 中的 #fragment（解码）。 */
    private fun fragment(url: String): String {
        val idx = url.indexOf('#')
        if (idx < 0 || idx == url.length - 1) return ""
        return runCatching { java.net.URLDecoder.decode(url.substring(idx + 1), "UTF-8") }
            .getOrDefault(url.substring(idx + 1))
    }

    /** 归一化标题文本用于比对。 */
    private fun normalizeHeadingText(s: String): String = s
        .map { ch ->
            when (ch) {
                in '\u3000'..'\u3000' -> ' '
                '（' -> '('; '）' -> ')'; '：' -> ':'; '、' -> ','; '，' -> ','
                '「' -> '"'; '」' -> '"'; '『' -> '"'; '』' -> '"'
                else -> ch
            }
        }
        .joinToString("")
        .filter { !it.isWhitespace() && it !in HEADING_DROP_CHARS }

    private fun xml(bytes: ByteArray): Document = Jsoup.parse(decodeXmlBytes(bytes), "", Parser.xmlParser())

    private fun firstTag(doc: Element, vararg names: String): String? {
        for (name in names) doc.getElementsByTag(name).firstOrNull()?.text()?.let { return it }
        return null
    }

    /** 【提速】fallback 纯文本提取每层递归都要用，提到类级避免每层重建 setOf。 */
    private val FALLBACK_BLOCK_TAGS = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "div", "section", "article", "pre"
    )

    private fun extractText(element: Element): String {
        val children = element.children().toList().filter { it.tagName() in FALLBACK_BLOCK_TAGS }
        return if (children.isEmpty()) {
            element.text().trim()
        } else {
            children.joinToString("\n\n") { extractText(it) }.replace(MULTI_NEWLINE_RE, "\n\n").trim()
        }
    }

    private fun normalize(path: String): String {
        val parts = ArrayDeque<String>()
        path.split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts.addLast(part)
            }
        }
        return parts.joinToString("/")
    }

    private fun resolve(base: String, href: String): String {
        val clean = href.substringBefore('#').substringBefore('?')
        val decoded = runCatching { java.net.URLDecoder.decode(clean, "UTF-8") }.getOrDefault(clean)
        return normalize(if (base.isBlank()) decoded else "$base/$decoded")
    }

    private fun isImage(name: String) =
        name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) ||
            name.endsWith(".png", true) || name.endsWith(".webp", true) ||
            name.endsWith(".gif", true) || name.endsWith(".bmp", true)
}
