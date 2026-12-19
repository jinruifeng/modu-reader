package com.ereader.app.ui.reader

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.ereader.app.EReaderApp
import com.ereader.app.data.model.ChapterKind
import com.ereader.app.data.model.ReadingSettings
import com.ereader.app.data.model.ReaderFont
import com.ereader.app.data.model.ReaderTheme
import com.ereader.app.ui.theme.EReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.floor
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

/** 一次节内搜索命中：全局序号、所在段落、段内起止字符、所属章节。 */
private data class SearchHit(val index: Int, val chapterIndex: Int, val paragraphIndex: Int, val start: Int, val end: Int)

/** 单章的分页输入：章节对象 + 已切好的段落原文偏移 + 标题/图片源。 */
private data class ChapterPaginateInput(
    val chapter: com.ereader.app.data.model.Chapter,
    val sources: List<SourceBlock>,
    val paragraphStarts: List<Int>
)

/** 骨架阶段占位章的统一提示文本（提取为常量，供"占位章快速分页"省电路径识别复用）。 */
private const val SKELETON_PLACEHOLDER = "本章正在排版加载中，请稍候…"

/**
 * 全书分页输入的快照。
 * [charFingerprint] = 各章正文总字数：骨架书远小于完整书，用来区分两版、防止分页缓存串味。
 * [complete] = 生成这批输入时 parseComplete 的值：只有完整书的输入才允许写分页缓存。
 */
private data class ChapterInputs(
    val items: List<ChapterPaginateInput>,
    val charFingerprint: Long,
    val complete: Boolean
)

/** 全书分页产物：连续页 + 每章首页的全局页下标（长度=章数）。可序列化以落盘缓存，实现二次打开秒开。 */
private data class BookPaging(
    val pages: List<BookPage>,
    val chapterStartPage: IntArray,
    /**
     * 是否全书分页完成。false=渐进首屏阶段（只有起始章的页），此时进度/目录/搜索跳转需等待完整结果。
     * 用可空类型：旧版缓存反序列化后本字段为 null（Java 序列化不调用构造函数），
     * 视为「完整」以兼容历史缓存，避免用户已秒开的书门闩永久卡住。
     */
    val complete: Boolean? = null
) : java.io.Serializable

/**
 * 全书分页结果落盘缓存——「打开秒开」的核心。
 *
 * 背景：解析已有 ParseCache，但每次打开都要用 TextMeasurer 对全书逐行重新测量分页，
 * 一本百万字书要 2~5 秒，这才是「打开慢」的主因。分页结果只取决于「书内容 + 排版参数
 * （字号/行距/字体/字重/缩进）+ 屏幕可用区」，这些都不变时分页结果完全一致，可安全复用。
 *
 * 缓存 key 由书指纹（路径/大小/修改时间）+ 全部排版参数 + 屏幕可用区拼成，任一变化即失效；
 * 写入用 .tmp + rename 原子替换，杜绝半截文件。反序列化失败立即删除，绝不让坏缓存阻断打开。
 */
/**
 * 读取本地插图「宽/高比」：只解码图片边界（inJustDecodeBounds），不分配像素内存，
 * 单张耗时亚毫秒级；带 path 缓存，避免同一张图在改字号/重复分页时反复 IO。
 * 返回 0 表示读取失败（文件损坏/格式不支持），调用方按「大图满页」保守处理。
 */
// 【内存修复】旧实现用无界 ConcurrentHashMap，跨所有书累积、删书/清缓存后仍驻留，
// 长期多书阅读会持续增长。改为按条目数限 512 的 LruCache（方法线程安全），自动淘汰最久未用项。
private val imageAspectCache = object : android.util.LruCache<String, Float>(512) {
    override fun sizeOf(key: String, value: Float): Int = 1
}
private fun readImageAspect(path: String): Float {
    if (path.isBlank()) return 0f
    imageAspectCache[path]?.let { return it }
    val aspect = try {
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth.toFloat() / opts.outHeight.toFloat()
        } else 0f
    } catch (t: Throwable) {
        0f
    }
    imageAspectCache.put(path, aspect)
    return aspect
}

/** 标题归一化时丢弃的句读/装饰符：提到常量，避免每个标题字符都重建 setOf。 */
private val TITLE_DROP_CHARS = setOf('.', '·', '—', '-', '_', '!', '?', '。', '！', '？')

/** 章标题归一化比较键：全角括号/标点折叠、去空白与句读。供去重比对复用（避免逐章重复归一化全书标题）。 */
private fun normTitleKey(s: String): String = s.map { c ->
    when (c) {
        '（' -> '('; '）' -> ')'; '：' -> ':'; '、' -> ','; '，' -> ','
        '「' -> '"'; '」' -> '"'; '『' -> '"'; '』' -> '"'; '\u3000' -> ' '
        else -> c
    }
}.joinToString("").filter {
    !it.isWhitespace() && it !in TITLE_DROP_CHARS
}

private object PagingCache {
    // v3：分页宽度从「理论屏宽」改为「正文实测宽度」，换行点整体校正（行末不再少字），
    // 旧缓存是错误宽度下的产物，换目录强制重建，避免命中后仍少放字。
    // v9：渲染源层新增「目录章号分行 / 正文首段同名标题去重」两处修复，改动只在新一次分页时生效。
    // v8 缓存命中的书直接读已分页 PageBlock，绕过这两处逻辑，导致用户看到目录仍连排、标题仍重复。
    // 换目录强制重建，让修复落地。
    // v13：两端对齐补偿加入"一个字宽"的安全余量 + 渲染侧 TextOverflow.Visible 兜底，
    // 修复补偿后末字越界被 Clip 截断（用户所见"右边字不完整"）。换目录强制重建，
    // 避免旧缓存里激进的 1.5px 补偿继续裁字。
    // v15：段首行对齐根治。旧版自然宽度取自含首行缩进的 layout（=文字宽+缩进），
    // 与已扣缩进的 target 坐标系不一致，导致段首行补偿恒被算成 0、右边缩一截；
    // 改用同坐标系的纯文字末字右缘。换目录强制重建，避免旧缓存里 extraSp=0 的结果继续生效。
    // v16：parser 修复短 span 背景误判（isBlock 底色挖空正文文字），styledSpans 变化会影响
    // 字体/缩进测量与换行点，升级强制重排，避免旧缓存保留错误底色与换行。
    // v17：【二次打开秒开·根因修复】缓存 key 去掉 charFingerprint/parseComplete，让骨架阶段
    // 也能命中完整分页；旧 key 结构不同，换目录彻底隔离，避免陈旧缓存干扰。
    // v18：【排版美观·字距根治】两端对齐字距上限 0.30em→0.12em + 段末短行放弃拉伸；
    // 正文 left 也归一为两端对齐（消除行尾参差）。这些都改变每行的 justifyExtraSp 与
    // 渲染对齐，旧缓存是修复前的产物，换目录强制重建，避免命中后仍是"字距爆炸"的旧排版。
    // v20：【字距不一/右边一列不齐·根治】两端对齐判据从「末字墨迹右缘 getBoundingBox」改为
    // 「整行 advance 右缘 getLineRight」，消除中文标点墨迹窄导致的含标点行补偿过冲（实测超 19px）。
    // 判据改变会重写每行 justifyExtraSp，旧缓存是过冲产物，换目录强制重建，避免命中后仍不齐。
    // v21：【字体统一】EPUB 正文不再用原书 CSS 的 Serif 细宋体，改为跟随全局字体（默认 SANS 黑体），
    // 与 TXT 观感一致。字体改变会重写全部分行换行点与 justifyExtraSp，旧缓存是 Serif 测量产物，
    // 换目录强制重建，避免命中后测量(旧字体)与渲染(新字体)错位导致排版错乱。
    private const val DIR = "paging_cache_v22"
    private data class Entry(val key: String, val paging: BookPaging) : java.io.Serializable

    /**
     * 【进程内分页缓存】二次打开/切书返回时的最高速通道。
     * 落盘缓存虽已实现"秒开"，但仍需读磁盘 + Java 反序列化（百万字书几 MB、数十万对象，
     * 实测可达数百毫秒且消耗 IO/CPU 电量）。同一进程内保留最近若干本的分页结果对象，
     * 命中即零 IO、零反序列化，真正做到瞬间打开，同时省电。
     * 用 LruCache 按"本"计数（每本一份完整 BookPaging），上限小，内存可控。
     */
    // 容量 3→8：与 ParseCache 内存层同步放大，避免多书切换时分页结果被挤出后全书重新测量分页
    // （百万字书重新分页数百毫秒且耗 CPU 电量）。sizeOf 按"本"计，系统内存回收兜底。
    private val memCache = object : android.util.LruCache<String, BookPaging>(8) {
        override fun sizeOf(key: String, value: BookPaging): Int = 1
    }

    private fun dir(context: Context) =
        java.io.File(context.applicationContext.filesDir, DIR).apply { if (!exists()) mkdirs() }

    private fun fileOf(context: Context, key: String): java.io.File {
        val name = Integer.toHexString(key.hashCode())
        return java.io.File(dir(context), "$name.bin")
    }

    fun get(context: Context, key: String): BookPaging? {
        // 【内存命中】进程内直接返回，零磁盘 IO、零反序列化，切书/重进瞬间完成。
        memCache.get(key)?.let { return it }
        val f = fileOf(context, key)
        if (!f.exists()) return null
        return try {
            // 【FD 泄漏修复】分层 use：内层流构造/读头失败时，若只 use 最外层 OIS，
            // 底层 FileInputStream 不会被关闭；缓存损坏时反复读会累积泄漏 FD。
            java.io.FileInputStream(f).use { fis ->
                java.io.BufferedInputStream(fis).use { bis ->
                    java.io.ObjectInputStream(bis).use { ois ->
                        val e = ois.readObject() as? Entry ?: return null
                        if (e.key != key) return null   // 哈希碰撞校验
                        // 磁盘命中回填内存：本次进程内后续再打开本书即零 IO。
                        memCache.put(key, e.paging)
                        e.paging
                    }
                }
            }
        } catch (t: Throwable) {
            runCatching { f.delete() }
            null
        }
    }

    fun put(context: Context, key: String, paging: BookPaging) {
        // 完整分页结果立即进内存缓存：本次会话内切书返回/重开直接命中，无需等磁盘。
        if (paging.pages.isNotEmpty() && paging.complete != false) memCache.put(key, paging)
        val dst = fileOf(context, key)
        val tmp = java.io.File(dir(context), "${Integer.toHexString(key.hashCode())}.tmp")
        try {
            // 【FD 泄漏修复】分层 use，保证任一层构造失败时 FileOutputStream 都能关闭。
            java.io.FileOutputStream(tmp).use { fos ->
                java.io.BufferedOutputStream(fos).use { bos ->
                    java.io.ObjectOutputStream(bos).use { oos ->
                        oos.writeObject(Entry(key, paging))
                        oos.flush()
                    }
                }
            }
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            // 写缓存失败不影响主流程，仅损失加速效果。
        }
    }

    /**
     * 清理全书分页缓存（字号/行距等设置发生大改、或需要强制重建时调用）。
     * 正常情况无需手动清理：key 已含书指纹+排版参数，变化即失效；过期条目只会占少量空间。
     * 缓存文件随应用数据清除而清除，删书后残留条目因书不在书架不会被再次命中。
     */
    fun clearAll(context: Context) {
        runCatching { dir(context).listFiles()?.forEach { it.delete() } }
    }
}

/** 行内一段高亮：段内起止 + 背景色。 */
private data class HighlightMark(val a: Int, val b: Int, val bg: androidx.compose.ui.graphics.Color)

/** 一段富文本样式区间：字色/底色/加粗/标签块。叠加在纯文本之上，不改变换行。 */
private data class RichMark(
    val a: Int, val b: Int,
    val color: androidx.compose.ui.graphics.Color? = null,
    val bg: androidx.compose.ui.graphics.Color? = null,
    val bold: Boolean = false,
    val block: Boolean = false
)

// 经典阅读风格扉页配色（按截图实测）：紫玫红标签块 + 深紫艺术字副标题 + 浅玫红虚线。
private val ChapterBadgeColor = Color(0xFFB23A78)
private val ChapterSubtitleColor = Color(0xFF6A1B9A)
// 【消除重复编译】以下正则原本在按章调用的排版函数体内现造：865 章的书累计上千次 Pattern 编译。
// 提到文件级常量后全局只编译一次，纯等价、零视觉差异。
private val RE_WHITESPACE = Regex("\\s+")
private val RE_CHAPTER_TITLE = Regex(
    "^(第\\s*[0-9０-９一二三四五六七八九十百千两]+\\s*[章节回卷篇部集节]\\s*[：:·.]?\\s*)(.*)$",
    RegexOption.IGNORE_CASE
)
private val RE_PARA_BREAK = Regex("\n\\s*\n")
private val RE_TOC_CHAPTER_MARK = Regex("第[0-9０-９一二三四五六七八九十百千两]+\\s*[章节回卷篇部集]")
private val RE_FIG_BRACKET = Regex("^\\[图(\\d+)]$")
private val RE_FIG_FULLWIDTH = Regex("^〔插图:(\\d+)〕$")
private val RE_FIG_HALFWIDTH = Regex("^〔插图:(\\d+)]$")

private val ChapterDashColor = Color(0xFFC2185B)

/**
 * 把章节标题拆成「徽标 + 副标题」：
 * - 「第001章 划重点?」→ (第001章, 划重点?)
 * - 「第 1 章」→ (第 1 章, 空)
 * - 「世界观」→ (空, 世界观) 无章号时整段做紫色艺术字。
 */
private fun splitChapterTitle(raw: String): Pair<String, String> {
    var t = raw.trim().replace(RE_WHITESPACE, " ")
    if (t.isEmpty()) return "" to ""
    // 智能截断：章节名过长（多为误把正文首句当标题）时只取前 24 字，避免整句铺满扉页。
    if (t.length > 24) t = t.take(24).trimEnd() + "…"
    val m = RE_CHAPTER_TITLE.matchEntire(t)
    if (m == null) return "" to t
    val badge = m.groupValues[1].trim()
    val rest = m.groupValues[2].trim()
    return badge to rest
}

