package com.ereader.app.ui.shelf

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ereader.app.EReaderApp
import com.ereader.app.data.model.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ShelfViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as EReaderApp
    private val repository = app.container.repository

    val books: StateFlow<List<Book>> = repository.books.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            app.pendingImport.collect { uri ->
                if (uri != null) {
                    app.clearPendingImport()
                    import(uri)
                }
            }
        }
        // 【封面串书自愈】冷启动后台修复历史版本因并行导入撞名导致的多本书共用同一封面。
        // 无重复时零开销，不阻塞书架秒开。
        viewModelScope.launch(Dispatchers.IO) {
            repository.repairDuplicateCovers()
        }
    }

    fun import(uri: Uri) {
        importAll(listOf(uri))
    }

    /** 批量导入：多本并复制到本地、并行解析，最后汇总成功/失败数量。 */
    fun importAll(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _busy.value = true
            // 并行导入：每本书的复制+解析互不依赖，并发可显著缩短多本导入的总耗时。
            val results = coroutineScope {
                uris.map { uri ->
                    async(Dispatchers.IO) { uri to repository.importBook(uri) }
                }.map { it.await() }
            }
            var ok = 0
            val failed: MutableList<String> = mutableListOf()
            for ((uri, result) in results) {
                result
                    .onSuccess { ok++ }
                    .onFailure { failed.add("${uri.lastPathSegment?.substringAfterLast('/') ?: "文件"}：${it.message ?: "未知错误"}") }
            }
            _busy.value = false
            _message.value = when {
                failed.isEmpty() -> "已加入书架 $ok 本图书"
                ok == 0 -> "导入失败：${failed.first()}"
                else -> "成功 $ok 本，失败 ${failed.size} 本（${failed.first()}）"
            }
        }
    }

    fun delete(book: Book) {
        viewModelScope.launch {
            repository.deleteBook(book)
            _message.value = "已移除：${book.title}"
        }
    }

    /** 移动书籍到分组；category 为空表示移出分组。 */
    fun setCategory(book: Book, category: String) {
        viewModelScope.launch {
            repository.setCategory(book.id, category)
            _message.value = if (category.isBlank()) "已移出分组：${book.title}" else "《${book.title}》→ ${category}"
        }
    }

    /** 查询所有分组名，供筛选栏使用。 */
    suspend fun categories(): List<String> = repository.allCategories()

    fun consumeMessage() {
        _message.value = null
    }
}
