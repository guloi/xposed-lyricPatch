package com.lyricpatch.lib

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

private data class BouncyPressState(
    val interaction: MutableInteractionSource,
    val scale: Float,
)

@Composable
private fun rememberBouncyPressState(enabled: Boolean): BouncyPressState {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    return BouncyPressState(interaction, rememberPressScale(pressed, enabled))
}

/**
 * 带按压反馈的文字按钮：按下缩小、松开弹簧回位，
 * 缩多少跟着外观设置「按压缩放」，弹回来的幅度跟着「回弹幅度」。
 */
@Composable
fun BouncyTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    val press = rememberBouncyPressState(enabled)
    TextButton(
        onClick = onClick,
        modifier = modifier.touchDebug().graphicsLayer {
            scaleX = press.scale
            scaleY = press.scale
        },
        enabled = enabled,
        colors = colors,
        interactionSource = press.interaction,
        content = content,
    )
}

/** 带按压反馈的图标按钮 */
@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val press = rememberBouncyPressState(enabled)
    IconButton(
        onClick = onClick,
        modifier = modifier.touchDebug().graphicsLayer {
            scaleX = press.scale
            scaleY = press.scale
        },
        enabled = enabled,
        interactionSource = press.interaction,
        content = content,
    )
}
