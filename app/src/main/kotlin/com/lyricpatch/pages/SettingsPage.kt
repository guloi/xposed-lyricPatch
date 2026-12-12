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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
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

/**
 * 模块设置界面。
 *
 * 视觉上沿用 Material 3 Expressive（超圆角容器、大标题、分级色调、spring 手感），
 * 数据面统一走 [ConfigSession]：每个控件一旦被操作就写入 JSON，
 * 不再有“保存”按钮，也没有“是否未保存”的状态。
 */
@Composable
fun SettingsPage(category: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val catalog = settingsCategory(category)
    val session = remember { ConfigSession.also { it.attach(context) } }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showReset by remember { mutableStateOf(false) }
    // 更新检测：只查 GitHub latest，不自动下载；查到后弹窗确认
    var updateText by remember { mutableStateOf("点击检查最新版本") }
    var updateFound by remember { mutableStateOf<UpdateChecker.Release?>(null) }

    // 正常从 MainPage 进来时已经加载过；直接启动详情页时兜底读一次
    LaunchedEffect(Unit) {
        if (!session.loaded) session.load()
    }

    // 每 10 秒探一次：在 LSPosed 里刚启用、或重启过 SystemUI，界面会自动变过来
    LaunchedEffect(Unit) {
        while (true) {
            session.refreshStatus()
            delay(10_000L)
        }
    }

    LaunchedEffect(session.notice) {
        val text = session.notice ?: return@LaunchedEffect
        session.consumeNotice()
        snackbar.showSnackbar(text)
    }

    var lastError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(session.error) {
        val error = session.error
        if (error != null && error != lastError) {
            lastError = error
            snackbar.showSnackbar("保存失败：$error")
        }
    }

    val visibleSections = catalog.sections

    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }
    val currentCode = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        }.getOrNull() ?: 0L
    }

    // 导出到用户选择的位置（SAF），不需要存储权限
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val conf = ConfigStore.serialize(ConfigSession.values.toMap())
                val ui = UiPrefs.toJson().toString(2)
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ConfigPack.write(out, conf, ui)
                        } ?: error("无法创建文件")
                    }.isSuccess
                }
                snackbar.showSnackbar(if (ok) "已导出配置（含外观）" else "导出失败：无法写入所选文件")
            }
        }
    }

    fun launchExport() {
        val stamp = DateFormat.format("yyyyMMdd-HHmm", System.currentTimeMillis())
        exportLauncher.launch("lyricpatch-$stamp.zip")
    }

    // 选字体：复制到应用私有目录，SystemUI 侧通过 ConfigProvider 拿一份缓存
    val fontLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val info = withContext(Dispatchers.IO) {
                runCatching {
                    val name = context.contentResolver
                        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?: "自定义字体"
                    val file = File(context.filesDir, ConfigStore.FONT_FILE)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { out -> input.copyTo(out) }
                    } ?: error("读不到字体文件")
                    if (file.length() <= 0L) error("字体文件是空的")
                    name to "${file.length()}#${file.lastModified()}"
                }
            }
            val pair = info.getOrNull()
            if (pair == null) {
                snackbar.showSnackbar(
                    "字体导入失败：" + (info.exceptionOrNull()?.message ?: "读不到文件"),
                )
                return@launch
            }
            session.set(ConfKeys.FONT_NAME, pair.first)
            session.set(ConfKeys.FONT_STAMP, pair.second)
            session.setFlag(ConfKeys.CUSTOM_FONT, true)
            snackbar.showSnackbar("已应用字体：${pair.first}")
        }
    }

    // 导入：支持新版 zip（配置 + 外观）与旧的纯 JSON
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                snackbar.showSnackbar("导入失败：读不到文件")
                return@launch
            }

            val pack = if (ConfigPack.isZip(bytes)) {
                withContext(Dispatchers.IO) {
                    ConfigPack.read(java.io.ByteArrayInputStream(bytes))
                }
            } else {
                emptyMap()
            }

            val confText = pack[ConfigPack.CONF_ENTRY] ?: bytes.toString(Charsets.UTF_8)
            val imported = ConfigStore.parseImported(confText)
            if (imported == null) {
                snackbar.showSnackbar("导入失败：不是有效的配置文件")
                return@launch
            }
            session.replaceAll(imported)

            val uiText = pack[ConfigPack.UI_ENTRY]
            val uiApplied = uiText != null && runCatching {
                UiPrefs.fromJson(org.json.JSONObject(uiText))
            }.isSuccess

            snackbar.showSnackbar(
                if (uiApplied) "已导入 ${imported.size} 项配置和外观设置"
                else "已导入 ${imported.size} 项配置",
            )
        }
    }

    fun launchImport() {
        importLauncher.launch(arrayOf("application/zip", "application/json", "text/plain", "*/*"))
    }

    fun checkUpdate() {
        updateText = "检查中…"
        scope.launch {
            // 安装时间用来判断 ci 有没有比当前这份 APK 更新的构建
            val info = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }.getOrNull()
            val installedAt = info?.lastUpdateTime ?: 0L
            val currentCode = info?.longVersionCode ?: 0L
            val release = UpdateChecker.check(
                version, currentCode, installedAt, UiPrefs.updateCheckCi,
            )
            if (release == null) {
                updateText = "已是最新版本"
            } else {
                updateFound = release
                updateText = if (release.isCi) {
                    "发现新的 ci 构建，点击查看"
                } else {
                    "发现 ${release.tag}，点击查看"
                }
            }
        }
    }

    if (showReset) {
        val resetMotion = rememberDialogMotion { showReset = false }
        AlertDialog(
            onDismissRequest = { resetMotion.close() },
            modifier = resetMotion.modifier,
            icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
            title = {
                DialogWindowSync(resetMotion)
                Text("恢复默认设置？")
            },
            text = {
                Text(
                    "歌词配置会写回默认 JSON，取色、底栏和动画也恢复默认。不能撤销。",
                )
            },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        resetMotion.close {
                            session.reset()
                            UiPrefs.reset(context)
                            scope.launch { snackbar.showSnackbar("已恢复默认设置") }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("恢复默认") }
            },
            dismissButton = {
                BouncyTextButton(onClick = { resetMotion.close() }) { Text("取消") }
            },
        )
    }

    updateFound?.let { release ->
        val updateMotion = rememberDialogMotion { updateFound = null }
        AlertDialog(
            onDismissRequest = { updateMotion.close() },
            modifier = updateMotion.modifier,
            icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
            title = {
                DialogWindowSync(updateMotion)
                Text(if (release.isCi) "发现新的 CI 构建" else "发现新版本 ${release.tag}")
            },
            text = { Text("当前是 v$version。要去 GitHub 查看并下载吗？") },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        updateMotion.close {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)),
                                )
                            }
                        }
                    },
                ) { Text("去查看") }
            },
            dismissButton = {
                BouncyTextButton(onClick = { updateMotion.close() }) { Text("稍后") }
            },
        )
    }

    // 上次崩过的话，把堆栈弹出来（崩溃时进程已死，只能下次显示）
    val clipboard = LocalClipboardManager.current
    var crashText by remember { mutableStateOf(CrashLogger.take(context)) }
    if (crashText != null) {
        val crashMotion = rememberDialogMotion { crashText = null }
        AlertDialog(
            onDismissRequest = { crashMotion.close() },
            modifier = crashMotion.modifier,
            confirmButton = {
                BouncyTextButton(onClick = { crashMotion.close() }) { Text("知道了") }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        crashMotion.close {
                            clipboard.setText(AnnotatedString(crashText.orEmpty()))
                        }
                    },
                ) { Text("复制") }
            },
            title = {
                DialogWindowSync(crashMotion)
                Text("上次运行崩溃")
            },
            text = {
                Text(
                    crashText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall
                        .copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            PageTopBar(
                title = catalog.title,
                subtitle = saveLabel(session.saving, session.savedAt, session.error),
                isError = session.error != null,
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) },
    ) { inner ->
        if (!session.loaded) {
            Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val grid = UiPrefs.gridLayout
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
                            compact = grid,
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
                            compact = grid,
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
                                    compact = grid,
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
                            compact = grid,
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
                            compact = grid,
                            onChange = {
                                session.setNumber(ConfKeys.WORD_SCROLL_DELAY, it)
                            },
                        )
            }
            }

            if ("字体" in visibleSections) {
                sections += SettingsSection("字体") {
                    FontSection(grid) { fontLauncher.launch(arrayOf("*/*")) }
                }
            }

            if ("歌词动画" in visibleSections) {
                sections += SettingsSection("歌词动画") {
                    LyricAnimSection(grid)
                }
            }

            if ("界面动画" in visibleSections) {
                sections += SettingsSection("界面动画") {
                    UiAnimSection(grid)
                }
            }

                        if ("应用过滤" in visibleSections) {
            sections += SettingsSection("应用过滤") {
                val white = session.raw(ConfKeys.APP_WHITELIST)
                val black = session.raw(ConfKeys.APP_BLACKLIST)
                var editing by remember { mutableStateOf<String?>(null) }
                    ValueRow(
                        title = "仅这些应用生效",
                        subtitle = "白名单；填了就不看黑名单",
                        value = entriesLabel(white),
                        enabled = !(black.isNotBlank() && white.isBlank()),
                        onClick = { editing = "white" },
                    )
                    RowDivider()
                    ValueRow(
                        title = "跳过这些应用",
                        subtitle = "黑名单；白名单非空时无效",
                        value = entriesLabel(black),
                        enabled = !(white.isNotBlank() && black.isBlank()),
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
                        icon = Icons.Filled.Refresh,
                        onClick = { launchImport() },
                    )
                    RowDivider()
                    ActionRow(
                        title = "导出配置",
                        subtitle = "配置 + 外观，存成 zip",
                        icon = Icons.Filled.Share,
                        onClick = { launchExport() },
                    )
                    RowDivider()
                    InfoRow(title = "配置文件", value = session.configPath)
                    RowDivider()
                    ActionRow(
                        title = "恢复默认设置",
                        subtitle = "配置和界面偏好都会重置",
                        icon = Icons.Filled.Warning,
                        danger = true,
                        onClick = { showReset = true },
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
                        compact = grid,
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
            grid = grid,
            fill = UiPrefs.gridFill,
            sections = sections,
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = when {
                grid -> PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp)
                else -> PaddingValues(top = 6.dp, bottom = 28.dp)
            },
            footer = {
                Column {
                    if (catalog.title == "模块") {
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
                                BouncyTextButton(onClick = { checkUpdate() }) {
                                    Text(updateText, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}



private fun saveLabel(saving: Boolean, savedAt: Long, error: String?): String = when {
    error != null -> "保存失败：$error"
    saving -> "正在保存…"
    savedAt > 0 -> "已自动保存 · " + DateFormat.format("HH:mm:ss", savedAt)
    else -> ""
}


@Composable
private fun FontSection(grid: Boolean, pickFont: () -> Unit) {
    SwitchRow(
        title = "自定义字体",
        subtitle = "用选中的字体显示状态栏歌词",
        checked = ConfigSession.flag(ConfKeys.CUSTOM_FONT),
        onCheckedChange = { ConfigSession.setFlag(ConfKeys.CUSTOM_FONT, it) },
    )
    RowDivider()
    ValueRow(
        title = "字体文件",
        subtitle = "ttf / otf / ttc，选中后复制一份",
        value = ConfigSession.raw(ConfKeys.FONT_NAME).ifBlank { "未选择" },
        onClick = pickFont,
    )
    RowDivider()
    val weight = ConfigSession.number(ConfKeys.FONT_WEIGHT, 400).coerceIn(100, 900)
    SliderRow(
        title = "字重",
        subtitle = "100–900，400 常规，700 粗体",
        value = weight,
        range = 100f..900f,
        steps = 7,
        display = "$weight",
        compact = grid,
        onChange = { ConfigSession.setNumber(ConfKeys.FONT_WEIGHT, it) },
    )
    RowDivider()
    ActionRow(
        title = "恢复默认字体",
        subtitle = "关闭自定义字体并清掉字体记录",
        icon = Icons.Filled.Refresh,
        onClick = {
            ConfigSession.setFlag(ConfKeys.CUSTOM_FONT, false)
            ConfigSession.set(ConfKeys.FONT_NAME, "")
            ConfigSession.set(ConfKeys.FONT_STAMP, "")
        },
    )
}

@Composable
private fun LyricAnimSection(grid: Boolean) {
    var pickLine by remember { mutableStateOf(false) }
    var pickHighlight by remember { mutableStateOf(false) }
    var customOpen by remember { mutableStateOf(false) }
    var stackOpen by remember { mutableStateOf(false) }
    var pickColor1 by remember { mutableStateOf(false) }
    var pickColor2 by remember { mutableStateOf(false) }
    var pickBg by remember { mutableStateOf(false) }
    var pickBg1 by remember { mutableStateOf(false) }
    var pickBg2 by remember { mutableStateOf(false) }
    val customAnims = CustomAnim.parse(ConfigSession.raw(CustomAnim.KEY))
    val lineOptions = LYRIC_LINE_ANIM_OPTIONS +
        customAnims.map { "custom:${it.id}" to "自定义·${it.name}" }
    val lineAnim = ConfigSession.raw(ConfKeys.LYRIC_LINE_ANIM).ifBlank { "fade" }
    val stackedIds = if (lineAnim.startsWith("custom:")) {
        lineAnim.removePrefix("custom:").split(",").mapNotNull { it.trim().toIntOrNull() }
    } else {
        emptyList()
    }
    val stacked = stackedIds.size > 1
    ValueRow(
        title = "行切换动画",
        subtitle = "换行时的进出场效果",
        value = when {
            stacked -> "叠加·${stackedIds.size} 条"
            else -> lineOptions.firstOrNull { it.first == lineAnim }?.second ?: "淡入"
        },
        onClick = { pickLine = true },
    )
    RowDivider()
    ValueRow(
        title = "自定义动画",
        subtitle = if (customAnims.isEmpty()) "可以自己调位移、缩放、透明度、旋转" else "${customAnims.size} 条自定义动画",
        value = "编辑",
        onClick = { customOpen = true },
    )
    RowDivider()
    ValueRow(
        title = "叠加自定义动画",
        subtitle = "多条同时播放：位移、旋转相加，缩放、透明度相乘",
        value = if (stacked) "${stackedIds.size} 条叠加" else "未叠加",
        onClick = { stackOpen = true },
    )
    RowDivider()
    val animMs = ConfigSession.number(ConfKeys.LYRIC_ANIM_MS, 260).coerceIn(120, 600)
    SliderRow(
        title = "切换时长",
        subtitle = "每次换行动画的时长",
        value = animMs,
        range = 120f..600f,
        steps = 23,
        display = "${animMs}ms",
        compact = grid,
        onChange = { ConfigSession.setNumber(ConfKeys.LYRIC_ANIM_MS, it) },
    )
    RowDivider()
    SwitchRow(
        title = "整句弹入",
        subtitle = "换行时整句带一点缩放",
        checked = ConfigSession.flag(ConfKeys.LYRIC_APPEAR),
        onCheckedChange = { ConfigSession.setFlag(ConfKeys.LYRIC_APPEAR, it) },
    )
    RowDivider()
    val highlight = ConfigSession.raw(ConfKeys.WORD_HIGHLIGHT).ifBlank { "off" }
    ValueRow(
        title = "逐字高亮",
        subtitle = "已唱部分染成渐变；非逐字整句染色",
        value = WORD_HIGHLIGHT_OPTIONS.firstOrNull { it.first == highlight }?.second ?: "关闭",
        onClick = { pickHighlight = true },
    )
    BouncyVisibility(visible = highlight != "off") {
        Column {
        val color1 = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_1).ifBlank { "#8A6CFF" }
        val color2 = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_2).ifBlank { "#E9A8FF" }
        RowDivider()
        ValueRow(
            title = "高亮颜色 1",
            subtitle = "渐变起点（已唱部分）",
            value = color1,
            onClick = { pickColor1 = true },
        )
        RowDivider()
        ValueRow(
            title = "高亮颜色 2",
            subtitle = "渐变终点",
            value = color2,
            onClick = { pickColor2 = true },
        )
        if (highlight == "pulse") {
            RowDivider()
            val pulse = ConfigSession.number(ConfKeys.HIGHLIGHT_PULSE, 22).coerceIn(0, 60)
            SliderRow(
                title = "弹动幅度",
                subtitle = "已唱部分明暗起伏的幅度",
                value = pulse,
                range = 0f..60f,
                steps = 11,
                display = if (pulse == 0) "关闭" else "${pulse}%",
                compact = grid,
                onChange = { ConfigSession.setNumber(ConfKeys.HIGHLIGHT_PULSE, it) },
            )
        }
        }
    }
    RowDivider()
    val bgMode = ConfigSession.raw(ConfKeys.LYRIC_BG).ifBlank { "off" }
    ValueRow(
        title = "未高亮颜色",
        subtitle = "没唱到的那部分歌词的颜色，已唱部分由上方的逐字高亮负责",
        value = LYRIC_BG_OPTIONS.firstOrNull { it.first == bgMode }?.second ?: "关闭",
        onClick = { pickBg = true },
    )
    BouncyVisibility(visible = bgMode != "off") {
        Column {
        val bgColor1 = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_1).ifBlank { "#000000" }
        val bgColor2 = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_2).ifBlank { "#000000" }
        val bgAlpha = ConfigSession.number(ConfKeys.LYRIC_BG_ALPHA, 30).coerceIn(0, 100)
        RowDivider()
        ValueRow(
            title = "颜色 1",
            subtitle = if (bgMode == "gradient") "渐变起点（未唱部分）" else "未唱部分的字色",
            value = bgColor1,
            onClick = { pickBg1 = true },
        )
        if (bgMode == "gradient") {
            RowDivider()
            ValueRow(
                title = "颜色 2",
                subtitle = "渐变终点",
                value = bgColor2,
                onClick = { pickBg2 = true },
            )
        }
        RowDivider()
        SliderRow(
            title = "不透明度",
            subtitle = "0 完全透明，等于不改字色",
            value = bgAlpha,
            range = 0f..100f,
            steps = 19,
            display = "${bgAlpha}%",
            compact = grid,
            onChange = { ConfigSession.setNumber(ConfKeys.LYRIC_BG_ALPHA, it) },
        )
        }
    }
    if (pickLine) {
        ChoiceDialog(
            title = "行切换动画",
            options = lineOptions,
            selected = lineAnim,
            onDismiss = { pickLine = false },
            onSelect = { ConfigSession.set(ConfKeys.LYRIC_LINE_ANIM, it) },
        )
    }
    if (customOpen) {
        CustomAnimsDialog(onDismiss = { customOpen = false })
    }
    if (stackOpen) {
        StackAnimDialog(
            anims = customAnims,
            selected = stackedIds,
            onDismiss = { stackOpen = false },
            onConfirm = { ids ->
                ConfigSession.set(
                    ConfKeys.LYRIC_LINE_ANIM,
                    if (ids.isEmpty()) "fade" else "custom:" + ids.joinToString(","),
                )
            },
        )
    }
    if (pickColor1) {
        ColorPickerDialog(
            title = "高亮颜色 1",
            initial = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_1).ifBlank { "#8A6CFF" },
            onDismiss = { pickColor1 = false },
            onConfirm = { ConfigSession.set(ConfKeys.HIGHLIGHT_COLOR_1, it) },
        )
    }
    if (pickColor2) {
        ColorPickerDialog(
            title = "高亮颜色 2",
            initial = ConfigSession.raw(ConfKeys.HIGHLIGHT_COLOR_2).ifBlank { "#E9A8FF" },
            onDismiss = { pickColor2 = false },
            onConfirm = { ConfigSession.set(ConfKeys.HIGHLIGHT_COLOR_2, it) },
        )
    }
    if (pickBg) {
        ChoiceDialog(
            title = "未高亮颜色",
            options = LYRIC_BG_OPTIONS,
            selected = bgMode,
            onDismiss = { pickBg = false },
            onSelect = { ConfigSession.set(ConfKeys.LYRIC_BG, it) },
        )
    }
    if (pickBg1) {
        ColorPickerDialog(
            title = "颜色 1",
            initial = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_1).ifBlank { "#000000" },
            onDismiss = { pickBg1 = false },
            onConfirm = { ConfigSession.set(ConfKeys.LYRIC_BG_COLOR_1, it) },
        )
    }
    if (pickBg2) {
        ColorPickerDialog(
            title = "颜色 2",
            initial = ConfigSession.raw(ConfKeys.LYRIC_BG_COLOR_2).ifBlank { "#000000" },
            onDismiss = { pickBg2 = false },
            onConfirm = { ConfigSession.set(ConfKeys.LYRIC_BG_COLOR_2, it) },
        )
    }
    if (pickHighlight) {
        ChoiceDialog(
            title = "逐字高亮",
            options = WORD_HIGHLIGHT_OPTIONS,
            selected = highlight,
            onDismiss = { pickHighlight = false },
            onSelect = { ConfigSession.set(ConfKeys.WORD_HIGHLIGHT, it) },
            warning = "「渐变 + 弹动」会持续重绘（每 24ms 一帧），更耗电，也可能加重 SystemUI 负担",
        )
    }
}

@Composable
private fun UiAnimSection(grid: Boolean) {
    SliderRow(
        title = "动画时长",
        subtitle = "界面动效速度，100% 为默认",
        value = UiPrefs.animSpeedPercent,
        range = 50f..200f,
        steps = 29,
        display = "${UiPrefs.animSpeedPercent}%",
        compact = grid,
        onChange = { UiPrefs.updateAnimSpeed(it) },
    )
    RowDivider()
    InfoRow(
        title = "回弹幅度 / 按压弹动",
        value = "在外观 → 动画里调",
    )
}
