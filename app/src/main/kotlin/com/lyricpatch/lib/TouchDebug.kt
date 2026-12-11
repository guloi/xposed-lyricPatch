package com.lyricpatch.lib

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** 调试开关：打开后所有挂了 touchDebug 的可点区域会描一圈线 */
val LocalTouchDebug = compositionLocalOf { false }

/**
 * 给可触摸区域描边。只加在几个公共交互组件里（bouncyClick、按钮包装、圆环、滑杆、输入框），
 * 不按页面逐个枚举。
 */
@Composable
fun Modifier.touchDebug(): Modifier {
    if (!LocalTouchDebug.current) return this
    return this.drawWithContent {
        drawContent()
        drawRect(color = Color(0xCCFF4081), style = Stroke(width = 1.dp.toPx()))
    }
}
