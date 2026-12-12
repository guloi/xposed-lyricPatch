package com.lyricpatch.pages

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.*
import com.lyricpatch.lib.color.ColorSpec
import com.lyricpatch.lib.color.ColorStyle
import com.lyricpatch.lib.list.COLOR_SPEC_OPTIONS
import com.lyricpatch.lib.list.COLOR_STYLE_OPTIONS
import com.lyricpatch.ui.UiPrefs

/** 底边栏设置：外观、底栏样式和动画 */
@Composable
fun BottomBarPage(onBack: () -> Unit) {
    var pickStyle by remember { mutableStateOf(false) }
    var pickSpec by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = "外观",
                subtitle = "配色、底栏样式和动画",
                onBack = onBack,
            )
        },
    ) { inner ->
        val grid = UiPrefs.gridLayout
        val sections = listOf(
            SettingsSection("配色") {
                SwitchRow(
                    title = "莫奈取色",
                    subtitle = "跟随壁纸生成配色（Android 12 及以上）",
                    checked = UiPrefs.dynamicColor,
                    onCheckedChange = { UiPrefs.updateDynamicColor(it) },
                )
                SectionBody(!UiPrefs.dynamicColor) {
                    RowDivider()
                    AccentPicker()
                }
                RowDivider()
                ValueRow(
                    title = "色彩风格",
                    subtitle = "种子色如何映射到主色与三色",
                    value = UiPrefs.colorStyle.label,
                    onClick = { pickStyle = true },
                )
                RowDivider()
                ValueRow(
                    title = "色彩标准",
                    subtitle = "容器明度档位，2025 对应 Expressive",
                    value = UiPrefs.colorSpec.label,
                    onClick = { pickSpec = true },
                )
            },
            SettingsSection("底栏") {
                SwitchRow(
                    title = "MD3 样式",
                    subtitle = "非悬浮时使用 Material3 底栏",
                    checked = UiPrefs.bottomBarMd3,
                    onCheckedChange = { UiPrefs.updateBottomBarMd3(it) },
                )
                RowDivider()
                SwitchRow(
                    title = "悬浮底栏",
                    subtitle = "浮在页面底部，选中项是圆角胶囊",
                    checked = UiPrefs.floatingBottomBar,
                    onCheckedChange = { UiPrefs.updateFloatingBottomBar(it) },
                )
                RowDivider()
                SwitchRow(
                    title = "显示文字",
                    subtitle = "关闭后只显示图标",
                    checked = UiPrefs.bottomBarLabels,
                    onCheckedChange = { UiPrefs.updateBottomBarLabels(it) },
                )
            },
            SettingsSection("动画") {
                SwitchRow(
                    title = "首页背景渐变",
                    subtitle = "从主题色淡出到普通背景",
                    checked = UiPrefs.homeGradient,
                    onCheckedChange = { UiPrefs.updateHomeGradient(it) },
                )
                RowDivider()
                SwitchRow(
                    title = "标签切换动画",
                    subtitle = "首页和设置之间横向滑入并弹一下",
                    checked = UiPrefs.tabAnimation,
                    onCheckedChange = { UiPrefs.updateTabAnimation(it) },
                )
                RowDivider()
                SwitchRow(
                    title = "页面过渡",
                    subtitle = "打开分类设置时滑动切入",
                    checked = UiPrefs.pageTransition,
                    onCheckedChange = { UiPrefs.updatePageTransition(it) },
                )
                RowDivider()
                SliderRow(
                    title = "回弹幅度",
                    subtitle = "按钮、开关和选项弹一下的幅度，0 为关闭",
                    value = UiPrefs.bouncePercent,
                    range = 0f..30f,
                    steps = 29,
                    display = if (UiPrefs.bouncePercent <= 0) "关闭"
                    else "${UiPrefs.bouncePercent}%",
                    compact = grid,
                    onChange = { UiPrefs.updateBounce(it) },
                )
                RowDivider()
                SliderRow(
                    title = "按压弹动",
                    subtitle = "按下可点区域时缩一下再弹回来，0 为关闭",
                    value = UiPrefs.pressPercent,
                    range = 0f..10f,
                    steps = 9,
                    display = if (UiPrefs.pressPercent <= 0) "关闭"
                    else "${UiPrefs.pressPercent}%",
                    compact = grid,
                    onChange = { UiPrefs.updatePress(it) },
                )
                RowDivider()
                SliderRow(
                    title = "开关弹动",
                    subtitle = "切换开关时整行弹一下的幅度，0 为关闭",
                    value = UiPrefs.switchBouncePercent,
                    range = 0f..20f,
                    steps = 19,
                    display = if (UiPrefs.switchBouncePercent <= 0) "关闭"
                    else "${UiPrefs.switchBouncePercent}%",
                    compact = grid,
                    onChange = { UiPrefs.updateSwitchBounce(it) },
                )
            },
            SettingsSection("布局") {
                SwitchRow(
                    title = "网格布局",
                    subtitle = "设置页用两列卡片排列",
                    checked = UiPrefs.gridLayout,
                    onCheckedChange = { UiPrefs.updateGridLayout(it) },
                )
                RowDivider()
                SwitchRow(
                    title = "填满空位",
                    subtitle = "短卡片下面的空位由后面的卡片补上，不留大片空白",
                    checked = UiPrefs.gridFill,
                    onCheckedChange = { UiPrefs.updateGridFill(it) },
                )
            },
        )

        SettingsSectionsLayout(
            grid = grid,
            fill = UiPrefs.gridFill,
            sections = sections,
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = when {
                grid -> PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp)
                else -> PaddingValues(top = 6.dp, bottom = 28.dp)
            },
            footer = null,
        )
        if (pickStyle) {
            ChoiceDialog(
                title = "色彩风格",
                options = COLOR_STYLE_OPTIONS,
                selected = UiPrefs.colorStyle.name,
                onDismiss = { pickStyle = false },
                onSelect = { UiPrefs.updateColorStyle(ColorStyle.of(it)) },
            )
        }
        if (pickSpec) {
            ChoiceDialog(
                title = "色彩标准",
                options = COLOR_SPEC_OPTIONS,
                selected = UiPrefs.colorSpec.name,
                onDismiss = { pickSpec = false },
                onSelect = { UiPrefs.updateColorSpec(ColorSpec.of(it)) },
            )
        }
    }
}
