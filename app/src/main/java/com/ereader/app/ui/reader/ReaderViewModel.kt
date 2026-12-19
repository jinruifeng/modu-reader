package com.ereader.app.ui.reader

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ereader.app.EReaderApp
import com.ereader.app.data.model.Book
import com.ereader.app.data.model.Bookmark
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Chapter
import com.ereader.app.data.model.PageMode
import com.ereader.app.data.model.ParsedBook
import com.ereader.app.data.model.ReadingSettings
import com.ereader.app.data.model.ReaderFont
import com.ereader.app.data.model.ReaderTheme
import com.ereader.app.parser.EpubParser
import com.ereader.app.parser.ParserFactory
import com.ereader.app.parser.PdfRendererHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderViewModel(
    application: Application,
    val bookId: Long
) : AndroidViewModel(application) {
    private val app = application as EReaderApp
    private val repository = app.container.repository

    val settings: StateFlow<ReadingSettings> = app.container.settings.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ReadingSettings()
    )

    private val _book = MutableStateFlow<Book?>(null)
    val book: StateFlow<Book?> = _book.asStateFlow()

    private val _parsed = MutableStateFlow<ParsedBook?>(null)
    val parsed: StateFlow<ParsedBook?> = _parsed.asStateFlow()

    /**
     * 正文是否全书解析完成。渐进打开时：首屏骨架先显示（false），后台补全后置 true。
     * 进度恢复/目录跳转/搜索/保存等依赖全局页号的操作需等待它为 true。
     * 缓存命中或非 EPUB 直接为 true。
     */
    private val _parseComplete = MutableStateFlow(false)
    val parseComplete: StateFlow<Boolean> = _parseComplete.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _chapterIndex = MutableStateFlow(0)
    val chapterIndex: StateFlow<Int> = _chapterIndex.asStateFlow()

    /** 进入阅读页时恢复的全书进度比例（0~1），来自 book.progress。消费后清零。 */
    private val _restoreFraction = MutableStateFlow<Float?>(null)
    val restoreFraction: StateFlow<Float?> = _restoreFraction.asStateFlow()

    /**
     * 一次性跳转目标：全书连续页序号。目录、书签、跨章跟随共用。
     * 全书连续分页后不再有"切章"概念，所有跳转都归一成"跳到第 N 页"。
     */
    private val _jumpPage = MutableStateFlow<Int?>(null)
    val jumpPage: StateFlow<Int?> = _jumpPage.asStateFlow()
    fun jumpToPage(page: Int) { _jumpPage.value = page.coerceAtLeast(0) }
    fun consumeJumpPage() { _jumpPage.value = null }

    /**
     * 【骨架跳转修复】目录/书签跳转的目标章号。骨架阶段 chapterStartPage 尚未就绪（值为 -1），
     * 直接用它算出的全局页会被固化为 0，等完整分页完成后跳到首页。改为同时记录章号，
     * 由 UI 在分页完成后用真实的 chapterStartPage[章号] 重新计算目标页，杜绝跳错。
     */
    private val _pendingJumpChapter = MutableStateFlow<Int?>(null)
    val pendingJumpChapter: StateFlow<Int?> = _pendingJumpChapter.asStateFlow()
    fun consumePendingJumpChapter() { _pendingJumpChapter.value = null }

    val bookmarks: StateFlow<List<Bookmark>> = repository.bookmarks(bookId).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    // ===== 节内搜索 =====
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /** 当前高亮的匹配序号（0 起）。 */
    private val _searchMatchIndex = MutableStateFlow(0)
    val searchMatchIndex: StateFlow<Int> = _searchMatchIndex.asStateFlow()

    // ===== 阅读时长会话：进入阅读页开始计时，退出结算 =====
    private var sessionStartTime: Long = 0L
    private var sessionCommitted = false

    fun markSessionStart() {
        if (sessionStartTime == 0L) {
            sessionStartTime = System.currentTimeMillis()
            sessionCommitted = false
        }
    }

    fun commitSession() {
        val start = sessionStartTime
        if (start != 0L && !sessionCommitted) {
            sessionCommitted = true
            // 【阅读时长丢失修复】本方法在 DisposableEffect.onDispose 里调用，退出阅读页时
            // ViewModel 即将被清理、viewModelScope 会被取消，用它会让 recordSession 协程
            // 来不及执行 → 本次阅读时长永久丢失。与 flushProgress 同理，改用独立作用域。
            progressWriteScope.launch {
                repository.recordSession(bookId, start, System.currentTimeMillis())
            }
        }
    }

    init {
        viewModelScope.launch {
            runCatching {
                val b = repository.getBook(bookId)
                    ?: throw IllegalStateException("图书不存在或已被移除")
                _book.value = b
                // 【骨架进度修复】记录打开时是否已有真实进度。骨架阶段（解析未完成）翻页时
                // 只有"新书/从头读"才允许用章号比例落进度；老书尚未恢复到真实位置，占位页
                // 的比例无意义，写入会覆盖真实进度，故必须区分。
                hadProgressAtOpen = b.progress > 0f
                val uri = Uri.parse(b.uriString)
                val startChapter = b.lastChapter.coerceAtLeast(0)

                // ===== 渐进打开（对齐主流阅读器）=====
                // 第一步：只解析结构 + 首屏几章，骨架其余章，立即显示文字。
                val progressive = ParserFactory.parseHead(app, uri, b.format, startChapter)
                applyParsed(progressive.book, b.lastChapter)
                if (progressive.book.chapters.isEmpty()) {
                    // 【句柄泄漏修复】parseHead 已打开 ZipFile 并交给 epubHead 持有；本分支
                    // 不会再进入后台 parseRest（其 finally 负责 close），若不主动关闭，
                    // 反复打开损坏/空章书会累积句柄，最终导致无法再打开任何书。
                    runCatching { progressive.epubHead?.archive?.close() }
                    error("未能解析出正文内容")
                }

                val head = progressive.epubHead
                if (head == null) {
                    // 缓存命中或非 EPUB：已是完整书，无后台阶段。
                    _parseComplete.value = true
                } else {
                    // 骨架首屏已可显示，立刻放开 loading，让用户看到文字。
                    _loading.value = false
                    // 第二步：后台补全剩余章节，成功后替换为完整书。
                    // 【根治「后段章节永远空白」】旧代码在 parseRest 失败/返回空时，
                    // 只把 parseComplete 置 true 却不替换 parsed —— 书永远停在骨架状态
                    // （只有首屏几章有正文，后面全空），且骨架分页被当完整结果缓存，
                    // 二次打开继续空白。现在：补全失败必须回退到同步全量 parse 兜底，
                    // 宁可这次慢一点，也绝不能让用户看到一本「只有开头几章」的残书。
                    launch(Dispatchers.IO) {
                        val full = runCatching { ParserFactory.parseRest(app, uri, b.format, head) }
                            .getOrNull()
                            ?.takeIf { it.chapters.isNotEmpty() }
                            ?: runCatching { ParserFactory.parse(app, uri, b.format) }.getOrNull()
                        withContext(Dispatchers.Main) {
                            // 【门闩兜底】必须用 withContext 而非内层 launch：内层 launch 的 Job 未被
                            // 外层作用域跟踪，applyParsed 一旦抛异常，_parseComplete 永不置位且异常被
                            // 静默吞掉，UI 永久卡在"页码统计中"。改为同作用域内 runCatching，任何
                            // 失败都收敛到明确错误态，绝不留下悬空的解析门闩。
                            runCatching {
                                if (full != null && full.chapters.isNotEmpty()) {
                                    // 后台补全只替换正文与字数前缀，不重置章号/恢复信号。
                                    applyParsed(full, b.lastChapter, restoreState = false)
                                    _parseComplete.value = true
                                } else {
                                    // 【双失败根治】parseRest 与同步兜底都失败：绝不能置 parseComplete=true——
                                    // 那会把"只有首屏正文、后面空章"的骨架书当完整书，isSkeleton 判定失效后
                                    // 后续章节变成永久空白页，用户无从感知。改为明确报错，走错误页提示，
                                    // 引导用户重新打开/检查文件，比静默展示残书更诚实、可恢复。
                                    _error.value = "本书正文加载失败，请重新打开或检查文件是否完整"
                                }
                            }.onFailure {
                                _error.value = it.message ?: "本书正文加载失败"
                            }
                        }
                    }
                }
            }.onFailure { _error.value = it.message ?: "打开图书失败" }
            _loading.value = false
        }
    }

    /**
     * 应用一份解析结果：更新正文、字数前缀、当前章号、进度恢复信号。
     * @param restoreState 是否重置章号与进度恢复信号。骨架首屏为 true；后台补全必须为 false——
     *  此时恢复信号可能已被 UI 消费并跳转到新位置，若再次塞回打开时的旧 progress，
     *  一旦 Activity 重建（旋转屏/内存回收）导致 UI 的 restored 门闩重置，就会跳回旧位置，
     *  覆盖用户已读到的新进度。后台补全只需换正文数据，不得碰这两个状态。
     */
    private fun applyParsed(result: ParsedBook, lastChapter: Int, restoreState: Boolean = true) {
        _parsed.value = result
        chapterCharPrefix = IntArray(result.chapters.size + 1)
        result.chapters.forEachIndexed { i, ch ->
            chapterCharPrefix[i + 1] = chapterCharPrefix[i] + ch.text.length
        }
        if (!restoreState) return
        _chapterIndex.value = lastChapter.coerceIn(0, result.chapters.lastIndex.coerceAtLeast(0))
        // 全书连续分页：直接用 books.progress（全书比例）恢复全局页位置。
        if (result.chapters.isNotEmpty()) {
            val b = _book.value
            if (b != null && b.progress > 0f) _restoreFraction.value = b.progress.coerceIn(0f, 1f)
        }
    }

    fun currentChapter(): Chapter? = parsed.value?.chapters?.getOrNull(_chapterIndex.value)

    /** 各章起始处累计字数（长度 = 章数+1，末元素为全书总字数）。 */
    private var chapterCharPrefix: IntArray = IntArray(1)

    /** 全书正文总字数。 */
    fun totalChars(): Int = chapterCharPrefix.lastOrNull() ?: 0

    /**
     * 当前阅读位置对应的全书累计字数：前序章节字数 + 本章按翻页比例估算的字数。
     * 用于页脚显示「已读字数 / 总字数」（主流阅读器风格）。
     */
    fun readingChars(chapterIndex: Int, fractionInChapter: Float): Int {
        val prefix = chapterCharPrefix
        if (prefix.size < 2) return 0
        val ci = chapterIndex.coerceIn(0, prefix.size - 2)
        val chapterLen = prefix[ci + 1] - prefix[ci]
        return prefix[ci] + (chapterLen * fractionInChapter.coerceIn(0f, 1f)).toInt()
    }

    /** 阅读页已按 restoreFraction 定位到全局页后调用，避免重复恢复。 */
    fun consumeRestore() { _restoreFraction.value = null }

    /**
     * 设置当前章节号（由阅读页根据当前全局页所属章实时回写）。
     * 仅用于目录高亮、定位等展示目的，翻页本身由全局页驱动，与它无关。
     */
    fun setChapter(index: Int) {
        val size = parsed.value?.chapters?.size ?: return
        // size=0（空章书）时 coerceIn(0,-1) 会抛 IllegalArgumentException，直接返回。
        if (size <= 0) return
        _chapterIndex.value = index.coerceIn(0, size - 1)
    }

    private var progressJob: kotlinx.coroutines.Job? = null

    /**
     * 【进度记忆修复】最新进度的内存快照。每次翻页都更新，退出时无条件落库。
     * 旧实现把参数写在 DisposableEffect(Unit) 的 onDispose 闭包里，捕获的是首次组合时的
     * pages（空）/ currentPageIndex（0），退出时 `if(pages.isNotEmpty())` 恒为 false，
     * flushProgress 根本不执行 → 最后读的位置从未写库 → 下次打开从头开始。
     * 现在参数始终由 saveProgress 推到本快照，退出只需 flush() 无参落库即可。
     */
    private data class ProgressSnapshot(val overall: Float, val chapter: Int, val pos: Int)
    @Volatile private var latestProgress: ProgressSnapshot? = null

    /**
     * 【骨架阶段进度修复】打开时是否已有真实进度（新书=false）。骨架阶段（全书解析未完成）
     * 翻页时只有新书允许记录位置；老书尚未恢复到真实位置，占位页比例无意义，不可写入覆盖。
     */
    @Volatile private var hadProgressAtOpen = false

    /**
     * 骨架阶段用户读到的章号（-1=未在骨架阶段翻过页）。完整分页完成后据此把用户迁移到
     * 该章的真实首页，避免"骨架 index 20 → 完整分页后变成第 20 页≈1%"的回首页错位。
     */
    @Volatile private var skeletonChapter: Int = -1
    fun consumeSkeletonChapter(): Int {
        val c = skeletonChapter
        skeletonChapter = -1
        return c
    }

    /**
     * 骨架阶段翻页时保存位置：用「章号 / 总章数」作为全书比例的近似（稳定，不随临时页数抖动），
     * 只写内存快照、不落库（restoredForSave 此时通常仍为 false），退出时由 flushProgress 落盘。
     * 仅对新书生效，避免覆盖老书真实进度。
     */
    fun saveSkeletonProgress(chapterIndex: Int, totalChapters: Int) {
        if (totalChapters <= 0) return
        val c = chapterIndex.coerceIn(0, totalChapters - 1)
        // 【根治"加载完跳到不知道哪"】骨架阶段用户主动翻页，就是明确的阅读意图，无论新旧书
        // 都要记录并迁移到该章真实位置。旧版对老书(hadProgressAtOpen)直接 return，导致骨架
        // 阶段翻的页在完整分页后被 restoreFraction 拉回打开时的旧位置——表现就是"翻着翻着
        // 自己跳回去/跳到不知道哪"。现在统一记录：完整分页完成后 restore effect 用该章号
        // 迁移到该章真实首页，用户翻到哪就从哪继续。
        skeletonChapter = c
        val overall = c.toFloat() / totalChapters.toFloat()
        latestProgress = ProgressSnapshot(overall, c, 0)
    }

    /**
     * 恢复完成门闩：恢复 effect 消费 restoreFraction 前，任何翻页回调都可能把 progress
     * 写成 0（骨架首屏 index=0），一旦落库就永久覆盖真实进度。故此期间只更新内存快照、
     * 不落库；恢复滚动到位后再 [markRestored] 打开落库闸门。
     */
    @Volatile private var restoredForSave = false
    /** 恢复固化的时间戳：用于识别"恢复同帧的陈旧0值写入"窗口。 */
    @Volatile private var sealTimeMs = 0L
    fun markRestored() { restoredForSave = true }

    /**
     * 【进度记忆根治】恢复定位完成后，立即把恢复到的位置作为权威进度写入内存快照 + 数据库。
     * 旧实现恢复后只 consumeRestore()，从不写库；随后"翻页保存 effect"因与恢复 effect 在
     * 同一帧启动，读到重组快照里的陈旧 currentPageIndex=0，把 progress 写成 0 覆盖真实位置，
     * 下次打开自然从头。这里在恢复到位时用恢复比例本身（权威值）直接落库，杜绝被 0 覆盖。
     */
    fun sealRestoredProgress(overall: Float, chapter: Int, chapterFraction: Float) {
        val o = overall.coerceIn(0f, 1f)
        val c = chapter.coerceAtLeast(0)
        val p = (chapterFraction.coerceIn(0f, 1f) * 1000).toInt()
        latestProgress = ProgressSnapshot(o, c, p)
        sealTimeMs = System.currentTimeMillis()
        progressJob?.cancel()
        restoredForSave = true
        progressWriteScope.launch {
            repository.updateProgress(bookId, o, c, p)
        }
    }

    /**
     * 保存阅读进度（全书连续分页口径）。
     * @param overallFraction 全书进度比例 = 当前全局页 /(总页数-1)，直接落 books.progress。
     * @param chapterIndex 当前全局页所属章节，用于目录高亮/定位起点。
     * @param chapterFraction 章内比例，落 lastPosition，供书签与定位。
     * 先同步更新内存快照（保底不丢），再 debounce 450ms 落库（恢复未完成时暂缓）。
     */
    fun saveProgress(overallFraction: Float, chapterIndex: Int, chapterFraction: Float) {
        val overall = overallFraction.coerceIn(0f, 1f)
        val chapter = chapterIndex.coerceAtLeast(0)
        val pos = (chapterFraction.coerceIn(0f, 1f) * 1000).toInt()
        // 【进度记忆根治】恢复刚固化后的极短窗口内，忽略"看起来像从头(≈0)"的写入。
        // 这是与恢复 effect 同帧启动的保存 effect 读到陈旧 currentPageIndex=0 所致，
        // 绝不能让它覆盖刚固化的真实进度。窗口过后（用户真实翻页/目录跳转）正常保存，
        // 因此不会误伤"用户主动往前翻书"的合法回退。
        val prev = latestProgress
        val inSealWindow = System.currentTimeMillis() - sealTimeMs < 800L
        if (inSealWindow && prev != null && prev.overall > 0.02f && overall < 0.02f) {
            return
        }
        latestProgress = ProgressSnapshot(overall, chapter, pos)
        progressJob?.cancel()
        // 恢复未完成时绝不落库，防止 0 覆盖真实进度；快照已在内存，恢复后会补写。
        if (!restoredForSave) return
        progressJob = viewModelScope.launch {
            kotlinx.coroutines.delay(450L)
            commitProgress()
        }
    }

    /** 将内存快照写入数据库（仅落最新一次，避免乱序覆盖）。 */
    private suspend fun commitProgress() {
        val snap = latestProgress ?: return
        repository.updateProgress(bookId, snap.overall, snap.chapter, snap.pos)
    }

    /**
     * 退出阅读页时无条件立即落盘：取消 debounce，用独立作用域保证即使 ViewModel 正在
     * 被清理也能写完（viewModelScope 此时可能已取消）。无参设计避免 onDispose 闭包
     * 捕获到首次组合的陈旧状态。
     */
    fun flushProgress() {
        progressJob?.cancel()
        val snap = latestProgress ?: return
        // 用新增的独立作用域落库，不依赖 viewModelScope 的存活。
        progressWriteScope.launch {
            repository.updateProgress(bookId, snap.overall, snap.chapter, snap.pos)
        }
    }

    /**
     * 独立于 viewModelScope 的作用域：退出阅读页时 viewModelScope 即将取消，进度/时长写入
     * 必须用本作用域才能写完。协程均为短命 IO，执行完即释放；作用域对象随 ViewModel 一起
     * 回收，不 cancel 是刻意的——cancel 会中断 onDispose 刚 launch 的写库协程导致进度丢失。
     */
    private val progressWriteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun addBookmark(chapterIndex: Int, fraction: Float, excerpt: String) {
        viewModelScope.launch {
            repository.addBookmark(
                Bookmark(
                    bookId = bookId,
                    chapterIndex = chapterIndex.coerceAtLeast(0),
                    position = (fraction.coerceIn(0f, 1f) * 1000).toInt(),
                    excerpt = excerpt.take(80)
                )
            )
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch { repository.deleteBookmark(bookmark) }
    }

    /** 书签跳转：把书签的章号与章内比例换算成全局页后发出跳转信号（换算在阅读页完成）。 */
    fun jumpToBookmark(bookmark: Bookmark, globalPage: Int) {
        val size = parsed.value?.chapters?.size ?: 0
        // 空章书无目录可高亮，仍允许按全局页跳转，但跳过章号写入避免 coerceIn(0,-1) 崩溃。
        if (size > 0) _chapterIndex.value = bookmark.chapterIndex.coerceIn(0, size - 1)
        jumpToPage(globalPage)
    }

    /** 目录跳转：跳到目标章首页对应的全局页。 */
    fun jumpToChapter(index: Int, globalPage: Int) {
        val size = parsed.value?.chapters?.size ?: return
        if (size <= 0) return
        val c = index.coerceIn(0, size - 1)
        _chapterIndex.value = c
        _pendingJumpChapter.value = c
        jumpToPage(globalPage)
    }

    // ===== 节内搜索 =====
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        _searchMatchIndex.value = 0
    }

    /** 在当前章节文本中查找匹配，返回每个匹配落在第几段（paragraph index）与段内字符下标。 */
    fun searchInChapter(query: String): List<Pair<Int, Int>> {
        if (query.isBlank()) return emptyList()
        val text = currentChapter()?.text ?: return emptyList()
        val result = mutableListOf<Pair<Int, Int>>()
        var from = 0
        while (true) {
            val idx = text.indexOf(query, from, ignoreCase = true)
            if (idx < 0) break
            result.add(idx to (idx + query.length))
            from = idx + query.length
        }
        return result
    }

    /** 把字符区间映射为段落索引，供 UI 滚动定位。 */
    fun paragraphIndexFor(charStart: Int): Int {
        val text = currentChapter()?.text ?: return 0
        val paragraphs = text.split(Regex("\n\\s*\n"))
        var acc = 0
        paragraphs.forEachIndexed { i, p ->
            val end = acc + p.length
            if (charStart < end + 2) return i
            acc = end + 2
        }
        return paragraphs.lastIndex.coerceAtLeast(0)
    }

    fun setSearchMatchIndex(index: Int) { _searchMatchIndex.value = index }

    fun resolvePageImage(context: Context, chapter: Chapter): String? {
        if (chapter.pages.isNotEmpty()) return chapter.pages.first()
        val b = _book.value ?: return null
        return if (b.format == BookFormat.PDF) {
            runCatching { PdfRendererHelper.ensurePage(context, Uri.parse(b.uriString), chapter.index) }.getOrNull()
        } else null
    }

    /**
     * 【省电/提速】扫描版 PDF 批量渲染：一次 openFD + 一个 PdfRenderer 渲染全书缺失页，
     * 替代逐章 ensurePage（每页都重新打开并解析整本 PDF）。已缓存页零开销。
     * 非 PDF 返回 null，调用方回退到原有逐章逻辑。
     */
    fun resolvePageImages(context: Context, count: Int): Map<Int, String>? {
        val b = _book.value ?: return null
        return if (b.format == BookFormat.PDF) {
            runCatching { PdfRendererHelper.ensurePages(context, Uri.parse(b.uriString), count) }.getOrNull()
        } else null
    }

    fun updateTheme(theme: ReaderTheme) {
        viewModelScope.launch { app.container.settings.setTheme(theme) }
    }

    fun updateFontSize(value: Float) {
        viewModelScope.launch { app.container.settings.setFontSize(value) }
    }

    fun updateFont(font: ReaderFont) {
        viewModelScope.launch { app.container.settings.setFont(font) }
    }

    /** 先写字体文件名再切到自定义字体，避免中间态出现 font=CUSTOM 但文件名还是旧的导致回退。 */
    fun updateCustomFont(fileName: String) {
        viewModelScope.launch {
            app.container.settings.setCustomFontName(fileName)
            app.container.settings.setFont(ReaderFont.CUSTOM)
        }
    }

    fun updateFontWeight(value: Int) {
        viewModelScope.launch { app.container.settings.setFontWeight(value) }
    }

    fun updateLineHeight(value: Float) {
        viewModelScope.launch { app.container.settings.setLineHeight(value) }
    }

    fun updateBrightness(value: Float) {
        viewModelScope.launch { app.container.settings.setBrightness(value) }
    }

    fun updatePageMode(mode: PageMode) {
        viewModelScope.launch { app.container.settings.setPageMode(mode) }
    }

    fun updateVolumeTurn(value: Boolean) {
        viewModelScope.launch { app.container.settings.setVolumeKeyTurn(value) }
    }

    fun updateKeepAwake(value: Boolean) {
        viewModelScope.launch { app.container.settings.setKeepScreenOn(value) }
    }

    fun updateIndent(value: Boolean) {
        viewModelScope.launch { app.container.settings.setParagraphIndent(value) }
    }

    fun updateShowFooter(value: Boolean) {
        viewModelScope.launch { app.container.settings.setShowFooter(value) }
    }
}
