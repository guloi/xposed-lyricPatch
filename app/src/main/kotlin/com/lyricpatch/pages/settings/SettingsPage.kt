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
            icon = { Icon(Icons.Outlined.Warning, contentDescription = null) },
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
        UpdateDialog(
            release = release,
            currentVersion = version,
            onDismiss = { updateFound = null },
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

            SettingsBody(
                visibleSections = visibleSections,
                session = session,
                isModuleCategory = catalog.title == "模块",
                version = version,
                currentCode = currentCode,
                updateText = updateText,
                actions = SettingsPageActions(
                    pickFont = { fontLauncher.launch(arrayOf("*/*")) },
                    importConfig = { launchImport() },
                    exportConfig = { launchExport() },
                    checkUpdate = { checkUpdate() },
                    reset = { showReset = true },
                ),
                contentModifier = Modifier.fillMaxSize().padding(inner),
            )
    }
}
