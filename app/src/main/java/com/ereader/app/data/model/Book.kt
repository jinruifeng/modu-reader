package com.ereader.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String = "",
    /** 导入后复制到应用内部的文件 URI（file://），避免权限失效。 */
    val uriString: String = "",
    val format: BookFormat = BookFormat.UNKNOWN,
    /** 导出的封面文件路径（应用内部），为空时书架显示书名。 */
    val coverPath: String? = null,
    /** 自动生成主题背景的配色种子。 */
    val themeSeed: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastReadAt: Long = 0L,
    /** 阅读进度 0f..1f。 */
    val progress: Float = 0f,
    /** 最后阅读的章节索引。 */
    val lastChapter: Int = 0,
    /** 最后阅读位置：当前章节内的滚动比例 × 1000（0~1000），与字号无关。 */
    val lastPosition: Int = 0,
    val chapterCount: Int = 0,
    val fileSize: Long = 0L,
    /** 书架分组名（""=未分组）。用于分类管理，纯本地字段。 */
    val category: String = ""
)
