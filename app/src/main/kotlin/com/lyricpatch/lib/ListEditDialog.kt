package com.lyricpatch.lib

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 一行编辑项，带稳定 id，列表增删交给 LazyColumn 的官方 animateItem */
private class EditRow(id: Long, text: String) {
    val id: Long = id
    var text by mutableStateOf(text)
}

private var rowIdSeed = 0L

private fun newRowId(): Long = ++rowIdSeed

/** 行高固定，列表总高才能用 animateDpAsState 平滑地弹开 / 收起 */
private val RowHeight = 64.dp

/** 超过这个行数列表内部滚动，弹窗不再继续变高 */
private const val MaxVisibleRows = 4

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
    var lastCount by remember { mutableIntStateOf(items.size) }

    // 只有新增才滚到最后一行；删除时别把列表拽走
    LaunchedEffect(items.size) {
        val added = items.size > lastCount
        lastCount = items.size
        if (added && items.size > MaxVisibleRows) {
            withFrameNanos { }
            listState.animateScrollToItem(items.lastIndex)
        }
    }

    // 列表高度跟着行数走，弹簧展开 / 收起，整个弹窗跟着变高变矮
    val listHeight by animateDpAsState(
        targetValue = RowHeight * items.size.coerceAtMost(MaxVisibleRows),
        animationSpec = bouncy(),
        label = "list-height",
    )

    val motion = rememberDialogMotion(onDismiss)
    AlertDialog(
        onDismissRequest = { motion.close() },
        modifier = motion.modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().height(listHeight),
                ) {
                    items(
                        items = items,
                        key = { it.id },
                        contentType = { "row" },
                    ) { item ->
                        EditableRow(
                            item = item,
                            placeholder = placeholder,
                            canDelete = items.size > 1,
                            onDelete = { items.remove(item) },
                            // 行本身的出现 / 消失 / 换位都走官方 animateItem，
                            // 缓动统一用带幅度的弹簧
                            modifier = Modifier.animateItem(
                                fadeInSpec = bouncy(),
                                placementSpec = bouncy(),
                                fadeOutSpec = bouncy(),
                            ),
                        )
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

/** 单行：输入框 + 删除按钮，高度固定，方便列表总高做弹簧动画 */
@Composable
private fun EditableRow(
    item: EditRow,
    placeholder: String,
    canDelete: Boolean,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(RowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = item.text,
            onValueChange = { item.text = it },
            modifier = Modifier.weight(1f).touchDebug(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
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
            onClick = onDelete,
            enabled = canDelete,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "删除这一行",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
