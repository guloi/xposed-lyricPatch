package com.lyricpatch.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.bouncyClick

/**
 * 设置入口页：分类做成自适应网格，宽屏 / 折叠屏会多排一列。
 * 点分类进入 [SettingsPage]，外观单独走 [com.lyricpatch.ui.BottomBarActivity]。
 */
@Composable
fun SettingsIndexPage(
    modifier: Modifier = Modifier,
    onOpenCategory: (String) -> Unit,
) {
    // 进场：整页从下方 20dp 滑入并淡入，缓动收尾
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(1f, animationSpec = tween(320, easing = FastOutSlowInEasing))
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 20.dp.toPx()
            },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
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

        itemsIndexed(SETTINGS_CATEGORIES, key = { _, item -> item.title }) { index, category ->
            // 卡片依次滑入：每张晚 45ms，缓动收尾，和整页进场叠在一起
            val cardIn = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(index * 45L)
                cardIn.animateTo(1f, animationSpec = tween(300, easing = FastOutSlowInEasing))
            }
            CategoryCard(
                category = category,
                modifier = Modifier.graphicsLayer {
                    alpha = cardIn.value
                    translationY = (1f - cardIn.value) * 16.dp.toPx()
                },
                onClick = { onOpenCategory(category.title) },
            )
        }
    }
}

@Composable
private fun CategoryCard(
    category: SettingsCategory,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Surface(
        modifier = modifier.fillMaxWidth().clip(shape).bouncyClick(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Box(
                modifier = Modifier.size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    iconOf(category.title),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(category.title, style = MaterialTheme.typography.titleMedium)
            Text(
                category.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private fun iconOf(category: String): ImageVector = when (category) {
    "全部" -> TuneIcon
    "歌词" -> Icons.Filled.List
    "显示" -> Icons.Filled.Star
    "应用" -> Icons.Filled.Lock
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
