package com.lyricpatch.lib

import android.view.View
import android.view.Window
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.lyricpatch.ui.UiPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 页面里所有动画都从这一个文件取缓动：
 *
 * - 位移、尺寸、缩放、淡入淡出统一用 [bouncy] / [bouncyExpand]，都是官方 spring，
 *   阻尼比跟着外观设置里的「回弹幅度」走，幅度 0 时不弹、30 时明显过冲。
 * - 可点区域统一用 [bouncyClick] 或 [rememberPressScale]，按下去缩多少跟着
 *   「按压弹动」走，松手先弹过头一点再落回来。
 * - 弹窗进出场用 [rememberDialogMotion]，列表增删用 LazyColumn 的 animateItem。
 */

/** 0..1 的回弹幅度，来自外观设置「回弹幅度」 */
fun bounceAmount(): Float =
    runCatching { UiPrefs.bounceScale }.getOrDefault(0f).coerceIn(0f, 1f)

/** 0..1 的按压幅度，来自外观设置「按压弹动」 */
fun pressAmount(): Float =
    runCatching { UiPrefs.pressScale }.getOrDefault(0f).coerceIn(0f, 1f)

/**
 * 全局弹簧：位移、尺寸、缩放、透明度都用它。
 * 阻尼比随「回弹幅度」变化：0 是临界阻尼（不弹），1 时明显过冲再回来。
 */
fun <T> bouncy(stiffness: Float = 520f): SpringSpec<T> {
    val amp = bounceAmount()
    // 界面动画时长倍率：百分比越大刚度越高，动得越快
    val speed = runCatching { UiPrefs.animScale }.getOrDefault(1f).coerceIn(0.5f, 2f)
    return spring(
        dampingRatio = 1f - 0.45f * amp,
        stiffness = stiffness * speed,
    )
}

/** 展开 / 收起这类短行程动画：刚度略低，小位移也能看出回弹又不拖沓 */
fun <T> bouncyExpand(): SpringSpec<T> = bouncy(900f)

/**
 * 按下时收得干脆：刚度调高、阻尼压低，
 * 短按也能在 60ms 左右压到位并轻微过冲，松手再交给 [bouncy] 弹回来。
 */
private fun pressSpec(): SpringSpec<Float> = spring(
    dampingRatio = 0.5f,
    stiffness = 2600f,
)

/**
 * 按压弹动：轻按缩一小下，按住超过 320ms 再加深到设定的幅度，松手弹回。
 * 量很小（默认 5%），只走 graphicsLayer，不触发重新布局。
 * 把「按压弹动」拖到 0 就完全不缩。
 */
@Composable
fun rememberPressScale(pressed: Boolean, enabled: Boolean = true): Float {
    val target = 1f - 0.1f * pressAmount()
    val scale = remember { Animatable(1f) }
    // 只有真的按过才在松手时弹一下，避免第一次组合 / 改幅度时所有控件一起弹
    var wasPressed by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, enabled, target) {
        when {
            !enabled -> {
                wasPressed = false
                scale.animateTo(1f, bouncy())
            }
            pressed -> {
                wasPressed = true
                // 轻按只缩一点点；按住不放再加深，长按更有「压下去」的感觉
                val light = 1f - (1f - target) * 0.4f
                scale.animateTo(light, pressSpec())
                delay(320L)
                scale.animateTo(target, bouncy(stiffness = 900f))
            }
            wasPressed -> {
                wasPressed = false
                // 松手先弹过头一点（幅度跟着按压缩放走），再落回原大小
                val overshoot = 1f + 0.4f * (1f - target)
                scale.animateTo(overshoot, bouncy(stiffness = 900f))
                scale.animateTo(1f, bouncy(stiffness = 700f))
            }
            else -> scale.animateTo(1f, bouncy())
        }
    }
    return scale.value
}

