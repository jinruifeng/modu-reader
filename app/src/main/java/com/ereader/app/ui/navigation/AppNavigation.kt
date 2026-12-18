package com.ereader.app.ui.navigation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ereader.app.ui.reader.ReaderScreen
import com.ereader.app.ui.shelf.ShelfScreen
import com.ereader.app.ui.settings.SettingsScreen

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val context = LocalContext.current

    NavHost(navController = navController, startDestination = "shelf") {
        composable("shelf") {
            // 在书架按返回键 = 彻底退出 App，结束全部 Activity 并退出进程，不留耗电后台进程。
            BackHandler {
                (context as? Activity)?.let { activity ->
                    activity.finishAffinity()
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
            }
            ShelfScreen(
                onOpenBook = { id -> navController.navigate("reader/$id") },
                onSettings = { navController.navigate("settings") }
            )
        }
        composable(
            route = "reader/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.LongType })
        ) { entry ->
            ReaderScreen(
                bookId = entry.arguments?.getLong("bookId") ?: 0L,
                onBack = { navController.popBackStack() }
            )
        }
        composable("settings") {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
