package com.ereader.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ereader.app.data.model.Book
import com.ereader.app.data.model.Bookmark
import com.ereader.app.data.model.ReadingSession
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastReadAt DESC, addedAt DESC")
    fun observeBooks(): Flow<List<Book>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getBook(id: Long): Book?

    @Query("SELECT * FROM books")
    suspend fun allBooks(): List<Book>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: Book): Long

    @Update
    suspend fun update(book: Book)

    /**
     * 【进度落库竞态根治】只更新进度相关字段的原子 UPDATE。
     * 旧路径用 getBook→copy→update 的读-改-写，恢复固化(独立作用域)与翻页 debounce
     * (viewModelScope) 并发时可能读到同一旧值互相覆盖，导致进度回退；且整行 update
     * 会把并发修改的分组等字段写回旧值。原子 UPDATE 不读整行、只写这几列，彻底避免。
     */
    @Query("UPDATE books SET progress = :progress, lastChapter = :chapter, lastPosition = :position, lastReadAt = :readAt WHERE id = :bookId")
    suspend fun updateProgress(bookId: Long, progress: Float, chapter: Int, position: Int, readAt: Long)

    @Delete
    suspend fun delete(book: Book)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeBookmarks(bookId: Long): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY createdAt ASC")
    suspend fun bookmarksOnce(bookId: Long): List<Bookmark>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: Bookmark): Long

    @Delete
    suspend fun deleteBookmark(bookmark: Bookmark)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ReadingSession)

    /** 今日阅读时长（毫秒）。 */
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions WHERE date = :date")
    fun observeTodayDuration(date: String): Flow<Long>

    /** 累计阅读时长（毫秒）。 */
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions")
    fun observeTotalDuration(): Flow<Long>

    /** 某本书的累计阅读时长（毫秒）。 */
    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions WHERE bookId = :bookId")
    fun observeBookDuration(bookId: Long): Flow<Long>

    /** 最近若干天的每日时长，用于趋势展示。返回 (date, 时长)。 */
    @Query("SELECT date, SUM(durationMs) AS total FROM reading_sessions WHERE date >= :fromDate GROUP BY date ORDER BY date ASC")
    fun observeDailyDurations(fromDate: String): Flow<List<DailyDuration>>

    /** 累计阅读天数（去重 date）。 */
    @Query("SELECT COUNT(DISTINCT date) FROM reading_sessions")
    fun observeReadingDays(): Flow<Int>

    /** 会话总次数。 */
    @Query("SELECT COUNT(*) FROM reading_sessions")
    fun observeSessionCount(): Flow<Int>

    // ===== 一次性快照查询（设置页专用，避免 5 个 Flow 常驻监听反复重查）=====

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions WHERE date = :date")
    suspend fun todayDurationOnce(date: String): Long

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions")
    suspend fun totalDurationOnce(): Long

    @Query("SELECT COUNT(DISTINCT date) FROM reading_sessions")
    suspend fun readingDaysOnce(): Int

    @Query("SELECT COUNT(*) FROM reading_sessions")
    suspend fun sessionCountOnce(): Int

    @Query("SELECT date, SUM(durationMs) AS total FROM reading_sessions WHERE date >= :fromDate GROUP BY date ORDER BY date ASC")
    suspend fun dailyDurationsOnce(fromDate: String): List<DailyDuration>
}

data class DailyDuration(val date: String, val total: Long)
