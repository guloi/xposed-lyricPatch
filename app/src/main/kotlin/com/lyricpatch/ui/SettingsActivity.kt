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
import com.lyricpatch.pages.settings.SettingsPage

/** 分类设置详情页：由设置入口页带着分类名启动 */
class SettingsActivity : PredictiveBackActivity() {

    companion object {
        const val EXTRA_CATEGORY = "category"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)
        UiPrefs.load(this)
        val category = intent.getStringExtra(EXTRA_CATEGORY) ?: "歌词"
        setContent {
            LyricPatchTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) {
                    SettingsPage(category = category, onBack = { finishPage() })
                }
            }
        }
    }
}
