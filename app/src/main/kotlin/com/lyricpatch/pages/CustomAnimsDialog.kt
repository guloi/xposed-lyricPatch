package com.lyricpatch.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.ChoiceDialog
import com.lyricpatch.lib.MotionDialog
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.custom.EASING_OPTIONS
import com.lyricpatch.lib.rememberDialogMotion
import com.lyricpatch.ui.ConfigSession
import kotlin.math.roundToInt

/**
 * 自定义行动画的列表 + 编辑入口。
 * 编辑结果直接写回配置（custom_anims），行动画选项里按名字出现。
 */
@Composable
fun CustomAnimsDialog(onDismiss: () -> Unit) {
    val motion = rememberDialogMotion(onDismiss)
    val list = remember { CustomAnim.parse(ConfigSession.raw(CustomAnim.KEY)).toMutableStateList() }
    var editing by remember { mutableStateOf<CustomAnim?>(null) }

    fun persist() {
        ConfigSession.set(CustomAnim.KEY, CustomAnim.encode(list.toList()))
    }

    MotionDialog(motion, onDismissRequest = { motion.close() }) {
        Text("自定义动画", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "可以加多条。保存后回到「行切换动画」按名字选。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        if (list.isEmpty()) {
            Text(
                "还没有自定义动画，点「新增」开始",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(list, key = { it.id }) { anim ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(anim.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                anim.summary(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BouncyTextButton(onClick = { editing = anim }) { Text("编辑") }
                        BouncyTextButton(
                            onClick = {
                                list.remove(anim)
                                persist()
                            },
                        ) { Text("删除") }
                    }
                    RowDivider()
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BouncyTextButton(
                onClick = {
                    val anim = CustomAnim.default(CustomAnim.newId(list))
                    list.add(anim)
                    persist()
                    editing = anim
                },
            ) { Text("新增") }
            BouncyTextButton(onClick = { motion.close() }) { Text("完成") }
        }
    }

    editing?.let { anim ->
        CustomAnimEditor(
            anim = anim,
            onDismiss = { editing = null },
            onSave = { updated ->
                val index = list.indexOfFirst { it.id == updated.id }
                if (index >= 0) list[index] = updated else list.add(updated)
                persist()
                editing = null
            },
        )
    }
}

@Composable
private fun CustomAnimEditor(
    anim: CustomAnim,
    onDismiss: () -> Unit,
    onSave: (CustomAnim) -> Unit,
) {
    val motion = rememberDialogMotion(onDismiss)
    var name by remember { mutableStateOf(anim.name) }
    var dx by remember { mutableStateOf(anim.dx) }
    var dy by remember { mutableStateOf(anim.dy) }
    var scale by remember { mutableStateOf(anim.scale) }
    var alpha by remember { mutableStateOf(anim.alpha) }
    var rotation by remember { mutableStateOf(anim.rotation) }
    var ms by remember { mutableStateOf(anim.ms.toFloat()) }
    var easing by remember { mutableStateOf(anim.easing) }
    var pickEasing by remember { mutableStateOf(false) }

    MotionDialog(motion, onDismissRequest = { motion.close() }) {
        Text("编辑动画", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("名字") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
        ) {
            SliderRow(
                "左右位移", "相对自身宽度，负数往左",
                dx.roundToInt(), -100f..100f, 39, "${dx.roundToInt()}%",
            ) { dx = it.toFloat() }
            RowDivider()
            SliderRow(
                "上下位移", "相对自身高度，负数往上",
                dy.roundToInt(), -100f..100f, 39, "${dy.roundToInt()}%",
            ) { dy = it.toFloat() }
            RowDivider()
            SliderRow(
                "起始缩放", "进场时的大小，100% 为原尺寸",
                scale.roundToInt(), 40f..160f, 119, "${scale.roundToInt()}%",
            ) { scale = it.toFloat() }
            RowDivider()
            SliderRow(
                "起始透明度", "0% 从全透明淡入",
                alpha.roundToInt(), 0f..100f, 99, "${alpha.roundToInt()}%",
            ) { alpha = it.toFloat() }
            RowDivider()
            SliderRow(
                "旋转", "起始角度，负数逆时针",
                rotation.roundToInt(), -30f..30f, 59, "${rotation.roundToInt()}°",
            ) { rotation = it.toFloat() }
            RowDivider()
            SliderRow(
                "时长", "这条动画自己的时长",
                ms.roundToInt(), 80f..1200f, 55, "${ms.roundToInt()}ms",
            ) { ms = it.toFloat() }
            RowDivider()
            ValueRow(
                title = "缓动",
                subtitle = "回弹和过冲会带一点回拉",
                value = EASING_OPTIONS.firstOrNull { it.first == easing }?.second ?: easing,
                onClick = { pickEasing = true },
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BouncyTextButton(onClick = { motion.close() }) { Text("取消") }
            BouncyTextButton(
                onClick = {
                    onSave(
                        anim.copy(
                            name = name.ifBlank { "自定义 ${anim.id}" },
                            dx = dx,
                            dy = dy,
                            scale = scale,
                            alpha = alpha,
                            rotation = rotation,
                            ms = ms.roundToInt(),
                            easing = easing,
                        ),
                    )
                },
            ) { Text("保存") }
        }
    }

    if (pickEasing) {
        ChoiceDialog(
            title = "缓动",
            options = EASING_OPTIONS,
            selected = easing,
            onDismiss = { pickEasing = false },
            onSelect = { easing = it },
        )
    }
}
