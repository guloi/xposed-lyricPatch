package com.lyricpatch.pages.home

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.lyricpatch.lib.ConfKeys
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.rememberBouncePop
import com.lyricpatch.lib.SectionLabel
import com.lyricpatch.lib.SettingsCard
import com.lyricpatch.lib.SwitchRow
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.UiPrefs

/**
 * 首页：总开关 + 模块状态 + 当前配置摘要。
 * 总开关是唯一的快捷开关，其余设置项都在「设置」页里。
 */
@Composable
fun HomePage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val session = ConfigSession.also { it.attach(context) }
    val version = rememberPackageVersion()

    val savedText = if (session.savedAt > 0) {
        DateFormat.format("yyyy-MM-dd HH:mm", session.savedAt).toString()
    } else {
        "尚未写入"
    }

    val background = if (UiPrefs.homeGradient) {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                MaterialTheme.colorScheme.background,
            ),
        )
    } else {
        null
    }

    Box(
        modifier = modifier.fillMaxSize().then(
            if (background != null) Modifier.background(background) else Modifier,
        ),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
    ) {
        item {
            val heroVisible = remember { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(
                visibleState = heroVisible,
                enter = fadeIn(animationSpec = bouncy()) +
                    scaleIn(
                        initialScale = 0.96f,
                        animationSpec = bouncy(),
                    ),
            ) {
                HomeHero(
                    version = version,
                    active = session.active,
                    hookVersion = session.hookVersion,
                    saving = session.saving,
                    error = session.error,
                )
            }
        }

        item { SectionLabel("总开关") }
        item {
            SettingsCard {
                SwitchRow(
                    title = "模块总开关",
                    subtitle = "关闭后不补源、不补逐字、不改歌词外观",
                    checked = session.flag(ConfKeys.ENABLED),
                    onCheckedChange = { session.setFlag(ConfKeys.ENABLED, it) },
                )
            }
        }

        item { SectionLabel("运行状态") }
        item {
            SettingsCard {
                InfoLine(
                    "模块状态",
                    when (session.active) {
                        true -> "已启用"
                        false -> "未启用"
                        null -> "检测中…"
                    },
                )
                RowDivider()
                InfoLine(
                    "SystemUI 侧",
                    when {
                        session.active == true && session.hookVersion.isNotBlank() ->
                            "v${session.hookVersion}"
                        session.active == true -> "已连接，版本未知"
                        session.active == false -> "未响应，检查 LSPosed 作用域"
                        else -> "检测中…"
                    },
                )
                RowDivider()
                InfoLine("配置文件", session.configPath, mono = true)
                RowDivider()
                InfoLine("存储格式", "JSON · 扁平")
                RowDivider()
                InfoLine("上次保存", savedText)
            }
        }

        item { SectionLabel("当前配置") }
        item {
            SettingsCard {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ConfigTile(
                            label = "歌词源",
                            value = session.raw(ConfKeys.PROVIDERS).ifBlank { "默认" },
                            mono = true,
                            modifier = Modifier.weight(1f),
                        )
                        ConfigTile(
                            label = "翻译源",
                            value = session.raw(ConfKeys.TRANSLATION_PROVIDERS).ifBlank { "未指定" },
                            mono = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ConfigTile(
                            label = "翻译",
                            value = onOff(session.flag(ConfKeys.TRANSLATION)),
                            modifier = Modifier.weight(1f),
                        )
                        ConfigTile(
                            label = "自动补逐字",
                            value = onOff(session.flag(ConfKeys.AUTO_WORD_TIMING)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ConfigTile(
                            label = "长句滚动",
                            value = onOff(session.flag(ConfKeys.WORD_SCROLL)),
                            modifier = Modifier.weight(1f),
                        )
                        ConfigTile(
                            label = "日志级别",
                            value = session.raw(ConfKeys.LOG_LEVEL).ifBlank { "info" },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "LyricPatch v$version",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Source code",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .bouncyClick {
                            runCatching {
                                uriHandler.openUri("https://github.com/guloi/xposed-lyricPatch")
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
    }
}

@Composable
private fun rememberPackageVersion(): String {
    val context = LocalContext.current
    return androidx.compose.runtime.remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }
}

@Composable
private fun HomeHero(
    version: String,
    active: Boolean?,
    hookVersion: String,
    saving: Boolean,
    error: String?,
    modifier: Modifier = Modifier,
) {
    val gradient = Brush.linearGradient(
        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary),
    )
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(gradient)
            .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        Text(
            "歌词补丁",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "SystemUI 状态栏歌词补源与逐字",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
        )

        Spacer(Modifier.height(16.dp))
        val statusPop = rememberBouncePop(active)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("v$version")
            Pill(
                text = when (active) {
                    true -> "已启用"
                    false -> "未启用"
                    null -> "检测中…"
                },
                strong = active == true,
                modifier = Modifier.graphicsLayer {
                    scaleX = statusPop
                    scaleY = statusPop
                },
            )
            Pill(
                text = when {
                    error != null -> "保存失败"
                    saving -> "保存中…"
                    else -> "自动保存"
                },
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            when {
                active == true && hookVersion.isNotBlank() -> "SystemUI 侧 v$hookVersion"
                active == true -> "SystemUI 侧已连接"
                active == false -> "SystemUI 侧未响应"
                else -> "正在检测 SystemUI…"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
        )
    }
}

@Composable
private fun Pill(text: String, strong: Boolean = false, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = if (strong) 0.32f else 0.18f),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value.ifBlank { "—" },
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 当前配置里的小磁贴：上面小字标签，下面值 */
@Composable
private fun ConfigTile(
    label: String,
    value: String,
    mono: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value.ifBlank { "—" },
                style = if (mono) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.titleSmall
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private fun onOff(on: Boolean): String = if (on) "已开启" else "已关闭"
