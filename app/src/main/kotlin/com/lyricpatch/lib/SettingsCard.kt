package com.lyricpatch.lib

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 分组容器：不铺底色，分组靠 SectionLabel 和分隔线区分 */
@Composable
fun SettingsCard(
    horizontalPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 不用 Surface 裁切：调试描边画在行自己的范围内，裁切会把贴近卡片边缘的线切掉；
    // 卡片只铺一层圆角底色，行本身没有底色，不裁也不会溢出圆角
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .animateContentSize(animationSpec = bouncy())
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.large,
            ),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}
