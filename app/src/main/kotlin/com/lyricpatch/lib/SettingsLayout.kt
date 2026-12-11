package com.lyricpatch.lib

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 一个设置分组：标题 + 卡片内容 */
class SettingsSection(
    val title: String,
    val content: @Composable ColumnScope.() -> Unit,
)

/**
 * 设置页统一布局。
 *  - grid + fill：交错网格，短卡片下面的空位由后面的卡片补上
 *  - grid：普通两列网格，按行对齐
 *  - 否则：单列列表，分组标题在卡片外
 */
@Composable
fun SettingsSectionsLayout(
    grid: Boolean,
    fill: Boolean,
    sections: List<SettingsSection>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    footer: (@Composable () -> Unit)? = null,
) {
    when {
        grid && fill -> LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = modifier,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            sections.forEach { section ->
                item { SectionCard(section) }
            }
            if (footer != null) {
                item(span = StaggeredGridItemSpan.FullLine) { footer() }
            }
        }

        grid -> LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = modifier,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            sections.forEach { section ->
                item { SectionCard(section) }
            }
            if (footer != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { footer() }
            }
        }

        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(1),
            modifier = modifier,
            contentPadding = contentPadding,
        ) {
            sections.forEach { section ->
                item(span = { GridItemSpan(maxLineSpan) }) { SectionLabel(section.title) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SettingsCard { section.content() }
                }
            }
            if (footer != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { footer() }
            }
        }
    }
}

@Composable
private fun SectionCard(section: SettingsSection) {
    SettingsCard(horizontalPadding = 0.dp) {
        Text(
            section.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
        )
        section.content()
    }
}
