package com.ereader.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val chapterIndex: Int,
    /** 章节内滚动比例 × 1000（0~1000），与字号无关。 */
    val position: Int,
    val excerpt: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
