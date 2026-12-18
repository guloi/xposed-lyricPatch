package com.lyricpatch.lib

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** 带右侧数值气泡的滑杆行；点数值气泡可以直接输入精确值 */
@Composable
fun SliderRow(
    title: String,
    subtitle: String?,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: String,
    compact: Boolean = false,
    icon: ImageVector? = null,
    onChange: (Int) -> Unit,
) {
    val leading = icon ?: settingIcon(title)
    if (compact) {
        // 网格模式：滑杆收成圆环，卡片就能保持半宽；点圆环中间输入精确值
        var editing by remember { mutableStateOf(false) }
        CompactDial(
            title = title,
            subtitle = subtitle,
            value = value,
            range = range,
            steps = steps,
            display = display,
            onChange = onChange,
            onCenterTap = { editing = true },
        )
        if (editing) {
            val lo = range.start.roundToInt()
            val hi = range.endInclusive.roundToInt()
            NumberInputDialog(
                title = title,
                subtitle = subtitle,
                initial = value.coerceIn(lo, hi),
                min = lo,
                max = hi,
                onDismiss = { editing = false },
                onConfirm = onChange,
            )
        }
        return
    }

    var editing by remember { mutableStateOf(false) }
    val min = range.start.roundToInt()
    val max = range.endInclusive.roundToInt()

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingIcon(leading)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Surface(
                modifier = Modifier.bouncyClick { editing = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    display,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
        Slider(
            value = value.toFloat().coerceIn(range.start, range.endInclusive),
            onValueChange = { onChange(it.roundToInt()) },
            modifier = Modifier.touchDebug(),
            valueRange = range,
            steps = steps,
        )
    }

    if (editing) {
        NumberInputDialog(
            title = title,
            subtitle = subtitle,
            initial = value.coerceIn(min, max),
            min = min,
            max = max,
            onDismiss = { editing = false },
            onConfirm = onChange,
        )
    }
}

/** 滑杆的精确值输入框：限制在滑杆范围里，避免滑块显示被夹住 */
@Composable
private fun NumberInputDialog(
    title: String,
    subtitle: String?,
    initial: Int,
    min: Int,
    max: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember {
        mutableStateOf(
            TextFieldValue(
                text = initial.toString(),
                selection = TextRange(0, initial.toString().length),
            )
        )
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val parsed = text.text.trim().toIntOrNull()
    val valid = parsed != null && parsed in min..max

    val motion = rememberDialogMotion(onDismiss)
    MotionDialog(motion = motion, onDismissRequest = { motion.close() }) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().touchDebug().focusRequester(focusRequester)
                .bouncyTextField(),
            singleLine = true,
            isError = text.text.isNotBlank() && !valid,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (min < 0) KeyboardType.Text else KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    parsed?.takeIf { it in min..max }?.let { value ->
                        motion.close { onConfirm(value) }
                    }
                },
            ),
            supportingText = {
                Text(
                    if (valid) "范围 $min–$max" else "请输入 $min–$max 之间的整数",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BouncyTextButton(onClick = { motion.close() }) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            BouncyTextButton(
                enabled = valid,
                onClick = {
                    parsed?.let { value -> motion.close { onConfirm(value) } }
                },
            ) { Text("确定") }
        }
    }
}

/** 网格卡片里的紧凑滑杆：一个可拖动的圆环，中间显示当前值 */
@Composable
private fun CompactDial(
    title: String,
    subtitle: String?,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: String,
    onChange: (Int) -> Unit,
    onCenterTap: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Dial(
            value = value,
            range = range,
            steps = steps,
            display = display,
            onChange = onChange,
            onCenterTap = onCenterTap,
        )
    }
}

