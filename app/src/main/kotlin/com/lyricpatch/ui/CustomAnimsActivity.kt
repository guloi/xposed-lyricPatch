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
import com.lyricpatch.pages.anim.CustomAnimsPage

/** 动画编辑器独立页面：列表、编辑、叠加和 JSON 都在 [CustomAnimsPage] 里 */
class CustomAnimsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PAGE = "page"

        /** 从设置页进入；跟着「页面过渡」开关决定是否加自定义切页动画 */
        fun start(context: Context, page: Int = 0) {
            val intent = Intent(context, CustomAnimsActivity::class.java)
                .putExtra(EXTRA_PAGE, page)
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
                CustomAnimsPage(
                    onBack = { finishWithTransition() },
                    initialPage = intent.getIntExtra(EXTRA_PAGE, 0),
                )
            }
        }
    }

    /** 返回由系统预测性手势预览；关闭时的过渡在 applyPredictiveBackTransition 中注册。 */
    private fun finishWithTransition() {
        finish()
    }
}
