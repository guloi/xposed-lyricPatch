package com.lyricpatch.pages.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.SettingsSection
import com.lyricpatch.lib.SettingsSectionsLayout
import com.lyricpatch.lib.ValueRow
import com.lyricpatch.lib.entriesLabel
import com.lyricpatch.lib.joinList
import com.lyricpatch.pages.dialog.ListEditDialog
import com.lyricpatch.ui.ConfigSession

@Composable
internal fun AppFilterSettingsPage(session: ConfigSession, contentModifier: Modifier) {
    SettingsSectionsLayout(
        sections = appFilterSettingsSections(session),
        modifier = contentModifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
    )
}

internal fun appFilterSettingsSections(session: ConfigSession): List<SettingsSection> = listOf(
    SettingsSection("应用过滤") {

                val white = session.raw(ConfKeys.APP_WHITELIST)
                val black = session.raw(ConfKeys.APP_BLACKLIST)
                var editing by remember { mutableStateOf<String?>(null) }
                    ValueRow(
                        title = "仅这些应用生效",
                        subtitle = "白名单；留空表示不限制，黑名单优先",
                        value = entriesLabel(white),
                        onClick = { editing = "white" },
                    )
                    RowDivider()
                    ValueRow(
                        title = "跳过这些应用",
                        subtitle = "黑名单；命中就跳过，优先于白名单",
                        value = entriesLabel(black),
                        onClick = { editing = "black" },
                    )
                val editingKey = when (editing) {
                    "white" -> ConfKeys.APP_WHITELIST
                    "black" -> ConfKeys.APP_BLACKLIST
                    else -> null
                }
                if (editingKey != null) {
                    ListEditDialog(
                        title = if (editing == "white") "仅这些应用生效" else "跳过这些应用",
                        initial = session.raw(editingKey),
                        placeholder = "moe.ouom.neriplayer",
                        supporting = "填应用包名（不是名称）。可以在系统设置 → 应用信息里看到，例如 moe.ouom.neriplayer。",
                        onDismiss = { editing = null },
                        onConfirm = { session.set(editingKey, joinList(it)) },
                    )
                }
            
    },
)
