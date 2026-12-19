package com.lyricpatch.ui

import android.app.Activity
import androidx.activity.ComponentActivity
import com.lyricpatch.R

/**
 * 返回预测性返回（Android 14+）：
 * 手势预览由系统负责；松开提交后使用页面过渡的自定义关闭动画。
 * 旧版 overridePendingTransition 不参与预测性返回，这里改用
 * overrideActivityTransition。
 */
internal fun ComponentActivity.applyPredictiveBackTransition() {
    if (!UiPrefs.pageTransition) return
    overrideActivityTransition(
        Activity.OVERRIDE_TRANSITION_CLOSE,
        R.anim.page_back_in,
        R.anim.page_back_out,
    )
}
