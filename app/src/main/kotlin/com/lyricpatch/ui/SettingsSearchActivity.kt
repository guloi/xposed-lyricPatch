package com.lyricpatch.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.lyricpatch.R
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.pages.settings.SettingsSearchPage

/** 设置搜索独立页面；铺满整屏，不走 Dialog 窗口，避免打开时闪动。 */
class SettingsSearchActivity : PredictiveBackActivity() {

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, SettingsSearchActivity::class.java)
            if (UiPrefs.pageTransition) {
                val options = ActivityOptions.makeCustomAnimation(
                    context,
                    R.anim.page_in,
                    R.anim.page_out,
                ).toBundle()
                context.startActivity(intent, options)
            } else {
                context.startActivity(intent)
            }
        }
    }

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
                    SettingsSearchPage(
                        onBack = { finishPage() },
                        onOpenCategory = { category -> openCategory(category) },
                    )
                }
            }
        }
    }

    private fun openCategory(category: String) {
        val intent = if (category == "外观") {
            Intent(this, BottomBarActivity::class.java)
        } else {
            Intent(this, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_CATEGORY, category)
        }
        if (UiPrefs.pageTransition) {
            val options = ActivityOptions.makeCustomAnimation(
                this,
                R.anim.page_in,
                R.anim.page_out,
            ).toBundle()
            startActivity(intent, options)
            // 等新页面打开动画播完再移除搜索页，避免两个窗口同时退场导致动画异常。
            window.decorView.postDelayed({ finish() }, 320L)
        } else {
            startActivity(intent)
            finish()
        }
    }
}
