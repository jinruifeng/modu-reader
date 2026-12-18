package com.ereader.app.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ereader.app.EReaderApp
import com.ereader.app.data.model.PageMode
import com.ereader.app.data.model.ReadingSettings
import com.ereader.app.data.model.ReaderFont
import com.ereader.app.data.model.ReaderTheme
import com.ereader.app.data.repository.BookRepository
import com.ereader.app.ui.reader.FontProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as EReaderApp).container.settings

    val settings: StateFlow<ReadingSettings> = store.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ReadingSettings()
    )

    private val repository = (application as EReaderApp).container.repository

    // ===== 阅读统计：一次性快照，避免 5 个 Room Flow 常驻监听导致进入页卡顿与反复重组 =====
    private val _stats = MutableStateFlow(BookRepository.ReadingStats())
    val stats: StateFlow<BookRepository.ReadingStats> = _stats.asStateFlow()

    init {
        viewModelScope.launch {
            _stats.value = repository.readStats(recentFromDate())
        }
    }

    /** 导出全部书签摘录到用户选择的 Uri（SAF，纯本地，不联网）。完成回调 (成功, 提示)。 */
    fun exportNotes(target: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val content = repository.exportBookmarksAsText()
                getApplication<Application>().contentResolver.openOutputStream(target)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("无法写入文件")
            }.onSuccess {
                onResult(true, "摘录已导出")
            }.onFailure {
                onResult(false, "导出失败：${it.message ?: "未知错误"}")
            }
        }
    }

    private fun recentFromDate(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -13)
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)
    }

    fun setTheme(v: ReaderTheme) = viewModelScope.launch { store.setTheme(v) }
    fun setFontSize(v: Float) = viewModelScope.launch { store.setFontSize(v) }
    fun setFont(v: ReaderFont) = viewModelScope.launch { store.setFont(v) }
    fun setFontWeight(v: Int) = viewModelScope.launch { store.setFontWeight(v) }
    fun setLineHeight(v: Float) = viewModelScope.launch { store.setLineHeight(v) }

    /** 导入字体文件，成功后切换到自定义字体。 */
    fun importFont(uri: Uri, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            FontProvider.importFont(getApplication(), uri)
                .onSuccess { name ->
                    store.setCustomFontName(name)
                    store.setFont(ReaderFont.CUSTOM)
                    onResult(true, "字体已导入")
                }
                .onFailure { onResult(false, "导入失败：${it.message ?: "未知错误"}") }
        }
    }

    fun customFonts() = FontProvider.customFontFiles(getApplication())
    fun setBrightness(v: Float) = viewModelScope.launch { store.setBrightness(v) }
    fun setPageMode(v: PageMode) = viewModelScope.launch { store.setPageMode(v) }
    fun setIndent(v: Boolean) = viewModelScope.launch { store.setParagraphIndent(v) }
    fun setVolume(v: Boolean) = viewModelScope.launch { store.setVolumeKeyTurn(v) }
    fun setKeepAwake(v: Boolean) = viewModelScope.launch { store.setKeepScreenOn(v) }
}
