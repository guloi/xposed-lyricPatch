package com.lyricpatch.lib

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 一个设置分组：标题 + 卡片内容 */
class SettingsSection(
    val title: String,
    val content: @Composable () -> Unit,
)

/**
 * 设置页统一布局：单列卡片，分组标题在卡片外。
 * 不再按屏幕宽度分两列；内容行长文字和滑杆在窄屏上更清楚。
 */
@Composable
fun SettingsSectionsLayout(
    sections: List<SettingsSection>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    footer: (@Composable () -> Unit)? = null,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        sections.forEachIndexed { index, section ->
            item(key = "title:" + section.title) {
                StaggeredReveal(index) { SectionLabel(section.title) }
            }
            item(key = "body:" + section.title) {
                StaggeredReveal(index) {
                    SettingsCard { section.content() }
                }
            }
        }
        if (footer != null) {
            item(key = "footer") { footer() }
        }
    }
}
