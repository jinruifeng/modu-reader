package com.ereader.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import com.ereader.app.data.model.ReaderTheme

/** 阅读主题跟随用户选择的护眼背景色，而非跟随系统深色模式。 */
@Composable
fun EReaderTheme(
    theme: ReaderTheme = ReaderTheme.EYE_CARE,
    content: @Composable () -> Unit
) {
    // 边到边显示时，按背景明暗设置状态栏图标颜色，保证时间/信号/电量始终清晰。
    val context = LocalContext.current
    DisposableEffect(theme) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val lightIcons = theme != ReaderTheme.NIGHT
            controller.isAppearanceLightStatusBars = lightIcons
            controller.isAppearanceLightNavigationBars = lightIcons
        }
        // 【系统栏图标滞留修复】阅读页内层 EReaderTheme(theme=NIGHT) 退出时若不清空，
        // 白色状态栏图标会滞留在浅色书架上（外层默认 EYE_CARE 的 effect key 未变不会重跑）。
        // 这里在销毁时恢复浅色背景对应的深色图标；若外层仍是夜读，其自身 effect 会再次覆盖，无副作用。
        onDispose {
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = true
                controller.isAppearanceLightNavigationBars = true
            }
        }
    }
    val colors = lightColorScheme(
        primary = theme.accent,
        onPrimary = Color.White,
        primaryContainer = theme.surface,
        onPrimaryContainer = theme.onBackground,
        secondary = theme.accent,
        onSecondary = Color.White,
        background = theme.background,
        onBackground = theme.onBackground,
        surface = theme.surface,
        onSurface = theme.onBackground,
        surfaceVariant = theme.surface,
        onSurfaceVariant = theme.onBackground.copy(alpha = 0.72f),
        outline = theme.onBackground.copy(alpha = 0.18f)
    )
    MaterialTheme(colorScheme = colors, typography = Typography(), content = content)
}
