package com.lyricpatch.pages.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.ActionRow
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsSection
import com.lyricpatch.lib.SettingsSectionsLayout
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.bouncyExpand
import com.lyricpatch.ui.ConfigSession

@Composable
internal fun DisplaySettingsPage(
    session: ConfigSession,
    pickFont: () -> Unit,
    contentModifier: Modifier,
) {
    SettingsSectionsLayout(
        sections = displaySettingsSections(session, pickFont),
        modifier = contentModifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
    )
}

internal fun displaySettingsSections(
    session: ConfigSession,
    pickFont: () -> Unit,
): List<SettingsSection> = listOf(
    SettingsSection("逐字") {

                        SwitchRow(
                            title = "解析增强格式",
                            subtitle = "解析增强 LRC 与 Lyricify Syllable 格式",
                            checked = session.flag(ConfKeys.PARSE_WORD_FORMATS),
                            onCheckedChange = { session.setFlag(ConfKeys.PARSE_WORD_FORMATS, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "酷狗逐字",
                            subtitle = "缺少逐字时从酷狗获取 KRC 逐字",
                            checked = session.flag(ConfKeys.KUGOU_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.KUGOU_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "本地估算逐字",
                            subtitle = "本地按字符估算逐字时间",
                            checked = session.flag(ConfKeys.ESTIMATE_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.ESTIMATE_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "优先联网逐字",
                            subtitle = "优先使用联网逐字，响应变慢",
                            checked = session.flag(ConfKeys.PREFER_NETWORK_WORD_TIMING),
                            onCheckedChange = {
                                session.setFlag(ConfKeys.PREFER_NETWORK_WORD_TIMING, it)
                            },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "优先 TTML",
                            subtitle = "补逐字时先问支持 TTML 的 HTTP 源（音理 / ler）",
                            checked = session.flag(ConfKeys.PREFER_TTML),
                            onCheckedChange = { session.setFlag(ConfKeys.PREFER_TTML, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "按行合成逐字",
                            subtitle = "按行时间轴合成逐字，节奏可能不准",
                            checked = session.flag(ConfKeys.SYNTH_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.SYNTH_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "自动补逐字",
                            subtitle = "当前歌词缺少逐字时自动补充",
                            checked = session.flag(ConfKeys.AUTO_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.AUTO_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SliderRow(
                            title = "估算字数上限",
                            subtitle = "超过该字数不估算，0 为不限",
                            value = session.number(ConfKeys.WORD_TIMING_MAX_CHARS),
                            range = 0f..40f,
                            steps = 39,
                            display = session.number(ConfKeys.WORD_TIMING_MAX_CHARS)
                                .let { if (it <= 0) "不限" else "$it 字" },
                            onChange = { session.setNumber(ConfKeys.WORD_TIMING_MAX_CHARS, it) },
                        )
                        RowDivider()
                        val offset = session.number(ConfKeys.WORD_TIMING_OFFSET)
                        SliderRow(
                            title = "逐字偏移",
                            subtitle = "高亮比声音慢就调负数，快就调正数",
                            value = offset,
                            range = -500f..500f,
                            steps = 19,
                            display = when {
                                offset == 0 -> "±0"
                                offset > 0 -> "+${offset}ms"
                                else -> "${offset}ms"
                            },
                            onChange = {
                                session.setNumber(ConfKeys.WORD_TIMING_OFFSET, it)
                            },
                        )
            
    },
    SettingsSection("长句滚动") {

                        SwitchRow(
                            title = "长句滚动",
                            subtitle = "为逐字模式补充横向滚动",
                            checked = session.flag(ConfKeys.WORD_SCROLL),
                            onCheckedChange = { session.setFlag(ConfKeys.WORD_SCROLL, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "跟随唱到哪",
                            subtitle = "唱到设定位置才开始移动；关闭则从行首匀速走",
                            checked = session.flag(ConfKeys.WORD_SCROLL_FOLLOW),
                            onCheckedChange = { session.setFlag(ConfKeys.WORD_SCROLL_FOLLOW, it) },
                        )
                        // 只在开启「跟随」时出现
                        AnimatedVisibility(
                            visible = session.flag(ConfKeys.WORD_SCROLL_FOLLOW),
                            enter = expandVertically(animationSpec = bouncyExpand()) +
                                fadeIn(animationSpec = bouncyExpand()),
                            exit = shrinkVertically(animationSpec = bouncyExpand()) +
                                fadeOut(animationSpec = bouncyExpand()),
                        ) {
                            Column {
                                RowDivider()
                                SliderRow(
                                    title = "开始跟随时机",
                                    subtitle = "开始跟随的时机，0 为自动",
                                    value = session.number(ConfKeys.WORD_SCROLL_START_PCT),
                                    range = 0f..90f,
                                    steps = 17,
                                    display = session.number(ConfKeys.WORD_SCROLL_START_PCT)
                                        .let { if (it <= 0) "自动" else "${it}%" },
                                    onChange = {
                                        session.setNumber(ConfKeys.WORD_SCROLL_START_PCT, it)
                                    },
                                )
                            }
                        }
                        RowDivider()
                        SliderRow(
                            title = "滚动速度",
                            subtitle = "0 为自动；其余为 px/10ms",
                            value = session.number(ConfKeys.WORD_SCROLL_SPEED),
                            range = 0f..16f,
                            steps = 15,
                            display = session.number(ConfKeys.WORD_SCROLL_SPEED)
                                .let { if (it <= 0) "自动" else "${it}px" },
                            onChange = { session.setNumber(ConfKeys.WORD_SCROLL_SPEED, it) },
                        )
                        RowDivider()
                        val delayMs = session.number(ConfKeys.WORD_SCROLL_DELAY, 500)
                        SliderRow(
                            title = "开始前停留",
                            subtitle = "开始滚动前的停留时间",
                            value = delayMs,
                            range = 0f..2000f,
                            steps = 19,
                            display = "${delayMs}ms",
                            onChange = {
                                session.setNumber(ConfKeys.WORD_SCROLL_DELAY, it)
                            },
                        )
            
    },
    SettingsSection("字体") {
        FontSection(pickFont)
    },
    SettingsSection("字体大小") {
        val allScale = session.number(ConfKeys.ALL_SCALE, 100).coerceIn(50, 200)
        val fontScale = session.number(ConfKeys.FONT_SCALE, 100).coerceIn(50, 200)
        val translationScale = session.number(ConfKeys.TRANSLATION_SCALE, 100).coerceIn(50, 200)
        SliderRow(
            title = "全部",
            subtitle = "整体缩放，同时作用于歌词和翻译",
            value = allScale,
            range = 50f..200f,
            steps = 29,
            display = "${allScale}%",
            onChange = { session.setNumber(ConfKeys.ALL_SCALE, it) },
        )
        RowDivider()
        SliderRow(
            title = "字体",
            subtitle = "歌词正文的字体大小",
            value = fontScale,
            range = 50f..200f,
            steps = 29,
            display = "${fontScale}%",
            onChange = { session.setNumber(ConfKeys.FONT_SCALE, it) },
        )
        RowDivider()
        SliderRow(
            title = "翻译",
            subtitle = "翻译副标题的字体大小",
            value = translationScale,
            range = 50f..200f,
            steps = 29,
            display = "${translationScale}%",
            onChange = { session.setNumber(ConfKeys.TRANSLATION_SCALE, it) },
        )
    },
)

@Composable
private fun FontSection(pickFont: () -> Unit) {
    SwitchRow(
        title = "自定义字体",
        subtitle = "用选中的字体显示状态栏歌词",
        checked = ConfigSession.flag(ConfKeys.CUSTOM_FONT),
        onCheckedChange = { ConfigSession.setFlag(ConfKeys.CUSTOM_FONT, it) },
    )
    RowDivider()
    ValueRow(
        title = "字体文件",
        subtitle = "ttf / otf / ttc，选中后复制一份",
        value = ConfigSession.raw(ConfKeys.FONT_NAME).ifBlank { "未选择" },
        onClick = pickFont,
    )
    RowDivider()
    val weight = ConfigSession.number(ConfKeys.FONT_WEIGHT, 400).coerceIn(100, 900)
    SliderRow(
        title = "字重",
        subtitle = "100–900，400 常规，700 粗体",
        value = weight,
        range = 100f..900f,
        steps = 7,
        display = "$weight",
        onChange = { ConfigSession.setNumber(ConfKeys.FONT_WEIGHT, it) },
    )
    RowDivider()
    ActionRow(
        title = "恢复默认字体",
        subtitle = "关闭自定义字体并清掉字体记录",
        icon = Icons.Outlined.SettingsBackupRestore,
        onClick = {
            ConfigSession.setFlag(ConfKeys.CUSTOM_FONT, false)
            ConfigSession.set(ConfKeys.FONT_NAME, "")
            ConfigSession.set(ConfKeys.FONT_STAMP, "")
        },
    )
}
