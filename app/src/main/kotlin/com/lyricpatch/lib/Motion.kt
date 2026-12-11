package com.lyricpatch.lib

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
 * 可点元素的点击反馈：短按也会先缩一下（0.95），再用弹簧弹回。
 * 不依赖按住时长；缩放只走 graphicsLayer，不触发布局。
 * 设置里把「回弹幅度」拖到 0 就不播。
 */
@Composable
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    return this
        .touchDebug()
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clickable(enabled = enabled) {
            onClick()
            if (UiPrefs.bounceScale > 0f) {
                scope.launch {
                    runCatching {
                        scale.animateTo(0.95f, animationSpec = tween(70))
                        scale.animateTo(
                            1f,
                            animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
                        )
                    }
                }
            }
        }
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
        anim.animateTo(1f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f))
    }
    return motion
}
