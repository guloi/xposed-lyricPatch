package com.lyricpatch.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.ActionRow
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsCard
import com.lyricpatch.lib.bouncyExpand
import kotlinx.coroutines.delay

/**
 * 设置入口页：按功能分组的卡片列表，样式参考系统级设置列表。
 * 不再使用两列分类卡片，分类项都带图标、标题、说明和右箭头。
 */
@Composable
fun SettingsIndexPage(
    modifier: Modifier = Modifier,
    onOpenCategory: (String) -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp)) {
                Text(
                    "设置",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "选择要修改的部分",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        SETTINGS_INDEX_GROUPS.forEachIndexed { groupIndex, group ->
            item(key = group.joinToString("|")) {
                val appear = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(groupIndex * 45L)
                    appear.animateTo(1f, bouncyExpand())
                }
                androidx.compose.foundation.layout.Box(
                    Modifier.graphicsLayer {
                        alpha = appear.value.coerceIn(0f, 1f)
                        translationY = (1f - appear.value) * 16.dp.toPx()
                    },
                ) {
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
    "全部" -> TuneIcon
    "歌词" -> Icons.Filled.List
    "显示" -> Icons.Filled.Star
    "应用" -> Icons.Filled.Lock
    "动画" -> Icons.Filled.PlayArrow
    "外观" -> Icons.Filled.Create
    else -> Icons.Filled.Info
}

/**
 * Tune（滑杆）图标，Material Icons 24dp filled。
 * 只服务本文件，所以就地画，不引 material-icons-extended：那个库几千个图标，
 * 为这一个白背十几 MB 不划算。
 */
private val TuneIcon: ImageVector = ImageVector.Builder(
    name = "Tune",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(3f, 17f)
        horizontalLineToRelative(6f)
        verticalLineToRelative(2f)
        horizontalLineTo(3f)
        close()
        moveTo(3f, 5f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(10f)
        verticalLineTo(5f)
        horizontalLineTo(3f)
        close()
        moveTo(13f, 21f)
        verticalLineToRelative(-2f)
        horizontalLineToRelative(8f)
        verticalLineToRelative(-2f)
        horizontalLineToRelative(-8f)
        verticalLineToRelative(-2f)
        horizontalLineToRelative(-2f)
        verticalLineToRelative(6f)
        horizontalLineToRelative(2f)
        close()
        moveTo(7f, 9f)
        verticalLineToRelative(2f)
        horizontalLineTo(3f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(4f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(2f)
        verticalLineTo(9f)
        horizontalLineTo(7f)
        close()
        moveTo(21f, 13f)
        verticalLineToRelative(-2f)
        horizontalLineTo(11f)
        verticalLineToRelative(2f)
        horizontalLineToRelative(10f)
        close()
        moveTo(15f, 9f)
        horizontalLineToRelative(2f)
        verticalLineTo(7f)
        horizontalLineToRelative(4f)
        verticalLineTo(5f)
        horizontalLineToRelative(-4f)
        verticalLineTo(3f)
        horizontalLineToRelative(-2f)
        verticalLineToRelative(6f)
        close()
    }
}.build()
