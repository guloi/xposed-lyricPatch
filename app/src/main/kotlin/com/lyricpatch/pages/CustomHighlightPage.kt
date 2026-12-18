package com.lyricpatch.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.ColorPickerDialog
import com.lyricpatch.lib.PageTopBar
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.bouncyExpand
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.custom.Easing
import com.lyricpatch.lib.custom.Expr
import com.lyricpatch.lib.custom.Script
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.ConfigStore
import com.lyricpatch.lib.ConfKeys
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 自定义逐字高亮。
 * 预览：示例歌词 + 已唱前缀，可拖进度、逐字弹动预览。
 * 配置：渐变/单色、两个颜色、不透明度、弹动幅度、弹动曲线（预设 / 贝塞尔 / 表达式）。
 */
@Composable
fun CustomHighlightPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val session = remember { ConfigSession.also { it.attach(context) } }

    // 正常从设置页进入时已经加载过；直接打开页面时兜底读一次
    LaunchedEffect(Unit) {
        if (!session.loaded) session.load()
    }

    if (!session.loaded) {
        CustomHighlightLoading(onBack)
        return
    }

    CustomHighlightContent(onBack)
}

@Composable
private fun CustomHighlightLoading(onBack: () -> Unit) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = "自定义逐字高亮",
                subtitle = "正在读取配置…",
                onBack = onBack,
            )
        },
    ) { inner ->
        Box(
            Modifier.fillMaxSize().padding(inner),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun CustomHighlightContent(onBack: () -> Unit) {
    val context = LocalContext.current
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
    // 状态栏静止时脚本里的 t 是 0；弹动过程才从 1 往 0 走。
    var pulseT by remember { mutableFloatStateOf(0f) }
    var pulseActive by remember { mutableStateOf(false) }
    var pulsing by remember { mutableStateOf(false) }
    var pick1 by remember { mutableStateOf(false) }
    var pick2 by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var script by remember { mutableStateOf(raw(ConfKeys.CH_SCRIPT, "false") == "true") }
    var scriptCode by remember {
        mutableStateOf(
            raw(ConfKeys.CH_SCRIPT_CODE, "").ifBlank {
                val a = raw(ConfKeys.CH_SCRIPT_ALPHA, "")
                val m = raw(ConfKeys.CH_SCRIPT_MIX, "")
                buildString {
                    if (a.isNotBlank()) append("alpha = ").append(a).append('\n')
                    if (m.isNotBlank()) append("mix = ").append(m).append('\n')
                }
            },
        )
    }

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
        ConfigSession.set(ConfKeys.CH_SCRIPT_CODE, scriptCode)
    }

    LaunchedEffect(pulsing, pulse, easing, bezier, exprs, exprMode) {
        if (!pulsing) {
            pulseActive = false
            pulseT = 0f
            return@LaunchedEffect
        }
        val fn = Easing.of(easing, bezier, exprs, exprMode)
        while (true) {
            progress = if (progress >= 0.95f) 0f else progress + 0.06f
            if (pulse > 0) {
                pulseActive = true
                val startAt = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val ms = (now - startAt) / 1_000_000f
                    pulseT = (1f - ms / 240f).coerceIn(0f, 1f)
                    if (ms >= 240f) break
                }
                pulseActive = false
                pulseT = 0f
            } else {
                pulseActive = false
                pulseT = 0f
            }
            kotlinx.coroutines.delay(200)
            if (!pulsing) break
        }
        pulseActive = false
        pulseT = 0f
    }

    fun highlightJson(): String = JSONObject().apply {
        put("gradient", gradient)
        put("color1", color1)
        put("color2", color2)
        put("alpha", alpha)
        put("pulse", pulse)
        put("easing", easing)
        put("bezier", JSONArray().apply { bezier.forEach { put(it.toDouble()) } })
        put("exprs", JSONArray().apply { exprs.forEach { put(it) } })
        put("exprMode", exprMode)
        put("script", script)
        put("scriptCode", scriptCode)
    }.toString(2)

    fun applyHighlight(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        // 纯文本直接当脚本导入；JSON 则整套应用
        if (!trimmed.startsWith("{")) {
            scriptCode = trimmed
            script = true
            return true
        }
        return runCatching {
            val o = JSONObject(trimmed)
            gradient = o.optBoolean("gradient", gradient)
            color1 = o.optString("color1", color1)
            color2 = o.optString("color2", color2)
            alpha = o.optInt("alpha", alpha).coerceIn(0, 100)
            pulse = o.optInt("pulse", pulse).coerceIn(0, 60)
            easing = o.optString("easing", easing)
            o.optJSONArray("bezier")?.let { arr ->
                bezier = (0 until arr.length()).map { arr.optDouble(it).toFloat() }
            }
            o.optJSONArray("exprs")?.let { arr ->
                exprs = (0 until arr.length()).mapNotNull {
                    arr.optString(it, "").takeIf { s -> s.isNotBlank() }
                }.ifEmpty { listOf("t*t") }
            }
            exprMode = o.optString("exprMode", exprMode)
            script = o.optBoolean("script", script)
            scriptCode = o.optString("scriptCode", scriptCode)
            true
        }.getOrElse { false }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(highlightJson().toByteArray()) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (text.isNullOrBlank() || !applyHighlight(text)) {
            importError = "导入失败：需要高亮配置 JSON，或直接是脚本文本"
        } else {
            importError = null
            persist()
        }
    }

    val scroll = rememberScrollState()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = "自定义逐字高亮",
                subtitle = "已唱部分按配置染色，可实时预览",
                onBack = onBack,
            )
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).imePadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            val c1 = parseColor(color1, Color(0xFF8A6CFF))
            val c2 = parseColor(color2, Color(0xFFE9A8FF))
            val fn = remember(easing, bezier, exprs, exprMode) { Easing.of(easing, bezier, exprs, exprMode) }
            val eased = if (pulseT >= 1f) 1f else fn(pulseT.coerceIn(0f, 1f))
            // 状态栏只有 240ms 弹动期间才压暗；静止时保持原亮度。
            val factor = if (pulseActive) {
                (1f - pulse / 100f * (1f - eased)).coerceIn(0f, 1f)
            } else {
                1f
            }
            val customFont = ConfigSession.flag(ConfKeys.CUSTOM_FONT)
            val fontStamp = ConfigSession.raw(ConfKeys.FONT_STAMP)
            val fontWeight = FontWeight(
                ConfigSession.number(ConfKeys.FONT_WEIGHT, 400).coerceIn(100, 900),
            )
            val fontFamily by produceState<FontFamily?>(null, customFont, fontStamp) {
                value = if (customFont) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val file = File(context.filesDir, ConfigStore.FONT_FILE)
                            if (file.exists() && file.length() > 0L) {
                                // 先校验字体能加载；坏文件由状态栏和预览一起回落默认字体
                                android.graphics.Typeface.createFromFile(file)
                                FontFamily(Font(file))
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
                } else {
                    null
                }
            }
            val previewStyle = remember(fontFamily, fontWeight) {
                TextStyle(fontSize = 22.sp, fontWeight = fontWeight, fontFamily = fontFamily)
            }
            val previewScroll = rememberScrollState()
            val previewPad = with(LocalDensity.current) { 16.dp.toPx() }
            var previewWidth by remember { mutableFloatStateOf(0f) }
            val words = remember(previewText) { splitPreviewWords(previewText) }
            val measurer = rememberTextMeasurer()
            val widths = remember(words, previewStyle, measurer) {
                words.map {
                    measurer.measure(
                        it,
                        style = previewStyle,
                        softWrap = false,
                        maxLines = 1,
                    ).size.width.toFloat()
                }
            }
            val starts = ArrayList<Float>(widths.size)
            var startX = 0f
            for (w in widths) {
                starts.add(startX)
                startX += w
            }
            val totalWidth = startX
            val position = progress * totalWidth
            var sungCount = 0
            if (progress > 0f) {
                while (sungCount < words.size && starts[sungCount] <= position) sungCount++
            }
            var usedWidth = 0f
            for (i in 0 until sungCount) usedWidth += widths[i]

            val plan = remember(scriptCode) { Script.compile(scriptCode) }
            val bgMode = ConfigSession.raw(ConfKeys.LYRIC_BG).ifBlank { "off" }
            val bgColor1 = parseColor(
                ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_1).ifBlank { "#000000" },
                Color.Black,
            )
            val bgColor2 = parseColor(
                ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_2).ifBlank { "#000000" },
                Color.Black,
            )
            val bgAlpha = ConfigSession.number(ConfKeys.LYRIC_BG_ALPHA, 30).coerceIn(0, 100) / 100f
            val baseDefault = MaterialTheme.colorScheme.onSurface

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .onSizeChanged { previewWidth = it.width.toFloat() },
            ) {
                Row(
                    Modifier
                        .align(Alignment.CenterStart)
                        .horizontalScroll(previewScroll)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    words.forEachIndexed { i, word ->
                        val wordWidth = widths[i]
                        val sung = i < sungCount
                        val mid = if (totalWidth > 0f) {
                            ((starts[i] + wordWidth / 2f) / totalWidth).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val baseColor = when (bgMode) {
                            "solid" -> lerpColor(baseDefault, bgColor1, bgAlpha)
                            "gradient" -> lerpColor(
                                baseDefault,
                                lerpColor(bgColor1, bgColor2, mid),
                                bgAlpha,
                            )
                            else -> baseDefault
                        }
                        val baseBrush = if (bgMode == "gradient" && previewWidth > 0f) {
                            val tokenLeft = previewPad + starts[i] - previewScroll.value.toFloat()
                            Brush.horizontalGradient(
                                colors = listOf(
                                    lerpColor(baseDefault, bgColor1, bgAlpha),
                                    lerpColor(baseDefault, bgColor2, bgAlpha),
                                ),
                                startX = -tokenLeft,
                                endX = previewWidth - tokenLeft,
                            )
                        } else {
                            null
                        }

                        var colorA = c1
                        var colorB = c2
                        var overlayAlpha = 0f
                        if (sung) {
                            if (script && plan != null) {
                                val p = if (usedWidth > 0f) starts[i] / usedWidth else 0f
                                val o = plan.run(pulseT, i, sungCount.coerceAtLeast(1), p)
                                colorA = shadeColor(lerpColor(c1, c2, o.mix), o.hue, o.light)
                                colorB = shadeColor(
                                    lerpColor(c1, c2, (o.mix + 0.35f).coerceAtMost(1f)),
                                    o.hue,
                                    o.light,
                                )
                                overlayAlpha = (alpha / 100f) * o.alpha
                            } else {
                                val f1 = if (usedWidth > 0f) {
                                    (starts[i] / usedWidth).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val f2 = if (usedWidth > 0f) {
                                    ((starts[i] + wordWidth) / usedWidth).coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                                colorA = if (gradient) lerpColor(c1, c2, f1) else c1
                                colorB = if (gradient) lerpColor(c1, c2, f2) else c1
                                overlayAlpha = (alpha / 100f) * factor
                            }
                        }

                        Box {
                            Text(
                                word,
                                style = if (baseBrush != null) {
                                    previewStyle.copy(brush = baseBrush)
                                } else {
                                    previewStyle.copy(color = baseColor)
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (sung && overlayAlpha > 0f) {
                                val overlayBrush: Brush = if (gradient && colorA != colorB
                                    && wordWidth > 0f) {
                                    Brush.horizontalGradient(
                                        listOf(colorA, colorB),
                                        startX = 0f,
                                        endX = wordWidth,
                                    )
                                } else {
                                    SolidColor(colorA)
                                }
                                Text(
                                    word,
                                    style = previewStyle.copy(brush = overlayBrush),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.alpha(overlayAlpha.coerceIn(0f, 1f)),
                                )
                            }
                        }
                    }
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
                BouncyTextButton(onClick = {
                    pulsing = false
                    progress = 0.55f
                    pulseT = 0f
                    pulseActive = false
                }) { Text("复位") }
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
                    .weight(1f)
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
                AnimatedVisibility(
                    visible = gradient,
                    enter = expandVertically(animationSpec = bouncyExpand()) +
                        fadeIn(animationSpec = bouncyExpand()),
                    exit = shrinkVertically(animationSpec = bouncyExpand()) +
                        fadeOut(animationSpec = bouncyExpand()),
                ) {
                    Column {
                        ColorRow("颜色 2", color2) { pick2 = true }
                        RowDivider()
                    }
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
                AnimatedVisibility(
                    visible = script,
                    enter = expandVertically(animationSpec = bouncyExpand()) +
                        fadeIn(animationSpec = bouncyExpand()),
                    exit = shrinkVertically(animationSpec = bouncyExpand()) +
                        fadeOut(animationSpec = bouncyExpand()),
                ) {
                    Column {
                        Text(
                            "脚本按词执行，每行 name = 表达式（可写 let）。内置：t 当前词进度、i 词序号、n 总词数、p 整行进度、pi、e；输出：alpha(0~1)、mix(0~1)、hue(度)、light(0~2)。支持 sin/cos、min/max/clamp、select(cond,a,b) 等。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                        OutlinedTextField(
                            value = scriptCode,
                            onValueChange = { scriptCode = it; persist() },
                            label = { Text("脚本") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 130.dp)
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            textStyle = TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                            maxLines = 10,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        )
                        if (scriptCode.isNotBlank() && Script.compile(scriptCode) == null) {
                            Text(
                                "脚本解析失败，会退回普通高亮",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                        Text(
                            "安全说明：脚本由内置解释器执行，只支持数学表达式和变量赋值，不联网、不读写文件、不反射、不执行任意代码；解析失败自动退回普通高亮。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        )
                    }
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

            if (importError != null) {
                Text(
                    importError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BouncyTextButton(
                    onClick = { runCatching { exportLauncher.launch("lyricpatch-highlight.json") } },
                ) { Text("导出") }
                BouncyTextButton(
                    onClick = { runCatching { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) } },
                ) { Text("导入") }
                Spacer(Modifier.weight(1f))
                BouncyTextButton(onClick = onBack) { Text("完成") }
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
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
    ) {
        listOf("bounce", "overshoot", "decel", "linear", "sine", "back", "circular", "bezier", "expr")
            .mapNotNull { v -> EASING_OPTIONS.firstOrNull { it.first == v } }
            .forEach { (value, label) ->
                val textColor by animateColorAsState(
                    targetValue = if (easing == value) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = bouncy(),
                    label = "easing-color",
                )
                BouncyTextButton(onClick = { onEasing(value) }) {
                    Text(label, color = textColor)
                }
            }
    }
    AnimatedVisibility(
        visible = easing == "expr",
        enter = expandVertically(animationSpec = bouncyExpand()) +
            fadeIn(animationSpec = bouncyExpand()),
        exit = shrinkVertically(animationSpec = bouncyExpand()) +
            fadeOut(animationSpec = bouncyExpand()),
    ) {
        Column {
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
                    val textColor by animateColorAsState(
                        targetValue = if (exprMode == m) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = bouncy(),
                        label = "expr-mode-color",
                    )
                    BouncyTextButton(onClick = { onExprMode(m) }) {
                        Text(label, color = textColor)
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

private fun shadeColor(color: Color, hue: Float, light: Float): Color {
    if (kotlin.math.abs(hue) < 0.01f && kotlin.math.abs(light - 1f) < 0.01f) return color
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb(
        (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt(),
    ), hsv)
    hsv[0] = (hsv[0] + hue + 360f) % 360f
    hsv[2] = (hsv[2] * light).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun splitPreviewWords(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val out = ArrayList<String>()
    val cur = StringBuilder()
    fun flush() {
        if (cur.isNotEmpty()) {
            out.add(cur.toString())
            cur.setLength(0)
        }
    }

    var i = 0
    while (i < text.length) {
        val cp = Character.codePointAt(text, i)
        val len = Character.charCount(cp)
        when {
            Character.isWhitespace(cp) -> {
                if (cur.isNotEmpty()) cur.appendCodePoint(cp)
            }
            isCjk(cp) -> {
                flush()
                cur.appendCodePoint(cp)
            }
            else -> {
                if (cur.isNotEmpty() && Character.isWhitespace(cur[cur.length - 1])) flush()
                cur.appendCodePoint(cp)
            }
        }
        i += len
    }
    flush()
    return out
}

private fun isCjk(cp: Int): Boolean =
    cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0x3040..0x30FF ||
        cp in 0xAC00..0xD7AF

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
