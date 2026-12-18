package com.ereader.app

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.ereader.app.ui.navigation.AppNavigation
import com.ereader.app.ui.theme.EReaderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 声明支持边到边，由 Compose 通过 insets padding 精确避让状态栏/导航栏
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { (application as EReaderApp).submitImport(it) }
        }

        setContent {
            EReaderTheme {
                AppNavigation()
            }
        }
    }

    /**
     * 音量键翻页：处于阅读页且开启「音量键翻页」时拦截用于翻页。
     * 在 Activity 层拦截比 Compose 焦点稳定得多。
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val app = application as EReaderApp
        if (app.inReader && app.volumeKeyTurnEnabled && EReaderApp.isPageKey(keyCode)) {
            app.emitPageKey(if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) -1 else 1)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
