package com.lyricpatch.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.pages.settings.BottomBarPage

/** 底边栏设置页容器；内容在 pages/settings/BottomBarPage.kt */
class BottomBarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)
        UiPrefs.load(this)
        applyPredictiveBackTransition()
        setContent {
            LyricPatchTheme {
                BottomBarPage(onBack = { finishWithTransition() })
            }
        }
    }

    /** 返回由系统预测性手势预览；关闭时的过渡在 applyPredictiveBackTransition 中注册。 */
    private fun finishWithTransition() {
        finish()
    }
}
