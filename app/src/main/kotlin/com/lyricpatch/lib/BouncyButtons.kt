package com.lyricpatch.lib

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, enabled)
    CompositionLocalProvider(LocalIndication provides NoRippleIndication) {
        TextButton(
            onClick = onClick,
            modifier = modifier.touchDebug().graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            enabled = enabled,
            colors = colors,
            interactionSource = interaction,
            content = content,
        )
    }
}

/** 带按压反馈的图标按钮 */
@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, enabled)
    CompositionLocalProvider(LocalIndication provides NoRippleIndication) {
        IconButton(
            onClick = onClick,
            modifier = modifier.touchDebug().graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            enabled = enabled,
            interactionSource = interaction,
            content = content,
        )
    }
}