@Composable
private fun Dial(
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: String,
    onChange: (Int) -> Unit,
    onCenterTap: () -> Unit,
) {
    val min = range.start
    val max = range.endInclusive
    val span = (max - min).takeIf { it > 0f } ?: 1f
    val step = if (steps > 0) span / (steps + 1) else 0f
    val fraction = ((value - min) / span).coerceIn(0f, 1f)
    var sizePx by remember { mutableStateOf(0f) }

    // 圆环只画 135°→405°（下方缺 90°）；点在缺口里不改变数值，
    // 否则正下方的点会被算成 405°，进度直接拉满。
    fun pick(offset: Offset): Int? {
        val c = sizePx / 2f
        var deg = Math.toDegrees(
            atan2((offset.y - c).toDouble(), (offset.x - c).toDouble()),
        ).toFloat()
        deg = (deg + 360f) % 360f
        if (deg > 45f && deg < 135f) return null
        val sweep = if (deg <= 45f) deg + 225f else deg - 135f
        val raw = min + (sweep / 270f).coerceIn(0f, 1f) * span
        val snapped = if (step > 0f) {
            min + ((raw - min) / step).roundToInt() * step
        } else {
            raw
        }
        return snapped.roundToInt().coerceIn(min.roundToInt(), max.roundToInt())
    }

    Box(
        modifier = Modifier
            .size(104.dp)
            // 外圈是拖动、中心是输入，调试时用第二层颜色标出来
            .touchDebug(
                zones = listOf(TouchDebugZone(0.28f, 0.28f, 0.72f, 0.72f)),
            )
            .onSizeChanged { sizePx = it.width.toFloat() }
            .pointerInput(range, steps) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = sizePx / 2f
                    val distance = hypot(down.position.x - center, down.position.y - center)
                    // 只有贴着圆环的那一圈才响应拖动，减少误触
                    val onRing = distance > sizePx * 0.32f && distance < sizePx * 0.54f
                    when {
                        // 中间一小块是“精确输入”热区
                        distance < sizePx * 0.22f -> onCenterTap()
                        onRing -> pick(down.position)?.let(onChange)
                    }
                    down.consume()
                    if (!onRing) return@awaitEachGesture
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        // 一旦在圆环上按下，后续拖动不再判断距离，手指拖出去也继续控制
                        if (change.positionChanged()) {
                            pick(change.position)?.let(onChange)
                        }
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val track = MaterialTheme.colorScheme.surfaceVariant
        val active = MaterialTheme.colorScheme.primary
        // 边色从莫奈主色取：亮度提一档、色相偏一点，填充轨道和暗底上都看得出边界
        val outline = edgeColor(active)
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            // 描边要看得出来：2dp、不透明
            val edge = 2.dp.toPx()
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            // 描边：先画一条比轨道宽 2dp 的弧，露出来的就是轨道内外各 1dp 的细边；
            // 轨道就算没选中（颜色很暗）也能看清整圈范围
            drawArc(
                color = outline,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke + edge * 2, cap = StrokeCap.Round),
            )
            drawArc(
                color = track,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = active,
                startAngle = 135f,
                sweepAngle = 270f * fraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val angle = Math.toRadians((135f + 270f * fraction).toDouble())
            val radius = (size.minDimension - stroke) / 2f
            val knob = Offset(
                size.width / 2f + radius * cos(angle).toFloat(),
                size.height / 2f + radius * sin(angle).toFloat(),
            )
            // 旋钮也描一圈，像滑杆的拇指
            drawCircle(
                color = outline,
                radius = stroke * 0.8f + edge / 2f,
                center = knob,
                style = Stroke(width = edge),
            )
            drawCircle(
                color = active,
                radius = stroke * 0.8f,
                center = knob,
            )
        }
        // 数值不加描边：变灰、退到背景里，描边只留给圆环本身
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                display,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * 从主色取一个更亮、色相稍偏的描边色。
 * 这样在暗色卡片上（轨道是暗的）和已填充的轨道上（底色就是主色）都能看清边界。
 */
private fun edgeColor(base: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    hsv[0] = (hsv[0] + 10f) % 360f
    hsv[1] = (hsv[1] * 1.15f).coerceIn(0f, 1f)
    hsv[2] = (hsv[2] + 0.3f).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}
