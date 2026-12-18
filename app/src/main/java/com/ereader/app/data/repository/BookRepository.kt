package com.ereader.app.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.ereader.app.data.db.BookDao
import com.ereader.app.data.db.DailyDuration
import com.ereader.app.data.model.Book
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.Bookmark
import com.ereader.app.data.model.ReadingSession
import com.ereader.app.parser.ParserFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

class BookRepository(
    private val context: Context,
    private val dao: BookDao
) {
    val books: Flow<List<Book>> = dao.observeBooks()

    // 【并行导入去重】批量导入是并行的，两本同 title/author/format 的书可能同时查重均为空、
    // 各自 insert 产生重复条目。用互斥锁保护「二次查重 + 入库」临界区，保证同批次只入一次。
    private val importMutex = Mutex()

    fun bookmarks(bookId: Long): Flow<List<Bookmark>> = dao.observeBookmarks(bookId)

    suspend fun getBook(id: Long): Book? = dao.getBook(id)

    fun getBookFile(book: Book): File = File(book.uriString.removePrefix("file://"))

    /** 导入本地图书：复制进应用内部空间以保证权限持久，解析元数据后入库。 */
    suspend fun importBook(uri: Uri, hintName: String? = null): Result<Book> = withContext(Dispatchers.IO) {
        var copiedFile: File? = null
        var coverFile: File? = null
        runCatching {
            val displayName = hintName ?: queryDisplayName(uri) ?: "book"
            var format = BookFormat.fromFileName(displayName)
            if (format == BookFormat.UNKNOWN) {
                format = BookFormat.fromMime(context.contentResolver.getType(uri))
            }
            require(format != BookFormat.UNKNOWN) { "不支持的格式：$displayName" }

            val file = copyToInternal(uri, displayName, format).also { copiedFile = it }
            val fileUri = Uri.fromFile(file)
            // 【导入提速】只做轻量元数据探测（EPUB 只读 OPF/NCX，几十毫秒），
            // 不再在导入时全量解析 865 章正文 + 序列化整本书——那是导入慢的主因。
            // 正文全量解析延后到首次打开，并在下方后台预热写缓存。
            val meta = ParserFactory.peek(context, fileUri, format)

            val title = meta.title.ifBlank { displayName.substringBeforeLast('.') }
            val existing = dao.allBooks().firstOrNull {
                it.title == title && it.author == meta.author && it.format == format
            }

            // 重复导入：复用已入库记录，删除刚复制的冗余文件，不产生孤儿副本
            if (existing != null) {
                file.delete()
                copiedFile = null
                return@runCatching existing
            }

            // 【封面串书修复】文件名必须用 UUID：批量导入是并行的（ShelfViewModel 里 async），
            // 旧代码用 System.currentTimeMillis()，两本书落在同一毫秒时文件名相同，后写覆盖先写，
            // 导致两本书的 coverPath 指向同一张图（如「从红月开始」与「九星毒奶」封面一样）。
            // UUID 保证每本书封面文件全局唯一，彻底杜绝撞名。
            val coverPath = meta.coverBytes?.let { bytes ->
                val dir = File(context.filesDir, "covers").apply { mkdirs() }
                val cover = File(dir, "cover_${UUID.randomUUID()}.jpg")
                FileOutputStream(cover).use { it.write(bytes) }
                coverFile = cover
                cover.absolutePath
            }

            // 锁内二次查重 + 入库：杜绝并行导入同书产生重复条目。
            // 返回 Pair(最终Book, 是否本协程真正新导入)，仅新导入才做后台预热。
            val (finalBook, isNew) = importMutex.withLock {
                val already = dao.allBooks().firstOrNull {
                    it.title == title && it.author == meta.author && it.format == format
                }
                if (already != null) {
                    // 另一协程已入库：删除本协程复制的书与封面，复用已有记录。
                    file.delete()
                    copiedFile = null
                    coverFile?.delete()
                    coverFile = null
                    already to false
                } else {
                    val book = Book(
                        title = title,
                        author = meta.author,
                        uriString = fileUri.toString(),
                        format = format,
                        coverPath = coverPath,
                        themeSeed = title.hashCode(),
                        addedAt = System.currentTimeMillis(),
                        chapterCount = meta.chapterCount,
                        fileSize = file.length()
                    )
                    val id = dao.insert(book)
                    book.copy(id = id) to true
                }
            }
            // 后台预热：导入已秒级返回，这里在 IO 线程提前全量解析并写 ParseCache，
            // 让用户随后打开时直接命中缓存秒开（失败静默，不影响书架）。
            if (isNew) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    ParserFactory.warmup(context, fileUri, format)
                }
            }
            finalBook
        }.onFailure {
            it.printStackTrace()
            // 解析/入库失败：清理已复制的书籍文件与已写出的封面，避免留下垃圾。
            // 封面在 dao.insert 之前写出，insert 抛异常时 coverPath 尚未入库，必须在此删除。
            copiedFile?.delete()
            coverFile?.delete()
        }
    }

    /**
     * 【封面串书自愈】修复历史版本因并行导入撞名导致的多本书共享同一封面文件。
     * 书架冷启动时调用一次：检出 coverPath 重复（非空）的书，为每本书从各自源文件重新
     * 提取封面、写入新的 UUID 文件并更新记录。无重复时零 IO 开销，不影响秒开。
     */
    suspend fun repairDuplicateCovers() = withContext(Dispatchers.IO) {
        val all = dao.allBooks()
        val duplicated = all.filter { !it.coverPath.isNullOrBlank() }
            .groupBy { it.coverPath }
            .filter { it.value.size > 1 }
        if (duplicated.isEmpty()) return@withContext
        val dir = File(context.filesDir, "covers").apply { mkdirs() }
        for ((_, books) in duplicated) {
            for (book in books) {
                runCatching {
                    val file = getBookFile(book)
                    if (!file.exists()) return@runCatching
                    val meta = ParserFactory.peek(context, Uri.fromFile(file), book.format)
                    val bytes = meta.coverBytes ?: return@runCatching
                    val cover = File(dir, "cover_${UUID.randomUUID()}.jpg")
                    FileOutputStream(cover).use { it.write(bytes) }
                    dao.update(book.copy(coverPath = cover.absolutePath))
                }
            }
        }
    }

    /** 把一本书移动到指定分组（""=未分组）。 */
    suspend fun setCategory(bookId: Long, category: String) {
        dao.getBook(bookId)?.let { dao.update(it.copy(category = category)) }
    }

    /** 所有已用过的分组名（去重、去空、按名称排序）。 */
    suspend fun allCategories(): List<String> = withContext(Dispatchers.IO) {
        dao.allBooks().map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    }

    suspend fun updateProgress(bookId: Long, progress: Float, chapter: Int, position: Int) {
        // 【卡顿根治】Room 的 suspend DAO 在调用方 dispatcher 执行；调用方 viewModelScope
        // 是 Main，高频翻页的数据库读写直接跑在主线程会拖慢界面。显式切 IO，主线程只做内存快照。
        // 【竞态根治】改用原子 UPDATE：恢复固化与翻页 debounce 两条作用域并发落库时，
        // 旧 getBook→copy→update 会互相覆盖进度、并把并发修改的分组字段写回旧值；
        // 原子 UPDATE 只写进度相关列、不读整行，彻底消除读-改-写竞态。
        withContext(Dispatchers.IO) {
            dao.updateProgress(
                bookId,
                progress.coerceIn(0f, 1f),
                chapter,
                position,
                System.currentTimeMillis()
            )
        }
    }

    suspend fun addBookmark(bookmark: Bookmark) = dao.insertBookmark(bookmark)

    suspend fun deleteBookmark(bookmark: Bookmark) = dao.deleteBookmark(bookmark)

    /** 导出全部书签/摘录为纯文本（Readest 式，本地生成，不联网）。 */
    suspend fun exportBookmarksAsText(): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        sb.appendLine("我的摘录 · 阅读笔记")
        sb.appendLine("导出时间：${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date())}")
        sb.appendLine()
        var total = 0
        for (book in dao.allBooks().sortedByDescending { it.lastReadAt }) {
            val list = dao.bookmarksOnce(book.id)
            if (list.isEmpty()) continue
            sb.appendLine("════════════════════════")
            sb.appendLine("《${book.title}》${if (book.author.isNotBlank()) "  ${book.author}" else ""}")
            sb.appendLine("════════════════════════")
            list.sortedBy { it.createdAt }.forEach { m ->
                total++
                sb.appendLine()
                sb.appendLine("【第 ${m.chapterIndex + 1} 章 · ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(m.createdAt))}】")
                if (m.excerpt.isNotBlank()) sb.appendLine(m.excerpt)
            }
            sb.appendLine()
        }
        if (total == 0) sb.appendLine("（暂无摘录）")
        else sb.insert(0, "共 $total 条摘录\n\n")
        sb.toString()
    }

    // ===== 阅读时长统计 =====

    // 【线程安全】SimpleDateFormat 非线程安全：recordSession(IO 并发)、todayString/readStats
    // 可能同时调用，共享实例会产出错误日期或抛 NumberFormatException 污染统计归属。用 ThreadLocal 隔离。
    private val dateFormat: ThreadLocal<SimpleDateFormat> =
        ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    fun todayString(): String = dateFormat.get()!!.format(java.util.Date())

    /** 记录一次阅读会话；时长过短（<3 秒）或异常过长（>12 小时）的忽略。 */
    suspend fun recordSession(bookId: Long, startTime: Long, endTime: Long) = withContext(Dispatchers.IO) {
        val duration = endTime - startTime
        if (duration < 3_000L || duration > 12 * 60 * 60 * 1000L) return@withContext
        // 【跨午夜归属修复】旧代码用 startTime 的日期归属整段时长，23:50→00:10 的会话
        // 全部计入前一天，"今日时长"少算。按本地午夜把会话切成多段，每段各归其日。
        val cal = java.util.Calendar.getInstance()
        var segStart = startTime
        while (segStart < endTime) {
            cal.timeInMillis = segStart
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            // 用 Calendar 加一天得到下一个本地午夜，避免夏令时地区固定 24h 偏差。
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            val nextMidnight = cal.timeInMillis
            val segEnd = minOf(endTime, nextMidnight)
            if (segEnd > segStart) {
                dao.insertSession(
                    ReadingSession(
                        bookId = bookId,
                        startTime = segStart,
                        durationMs = segEnd - segStart,
                        date = dateFormat.get()!!.format(java.util.Date(segStart))
                    )
                )
            }
            segStart = segEnd
        }
    }

    fun todayDuration(): Flow<Long> = dao.observeTodayDuration(todayString())

    fun totalDuration(): Flow<Long> = dao.observeTotalDuration()

    fun bookDuration(bookId: Long): Flow<Long> = dao.observeBookDuration(bookId)

    fun dailyDurations(fromDate: String): Flow<List<DailyDuration>> = dao.observeDailyDurations(fromDate)

    fun readingDays(): Flow<Int> = dao.observeReadingDays()

    fun sessionCount(): Flow<Int> = dao.observeSessionCount()

    /** 阅读统计一次性快照：5 项查询并发执行，设置页进入时读一次即可，返回后即释放 Room 监听。 */
    suspend fun readStats(fromDate: String): ReadingStats = withContext(Dispatchers.IO) {
        coroutineScope {
            val today = async { dao.todayDurationOnce(todayString()) }
            val total = async { dao.totalDurationOnce() }
            val days = async { dao.readingDaysOnce() }
            val sessions = async { dao.sessionCountOnce() }
            val daily = async { dao.dailyDurationsOnce(fromDate) }
            ReadingStats(today.await(), total.await(), days.await(), sessions.await(), daily.await())
        }
    }

    suspend fun deleteBook(book: Book) = withContext(Dispatchers.IO) {
        // 仅从书架移除记录，不删除本地书籍文件：用户可能之后想重新导入。
        // 只清理派生的缓存（解析结果、插图缓存），这些可随时重建。
        File(context.cacheDir, "book_${book.id}").deleteRecursively()
        // 各解析器以 uri 哈希命名缓存目录，移除图书时一并清理解压/插图缓存，避免残留占空间。
        val uriHash = book.uriString.hashCode()
        File(context.cacheDir, "epub_$uriHash").deleteRecursively()
        File(context.cacheDir, "cbz_$uriHash").deleteRecursively()
        File(context.cacheDir, "pdf_$uriHash").deleteRecursively()
        // 解析结果落盘缓存（filesDir/parse_cache），按内部文件路径哈希命名
        com.ereader.app.parser.ParseCache.clear(context, book.uriString)
        dao.delete(book)
    }

    /** 阅读统计快照，供设置页一次性加载。 */
    data class ReadingStats(
        val todayMs: Long = 0L,
        val totalMs: Long = 0L,
        val days: Int = 0,
        val sessions: Int = 0,
        val daily: List<DailyDuration> = emptyList()
    )

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.lastPathSegment
        return context.contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun copyToInternal(uri: Uri, name: String, format: BookFormat): File {
        val dir = File(context.filesDir, "books").apply { mkdirs() }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
        // 同样改用 UUID 时间戳双保险，避免并行导入同名/同毫秒书籍时源文件互相覆盖。
        val file = File(dir, "${System.currentTimeMillis()}_${UUID.randomUUID()}_$safe.${format.ext}")
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("无法打开图书文件：$name")
        // 【导入清理】copyTo 中途抛异常（磁盘满/损坏文件）时 file 已创建但方法抛出，
        // 调用方 copiedFile 仍为 null 无法删除 → 残留半成品。这里自行清理后重抛。
        try {
            input.use { ins -> FileOutputStream(file).use { out -> ins.copyTo(out) } }
        } catch (t: Throwable) {
            runCatching { file.delete() }
            throw t
        }
        return file
    }
}
