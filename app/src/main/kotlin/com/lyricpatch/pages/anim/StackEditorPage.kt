package com.lyricpatch.pages.anim

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.PageAction
import com.lyricpatch.lib.PageActionRow
import com.lyricpatch.lib.PlaybackBar
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsCard
import com.lyricpatch.lib.StaggeredReveal
import com.lyricpatch.lib.bouncyTextField
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.custom.CustomAnim
import kotlin.math.max

/**
 * 叠加编辑 + 总体预览：勾选多条，看它们一起播放的效果；每条都能就地编辑。
 */
@Composable
fun StackEditorPage(
    anims: List<CustomAnim>,
    selected: List<Int>,
    onToggle: (Int, Boolean) -> Unit,
    onEdit: (CustomAnim) -> Unit,
    onBack: () -> Unit,
    onApply: () -> Unit,
) {
    val layers = selected.mapNotNull { id -> anims.firstOrNull { it.id == id } }
    var playing by remember { mutableStateOf(true) }
    var loop by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(1f) }
    var previewText by remember { mutableStateOf("这是一句预览歌词") }

    val total = max(100, layers.maxOfOrNull { it.ms + it.delay } ?: 300)

    LaunchedEffect(playing, total, loop, selected) {
        if (!playing) return@LaunchedEffect
        while (true) {
            progress = 0f
            val startAt = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val t = ((now - startAt) / 1_000_000f) / total
                progress = t.coerceIn(0f, 1f)
                if (t >= 1f) break
            }
            if (!loop) {
                playing = false
                break
            }
            kotlinx.coroutines.delay(320)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(4.dp))
            Text(
                "勾选多条一起播：每条按自己的延迟 + 时长播放，位移 / 旋转相加，缩放 / 透明度相乘，总时长取最晚结束的一层。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            CompoundPreview(
                text = previewText,
                layers = layers,
                progress = progress,
            )
            PlaybackBar(
                playing = playing,
                loop = loop,
                progress = progress,
                onPlayingChange = { playing = it },
                onProgressChange = {
                    playing = false
                    progress = it
                },
                onLoopChange = { loop = it },
            )
        }
        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = previewText,
            onValueChange = { previewText = it },
            label = { Text("预览文字") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).bouncyTextField(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        Spacer(Modifier.height(8.dp))

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SettingsCard(horizontalPadding = 0.dp) {
                if (anims.isEmpty()) {
                    Text(
                        "还没有自定义动画，先回列表添加一条",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                    )
                } else {
                    anims.forEachIndexed { index, anim ->
                        StaggeredReveal(index) {
                            Column {
                                if (index > 0) RowDivider()
                                Row(
                                    Modifier.fillMaxWidth().padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.weight(1f)) {
                                        SwitchRow(
                                            title = anim.name,
                                            subtitle = anim.summary(),
                                            checked = anim.id in selected,
                                            onCheckedChange = { on -> onToggle(anim.id, on) },
                                        )
                                    }
                                    BouncyTextButton(onClick = { onEdit(anim) }) { Text("编辑") }
                                }
                            }
                        }
                    }
                }
            }
            if (layers.isEmpty()) {
                Text(
                    "至少勾一条才有预览",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        PageActionRow(
            actions = listOf(
                PageAction("返回", onClick = onBack),
                PageAction("用这组叠加", onClick = onApply, enabled = layers.isNotEmpty()),
            ),
        )
    }
}
