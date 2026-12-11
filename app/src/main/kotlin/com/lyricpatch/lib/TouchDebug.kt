package com.lyricpatch.lib

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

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

/** 收集所有可点区域的屏幕坐标，统一由 overlay 画在最上层 */
class TouchDebugState internal constructor() {
    internal data class Entry(
        val coords: LayoutCoordinates,
        val zones: List<TouchDebugZone>,
    )

    internal val boxes = mutableStateMapOf<Any, Entry>()

    internal fun put(key: Any, coords: LayoutCoordinates, zones: List<TouchDebugZone>) {
        boxes[key] = Entry(coords, zones)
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
                state.put(key, coords, currentZones.value)
            }
        }
    }
}

/** 覆盖在页面最上层的描边层：随主题色偏移，按位置变换色相 */
@Composable
fun TouchDebugOverlay(state: TouchDebugState) {
    val color = MaterialTheme.colorScheme.primary
    // 组件被移除后下一帧就清掉，不等 dispose 回调
    LaunchedEffect(state) {
        while (true) {
            withFrameNanos { }
            state.boxes.entries
                .filter { !it.value.coords.isAttached }
                .map { it.key }
                .forEach(state::remove)
        }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Canvas(
        Modifier.fillMaxSize()
            .onGloballyPositioned { origin = it.boundsInWindow().topLeft },
    ) {
        val stroke = 1.2.dp.toPx()
        state.boxes.values.forEach { entry ->
            if (!entry.coords.isAttached) return@forEach
            // 绘制时现取位置：滚动、页面进场动画期间也不会留下过期坐标
            val rect = entry.coords.boundsInWindow().translate(-origin.x, -origin.y)
            if (rect.width <= 0f || rect.height <= 0f) return@forEach
            // 用普通圆角矩形贴合行/按钮；半高圆角会变成胶囊，看起来和控件对不齐
            drawRoundRect(
                color = color,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = CornerRadius(12.dp.toPx().coerceAtMost(rect.height / 2f)),
                style = Stroke(width = stroke),
            )
            entry.zones.forEach { zone ->
                val zoneRect = Rect(
                    left = rect.left + rect.width * zone.left,
                    top = rect.top + rect.height * zone.top,
                    right = rect.left + rect.width * zone.right,
                    bottom = rect.top + rect.height * zone.bottom,
                )
                val corner = CornerRadius(zoneRect.height / 2f)
                drawRoundRect(
                    color = color.copy(alpha = 0.18f),
                    topLeft = Offset(zoneRect.left, zoneRect.top),
                    size = Size(zoneRect.width, zoneRect.height),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = color.copy(alpha = 0.85f),
                    topLeft = Offset(zoneRect.left, zoneRect.top),
                    size = Size(zoneRect.width, zoneRect.height),
                    cornerRadius = corner,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}
