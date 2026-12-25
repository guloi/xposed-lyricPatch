package com.lyricpatch.pages.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lyricpatch.BuildConfig
import com.lyricpatch.lib.ActionRow
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.InfoRow
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsSection
import com.lyricpatch.lib.SettingsSectionsLayout
import com.lyricpatch.lib.SliderRow
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.touchDebug
import com.lyricpatch.lib.list.LOG_LEVELS
import com.lyricpatch.pages.dialog.ChoiceDialog
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.UiPrefs

@Composable
internal fun ModuleSettingsPage(
    session: ConfigSession,
    actions: SettingsPageActions,
    version: String,
    currentCode: Long,
    updateText: String,
    contentModifier: Modifier,
) {
    SettingsSectionsLayout(
        sections = moduleSettingsSections(session, actions),
        modifier = contentModifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "LyricPatch v$version($currentCode)" + if (BuildConfig.CI_BUILD) " ci" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center,
                )
                if (UiPrefs.updateCheck) {
                    BouncyTextButton(onClick = { actions.checkUpdate() }) {
                        Text(updateText, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
    )
}

internal fun moduleSettingsSections(
    session: ConfigSession,
    actions: SettingsPageActions,
): List<SettingsSection> = listOf(
    SettingsSection("其他设置") {

                    SwitchRow(
                        title = "检测更新",
                        subtitle = "在模块页底部显示「检查更新」",
                        checked = UiPrefs.updateCheck,
                        onCheckedChange = { UiPrefs.updateUpdateCheck(it) },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "检测 CI 构建",
                        subtitle = "把每次 push 的 ci 构建也算作更新",
                        checked = UiPrefs.updateCheckCi,
                        onCheckedChange = { UiPrefs.updateUpdateCheckCi(it) },
                    )
                    RowDivider()
                    ActionRow(
                        title = "导入配置",
                        subtitle = "从 zip / JSON 恢复，包含外观设置",
                        icon = Icons.Outlined.FileUpload,
                        onClick = { actions.importConfig() },
                    )
                    RowDivider()
                    ActionRow(
                        title = "导出配置",
                        subtitle = "配置 + 外观，存成 zip",
                        icon = Icons.Outlined.FileDownload,
                        onClick = { actions.exportConfig() },
                    )
                    RowDivider()
                    InfoRow(title = "配置文件", value = session.configPath)
                    RowDivider()
                    ActionRow(
                        title = "恢复默认设置",
                        subtitle = "配置和界面偏好都会重置",
                        icon = Icons.Outlined.SettingsBackupRestore,
                        danger = true,
                        onClick = { actions.reset() },
                    )
            
    },
    SettingsSection("调试") {

                ActionRow(
                    title = "运行日志",
                    subtitle = "App / hook 日志和崩溃；每条可展开、复制",
                    icon = Icons.Outlined.BugReport,
                    onClick = { actions.showLogs() },
                )
                RowDivider()
                // 没写过 log_level 的老配置：按 debug_log 推一个当前值显示
                val currentLevel = session.raw(ConfKeys.LOG_LEVEL).ifBlank {
                    if (session.flag(ConfKeys.DEBUG_LOG)) "debug" else "info"
                }
                var picking by remember { mutableStateOf(false) }
                    ValueRow(
                        title = "日志级别",
                        subtitle = "info 只看关键事件；debug 含取词细节",
                        value = LOG_LEVELS.firstOrNull { it.first == currentLevel }?.second
                            ?: currentLevel,
                        onClick = { picking = true },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "显示可触摸区域",
                        subtitle = "调试用：把所有可点区域描一圈线",
                        checked = UiPrefs.touchDebug,
                        onCheckedChange = { UiPrefs.updateTouchDebug(it) },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "崩溃保护",
                        subtitle = "SystemUI 崩溃时记录日志、关掉总开关并发通知",
                        checked = session.flag(ConfKeys.CRASH_GUARD),
                        onCheckedChange = { session.setFlag(ConfKeys.CRASH_GUARD, it) },
                    )
                    RowDivider()
                    SliderRow(
                        title = "缓动幅度",
                        subtitle = "调试用：所有动画的回弹强度，0 为关闭",
                        value = UiPrefs.bouncePercent,
                        range = 0f..30f,
                        steps = 29,
                        display = if (UiPrefs.bouncePercent <= 0) "关闭"
                        else "${UiPrefs.bouncePercent}%",
                        onChange = { UiPrefs.updateBounce(it) },
                    )
                    RowDivider()
                    InfoRow(
                        title = "SystemUI 侧",
                        value = when (session.active) {
                            true -> "已连接 · v${session.hookVersion.ifBlank { "?" }}"
                            false -> "未响应，检查 LSPosed 作用域"
                            null -> "检测中…"
                        },
                    )
                if (picking) {
                    ChoiceDialog(
                        title = "日志级别",
                        options = LOG_LEVELS,
                        selected = currentLevel,
                        onDismiss = { picking = false },
                        onSelect = { session.set(ConfKeys.LOG_LEVEL, it) },
                    )
                }
            
    },
)
