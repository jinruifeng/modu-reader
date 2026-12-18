package com.ereader.app

import android.app.Application
import android.content.Context
import android.net.Uri
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.ereader.app.data.db.BookDatabase
import com.ereader.app.data.repository.BookRepository
import com.ereader.app.data.prefs.SettingsDataStore

class EReaderApp : Application() {
    lateinit var container: AppContainer
        private set

    /**
     * 从文件管理器「用其他应用打开」导入的图书。
     * 用 StateFlow 保留待处理 URI（MainActivity.onCreate 早于 ShelfViewModel 订阅），
     * ViewModel 消费后通过 clearPendingImport 置空，确保只导入一次。
     */
    private val _pendingImport = MutableStateFlow<Uri?>(null)
    val pendingImport: kotlinx.coroutines.flow.StateFlow<Uri?> = _pendingImport

    fun submitImport(uri: Uri) { _pendingImport.value = uri }
    fun clearPendingImport() { _pendingImport.value = null }

    /** 音量键翻页开关的进程内缓存，供 Activity 在 onCreate 之外同步读取。 */
    @Volatile
    var volumeKeyTurnEnabled: Boolean = false

    /** Activity 捕获到的音量键（+1 下一页 / -1 上一页），阅读页订阅后翻页。 */
    private val _pageKeyEvents = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val pageKeyEvents: SharedFlow<Int> = _pageKeyEvents.asSharedFlow()

    fun emitPageKey(delta: Int) { _pageKeyEvents.tryEmit(delta) }

    /** 当前是否处于阅读页，决定是否拦截音量键。 */
    @Volatile
    var inReader: Boolean = false

    companion object {
        fun isPageKey(keyCode: Int): Boolean =
            keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    private val database = BookDatabase.get(context)
    val repository = BookRepository(context, database.bookDao())
    val settings = SettingsDataStore(context)
}
