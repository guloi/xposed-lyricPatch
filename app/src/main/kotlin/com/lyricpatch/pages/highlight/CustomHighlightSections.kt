package com.lyricpatch.pages.highlight

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.BouncyIconButton
import com.lyricpatch.lib.bouncyTextField
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.bouncyExpand
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.custom.Expr
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.pages.common.EasingCurveView
import java.util.Locale
import org.json.JSONArray

internal fun colorHex(color: Color): String =
    String.format(Locale.ROOT, "#%06X", color.toArgb() and 0xFFFFFF)

@Composable
internal fun ColorRow(label: String, hex: String, onClick: () -> Unit) {
    val swatch by animateColorAsState(
        targetValue = parseColor(hex, Color.Gray),
        animationSpec = bouncy(),
        label = "color-swatch",
    )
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
            Modifier.size(22.dp).background(swatch, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(hex, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun EasingSection(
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
            Column(Modifier.animateContentSize(animationSpec = bouncy())) {
                exprs.forEachIndexed { index, expr ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = expr,
                            onValueChange = { value ->
                                onExprs(exprs.toMutableList().also { it[index] = value })
                            },
                            label = { Text("第 ${index + 1} 条") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                                .bouncyTextField(),
                        )
                        val showDelete = exprs.size > 1
                        var deleteVisible by remember { mutableStateOf(false) }
                        LaunchedEffect(showDelete) { deleteVisible = showDelete }
                        AnimatedVisibility(
                            visible = deleteVisible,
                            enter = expandHorizontally(
                                animationSpec = bouncyExpand(),
                            ) + fadeIn(animationSpec = bouncyExpand()),
                            exit = shrinkHorizontally(
                                animationSpec = bouncyExpand(),
                            ) + fadeOut(animationSpec = bouncyExpand()),
                        ) {
                            BouncyIconButton(
                                onClick = {
                                    onExprs(exprs.filterIndexed { i, _ -> i != index })
                                },
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "删除这条")
                            }
                        }
                    }
                }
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
            AnimatedVisibility(
                visible = bad.isNotEmpty(),
                enter = expandVertically(animationSpec = bouncyExpand()) +
                    fadeIn(animationSpec = bouncyExpand()),
                exit = shrinkVertically(animationSpec = bouncyExpand()) +
                    fadeOut(animationSpec = bouncyExpand()),
            ) {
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

internal fun shadeColor(color: Color, hue: Float, light: Float): Color {
    if (kotlin.math.abs(hue) < 0.01f && kotlin.math.abs(light - 1f) < 0.01f) return color
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb(
        (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt(),
    ), hsv)
    hsv[0] = (hsv[0] + hue + 360f) % 360f
    hsv[2] = (hsv[2] * light).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

internal fun splitPreviewWords(text: String): List<String> {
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

internal fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = (a.red + (b.red - a.red) * t).coerceIn(0f, 1f),
    green = (a.green + (b.green - a.green) * t).coerceIn(0f, 1f),
    blue = (a.blue + (b.blue - a.blue) * t).coerceIn(0f, 1f),
    alpha = 1f,
)

internal fun raw(key: String, def: String): String =
    ConfigSession.raw(key).ifBlank { def }

internal fun jsonFloats(raw: String): List<Float> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).map { arr.optDouble(it).toFloat() }
}.getOrElse { emptyList() }

internal fun jsonStrings(raw: String): List<String> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { arr.optString(it, "").takeIf { s -> s.isNotBlank() } }
}.getOrElse { emptyList() }

internal fun parseColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex.trim()))
}.getOrElse { fallback }
