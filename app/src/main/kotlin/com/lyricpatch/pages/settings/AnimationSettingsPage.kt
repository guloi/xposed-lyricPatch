package com.lyricpatch.pages.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyVisibility
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.InfoRow
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsSection
import com.lyricpatch.lib.SettingsSectionsLayout
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.list.LYRIC_BG_OPTIONS
import com.lyricpatch.lib.list.LYRIC_LINE_ANIM_OPTIONS
import com.lyricpatch.lib.list.WORD_HIGHLIGHT_OPTIONS
import com.lyricpatch.pages.dialog.ChoiceDialog
import com.lyricpatch.pages.dialog.ColorPickerDialog
import com.lyricpatch.pages.dialog.StackAnimDialog
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.CustomAnimsActivity
import com.lyricpatch.ui.CustomHighlightActivity
import com.lyricpatch.ui.UiPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun AnimationSettingsPage(contentModifier: Modifier) {
    SettingsSectionsLayout(
        sections = animationSettingsSections(),
        modifier = contentModifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
    )
}

internal fun animationSettingsSections(): List<SettingsSection> = listOf(
    SettingsSection("歌词动画") { LyricAnimSection() },
    SettingsSection("界面动画") { UiAnimSection() },
)

@Composable
private fun LyricAnimSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickLine by remember { mutableStateOf(false) }
    var pickHighlight by remember { mutableStateOf(false) }
    var stackOpen by remember { mutableStateOf(false) }
    var pickColor1 by remember { mutableStateOf(false) }
    var pickColor2 by remember { mutableStateOf(false) }
    var pickBg by remember { mutableStateOf(false) }
    var pickBg1 by remember { mutableStateOf(false) }
    var pickBg2 by remember { mutableStateOf(false) }
    var pickTranslationColor by remember { mutableStateOf(false) }
    val customAnims = CustomAnim.parse(ConfigSession.raw(CustomAnim.KEY))
    val lineOptions = LYRIC_LINE_ANIM_OPTIONS +
        customAnims.map { "custom:${it.id}" to "自定义·${it.name}" }
    val lineAnim = ConfigSession.raw(ConfKeys.LYRIC_LINE_ANIM).ifBlank { "fade" }
    val stackedIds = if (lineAnim.startsWith("custom:")) {
        lineAnim.removePrefix("custom:").split(",").mapNotNull { it.trim().toIntOrNull() }
    } else {
        emptyList()
    }
    val stacked = stackedIds.size > 1
    ValueRow(
        title = "行切换动画",
        subtitle = "换行时的进出场效果",
        value = when {
            stacked -> "叠加·${stackedIds.size} 条"
            else -> lineOptions.firstOrNull { it.first == lineAnim }?.second ?: "淡入"
        },
        onClick = { pickLine = true },
    )
    RowDivider()
    ValueRow(
        title = "自定义动画",
        subtitle = if (customAnims.isEmpty()) "可以自己调位移、缩放、透明度、旋转" else "${customAnims.size} 条自定义动画",
        value = "编辑",
        onClick = { CustomAnimsActivity.start(context) },
    )
    RowDivider()
    ValueRow(
        title = "叠加自定义动画",
        subtitle = "多条同时播放：位移、旋转相加，缩放、透明度相乘",
        value = if (stacked) "${stackedIds.size} 条叠加" else "未叠加",
        onClick = { stackOpen = true },
    )
    RowDivider()
    val animMs = ConfigSession.number(ConfKeys.LYRIC_ANIM_MS, 260).coerceIn(120, 600)
    SliderRow(
        title = "切换时长",
        subtitle = "每次换行动画的时长",
        value = animMs,
        range = 120f..600f,
        steps = 23,
        display = "${animMs}ms",
        onChange = { ConfigSession.setNumber(ConfKeys.LYRIC_ANIM_MS, it) },
    )
    RowDivider()
    SwitchRow(
        title = "整句弹入",
        subtitle = "换行时整句带一点缩放",
        checked = ConfigSession.flag(ConfKeys.LYRIC_APPEAR),
        onCheckedChange = { ConfigSession.setFlag(ConfKeys.LYRIC_APPEAR, it) },
    )
    RowDivider()
    val highlight = ConfigSession.raw(ConfKeys.WORD_HIGHLIGHT).ifBlank { "off" }
    ValueRow(
        title = "逐字高亮",
        subtitle = "已唱部分染成渐变；非逐字整句染色",
        value = WORD_HIGHLIGHT_OPTIONS.firstOrNull { it.first == highlight }?.second ?: "关闭",
        onClick = { pickHighlight = true },
    )
    BouncyVisibility(visible = highlight == "custom") {
        Column {
            RowDivider()
            ValueRow(
                title = "自定义逐字高亮",
                subtitle = "配色、弹动曲线和脚本",
                value = "编辑",
                onClick = { CustomHighlightActivity.start(context) },
            )
        }
    }
    BouncyVisibility(visible = highlight == "gradient" || highlight == "pulse") {
        Column {
        val color1 = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_1).ifBlank { "#88B028" }
        val color2 = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_2).ifBlank { "#C6D85A" }
        RowDivider()
        ValueRow(
            title = "高亮颜色 1",
            subtitle = "渐变起点（已唱部分）",
            value = color1,
            onClick = { pickColor1 = true },
        )
        RowDivider()
        ValueRow(
            title = "高亮颜色 2",
            subtitle = "渐变终点",
            value = color2,
            onClick = { pickColor2 = true },
        )
        BouncyVisibility(visible = highlight == "pulse") {
            Column {
                RowDivider()
                val pulse = ConfigSession.number(ConfKeys.HIGHLIGHT_PULSE, 22).coerceIn(0, 60)
                SliderRow(
                    title = "弹动幅度",
                    subtitle = "已唱部分明暗起伏的幅度",
                    value = pulse,
                    range = 0f..60f,
                    steps = 11,
                    display = if (pulse == 0) "关闭" else "${pulse}%",
                    onChange = { ConfigSession.setNumber(ConfKeys.HIGHLIGHT_PULSE, it) },
                )
            }
        }
        }
    }
    RowDivider()
    val bgMode = ConfigSession.raw(ConfKeys.LYRIC_BG).ifBlank { "off" }
    ValueRow(
        title = "未高亮颜色",
        subtitle = "没唱到的那部分歌词的颜色，已唱部分由上方的逐字高亮负责",
        value = LYRIC_BG_OPTIONS.firstOrNull { it.first == bgMode }?.second ?: "关闭",
        onClick = { pickBg = true },
    )
    BouncyVisibility(visible = bgMode != "off") {
        Column {
        val bgColor1 = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_1).ifBlank { "#000000" }
        val bgColor2 = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_2).ifBlank { "#000000" }
        val bgAlpha = ConfigSession.number(ConfKeys.LYRIC_BG_ALPHA, 30).coerceIn(0, 100)
        RowDivider()
        ValueRow(
            title = "颜色 1",
            subtitle = if (bgMode == "gradient") "渐变起点（未唱部分）" else "未唱部分的字色",
            value = bgColor1,
            onClick = { pickBg1 = true },
        )
        BouncyVisibility(visible = bgMode == "gradient") {
            Column {
                RowDivider()
                ValueRow(
                    title = "颜色 2",
                    subtitle = "渐变终点",
                    value = bgColor2,
                    onClick = { pickBg2 = true },
                )
            }
        }
        RowDivider()
        SliderRow(
            title = "不透明度",
            subtitle = "0 完全透明，等于不改字色",
            value = bgAlpha,
            range = 0f..100f,
            steps = 19,
            display = "${bgAlpha}%",
            onChange = { ConfigSession.setNumber(ConfKeys.LYRIC_BG_ALPHA, it) },
        )
        }
    }
    RowDivider()
    val trCustom = ConfigSession.flag(ConfKeys.TRANSLATION_COLOR_CUSTOM)
    SwitchRow(
        title = "自定义翻译颜色",
        subtitle = "状态栏翻译副标题单独上色；关闭则跟随系统",
        checked = trCustom,
        onCheckedChange = { ConfigSession.setFlag(ConfKeys.TRANSLATION_COLOR_CUSTOM, it) },
    )
    BouncyVisibility(visible = trCustom) {
        Column {
            val trColor = ConfigSession.raw(ConfKeys.TRANSLATION_COLOR).ifBlank { "#FFFFFF" }
            val trAlpha = ConfigSession.number(ConfKeys.TRANSLATION_ALPHA, 100).coerceIn(0, 100)
            RowDivider()
            ValueRow(
                title = "翻译颜色",
                subtitle = "翻译副标题的字色",
                value = trColor,
                onClick = { pickTranslationColor = true },
            )
            RowDivider()
            SliderRow(
                title = "翻译不透明度",
                subtitle = "0 完全透明",
                value = trAlpha,
                range = 0f..100f,
                steps = 19,
                display = "${trAlpha}%",
                onChange = { ConfigSession.setNumber(ConfKeys.TRANSLATION_ALPHA, it) },
            )
        }
    }
    if (pickLine) {
        ChoiceDialog(
            title = "行切换动画",
            options = lineOptions,
            selected = lineAnim,
            onDismiss = { pickLine = false },
            onSelect = { ConfigSession.set(ConfKeys.LYRIC_LINE_ANIM, it) },
        )
    }
    if (stackOpen) {
        StackAnimDialog(
            anims = customAnims,
            selected = stackedIds,
            onDismiss = { stackOpen = false },
            onConfirm = { ids ->
                ConfigSession.set(
                    ConfKeys.LYRIC_LINE_ANIM,
                    if (ids.isEmpty()) "fade" else "custom:" + ids.joinToString(","),
                )
            },
        )
    }
    if (pickColor1) {
        ColorPickerDialog(
            title = "高亮颜色 1",
            initial = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_1).ifBlank { "#88B028" },
            onDismiss = { pickColor1 = false },
            onConfirm = { ConfigSession.set(ConfKeys.HIGHLIGHT_COLOR_1, it) },
        )
    }
    if (pickColor2) {
        ColorPickerDialog(
            title = "高亮颜色 2",
            initial = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_2).ifBlank { "#C6D85A" },
            onDismiss = { pickColor2 = false },
            onConfirm = { ConfigSession.set(ConfKeys.HIGHLIGHT_COLOR_2, it) },
        )
    }
    if (pickBg) {
        ChoiceDialog(
            title = "未高亮颜色",
            options = LYRIC_BG_OPTIONS,
            selected = bgMode,
            onDismiss = { pickBg = false },
            onSelect = { ConfigSession.set(ConfKeys.LYRIC_BG, it) },
        )
    }
    if (pickBg1) {
        ColorPickerDialog(
            title = "颜色 1",
            initial = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_1).ifBlank { "#000000" },
            onDismiss = { pickBg1 = false },
            onConfirm = { ConfigSession.set(ConfKeys.LYRIC_BG_COLOR_1, it) },
        )
    }
    if (pickBg2) {
        ColorPickerDialog(
            title = "颜色 2",
            initial = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_2).ifBlank { "#000000" },
            onDismiss = { pickBg2 = false },
            onConfirm = { ConfigSession.set(ConfKeys.LYRIC_BG_COLOR_2, it) },
        )
    }
    if (pickTranslationColor) {
        ColorPickerDialog(
            title = "翻译颜色",
            initial = ConfigSession.raw(ConfKeys.TRANSLATION_COLOR).ifBlank { "#FFFFFF" },
            onDismiss = { pickTranslationColor = false },
            onConfirm = {
                ConfigSession.set(ConfKeys.TRANSLATION_COLOR, it)
                ConfigSession.setFlag(ConfKeys.TRANSLATION_COLOR_CUSTOM, true)
            },
        )
    }
    if (pickHighlight) {
        ChoiceDialog(
            title = "逐字高亮",
            options = WORD_HIGHLIGHT_OPTIONS,
            selected = highlight,
            onDismiss = { pickHighlight = false },
            onSelect = {
                ConfigSession.set(ConfKeys.WORD_HIGHLIGHT, it)
                if (it == "custom") {
                    // 等选择弹窗收完再切页，避免两段过渡撞在一起
                    scope.launch {
                        delay(220L)
                        CustomHighlightActivity.start(context)
                    }
                }
            },
            warning = "「渐变 + 弹动」和「自定义」的弹动都会持续重绘（每 24ms 一帧），更耗电，也可能加重 SystemUI 负担",
        )
    }
}

@Composable
private fun UiAnimSection() {
    SliderRow(
        title = "动画时长",
        subtitle = "界面动效速度，100% 为默认",
        value = UiPrefs.animSpeedPercent,
        range = 50f..200f,
        steps = 29,
        display = "${UiPrefs.animSpeedPercent}%",
        onChange = { UiPrefs.updateAnimSpeed(it) },
    )
    RowDivider()
    InfoRow(
        title = "回弹幅度 / 按压弹动",
        value = "在外观 → 动画里调",
    )
}
