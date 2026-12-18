package com.lyricpatch.lib

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** 动画预览的播放控制：播放/暂停、重播、循环和进度条。 */
@Composable
internal fun PlaybackBar(
    playing: Boolean,
    loop: Boolean,
    progress: Float,
    onPlayingChange: (Boolean) -> Unit,
    onProgressChange: (Float) -> Unit,
    onLoopChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BouncyTextButton(onClick = { onPlayingChange(!playing) }) {
                Text(if (playing) "暂停" else "播放")
            }
            BouncyTextButton(onClick = {
                onProgressChange(0f)
                onPlayingChange(true)
            }) { Text("重播") }
            BouncyTextButton(onClick = { onLoopChange(!loop) }) {
                Text(if (loop) "循环：开" else "循环：关")
            }
        }
        Slider(
            value = progress,
            onValueChange = onProgressChange,
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
