package com.lyricpatch.lib

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.lyricpatch.ui.UiPrefs

/**
 * 全局统一的“Q 弹”弹簧：用于高度、位移、缩放这类有实际距离的动画。
 * 阻尼压得比较低，松手后会明显过冲再回到原位。
 */
fun <T> bouncy(): SpringSpec<T> {
    val amp = bounceAmount()
    // 幅度 0 → 临界阻尼，不弹；幅度 1 → 明显过冲
    return spring(
        dampingRatio = 1f - 0.45f * amp,
        stiffness = 700f,
    )
}

/**
 * 条件展开（“打开某个开关后多出几行”）用的弹簧。
 * 行程很短，用 bouncy() 那套阻尼根本看不出回弹，所以单独调强一点。
 */
fun <T> bouncyExpand(): SpringSpec<T> {
    val amp = bounceAmount()
    return spring(
        dampingRatio = 1f - 0.5f * amp,
        stiffness = Spring.StiffnessMedium,
    )
}

/** 0..1 的回弹幅度，所有回弹动画统一从这里取 */
private fun bounceAmount(): Float =
    runCatching { UiPrefs.bounceScale }.getOrDefault(0f).coerceIn(0f, 1f)

/**
 * 选中 / 开关切换时的一次回弹缩放。用官方 Animatable + keyframes，幅度取自「回弹幅度」。
 * 第一次组合不播（避免打开页面时所有开关一起弹）。
 */
@Composable
fun rememberBouncePop(key: Any?): Float {
    val amp = UiPrefs.bounceScale.coerceIn(0f, 1f)
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (amp <= 0f) return@LaunchedEffect
        scale.snapTo(1f)
        scale.animateTo(
            targetValue = 1f,
            animationSpec = keyframes {
                durationMillis = 240
                (1f + 0.16f * amp) at 80
            },
        )
    }
    return scale.value
}

/**
 * 可点元素的点击反馈：短按也会先缩一下（0.95），再用弹簧弹回。
 * 不依赖按住时长；缩放只走 graphicsLayer，不触发布局。
 * 设置里把「回弹幅度」拖到 0 就不播。
 */
@Composable
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1f - 0.12f * UiPrefs.bounceScale.coerceIn(0f, 1f) else 1f,
        animationSpec = bouncy(),
        label = "press-scale",
    )
    return this
        .touchDebug()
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

/**
 * 弹窗进出场：入场从 0.9 倍弹簧放大，关闭时先缩回去再真正 dismiss。
 * 用法：val motion = rememberDialogMotion(onDismiss)
 *      Dialog(onDismissRequest = { motion.close() }) { Surface(modifier = motion.modifier) { ... } }
 *      确认 / 取消按钮也用 motion.close { 真正要做的事 }。
 */
class DialogMotion internal constructor(
    private val anim: Animatable<Float, AnimationVector1D>,
    private val scope: CoroutineScope,
    private val finish: () -> Unit,
    val modifier: Modifier,
) {
    private var closing = false

    fun close(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        after()
        scope.launch {
            runCatching {
                anim.animateTo(
                    0f,
                    animationSpec = tween(150, easing = FastOutLinearInEasing),
                )
            }
            finish()
        }
    }
}

@Composable
fun rememberDialogMotion(onDismiss: () -> Unit): DialogMotion {
    val anim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismiss = rememberUpdatedState(onDismiss)
    val modifier = Modifier.graphicsLayer {
        alpha = anim.value.coerceIn(0f, 1f)
        val scale = 0.9f + 0.1f * anim.value
        scaleX = scale
        scaleY = scale
    }
    val motion = remember(anim) {
        DialogMotion(anim, scope, { dismiss.value() }, modifier)
    }
    LaunchedEffect(anim) {
        anim.animateTo(1f, animationSpec = bouncy())
    }
    return motion
}