@Composable
fun ReaderScreen(bookId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val vm: ReaderViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ReaderViewModel(application, bookId) as T
        }
    )
    val settings by vm.settings.collectAsStateWithLifecycle()
    EReaderTheme(theme = settings.theme) {
        ReaderContent(vm = vm, settings = settings, onBack = onBack, context = context)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ReaderContent(
    vm: ReaderViewModel,
    settings: ReadingSettings,
    onBack: () -> Unit,
    context: android.content.Context
) {
    val book by vm.book.collectAsStateWithLifecycle()
    val parsed by vm.parsed.collectAsStateWithLifecycle()
    // 渐进解析门闩：骨架首屏阶段为 false，后台补全完成后为 true。
    // 进度恢复/目录跳转/保存/搜索依赖全书正文，必须等它就绪。
    val parseComplete by vm.parseComplete.collectAsStateWithLifecycle()
    val chapterIndex by vm.chapterIndex.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val restoreFraction by vm.restoreFraction.collectAsStateWithLifecycle()
    val jumpPage by vm.jumpPage.collectAsStateWithLifecycle()
    val pendingJumpChapter by vm.pendingJumpChapter.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val searchMatchIndex by vm.searchMatchIndex.collectAsStateWithLifecycle()

    var showMenu by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }

    val app = context.applicationContext as EReaderApp
    // 阅读页是沉浸式（hide systemBars），普通 statusBars/navigationBars insets 会返回 0，
    // 导致页眉贴到屏幕顶部被挖孔前置摄像头遮挡。用 IgnoringVisibility 版本拿物理安全区。
    // 但完整状态栏高度在部分机型（挖孔/曲面）偏大，页眉离屏幕顶太远——限制上限到 26dp，
    // 既避开摄像头又不至于留出一大片空白。
    val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues()
        .calculateTopPadding().coerceAtMost(26.dp)
    val navBarBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    DisposableEffect(Unit) {
        app.inReader = true
        onDispose {
            app.inReader = false
        }
    }

    BackHandler {
        when {
            showSettings -> showSettings = false
            showSearch -> { showSearch = false; vm.setSearchQuery("") }
            showBookmarks -> showBookmarks = false
            showToc -> showToc = false
            showMenu -> showMenu = false
            else -> onBack()
        }
    }

    // ===== 全屏沉浸式阅读 =====
    // 阅读时隐藏状态栏与导航栏，正文铺满整屏（主流阅读器式）；
    // 只要唤出任一面板（菜单/目录/书签/排版/搜索）就显示系统栏，方便操作与返回；面板收起后再次隐藏。
    val overlayVisible = showMenu || showSettings || showToc || showBookmarks || showSearch
    val immersiveView = LocalView.current
    DisposableEffect(Unit) {
        val window = (immersiveView.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        // 进入阅读页即隐藏系统栏。
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            // 退出阅读页恢复系统栏，避免影响书架等其他页面。
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(overlayVisible) {
        val window = (immersiveView.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (overlayVisible) controller.show(WindowInsetsCompat.Type.systemBars())
        else controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val measurer = rememberTextMeasurer()

    // ===== 字体样式 =====
    val fontFamily = remember(settings.font, settings.customFontName) {
        FontProvider.fontFamily(context, settings)
    }
    val textFontWeight = remember(settings.fontWeight) { FontProvider.fontWeight(settings) }
    val indentTextUnit = if (settings.paragraphIndent) (settings.fontSize * 2).sp else 0.sp
    // 只把真正影响排版字段作为 key：调亮度/主题/常亮等不会触发整章重新分页（卡顿主因之一）。
    val bodyTextStyle = remember(
        settings.fontSize, settings.lineHeight, settings.paragraphIndent,
        fontFamily, textFontWeight
    ) {
        TextStyle(
            fontFamily = fontFamily,
            fontWeight = textFontWeight,
            fontSize = settings.fontSize.sp,
            lineHeight = (settings.fontSize * settings.lineHeight).sp,
            // EPUB 正文为两端对齐（text-align: justify）。中文等宽字体下逐行渲染时，
            // Justify 会把非末行字符均匀拉伸到刚好铺满页宽，观感与原书一致。
            // 测量与渲染共用本样式，换行点严格一致，不会错位。
            textAlign = TextAlign.Justify,
            // 收敛字距：实测截图是标准宋体字距，2.6sp 偏松；1.2sp 保留呼吸感又更贴近原书。
            letterSpacing = 1.2.sp,
            textIndent = TextIndent(firstLine = indentTextUnit)
        )
    }

    // 当前章仍由 VM 记录，仅用于目录高亮等展示；翻页本身已改为全书连续页驱动。
    val chapter = vm.currentChapter()

    // 把原文切成「段落文本 + 段落在原文的起始下标」。逐段记录原文下标，不做 trim 破坏偏移。
    fun splitParagraphs(raw: String): Pair<List<String>, List<Int>> {
        val paras = mutableListOf<String>()
        val starts = mutableListOf<Int>()
        var cursor = 0
        for (m in RE_PARA_BREAK.findAll(raw)) {
            val chunk = raw.substring(cursor, m.range.first)
            if (chunk.isNotBlank()) {
                paras += chunk.trim()
                starts += cursor + (chunk.length - chunk.trimStart().length)
            }
            cursor = m.range.last + 1
        }
        val tail = raw.substring(cursor)
        if (tail.isNotBlank()) {
            paras += tail.trim()
            starts += cursor + (tail.length - tail.trimStart().length)
        }
        return paras to starts
    }

    // 【目录页章名连成一片修复】部分早期 EPUB/TXT 正文里自带一章「目录」，内容是
    // 「序 第001章 我有超能力 第002章 超自然事件…」用空格相连、没有换行标签，渲染时
    // 挤成一大段。
    // 【真书修正】《全球迈入神话时代》的目录章 ch.title 是书名「《全球迈入神话时代》」
    // （NCX 首项），不是「目录」——旧判据只看标题名，导致目录仍连排。改为「看内容」：
    // 目录页本质是「大量章号标题连排在同一段」，用密度判据识别，与章标题无关。
    // 严格限定：某一段内 ≥5 个「第N章」且这些章号覆盖该段大部分字符（说明是目录串，
    // 而非正文里偶尔引用的「第N章」），才在每个章号前插入分段符。
    fun splitTocChapterText(text: String): String {
        val chapterMark = RE_TOC_CHAPTER_MARK
        // 目录串三重判据（全部满足才处理，避免误伤正文）：
        //  ① 单段 ≥5 个章号；
        //  ② 章号密度 ≥0.15（目录每条"第NNN章 短标题"，章号占比高）；
        //  ③ 相邻章号之间的"章名"都很短（≤24 字）——目录每条只是短标题，
        //     正文叙述里即使连续出现章号，间隔也必然是大段文字。
        // 不能用标点排除：目录条目本身可能含「？！」（如"第006章 自……自爆？"）。
        val paras = text.split("\n\n")
        var changed = false
        val out = paras.map { para ->
            val marks = chapterMark.findAll(para).toList()
            if (marks.size >= 5) {
                val markChars = marks.sumOf { it.value.length }
                val markDensity = markChars.toFloat() / para.length.coerceAtLeast(1)
                val gaps = (1 until marks.size).map { i ->
                    para.substring(marks[i - 1].range.last + 1, marks[i].range.first)
                }
                val allShort = gaps.all { it.trim().length <= 24 }
                if (markDensity >= 0.15f && allShort) {
                    changed = true
                    chapterMark.replace(para, "\n\n$0")
                } else para
            } else para
        }
        return if (changed) out.joinToString("\n\n") else text
    }

    // 构建某章的分页源：标题 + 段落（插图占位替换为图片）。纯图片章不渲染标题，
    // 避免"先显示'插图'两字占一整页、第二页才是图片"。
    fun buildChapterSources(
        ch: com.ereader.app.data.model.Chapter,
        paragraphs: List<String>,
        fallbackImage: String?,
        allTitleKeys: Set<String> = emptySet()
    ): List<SourceBlock> {
        val list = mutableListOf<SourceBlock>()
        if (ch.kind == ChapterKind.IMAGES) {
            // PDF/CBZ 每一页都是一张图，满页显示。
            val path = ch.pages.firstOrNull() ?: fallbackImage
            if (path != null) list += SourceBlock.Image(path, isFullPage = true)
        } else {
            // 兼容两代插图占位符：EPUB 解析器写入的是半角 [图N]（见 EpubParser），
            // 旧版/CBZ 写入的是全角 〔插图:N〕。此前只认后者，导致所有 EPUB 插图被当成普通文字显示。
            // 正则已提到文件级常量，避免每章重复创建（865 章累计上千次 Pattern 编译）。
            fun imageIndex(text: String): Int? {
                val t = text.trim()
                RE_FIG_BRACKET.matchEntire(t)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
                RE_FIG_FULLWIDTH.matchEntire(t)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
                RE_FIG_HALFWIDTH.matchEntire(t)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
                return null
            }
            val isImagePlaceholder: (String) -> Boolean = { t ->
                val s = t.trim()
                imageIndex(s) != null || s == "[图]" || s == "〔插图〕"
            }
            val hasRealText = paragraphs.any { p ->
                val t = p.trim()
                t.isNotBlank() && !isImagePlaceholder(t)
            }
            // 【标题重复修复】扉页已渲染 ch.title 大标题；若正文首段仍是同名标题
            // （如「引言」），跳过它避免重复两遍。解析层去重只覆盖 h1/h2 + 目录 label，
            // 对「目录未覆盖的 spine 页」或以 div/p 写成的标题无效，这里在渲染源层统一兜底。
            // normTitleKey 已提取为文件级函数，供全书标题键预计算复用（避免逐章 O(n²) 重复归一化）。
            val (badgeKey, subtitleKey) = splitChapterTitle(ch.title)
            // 去重比对键 = 本章标题（章号/副标题/完整） + 全书其它目录标题。
            // 《金鳞岂是池中物》NCX 错位：本章 ch.title 是书名，正文首段 h3 却是目录里的
            // 「引言」——只看本章标题会漏，加入全书目录 label 后即可命中并跳过该重复标题。
            // allTitleKeys 为全书标题归一化后的一次性预计算；这里只归一化本章 3 个键再并集。
            val titleKeys = setOf(ch.title, badgeKey, subtitleKey)
                .map(::normTitleKey).filter { it.isNotEmpty() }.toSet() + allTitleKeys
            if (hasRealText) {
                val isEpub = ch.kind == ChapterKind.HTML
                list += SourceBlock.Title(
                    text = ch.title,
                    decorImage = if (isEpub) ch.decorImage else null,
                    isEpub = isEpub
                )
            }
            var imageCursor = 0
            var leadingTitleChecked = false
            paragraphs.forEachIndexed { pi, p ->
                val trimmed = p.trim()
                val indexed = imageIndex(trimmed)
                // 仅判断第一个非空文本段：归一化后等于扉页标题（章号/副标题/完整标题任一）即跳过。
                // 只作用于段首，避免误删正文里恰好出现标题文字的段落。
                if (!leadingTitleChecked && indexed == null && trimmed.isNotBlank()) {
                    leadingTitleChecked = true
                    // 仅当首段是「短标题」（≤24 字）且精确命中某目录标题时才去重。
                    // 长度限制避免正文首句恰好以某个短目录名开头（如「序」）被整段误删。
                    val np = normTitleKey(trimmed)
                    if (trimmed.length <= 24 && np.isNotEmpty() && titleKeys.any { it == np }) {
                        return@forEachIndexed
                    }
                }
                // EPUB 正文插图：传宽高比交给分页器自动判断大图/小图。
                // 小图（标题下的插画/波形图等）与章标题排在同一页，大图（占大半页或整页）才独占整页，
                // 不再出现「标题一页、紧跟的小插图又一页」的割裂。
                fun epubImage(path: String): SourceBlock.Image =
                    SourceBlock.Image(path, isFullPage = false, aspectRatio = readImageAspect(path))
                when {
                    indexed != null && indexed < ch.pages.size ->
                        list += epubImage(ch.pages[indexed])
                    (trimmed == "[图]" || trimmed == "〔插图〕") && imageCursor < ch.pages.size -> {
                        list += epubImage(ch.pages[imageCursor])
                        imageCursor++
                    }
                    trimmed == "[图]" || trimmed == "〔插图〕" -> Unit
                    else -> list += SourceBlock.Text(p, pi)
                }
            }
        }
        return list
    }

    // 【PDF 主线程渲染修复】原实现用 remember(parsed) 在主线程（组合线程）为全书各图片章
    // 调用 resolvePageImage→PdfRendererHelper.ensurePage（openFD + PdfRenderer 渲染 + JPEG 写盘）。
    // 骨架书→完整书替换 parsed 时会再次触发，主线程同步渲染全书页 → 首次打开卡顿甚至 ANR。
    // 现改为在 chapterInputs 的后台 produceState 内解析（见下方 withContext(Dispatchers.IO)），
    // 组合线程不再做任何图片 IO/渲染。

    // ===== 全书分页输入：每一章的标题/段落/图片源 =====
    // 【根治渐进打开后段空白】chapterInputs 携带「正文总字数」指纹：
    // 渐进打开时 parsed 会先从骨架书（仅首屏几章有正文）换成完整书（全书有正文），
    // 两者章数相同但字数天差地别。旧代码只用 chapterInputs.size 做分页缓存 key，
    // 骨架版结果会被误当作完整版缓存，二次打开命中后只剩开头几章、后面全空白。
    // 指纹随 parsed 一起产出、与 parseComplete 严格一致，用于隔离两版的分页与缓存。
    val chapterInputs by produceState(
        initialValue = ChapterInputs(emptyList(), 0L, false),
        parsed, parseComplete
    ) {
        value = withContext(Dispatchers.Default) {
            val chapters = parsed?.chapters.orEmpty()
            // PDF/CBZ 图片页路径按章解析（含 IO/渲染/写盘），必须在 IO 线程完成，
            // 绝不能放组合线程——否则骨架→完整替换 parsed 时主线程渲染全书导致卡顿/ANR。
            val imagePathByChapter: Map<Int, String?> = withContext(Dispatchers.IO) {
                // 【扫描版PDF省电·批量渲染】原实现逐章调 ensurePage：每页一次 openFileDescriptor +
                // new PdfRenderer（构造即解析整本 PDF 结构）+ 1100px bitmap + JPEG 写盘，几百页的
                // 扫描书首次打开要重复几百次，是打开慢、发热耗电的大头。改为一次打开批量渲染所有
                // 缺失页，已缓存页零开销，结果逐页一致。非 PDF 或批量失败则回退原逐章逻辑。
                val batch = if (chapters.size > 1) vm.resolvePageImages(context, chapters.size) else null
                if (batch != null) {
                    chapters.associate { ch ->
                        ch.index to if (ch.kind == ChapterKind.IMAGES && ch.pages.isEmpty()) {
                            batch[ch.index]
                        } else null
                    }
                } else {
                    chapters.associate { ch ->
                        ch.index to if (ch.kind == ChapterKind.IMAGES && ch.pages.isEmpty()) {
                            vm.resolvePageImage(context, ch)
                        } else null
                    }
                }
            }
            // 全书目录标题集合：供正文首段去重兜底（《金鳞岂是池中物》NCX 错位时，正文首段
            // h3「引言」≠ 本章 ch.title「金鳞岂是池中物」，仅比本章标题会漏，需比全书目录）。
            // 【加载优化】全书标题键只归一化一次（O(n)），旧代码把它放进 buildChapterSources
            // 每章重算一遍 → O(n²)，865 章约 75 万次字符串处理，是打开慢的隐藏大头。
            val allTitleKeys = chapters.asSequence().map { normTitleKey(it.title) }
                .filter { it.isNotEmpty() }.toSet()
            ChapterInputs(
                items = chapters.map { ch ->
                    // 【根治翻页空白】骨架章（渐进首屏尚未解析正文）text 为空，旧代码直接产出
                    // 只有标题的空白页——用户翻两下就撞见「只有页眉章节名、正文空白」。
                    // 这里对「骨架空章且全书未解析完成」生成明确的"正在排版"占位正文，
                    // 替代空白页；后台 parseRest 补全后 parsed 换成完整书，占位自动被真实正文替换。
                    // 判定严格：仅 EPUB(HTML) 正在渐进中(text 空 + 无图 + 非完成态)才算骨架，
                    // 避免把真正的空章/版权页误判为加载中。
                    val isSkeleton = !parseComplete && ch.kind == ChapterKind.HTML &&
                        ch.text.isBlank() && ch.pages.isEmpty()
                    if (isSkeleton) {
                        ChapterPaginateInput(
                            ch,
                            listOf(SourceBlock.Text(SKELETON_PLACEHOLDER, 0)),
                            listOf(0)
                        )
                    } else {
                        // 目录页章名连成一片：按「单段章号连排密度」识别，与章标题名称无关。
                        val sourceText = splitTocChapterText(ch.text)
                        val (paragraphs, starts) = splitParagraphs(sourceText)
                        val sources = buildChapterSources(
                            ch, paragraphs, imagePathByChapter[ch.index], allTitleKeys
                        )
                        ChapterPaginateInput(ch, sources, starts)
                    }
                },
                charFingerprint = chapters.fold(0L) { acc, ch -> acc + ch.text.length.toLong() },
                complete = parseComplete
            )
        }
    }
    val chapterInputList = chapterInputs.items

    // ===== 可用内容区域（像素） =====
    // 左右边距：主流阅读器截图实测各 80px / 1220px ≈ 屏宽 6.6%（约 27dp），
    // 取 26dp 与 PageView 的 start/end padding 严格一致，保证测量与绘制换行点相同。
    val sideMargin = 26.dp
    // 【根治"意/义"被拆行】测量宽度也改为实测：分页用 configuration 理论屏宽，
    // 渲染用 Pager 页面 fillMaxSize() 实测宽度，二者在 edge-to-edge / 平板 / 多窗口下
    // 可能相差数像素，导致 TextMeasurer 的换行点比渲染窄——行末"意"后有空隙却把"义"
    // 挤到下一页。改为在正文 Column 上实测宽度，测量与绘制共用同一宽度，换行点严格一致。
    var bodyViewportWidthPx by remember { mutableStateOf(0) }
    // 首帧用理论屏宽兜底；正文 Column 实测到宽度后自动切换为实测值，
    // 保证分页测量宽度 == 渲染绘制宽度，换行点不再错位。
    val theoreticalWidthPx = remember(configuration.screenWidthDp, density) {
        with(density) { (configuration.screenWidthDp.dp - sideMargin * 2).toPx() }.toInt().coerceAtLeast(120)
    }
    val contentWidthPx = if (bodyViewportWidthPx > 0) bodyViewportWidthPx else theoreticalWidthPx
    // 顶部状态栏 + 底部导航栏 + 页脚预留 + 上下内边距。
    // 正文底部正好落在时间栏（30dp）上沿——contentInset 12dp + footerHeight 18dp = 30dp，
    // 紧贴时间显示、不留多余空白。
    val footerHeight = if (!settings.showFooter) 0.dp else 18.dp
    // 正文上下边距：收紧到各 12dp，减少页面四周留白，更接近主流阅读器的紧凑观感。
    // 分页与渲染共用同一值，保证测量与绘制严格一致。
    val contentInset = 12.dp
    // 页眉：每页左上角灰色小字章节名，占用独立高度，正文从页眉下方开始。
    // 固定 24dp：既容纳 13sp 中文自然行高（约19-20dp，用固定 height 不会裁字），
    // 又与占位空页共用同一高度，保证分页测量与渲染的正文区严格一致（根治底部行被裁）。
    val headerHeight = 24.dp
    // 关键：不同 Android 版本 insets 行为不同（API35 对 targetSdk35 强制 edge-to-edge，
    // 旧系统不强制），用 screenHeightDp - insets 的理论值会与实际页面高度错位，导致底部留白。
    // 改为直接测量 Pager 页面 Box 的真实高度：onSizeChanged 写入 pageHeightPx，分页据此计算，
    // 任何系统版本、任何 insets 行为都自动对齐。初值用理论值，测量后自动重排。
    var pageHeightPx by remember { mutableStateOf(0) }
    // 【根治底部留白】分页可用高度不再靠公式猜，而是直接取渲染正文区的实测净高度。
    // PageView 的正文 Column 用 weight(1f) 占据父容器剩余空间，其高度与内容多少无关，
    // 是稳定可测的；把它回传到这里，分页器按它逐行填充，渲染也正好用同一高度——
    // 分页与渲染物理共用同一高度，彻底消除「页眉/页脚/insets/字体 padding 估算偏差」
    // 累积导致的提前换页 + 底部大留白。初始为 0 时用理论公式兜底，实测后自动重排一次。
    var bodyViewportHeightPx by remember { mutableStateOf(0) }
    // 只依赖真正影响排版的字段：调亮度/主题/音量键/常亮等不会重新分页。
    val lineHeightPx = remember(settings.fontSize, settings.lineHeight, density) {
        with(density) { (settings.fontSize * settings.lineHeight).sp.toPx() }
    }
    // 页眉与正文之间的间距：调小到约 0.4 行（此前是一整行 × 2.2 行距 ≈ 50dp，太空）。
    val lineGapPx = lineHeightPx * 0.4f
    val rawContentHeightPx = if (pageHeightPx > 0) {
        // Pager Box 是 fillMaxSize，沉浸式下高度含状态栏区域，故扣掉 statusBarTop。
        with(density) { (pageHeightPx.toDp() - statusBarTop - contentInset * 2 - headerHeight - footerHeight).toPx() }.toInt()
    } else {
        with(density) {
            (configuration.screenHeightDp.dp - statusBarTop - navBarBottom - contentInset * 2 - headerHeight - footerHeight).toPx()
        }.toInt()
    }
    // 优先用渲染层实测的正文净高度；未测到（首帧）才退回公式值。
    // bodyViewportHeightPx 已是扣掉页眉/Spacer/内边距后的净正文区，分页器不再二次扣减。
    val contentHeightPx = if (bodyViewportHeightPx > 0) {
        bodyViewportHeightPx
    } else {
        (rawContentHeightPx - lineGapPx.toInt()).coerceAtLeast(160)
    }
    // 传给渲染层的顶部间距（页眉与正文之间一行）。
    val lineGapDp = with(density) { lineGapPx.toDp() }
    // 标题区高度：标题字号为正文 1.5 倍，行高 1.9 倍，再预留装饰线与上下留白，
    // 必须与 PageView 中标题块的实际高度一致，否则分页测量与渲染会错位。
    // 经典阅读风格扉页高度：玫红标签块 + 紫色艺术字副标题 + 点状虚线 + 上下留白。
    // 分页预留与渲染共用同一 Dp 值，保证扉页不与正文重叠、也不挤掉过多正文。
    val titleBlockDp = with(density) {
        (settings.fontSize * 1.05f).sp.toDp() + 16.dp +   // 标签块（文字 + 上下内边距）
            12.dp +                                       // 标签块与副标题间距
            (settings.fontSize * 1.9f).sp.toDp() +        // 紫色艺术字副标题
            10.dp + 2.dp +                                // 副标题与虚线间距 + 虚线
            76.dp                                         // 顶部与底部留白（含与正文间隔，分页与渲染一致）
            // 【标题排版调整】原为 92.dp，标题块偏高、正文整体偏下。结合 EPUB 页改为
            // 顶部固定留白（不再垂直居中+大装饰图占位），缩到 76.dp 让正文整体上移；
            // 标题下方由剩余空间自动拉开，标题上移且与正文留出更舒适的间距。
    }
    val titleHeightPx = with(density) { titleBlockDp.toPx() }
    // EPUB 章首装饰图（六边形 logo）高度，同时作为标题区顶部占位高度：
    // 【标题上移】由封顶 104.dp 收到 40.dp——装饰区占位直接决定标题在扉页的垂直位置，
    // 收窄后标题整体上移；列尾再由弹性留白把标题与正文拉开（见 PageBlock.Title 渲染）。
    val decorImageDp = (titleBlockDp * 0.24f).coerceAtMost(40.dp)
    // 段间距：实测截图实测相邻段落行中心距比行内多约 69px（≈23dp），取 22dp 对齐其段落呼吸感。
    // 分页与渲染共用同一值；行距已放宽，22dp 不会虚耗整页高度造成章内页提前换页。
    val paragraphGapPx = with(density) { 22.dp.toPx() }
    val imageHeightPx = (contentHeightPx * 0.5f).coerceAtMost(contentWidthPx * 0.62f)
    // ===== 每章独立分页（主流阅读器标准模型）=====
    // 用户明确要求：每一章从新页开始、章内页必须铺满、只有章末最后一页才允许留白。
    // 因此每章单独 paginate，章末不满页是唯一留白处；下一章从新页开始。
    // chapterStartPage[ci] = 该章第一页的全局下标，目录/进度跳转直接用它，精确无误。
    // 放后台线程测量，避免改字号时阻塞主线程。
    // 【根治「首次打开慢」】分页必须使用实测正文高度，但实测值要等 PageView 渲染后才有。
    // 占位空页会先渲染一次测量 Column 得到 bodyViewportHeightPx，heightReady 随之变 true，
    // 再触发本 produceState 做唯一一次全书分页。首帧（heightReady=false）直接跳过，
    // 避免「公式高度算一遍全书 → 实测高度又算一遍全书」的致命重复。
    val heightReady = bodyViewportHeightPx > 0
    val paging by produceState(
        initialValue = BookPaging(emptyList(), IntArray(0)),
        chapterInputs, book?.uriString, book?.fileSize, measurer, bodyTextStyle,
        contentWidthPx, heightReady, lineHeightPx, titleHeightPx, paragraphGapPx, imageHeightPx,
        fontFamily, settings.paragraphIndent, settings.fontSize, settings.fontWeight,
        settings.font, settings.customFontName, settings.showFooter, parseComplete
    ) {
        if (!heightReady) return@produceState
        value = withContext(Dispatchers.Default) {
            // ===== 分页缓存：命中则跳过全书逐行测量，实现二次打开秒开 =====
            // key 包含书指纹 + 全部影响分页的排版/屏幕参数，任一变化即失效，防止串书/串设置。
            val cacheKey = buildString {
                append("paging|")
                append(book?.uriString ?: "").append('|')
                append(book?.fileSize ?: 0L).append('|')
                // 【二次打开秒开·根因修复】key 不再含 charFingerprint / parseComplete。
                // 旧 key 用「正文总字数」做指纹，但骨架书（首屏解析）与完整书（后台补全）
                // 字数不同 → 二次打开骨架阶段算出的 key 与首次写入的完整版 key 不一致 →
                // 必然 miss，只能干等后台 parseRest 把全书 Jsoup+CSS 重解析数秒、parseComplete
                // 转 true、字数指纹稳定后才命中——这正是「每次打开都重新解析、很慢」的根因。
                // 隔离两版不再靠字数，而靠写缓存判据 chapterInputs.complete（见下方 put）：
                // 只有完整书的结果才落盘，骨架结果永不写缓存，故骨架阶段用同一把 key 命中
                // 完整缓存是安全的。书内容变化仍由 uriString+fileSize 指纹兜底失效。
                append(settings.fontSize).append('|').append(settings.lineHeight).append('|')
                append(settings.fontWeight).append('|').append(settings.font.name).append('|')
                // 【自定义字体错位修复】CUSTOM 时 font.name 恒为 "CUSTOM"，切换不同字体文件后
                // 渲染侧按 customFontName 换了字体，分页 key 却不变 → 命中旧字体算出的换行点，
                // 出现掉字/行尾错位。把实际字体文件名纳入 key，确保换字体即失效重排。
                append(settings.customFontName).append('|')
                append(settings.paragraphIndent).append('|').append(settings.showFooter).append('|')
                // 【根治二次打开不快】缓存 key 必须且只能用「实测正文高度 contentHeightPx」：
                // 每页能放几行完全由它决定。此前 key 用 statusBarTop/navBarBottom，
                // 而这两个 insets 值在开关机/锁屏/状态栏动画后可能变化（同为沉浸式却返回不同值），
                // 导致 key 抖动→缓存永远 miss→每次打开都全书重新分页（慢）。
                // heightReady 门闩已保证进入此处时 bodyViewportHeightPx 是实测稳定值，
                // 因此把 contentHeightPx 直接写进 key 是安全的；屏幕尺寸只作辅助区分。
                append(configuration.screenWidthDp).append('|').append(configuration.screenHeightDp).append('|')
                append(contentWidthPx).append('|')
                append(contentHeightPx).append('|')   // 实测正文净高：决定每页行数的唯一高度
                append(lineHeightPx.toInt()).append('|').append(titleHeightPx.toInt()).append('|')
                append(paragraphGapPx.toInt()).append('|')
                append(density.density).append('|')
                // 【根治二次打开慢】parseComplete 不再进 key：它在骨架(false)→完整(true)
                // 之间抖动，导致二次打开骨架阶段 key 与完整缓存不一致而 miss。
                // 完整/骨架两版的分页隔离改由写缓存判据 chapterInputs.complete 保证。
            }
            PagingCache.get(context, cacheKey)?.let { cached ->
                if (cached.pages.isNotEmpty()) return@withContext cached
            }

            // 单章分页函数：把 style 固定下来供并行/串行复用。
            fun paginateOne(ci: Int, input: ChapterPaginateInput): List<BookPage> {
                // 【省电·骨架占位章快速分页】骨架阶段（全书尚未解析完）里，parseHead 仅解析
                // 首屏几十章，其余数百~上千章正文都是同一句占位提示，且这批占位页在后台
                // parseRest 完成后会被真实正文全部替换、又从不写缓存。旧实现对每个占位章
                // 都跑一遍完整 Paginator（含 TextMeasurer.measure + CSS span 遍历 + 字体解析），
                // 首次打开大书时数百次无效测量是 CPU 满载、发热耗电的一处纯浪费。
                // 这里直接构造与 Paginator 单行输出等价的占位页：零测量、零 span 处理，
                // 观感与进度/章节结构完全一致（一行占位文本、endsParagraph、章号均对齐）。
                if (!chapterInputs.complete && input.sources.size == 1 &&
                    input.sources[0] is SourceBlock.Text &&
                    (input.sources[0] as SourceBlock.Text).text == SKELETON_PLACEHOLDER
                ) {
                    return listOf(
                        BookPage(
                            blocks = listOf(
                                PageBlock.Line(
                                    LaidLine(
                                        text = SKELETON_PLACEHOLDER,
                                        paragraphIndex = 0,
                                        charStart = 0,
                                        charEnd = SKELETON_PLACEHOLDER.length,
                                        indentFirst = true,
                                        endsParagraph = true
                                    )
                                )
                            ),
                            chapterIndex = ci,
                            chapterTitle = input.chapter.title,
                            paragraphStarts = input.paragraphStarts,
                            styledSpans = input.chapter.styledSpans
                        )
                    )
                }
                return Paginator.paginate(
                    sources = input.sources,
                    measurer = measurer,
                    style = bodyTextStyle,
                    contentWidthPx = contentWidthPx,
                    contentHeightPx = contentHeightPx,
                    lineHeightPx = lineHeightPx,
                    titleHeightPx = titleHeightPx,
                    imageHeightPx = imageHeightPx,
                    paragraphGapPx = paragraphGapPx,
                    chapterIndex = ci,
                    chapterTitle = input.chapter.title,
                    paragraphStarts = input.paragraphStarts,
                    styledSpans = input.chapter.styledSpans,
                    baseFontFamily = fontFamily,
                    baseIndentSp = if (settings.paragraphIndent) settings.fontSize * 2f else 0f
                )
            }

            // ===== 渐进首屏 + 后台限流补全（向秒开看齐）=====
            // 根因：旧代码对全书所有章节（可达 865 章）一次性 async，全部打到
            // Dispatchers.Default，线程池瞬间被占满——首屏那 3 章也在队列里排队，
            // 表现为"开头显示慢、后面页面久等"。改为：首屏 3 章同步算完立即 emit，
            // 其余章节按 CPU 核数分批、每批 await 完再下一批，并发受控、首屏不排队。
            // 排版引擎 Paginator 完全不变，只是分批产出，逐字一致。
            val startCi = if (chapterInputList.isNotEmpty()) chapterIndex.coerceIn(0, chapterInputList.lastIndex) else 0
            // 首屏同步分页章数：从 3 提到 9。EpubParser.parseHead 已把首屏解析范围提到 24 章，
            // 这里同步多算几章（测量是内存操作，9 章仅几十毫秒），让用户打开后连续往后翻
            // 多章都是真实正文，而不是很快撞到骨架占位页。其余章节仍由第二阶段分批补全。
            val headLast = (startCi + 8).coerceAtMost(chapterInputList.lastIndex)
            val perChapter = arrayOfNulls<List<BookPage>>(chapterInputList.size)

            // 第一阶段：只算起始章 + 后续 8 章（同步、不启动协程），立即 emit 首屏。
            // 让出调度使主线程有机会先把首屏画出来，再继续补全其余章节。
            val headPages = mutableListOf<BookPage>()
            val partialStarts = IntArray(chapterInputList.size) { -1 }
            for (ci in startCi..headLast) {
                val pagesOfChapter = try {
                    paginateOne(ci, chapterInputList[ci])
                } catch (t: Throwable) {
                    emptyList()  // 单章失败不阻断首屏，留待末尾串行重试
                }
                perChapter[ci] = pagesOfChapter
                partialStarts[ci] = headPages.size
                headPages += pagesOfChapter
            }
            if (headPages.isNotEmpty()) {
                // 局部结果：只有上述几章的页；chapterStartPage 其余项 -1 表示尚未就绪。
                // 所有依赖全局页号的跳转（进度恢复/目录/书签/搜索/保存）都以 complete 门闩等待。
                value = BookPaging(headPages, partialStarts, complete = false)
                kotlinx.coroutines.yield()
            }

            // 第二阶段：后台分批补全其余章节。
            // 【省电/防发热】并发度从 2..8 收紧到 2..4：全书分页是 CPU 密集的文本测量，
            // 8 路并发会把所有核心瞬间拉满 → 手机发热 → 触发温控降频，反而更慢更耗电。
            // 4 路并发让 CPU 负载平稳、避免降频抖动，配合下方每批 yield，整体更快更省电。
            // 每批 await 完再启动下一批，避免线程池过载导致首屏卡顿、后续页久等。
            val concurrency = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val rest = chapterInputList.indices.filter { it !in startCi..headLast }
            for (batch in rest.asSequence().chunked(concurrency)) {
                val jobs = batch.map { ci ->
                    ci to async(Dispatchers.Default) { runCatching { paginateOne(ci, chapterInputList[ci]) } }
                }
                for ((ci, job) in jobs) {
                    perChapter[ci] = job.await().getOrElse {
                        // 单章失败：串行重试一次，仍失败则空页，绝不让整本书打开失败。
                        runCatching { paginateOne(ci, chapterInputList[ci]) }.getOrDefault(emptyList())
                    }
                }
                kotlinx.coroutines.yield()
            }
            // 首屏阶段失败过的章节补一次串行重试。
            for (ci in startCi..headLast) {
                if (perChapter[ci].isNullOrEmpty()) {
                    perChapter[ci] = runCatching { paginateOne(ci, chapterInputList[ci]) }.getOrDefault(emptyList())
                }
            }

            // 按章号升序拼接，chapterStartPage 才准确。
            val all = mutableListOf<BookPage>()
            val starts = IntArray(chapterInputList.size)
            chapterInputList.indices.forEach { ci ->
                starts[ci] = all.size // 该章第一页 = 拼接前的全局页数
                all += perChapter[ci].orEmpty()
            }
            // 【统一 complete 语义】complete 必须反映「这批页是否为完整正文」：
            // 骨架阶段 chapterInputs.complete=false，其页多为占位文本，若标 true 会误导
            // 进度恢复/跳转门闩（现已放宽为只看 paging.complete）跳到错误的占位页。
            // 缓存命中路径已在上方直接返回 cached（写入时即完整版，complete=true），不受此处影响。
            val result = BookPaging(all, starts, complete = chapterInputs.complete)
            // 只在实测正文高度稳定 + 全书解析完成后缓存。
            // 【根治后段空白】写缓存的判据必须是「这批输入自身是完整书」(chapterInputs.complete)，
            // 绝不能用 VM 当前的 parseComplete：渐进切换瞬间会出现 parseComplete 已 true、
            // 但 chapterInputs 还是骨架版（异步重算滞后）的窗口，用 parseComplete 判据会把
            // 骨架空章的分页结果写进缓存 key，二次打开命中后只剩开头几章、后面全空白。
            if (result.pages.isNotEmpty() && bodyViewportHeightPx > 0 && chapterInputs.complete) {
                PagingCache.put(context, cacheKey, result)
            }
            result
        }
    }
    val pages = paging.pages
    val chapterStartPage = paging.chapterStartPage

    // 页数下限 1：分页尚未完成时仍渲染一个占位空页，让 PageView 的测量 Column 首帧
    // 量出真实正文高度（触发 onBodyHeight → heightReady），否则 pages 为空时 Pager 不组合
    // 任何页面，高度永远测不到，分页无法启动（死锁）。真实页数就绪后自动替换该占位页。
    val pagerState = rememberPagerState(initialPage = 0) { pages.size.coerceAtLeast(1) }

    // 当前全局页所属章节（用于页眉、进度保存）。空页时安全回退到 VM 记录的章号。
    val currentPageIndex = pagerState.currentPage
    val currentChapterIndex = pages.getOrNull(currentPageIndex)?.chapterIndex
        ?: chapterIndex.coerceAtLeast(0)

    // 回写 VM 的当前章号（仅目录高亮用），翻页本身不依赖它。
    LaunchedEffect(currentChapterIndex) { vm.setChapter(currentChapterIndex) }

    // 字号/行距变化会重新分页，页数可能缩水：把当前页夹到合法范围，避免越界崩溃。
    // 【根治加载中翻页跳位】骨架阶段 pages 会被多次替换（headPages 首屏→全书占位→完整），
    // 每次页数骤变若都夹取，用户翻页位置会被反复拉走（"翻页自己跳"）。骨架阶段
    // (paging.complete==false) 的页数是临时值，夹取无意义且有害，直接跳过；只在完整分页
    // 稳定后夹取兜底。恢复迁移由下方 restore effect 用稳定章号处理。
    LaunchedEffect(pages.size, paging.complete) {
        if (paging.complete == false) return@LaunchedEffect
        if (pages.isNotEmpty() && pagerState.currentPage > pages.lastIndex) {
            pagerState.scrollToPage(pages.lastIndex)
        }
    }

    // ===== 首次进入：按全书进度恢复全局页（一次性信号，消费后不再触发） =====
    var restored by remember { mutableStateOf(false) }
    LaunchedEffect(restoreFraction, pages.size, paging.complete, parseComplete) {
        // 【二次打开秒开】门闩只看 paging.complete：命中完整分页缓存时它即为 true（pages 与
        // chapterStartPage 都是全书完整结果），可立即恢复进度跳到上次位置，不必干等后台
        // parseRest 把全书重解析一遍。未命中缓存的首次打开，骨架阶段 paging.complete=false，
        // 仍会等完整分页算出后再恢复，行为不变。
        if (paging.complete == false || restored || pages.isEmpty()) return@LaunchedEffect

        // 【骨架阶段进度迁移】用户在全书解析尚未完成时翻过页：骨架阶段用 saveSkeletonProgress
        // 记录了章号（stored 在 VM），但骨架页数是临时占位值，不能据此定位真实页。完整分页
        // 完成后，用这个章号迁移到该章真实首页，避免被 restoreFraction=0 拉回开头（表现为
        // "解析期间翻的页丢失、下次打开回首页"）。仅新书会记录 skeletonChapter，老书走下方
        // restoreFraction 正常恢复，两条路径互斥。
        val skelChapter = vm.consumeSkeletonChapter()
        // 【根治章号/页数混比】skelChapter 是章号，必须与章数比较、用 chapterStartPage 映射到
        // 真实页；旧版与 pages.lastIndex（页数）比较，短书章数>页数时会误判越界而跳过迁移，
        // 导致加载完恢复错误位置。
        if (skelChapter >= 0 && skelChapter < chapterInputList.size) {
            val target = (chapterStartPage.getOrNull(skelChapter) ?: skelChapter)
                .coerceIn(0, pages.lastIndex)
            pagerState.scrollToPage(target)
            val rChapter = pages.getOrNull(target)?.chapterIndex ?: skelChapter
            val cStart = chapterStartPage.getOrNull(rChapter) ?: 0
            val cEnd = (chapterStartPage.getOrNull(rChapter + 1) ?: pages.size) - 1
            val rChapFrac = if (cEnd <= cStart) 0f else (target - cStart).toFloat() / (cEnd - cStart)
            val rOverall = if (pages.size <= 1) 0f else target.toFloat() / (pages.size - 1)
            vm.sealRestoredProgress(rOverall, rChapter, rChapFrac)
            vm.consumeRestore()
            restored = true
            return@LaunchedEffect
        }

        // 【进度记忆修复】有进度就跳到目标页；新书（progress=0，restoreFraction 为 null）
        // 不跳页，但同样要打开落库闸门——否则整本书只有退出时才存一次，中途被系统杀掉会丢。
        if (restoreFraction != null) {
            val target = (restoreFraction!! * (pages.size - 1)).roundToInt()
                .coerceIn(0, pages.lastIndex)
            pagerState.scrollToPage(target)
            // 【进度记忆根治】恢复到位后立刻用恢复比例固化进度到数据库。
            // 必须发生在 consumeRestore 之前、且与同帧的保存 effect 竞争时以本值为权威。
            val rChapter = pages.getOrNull(target)?.chapterIndex ?: 0
            val cStart = chapterStartPage.getOrNull(rChapter) ?: 0
            val cEnd = (chapterStartPage.getOrNull(rChapter + 1) ?: pages.size) - 1
            val rChapFrac = if (cEnd <= cStart) 0f else (target - cStart).toFloat() / (cEnd - cStart)
            val rOverall = if (pages.size <= 1) 0f else target.toFloat() / (pages.size - 1)
            vm.sealRestoredProgress(rOverall, rChapter, rChapFrac)
        } else {
            // 新书（无进度）：也打开落库闸门，使后续翻页能正常保存。
            vm.markRestored()
        }
        vm.consumeRestore()
        restored = true
    }

    // ===== 目录 / 书签跨章跳转：一次性的全局页信号 =====
    LaunchedEffect(jumpPage, pendingJumpChapter, pages.size, paging.complete, parseComplete) {
        // 目录/书签跳转依赖全书页号：命中分页缓存时 chapterStartPage 已是完整结果，可立即跳转。
        if (paging.complete == false || jumpPage == null || pages.isEmpty()) return@LaunchedEffect
        // 【骨架跳转修复】若在骨架阶段发起跳转，jumpPage 是用临时章节表算出的错误页（常被
        // 固化为 0）。此时用目标章号在完整分页后的真实 chapterStartPage 重算，杜绝跳到首页。
        val target = pendingJumpChapter?.let { ci ->
            val realStart = chapterStartPage.getOrNull(ci)
            if (realStart != null && realStart >= 0) realStart else null
        } ?: jumpPage!!
        pagerState.scrollToPage(target.coerceIn(0, pages.lastIndex))
        vm.consumeJumpPage()
        vm.consumePendingJumpChapter()
    }

    // ===== 翻页时保存全书进度（按全局页比例） =====
    LaunchedEffect(currentPageIndex, pages.size, paging.complete, parseComplete) {
        if (pages.isEmpty() || pages.first().blocks.isEmpty()) return@LaunchedEffect

        val curChapter = pages.getOrNull(currentPageIndex)?.chapterIndex ?: 0
        if (paging.complete == false) {
            // 【骨架阶段进度修复】解析未完成时，页数是临时占位值，不能用页比例算 overall。
            // 改为记录"章号/总章数"这个稳定近似到 VM 内存快照（仅新书），退出时 flush 落库；
            // 完整分页完成后再由恢复 effect 迁移到该章真实首页。这样解析期间翻页不再丢失进度。
            val totalChapters = chapterInputList.size
            vm.saveSkeletonProgress(curChapter, totalChapters)
            return@LaunchedEffect
        }
        // 命中分页缓存 / 完整分页：用真实全局页比例落盘进度。
        val overall = if (pages.size <= 1) 0f
            else currentPageIndex.toFloat() / (pages.size - 1).toFloat()
        val chapStart = chapterStartPage.getOrNull(curChapter) ?: 0
        val chapEnd = (chapterStartPage.getOrNull(curChapter + 1) ?: pages.size) - 1
        val chapFraction = if (chapEnd <= chapStart) 0f
            else (currentPageIndex - chapStart).toFloat() / (chapEnd - chapStart).toFloat()
        vm.saveProgress(overall, curChapter, chapFraction)
    }

    // ===== 搜索命中：全书范围内逐段查找，定位到包含该段的全局页 =====
    // 保留 SourceBlock.Text 的原始 paragraphIndex（分页行用的就是它），
    // 不能过滤图片后重新编号，否则含插图的章节搜索定位会错位。
    val chapterTexts = remember(chapterInputList) {
        chapterInputList.map { input ->
            input.sources.filterIsInstance<SourceBlock.Text>().map { it.paragraphIndex to it.text }
        }
    }
    // 【搜索输入流畅度】TextField 每敲一个字符就同步全书逐段 indexOf，百万字书输入会卡顿。
    // 用 debounce：输入停止 220ms 后才用最新词做全量扫描；清空时立即响应。
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            kotlinx.coroutines.delay(220L)
            debouncedQuery = searchQuery
        }
    }
    val hits = remember(chapterTexts, debouncedQuery) {
        val list = mutableListOf<SearchHit>()
        if (debouncedQuery.isNotBlank()) {
            chapterTexts.forEachIndexed { ci, texts ->
                texts.forEach { (pi, p) ->
                    var from = 0
                    while (true) {
                        val idx = p.indexOf(debouncedQuery, from, ignoreCase = true)
                        if (idx < 0) break
                        list.add(SearchHit(list.size, ci, pi, idx, idx + debouncedQuery.length))
                        from = idx + debouncedQuery.length
                    }
                }
            }
        }
        list
    }
    LaunchedEffect(searchMatchIndex, hits, pages, paging.complete, parseComplete, searchQuery, debouncedQuery) {
        // 搜索命中定位依赖全书页号，渐进阶段 pages 只含起始章，等全书完成再跳转。
        if (!parseComplete || paging.complete == false) return@LaunchedEffect
        // 【debounce 一致性】输入新词但尚未完成防抖时 searchQuery != debouncedQuery，
        // hits 仍是上一次的旧结果；此时 setSearchQuery 已把 matchIndex 重置为 0，
        // 若用旧 hits 跳页会闪到无关位置。等两者一致（防抖完成）再定位。
        if (searchQuery != debouncedQuery) return@LaunchedEffect
        if (hits.isNotEmpty() && pages.isNotEmpty()) {
            val hit = hits[searchMatchIndex.coerceIn(0, hits.lastIndex)]
            // HIT 精确定位：命中字的章内全局下标 = 段起点 + 段内偏移。段可能跨多页，
            // 旧逻辑只按 paragraphIndex 匹配 → 同段多个命中都跳段首页，"下一处"看似没动。
            // 现在找到真正包含命中字的那一行所在页；找不到再回退到该段首页。
            val chapterPage = pages.firstOrNull { it.chapterIndex == hit.chapterIndex }
            val paraStarts = chapterPage?.paragraphStarts.orEmpty()
            val hitGlobal = (paraStarts.getOrNull(hit.paragraphIndex) ?: 0) + hit.start
            var paragraphPage = -1
            var exactPage = -1
            for (pi in pages.indices) {
                val pg = pages[pi]
                if (pg.chapterIndex != hit.chapterIndex) continue
                for (b in pg.blocks) {
                    if (b !is PageBlock.Line || b.line.paragraphIndex != hit.paragraphIndex) continue
                    if (paragraphPage < 0) paragraphPage = pi
                    val gStart = (pg.paragraphStarts.getOrNull(b.line.paragraphIndex) ?: 0) + b.line.charStart
                    val gEnd = gStart + b.line.text.length
                    if (hitGlobal in gStart until gEnd) { exactPage = pi; break }
                }
                if (exactPage >= 0) break
            }
            val target = if (exactPage >= 0) exactPage else paragraphPage
            if (target >= 0 && target != pagerState.currentPage) pagerState.animateScrollToPage(target)
        }
    }

    // ===== 会话计时 + 退出保存进度 =====
    // 【进度记忆修复】用 rememberUpdatedState 捕获"最新"的页码/章号，
    // 避免 onDispose 闭包捕获首次组合的陈旧值（0 / 空列表）。退出前先把最新位置
    // 推入 VM 快照，再无条件 flush——不依赖 `pages.isNotEmpty()` 这类易失效的守卫。
    val exitProgressValue: Triple<Float, Int, Float>? = if (pages.isEmpty()) null
        else {
            val overall = if (pages.size <= 1) 0f
                else currentPageIndex.toFloat() / (pages.size - 1).toFloat()
            val curChapter = pages.getOrNull(currentPageIndex)?.chapterIndex ?: 0
            val chapStart = chapterStartPage.getOrNull(curChapter) ?: 0
            val chapEnd = (chapterStartPage.getOrNull(curChapter + 1) ?: pages.size) - 1
            val chapFraction = if (chapEnd <= chapStart) 0f
                else (currentPageIndex - chapStart).toFloat() / (chapEnd - chapStart).toFloat()
            Triple(overall, curChapter, chapFraction)
        }
    val exitProgress by rememberUpdatedState(exitProgressValue)
    // 【退出进度保护】onDispose 闭包需读取最新的 paging.complete：骨架阶段分页只是临时值
    // （每章一页占位），若此时用临时 totalPages 算 overall 并落库，会把真实进度覆盖成 0/临时值。
    // 用 rememberUpdatedState 捕获，退出时仅全书完整才落库；null(历史缓存)视为完整。
    val pagingCompleteExit by rememberUpdatedState(paging.complete)
    DisposableEffect(Unit) {
        vm.markSessionStart()
        onDispose {
            // 【骨架阶段进度修复】两阶段都落库，但口径不同：
            // - 骨架阶段：翻页 effect 已用 saveSkeletonProgress 把"章号/总章数"稳定近似写入
            //   内存快照，这里只 flush 落库；完整分页完成后的恢复 effect 会再迁移到真实章首页。
            // - 完整阶段：用 exitProgress 的真实全局页比例落库。
            if (pagingCompleteExit != false) {
                exitProgress?.let { (overall, chapter, chapFraction) ->
                    vm.saveProgress(overall, chapter, chapFraction)
                }
            }
            // 无条件 flush：骨架阶段的 saveSkeletonProgress 已在内存快照里，必须落库保底。
            // 若确实从未翻页（快照为 null），flushProgress 内部会安全返回，不产生副作用。
            vm.flushProgress()
            vm.commitSession()
        }
    }

    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    val originalBrightness = remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val window = (view.context as Activity).window
        if (originalBrightness.value == null) {
            originalBrightness.value = window.attributes.screenBrightness
        }
        onDispose {
            window.attributes = window.attributes.apply {
                screenBrightness = originalBrightness.value ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
    LaunchedEffect(settings.brightness) {
        val window = (view.context as Activity).window
        window.attributes = window.attributes.apply {
            screenBrightness = if (settings.brightness >= 1f) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else settings.brightness.coerceIn(0.05f, 1f)
        }
    }
    // 翻页：全书是连续的一页流，翻页就是 page±1，到章末再翻自然进入下一章扉页，
    // 不再有"点一下跳章"的分支。仅在全书首尾越界时无动作。
    fun turn(delta: Int) {
        scope.launch {
            if (pages.isEmpty()) return@launch
            val target = pagerState.currentPage + delta
            if (target in 0 until pages.size) pagerState.animateScrollToPage(target)
        }
    }

    /** 点击屏幕中部：任何面板处于打开状态时先一键收起恢复全屏阅读；否则唤出顶栏菜单。 */
    fun toggleCenterOverlay() {
        if (showSettings || showSearch || showMenu || showToc || showBookmarks) {
            showSettings = false
            showSearch = false
            showMenu = false
            showToc = false
            showBookmarks = false
        } else {
            showMenu = true
        }
    }

    // 【音量键翻页修复】原实现用 LaunchedEffect(Unit) 直接捕获首次组合的 turn，
    // 而 turn 闭包内的 pages 是 paging 初值空列表（paging 由 produceState 异步产出），
    // 导致 `if (pages.isEmpty()) return` 恒真——音量键翻页在阅读版永久失效。
    // 用 rememberUpdatedState 每次重组刷新为持有最新 pages 的 turn，collect 不再捕获陈旧闭包。
    val turnRef = rememberUpdatedState { d: Int -> turn(d) }
    LaunchedEffect(Unit) {
        app.pageKeyEvents.collect { delta -> turnRef.value(delta) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            error != null -> Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = error ?: "出错了", textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onBack) { Text("返回书架") }
            }
            chapter == null -> Text("暂无内容", modifier = Modifier.align(Alignment.Center))
            else -> {
                // ===== 翻页视图：全书连续页，左右滑动 / 点击两侧都是 page±1 =====
                // 所有章的页已拼成一条连续流，翻到章末最后一页再往左翻，下一页就是下一章扉页，
                // 与章内翻页完全一致——没有"点右下跳章"的割裂。
                Box(modifier = Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        // 相邻页提前组合，滑动到边缘时不会临时组合整页文字造成掉帧。
                        beyondBoundsPageCount = 1,
                        // 经典阅读风格：翻页吸附更快、更跟手，减少拖沓感。
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            snapAnimationSpec = spring(
                                dampingRatio = 0.92f,
                                stiffness = 520f
                            )
                        )
                    ) { pageIndex ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures { offset ->
                                        val w = size.width.toFloat()
                                        // 左 28% 点击上一页，右 28% 点击下一页，中间 44% 唤出/收起菜单。
                                        // 全书连续后不再区分"翻页/切章"，两侧点击永远只是 ±1 页。
                                        when {
                                            offset.x < w * 0.28f -> turn(-1)
                                            offset.x > w * 0.72f -> turn(1)
                                            else -> toggleCenterOverlay()
                                        }
                                    }
                                }
                                .onSizeChanged { size -> pageHeightPx = size.height }
                        ) {
                            // 占位阶段用空 BookPage（非 null）参与组合，使 PageView 的
                            // weight(1f) 测量 Column 能首帧量出正文净高度并回传。
                            val pg = pages.getOrNull(pageIndex) ?: BookPage(emptyList())
                            PageView(
                                page = pg,
                                bodyStyle = bodyTextStyle,
                                indentTextUnit = indentTextUnit,
                                paragraphGap = (paragraphGapPx / density.density).dp,
                                sideMargin = sideMargin,
                                // 【根治底部留白】把分页器使用的行高像素原样传给渲染层，每行 Text
                                // 强制占满这个高度，保证「渲染实际高度 == 分页计算高度」。
                                // 此前每行 Text 无显式高度，Compose 按字体自然行高绘制（通常 < lineHeightPx），
                                // 分页器以为填满、实际却没填满 → 每页底部留白，调页眉页脚都无效。
                                lineHeightDp = with(density) { lineHeightPx.toDp() },
                                titleBlockDp = titleBlockDp,
                                decorImageDp = decorImageDp,
                                hits = hits,
                                currentHitIndex = searchMatchIndex,
                                paragraphStarts = pg.paragraphStarts,
                                styledSpans = pg.styledSpans,
                                contentInset = contentInset,
                                topSafeInset = statusBarTop,
                                headerHeight = headerHeight,
                                headerText = pg.chapterTitle,
                                lineGap = lineGapDp,
                                footerPadding = footerHeight,
                                onBodySize = { w, h ->
                                    // 宽高同时实测：宽度用于分页测量换行点（根治"意/义"被拆），
                                    // 高度用于分页行数（根治底部留白）。都加容差节流避免抖动重排。
                                    if (w > 0 && (bodyViewportWidthPx == 0 ||
                                            kotlin.math.abs(w - bodyViewportWidthPx) > 1)
                                    ) {
                                        bodyViewportWidthPx = w
                                    }
                                    if (h > 0 && (bodyViewportHeightPx == 0 ||
                                            kotlin.math.abs(h - bodyViewportHeightPx) > lineHeightPx * 0.2f)
                                    ) {
                                        bodyViewportHeightPx = h
                                    }
                                }
                            )
                        }
                    }

                }

                // 后台全书排版中：骨架阶段页数是临时占位值，不是真实总页数。
                // 用 paging.complete 判据（与进度/跳转门闩一致，null 历史缓存视为完整）：
                // 命中分页缓存时虽 parseComplete=false，但页面已是完整书，不应误显"加载中"；
                // 全书排版完成、占位被真实正文替换后才消失，故不会滞后于骨架占位。
                val parsingBody = paging.complete == false && !loading && error == null

                // 【加载提示超时】大书后台全书排版可能持续较久，提示若一直悬挂既难看、
                // 其中的无限旋转动画还会持续占用渲染线程耗电。这里在提示出现后最多显示
                // 3.5 秒即自动收起（动画随组合移除而停止，不再耗电）；底下的页码统计
                // （ReaderFooter 的 parsing 参数）不受影响，仍显示"页码统计中…"直到
                // 排版真正完成，用户仍能感知后台进度。
                var hintDismissed by remember { mutableStateOf(false) }
                LaunchedEffect(parsingBody) {
                    if (parsingBody) {
                        hintDismissed = false
                        delay(3500L)
                        hintDismissed = true
                    } else {
                        hintDismissed = false
                    }
                }
                val showParsingHint = parsingBody && !hintDismissed

                // 后台排版悬浮提示：悬浮在页脚上方居中，淡入淡出，不拦截触摸。
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = navBarBottom + if (settings.showFooter) 38.dp else 12.dp)
                ) {
                    ParsingHint(visible = showParsingHint)
                }

                // 经典阅读风格页脚：左侧电量+时间，右侧全书页码进度（当前页/总页）。
                if (settings.showFooter) {
                    ReaderFooter(
                        currentPage = currentPageIndex + 1,
                        totalPages = pages.size,
                        parsing = parsingBody,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = navBarBottom)
                    )
                }

                if (showMenu) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = statusBarTop)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回书架")
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = book?.title ?: "阅读",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    val percent = ((book?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
                                    Text(
                                        text = "第 ${currentChapterIndex + 1}/${parsed?.chapters?.size ?: 0} 章 · $percent%",
                                        maxLines = 1,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { showToc = true }) {
                                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = "目录")
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ToolButton(icon = Icons.Default.Search, label = "搜索") {
                                    showSearch = !showSearch
                                }
                                ToolButton(icon = Icons.Default.Bookmark, label = "书签") {
                                    showBookmarks = true
                                }
                                // 目录入口常驻底部工具栏（此前只藏在顶部下拉菜单，用户找不到）。
                                ToolButton(icon = Icons.AutoMirrored.Filled.List, label = "目录") {
                                    showToc = true
                                }
                                ToolButton(icon = Icons.Default.BookmarkAdd, label = "加签") {
                                    val ci = currentChapterIndex
                                    val chapStart = chapterStartPage.getOrNull(ci) ?: 0
                                    val chapEnd = (chapterStartPage.getOrNull(ci + 1) ?: pages.size) - 1
                                    val chapFraction = if (chapEnd <= chapStart) 0f
                                        else (currentPageIndex - chapStart).toFloat() / (chapEnd - chapStart).toFloat()
                                    val excerpt = parsed?.chapters?.getOrNull(ci)?.text?.take(80).orEmpty()
                                    vm.addBookmark(ci, chapFraction, excerpt)
                                }
                                ToolButton(icon = Icons.Default.TextFields, label = "排版") {
                                    showSettings = !showSettings
                                }
                            }
                            if (showSearch) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextField(
                                        value = searchQuery,
                                        onValueChange = { vm.setSearchQuery(it) },
                                        placeholder = { Text("在本章搜索") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        val n = hits.size
                                        if (n > 0) vm.setSearchMatchIndex((searchMatchIndex - 1 + n) % n)
                                    }) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "上一处")
                                    }
                                    IconButton(onClick = {
                                        val n = hits.size
                                        if (n > 0) vm.setSearchMatchIndex((searchMatchIndex + 1) % n)
                                    }) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "下一处")
                                    }
                                    Text(
                                        text = if (searchQuery.isBlank() || hits.isEmpty()) ""
                                            else "${(searchMatchIndex.coerceIn(0, hits.lastIndex) + 1)}/${hits.size}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    IconButton(onClick = {
                                        showSearch = false
                                        vm.setSearchQuery("")
                                    }) {
                                        Icon(Icons.Default.Close, contentDescription = "关闭搜索")
                                    }
                                }
                            }
                        }
                    }
                }
                if (showSettings) {
                    // 字体目录扫描属于磁盘 IO，之前在组合期每次重组都做两次，是面板卡顿主因。
                    // 这里只在字体设置变化时扫描一次并缓存。
                    val customFontFile = remember(settings.customFontName) {
                        FontProvider.customFontFiles(context).firstOrNull()
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = navBarBottom),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 12.dp
                    ) {
                        ReaderSettingsPanel(vm, settings, bookmarks.size, customFontFile)
                    }
                }
            }
        }
    }

    if (showToc) {
        ModalBottomSheet(onDismissRequest = { showToc = false }) {
            Text(
                "目录",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            LazyColumn(modifier = Modifier.heightIn(max = 480.dp)) {
                items(parsed?.chapters.orEmpty(), key = { it.index }) { ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.jumpToChapter(ch.index, chapterStartPage.getOrNull(ch.index) ?: 0)
                                showToc = false
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ch.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ch.index == currentChapterIndex) {
                            Icon(Icons.Default.Check, contentDescription = "当前章节", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    if (showBookmarks) {
        ModalBottomSheet(onDismissRequest = { showBookmarks = false }) {
            Text(
                "书签",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (bookmarks.isEmpty()) {
                Text("还没有书签，阅读时点击顶部书签图标添加", modifier = Modifier.padding(20.dp))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(bookmarks, key = { it.id }) { mark ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val ci = mark.chapterIndex.coerceIn(0, chapterStartPage.lastIndex.coerceAtLeast(0))
                                    val start = chapterStartPage.getOrNull(ci) ?: 0
                                    val end = (chapterStartPage.getOrNull(ci + 1) ?: pages.size) - 1
                                    val target = start + ((mark.position / 1000f) * (end - start).coerceAtLeast(0)).roundToInt()
                                    vm.jumpToBookmark(mark, target.coerceIn(0, pages.lastIndex.coerceAtLeast(0)))
                                    showBookmarks = false
                                }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("第 ${mark.chapterIndex + 1} 章", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    mark.excerpt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { vm.deleteBookmark(mark) }) {
                                Icon(Icons.Default.Stop, contentDescription = "删除书签")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 单页渲染：标题、文字行（含搜索高亮）、插图。行按分页引擎的测量结果逐行还原。 */
@Composable
private fun PageView(
    page: BookPage?,
    bodyStyle: TextStyle,
    indentTextUnit: androidx.compose.ui.unit.TextUnit,
    paragraphGap: Dp,
    sideMargin: Dp = 24.dp,
    lineHeightDp: Dp = 0.dp,
    titleBlockDp: Dp,
    decorImageDp: Dp,
    hits: List<SearchHit>,
    currentHitIndex: Int,
    paragraphStarts: List<Int>,
    styledSpans: List<com.ereader.app.data.model.StyledSpan>,
    contentInset: Dp,
    topSafeInset: Dp = 0.dp,
    headerHeight: Dp,
    headerText: String,
    lineGap: Dp = 0.dp,
    footerPadding: Dp = 0.dp,
    onBodySize: (Int, Int) -> Unit = { _, _ -> }
) {
    // 本章主色（出现最多的鲜艳段落色），供「散落中性色碎片」兜底跟随；按 styledSpans 缓存一次。
    val chapterMainColor = remember(styledSpans) {
        styledSpans.filter { it.isParagraphStyle && it.color?.let(::isVividTextColor) == true }
            .groupingBy { it.color }.eachCount().maxByOrNull { it.value }?.key
    }
    // 左右边距与分页引擎共用 sideMargin（主流阅读器实测屏宽 6.6%，约 26dp），保证换行点一致。
    // 关键：页面高度来自 Pager 页面 Box 的实测值（onSizeChanged），已反映当前系统下
    // 真实的可用区（无论是否 edge-to-edge），这里不再叠加 statusBar/navBar，避免重复扣减。
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = sideMargin,
                end = sideMargin,
                // 顶部叠加物理安全区，避开挖孔前置摄像头；沉浸式下 statusBarTop 来自
                // statusBarsIgnoringVisibility（普通 insets 隐藏后为 0）。
                top = topSafeInset + contentInset,
                bottom = contentInset + footerPadding
            ),
    ) {
        // 经典阅读风格页眉：每页左上角灰色小字显示当前章节名，不随内容滚动。
        // 关键修复（章节名被裁）：此前用 Modifier.height(headerHeight=18dp) 固定高度，
        // 13.sp 中文行高约 19-20dp，超出固定高度会被裁掉上半截（"内容提要"只剩下半）。
        // 改为 heightIn(min = headerHeight) 让文字自然撑开、绝不裁切；分页侧的 headerHeight
        // 仍作为最小占位，正文从页眉下方开始，两者不会重叠。
        // 【根治底部行被裁】页眉区必须「无文字时也占固定高度」：
        // 占位空页(chapterTitle="")过去因 isNotBlank 为假直接不画页眉 → weight(1f) 正文区
        // 多分到 headerHeight(18dp) → onBodyHeight 回传偏大值 → 分页按偏大高度多塞一行 →
        // 真实页(有页眉)渲染时最后一行溢出被裁。改为始终画一个占 headerHeight 的页眉容器，
        // 占位页与真实页正文区高度严格一致，测量值不再随有无页眉跳动。
        Text(
            text = headerText,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.42f),
            // 页眉灰色小字，相对 22sp 正文取 13sp（与稳定的正文字号配套）。
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(headerHeight)
        )
        // 页眉与正文之间留一行空白，正文不再紧贴页眉（主流阅读器风格，与分页多扣的一行对应）。
        Spacer(Modifier.height(lineGap))
        // 【根治「首次打开慢」】原逻辑 page==null||blocks 空就 return，导致全书分页尚未完成时
        // 占位空页不渲染正文 Column → onBodyHeight 永不触发 → bodyViewportHeightPx 恒为 0 →
        // paging 先用公式高度算一遍全书，渲染出页后又测到实测高度、key 变化再算一遍全书。
        // 现在仅当 page 真正为 null 才返回；占位空页（blocks 空）也渲染下面的 weight(1f) 测量
        // Column，首帧即可量出真实正文高度，让分页只做一次（首次省一半时间，二次省一次重组）。
        if (page == null) return
        // 预按段落分组搜索命中，避免每行都 O(n) 过滤（翻页/搜索时的组合开销主因之一）。
        val hitsByPara = remember(hits) { hits.groupBy { it.paragraphIndex } }
        // 正文区：靠上排布（主流阅读器风格）。正文从页眉下方紧密起排，
        // 富余空白自然留在页尾，避免垂直居中造成的上下对称大留白。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                // 实测正文区净宽高并回传：宽度决定分页换行点、高度决定每页行数，
                // 分页与渲染共用同一实测值，消除理论屏宽/实测页宽不一致导致的行末少字。
                // weight(1f) 的尺寸由父容器分配、与内容无关，故各页测得值一致且稳定。
                .onSizeChanged { onBodySize(it.width, it.height) },
            verticalArrangement = Arrangement.Top
        ) {
        page.blocks.forEachIndexed { blockIndex, block ->
            when (block) {
                is PageBlock.Title -> {
                    // 固定高度与分页预留共用 titleBlockDp，保证扉页与正文不重叠。
                    val (badge, subtitle) = splitChapterTitle(block.text)
                    if (block.isEpub) {
                        // ===== EPUB 原书样式（参考主流阅读器）=====
                        // 章首装饰图（六边形 logo）居中 → 「第22章」小字 → 「船员守则」宋体大字，
                        // 全部居中、无标签块/无紫字/无虚线，忠实还原打开 EPUB 的观感。
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(titleBlockDp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top
                        ) {
                            // 【标题上移 + 与正文拉开】由垂直居中改为顶部对齐：标题整体靠上，
                            // 列尾用 weight 撑满剩余空间，把留白全部留在标题下方与正文之间。
                            Spacer(Modifier.height(6.dp))
                            // 装饰图区固定占位：有图显示图、无图留空，各章标题位置统一。
                            // 【重组优化】ImageRequest 用 remember 缓存：组合体内直接 build 会在
                            // 每次翻页/高亮重组时新建请求对象，触发无谓的图请求重建。
                            if (block.decorImage != null) {
                                val decorContext = LocalContext.current
                                val decorReq = remember(block.decorImage, decorContext) {
                                    coil.request.ImageRequest.Builder(decorContext)
                                        .data(block.decorImage)
                                        .crossfade(true)
                                        .build()
                                }
                                AsyncImage(
                                    model = decorReq,
                                    contentDescription = "章首装饰",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .height(decorImageDp)
                                        .fillMaxWidth(0.42f)
                                )
                            } else {
                                Spacer(Modifier.height(decorImageDp))
                            }
                            Spacer(Modifier.height(10.dp))
                            if (badge.isNotBlank()) {
                                Text(
                                    text = badge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    style = TextStyle(
                                        fontFamily = bodyStyle.fontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = bodyStyle.fontSize * 0.86f,
                                        letterSpacing = 1.sp,
                                        textAlign = TextAlign.Center
                                    )
                                )
                            }
                            if (subtitle.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = subtitle,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    style = TextStyle(
                                        fontFamily = bodyStyle.fontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = bodyStyle.fontSize * 1.5f,
                                        letterSpacing = 1.sp,
                                        textAlign = TextAlign.Center
                                    )
                                )
                            }
                            // 【标题离正文拉开】剩余空间全部撑在标题下方：标题靠块顶、正文紧贴块底，
                            // 两者之间的呼吸最大化（此前居中排列时标题下方几乎无留白，紧贴正文）。
                            Spacer(Modifier.weight(1f))
                        }
                    } else {
                        // ===== TXT 智能排版样式：玫红圆角标签块 + 紫色艺术字副标题 + 点状虚线 =====
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(titleBlockDp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (badge.isNotBlank()) {
                                // 玫红标签块（如「第 001 章」），白色粗体。
                                Box(
                                    modifier = Modifier
                                        .background(ChapterBadgeColor, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = badge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = bodyStyle.fontSize * 1.02f,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }
                            if (subtitle.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                // 紫色标题副标题（如「划重点?」），粗正体 + 柔和阴影。
                                // 用户要求标题用正体，不用斜体。
                                Text(
                                    text = subtitle,
                                    color = ChapterSubtitleColor,
                                    style = TextStyle(
                                        fontFamily = bodyStyle.fontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontStyle = FontStyle.Normal,
                                        fontSize = bodyStyle.fontSize * 1.9f,
                                        letterSpacing = 2.sp,
                                        shadow = Shadow(
                                            color = Color(0x40661BB2),
                                            offset = Offset(1f, 2f),
                                            blurRadius = 3f
                                        )
                                    )
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            // 点状虚线分隔线。
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                            ) {
                                drawLine(
                                    color = ChapterDashColor,
                                    start = Offset(0f, size.height / 2),
                                    end = Offset(size.width, size.height / 2),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 6.dp.toPx()), 0f)
                                )
                            }
                        }
                    }
                }
                is PageBlock.Image -> {
                    if (block.isFullPage) {
                        // 大图满页显示（主流阅读器风格）：占满整个正文区，Fit 等比缩放居中，
                        // 不裁剪、不留大片空白。图片按原比例最大化到恰好铺满可用区。
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = coil.request.ImageRequest.Builder(LocalContext.current)
                                    .data(block.path)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "插图",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        // 行内小图：按原图比例撑满页宽、高度自适应，不裁剪。
                        val maxH = with(LocalDensity.current) { block.heightPx.toDp() }
                        AsyncImage(
                            model = coil.request.ImageRequest.Builder(LocalContext.current)
                                .data(block.path)
                                .crossfade(true)
                                .build(),
                            contentDescription = "插图",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxH)
                        )
                        // 同样：页底最后一块是插图时不画段距，省去页尾无效空白。
                        if (blockIndex != page.blocks.lastIndex) {
                            Spacer(Modifier.height(paragraphGap))
                        }
                    }
                }
                is PageBlock.Line -> {
                    val line = block.line
                    val paraHits = hitsByPara[line.paragraphIndex].orEmpty()
                    val paraGlobalStart = paragraphStarts.getOrNull(line.paragraphIndex)

                    // forEach 是 inline，必须用 key 给每行独立的 remember 槽位，避免相互串位。
                    key(line.paragraphIndex, line.charStart) {
                        val onBg = MaterialTheme.colorScheme.onBackground
                        // 【浅字看不清根治】页面背景色，用于对所有上屏字色做对比度保护。
                        val pageBg = MaterialTheme.colorScheme.background
                        val lineGlobalStart = paraGlobalStart?.let { it + line.charStart }
                        // 标签块在本行的局部区间（章内全局坐标换算），供圆角胶囊背景绘制。
                        // 与 styledText 内的 block 判定同源，保证底色与白字严格对齐。
                        // 三重：区间起、止、标签底色（取原书 span 背景色，忠实还原主流阅读器配色）。
                        val tagRanges = remember(styledSpans, lineGlobalStart, line.text.length) {
                            val out = mutableListOf<Triple<Int, Int, Color>>()
                            if (lineGlobalStart != null) {
                                val lineEnd = lineGlobalStart + line.text.length
                                styledSpans.forEach { sp ->
                                    if (sp.isBlock && sp.intersects(lineGlobalStart, lineEnd)) {
                                        val a = (sp.start - lineGlobalStart).coerceAtLeast(0).coerceAtMost(line.text.length)
                                        val b = (sp.end - lineGlobalStart).coerceAtMost(line.text.length)
                                        if (a < b) out += Triple(a, b, sp.background?.let { Color(it) } ?: Color(0xFF3D5AFE))
                                    }
                                }
                            }
                            out.toList()
                        }
                        val styledText = remember(
                            paraHits, currentHitIndex, onBg, pageBg, styledSpans, lineGlobalStart,
                            chapterMainColor
                        ) {
                            // isVividTextColor 为 Pagination.kt 顶层共享函数：分页层字体归一
                            // 与渲染层字色上色严格对称，避免中性色碎片在两处规则不一致。
                            val rich = mutableListOf<RichMark>()
                            // ===== 恢复精排（精准版）=====
                            // 上一轮为消除「正文个别字色/底色不一致」把 styledSpans 全部丢弃，
                            // 连深绿大标题/紫罗兰小标题/宝蓝标签块也一起消失了。本轮精准恢复
                            // 两类结构性精排，继续抑制散落的行内字色/底色（避免「橙红字绿底」复发）：
                            //   ① isBlock                      → 宝蓝底白字标签块
                            //   ② isParagraphStyle + 鲜艳色    → 语义标题色（深绿大标题/紫罗兰小标题）
                            //   ③ 普通行内 color/bg/bold        → 仍忽略，正文保持统一
                            if (lineGlobalStart != null && styledSpans.isNotEmpty()) {
                                val lineEnd = lineGlobalStart + line.text.length
                                // 【段内字色一致性兜底】原书常把个别字（如「请勿商业传播！」中的
                                // 「传播」）拆成独立 span 并赋予中性色/特殊字体。中性色 span 按规则
                                // 不上色，就露出默认黑字，与整段主色（如橙红）割裂。
                                // 仅当本行确有「被忽略的中性色段落样式碎片」时才启用兜底，避免误染
                                // 普通正文：① 段内混色——覆盖本行的鲜艳主色直接兜底整行；
                                // ② 碎片独立成段——取全章出现最多的鲜艳段落色兜底。
                                // 语义标题色/标签块随后由更具体的 mark 覆盖，不受影响。
                                val lineSpans = styledSpans.filter {
                                    it.isParagraphStyle && it.intersects(lineGlobalStart, lineEnd)
                                }
                                val vividCover = lineSpans.firstOrNull { sp ->
                                    sp.color?.let(::isVividTextColor) == true
                                }?.color
                                val hasNeutralFragment = lineSpans.any { sp ->
                                    sp.color?.let(::isVividTextColor) != true
                                }
                                val paraMainColor = vividCover ?: if (hasNeutralFragment) chapterMainColor else null
                                if (paraMainColor != null) {
                                    // 【浅字看不清根治】段落主色上屏前做对比度保护：浅底浅字自动加深。
                                    rich += RichMark(0, line.text.length, color = ensureReadableTextColor(paraMainColor, pageBg))
                                }
                                styledSpans.forEach spanLoop@{ sp ->
                                    if (!sp.intersects(lineGlobalStart, lineEnd)) return@spanLoop
                                    val a = (sp.start - lineGlobalStart).coerceAtLeast(0).coerceAtMost(line.text.length)
                                    val b = (sp.end - lineGlobalStart).coerceAtMost(line.text.length)
                                    if (a >= b) return@spanLoop
                                    when {
                                        sp.isBlock -> rich += RichMark(
                                            a, b,
                                            color = sp.color?.let { Color(it) } ?: Color.White,
                                            bg = sp.background?.let { Color(it) } ?: Color(0xFF3D5AFE.toInt()),
                                            bold = true, block = true
                                        )
                                        sp.isParagraphStyle && sp.color != null && isVividTextColor(sp.color) ->
                                            rich += RichMark(a, b, color = ensureReadableTextColor(sp.color, pageBg))
                                        else -> return@spanLoop
                                    }
                                }
                            }
                            // 搜索命中背景（优先级高于普通字色）。
                            paraHits.forEach hitLoop@{ hit ->
                                val a = (hit.start - line.charStart).coerceAtLeast(0)
                                val b = (hit.end - line.charStart).coerceAtMost(line.text.length)
                                if (a >= b) return@hitLoop
                                val isCurrent = hit.index == currentHitIndex
                                rich += RichMark(a, b, bg = if (isCurrent) Color(0xFFFFB74D) else Color(0xFFFFE082))
                            }

                            if (rich.isEmpty()) {
                                AnnotatedString(line.text)
                            } else {
                                buildAnnotatedString {
                                    // 收集所有区间边界，切分成若干小段，每段合并所有覆盖它的样式。
                                    val bounds = sortedSetOf(0, line.text.length)
                                    rich.forEach { bounds += it.a.coerceIn(0, line.text.length); bounds += it.b.coerceIn(0, line.text.length) }
                                    val points = bounds.toList()
                                    for (i in 0 until points.size - 1) {
                                        val a = points[i]
                                        val b = points[i + 1]
                                        if (a >= b) continue
                                        val covering = rich.filter { it.a <= a && it.b >= b }
                                        var color: Color? = null
                                        var bg: Color? = null
                                        var bold = false
                                        var isBlock = false
                                        covering.forEach { m ->
                                            m.color?.let { color = it }
                                            m.bg?.let { bg = it }
                                            bold = bold || m.bold
                                            isBlock = isBlock || m.block
                                        }
                                        val seg = line.text.substring(a, b)
                                        val hasStyle = color != null || bg != null || bold || isBlock
                                        if (!hasStyle) {
                                            append(seg)
                                        } else {
                                            // 标签块的圆角底色由外层 drawBehind 绘制，这里只保留白字+粗体，
                                            // 避免 SpanStyle 的矩形底色盖住圆角胶囊的四角。
                                            // 搜索高亮仍用矩形 bg（是其语义所需）。
                                            // 【浅字看不清根治】最终上屏前统一做对比度保护；标签块白字
                                            // 在彩色底上（bg!=null 且 isBlock）保持原样，避免误加深。
                                            val finalColor = color ?: onBg
                                            // 【高亮遮字根治】构造 ARGB 必须带最高 8 位 alpha(0xFF)。
                                            // 旧代码 (r shl 16)|(g shl 8)|b 漏掉 alpha，得到 0x00RRGGBB，
                                            // Color(alpha=0) 让所有带样式 span 的文字完全透明——
                                            // 高亮句只剩黄色底块、文字看不见，正是用户所见问题。
                                            val fgArgb = (0xFF000000.toInt()) or
                                                ((finalColor.red * 255).toInt() shl 16) or
                                                ((finalColor.green * 255).toInt() shl 8) or
                                                (finalColor.blue * 255).toInt()
                                            val safeColor = if (isBlock) finalColor else
                                                ensureReadableTextColor(fgArgb, pageBg)
                                            withStyle(
                                                SpanStyle(
                                                    color = safeColor,
                                                    background = if (isBlock) Color.Transparent else (bg ?: Color.Transparent),
                                                    fontWeight = if (bold) FontWeight.Bold else null
                                                )
                                            ) { append(seg) }
                                        }
                                    }
                                }
                            }
                        }
                        // ===== EPUB CSS 段落样式执行 =====
                        // 与 Paginator.paginate 的测量样式严格一致：字体族/对齐/首行缩进
                        // 都从 LaidLine 携带的 CSS 提取结果构建，保证换行点不错位。
                        // 【正文统一两端对齐】与分页侧 Paginator 的 paraAlign 判定严格同源：
                        // justify/left/未声明 一律两端对齐（中文小说正文惯例，消除行尾参差）；
                        // 仅 center/right 保留原书（标题/落款/诗歌）。
                        val align = when (line.textAlign) {
                            "center" -> TextAlign.Center
                            "right" -> TextAlign.Right
                            else -> TextAlign.Justify
                        }
                        // 【两端对齐·可靠方案】Compose 的 TextAlign.Justify 只拉伸"非末行"，
                        // 而每行是独立 Text（=末行），故单行永不拉伸——这正是右边对不齐的根因。
                        // 上一版用 letterSpacing 手动补偿字距，受测量/渲染字距微差与缓存序列化影响，
                        // 补偿量常算成 0 或不足，仍参差。现改为对"非段末行"在文本末尾追加一个换行，
                        // 制造"本行之后还有一行"，Compose 原生 Justify 即自动把本行字距均分到铺满
                        // 页宽；追加的空行落在锁定的单行高度之外被裁掉，视觉无影响。段末行不追加，
                        // 保持左对齐（中文排版惯例：段末不拉伸）。Center/Right 等原书样式不动。
                        // 【两端对齐·根治】Compose 的 TextAlign.Justify 对中文无空格文本不拉伸字距
                        // （只拉伸词间空格），单行更是末行永不拉伸——这是右边一直对不齐的真正根因。
                        // 尾随 \n 方案对中文同样无效；唯一可靠做法是手动 letterSpacing 补偿。
                        // 上一版 letterSpacing 失败的根因：softWrap 默认开启，补偿后行宽略超页宽
                        // 就把末字挤到第二行被固定行高裁掉，视觉上仍是"右边空一格+掉字"。
                        // 本版：① 用分页时算好的 justifyExtraSp 补偿（数学上恰好铺满可用宽度，
                        // 因为分页测量与渲染是同一引擎、同一套 style）；② softWrap=false 强制单行，
                        // 杜绝末字被挤到第二行。不再做运行时闭环微调，避免重组循环/Pager 复用串位。
                        val needJustify = align == TextAlign.Justify && !line.endsParagraph &&
                            line.justifyExtraSp > 0f
                        val lineStyle = remember(bodyStyle, indentTextUnit, line.indentFirst,
                            line.fontFamilyHint, line.textAlign, line.textIndentEm,
                            needJustify, line.justifyExtraSp) {
                            val resolvedFont = epubFontFamily(line.fontFamilyHint) ?: bodyStyle.fontFamily
                            // 与分页测量侧同规则：负缩进/超大缩进钳制，防止版权页掉字、封面页出屏。
                            val indent = line.textIndentEm?.takeIf { it > 0f }
                                ?.let { (it.coerceIn(0f, 3f) * bodyStyle.fontSize.value).sp }
                                ?: indentTextUnit
                            // 居中/右对齐的标题行不做首行缩进：否则视觉中心右移、标题不居中。
                            val suppressIndent = align == TextAlign.Center || align == TextAlign.Right
                            val extraSp = if (needJustify) line.justifyExtraSp else 0f
                            bodyStyle.copy(
                                fontFamily = resolvedFont,
                                // 补偿行用 Start + letterSpacing（Justify 会覆盖 letterSpacing）。
                                textAlign = if (needJustify) TextAlign.Start else align,
                                letterSpacing = spUnit(bodyStyle.letterSpacing.value + extraSp),
                                textIndent = TextIndent(
                                    firstLine = if (line.indentFirst && !suppressIndent) indent else 0.sp
                                )
                            )
                        }
                        val renderText = styledText
                        // 【根治底部留白】显式高度 = 分页器 lineHeightPx，保证渲染与分页严格一致。
                        // Text 默认按字体自然行高绘制，可能小于 style.lineHeight，导致分页以为填满、
                        // 实际没填满而底部留白。这里强制锁高；lineHeight 远大于字体自然行高，不会裁字。
                        val rowModifier = if (lineHeightDp > 0.dp) {
                            Modifier.fillMaxWidth().height(lineHeightDp)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                        // 标签块圆角胶囊：拿本行真实排版结果定位每个 tag 区间的像素盒，
                        // 用 drawBehind 在文字下层画圆角底色，视觉贴近「蓝底白字标签」。
                        // 只在确有待绘制标签时挂 drawBehind，普通行零额外开销，不影响秒开。
                        var tagLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        val tagModifier = if (tagRanges.isNotEmpty()) {
                            rowModifier.drawBehind {
                                val layout = tagLayout ?: return@drawBehind
                                val textLen = layout.layoutInput.text.length
                                tagRanges.forEach { (a, b, tagColor) ->
                                    val start = a.coerceIn(0, textLen)
                                    val end = (b - 1).coerceIn(start, (textLen - 1).coerceAtLeast(0))
                                    val sb = layout.getBoundingBox(start)
                                    val eb = layout.getBoundingBox(end)
                                    val padX = 6.dp.toPx()
                                    val padY = 3.dp.toPx()
                                    drawRoundRect(
                                        color = tagColor,
                                        topLeft = Offset(sb.left - padX, sb.top - padY),
                                        size = Size(
                                            (eb.right - sb.left) + padX * 2f,
                                            (eb.bottom - sb.top) + padY * 2f
                                        ),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                }
                            }
                        } else rowModifier
                        // 【防裁字·双保险】两端对齐行绝不允许 Clip：
                        // ① overflow=Visible：即便补偿后宽度因字距取整/字形度量微差略微超过
                        //    contentWidth，也只让末字贴边，绝不裁剪笔画——这是"字被截断"的直接根因。
                        //    默认 TextOverflow.Clip 会把越界的半个字切掉，正是用户所见"字不完整"。
                        // ② softWrap=false：补偿行禁止把末字挤到第二行被固定行高裁掉。
                        // 配合分页侧留出的 safePad 余量，末字稳稳落在可视区内，右边缘仍整齐。
                        Text(
                            text = renderText,
                            color = onBg,
                            style = lineStyle,
                            softWrap = !needJustify,
                            overflow = if (needJustify) TextOverflow.Visible else TextOverflow.Clip,
                            modifier = tagModifier,
                            // 用 Text 的 onTextLayout 拿到真实排版结果，供标签块圆角背景定位。
                            // 【重组优化】绝大多数正文行无标签（tagRanges 为空），无需写布局状态；
                            // 无条件写 tagLayout 会让翻页时每页几十行都触发一次无效重组。
                            // AnnotatedString 版 Text 的 onTextLayout 不可为 null，故空标签行给空回调。
                            onTextLayout = if (tagRanges.isNotEmpty()) {
                                { result -> tagLayout = result }
                            } else { _ -> }
                        )
                        // 【根治页底空白】段间距只在「本页还有后续内容」时画。
                        // 页的最后一行即便恰是段落末，也不画 Spacer——否则页底多出 22dp 空白，
                        // 叠加行数取整余量后视觉上接近一整行空白（用户截图所见）。
                        // 注意：分页器 Paginator 内部仍按段距累加 usedPx 决定换行，这里仅省去
                        // 页底那一个不可见的 Spacer，不改变换行点/分页结果，排版逐字一致。
                        if (line.endsParagraph && blockIndex != page.blocks.lastIndex) {
                            Spacer(Modifier.height(paragraphGap))
                        }
                    }
                }
            }
        }
        } // 关闭正文垂直居中 Column
    }
}

/**
 * 经典阅读风格底部信息栏：左侧实时电量 + 时钟，右侧全书页码进度（当前页 / 总页）。
 * 全书连续分页后，页序号是整本书统一的，跨章不断号。
 * 电量读取系统 sticky 广播；时钟每分钟刷新一次，开销极低。
 * [parsing] 为 true（后台全书排版中）时总页数尚未确定，右侧显示"统计中"避免跳动的假页数。
 */
@Composable
private fun ReaderFooter(
    currentPage: Int,
    totalPages: Int,
    parsing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var batteryLevel by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }

    // 【耗电修复】电量用一次性 sticky 广播读取，不再常驻协程。
    LaunchedEffect(Unit) {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(null, filter)?.let { intent ->
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            batteryLevel = if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else -1
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
    }

    val footerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (charging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryFull,
            contentDescription = "电量",
            tint = footerColor,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (batteryLevel >= 0) "$batteryLevel%" else "",
            style = MaterialTheme.typography.labelSmall,
            color = footerColor
        )
        Spacer(Modifier.width(10.dp))
        // 【耗电修复】用系统 TextClock 显示时间：由系统闹钟按分钟对齐刷新，App 侧零定时器、
        // 零协程、零每分钟唤醒，彻底消除此前 while(true) 无限循环协程的后台唤醒开销。
        // Composable 取值（颜色/字号）需在 factory lambda 外计算后捕获。
        val clockColorArgb = footerColor.toArgb()
        val clockTextSp = MaterialTheme.typography.labelSmall.fontSize.value
        AndroidView(
            factory = { ctx ->
                android.widget.TextClock(ctx).apply {
                    format24Hour = "HH:mm"
                    format12Hour = "HH:mm"
                    setTextColor(clockColorArgb)
                    textSize = clockTextSp
                    isSingleLine = true
                }
            },
            modifier = Modifier
        )
        Spacer(Modifier.weight(1f))
        // 后台全书排版中：骨架阶段的总页数只是"每章一页占位"的临时值，远小于真实页数，
        // 直接显示会误导（数字还会随排版推进跳动）。此时显示"页码统计中"，完成后显示真实总页。
        Text(
            text = when {
                parsing -> "页码统计中…"
                totalPages > 0 -> "$currentPage / $totalPages"
                else -> ""
            },
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * 后台全书排版加载提示：一个悬浮在页面底部（页脚上方）的半透明胶囊，
 * 左侧是平滑旋转的进度环，右侧是「正在加载中，请稍后…」文案。
 * 仅渐进打开 EPUB、后台 parseRest 补全正文期间显示；排版完成自动淡出消失。
 * 用 AnimatedVisibility 做淡入淡出，不拦截触摸（不消费指针事件），不影响翻页/点击。
 */
@Composable
private fun ParsingHint(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 260)),
        exit = fadeOut(animationSpec = tween(durationMillis = 320))
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "parsing-hint-spin")
        val rotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "parsing-hint-rotation"
        )
        val hintColor = MaterialTheme.colorScheme.onBackground
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shadowElevation = 6.dp,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotation },
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = hintColor.copy(alpha = 0.12f)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "正在加载中，请稍后…",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = hintColor.copy(alpha = 0.82f)
                )
            }
        }
    }
}

/** 顶栏工具按钮：图标 + 短标签，点击区域大，便于准确点击。 */
@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .background(
                if (tint != Color.Unspecified) tint.copy(alpha = 0.10f) else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp), tint = tint)
        Spacer(Modifier.height(2.dp))
        Text(
            label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = if (tint != Color.Unspecified) tint else Color.Unspecified
        )
    }
}

