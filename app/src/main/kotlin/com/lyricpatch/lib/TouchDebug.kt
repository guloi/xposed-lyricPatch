package com.lyricpatch.lib

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils

/**
 * 嵌套的触控区域，坐标是相对外层框的 0..1 比例。
 * 用来标出“同一个控件里不同触摸行为”的分层，比如圆环滑杆的外圈拖动和中心输入。
 */
data class TouchDebugZone(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val hueShift: Float = 120f,
)

/** 收集所有可点区域的屏幕坐标，统一由 overlay 画在最上层 */
class TouchDebugState internal constructor() {
    internal data class Entry(val bounds: Rect, val zones: List<TouchDebugZone>)

    internal val boxes = mutableStateMapOf<Any, Entry>()

    internal fun put(key: Any, bounds: Rect, zones: List<TouchDebugZone>) {
        boxes[key] = Entry(bounds, zones)
    }

    internal fun remove(key: Any) {
        boxes.remove(key)
    }
}

val LocalTouchDebug = compositionLocalOf<TouchDebugState?> { null }

/**
 * 标记一个可触摸区域。只记录位置，不直接画线，
 * 避免被后面的卡片/滚动容器盖住。
 */
@Composable
fun Modifier.touchDebug(zones: List<TouchDebugZone> = emptyList()): Modifier {
    val state = LocalTouchDebug.current ?: return this
    return composed {
        val key = remember { Any() }
        val currentZones = rememberUpdatedState(zones)
        DisposableEffect(key) {
            onDispose { state.remove(key) }
        }
        Modifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                state.put(key, coords.boundsInRoot(), currentZones.value)
            }
        }
    }
}

/** 覆盖在页面最上层的描边层：随主题色偏移，按位置变换色相 */
@Composable
fun TouchDebugOverlay(state: TouchDebugState) {
    val base = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val stroke = 1.2.dp.toPx()
        state.boxes.values.forEach { entry ->
            val rect = entry.bounds
            drawRoundRect(
                color = shiftedColor(base, rect, 0f),
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = CornerRadius(rect.height / 2f),
                style = Stroke(width = stroke),
            )
            entry.zones.forEach { zone ->
                val zoneRect = Rect(
                    left = rect.left + rect.width * zone.left,
                    top = rect.top + rect.height * zone.top,
                    right = rect.left + rect.width * zone.right,
                    bottom = rect.top + rect.height * zone.bottom,
                )
                val color = shiftedColor(base, zoneRect, zone.hueShift)
                val corner = CornerRadius(zoneRect.height / 2f)
                drawRoundRect(
                    color = color.copy(alpha = 0.18f),
                    topLeft = Offset(zoneRect.left, zoneRect.top),
                    size = Size(zoneRect.width, zoneRect.height),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(zoneRect.left, zoneRect.top),
                    size = Size(zoneRect.width, zoneRect.height),
                    cornerRadius = corner,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}

private fun shiftedColor(base: Color, rect: Rect, extraHue: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(base.toArgb(), hsl)
    // 用位置当偏移量：同一页面里每个框颜色都略有不同
    val hue = (hsl[0] + (rect.left + rect.top) * 0.15f + extraHue) % 360f
    return Color(ColorUtils.HSLToColor(floatArrayOf(hue, 0.85f, 0.62f)))
}
