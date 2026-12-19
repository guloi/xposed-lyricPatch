package com.lyricpatch.pages.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyVisibility
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.SettingsSection
import com.lyricpatch.lib.SettingsSectionsLayout
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.joinList
import com.lyricpatch.lib.listLabel
import com.lyricpatch.lib.list.MACHINE_MODES
import com.lyricpatch.pages.dialog.ChoiceDialog
import com.lyricpatch.pages.dialog.ColorPickerDialog
import com.lyricpatch.pages.dialog.ListEditDialog
import com.lyricpatch.ui.ConfigSession

@Composable
internal fun LyricsSettingsPage(session: ConfigSession, contentModifier: Modifier) {
    SettingsSectionsLayout(
        sections = lyricsSettingsSections(session),
        modifier = contentModifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
    )
}

internal fun lyricsSettingsSections(session: ConfigSession): List<SettingsSection> = listOf(
    SettingsSection("数据源") {
        val providers = session.raw(ConfKeys.PROVIDERS)
        var editing by remember { mutableStateOf(false) }
        ValueRow(
            title = "歌词源",
            subtitle = "按顺序匹配，第一个返回歌词的源生效",
            value = listLabel(providers).ifBlank { "内置" },
            onClick = { editing = true },
        )
        RowDivider()
        SwitchRow(
            title = "纯音乐不出词",
            subtitle = "识别到纯音乐时直接不显示",
            checked = session.flag(ConfKeys.HIDE_INSTRUMENTAL),
            onCheckedChange = { session.setFlag(ConfKeys.HIDE_INSTRUMENTAL, it) },
        )
        if (editing) {
            ListEditDialog(
                title = "歌词源",
                initial = providers,
                placeholder = "netease",
                supporting = "内置：netease / qq / kugou / lrclib；也可以填 https:// 开头的自建源。从上往下一个一个试。",
                onDismiss = { editing = false },
                onConfirm = { session.set(ConfKeys.PROVIDERS, joinList(it)) },
            )
        }
    },
    SettingsSection("翻译") {
        val providers = session.raw(ConfKeys.TRANSLATION_PROVIDERS)
        val mode = session.raw(ConfKeys.MACHINE_TRANSLATION)
        var editProviders by remember { mutableStateOf(false) }
        var editMode by remember { mutableStateOf(false) }
        var pickTranslationColor by remember { mutableStateOf(false) }
        val trCustom = session.flag(ConfKeys.TRANSLATION_COLOR_CUSTOM)
        SwitchRow(
            title = "自定义翻译颜色",
            subtitle = "状态栏翻译副标题单独上色；关闭则跟随系统",
            checked = trCustom,
            onCheckedChange = { session.setFlag(ConfKeys.TRANSLATION_COLOR_CUSTOM, it) },
        )
        BouncyVisibility(visible = trCustom) {
            Column {
                val trColor = session.raw(ConfKeys.TRANSLATION_COLOR).ifBlank { "#FFFFFF" }
                val trAlpha = session.number(ConfKeys.TRANSLATION_ALPHA, 100).coerceIn(0, 100)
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
                    onChange = { session.setNumber(ConfKeys.TRANSLATION_ALPHA, it) },
                )
            }
        }
        if (pickTranslationColor) {
            ColorPickerDialog(
                title = "翻译颜色",
                initial = session.raw(ConfKeys.TRANSLATION_COLOR).ifBlank { "#FFFFFF" },
                onDismiss = { pickTranslationColor = false },
                onConfirm = {
                    session.set(ConfKeys.TRANSLATION_COLOR, it)
                    session.setFlag(ConfKeys.TRANSLATION_COLOR_CUSTOM, true)
                },
            )
        }
        RowDivider()
        SwitchRow(
            title = "显示翻译",
            subtitle = "关闭后不再请求翻译",
            checked = session.flag(ConfKeys.TRANSLATION),
            onCheckedChange = { session.setFlag(ConfKeys.TRANSLATION, it) },
        )
        RowDivider()
        ValueRow(
            title = "翻译源",
            subtitle = "主源没译文时，按这个顺序去问",
            value = listLabel(providers).ifBlank { "未指定" },
            onClick = { editProviders = true },
        )
        RowDivider()
        ValueRow(
            title = "机器翻译",
            subtitle = "ROM 自带机翻的使用策略",
            value = MACHINE_MODES.firstOrNull { it.first == mode }?.second
                ?: MACHINE_MODES.first().second,
            onClick = { editMode = true },
        )
        RowDivider()
        SwitchRow(
            title = "无译文时隐藏副标题",
            subtitle = "那一行没翻译就不占位置",
            checked = session.flag(ConfKeys.HIDE_EMPTY_TRANSLATION),
            onCheckedChange = { session.setFlag(ConfKeys.HIDE_EMPTY_TRANSLATION, it) },
        )
        RowDivider()
        SwitchRow(
            title = "中文歌词不翻译",
            subtitle = "省一次请求，也避免译文和原文一样",
            checked = session.flag(ConfKeys.SKIP_TRANSLATION_FOR_CHINESE),
            onCheckedChange = {
                session.setFlag(ConfKeys.SKIP_TRANSLATION_FOR_CHINESE, it)
            },
        )
        RowDivider()
        SwitchRow(
            title = "隐藏所有译文",
            subtitle = "排查用；打开后第二行永远空着",
            checked = session.flag(ConfKeys.HIDE_TRANSLATION_ALWAYS),
            onCheckedChange = { session.setFlag(ConfKeys.HIDE_TRANSLATION_ALWAYS, it) },
        )
        if (editProviders) {
            ListEditDialog(
                title = "翻译源",
                initial = providers,
                placeholder = "netease",
                supporting = "内置：netease / qq；也可以填 https:// 开头的自建源。留空则只用主源自带的翻译。",
                onDismiss = { editProviders = false },
                onConfirm = { session.set(ConfKeys.TRANSLATION_PROVIDERS, joinList(it)) },
            )
        }
        if (editMode) {
            ChoiceDialog(
                title = "机器翻译",
                options = MACHINE_MODES,
                selected = mode,
                onDismiss = { editMode = false },
                onSelect = { session.set(ConfKeys.MACHINE_TRANSLATION, it) },
            )
        }
    },
)
