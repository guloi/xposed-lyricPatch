package com.lyricpatch.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.custom.Easing
import kotlin.math.roundToInt

/**
 * 自定义动画的可视化编辑器：
 *  - 预览：一条示例歌词按当前参数循环播放，可以暂停、拖进度
 *  - 拖拽：在预览框里拖文字直接改 dx/dy；拖小圆点改轴心
 *  - 曲线：缓动函数画成曲线，选「自定义曲线」后拖两个控制点
 *  - 预览文字可以自己改，改完就按新文字播
 *
 * 最后保存回 [CustomAnim]，JSON 里多一个 bezier 字段（easing = bezier 时生效）。
 */
@Composable
fun AnimEditorPage(
    anim: CustomAnim,
    onCancel: () -> Unit,
    onSave: (CustomAnim) -> Unit,
) {
    var name by remember { mutableStateOf(anim.name) }
    var dx by remember { mutableStateOf(anim.dx) }
    var dy by remember { mutableStateOf(anim.dy) }
    var scale by remember { mutableStateOf(anim.scale) }
    var alpha by remember { mutableStateOf(anim.alpha) }
    var rotation by remember { mutableStateOf(anim.rotation) }
    var ms by remember { mutableStateOf(anim.ms.toFloat()) }
    var delayMs by remember { mutableStateOf(anim.delay.toFloat()) }
    var pivotX by remember { mutableStateOf(anim.pivotX) }
    var pivotY by remember { mutableStateOf(anim.pivotY) }
    var easing by remember { mutableStateOf(anim.easing) }
    var bezier by remember { mutableStateOf(anim.bezier.ifEmpty { listOf(0.4f, 0f, 0.2f, 1f) }) }

    var previewText by remember { mutableStateOf("这是一句预览歌词") }
    var playing by remember { mutableStateOf(true) }
    var loop by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(1f) }

    // 预览循环：按当前时长 / 延迟 / 缓动跑一遍，停 350ms 再从头
    LaunchedEffect(playing, ms, delayMs, easing, bezier, loop) {
        if (!playing) return@LaunchedEffect
        while (true) {
            progress = 0f
            if (delayMs > 0f) kotlinx.coroutines.delay(delayMs.toLong())
            val total = ms.coerceAtLeast(80f)
            val startAt = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val t = ((now - startAt) / 1_000_000f) / total
                progress = t.coerceIn(0f, 1f)
                if (t >= 1f) break
            }
            if (!loop) {
                playing = false
                break
            }
            kotlinx.coroutines.delay(350)
        }
    }

    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .verticalScroll(scroll),
        ) {
            Text("编辑动画", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("名字") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
            Spacer(Modifier.height(10.dp))

            AnimationPreview(
                text = previewText,
                dx = dx, dy = dy, scale = scale, alpha = alpha, rotation = rotation,
                pivotX = pivotX, pivotY = pivotY,
                easing = easing, bezier = bezier, progress = progress,
                onOffsetStart = {
                    playing = false
                    progress = 0f
                },
                onOffset = { ndx, ndy ->
                    dx = ndx.coerceIn(-100f, 100f)
                    dy = ndy.coerceIn(-100f, 100f)
                },
                onOffsetEnd = {
                    progress = 1f
                    playing = true
                },
                onPivotStart = {
                    playing = false
                    progress = 0f
                },
                onPivot = { px, py ->
                    pivotX = px.coerceIn(0f, 100f)
                    pivotY = py.coerceIn(0f, 100f)
                },
                onPivotEnd = {
                    progress = 1f
                    playing = true
                },
            )

            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BouncyTextButton(onClick = { playing = !playing }) {
                    Text(if (playing) "暂停" else "播放")
                }
                BouncyTextButton(onClick = {
                    progress = 0f
                    playing = true
                }) { Text("重播") }
                BouncyTextButton(onClick = { loop = !loop }) {
                    Text(if (loop) "循环：开" else "循环：关")
                }
            }
            Slider(
                value = progress,
                onValueChange = {
                    playing = false
                    progress = it
                },
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = previewText,
                onValueChange = { previewText = it },
                label = { Text("预览文字") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
            Text(
                "在预览框里拖文字改位移，拖小圆点改轴心；下面滑杆也能精调。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(8.dp))
            SliderRow(
                "左右位移", "相对自身宽度，负数往左",
                dx.roundToInt(), -100f..100f, 39, "${dx.roundToInt()}%",
            ) { dx = it.toFloat() }
            RowDivider()
            SliderRow(
                "上下位移", "相对自身高度，负数往上",
                dy.roundToInt(), -100f..100f, 39, "${dy.roundToInt()}%",
            ) { dy = it.toFloat() }
            RowDivider()
            SliderRow(
                "起始缩放", "进场时的大小，100% 为原尺寸",
                scale.roundToInt(), 40f..160f, 119, "${scale.roundToInt()}%",
            ) { scale = it.toFloat() }
            RowDivider()
            SliderRow(
                "起始透明度", "0% 从全透明淡入",
                alpha.roundToInt(), 0f..100f, 99, "${alpha.roundToInt()}%",
            ) { alpha = it.toFloat() }
            RowDivider()
            SliderRow(
                "旋转", "起始角度，负数逆时针",
                rotation.roundToInt(), -30f..30f, 59, "${rotation.roundToInt()}°",
            ) { rotation = it.toFloat() }
            RowDivider()
            SliderRow(
                "时长", "这条动画自己的时长",
                ms.roundToInt(), 80f..1200f, 55, "${ms.roundToInt()}ms",
            ) { ms = it.toFloat() }
            RowDivider()
            SliderRow(
                "延迟", "换行后等多久再开始",
                delayMs.roundToInt(), 0f..600f, 29, "${delayMs.roundToInt()}ms",
            ) { delayMs = it.toFloat() }
            RowDivider()
            SliderRow(
                "轴心 X", "缩放 / 旋转围绕的水平位置",
                pivotX.roundToInt(), 0f..100f, 99, "${pivotX.roundToInt()}%",
            ) { pivotX = it.toFloat() }
            RowDivider()
            SliderRow(
                "轴心 Y", "缩放 / 旋转围绕的垂直位置",
                pivotY.roundToInt(), 0f..100f, 99, "${pivotY.roundToInt()}%",
            ) { pivotY = it.toFloat() }

            Spacer(Modifier.height(10.dp))
            Text("缓动曲线", style = MaterialTheme.typography.titleMedium)
            Text(
                if (easing == "bezier") "拖两个控制点改曲线，x 必须在 0~1，y 可以过冲。"
                else "选一个预设；点「自定义曲线」后可以拖控制点。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
            ) {
                EASING_OPTIONS.forEach { (value, label) ->
                    val selected = easing == value
                    BouncyTextButton(
                        onClick = {
                            easing = value
                            if (value == "bezier" && bezier.size != 4) {
                                bezier = listOf(0.4f, 0f, 0.2f, 1f)
                            }
                        },
                    ) {
                        Text(
                            label,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            EasingCurve(
                easing = easing,
                bezier = bezier,
                progress = progress,
                enabled = easing == "bezier",
                onBezier = { b -> bezier = b },
            )

            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row {
            BouncyTextButton(onClick = onCancel) { Text("取消") }
            Spacer(Modifier.size(8.dp))
            BouncyTextButton(
                onClick = {
                    onSave(
                        anim.copy(
                            name = name.ifBlank { "自定义 ${anim.id}" },
                            dx = dx,
                            dy = dy,
                            scale = scale,
                            alpha = alpha,
                            rotation = rotation,
                            ms = ms.roundToInt(),
                            delay = delayMs.roundToInt(),
                            pivotX = pivotX,
                            pivotY = pivotY,
                            easing = easing,
                            bezier = if (easing == "bezier") bezier else emptyList(),
                        ),
                    )
                },
            ) { Text("保存") }
        }
    }
}

/**
 * 预览框：一条歌词按参数做进场动画；整框可拖（改位移），右下小圆点可拖（改轴心）。
 */
@Composable
private fun AnimationPreview(
    text: String,
    dx: Float,
    dy: Float,
    scale: Float,
    alpha: Float,
    rotation: Float,
    pivotX: Float,
    pivotY: Float,
    easing: String,
    bezier: List<Float>,
    progress: Float,
    onOffsetStart: () -> Unit,
    onOffset: (Float, Float) -> Unit,
    onOffsetEnd: () -> Unit,
    onPivotStart: () -> Unit,
    onPivot: (Float, Float) -> Unit,
    onPivotEnd: () -> Unit,
) {
    val fn = remember(easing, bezier) { Easing.of(easing, bezier) }
    val e = fn(progress)
    val rest = 1f - e
    val startAlpha = (alpha / 100f).coerceIn(0f, 1f)
    val shownAlpha = (startAlpha + (1f - startAlpha) * e).coerceIn(0f, 1f)
    // 停在起点时字可能是全透明的：编辑时给一点底，不然拖动看不到东西
    val alphaForEdit = if (progress < 0.02f) maxOf(shownAlpha, 0.35f) else shownAlpha

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val currentDx = rememberUpdatedState(dx)
        val currentDy = rememberUpdatedState(dy)
        val currentPivotX = rememberUpdatedState(pivotX)
        val currentPivotY = rememberUpdatedState(pivotY)

        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = dx / 100f * widthPx * rest
                    translationY = dy / 100f * heightPx * rest
                    val s = 1f + (scale / 100f - 1f) * rest
                    scaleX = s
                    scaleY = s
                    this.alpha = alphaForEdit
                    rotationZ = rotation * rest
                    transformOrigin = TransformOrigin(
                        (pivotX / 100f).coerceIn(0f, 1f),
                        (pivotY / 100f).coerceIn(0f, 1f),
                    )
                },
        )

        // 整框拖动 = 改 dx / dy
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    var startX = 0f
                    var startY = 0f
                    var accX = 0f
                    var accY = 0f
                    detectDragGestures(
                        onDragStart = {
                            startX = currentDx.value
                            startY = currentDy.value
                            accX = 0f
                            accY = 0f
                            onOffsetStart()
                        },
                        onDragEnd = { onOffsetEnd() },
                        onDragCancel = { onOffsetEnd() },
                    ) { change, drag ->
                        change.consume()
                        accX += drag.x
                        accY += drag.y
                        onOffset(
                            startX + accX / widthPx * 100f,
                            startY + accY / heightPx * 100f,
                        )
                    }
                },
        )

        // 轴心手柄
        Box(
            Modifier
                .offset {
                    IntOffset(
                        (pivotX / 100f * widthPx - 11.dp.toPx()).toInt(),
                        (pivotY / 100f * heightPx - 11.dp.toPx()).toInt(),
                    )
                }
                .size(22.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .pointerInput(widthPx, heightPx) {
                    var startX = 0f
                    var startY = 0f
                    var accX = 0f
                    var accY = 0f
                    detectDragGestures(
                        onDragStart = {
                            startX = currentPivotX.value
                            startY = currentPivotY.value
                            accX = 0f
                            accY = 0f
                            onPivotStart()
                        },
                        onDragEnd = { onPivotEnd() },
                        onDragCancel = { onPivotEnd() },
                    ) { change, drag ->
                        change.consume()
                        accX += drag.x
                        accY += drag.y
                        onPivot(
                            startX + accX / widthPx * 100f,
                            startY + accY / heightPx * 100f,
                        )
                    }
                },
        )
    }
}

/**
 * 缓动曲线：横轴时间、纵轴进度；自定义模式下两个控制点可以拖。
 */
@Composable
private fun EasingCurve(
    easing: String,
    bezier: List<Float>,
    progress: Float,
    enabled: Boolean,
    onBezier: (List<Float>) -> Unit,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val latestSize = rememberUpdatedState(size)
    val latestBezier = rememberUpdatedState(bezier)
    val latestEnabled = rememberUpdatedState(enabled)
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val handleColor = MaterialTheme.colorScheme.tertiary

    Box(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                var point = 0
                detectDragGestures(
                    onDragStart = { pos ->
                        if (!latestEnabled.value) {
                            point = 0
                            return@detectDragGestures
                        }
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
                        if (!latestEnabled.value || point == 0) return@detectDragGestures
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
            // 网格：0 / 0.5 / 1
            for (i in 0..2) {
                val gx = w * i / 2f
                drawLine(grid.copy(alpha = 0.35f), Offset(gx, 0f), Offset(gx, h), 1f)
                val gy = h * i / 2f
                drawLine(grid.copy(alpha = 0.35f), Offset(0f, gy), Offset(w, gy), 1f)
            }

            val fn = Easing.of(easing, bezier)
            val path = Path()
            val steps = 64
            for (i in 0..steps) {
                val x = i.toFloat() / steps
                val y = fn(x).coerceIn(-0.4f, 1.4f)
                val px = x * w
                val py = (1f - y) * h
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))

            // 当前进度点
            val py = (1f - fn(progress).coerceIn(-0.4f, 1.4f)) * h
            drawCircle(line.copy(alpha = 0.85f), radius = 4.dp.toPx(), center = Offset(progress * w, py))

            if (enabled) {
                val b = bezierOr(bezier)
                val p1 = Offset(b[0] * w, (1f - b[1]) * h)
                val p2 = Offset(b[2] * w, (1f - b[3]) * h)
                drawLine(line.copy(alpha = 0.3f), Offset(0f, h), p1, 1.5f)
                drawLine(line.copy(alpha = 0.3f), Offset(w, 0f), p2, 1.5f)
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
