package com.lyricpatch.pages.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.custom.Easing

/**
 * 缓动曲线：按当前曲线的实际 y 范围缩放，过冲也能完整画出来；拖控制点即自定义。
 */
@Composable
fun EasingCurveView(
    easing: String,
    bezier: List<Float>,
    exprs: List<String>,
    exprMode: String,
    progress: Float,
    onBezier: (List<Float>) -> Unit,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val latestSize = rememberUpdatedState(size)
    val latestBezier = rememberUpdatedState(bezier)
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val handleColor = MaterialTheme.colorScheme.tertiary

    Box(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                var point = 0
                detectDragGestures(
                    onDragStart = { pos ->
                        val s = latestSize.value
                        if (s.width == 0 || s.height == 0) {
                            point = 0
                            return@detectDragGestures
                        }
                        val b = bezierOr(latestBezier.value)
                        val d1 = dist(pos, b[0], b[1], s)
                        val d2 = dist(pos, b[2], b[3], s)
                        point = if (d1 <= d2) 1 else 2
                    },
                    onDrag = { change, _ ->
                        if (point == 0) return@detectDragGestures
                        val s = latestSize.value
                        if (s.width == 0 || s.height == 0) return@detectDragGestures
                        change.consume()
                        val b = bezierOr(latestBezier.value)
                        val nx = (change.position.x / s.width).coerceIn(0f, 1f)
                        val ny = (1f - change.position.y / s.height).coerceIn(-0.4f, 1.4f)
                        onBezier(
                            if (point == 1) listOf(nx, ny, b[2], b[3])
                            else listOf(b[0], b[1], nx, ny),
                        )
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val pad = 10.dp.toPx()

            val fn = Easing.of(easing, bezier, exprs, exprMode)
            val samples = (0..64).map { fn(it / 64f) }
            val minY = minOf(0f, samples.minOrNull() ?: 0f)
            val maxY = maxOf(1f, samples.maxOrNull() ?: 1f)
            val span = (maxY - minY).coerceAtLeast(0.001f)

            fun mapY(y: Float): Float = pad + (1f - (y - minY) / span) * (h - pad * 2)
            fun mapX(x: Float): Float = pad + x * (w - pad * 2)

            // 0 和 1 两条参考线
            for (ref in floatArrayOf(0f, 1f)) {
                val y = mapY(ref)
                drawLine(grid.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), 1f)
            }

            val path = Path()
            for (i in samples.indices) {
                val px = mapX(i / 64f)
                val py = mapY(samples[i])
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))

            val dotY = mapY(fn(progress).coerceIn(minY, maxY))
            drawCircle(
                line.copy(alpha = 0.85f),
                radius = 4.dp.toPx(),
                center = Offset(mapX(progress), dotY),
            )

            if (easing == "bezier") {
                val b = bezierOr(bezier)
                val p1 = Offset(mapX(b[0]), mapY(b[1].coerceIn(minY, maxY)))
                val p2 = Offset(mapX(b[2]), mapY(b[3].coerceIn(minY, maxY)))
                drawLine(line.copy(alpha = 0.3f), Offset(mapX(0f), mapY(0f)), p1, 1.5f)
                drawLine(line.copy(alpha = 0.3f), Offset(mapX(1f), mapY(1f)), p2, 1.5f)
                drawCircle(handleColor, radius = 7.dp.toPx(), center = p1)
                drawCircle(handleColor, radius = 7.dp.toPx(), center = p2)
            }
        }
    }
}

private fun bezierOr(list: List<Float>): List<Float> =
    if (list.size == 4) list else listOf(0.4f, 0f, 0.2f, 1f)

private fun dist(pos: Offset, x: Float, y: Float, size: IntSize): Float {
    val px = x * size.width
    val py = (1f - y) * size.height
    val dx = pos.x - px
    val dy = pos.y - py
    return dx * dx + dy * dy
}
