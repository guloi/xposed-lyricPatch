package com.lyricpatch.lib

import androidx.compose.animation.core.animateFloatAsState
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
import com.lyricpatch.ui.UiPrefs

/** 回弹幅度换算成按下时的缩放比例，0 时完全不缩 */
private fun pressScale(): Float {
    val amp = UiPrefs.bounceScale.coerceIn(0f, 1f)
    return 1f - 0.12f * amp
}

/** 带缩放的文字按钮：按下缩小，松开弹簧回位；幅度走「回弹幅度」设置 */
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
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressScale() else 1f,
        animationSpec = bouncy(),
        label = "button-press",
    )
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

/** 带缩放的图标按钮 */
@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressScale() else 1f,
        animationSpec = bouncy(),
        label = "icon-press",
    )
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
