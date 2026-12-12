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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.custom.Easing
import com.lyricpatch.lib.custom.Expr
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 自定义动画编辑器。
 *
 * 交互原则：预览固定在顶部、参数分页、保存按钮固定 —— 不用在一个很长的页面里来回滚。
 *
 *  - 预览：示例歌词循环播放，拖文字改位移、拖圆点改轴心
 *  - 参数：位移 / 外观 / 时间 / 缓动 四页
 *  - 缓动：曲线画全（按实际 y 范围缩放），拖控制点自动切到自定义曲线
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
    var exprs by remember { mutableStateOf(anim.exprs.ifEmpty { listOf("1-(1-t)^3") }) }
    var exprMode by remember { mutableStateOf(anim.exprMode.ifBlank { "avg" }) }

    var previewText by remember { mutableStateOf("这是一句预览歌词") }
    var playing by remember { mutableStateOf(true) }
    var loop by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(1f) }
    var tab by remember { mutableStateOf(0) }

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
            kotlinx.coroutines.delay(320)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        AnimationPreview(
            text = previewText,
            dx = dx, dy = dy, scale = scale, alpha = alpha, rotation = rotation,
            pivotX = pivotX, pivotY = pivotY, easing = easing, bezier = bezier,
            exprs = exprs, exprMode = exprMode,
            progress = progress,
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

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = previewText,
                onValueChange = { previewText = it },
                label = { Text("预览文字") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("名字") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        Spacer(Modifier.height(6.dp))

        val tabs = listOf("位移", "外观", "时间", "缓动")
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            tabs.forEachIndexed { index, label ->
                BouncyTextButton(onClick = { tab = index }) {
                    Text(
                        label,
                        color = if (tab == index) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 150.dp, max = 320.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when (tab) {
                0 -> {
                    SliderRow(
                        "左右位移", "相对自身宽度，负数往左",
                        dx.roundToInt(), -100f..100f, 39, "${dx.roundToInt()}%",
                    ) { dx = it.toFloat() }
                    RowDivider()
                    SliderRow(
                        "上下位移", "相对自身高度，负数往上",
                        dy.roundToInt(), -100f..100f, 39, "${dy.roundToInt()}%",
                    ) { dy = it.toFloat() }
                    Text(
                        "预览框里直接拖文字也能改这两项。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                1 -> {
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
                        "轴心 X", "缩放 / 旋转围绕的水平位置",
                        pivotX.roundToInt(), 0f..100f, 99, "${pivotX.roundToInt()}%",
                    ) { pivotX = it.toFloat() }
                    RowDivider()
                    SliderRow(
                        "轴心 Y", "缩放 / 旋转围绕的垂直位置",
                        pivotY.roundToInt(), 0f..100f, 99, "${pivotY.roundToInt()}%",
                    ) { pivotY = it.toFloat() }
                }
                2 -> {
                    SliderRow(
                        "时长", "这条动画自己的时长",
                        ms.roundToInt(), 80f..1200f, 55, "${ms.roundToInt()}ms",
                    ) { ms = it.toFloat() }
                    RowDivider()
                    SliderRow(
                        "延迟", "换行后等多久再开始",
                        delayMs.roundToInt(), 0f..600f, 29, "${delayMs.roundToInt()}ms",
                    ) { delayMs = it.toFloat() }
                }
                else -> {
                    Text(
                        if (easing == "bezier") "拖两个控制点改曲线；x 必须在 0~1，y 可以过冲。"
                        else "点一条预设，或在曲线上拖控制点自定义。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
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
                    if (easing == "expr") {
                        Text(
                            "多条表达式会按下面的方式合成；变量 t，支持 + - * / % ^、sin/cos/sqrt/abs/exp/ln 等。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            listOf("avg" to "平均", "add" to "相加", "mul" to "相乘").forEach { (m, label) ->
                                BouncyTextButton(onClick = { exprMode = m }) {
                                    Text(
                                        label,
                                        color = if (exprMode == m) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        exprs.forEachIndexed { index, expr ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = expr,
                                    onValueChange = { value ->
                                        exprs = exprs.toMutableList().also { it[index] = value }
                                    },
                                    label = { Text("第 ${index + 1} 条") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                )
                                if (exprs.size > 1) {
                                    BouncyTextButton(
                                        onClick = {
                                            exprs = exprs.filterIndexed { i, _ -> i != index }
                                        },
                                    ) { Text("删") }
                                }
                            }
                        }
                        BouncyTextButton(onClick = { exprs = exprs + "t" }) { Text("加一条") }
                        val bad = exprs.indices.filter { Expr.compile(exprs[it]) == null }
                        if (bad.isNotEmpty()) {
                            Text(
                                "第 ${bad.joinToString("、") { (it + 1).toString() }} 条解析失败",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    EasingCurve(
                        easing = easing,
                        bezier = bezier,
                        exprs = exprs,
                        exprMode = exprMode,
                        progress = progress,
                        onBezier = {
                            bezier = it
                            easing = "bezier"
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row {
            BouncyTextButton(onClick = onCancel) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            BouncyTextButton(
                onClick = {
                    onSave(
                        anim.copy(
                            name = name.ifBlank { "自定义 ${anim.id}" },
                            dx = dx, dy = dy, scale = scale, alpha = alpha,
                            rotation = rotation, ms = ms.roundToInt(),
                            delay = delayMs.roundToInt(), pivotX = pivotX, pivotY = pivotY,
                            easing = easing,
                            bezier = if (easing == "bezier") bezier else emptyList(),
                            exprs = exprs,
                            exprMode = exprMode,
                        ),
                    )
                },
            ) { Text("保存") }
        }
    }
}

/**
 * 叠加编辑 + 总体预览：勾选多条，看它们一起播放的效果；每条都能就地编辑。
 */
@Composable
fun StackEditorPage(
    anims: List<CustomAnim>,
    selected: List<Int>,
    onToggle: (Int, Boolean) -> Unit,
    onEdit: (CustomAnim) -> Unit,
    onBack: () -> Unit,
    onApply: () -> Unit,
) {
    val layers = selected.mapNotNull { id -> anims.firstOrNull { it.id == id } }
    var playing by remember { mutableStateOf(true) }
    var loop by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(1f) }
    var previewText by remember { mutableStateOf("这是一句预览歌词") }

    val total = max(100, layers.maxOfOrNull { it.ms + it.delay } ?: 300)

    LaunchedEffect(playing, total, loop, selected) {
        if (!playing) return@LaunchedEffect
        while (true) {
            progress = 0f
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
            kotlinx.coroutines.delay(320)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Text("叠加动画", style = MaterialTheme.typography.titleLarge)
        Text(
            "勾选多条一起播：位移 / 旋转相加，缩放 / 透明度相乘，总时长取最长的一条。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))

        CompoundPreview(
            text = previewText,
            layers = layers,
            progress = progress,
        )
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

        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            items(anims, key = { it.id }) { anim ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SwitchRow(
                            title = anim.name,
                            subtitle = anim.summary(),
                            checked = anim.id in selected,
                            onCheckedChange = { on -> onToggle(anim.id, on) },
                        )
                    }
                    BouncyTextButton(onClick = { onEdit(anim) }) { Text("编辑") }
                }
            }
        }
        if (layers.isEmpty()) {
            Text(
                "至少勾一条才有预览",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row {
            BouncyTextButton(onClick = onBack) { Text("返回") }
            Spacer(Modifier.width(8.dp))
            BouncyTextButton(onClick = onApply, enabled = layers.isNotEmpty()) {
                Text("用这组叠加")
            }
        }
    }
}

/** 单条预览框（可拖位移 / 轴心） */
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
    exprs: List<String>,
    exprMode: String,
    progress: Float,
    onOffsetStart: () -> Unit,
    onOffset: (Float, Float) -> Unit,
    onOffsetEnd: () -> Unit,
    onPivotStart: () -> Unit,
    onPivot: (Float, Float) -> Unit,
    onPivotEnd: () -> Unit,
) {
    val fn = remember(easing, bezier, exprs, exprMode) { Easing.of(easing, bezier, exprs, exprMode) }
    val e = fn(progress)
    val rest = 1f - e
    val startAlpha = (alpha / 100f).coerceIn(0f, 1f)
    val shownAlpha = (startAlpha + (1f - startAlpha) * e).coerceIn(0f, 1f)
    val alphaForEdit = if (progress < 0.02f) maxOf(shownAlpha, 0.35f) else shownAlpha

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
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
                        onOffset(startX + accX / widthPx * 100f, startY + accY / heightPx * 100f)
                    }
                },
        )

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
                        onPivot(startX + accX / widthPx * 100f, startY + accY / heightPx * 100f)
                    }
                },
        )
    }
}

/** 叠加后的整体预览：每层按自己的时长 / 延迟 / 缓动算，再按引擎的规则合成 */
@Composable
private fun CompoundPreview(text: String, layers: List<CustomAnim>, progress: Float) {
    val total = max(100, layers.maxOfOrNull { it.ms + it.delay } ?: 300)
    val time = progress * total

    val fns = remember(layers) {
        layers.map { Easing.of(it.easing, it.bezier, it.exprs, it.exprMode) }
    }
    var dxSum = 0f
    var dySum = 0f
    var rotSum = 0f
    var scaleMul = 1f
    var alphaMul = 1f
    layers.forEachIndexed { index, layer ->
        val p = ((time - layer.delay) / layer.ms.toFloat()).coerceIn(0f, 1f)
        val e = fns[index](p)
        val rest = 1f - e
        dxSum += layer.dx / 100f * rest
        dySum += layer.dy / 100f * rest
        rotSum += layer.rotation * rest
        scaleMul *= 1f + (layer.scale / 100f - 1f) * rest
        val a = (layer.alpha / 100f + (1f - layer.alpha / 100f) * e).coerceIn(0f, 1f)
        alphaMul *= a
    }
    val pivot = layers.firstOrNull()
    val pivotX = (pivot?.pivotX ?: 50f) / 100f
    val pivotY = (pivot?.pivotY ?: 50f) / 100f

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = dxSum * widthPx
                    translationY = dySum * heightPx
                    scaleX = scaleMul
                    scaleY = scaleMul
                    alpha = if (progress < 0.02f) maxOf(alphaMul, 0.35f) else alphaMul
                    rotationZ = rotSum
                    transformOrigin = TransformOrigin(pivotX.coerceIn(0f, 1f), pivotY.coerceIn(0f, 1f))
                },
        )
        if (layers.isEmpty()) {
            Text(
                "没有勾选动画",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/**
 * 缓动曲线：按当前曲线的实际 y 范围缩放，过冲也能完整画出来；拖控制点即自定义。
 */
@Composable
private fun EasingCurve(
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
            .clip(RoundedCornerShape(14.dp))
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