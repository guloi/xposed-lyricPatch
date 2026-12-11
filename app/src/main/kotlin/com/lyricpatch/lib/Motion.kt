package com.lyricpatch.lib

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.lyricpatch.ui.UiPrefs
import kotlin.math.PI
import kotlin.math.sin

/**
 * 全局统一的“Q 弹”弹簧：用于高度、位移、缩放这类有实际距离的动画。
 * 阻尼压得比较低，松手后会明显过冲再回到原位。
 */
fun <T> bouncy(): SpringSpec<T> = spring(
    dampingRatio = 0.55f,
    stiffness = 700f,
)

/**
 * 条件展开（“打开某个开关后多出几行”）用的弹簧。
 * 行程很短，用 bouncy() 那套阻尼根本看不出回弹，所以单独调强一点。
 */
fun <T> bouncyExpand(): SpringSpec<T> = spring(
    dampingRatio = 0.5f,
    stiffness = Spring.StiffnessMedium,
)

/**
 * 每次 key 变化都完整播一遍的“弹一下”，返回缩放系数：1.0 → 1 + amplitude → 1.0。
 *
 * 弹簧的过冲量和「剩余距离」成正比，连点时值已贴近目标，过冲就小到看不见；
 * 这里把“弹”从值动画里拆出来，每次点击都从 0 重播一遍正弦钟形，幅度固定。
 */
@Composable
fun rememberPopScale(key: Any?, factor: Float = 1f): Float {
    val amplitude = UiPrefs.bounceScale * factor
    // 每次 key 变化都换一个新的 Animatable（初值 0）：
    // snapTo 落在协程被取消的窗口里会抛 CancellationException，把后面的 animateTo 一起带走，
    // 结果 anim 停在 0（sin(π·0)=0）——表现就是“这一次没有回弹”。
    val anim = remember(key) { Animatable(0f) }
    // 首次组合不播：LazyColumn 在别处展开时可能重建相邻分组，
    // 重建就弹一下会让“别的选项卡跟着跳”，所以第一帧直接落到无缩放状态。
    val firstPass = remember { mutableStateOf(true) }
    LaunchedEffect(anim) {
        if (firstPass.value) {
            firstPass.value = false
            runCatching { anim.snapTo(1f) }
            return@LaunchedEffect
        }
        runCatching {
            anim.animateTo(1f, animationSpec = tween(durationMillis = 260))
        }
    }
    if (amplitude <= 0f) return 1f
    return 1f + amplitude * sin(PI * anim.value).toFloat()
}

/**
 * 可点行的按压反馈：按下缩一点，松手用弹簧弹回原大小。
 * 缩放只走 graphicsLayer，不触发布局；设置里把「回弹幅度」拖到 0 就退回普通点击。
 */
@Composable
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bounce = UiPrefs.bounceScale > 0f
    val scale by animateFloatAsState(
        targetValue = if (pressed && bounce) 0.965f else 1f,
        animationSpec = bouncy(),
        label = "press-scale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
        )
}
