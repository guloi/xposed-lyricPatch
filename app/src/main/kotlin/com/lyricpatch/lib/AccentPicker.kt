package com.lyricpatch.lib

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.color.accentColor
import com.lyricpatch.lib.list.ACCENT_COLORS
import com.lyricpatch.ui.UiPrefs
import com.lyricpatch.ui.seedSwatch
import com.lyricpatch.pages.dialog.ColorPickerDialog

/**
 * 取色面板，参考 piliruao 的做法：
 *  - 使用 Material 标准预设颜色，色块按当前配色方案显示主色 / 三色 / 容器色
 *  - 选中项有勾选徽标和弹性动画
 *  - 自定义颜色走带 Material 动效的取色弹窗
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentPicker() {
    var pickCustom by remember { mutableStateOf(false) }
    val current = UiPrefs.accent.uppercase()
    val customSelected = ACCENT_COLORS.none { it.hex.equals(current, ignoreCase = true) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StaggeredReveal(0) {
                AccentSwatch(
                    hex = current,
                    label = "自定义",
                    selected = customSelected,
                    onClick = { pickCustom = true },
                )
            }
            ACCENT_COLORS.forEachIndexed { index, item ->
                StaggeredReveal(index + 1) {
                    AccentSwatch(
                        hex = item.hex,
                        label = item.name,
                        selected = current.equals(item.hex, ignoreCase = true),
                        onClick = { UiPrefs.updateAccent(item.hex) },
                    )
                }
            }
        }
    }

    if (pickCustom) {
        ColorPickerDialog(
            title = "自定义颜色",
            initial = UiPrefs.accent,
            onDismiss = { pickCustom = false },
            onConfirm = {
                UiPrefs.updateAccent(it)
                pickCustom = false
            },
        )
    }
}

@Composable
private fun AccentSwatch(
    hex: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val swatch = remember(hex, UiPrefs.colorStyle, UiPrefs.colorSpec, dark) {
        runCatching {
            seedSwatch(hex, UiPrefs.colorStyle, UiPrefs.colorSpec, dark)
        }.getOrNull()
    }
    val fallback = remember(hex) { accentColor(hex) }
    val primary = swatch?.first ?: fallback
    val tertiary = swatch?.second ?: fallback
    val primaryContainer = swatch?.third ?: fallback
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = bouncy(),
        label = "accent-label",
    )
    val pop = rememberBouncePop(selected)

    Column(
        modifier = Modifier
            .width(64.dp)
            .graphicsLayer {
                scaleX = pop
                scaleY = pop
            }
            // 色块选中已有勾选/缩放动画，不要灰色 ripple 方块
            .bouncyClick(noRipple = true, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.inverseOnSurface),
            ) {
                val pad = 6.dp.toPx()
                val r = (size.minDimension - pad * 2f) / 2f
                val left = (size.width - r * 2f) / 2f
                val top = (size.height - r * 2f) / 2f
                val arcSize = Size(r * 2f, r * 2f)
                val topLeft = Offset(left, top)
                // 上：primary；左下：tertiary；右下：primaryContainer
                drawArc(primary, 180f, 180f, true, topLeft, arcSize)
                drawArc(tertiary, 90f, 90f, true, topLeft, arcSize)
                drawArc(primaryContainer, 0f, 90f, true, topLeft, arcSize)
            }
            SwatchCheckBadge(selected)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

/** 勾选徽标单独抽出来，避免在 Column 作用域里误解析到 ColumnScope.AnimatedVisibility。 */
@Composable
private fun SwatchCheckBadge(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(initialScale = 0.5f, animationSpec = bouncy()) +
            fadeIn(animationSpec = bouncy()),
        exit = scaleOut(targetScale = 0.5f, animationSpec = bouncy()) +
            fadeOut(animationSpec = bouncy()),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = "已选中",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
