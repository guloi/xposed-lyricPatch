package com.lyricpatch.lib

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 一行编辑项，带稳定 id，列表增删由 animateItem 官方动画处理 */
private class EditRow(id: Long, text: String) {
    val id: Long = id
    var text by mutableStateOf(text)
}

private var rowIdSeed = 0L

private fun newRowId(): Long = ++rowIdSeed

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
        mutableStateListOf<EditRow>().apply {
            addAll(splitList(initial).map { EditRow(newRowId(), it) })
            if (isEmpty()) add(EditRow(newRowId(), ""))
        }
    }
    val listState = rememberLazyListState()

    // 新增后滚到最后一行
    LaunchedEffect(items.size) {
        if (items.isNotEmpty()) {
            withFrameNanos { }
            listState.animateScrollToItem(items.lastIndex)
        }
    }

    val motion = rememberDialogMotion(onDismiss)
    AlertDialog(
        onDismissRequest = { motion.close() },
        modifier = motion.modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.animateContentSize(animationSpec = bouncy())) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .animateItem(placementSpec = bouncy())
                                .padding(vertical = 3.dp),
                        ) {
                            OutlinedTextField(
                                value = item.text,
                                onValueChange = { item.text = it },
                                modifier = Modifier.weight(1f).touchDebug(),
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
                            Spacer(Modifier.width(10.dp))
                            BouncyIconButton(
                                onClick = { items.remove(item) },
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

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BouncyTextButton(onClick = { items.add(EditRow(newRowId(), "")) }) {
                        Text("添加一行")
                    }

                    Text(
                        "${items.count { it.text.isNotBlank() }} 项",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            BouncyTextButton(
                onClick = {
                    motion.close {
                        onConfirm(items.map { it.text.trim() }.filter { it.isNotEmpty() })
                    }
                },
            ) { Text("确定") }
        },
        dismissButton = { BouncyTextButton(onClick = { motion.close() }) { Text("取消") } },
    )
}
