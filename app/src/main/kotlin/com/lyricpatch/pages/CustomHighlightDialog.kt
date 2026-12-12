package com.lyricpatch.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.ColorPickerDialog
import com.lyricpatch.lib.MotionDialog
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.custom.Easing
import com.lyricpatch.lib.custom.Expr
import com.lyricpatch.lib.rememberDialogMotion
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.lib.ConfKeys
import org.json.JSONArray
import kotlin.math.roundToInt

/**
 * 自定义逐字高亮。
 * 预览：示例歌词 + 已唱前缀，可拖进度、逐字弹动预览。
 * 配置：渐变/单色、两个颜色、不透明度、弹动幅度、弹动曲线（预设 / 贝塞尔 / 表达式）。
 */
@Composable
fun CustomHighlightDialog(onDismiss: () -> Unit) {
    val motion = rememberDialogMotion(onDismiss)
    var gradient by remember { mutableStateOf(raw(ConfKeys.CH_GRADIENT, "true") != "false") }
    var color1 by remember { mutableStateOf(raw(ConfKeys.CH_COLOR_1, "#8A6CFF")) }
    var color2 by remember { mutableStateOf(raw(ConfKeys.CH_COLOR_2, "#E9A8FF")) }
    var alpha by remember { mutableStateOf(raw(ConfKeys.CH_ALPHA, "100").toIntOrNull() ?: 100) }
    var pulse by remember { mutableStateOf(raw(ConfKeys.CH_PULSE, "22").toIntOrNull() ?: 22) }
    var easing by remember { mutableStateOf(raw(ConfKeys.CH_EASING, "bounce")) }
    var bezier by remember { mutableStateOf(jsonFloats(raw(ConfKeys.CH_BEZIER, "[]"))) }
    var exprs by remember { mutableStateOf(jsonStrings(raw(ConfKeys.CH_EXPRS, "[]")).ifEmpty { listOf("t*t") }) }
    var exprMode by remember { mutableStateOf(raw(ConfKeys.CH_EXPR_MODE, "avg")) }

    var previewText by remember { mutableStateOf("这是一句自定义高亮的预览歌词") }
    var progress by remember { mutableFloatStateOf(0.55f) }
    var pulseT by remember { mutableFloatStateOf(1f) }
    var pulsing by remember { mutableStateOf(false) }
    var pick1 by remember { mutableStateOf(false) }
    var pick2 by remember { mutableStateOf(false) }
    var script by remember { mutableStateOf(raw(ConfKeys.CH_SCRIPT, "false") == "true") }
    var scriptAlpha by remember { mutableStateOf(raw(ConfKeys.CH_SCRIPT_ALPHA, "1")) }
    var scriptMix by remember { mutableStateOf(raw(ConfKeys.CH_SCRIPT_MIX, "0")) }

    fun persist() {
        ConfigSession.set(ConfKeys.CH_GRADIENT, gradient.toString())
        ConfigSession.set(ConfKeys.CH_COLOR_1, color1)
        ConfigSession.set(ConfKeys.CH_COLOR_2, color2)
        ConfigSession.set(ConfKeys.CH_ALPHA, alpha.toString())
        ConfigSession.set(ConfKeys.CH_PULSE, pulse.toString())
        ConfigSession.set(ConfKeys.CH_EASING, easing)
        ConfigSession.set(ConfKeys.CH_BEZIER, JSONArray().apply { bezier.forEach { put(it.toDouble()) } }.toString())
        ConfigSession.set(ConfKeys.CH_EXPRS, JSONArray().apply { exprs.forEach { put(it) } }.toString())
        ConfigSession.set(ConfKeys.CH_EXPR_MODE, exprMode)
        ConfigSession.set(ConfKeys.CH_SCRIPT, script.toString())
        ConfigSession.set(ConfKeys.CH_SCRIPT_ALPHA, scriptAlpha)
        ConfigSession.set(ConfKeys.CH_SCRIPT_MIX, scriptMix)
    }

    LaunchedEffect(pulsing, pulse, easing, bezier, exprs, exprMode) {
        if (!pulsing) return@LaunchedEffect
        val fn = Easing.of(easing, bezier, exprs, exprMode)
        while (true) {
            progress = if (progress >= 0.95f) 0f else progress + 0.06f
            val startAt = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val ms = (now - startAt) / 1_000_000f
                pulseT = (1f - ms / 240f).coerceIn(0f, 1f)
                if (ms >= 240f) break
            }
            pulseT = 0f
            kotlinx.coroutines.delay(200)
            if (!pulsing) break
        }
    }

    MotionDialog(motion, onDismissRequest = { motion.close() }, wide = true) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxWidth()) {
            Text("自定义逐字高亮", style = MaterialTheme.typography.titleLarge)
            Text(
                "已唱部分按你配的颜色和弹动曲线染色；下面可以实时预览。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))

            val c1 = parseColor(color1, Color(0xFF8A6CFF))
            val c2 = parseColor(color2, Color(0xFFE9A8FF))
            val fn = remember(easing, bezier, exprs, exprMode) { Easing.of(easing, bezier, exprs, exprMode) }
            val eased = if (pulseT >= 1f) 1f else fn(pulseT.coerceIn(0f, 1f))
            val factor = (1f - pulse / 100f * (1f - eased)).coerceIn(0f, 1f)
            val brush: Brush = if (gradient) Brush.horizontalGradient(listOf(c1, c2)) else SolidColor(c1)

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
            ) {
                if (script) {
                    val total = previewText.length
                    val sung = (total * progress).roundToInt().coerceIn(0, total)
                    val fns = remember(scriptAlpha, scriptMix, sung) {
                        (0 until sung).map { i ->
                            val n = sung.coerceAtLeast(1)
                            val a = Expr.compile(scriptSub(scriptAlpha, i, n))
                            val m = Expr.compile(scriptSub(scriptMix, i, n))
                            a to m
                        }
                    }
                    Row(
                        Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (i in 0 until total) {
                            val ch = previewText[i].toString()
                            if (i < sung) {
                                val pair = fns.getOrNull(i)
                                val a = (pair?.first?.invoke(pulseT) ?: 1f).coerceIn(0f, 1.5f)
                                val m = (pair?.second?.invoke(pulseT) ?: 0f).coerceIn(0f, 1f)
                                Text(
                                    ch,
                                    style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                                    color = lerpColor(c1, c2, m),
                                    modifier = Modifier.alpha((alpha / 100f) * a),
                                )
                            } else {
                                Text(
                                    ch,
                                    style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        previewText,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 16.dp),
                    )
                    Text(
                        previewText,
                        style = TextStyle(
                            brush = brush,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 16.dp)
                            .alpha((alpha / 100f) * factor)
                            .drawWithContent {
                                clipRect(right = size.width * progress) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    )
                }
            }
            Slider(
                value = progress,
                onValueChange = { progress = it },
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BouncyTextButton(onClick = { pulsing = !pulsing }) {
                    Text(if (pulsing) "停止弹动" else "逐字弹动预览")
                }
                BouncyTextButton(onClick = { progress = 0.55f; pulseT = 1f }) { Text("复位") }
            }
            OutlinedTextField(
                value = previewText,
                onValueChange = { previewText = it },
                label = { Text("预览文字") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )

            Spacer(Modifier.height(6.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(scroll),
            ) {
                SwitchRow(
                    title = "渐变",
                    subtitle = if (gradient) "从左到右两个颜色" else "只用颜色 1",
                    checked = gradient,
                    onCheckedChange = { gradient = it; persist() },
                )
                RowDivider()
                ColorRow("颜色 1", color1) { pick1 = true }
                RowDivider()
                if (gradient) {
                    ColorRow("颜色 2", color2) { pick2 = true }
                    RowDivider()
                }
                SliderRow(
                    "不透明度", "已唱部分整体的不透明度",
                    alpha, 0f..100f, 99, "$alpha%",
                ) { alpha = it; persist() }
                RowDivider()
                SliderRow(
                    "弹动幅度", "每唱到一个新词，先亮一下再回落",
                    pulse, 0f..60f, 59, "$pulse%",
                ) { pulse = it; persist() }
                RowDivider()
                SwitchRow(
                    title = "脚本控制",
                    subtitle = "按词跑数学表达式，透明度 / 颜色可以逐词不同",
                    checked = script,
                    onCheckedChange = { script = it; persist() },
                )
                if (script) {
                    Text(
                        "变量：t 当前词进度（0~1）、i 词序号、n 总词数；常量 pi、e；支持 + - * / % ^、sin/cos/sqrt/abs/exp/ln、min/max/clamp 等。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    OutlinedTextField(
                        value = scriptAlpha,
                        onValueChange = { scriptAlpha = it; persist() },
                        label = { Text("透明度脚本（0~1）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    OutlinedTextField(
                        value = scriptMix,
                        onValueChange = { scriptMix = it; persist() },
                        label = { Text("颜色混合脚本（0~1）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    val bad = listOf(scriptAlpha, scriptMix).mapNotNull {
                        Expr.compile(scriptSub(it, 0, 1))
                    }.size < 2
                    if (bad) {
                        Text(
                            "脚本解析失败的行会退回默认值",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Text(
                        "安全说明：脚本只支持数学表达式，不联网、不读写文件、不反射、不执行任意代码；解析失败会自动退回普通高亮。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                RowDivider()
                EasingSection(
                    easing = easing,
                    bezier = bezier,
                    exprs = exprs,
                    exprMode = exprMode,
                    progress = pulseT.coerceIn(0f, 1f),
                    onEasing = { easing = it; persist() },
                    onBezier = { bezier = it; easing = "bezier"; persist() },
                    onExprs = { exprs = it; persist() },
                    onExprMode = { exprMode = it; persist() },
                )
            }

            Spacer(Modifier.height(8.dp))
            Row {
                BouncyTextButton(onClick = { motion.close() }) { Text("完成") }
            }
        }
    }

    if (pick1) {
        ColorPickerDialog(
            title = "高亮颜色 1",
            initial = color1,
            onDismiss = { pick1 = false },
            onConfirm = { color1 = it; persist(); pick1 = false },
        )
    }
    if (pick2) {
        ColorPickerDialog(
            title = "高亮颜色 2",
            initial = color2,
            onDismiss = { pick2 = false },
            onConfirm = { color2 = it; persist(); pick2 = false },
        )
    }
}

@Composable
private fun ColorRow(label: String, hex: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().bouncyClick(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(
                "点这里取色，也可以输入 #RRGGBB",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier.size(22.dp).background(parseColor(hex, Color.Gray), CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(hex, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EasingSection(
    easing: String,
    bezier: List<Float>,
    exprs: List<String>,
    exprMode: String,
    progress: Float,
    onEasing: (String) -> Unit,
    onBezier: (List<Float>) -> Unit,
    onExprs: (List<String>) -> Unit,
    onExprMode: (String) -> Unit,
) {
    Text(
        "弹动曲线",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        listOf("bounce", "overshoot", "decel", "linear", "sine", "back", "circular", "bezier", "expr")
            .mapNotNull { v -> EASING_OPTIONS.firstOrNull { it.first == v } }
            .forEach { (value, label) ->
                BouncyTextButton(onClick = { onEasing(value) }) {
                    Text(
                        label,
                        color = if (easing == value) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
    }
    if (easing == "expr") {
        exprs.forEachIndexed { index, expr ->
            OutlinedTextField(
                value = expr,
                onValueChange = { value ->
                    onExprs(exprs.toMutableList().also { it[index] = value })
                },
                label = { Text("第 ${index + 1} 条") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
        Row {
            BouncyTextButton(onClick = { onExprs(exprs + "t") }) { Text("加一条") }
            listOf("avg" to "平均", "add" to "相加", "mul" to "相乘").forEach { (m, label) ->
                BouncyTextButton(onClick = { onExprMode(m) }) {
                    Text(
                        label,
                        color = if (exprMode == m) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val bad = exprs.indices.filter { Expr.compile(exprs[it]) == null }
        if (bad.isNotEmpty()) {
            Text(
                "第 ${bad.joinToString("、") { (it + 1).toString() }} 条解析失败",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
    EasingCurveView(
        easing = easing,
        bezier = bezier,
        exprs = exprs,
        exprMode = exprMode,
        progress = progress,
        onBezier = onBezier,
    )
    Spacer(Modifier.height(8.dp))
}

private fun scriptSub(src: String, i: Int, n: Int): String = src
    .replace(Regex("(?<![A-Za-z0-9_])i(?![A-Za-z0-9_])"), i.toString())
    .replace(Regex("(?<![A-Za-z0-9_])n(?![A-Za-z0-9_])"), n.toString())

private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = (a.red + (b.red - a.red) * t).coerceIn(0f, 1f),
    green = (a.green + (b.green - a.green) * t).coerceIn(0f, 1f),
    blue = (a.blue + (b.blue - a.blue) * t).coerceIn(0f, 1f),
    alpha = 1f,
)

private fun raw(key: String, def: String): String =
    ConfigSession.raw(key).ifBlank { def }

private fun jsonFloats(raw: String): List<Float> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).map { arr.optDouble(it).toFloat() }
}.getOrElse { emptyList() }

private fun jsonStrings(raw: String): List<String> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { arr.optString(it, "").takeIf { s -> s.isNotBlank() } }
}.getOrElse { emptyList() }

private fun parseColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex.trim()))
}.getOrElse { fallback }
