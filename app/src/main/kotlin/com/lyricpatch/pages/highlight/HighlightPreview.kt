package com.lyricpatch.pages.highlight

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.core.CoverMonet
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.custom.Easing
import com.lyricpatch.lib.custom.Script
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.ConfigStore
import com.lyricpatch.ui.CoverSeedStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun HighlightPreview(
    previewText: String,
    color1: String,
    color2: String,
    gradient: Boolean,
    alpha: Int,
    pulse: Int,
    easing: String,
    bezier: List<Float>,
    exprs: List<String>,
    exprMode: String,
    progress: Float,
    pulseT: Float,
    pulseActive: Boolean,
    script: Boolean,
    scriptCode: String,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val coverSeed = CoverSeedStore.seed
    val cover = remember(coverSeed, dark) { CoverMonet.constantsFor(coverSeed, dark) }
    val c1 by animateColorAsState(
        targetValue = parseColor(color1, Color(0xFF88B028)),
        animationSpec = bouncy(),
        label = "highlight-color-1",
    )
    val c2 by animateColorAsState(
        targetValue = parseColor(color2, Color(0xFFC6D85A)),
        animationSpec = bouncy(),
        label = "highlight-color-2",
    )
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
    val scriptBg = if (script && plan != null && plan.hasBackgroundOutputs()) {
        plan.run(0f, 0, words.size.coerceAtLeast(1), 0f, cover)
    } else {
        null
    }
    val bgMode = scriptBg?.bgMode?.takeIf { !it.isNaN() }?.let {
        when {
            it >= 2.0 -> "gradient"
            it >= 1.0 -> "solid"
            else -> "off"
        }
    } ?: ConfigSession.raw(ConfKeys.LYRIC_BG).ifBlank { "off" }
    val bgColor1 = scriptBg?.bgColor1?.takeIf { !it.isNaN() }?.let {
        Color(0xFF000000.toInt() or (it.toInt() and 0xFFFFFF))
    } ?: parseColor(
        ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_1).ifBlank { "#000000" },
        Color.Black,
    )
    val bgColor2 = scriptBg?.bgColor2?.takeIf { !it.isNaN() }?.let {
        Color(0xFF000000.toInt() or (it.toInt() and 0xFFFFFF))
    } ?: parseColor(
        ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_2).ifBlank { "#000000" },
        Color.Black,
    )
    val bgAlpha = scriptBg?.bgAlpha?.takeIf { !it.isNaN() }?.let {
        (it.coerceIn(0.0, 100.0) / 100.0).toFloat()
    } ?: (ConfigSession.number(ConfKeys.LYRIC_BG_ALPHA, 30).coerceIn(0, 100) / 100f)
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
                        val o = plan.run(pulseT, i, sungCount.coerceAtLeast(1), p, cover)
                        if (o.hasColor) {
                            colorA = shadeColor(Color(o.r, o.g, o.b), o.hue, o.light)
                            colorB = colorA
                        } else {
                            colorA = shadeColor(lerpColor(c1, c2, o.mix), o.hue, o.light)
                            colorB = shadeColor(
                                lerpColor(c1, c2, (o.mix + 0.35f).coerceAtMost(1f)),
                                o.hue,
                                o.light,
                            )
                        }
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
}
