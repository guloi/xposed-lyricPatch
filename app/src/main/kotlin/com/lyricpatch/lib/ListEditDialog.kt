package com.lyricpatch.lib

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 一行一个的列表编辑器。
 * 用于歌词源 / 翻译源 / 白名单 / 黑名单这类“多条同构文本”，
 * 比一个多行文本框好改、也不会因为逗号拼错而整项失效。
 */
@Composable
fun ListEditDialog(
    title: String,
    initial: String,
    placeholder: String,
    supporting: String,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val items = remember {
        mutableStateListOf<String>().apply {
            addAll(splitList(initial))
            if (isEmpty()) add("")
        }
    }

    val motion = rememberDialogMotion(onDismiss)
    AlertDialog(
        onDismissRequest = { motion.close() },
        modifier = motion.modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            val scrollState = rememberScrollState()
            var lastCount by remember { mutableStateOf(items.size) }
            // 新增一行后滚到底，避免受对话框高度限制停在半路
            LaunchedEffect(items.size) {
                if (items.size > lastCount) {
                    withFrameNanos { }
                    scrollState.animateScrollTo(scrollState.maxValue)
                }
                lastCount = items.size
            }
            // 高度直接跟着行数走；新增行自己淡入展开，不整体动画高度（会和对话框裁剪打架）
            Column {
                Column(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(scrollState),
                ) {
                    items.forEachIndexed { index, value ->
                        RowEnter {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = value,
                                onValueChange = { items[index] = it },
                                modifier = Modifier.weight(1f).touchDebug()
                                    .padding(vertical = 3.dp),
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                placeholder = {
                                    Text(
                                        placeholder,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                            BouncyIconButton(
                                onClick = { items.removeAt(index) },
                                enabled = items.size > 1,
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "删除这一行",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BouncyTextButton(onClick = { items.add("") }) { Text("添加一行") }
                    Text(
                        "${items.count { it.isNotBlank() }} 项",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            BouncyTextButton(
                onClick = {
                    motion.close {
                        onConfirm(items.map { it.trim() }.filter { it.isNotEmpty() })
                    }
                },
            ) { Text("确定") }
        },
        dismissButton = { BouncyTextButton(onClick = { motion.close() }) { Text("取消") } },
    )
}

/** 新增一行时淡入并向下撑开，避免整段高度突然跳 */
@Composable
private fun RowEnter(content: @Composable () -> Unit) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(tween(140)) + expandVertically(tween(160)),
    ) {
        content()
    }
}
