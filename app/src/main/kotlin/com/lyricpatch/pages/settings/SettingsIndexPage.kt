package com.lyricpatch.pages.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.ActionRow
import com.lyricpatch.lib.BouncyIconButton
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsCard
import com.lyricpatch.lib.StaggeredReveal

/**
 * 设置入口页：按功能分组的卡片列表，样式参考系统级设置列表。
 * 不再使用两列分类卡片，分类项都带图标、标题、说明和右箭头。
 */
@Composable
fun SettingsIndexPage(
    modifier: Modifier = Modifier,
    onOpenCategory: (String) -> Unit,
    onSearch: () -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "设置",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "选择要修改的部分；长按底栏「设置」可搜索",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                BouncyIconButton(onClick = onSearch) {
                    Icon(Icons.Outlined.Search, contentDescription = "搜索设置")
                }
            }
        }
        SETTINGS_INDEX_GROUPS.forEachIndexed { groupIndex, group ->
            item(key = group.joinToString("|")) {
                StaggeredReveal(groupIndex) {
                    SettingsCard(horizontalPadding = 0.dp) {
                        group.forEachIndexed { index, title ->
                            if (index > 0) RowDivider()
                            val category = settingsCategory(title)
                            ActionRow(
                                title = category.title,
                                subtitle = category.subtitle,
                                icon = iconOf(category.title),
                                onClick = { onOpenCategory(category.title) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val SETTINGS_INDEX_GROUPS = listOf(
    listOf("歌词", "显示"),
    listOf("动画", "外观"),
    listOf("应用", "模块"),
    listOf("全部"),
)

private fun iconOf(category: String): ImageVector = when (category) {
    "全部" -> Icons.Outlined.Tune
    "歌词" -> Icons.Outlined.Subtitles
    "显示" -> Icons.Outlined.Visibility
    "应用" -> Icons.Outlined.Apps
    "动画" -> Icons.Outlined.Animation
    "外观" -> Icons.Outlined.Palette
    "模块" -> Icons.Outlined.Extension
    else -> Icons.Outlined.Info
}
