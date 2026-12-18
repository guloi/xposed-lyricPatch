package com.lyricpatch.pages

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.*
import com.lyricpatch.lib.debug.CrashLogger
import com.lyricpatch.ui.ConfigPack
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.CustomAnimsActivity
import com.lyricpatch.ui.CustomHighlightActivity
import com.lyricpatch.lib.custom.CustomAnim
import com.lyricpatch.lib.list.LOG_LEVELS
import com.lyricpatch.lib.list.LYRIC_BG_OPTIONS
import com.lyricpatch.lib.list.LYRIC_LINE_ANIM_OPTIONS
import com.lyricpatch.lib.list.MACHINE_MODES
import com.lyricpatch.lib.list.WORD_HIGHLIGHT_OPTIONS
import com.lyricpatch.ui.ConfigStore
import com.lyricpatch.ui.UiPrefs
import com.lyricpatch.ui.UpdateChecker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SettingsPageActions(
    val pickFont: () -> Unit,
    val importConfig: () -> Unit,
    val exportConfig: () -> Unit,
    val checkUpdate: () -> Unit,
    val reset: () -> Unit,
)

@Composable
internal fun SettingsBody(
    visibleSections: List<String>,
    session: ConfigSession,
    isModuleCategory: Boolean,
    version: String,
    currentCode: Long,
    updateText: String,
    actions: SettingsPageActions,
    contentModifier: Modifier,
) {
        val sections = mutableListOf<SettingsSection>()
                        if ("数据源" in visibleSections) {
            sections += SettingsSection("数据源") {
                val providers = session.raw(ConfKeys.PROVIDERS)
                var editing by remember { mutableStateOf(false) }
                    ValueRow(
                        title = "歌词源",
                        subtitle = "按顺序匹配，第一个返回歌词的源生效",
                        value = if (providers.isBlank()) "内置" else providers,
                        onClick = { editing = true },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "纯音乐不出词",
                        subtitle = "识别到纯音乐时直接不显示",
                        checked = session.flag(ConfKeys.HIDE_INSTRUMENTAL),
                        onCheckedChange = { session.setFlag(ConfKeys.HIDE_INSTRUMENTAL, it) },
                    )
                if (editing) {
                    ListEditDialog(
                        title = "歌词源",
                        initial = providers,
                        placeholder = "netease",
                        supporting = "内置：netease / qq / kugou / lrclib；也可以填 https:// 开头的自建源。从上往下一个一个试。",
                        onDismiss = { editing = false },
                        onConfirm = { session.set(ConfKeys.PROVIDERS, joinList(it)) },
                    )
                }
            }
            }

            if ("翻译" in visibleSections) {
            sections += SettingsSection("翻译") {
                val providers = session.raw(ConfKeys.TRANSLATION_PROVIDERS)
                val mode = session.raw(ConfKeys.MACHINE_TRANSLATION)
                var editProviders by remember { mutableStateOf(false) }
                var editMode by remember { mutableStateOf(false) }
                    SwitchRow(
                        title = "显示翻译",
                        subtitle = "关闭后不再请求翻译",
                        checked = session.flag(ConfKeys.TRANSLATION),
                        onCheckedChange = { session.setFlag(ConfKeys.TRANSLATION, it) },
                    )
                    RowDivider()
                    ValueRow(
                        title = "翻译源",
                        subtitle = "主源没译文时，按这个顺序去问",
                        value = providers,
                        onClick = { editProviders = true },
                    )
                    RowDivider()
                    ValueRow(
                        title = "机器翻译",
                        subtitle = "ROM 自带机翻的使用策略",
                        value = MACHINE_MODES.firstOrNull { it.first == mode }?.second
                            ?: MACHINE_MODES.first().second,
                        onClick = { editMode = true },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "无译文时隐藏副标题",
                        subtitle = "那一行没翻译就不占位置",
                        checked = session.flag(ConfKeys.HIDE_EMPTY_TRANSLATION),
                        onCheckedChange = { session.setFlag(ConfKeys.HIDE_EMPTY_TRANSLATION, it) },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "中文歌词不翻译",
                        subtitle = "省一次请求，也避免译文和原文一样",
                        checked = session.flag(ConfKeys.SKIP_TRANSLATION_FOR_CHINESE),
                        onCheckedChange = {
                            session.setFlag(ConfKeys.SKIP_TRANSLATION_FOR_CHINESE, it)
                        },
                    )
                    RowDivider()
                    SwitchRow(
                        title = "隐藏所有译文",
                        subtitle = "排查用；打开后第二行永远空着",
                        checked = session.flag(ConfKeys.HIDE_TRANSLATION_ALWAYS),
                        onCheckedChange = { session.setFlag(ConfKeys.HIDE_TRANSLATION_ALWAYS, it) },
                    )
                if (editProviders) {
                    ListEditDialog(
                        title = "翻译源",
                        initial = providers,
                        placeholder = "netease",
                        supporting = "内置：netease / qq；也可以填 https:// 开头的自建源。留空则只用主源自带的翻译。",
                        onDismiss = { editProviders = false },
                        onConfirm = { session.set(ConfKeys.TRANSLATION_PROVIDERS, joinList(it)) },
                    )
                }
                if (editMode) {
                    ChoiceDialog(
                        title = "机器翻译",
                        options = MACHINE_MODES,
                        selected = mode,
                        onDismiss = { editMode = false },
                        onSelect = { session.set(ConfKeys.MACHINE_TRANSLATION, it) },
                    )
                }
            }
            }

                        if ("逐字" in visibleSections) {
            sections += SettingsSection("逐字") {
                        SwitchRow(
                            title = "解析增强格式",
                            subtitle = "解析增强 LRC 与 Lyricify Syllable 格式",
                            checked = session.flag(ConfKeys.PARSE_WORD_FORMATS),
                            onCheckedChange = { session.setFlag(ConfKeys.PARSE_WORD_FORMATS, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "酷狗逐字",
                            subtitle = "缺少逐字时从酷狗获取 KRC 逐字",
                            checked = session.flag(ConfKeys.KUGOU_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.KUGOU_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "本地估算逐字",
                            subtitle = "本地按字符估算逐字时间",
                            checked = session.flag(ConfKeys.ESTIMATE_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.ESTIMATE_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "优先联网逐字",
                            subtitle = "优先使用联网逐字，响应变慢",
                            checked = session.flag(ConfKeys.PREFER_NETWORK_WORD_TIMING),
                            onCheckedChange = {
                                session.setFlag(ConfKeys.PREFER_NETWORK_WORD_TIMING, it)
                            },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "优先 TTML",
                            subtitle = "补逐字时先问支持 TTML 的 HTTP 源（音理 / ler）",
                            checked = session.flag(ConfKeys.PREFER_TTML),
                            onCheckedChange = { session.setFlag(ConfKeys.PREFER_TTML, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "按行合成逐字",
                            subtitle = "按行时间轴合成逐字，节奏可能不准",
                            checked = session.flag(ConfKeys.SYNTH_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.SYNTH_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "自动补逐字",
                            subtitle = "当前歌词缺少逐字时自动补充",
                            checked = session.flag(ConfKeys.AUTO_WORD_TIMING),
                            onCheckedChange = { session.setFlag(ConfKeys.AUTO_WORD_TIMING, it) },
                        )
                        RowDivider()
                        SliderRow(
                            title = "估算字数上限",
                            subtitle = "超过该字数不估算，0 为不限",
                            value = session.number(ConfKeys.WORD_TIMING_MAX_CHARS),
                            range = 0f..40f,
                            steps = 39,
                            display = session.number(ConfKeys.WORD_TIMING_MAX_CHARS)
                                .let { if (it <= 0) "不限" else "$it 字" },
                            onChange = { session.setNumber(ConfKeys.WORD_TIMING_MAX_CHARS, it) },
                        )
                        RowDivider()
                        val offset = session.number(ConfKeys.WORD_TIMING_OFFSET)
                        SliderRow(
                            title = "逐字偏移",
                            subtitle = "高亮比声音慢就调负数，快就调正数",
                            value = offset,
                            range = -500f..500f,
                            steps = 19,
                            display = when {
                                offset == 0 -> "±0"
                                offset > 0 -> "+${offset}ms"
                                else -> "${offset}ms"
                            },
                            onChange = {
                                session.setNumber(ConfKeys.WORD_TIMING_OFFSET, it)
                            },
                        )
            }
            }

            if ("长句滚动" in visibleSections) {
            sections += SettingsSection("长句滚动") {
                        SwitchRow(
                            title = "长句滚动",
                            subtitle = "为逐字模式补充横向滚动",
                            checked = session.flag(ConfKeys.WORD_SCROLL),
                            onCheckedChange = { session.setFlag(ConfKeys.WORD_SCROLL, it) },
                        )
                        RowDivider()
                        SwitchRow(
                            title = "跟随唱到哪",
                            subtitle = "唱到设定位置才开始移动；关闭则从行首匀速走",
                            checked = session.flag(ConfKeys.WORD_SCROLL_FOLLOW),
                            onCheckedChange = { session.setFlag(ConfKeys.WORD_SCROLL_FOLLOW, it) },
                        )
                        // 只在开启「跟随」时出现
                        AnimatedVisibility(
                            visible = session.flag(ConfKeys.WORD_SCROLL_FOLLOW),
                            enter = expandVertically(animationSpec = bouncyExpand()) +
                                fadeIn(animationSpec = bouncyExpand()),
                            exit = shrinkVertically(animationSpec = bouncyExpand()) +
                                fadeOut(animationSpec = bouncyExpand()),
                        ) {
                            Column {
                                RowDivider()
                                SliderRow(
                                    title = "开始跟随时机",
                                    subtitle = "开始跟随的时机，0 为自动",
                                    value = session.number(ConfKeys.WORD_SCROLL_START_PCT),
                                    range = 0f..90f,
                                    steps = 17,
                                    display = session.number(ConfKeys.WORD_SCROLL_START_PCT)
                                        .let { if (it <= 0) "自动" else "${it}%" },
                                    onChange = {
                                        session.setNumber(ConfKeys.WORD_SCROLL_START_PCT, it)
                                    },
                                )
                            }
                        }
                        RowDivider()
                        SliderRow(
                            title = "滚动速度",
                            subtitle = "0 为自动；其余为 px/10ms",
                            value = session.number(ConfKeys.WORD_SCROLL_SPEED),
                            range = 0f..16f,
                            steps = 15,
                            display = session.number(ConfKeys.WORD_SCROLL_SPEED)
                                .let { if (it <= 0) "自动" else "${it}px" },
                            onChange = { session.setNumber(ConfKeys.WORD_SCROLL_SPEED, it) },
                        )
                        RowDivider()
                        val delayMs = session.number(ConfKeys.WORD_SCROLL_DELAY, 500)
                        SliderRow(
                            title = "开始前停留",
                            subtitle = "开始滚动前的停留时间",
                            value = delayMs,
                            range = 0f..2000f,
                            steps = 19,
                            display = "${delayMs}ms",
                            onChange = {
                                session.setNumber(ConfKeys.WORD_SCROLL_DELAY, it)
                            },
                        )
            }
            }

            if ("字体" in visibleSections) {
                sections += SettingsSection("字体") {
                    FontSection(actions.pickFont)
                }
            }

            if ("歌词动画" in visibleSections) {
                sections += SettingsSection("歌词动画") {
                    LyricAnimSection()
                }
            }

            if ("界面动画" in visibleSections) {
                sections += SettingsSection("界面动画") {
                    UiAnimSection()
                }
            }

                        if ("应用过滤" in visibleSections) {
            sections += SettingsSection("应用过滤") {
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
            }
            }

                        if ("其他设置" in visibleSections) {
            sections += SettingsSection("其他设置") {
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
            }
            }

            if ("调试" in visibleSections) {
            sections += SettingsSection("调试") {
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
            }
            }

        SettingsSectionsLayout(
            sections = sections,
            modifier = contentModifier,
            contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
            footer = {
                Column {
                    if (isModuleCategory) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "LyricPatch v$version($currentCode)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center,
                            )
                            if (UiPrefs.updateCheck) {
                                BouncyTextButton(onClick = { actions.checkUpdate() }) {
                                    Text(actions.updateText, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            },
        )
}
