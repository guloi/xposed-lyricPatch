package com.lyricpatch.pages.dialog

import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.rememberDialogMotion
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.rememberDialogMotion
import com.lyricpatch.ui.UpdateChecker
import com.lyricpatch.ui.UpdateDownloader
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.runtime.rememberCoroutineScope

/**
 * 更新提示：显示 GitHub release 正文当更新日志，
 * 可以直接在应用内下载 APK（带进度条），也可以去 GitHub 看。
 */
@Composable
fun UpdateDialog(
    release: UpdateChecker.Release,
    currentVersion: String,
    onDismiss: () -> Unit,
) {
    val motion = rememberDialogMotion(onDismiss)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // -1 未开始；0..1 下载中；1 已完成
    var progress by remember { mutableStateOf(-1f) }
    var error by remember { mutableStateOf<String?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    val title = if (release.isCi) "发现新的 CI 构建" else "发现新版本 ${release.tag}"

    fun startDownload() {
        val url = release.apkUrl ?: return
        if (progress >= 0f) return
        progress = 0f
        error = null
        scope.launch {
            val file = UpdateDownloader.download(context, url) { p -> progress = p }
            if (file == null) {
                progress = -1f
                error = "下载失败，可以去 GitHub 手动下载"
            } else {
                progress = 1f
                apk = file
            }
        }
    }

    fun install(file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            error = "需要先在系统设置里允许安装未知应用"
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "com.lyricpatch.files", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.onFailure { error = "无法启动安装器：${it.message}" }
    }

    MotionDialog(motion, onDismissRequest = { motion.close() }) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "当前版本 v$currentVersion" + if (release.apkUrl != null) "" else " · 这个发布没有 apk 附件",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (release.body.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("更新日志", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(release.body.take(4000), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (progress >= 0f) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    apk != null -> "下载完成，点「安装」继续"
                    progress >= 1f -> "正在准备安装…"
                    else -> "下载中 ${(progress * 100).toInt()}%"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val file = apk
            when {
                file != null -> BouncyTextButton(onClick = { install(file) }) { Text("安装") }
                release.apkUrl != null -> BouncyTextButton(
                    onClick = { startDownload() },
                ) { Text(if (progress >= 0f) "下载中…" else "下载并安装") }
            }
            BouncyTextButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)))
                    }
                },
            ) { Text("GitHub") }
            BouncyTextButton(onClick = { motion.close() }) { Text("稍后") }
        }
        Spacer(Modifier.width(2.dp))
    }
}
