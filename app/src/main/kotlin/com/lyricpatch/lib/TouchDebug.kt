package com.lyricpatch.lib

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** 调试开关：打开后所有挂了 touchDebug 的可点区域会描一圈线 */
val LocalTouchDebug = compositionLocalOf { false }

/**
 * 嵌套的触控区域，坐标是相对外层框的 0..1 比例。
 */
data class TouchDebugZone(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * 直接画在控件自己的 bounds 里，坐标天然对齐。
 * 触控判定实际是矩形，所以描边也用矩形；圆角会让调试显示的命中范围看起来比实际小。
 */
@Composable
fun Modifier.touchDebug(
    zones: List<TouchDebugZone> = emptyList(),
): Modifier {
    if (!LocalTouchDebug.current) return this
    // 用 error 色，避免和控件自己的紫色描边混在一起看不清
    val color = MaterialTheme.colorScheme.error
    
    return this.drawWithContent {
        drawContent()
        val stroke = 1.5.dp.toPx()
        val inset = stroke / 2f
        
        // 外框就是控件的实际矩形命中范围，不做圆角
        drawRect(
            color = color,
            topLeft = Offset(inset, inset),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke),
        )
        
        // 2. 绘制内部嵌套的 zones
        zones.forEach { zone ->
            val left = size.width * zone.left
            val top = size.height * zone.top
            val w = size.width * (zone.right - zone.left)
            val h = size.height * (zone.bottom - zone.top)
            
            drawRect(
                color = color.copy(alpha = 0.18f),
                topLeft = Offset(left, top),
                size = Size(w, h),
            )
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = Stroke(width = stroke),
            )
        }
    }
}
