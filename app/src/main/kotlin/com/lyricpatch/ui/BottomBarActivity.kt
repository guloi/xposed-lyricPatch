package com.lyricpatch.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.pages.settings.BottomBarPage

/** 底边栏设置页容器；内容在 pages/settings/BottomBarPage.kt */
class BottomBarActivity : PredictiveBackActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)
        UiPrefs.load(this)
        setContent {
            LyricPatchTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) {
                    BottomBarPage(onBack = { finishPage() })
                }
            }
        }
    }
}
