package com.lyricpatch.lib

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 内部类，用来保存输入内容以及当前行的可见状态
private class EditItem(text: String) {
    var text by mutableStateOf(text)
    var visible by mutableStateOf(true)
}

@Composable
fun ListEditDialog(
    title: String,
    initial: String,
    placeholder: String,
    supporting: String,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val items = remember {
        mutableStateListOf<EditItem>().apply {
            addAll(splitList(initial).map { EditItem(it) })
            if (isEmpty()) add(EditItem(""))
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
            
            // 监听可见项的数量，如果增加则自动滚到底部
            val visibleCount = items.count { it.visible }
            LaunchedEffect(visibleCount) {
                withFrameNanos { }
                if (scrollState.maxValue > 0) {
                    scrollState.animateScrollTo(scrollState.maxValue)
                }
            }

            Column {
                Column(
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(scrollState),
                ) {
                    items.forEach { item ->
                        AnimatedVisibility(
                            visible = item.visible,
                            enter = fadeIn(tween(140)) + expandVertically(tween(160)),
                            exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = item.text,
                                    onValueChange = { item.text = it },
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
                                    onClick = {
                                        // 1. 先触发退出动画
                                        item.visible = false
                                        // 2. 等动画播完（160ms）后，真正从列表中移除
                                        scope.launch {
                                            delay(160)
                                            items.remove(item)
                                            if (items.isEmpty()) {
                                                items.add(EditItem(""))
                                            }
                                        }
                                    },
                                    // 注意：计数时要排除正在消失的行
                                    enabled = items.count { it.visible } > 1,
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
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BouncyTextButton(onClick = { items.add(EditItem("")) }) { Text("添加一行") }
                    Text(
                        // 计数时只统计可见且内容不为空的项
                        "${items.count { it.visible && it.text.isNotBlank() }} 项",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        },
        confirmButton = {
            BouncyTextButton(
                onClick = {
                    motion.close {
                        // 提交时只提取可见的项
                        onConfirm(items.filter { it.visible }.map { it.text.trim() }.filter { it.isNotEmpty() })
                    }
                },
            ) { Text("确定") }
        },
        dismissButton = { BouncyTextButton(onClick = { motion.close() }) { Text("取消") } },
    )
}