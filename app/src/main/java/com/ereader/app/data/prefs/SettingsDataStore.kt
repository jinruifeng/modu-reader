package com.ereader.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ereader.app.data.model.PageMode
import com.ereader.app.data.model.ReadingSettings
import com.ereader.app.data.model.ReaderFont
import com.ereader.app.data.model.ReaderTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ereader_settings")

class SettingsDataStore(private val context: Context) {

    val settings: Flow<ReadingSettings> = context.dataStore.data.map { p ->
        // 换 key 做一次性迁移：老版本默认开启音量键翻页，这里改为默认关闭，
        // 用新 key 避免升级安装后被旧值 true 覆盖；用户仍可在设置中重新开启。
        val volumeTurn = p[KEY_VOLUME_TURN_V2] ?: false
        (context.applicationContext as? com.ereader.app.EReaderApp)?.volumeKeyTurnEnabled = volumeTurn
        ReadingSettings(
            theme = ReaderTheme.fromName(p[KEY_THEME] ?: ReaderTheme.EYE_CARE.name),
            // 换 key 迁移回退：上一版把默认改成宋体24sp，但 Serif 在部分设备 fallback 导致
            // 分页测量与渲染错位（TXT 文字错乱）。新 key V4 让升级用户回到稳定的黑体22sp，
            // 用户仍可在设置里自选宋体/字号。
            fontSize = p[KEY_FONT_SIZE_V4] ?: 22f,
            font = ReaderFont.fromName(p[KEY_FONT_V4] ?: ReaderFont.SANS.name),
            customFontName = p[KEY_CUSTOM_FONT] ?: "",
            // 换 key 做一次性迁移：正文默认改为常规字重（加粗在小字号下糊成一团、显密），
            // 老用户升级后自动生效，仍可在设置里改回加粗。
            fontWeight = p[KEY_FONT_WEIGHT_V3] ?: 400,
            // 换 key 迁移回退到稳定的 2.2（上一版 2.15 属于字距精调，与字体一起回退避免叠加变量）。
            lineHeight = p[KEY_LINE_HEIGHT_V5] ?: 2.2f,
            brightness = p[KEY_BRIGHTNESS] ?: 1f,
            pageMode = runCatching { PageMode.valueOf(p[KEY_PAGE_MODE] ?: "PAGED") }
                .getOrDefault(PageMode.PAGED),
            paragraphIndent = p[KEY_INDENT] ?: true,
            showFooter = p[KEY_SHOW_FOOTER] ?: true,
            volumeKeyTurn = volumeTurn,
            keepScreenOn = p[KEY_KEEP_AWAKE] ?: false
        )
    }.catch {
        // 【设置读取防崩溃】DataStore 磁盘数据损坏时会抛 IOException，若不捕获，
        // ReaderViewModel/SettingsViewModel 收集该 Flow 会崩溃且每次读都抛、无法自恢复。
        // 退回默认值，让 App 保持可用（下次 edit 会重写健康数据）。
        emit(ReadingSettings())
    }

    suspend fun setTheme(theme: ReaderTheme) = putString(KEY_THEME, theme.name)
    suspend fun setFontSize(value: Float) = putFloat(KEY_FONT_SIZE_V4, value)
    suspend fun setFont(font: ReaderFont) = putString(KEY_FONT_V4, font.name)
    suspend fun setCustomFontName(name: String) = putString(KEY_CUSTOM_FONT, name)
    suspend fun setFontWeight(value: Int) = putInt(KEY_FONT_WEIGHT_V3, value)
    suspend fun setLineHeight(value: Float) = putFloat(KEY_LINE_HEIGHT_V5, value)
    suspend fun setBrightness(value: Float) = putFloat(KEY_BRIGHTNESS, value)
    suspend fun setPageMode(mode: PageMode) = putString(KEY_PAGE_MODE, mode.name)
    suspend fun setParagraphIndent(value: Boolean) = putBoolean(KEY_INDENT, value)
    suspend fun setShowFooter(value: Boolean) = putBoolean(KEY_SHOW_FOOTER, value)
    suspend fun setVolumeKeyTurn(value: Boolean) {
        (context.applicationContext as? com.ereader.app.EReaderApp)?.volumeKeyTurnEnabled = value
        putBoolean(KEY_VOLUME_TURN_V2, value)
    }
    suspend fun setKeepScreenOn(value: Boolean) = putBoolean(KEY_KEEP_AWAKE, value)

    private suspend fun putString(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value }
    }

    private suspend fun putFloat(key: Preferences.Key<Float>, value: Float) {
        context.dataStore.edit { it[key] = value }
    }

    private suspend fun putBoolean(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    private suspend fun putInt(key: Preferences.Key<Int>, value: Int) {
        context.dataStore.edit { it[key] = value }
    }

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_FONT_SIZE = floatPreferencesKey("font_size")
        val KEY_FONT_SIZE_V2 = floatPreferencesKey("font_size_v2")
        val KEY_FONT_SIZE_V3 = floatPreferencesKey("font_size_v3")
        val KEY_FONT_SIZE_V4 = floatPreferencesKey("font_size_v4")
        val KEY_FONT = stringPreferencesKey("font_family")
        val KEY_FONT_V2 = stringPreferencesKey("font_family_v2")
        val KEY_FONT_V3 = stringPreferencesKey("font_family_v3")
        val KEY_FONT_V4 = stringPreferencesKey("font_family_v4")
        val KEY_CUSTOM_FONT = stringPreferencesKey("custom_font_name")
        val KEY_FONT_WEIGHT_V2 = intPreferencesKey("font_weight_v2")
        val KEY_FONT_WEIGHT_V3 = intPreferencesKey("font_weight_v3")
        val KEY_LINE_HEIGHT = floatPreferencesKey("line_height")
        val KEY_LINE_HEIGHT_V2 = floatPreferencesKey("line_height_v2")
        val KEY_LINE_HEIGHT_V3 = floatPreferencesKey("line_height_v3")
        val KEY_LINE_HEIGHT_V4 = floatPreferencesKey("line_height_v4")
        val KEY_LINE_HEIGHT_V5 = floatPreferencesKey("line_height_v5")
        val KEY_BRIGHTNESS = floatPreferencesKey("brightness")
        val KEY_PAGE_MODE = stringPreferencesKey("page_mode")
        val KEY_INDENT = booleanPreferencesKey("indent")
        val KEY_SHOW_FOOTER = booleanPreferencesKey("show_footer")
        val KEY_VOLUME_TURN_V2 = booleanPreferencesKey("volume_turn_v2")
        val KEY_KEEP_AWAKE = booleanPreferencesKey("keep_awake")
    }
}
