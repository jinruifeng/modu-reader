package com.ereader.app.data.model

import androidx.compose.ui.graphics.Color

/** 长时间阅读友好的背景主题（含夜间）。
 * accent 为经典阅读风格的强调色，用于章节标题、正文小标题、页脚。
 * onBackground 采用比纯黑更柔和的深灰墨色，长时间阅读不易疲劳。 */
enum class ReaderTheme(
    val label: String,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val accent: Color
) {
    // 主流阅读器护眼主题实测色：背景 #F0ECE0（米黄纸色）、正文 #39352A（深棕墨色），
    // 比旧版 #F6F2E7 更沉稳、长时间阅读更不刺眼，与打开 EPUB 的观感一致。
    EYE_CARE("护眼米黄", Color(0xFFF0ECE0), Color(0xFF39352A), Color(0xFFE8E2D4), Color(0xFF5B8A8C)),
    PAPER("素纸白", Color(0xFFFAF9F5), Color(0xFF33302B), Color(0xFFF0EDE4), Color(0xFF4C7F86)),
    SEPIA("暖羊皮", Color(0xFFF0E4D0), Color(0xFF4A3B2A), Color(0xFFE3D3B8), Color(0xFF8A6A45)),
    MINT("薄荷绿", Color(0xFFE8F1E9), Color(0xFF2E3B32), Color(0xFFD8E7DA), Color(0xFF3E8064)),
    SKY("浅天青", Color(0xFFE9F0F4), Color(0xFF2C3940), Color(0xFFD9E5EC), Color(0xFF3A7285)),
    NIGHT("夜读深色", Color(0xFF202225), Color(0xFFC9CDD2), Color(0xFF2B2E32), Color(0xFF6FB3B5));

    companion object {
        fun fromName(name: String): ReaderTheme = entries.firstOrNull { it.name == name } ?: EYE_CARE
    }
}

enum class PageMode { PAGED, SCROLL }

/** 正文字体族。CUSTOM 时从应用内部目录加载用户导入的字体文件。 */
enum class ReaderFont(val label: String) {
    // 【排版面板换行修复】标签统一压到 2 字，5 个字体 chip 横排不再挤到换行。
    // 枚举 name 不变（持久化仍按 SERIF/SYSTEM/SANS/MONO/CUSTOM），仅改展示文案。
    SERIF("宋体"),
    SYSTEM("默认"),
    SANS("黑体"),
    MONO("等宽"),
    CUSTOM("自定义");

    companion object {
        fun fromName(name: String): ReaderFont = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

data class ReadingSettings(
    val theme: ReaderTheme = ReaderTheme.EYE_CARE,
    // 排版变量保持为经过验证的稳定值：宋体在部分 Android 设备上 Serif 缺失会 fallback，
    // 导致分页测量与逐行渲染换行点不一致（文字错乱），故默认仍用系统黑体 22sp。
    // 用户可在设置里自行选宋体/其它字号；自定义字体与 EPUB 原书 CSS 字体不受此默认值影响。
    val fontSize: Float = 22f,
    val font: ReaderFont = ReaderFont.SANS,
    /** 用户导入字体后持久化的文件名（保存在 filesDir/fonts 下），为空表示尚未导入。 */
    val customFontName: String = "",
    /** 字重：默认常规，中文正文字号下加粗易糊成一团、显得密密麻麻，常规更清晰舒展（主流阅读器正文即常规字重）。 */
    val fontWeight: Int = 400,
    /** 行距倍数，默认 2.2，对齐主流阅读器宽松行距（行中心距约为字宽 2.2 倍）。 */
    val lineHeight: Float = 2.2f,
    val brightness: Float = 1f,
    val pageMode: PageMode = PageMode.PAGED,
    val paragraphIndent: Boolean = true,
    /** 底部信息栏（电量、时间、全书字数进度），主流阅读器风格。 */
    val showFooter: Boolean = true,
    val volumeKeyTurn: Boolean = false,
    val keepScreenOn: Boolean = false
)
