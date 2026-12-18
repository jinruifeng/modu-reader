package com.ereader.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 一次阅读会话记录。进入阅读器时开始计时，退出时结算写入。
 * 通过会话表可统计：今日时长、累计时长、单本时长，且不改动已有 books 表结构。
 */
@Entity(tableName = "reading_sessions")
data class ReadingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    /** 会话开始时间戳。 */
    val startTime: Long,
    /** 实际阅读时长（毫秒），已扣除过短的空会话。 */
    val durationMs: Long,
    /** 归属日期 yyyy-MM-dd，便于按日聚合。 */
    val date: String
)