@Composable
private fun ReaderSettingsPanel(
    vm: ReaderViewModel,
    s: ReadingSettings,
    bookmarkCount: Int,
    customFontFile: java.io.File?
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字号", modifier = Modifier.width(52.dp))
            IconButton(onClick = { vm.updateFontSize((s.fontSize - 1f).coerceIn(12f, 36f)) }) {
                Text("−", fontSize = 20.sp)
            }
            Text("${s.fontSize.toInt()}sp", modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
            IconButton(onClick = { vm.updateFontSize((s.fontSize + 1f).coerceIn(12f, 36f)) }) {
                Text("＋", fontSize = 20.sp)
            }
            Spacer(Modifier.width(12.dp))
            Text("行距", modifier = Modifier.width(40.dp))
            DebouncedSlider(
                value = s.lineHeight,
                valueRange = 1.1f..2.4f,
                onCommit = { vm.updateLineHeight(it) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字体", modifier = Modifier.width(52.dp))
            FilterChip(
                selected = s.font == ReaderFont.CUSTOM,
                enabled = customFontFile != null,
                onClick = { customFontFile?.let { vm.updateCustomFont(it.name) } },
                label = { Text("自定义") }
            )
            Spacer(Modifier.width(6.dp))
            listOf(ReaderFont.SERIF, ReaderFont.SYSTEM, ReaderFont.SANS, ReaderFont.MONO).forEach { font ->
                FilterChip(
                    selected = s.font == font,
                    onClick = { vm.updateFont(font) },
                    // 【换行修复】标签已压到 2 字；再强制单行不软换行，杜绝任何机型上挤成两行。
                    label = { Text(font.label, maxLines = 1, softWrap = false) },
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字重", modifier = Modifier.width(52.dp))
            FilterChip(selected = s.fontWeight <= 400, onClick = { vm.updateFontWeight(400) }, label = { Text("常规") })
            Spacer(Modifier.width(6.dp))
            FilterChip(selected = s.fontWeight >= 600, onClick = { vm.updateFontWeight(700) }, label = { Text("加粗") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("背景", modifier = Modifier.width(52.dp))
            ReaderTheme.entries.forEach { theme ->
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(30.dp)
                        .background(
                            brush = Brush.linearGradient(listOf(theme.background, theme.surface)),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = if (theme == s.theme) 2.dp else 1.dp,
                            color = if (theme == s.theme) MaterialTheme.colorScheme.primary else Color.Gray,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { vm.updateTheme(theme) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("亮度", modifier = Modifier.width(52.dp))
            DebouncedSlider(
                value = s.brightness,
                valueRange = 0.2f..1f,
                onCommit = { vm.updateBrightness(it) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("模式", modifier = Modifier.width(52.dp))
            Text("左右滑动翻页 · 点击中间唤菜单", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.width(8.dp))
            Text("书签 $bookmarkCount", style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("音量键翻页", modifier = Modifier.weight(1f))
            Switch(checked = s.volumeKeyTurn, onCheckedChange = { vm.updateVolumeTurn(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("屏幕常亮", modifier = Modifier.weight(1f))
            Switch(checked = s.keepScreenOn, onCheckedChange = { vm.updateKeepAwake(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("首行缩进", modifier = Modifier.weight(1f))
            Switch(checked = s.paragraphIndent, onCheckedChange = { vm.updateIndent(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("底部信息栏", modifier = Modifier.weight(1f))
            Switch(checked = s.showFooter, onCheckedChange = { vm.updateShowFooter(it) })
        }
    }
}

/**
 * 去抖滑块：拖动过程只更新本地状态（纯 UI，零磁盘写入、零整章重排），
 * 松手才提交一次到 DataStore。外部值变化（如设置页改过）在空闲时同步回来。
 */
@Composable
private fun DebouncedSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var local by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!dragging) local = value
    }
    Slider(
        value = local,
        onValueChange = { dragging = true; local = it },
        onValueChangeFinished = { dragging = false; onCommit(local) },
        valueRange = valueRange,
        modifier = modifier
    )
}
