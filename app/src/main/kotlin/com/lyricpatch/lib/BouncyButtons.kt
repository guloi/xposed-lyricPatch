package com.lyricpatch.lib

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.lyricpatch.ui.UiPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 带缩放的文字按钮：点一下先缩 0.94 再弹簧回位。
 * 回弹幅度为 0 时退化成普通 TextButton（水波纹照常）。
 */
@Composable
fun BouncyTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    TextButton(
        onClick = {
            onClick()
            pulse(scale, scope)
        },
        modifier = modifier.touchDebug().graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        enabled = enabled,
        colors = colors,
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
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    IconButton(
        onClick = {
            onClick()
            pulse(scale, scope)
        },
        modifier = modifier.touchDebug().graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        enabled = enabled,
        content = content,
    )
}

private fun pulse(
    scale: Animatable<Float, AnimationVector1D>,
    scope: CoroutineScope,
) {
    if (UiPrefs.bounceScale <= 0f) return
    scope.launch {
        runCatching {
            scale.animateTo(0.94f, animationSpec = tween(70))
            scale.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
            )
        }
    }
}
