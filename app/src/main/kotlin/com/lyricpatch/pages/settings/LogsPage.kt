package com.lyricpatch.pages.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.BouncyIconButton
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.PageTopBar
import com.lyricpatch.lib.SettingsCard
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.debug.AppLog
import com.lyricpatch.lib.debug.AppLogEntry
import com.lyricpatch.pages.dialog.ClearLogsDialog
import com.lyricpatch.ui.ConfigStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 运行日志：按时间从早到晚排序并编号，每条默认折叠，可单条展开、单条复制，也可以复制全部。 */
@Composable
fun LogsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val timeFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }
    // 按时间升序（从早到晚）；时间相同再按 id 升序，保证编号稳定
    val logs = AppLog.entries.sortedWith(
        compareBy<AppLogEntry>({ it.time }, { it.id }),
    )
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        AppLog.ensureLoaded(context)
        try {
            // 打开日志页时检查一次，顺便把 hook 最近缓存的日志拉过来
            ConfigStore.isActive(context)
        } catch (_: Throwable) {
            // 拉不到 hook 日志也不影响查看已有日志
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = "运行日志",
                subtitle = "App / hook 日志和崩溃",
                onBack = onBack,
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "按时间从早到晚排序，每条默认折叠，点开看全文",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (logs.isNotEmpty()) {
                    BouncyTextButton(onClick = { confirmClear = true }) { Text("清空") }
                    BouncyTextButton(
                        onClick = {
                            clipboard.setText(
                                AnnotatedString(
                                    logs.joinToString("\n\n") { entry ->
                                        entry.fullText(timeFormat.format(Date(entry.time)))
                                    },
                                ),
                            )
                            Toast.makeText(context, "已复制全部日志", Toast.LENGTH_SHORT).show()
                        },
                    ) { Text("复制全部") }
                }
            }

            if (logs.isEmpty()) {
                Text(
                    "暂无日志",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = logs,
                        key = { _, entry -> entry.id to entry.time },
                    ) { index, entry ->
                        SettingsCard(horizontalPadding = 0.dp) {
                            LogEntryRow(
                                index = index + 1,
                                entry = entry,
                                time = timeFormat.format(Date(entry.time)),
                                onCopy = { text ->
                                    clipboard.setText(AnnotatedString(text))
                                    Toast.makeText(context, "已复制这条日志", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        ClearLogsDialog(
            onDismiss = { confirmClear = false },
            onConfirm = {
                AppLog.clear()
                confirmClear = false
            },
        )
    }
}

@Composable
private fun LogEntryRow(
    index: Int,
    entry: AppLogEntry,
    time: String,
    onCopy: (String) -> Unit,
) {
    var expanded by remember(entry.id, entry.time) { mutableStateOf(false) }
    val level = levelLabel(entry.level)
    val color = when (entry.level) {
        "warn" -> MaterialTheme.colorScheme.tertiary
        "error", "crash" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        Modifier
            .fillMaxWidth()
            .bouncyClick { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "#$index",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        entry.sourceLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        level,
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        time,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                Text(
                    entry.summary(),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            BouncyIconButton(onClick = { onCopy(entry.fullText(time)) }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "复制这条日志")
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            SelectionContainer {
                Text(
                    entry.message,
                    style = MaterialTheme.typography.bodySmall
                        .copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
            }
        }
    }
}

private fun AppLogEntry.sourceLabel(): String = when (source) {
    "hook" -> "Hook"
    else -> "App"
}

private fun AppLogEntry.summary(): String {
    val first = message.lineSequence().firstOrNull { it.isNotBlank() } ?: return "（空）"
    return if (first.length > 100) first.take(100) + "…" else first
}

private fun AppLogEntry.fullText(time: String): String =
    "$time [${level.uppercase()}] ${sourceLabel()}\n$message"

private fun levelLabel(level: String): String = when (level) {
    "debug" -> "调试"
    "verbose" -> "详细"
    "warn" -> "警告"
    "error" -> "错误"
    "crash" -> "崩溃"
    else -> "信息"
}