package com.kos.zss.stats

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowInsetsControllerCompat
import com.kos.zss.stats.api.UpdateChecker
import com.kos.zss.stats.store.Settings
import com.kos.zss.stats.ui.MainScreen
import com.kos.zss.stats.ui.ZSSTheme
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 36 在 Android 15+ 强制 edge-to-edge，setDecorFitsSystemWindows 已失效。
        // 显式启用边到边，改由 Compose 层用 statusBarsPadding/navigationBarsPadding 避让系统栏。
        enableEdgeToEdge()
        setContent {
            ZSSTheme {
                SyncSystemBars()
                MainScreen()
            }
        }
        lifecycleScope.launch {
            UpdateChecker.check()?.let { info ->
                if (!isFinishing) UpdateChecker.showDialog(this@MainActivity, info)
            }
        }
    }

    /** 系统栏颜色跟随应用内主题：深色模式用深色栏+浅色图标，浅色模式反之 */
    @Composable
    private fun SyncSystemBars() {
        val systemDark = isSystemInDarkTheme()
        val dark = when (Settings.appearance) {
            1 -> false
            2 -> true
            else -> systemDark
        }
        LaunchedEffect(dark) {
            val w = window
            // edge-to-edge：系统栏透明，只让图标明暗跟随应用内主题
            val controller = WindowInsetsControllerCompat(w, w.decorView)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
}