/**
 * 可点区域的统一封装：按下缩放 + 触摸调试描边。
 * 弹窗按钮、行、卡片都用它，按压弹动由外观设置统一调整。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    noRipple: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = rememberPressScale(pressed, enabled)
    val click = if (onLongClick == null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = if (noRipple) null else LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
        )
    } else {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = if (noRipple) null else LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
    return this
        .touchDebug()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(click)
}

/** 只旁路监听长按，不消费触摸；给自带点击的控件（如 NavigationBarItem）用。 */
@Composable
fun Modifier.longPressOnly(onLongClick: () -> Unit): Modifier {
    val current by rememberUpdatedState(onLongClick)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var released = false
            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (!released) {
                    val event = awaitPointerEvent()
                    released = event.changes.none { it.pressed }
                }
            }
            if (!released) {
                current()
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }
}

/**
 * 输入框专用的按压弹动：输入框要能聚焦、能拖动光标，所以这里只旁路观察手指，
 * 不消费任何触摸事件；按下去照样缩一下再弹回来，手感和其他可点区域一致。
 */
@Composable
fun Modifier.bouncyTextField(enabled: Boolean = true): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale = rememberPressScale(pressed, enabled)
    return this
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                // 只看还有没有手指按着；不 consume，输入框自己的手势不受影响
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) break
                }
                pressed = false
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/**
 * 选中 / 开关切换时的一次回弹缩放：先快速胀一下，再让官方 spring 弹回。
 * 第一次组合不播（避免打开页面时所有开关一起弹）。
 */
@Composable
fun rememberBouncePop(
    key: Any?,
    amount: Float = 0.2f,
    scaleWithBounce: Boolean = true,
): Float {
    val amp = if (scaleWithBounce) bounceAmount() else 1f
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (amp <= 0f || amount <= 0f) return@LaunchedEffect
        scale.snapTo(1f)
        // 起跳和回落都用弹簧，避免中间夹一段 tween
        scale.animateTo(
            targetValue = 1f + amount * amp,
            animationSpec = spring(dampingRatio = 0.5f, stiffness = 1400f),
        )
        scale.animateTo(1f, bouncy(stiffness = 620f))
    }
    return scale.value
}

/**
 * 键盘弹起时把弹窗整体抬上去：偏移量按 IME 高度算，用弹簧缓动，
 * 不再让窗口自己一下跳到新位置。配合全屏窗口 + SOFT_INPUT_ADJUST_NOTHING 使用（见 [MotionDialog]）。
 */
@Composable
fun Modifier.imeBounce(): Modifier {
    val density = LocalDensity.current
    val ime = WindowInsets.ime.getBottom(density)
    // 窗口保持不动，往上抬一半的键盘高度，弹窗就在键盘上方居中
    val shift by animateFloatAsState(
        targetValue = ime / 2f,
        animationSpec = bouncy(stiffness = 500f),
        label = "ime-lift",
    )
    return this.graphicsLayer {
        translationY = -shift
    }
}

/**
 * 条件出现的设置项统一走这套：淡入 + 竖直展开，进出都带弹簧。
 * 避免开关一拨、下面几行瞬间蹦出来。
 */
@Composable
fun BouncyVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = bouncy()) + expandVertically(animationSpec = bouncy()),
        exit = fadeOut(animationSpec = bouncy()) + shrinkVertically(animationSpec = bouncy()),
        content = content,
    )
}

/**
 * 首屏内容的错峰入场：淡入 + 轻微上移。
 * 列表项 / 设置分组很多时，按索引错开一点，避免整页同时“蹦”出来。
 */
@Composable
fun StaggeredReveal(
    index: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index * 45L).coerceAtMost(360L))
        appear.animateTo(1f, bouncyExpand())
    }
    Box(
        modifier.graphicsLayer {
            val p = appear.value.coerceIn(0f, 1f)
            alpha = p
            translationY = (1f - p) * 16.dp.toPx()
        },
    ) {
        content()
    }
}

