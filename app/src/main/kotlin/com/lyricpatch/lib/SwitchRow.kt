package com.lyricpatch.lib

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.lyricpatch.ui.UiPrefs

/**
 * 整行可点的开关：拇指里带勾 / 叉。
 * 按下时整行（文字 + 开关）一起缩、松手弹回来；切换时开关自己再弹一下，
 * 这个切换弹动不受「开关弹动」设置影响，关掉它那一下也有反馈。
 */
@Composable
fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    icon: ImageVector? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val leading = icon ?: settingIcon(title)
    val iconTint by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = bouncy(),
        label = "switch-icon-tint",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (checked) 1.06f else 1f,
        animationSpec = bouncy(),
        label = "switch-icon-scale",
    )
    val rowInteraction = remember { MutableInteractionSource() }
    val switchInteraction = remember { MutableInteractionSource() }
    val rowPressed by rowInteraction.collectIsPressedAsState()
    val switchPressed by switchInteraction.collectIsPressedAsState()
    // 直接按开关时也算上：不依赖 Switch 内部是否发 press 事件，
    // 自己给整个开关 box 旁路听一下按下 / 抬起
    var areaPressed by remember { mutableStateOf(false) }
    // 点整行、点开关 box 都算；弹动只画在开关上，行里的文字不跟着晃
    val pressScale = rememberPressScale(rowPressed || switchPressed || areaPressed)
    // 只要开关状态变了（点整行、点开关、外部改值）整行都弹一下。
    // 弹动幅度由「开关弹动」滑杆单独控制，0 就不弹。
    val switchBounce = UiPrefs.switchBounceScale
    val pop = rememberBouncePop(checked, amount = switchBounce, scaleWithBounce = false)

    Row(
        modifier = Modifier.fillMaxWidth()
            .touchDebug()
            // 按下时整行（文字 + 开关）一起缩，松手弹回来；状态一变整行再弹一下
            .graphicsLayer {
                val scale = pressScale * pop
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(
            leading,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
            tint = iconTint,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        // 按在开关上也算整行按下：上面 Row 的缩放会把文字和开关一起带动
        Box(
            modifier = Modifier
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        areaPressed = true
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                        areaPressed = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                interactionSource = switchInteraction,
                // 浅色底上未选中的轨道几乎看不见，补一圈描边
                colors = SwitchDefaults.colors(
                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                ),
                thumbContent = {
                    val progress by animateFloatAsState(
                        targetValue = if (checked) 1f else 0f,
                        animationSpec = bouncy(),
                        label = "thumb-progress",
                    )
                    Box(Modifier.size(SwitchDefaults.IconSize)) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            // 拇指底色是 onPrimary（浅色主题下就是白），不显式上色会跟背景同为白
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = 1f - progress
                                rotationZ = -90f * progress
                                val scale = 0.6f + 0.4f * (1f - progress)
                                scaleX = scale
                                scaleY = scale
                            },
                        )
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = progress
                                rotationZ = 90f * (1f - progress)
                                val scale = 0.6f + 0.4f * progress
                                scaleX = scale
                                scaleY = scale
                            },
                        )
                    }
                },
            )
        }
    }
}
