package com.lyricpatch.pages.dialog

import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.bouncyTextField
import com.lyricpatch.lib.rememberDialogMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 简单的 HSV 取色弹窗：色相 / 饱和度 / 明度三根滑杆 + 预览。
 * 写进配置的颜色是 #RRGGBB。
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val motion = rememberDialogMotion(onDismiss)
    val start = remember(initial) { hexToHsv(initial) }
    var hue by remember(initial) { mutableStateOf(start[0]) }
    var sat by remember(initial) { mutableStateOf(start[1]) }
    var value by remember(initial) { mutableStateOf(start[2]) }
    // 十六进制输入：打开时先填当前颜色，不要显示固定的示例色。
    var hexText by remember(initial) {
        mutableStateOf(formatHex(hsvToArgb(start[0], start[1], start[2])))
    }
    var hexError by remember(initial) { mutableStateOf(false) }
    val color = Color(hsvToArgb(hue, sat, value))

    MotionDialog(motion, onDismissRequest = { motion.close() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(color),
            )
        }
        Spacer(Modifier.height(8.dp))
        SliderRow(
            "色相", "0–360°",
            hue.roundToInt(), 0f..360f, 359, "${hue.roundToInt()}°",
        ) { hue = it.toFloat() }
        RowDivider()
        SliderRow(
            "饱和度", "0% 是灰色",
            sat.roundToInt(), 0f..100f, 99, "${sat.roundToInt()}%",
        ) { sat = it.toFloat() }
        RowDivider()
        SliderRow(
            "明度", "0% 是黑色",
            value.roundToInt(), 0f..100f, 99, "${value.roundToInt()}%",
        ) { value = it.toFloat() }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = hexText,
                onValueChange = { input ->
                    hexText = input
                    val parsed = parseHex(input)
                    hexError = input.isNotBlank() && parsed == null
                    if (parsed != null) {
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(parsed, hsv)
                        hue = hsv[0]
                        sat = hsv[1] * 100f
                        value = hsv[2] * 100f
                    }
                },
                label = { Text("十六进制") },
                placeholder = { Text("#88B028") },
                singleLine = true,
                isError = hexError,
                supportingText = {
                    Text(
                        if (hexError) "格式不对，用 #RRGGBB" else "可以直接输入或粘贴颜色代码",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                modifier = Modifier.fillMaxWidth().bouncyTextField(),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            BouncyTextButton(onClick = { motion.close() }) { Text("取消") }
            BouncyTextButton(
                onClick = {
                    onConfirm(formatHex(hsvToArgb(hue, sat, value)))
                    motion.close()
                },
            ) { Text("保存") }
        }
    }
}

private fun formatHex(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

/** 手输的 #RRGGBB / #AARRGGBB，格式不对返回 null */
private fun parseHex(text: String): Int? {
    val t = text.trim()
    if (t.length !in 6..9) return null
    val body = t.removePrefix("#")
    if (body.length != 6 && body.length != 8) return null
    if (body.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
    return runCatching { android.graphics.Color.parseColor("#$body") }.getOrNull()
}

private fun hsvToArgb(hue: Float, sat: Float, value: Float): Int {
    val hsv = floatArrayOf(hue, sat / 100f, value / 100f)
    return android.graphics.Color.HSVToColor(hsv)
}

/** "#RRGGBB" / "#AARRGGBB" → [h, s, v]，解析失败退回默认绿色 */
private fun hexToHsv(hex: String): FloatArray {
    val argb = runCatching { android.graphics.Color.parseColor(hex.trim()) }.getOrDefault(0xFF88B028.toInt())
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb, hsv)
    return floatArrayOf(hsv[0], hsv[1] * 100f, hsv[2] * 100f)
}
