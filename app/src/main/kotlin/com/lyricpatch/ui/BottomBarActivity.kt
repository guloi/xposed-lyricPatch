package com.lyricpatch.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lyricpatch.R
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.pages.settings.BottomBarPage

/** 底边栏设置页容器；内容在 pages/settings/BottomBarPage.kt */
class BottomBarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)
        UiPrefs.load(this)
        onBackPressedDispatcher.addCallback(this) { finishWithTransition() }
        setContent {
            LyricPatchTheme {
                BottomBarPage(onBack = { finishWithTransition() })
            }
        }
    }

    /** 返回：滑出动画和打开时对称；关掉「页面过渡」就退回系统默认 */
    private fun finishWithTransition() {
        finish()
        if (UiPrefs.pageTransition) {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.page_back_in, R.anim.page_back_out)
        }
    }
}
