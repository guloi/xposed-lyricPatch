package com.lyricpatch.pages.dialog

import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.rememberDialogMotion
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.rememberDialogMotion

/**
 * 叠加自定义动画：勾选多条，按勾选顺序同时播放。
 * 位移、旋转相加，缩放、透明度相乘，总时长取最晚结束的一层。
 */
@Composable
fun StackAnimDialog(
    anims: List<CustomAnim>,
    selected: List<Int>,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
) {
    val motion = rememberDialogMotion(onDismiss)
    val checked = remember { selected.toMutableStateList() }
    MotionDialog(motion, onDismissRequest = { motion.close() }) {
        Text("叠加动画", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "勾选多条同时播放：每条按自己的延迟 + 时长播放；位移、旋转相加，缩放、透明度相乘，总时长取最晚结束的一层。只勾一条就是普通单选。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
            items(anims, key = { it.id }) { anim ->
                SwitchRow(
                    title = anim.name,
                    subtitle = anim.summary(),
                    checked = anim.id in checked,
                    onCheckedChange = { on ->
                        if (on) {
                            if (anim.id !in checked) checked.add(anim.id)
                        } else {
                            checked.remove(anim.id)
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            BouncyTextButton(onClick = { motion.close() }) { Text("取消") }
            Spacer(Modifier.width(8.dp))
            BouncyTextButton(onClick = { motion.close { onConfirm(checked.toList()) } }) { Text("确定") }
        }
    }
}
