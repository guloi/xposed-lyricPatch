package com.lyricpatch.ui

import android.os.Bundle
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * 独立设置页的返回手势：用 AndroidX OnBackPressedCallback 的 started/progressed/
 * cancelled/pressed 自己驱动返回预览，不依赖系统预测性返回动画。
 */
abstract class PredictiveBackActivity : ComponentActivity() {
    private var predictive = false
    private var finishing = false

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            if (finishing) return
            predictive = true
            val content = contentView() ?: return
            content.animate().cancel()
            applyProgress(content, 0f)
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            if (finishing) return
            predictive = true
            val content = contentView() ?: return
            applyProgress(content, backEvent.progress.coerceIn(0f, 1f))
        }

        override fun handleOnBackCancelled() {
            predictive = false
            if (finishing) return
            val content = contentView() ?: return
            content.animate().cancel()
            content.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(140L)
                .start()
        }

        override fun handleOnBackPressed() {
            if (finishing) return
            if (predictive) {
                predictive = false
                finishPredictive()
            } else {
                finishPage()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backCallback)
    }

    /** 页面里的返回按钮/完成按钮走这里。 */
    protected fun finishPage() {
        if (finishing) return
        val content = contentView()
        if (content == null || !UiPrefs.pageTransition) {
            finishing = true
            finish()
            return
        }
        finishing = true
        content.animate().cancel()
        finishWithAnimation(content, 200L)
    }

    private fun finishPredictive() {
        if (finishing) return
        finishing = true
        val content = contentView()
        if (content == null) {
            finishWithoutTransition()
            return
        }
        content.animate().cancel()
        finishWithAnimation(content, 120L)
    }

    private fun finishWithAnimation(content: View, duration: Long) {
        content.animate()
            .translationX(content.width * 0.12f)
            .alpha(0f)
            .setDuration(duration)
            .withEndAction { finishWithoutTransition() }
            .start()
    }

    private fun finishWithoutTransition() {
        // 自己已经播完动画，不再让系统叠一层关闭过渡。
        overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
        finish()
    }

    private fun applyProgress(content: View, progress: Float) {
        content.translationX = content.width * 0.12f * progress
        content.alpha = 1f - progress * 0.9f
    }

    private fun contentView(): View? = findViewById(android.R.id.content)
}
