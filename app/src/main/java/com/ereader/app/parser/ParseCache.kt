package com.ereader.app.parser

import android.content.Context
import android.net.Uri
import com.ereader.app.data.model.BookFormat
import com.ereader.app.data.model.ParsedBook
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

/**
 * 解析结果落盘缓存。
 *
 * 背景：打开一本书时每次都要全量解析——EPUB 要解压图片、读全部 CSS、对每章跑 Jsoup +
 * CSS 层叠；一本几百章的小说耗时数秒。导入时其实已经解析过一次（取元数据），打开又解析一次，
 * 两次全量劳动。这里把第一次的 ParsedBook 序列化到 filesDir，二次打开直接反序列化，秒开。
 *
 * 缓存有效性：以「文件绝对路径 + 大小 + 最后修改时间 + 格式」为指纹，任一变化即失效，
 * 保证书籍文件被替换/更新后不会读到旧内容。写入用 .tmp + rename 原子替换，杜绝半截文件。
 */
object ParseCache {
    // v3：章节标题智能识别（覆盖更多命名格式 + 清洗水印乱码）后需让旧缓存失效，换目录名强制重建。
    private const val DIR = "parse_cache_v6"

    /**
     * 【进程内解析缓存】同一进程内二次打开/切书返回时，直接复用内存中的完整 ParsedBook，
     * 免去磁盘读取与 Java 反序列化（大书 36MB / 数十万对象，实测数百毫秒且耗 IO/CPU 电量）。
     * 与 PagingCache 的内存层配合，把"二次打开"从"读盘反序列化"降为"纯内存命中"。
     * 每本书的指纹做 key。容量从 2 提到 8：原容量下「打开A→打开B→打开C→回到A」时 A 早被挤出，
     * 反复切书都会退化到磁盘反序列化。8 本覆盖绝大多数书架的近期阅读集，切书稳定内存秒开。
     * sizeOf 按"本"计（每本 1），实际大书对象由系统内存回收兜底，不会硬性 OOM。
     */
    private val memCache = object : android.util.LruCache<String, ParsedBook>(8) {
        override fun sizeOf(key: String, value: ParsedBook): Int = 1
    }

    // 缓存记录的包装：携带指纹用于校验，外加解析结果本体。
    private data class Entry(
        val path: String,
        val size: Long,
        val modified: Long,
        val format: BookFormat,
        val book: ParsedBook
    ) : Serializable

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).apply { if (!exists()) mkdirs() }

    /** 从内部文件 URI 取指纹；非 file scheme（如 content://）无法稳定定位，直接返回 null 跳过缓存。 */
    private fun fingerprint(uri: Uri): Triple<String, Long, Long>? {
        if (uri.scheme != "file") return null
        val path = uri.path ?: return null
        val f = File(path)
        if (!f.exists()) return null
        return Triple(f.absolutePath, f.length(), f.lastModified())
    }

    private fun keyOf(path: String): String = Integer.toHexString(path.hashCode())

    /**
     * 【二次打开秒开·零成本通道】只查进程内内存缓存，不读磁盘、不反序列化。
     * 同进程内切书返回/重进已读过的书时，完整 ParsedBook 已在内存，直接返回即可——
     * 跳过 parseHead 的结构解析 + 首屏章 Jsoup + 骨架分页，也跳过 parseRest 的磁盘读取。
     * 冷启动（内存未命中）返回 null，走原有 parseHead → parseRest 渐进路径，行为不变。
     */
    fun getIfMemory(uri: Uri, format: BookFormat): ParsedBook? {
        val fp = fingerprint(uri) ?: return null
        return memCache.get("${fp.first}|${fp.second}|${fp.third}|${format.name}")
    }

    fun get(context: Context, uri: Uri, format: BookFormat): ParsedBook? {
        val fp = fingerprint(uri) ?: return null
        val memKey = "${fp.first}|${fp.second}|${fp.third}|${format.name}"
        // 【内存命中】进程内直接返回完整书，零磁盘 IO、零反序列化。
        memCache.get(memKey)?.let { return it }
        val file = File(cacheDir(context), "${keyOf(fp.first)}.bin")
        if (!file.exists()) return null
        return try {
            BufferedInputStream(FileInputStream(file)).use { bis ->
                ObjectInputStream(bis).use { ois ->
                    val e = ois.readObject() as? Entry ?: return null
                    // 指纹一致才可用：路径、大小、修改时间、格式全部匹配。
                    if (e.path == fp.first && e.size == fp.second &&
                        e.modified == fp.third && e.format == format
                    ) {
                        // 磁盘命中回填内存：本次进程内后续再打开本书即零 IO。
                        memCache.put(memKey, e.book)
                        e.book
                    } else null
                }
            }
        } catch (t: Throwable) {
            // 缓存损坏/版本不兼容：删除，下次重新解析，绝不让坏缓存阻断打开。
            runCatching { file.delete() }
            null
        }
    }

    fun put(context: Context, uri: Uri, format: BookFormat, book: ParsedBook) {
        val fp = fingerprint(uri) ?: return
        // 完整书立即进内存缓存：本次会话内后续打开直接命中，无需等磁盘。
        if (book.chapters.isNotEmpty()) {
            memCache.put("${fp.first}|${fp.second}|${fp.third}|${format.name}", book)
        }
        val tmp = File(cacheDir(context), "${keyOf(fp.first)}.tmp")
        val dst = File(cacheDir(context), "${keyOf(fp.first)}.bin")
        try {
            BufferedOutputStream(FileOutputStream(tmp)).use { bos ->
                ObjectOutputStream(bos).use { oos ->
                    oos.writeObject(Entry(fp.first, fp.second, fp.third, format, book))
                    oos.flush()
                }
            }
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            // 写缓存失败不影响主流程（仍能正常打开），仅损失加速效果。
        }
    }

    /** 删除某本书的解析缓存（磁盘 + 进程内内存层）。 */
    fun clear(context: Context, uriString: String) {
        val path = runCatching { Uri.parse(uriString).path }.getOrNull() ?: return
        runCatching { File(cacheDir(context), "${keyOf(path)}.bin").delete() }
        runCatching { File(cacheDir(context), "${keyOf(path)}.tmp").delete() }
        // 同步清除内存层：否则删除书籍后，进程内仍持有该书的 ParsedBook，
        // 既占内存，又可能在同路径文件被替换时读到旧解析结果。内存 key 含指纹前缀，
        // 用遍历匹配 path 的方式按前缀剔除对应条目。
        val prefix = "$path|"
        memCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { memCache.remove(it) }
    }
}
