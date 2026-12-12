package com.lyricpatch.lib

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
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
    // 打开时就已经存在的行不播入场动画，之后新增的行才播
    val initialIds = remember { items.map { it.id }.toSet() }
    val listState = rememberLazyListState()
    var lastCount by remember { mutableIntStateOf(items.size) }
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }

    // 已满时新增：滚到底部让新行露出来。用 animateScrollBy + 同一个弹簧，
    // 不用 animateScrollToItem —— 后者遇到还没测量到的行会直接跳，看起来就是“闪一下”。
    LaunchedEffect(items.size) {
        val added = items.size > lastCount
        lastCount = items.size
        if (!added || items.size <= MaxVisibleRows) return@LaunchedEffect
        withFrameNanos { }   // 等新行完成一次布局，拿到新的 content 高度
        val viewport = listState.layoutInfo.viewportEndOffset.toFloat()
        val current = listState.firstVisibleItemIndex * rowPx +
            listState.firstVisibleItemScrollOffset
        val bottom = (items.size * rowPx - viewport).coerceAtLeast(0f)
        val distance = bottom - current
        if (distance > 0.5f) listState.animateScrollBy(distance, bouncy())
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
                            animateEnter = item.id !in initialIds,
                            listState = listState,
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
    animateEnter: Boolean,
    listState: LazyListState,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 新增的行等真正滚进视口再播入场：满行时它在视口外，
    // 交给 animateItem 淡入会白白播完，滚出来时已经是不透明的，看着像没动画
    val visible by remember(item.id) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.any { it.key == item.id }
        }
    }
    val appear = remember(item.id) { Animatable(if (animateEnter) 0f else 1f) }
    LaunchedEffect(visible, animateEnter) {
        if (animateEnter && visible) appear.animateTo(1f, bouncyExpand())
    }
    Row(
        modifier = modifier.fillMaxWidth().height(RowHeight).graphicsLayer {
            alpha = appear.value.coerceIn(0f, 1f)
            translationY = (1f - appear.value) * 12.dp.toPx()
        },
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
