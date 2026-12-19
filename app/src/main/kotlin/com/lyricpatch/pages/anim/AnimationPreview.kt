package com.lyricpatch.pages.anim

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.custom.Easing
import kotlin.math.max

/** 单条预览框（可拖位移 / 轴心） */
@Composable
internal fun AnimationPreview(
    text: String,
    dx: Float,
    dy: Float,
    scale: Float,
    alpha: Float,
    rotation: Float,
    pivotX: Float,
    pivotY: Float,
    easing: String,
    bezier: List<Float>,
    exprs: List<String>,
    exprMode: String,
    progress: Float,
    onOffsetStart: () -> Unit,
    onOffset: (Float, Float) -> Unit,
    onOffsetEnd: () -> Unit,
    onPivotStart: () -> Unit,
    onPivot: (Float, Float) -> Unit,
    onPivotEnd: () -> Unit,
) {
    val fn = remember(easing, bezier, exprs, exprMode) { Easing.of(easing, bezier, exprs, exprMode) }
    val e = fn(progress)
    val rest = 1f - e
    val startAlpha = (alpha / 100f).coerceIn(0f, 1f)
    val shownAlpha = (startAlpha + (1f - startAlpha) * e).coerceIn(0f, 1f)
    val alphaForEdit = if (progress < 0.02f) maxOf(shownAlpha, 0.35f) else shownAlpha

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val currentDx = rememberUpdatedState(dx)
        val currentDy = rememberUpdatedState(dy)
        val currentPivotX = rememberUpdatedState(pivotX)
        val currentPivotY = rememberUpdatedState(pivotY)

        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    translationX = dx / 100f * widthPx * rest
                    translationY = dy / 100f * heightPx * rest
                    val s = 1f + (scale / 100f - 1f) * rest
                    scaleX = s
                    scaleY = s
                    this.alpha = alphaForEdit
                    rotationZ = rotation * rest
                    transformOrigin = TransformOrigin(
                        (pivotX / 100f).coerceIn(0f, 1f),
                        (pivotY / 100f).coerceIn(0f, 1f),
                    )
                },
        )

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    var startX = 0f
                    var startY = 0f
                    var accX = 0f
                    var accY = 0f
                    detectDragGestures(
                        onDragStart = {
                            startX = currentDx.value
                            startY = currentDy.value
                            accX = 0f
                            accY = 0f
                            onOffsetStart()
                        },
                        onDragEnd = { onOffsetEnd() },
                        onDragCancel = { onOffsetEnd() },
                    ) { change, drag ->
                        change.consume()
                        accX += drag.x
                        accY += drag.y
                        onOffset(startX + accX / widthPx * 100f, startY + accY / heightPx * 100f)
                    }
                },
        )

        Box(
            Modifier
                .offset {
                    IntOffset(
                        (pivotX / 100f * widthPx - 11.dp.toPx()).toInt(),
                        (pivotY / 100f * heightPx - 11.dp.toPx()).toInt(),
                    )
                }
                .size(22.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .pointerInput(widthPx, heightPx) {
                    var startX = 0f
                    var startY = 0f
                    var accX = 0f
                    var accY = 0f
                    detectDragGestures(
                        onDragStart = {
                            startX = currentPivotX.value
                            startY = currentPivotY.value
                            accX = 0f
                            accY = 0f
                            onPivotStart()
                        },
                        onDragEnd = { onPivotEnd() },
                        onDragCancel = { onPivotEnd() },
                    ) { change, drag ->
                        change.consume()
                        accX += drag.x
                        accY += drag.y
                        onPivot(startX + accX / widthPx * 100f, startY + accY / heightPx * 100f)
                    }
                },
        )
    }
}

/** 叠加后的整体预览：每层按自己的时长 / 延迟 / 缓动算，再按引擎的规则合成 */
@Composable
internal fun CompoundPreview(text: String, layers: List<CustomAnim>, progress: Float) {
    val total = max(100, layers.maxOfOrNull { it.ms + it.delay } ?: 300)
    val time = progress * total

    val fns = remember(layers) {
        layers.map { Easing.of(it.easing, it.bezier, it.exprs, it.exprMode) }
    }
    var dxSum = 0f
    var dySum = 0f
    var rotSum = 0f
    var scaleMul = 1f
    var alphaMul = 1f
    layers.forEachIndexed { index, layer ->
        val p = ((time - layer.delay) / layer.ms.toFloat()).coerceIn(0f, 1f)
        val e = fns[index](p)
        val rest = 1f - e
        dxSum += layer.dx / 100f * rest
        dySum += layer.dy / 100f * rest
        rotSum += layer.rotation * rest
        scaleMul *= 1f + (layer.scale / 100f - 1f) * rest
        val a = (layer.alpha / 100f + (1f - layer.alpha / 100f) * e).coerceIn(0f, 1f)
        alphaMul *= a
    }
    val pivot = layers.firstOrNull()
    val pivotX = (pivot?.pivotX ?: 50f) / 100f
    val pivotY = (pivot?.pivotY ?: 50f) / 100f

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        if (layers.isEmpty()) {
            Text(
                "没有勾选动画",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            Text(
                text,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        translationX = dxSum * widthPx
                        translationY = dySum * heightPx
                        scaleX = scaleMul
                        scaleY = scaleMul
                        alpha = if (progress < 0.02f) maxOf(alphaMul, 0.35f) else alphaMul
                        rotationZ = rotSum
                        transformOrigin = TransformOrigin(pivotX.coerceIn(0f, 1f), pivotY.coerceIn(0f, 1f))
                    },
            )
        }
    }
}
