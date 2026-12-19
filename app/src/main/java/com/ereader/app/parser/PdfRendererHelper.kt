package com.ereader.app.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** PDF 页面按需渲染并缓存，避免导入大文件时一次性渲染所有页。 */
object PdfRendererHelper {
    /** 页面渲染目标宽度（像素）。高度按原页宽高比换算。 */
    private const val RENDER_WIDTH = 1100

    /** 单页渲染目标文件（带缓存目录）。 */
    private fun pageFile(context: Context, uri: Uri, index: Int): File {
        val dir = File(context.cacheDir, "pdf_${uri.toString().hashCode()}").apply { mkdirs() }
        return File(dir, "page_$index.jpg")
    }

    /**
     * 底层单页渲染：调用方已持有打开的 [renderer] 与 [dest] 目录。
     * bitmap 的 native 内存必须在 finally 释放，page 也必须关闭，否则大图反复渲染会累积到 OOM/FD 耗尽。
     */
    private fun renderPage(renderer: PdfRenderer, index: Int, dest: File) {
        if (index !in 0 until renderer.pageCount) throw IllegalArgumentException("页码越界：$index")
        val page = renderer.openPage(index)
        try {
            val width = RENDER_WIDTH
            val height = (page.height * width.toFloat() / page.width).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                FileOutputStream(dest).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            } finally {
                bitmap.recycle()
            }
        } finally {
            page.close()
        }
    }

    /** 单页渲染（封面、翻到未缓存页时用）：一次 openFD + 一个 renderer，用完即关。 */
    fun ensurePage(context: Context, uri: Uri, index: Int): String {
        val dest = pageFile(context, uri, index)
        if (dest.exists() && dest.length() > 0) return dest.absolutePath

        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("无法打开 PDF 文件")
        var renderer: PdfRenderer? = null
        try {
            renderer = PdfRenderer(pfd)
            renderPage(renderer, index, dest)
        } finally {
            renderer?.close()
            pfd.close()
        }
        return dest.absolutePath
    }

    /**
     * 【省电/提速】批量渲染扫描版 PDF 的多页：全程只 openFileDescriptor 一次、只构造一个 PdfRenderer。
     *
     * 旧实现里 ReaderScreen 的 imagePathByChapter 对每个 IMAGES 章都调 ensurePage——每页都要
     * openFileDescriptor + new PdfRenderer（构造时解析整本 PDF 的 xref/结构，大书很慢）+ 1100px
     * bitmap + JPEG 写盘。一本几百页的扫描 PDF 首次打开要串行构造几百次 PdfRenderer，是打开慢、
     * 发热耗电的大头。改为一次打开、循环渲染缺失页，结果逐页一致，只是把重复的「开门/关门」合并。
     *
     * 已缓存页（dest 存在且非空）直接跳过，零渲染。任单页渲染失败不影响其它页，返回全量路径映射
     * （未成功的页路径可能无文件，AsyncImage 显示空，与旧实现单页失败行为一致）。
     */
    fun ensurePages(context: Context, uri: Uri, count: Int): Map<Int, String> {
        val dir = File(context.cacheDir, "pdf_${uri.toString().hashCode()}").apply { mkdirs() }
        val result = LinkedHashMap<Int, String>(count)
        val pending = mutableListOf<Pair<Int, File>>()
        for (i in 0 until count) {
            val dest = File(dir, "page_$i.jpg")
            result[i] = dest.absolutePath
            if (!(dest.exists() && dest.length() > 0)) pending += (i to dest)
        }
        if (pending.isEmpty()) return result

        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("无法打开 PDF 文件")
        var renderer: PdfRenderer? = null
        try {
            val r = PdfRenderer(pfd)
            renderer = r
            for ((i, dest) in pending) {
                runCatching { renderPage(r, i, dest) }
            }
        } finally {
            renderer?.close()
            pfd.close()
        }
        return result
    }

    fun clearCache(context: Context, uri: Uri) {
        File(context.cacheDir, "pdf_${uri.toString().hashCode()}").deleteRecursively()
    }
}
