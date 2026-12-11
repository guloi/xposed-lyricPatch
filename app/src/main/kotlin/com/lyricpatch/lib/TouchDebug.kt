package com.lyricpatch.lib

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 调试开关：打开后所有挂了 touchDebug 的可点区域会描一圈线 */
val LocalTouchDebug = compositionLocalOf { false }

/**
 * 嵌套的触控区域，坐标是相对外层框的 0..1 比例。
 * 用来标出“同一个控件里不同触摸行为”的分层，比如圆环滑杆的外圈拖动和中心输入。
 */
data class TouchDebugZone(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * 直接画在控件自己的 bounds 里，坐标天然对齐；
 * 不做全局覆盖层，避免和滚动/进场动画的坐标对不上。
 */
@Composable
fun Modifier.touchDebug(zones: List<TouchDebugZone> = emptyList(), cornerRadius: Dp = 12.dp): Modifier {
    if (!LocalTouchDebug.current) return this
    val color = MaterialTheme.colorScheme.primary
    return this.drawWithContent {
        drawContent()
        val stroke = 1.5.dp.toPx()
        val inset = stroke / 2f
        val radius = cornerRadius.toPx(12.dp.toPx().coerceAtMost((size.height - stroke) / 2f))
        drawRoundRect(
            color = color,
            topLeft = Offset(inset, inset),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = radius,
            style = Stroke(width = stroke),
        )
        zones.forEach { zone ->
            val left = size.width * zone.left
            val top = size.height * zone.top
            val w = size.width * (zone.right - zone.left)
            val h = size.height * (zone.bottom - zone.top)
            val zoneRadius = cornerRadius.toPx(12.dp.toPx().coerceAtMost(h / 2f))
            drawRoundRect(
                color = color.copy(alpha = 0.18f),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = zoneRadius,
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = zoneRadius,
                style = Stroke(width = stroke),
            )
        }
    }
}
