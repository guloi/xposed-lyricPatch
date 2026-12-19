package com.lyricpatch.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lyricpatch.R
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.pages.settings.LogsPage

/** 运行日志独立页面：从「模块」设置进入。 */
class LogsActivity : ComponentActivity() {

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, LogsActivity::class.java)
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
        applyPredictiveBackTransition()
        setContent {
            LyricPatchTheme {
                LogsPage(onBack = { finishWithTransition() })
            }
        }
    }

    /** 返回由系统预测性手势预览；关闭时的过渡在 applyPredictiveBackTransition 中注册。 */
    private fun finishWithTransition() {
        finish()
    }
}