/**
 * 弹窗进出场：入场从 0.92 倍放大并带上一点点上移，关闭时缩回去再真正 dismiss。
 * 用法：val motion = rememberDialogMotion(onDismiss)
 *      Dialog(onDismissRequest = { motion.close() }) { Surface(modifier = motion.modifier) { ... } }
 *      确认 / 取消按钮用 motion.close { 真正要做的事 }。
 *      [DialogMotion.close] 里的动作立即执行（选项点了马上生效），
 *      窗口只是接着播完收起动画再 dismiss。
 */
class DialogMotion internal constructor(
    private val anim: Animatable<Float, AnimationVector1D>,
    private val scope: CoroutineScope,
    private val finish: () -> Unit,
    val modifier: Modifier,
) {
    private var closing = false
    private var window: Window? = null
    private var baseDim = 0f

    /** AlertDialog 用：窗口 dim 跟着弹窗动画走（MotionDialog 自己画 scrim，不走这里） */
    fun attachWindow(w: Window?) {
        if (w == null || w === window) return
        window = w
        baseDim = w.attributes.dimAmount
        w.setDimAmount(0f)
        scope.launch {
            snapshotFlow { anim.value }.collect { v ->
                runCatching { w.setDimAmount(baseDim * v.coerceIn(0f, 1f)) }
            }
        }
    }

    fun close(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        // 先生效再收窗：点选项 / 确认后不用等动画结束才看到结果
        after()
        scope.launch {
            // 收窗干脆一点，背景跟着一起退，不让背景干等
            runCatching { anim.animateTo(0f, bouncy(stiffness = 1600f)) }
            finish()
        }
    }
}

/**
 * 全局弹窗遮罩：当前开着几个弹窗。
 *
 * 遮罩不画在弹窗窗口里：弹窗窗口会被系统栏挤在“内容区”，状态栏那一条永远盖不住。
 * 改成画在 Activity 窗口里（edge-to-edge，能一直画到状态栏后面），
 * 弹窗窗口只负责卡片和点空白关闭，窗口本身保持透明。
 */
object DialogScrim {
    var depth by mutableStateOf(0)
        internal set
}

/** 由 LyricPatchTheme 挂在页面最上层；淡入淡出跟弹窗用同一套弹簧 */
@Composable
fun DialogScrimOverlay() {
    val visible = DialogScrim.depth > 0
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) bouncy(stiffness = 420f) else bouncy(stiffness = 1600f),
        label = "dialog-scrim",
    )
    if (alpha > 0.001f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f * alpha)),
        )
    }
}

/** 弹窗内容里放一下：把窗口交给 [DialogMotion]，背景变暗就会跟弹窗动画同步 */
@Composable
fun DialogWindowSync(motion: DialogMotion) {
    val view = LocalView.current
    LaunchedEffect(view) {
        var w = dialogWindowOf(view)
        var tries = 0
        while (w == null && tries < 5) {
            withFrameNanos { }
            w = dialogWindowOf(view)
            tries++
        }
        motion.attachWindow(w)
    }
}

/** 从弹窗里的 view 找到它所在的窗口 */
internal fun dialogWindowOf(view: View): Window? =
    (view as? DialogWindowProvider)?.window
        ?: (view.parent as? DialogWindowProvider)?.window

@Composable
fun rememberDialogMotion(onDismiss: () -> Unit): DialogMotion {
    val anim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismiss = rememberUpdatedState(onDismiss)
    val modifier = Modifier.graphicsLayer {
        val v = anim.value
        alpha = v.coerceIn(0f, 1f)
        val scale = 0.92f + 0.08f * v
        scaleX = scale
        scaleY = scale
        translationY = (1f - v) * 10.dp.toPx()
    }
    val motion = remember(anim) {
        DialogMotion(anim, scope, { dismiss.value() }, modifier)
    }
    LaunchedEffect(anim) {
        anim.animateTo(1f, bouncy(stiffness = 420f))
    }
    // 弹窗开着的这段时间，让 Activity 那层画遮罩
    DisposableEffect(motion) {
        DialogScrim.depth++
        onDispose { DialogScrim.depth-- }
    }
    return motion
}
