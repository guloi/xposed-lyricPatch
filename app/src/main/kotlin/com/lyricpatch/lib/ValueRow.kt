package com.lyricpatch.lib

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.bouncy

/** 点开弹窗的条目：左边标题，右边当前值 + 箭头 */
@Composable
fun ValueRow(
    title: String,
    subtitle: String? = null,
    value: String,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val leading = icon ?: settingIcon(title)
    val titleColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface
            .copy(alpha = if (enabled) 1f else 0.38f),
        animationSpec = bouncy(),
        label = "value-title-color",
    )
    Row(
        modifier = Modifier.fillMaxWidth()
            .bouncyClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(leading)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1.3f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        // 禁用时右侧的值和箭头一起变灰，不然只剩标题是灰的，看着像还能点
        val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        val valueColor by animateColorAsState(
            targetValue = if (enabled) MaterialTheme.colorScheme.primary else dim,
            animationSpec = bouncy(),
            label = "value-text-color",
        )
        val arrowColor by animateColorAsState(
            targetValue = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else dim,
            animationSpec = bouncy(),
            label = "value-arrow-color",
        )
        // 值占固定比例而不是写死宽度：名字再长也只 ellipsize，不会把标题挤成一列竖字
        Box(Modifier.weight(0.7f, fill = false), contentAlignment = Alignment.CenterEnd) {
            // 选项变了，值跟着弹一下
            AnimatedContent(
                targetState = value.ifBlank { "未设置" },
                transitionSpec = {
                    (fadeIn(animationSpec = bouncy()) +
                        slideInHorizontally(animationSpec = bouncy()) { it / 3 }) togetherWith
                        (fadeOut(animationSpec = bouncy()) +
                            slideOutHorizontally(animationSpec = bouncy()) { -it / 3 })
                },
                label = "value",
            ) { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = arrowColor,
        )
    }
}
