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
    fun ensurePage(context: Context, uri: Uri, index: Int): String {
        val dir = File(context.cacheDir, "pdf_${uri.toString().hashCode()}").apply { mkdirs() }
        val dest = File(dir, "page_$index.jpg")
        if (dest.exists() && dest.length() > 0) return dest.absolutePath

        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IllegalStateException("无法打开 PDF 文件")
        // 【FD 泄漏修复】PdfRenderer 构造必须在 try 内：损坏/不支持的 PDF 构造即抛异常，
        // 旧代码构造在 try 外，异常时 pfd 永不 close，反复打开会耗尽 FD。
        var renderer: PdfRenderer? = null
        try {
            renderer = PdfRenderer(pfd)
            require(index in 0 until renderer.pageCount) { "页码越界：$index" }
            val page = renderer.openPage(index)
            try {
                val width = 1100
                val height = (page.height * width.toFloat() / page.width).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                // 【OOM 根治】bitmap 的 native 内存必须在 finally 释放：渲染或压缩任一步抛异常
                // 时，旧代码 bitmap.recycle() 被跳过，大图（1100px 宽）native 内存滞留在堆外，
                // 反复失败会累积到 OOM。放到 finally 后无论成功失败都即时回收。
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
        } finally {
            renderer?.close()
            pfd.close()
        }
        return dest.absolutePath
    }

    fun clearCache(context: Context, uri: Uri) {
        File(context.cacheDir, "pdf_${uri.toString().hashCode()}").deleteRecursively()
    }
}
