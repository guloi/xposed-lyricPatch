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
import com.lyricpatch.pages.anim.CustomAnimsPage

/** 动画编辑器独立页面：列表、编辑、叠加和 JSON 都在 [CustomAnimsPage] 里 */
class CustomAnimsActivity : PredictiveBackActivity() {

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
        setContent {
            LyricPatchTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) {
                    CustomAnimsPage(
                        onBack = { finishPage() },
                        initialPage = intent.getIntExtra(EXTRA_PAGE, 0),
                    )
                }
            }
        }
    }
}
