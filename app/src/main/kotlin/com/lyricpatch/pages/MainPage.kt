package com.lyricpatch.pages

import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import com.lyricpatch.lib.BouncyTextButton
import com.lyricpatch.lib.bouncy
import com.lyricpatch.lib.bouncyClick
import com.lyricpatch.lib.DialogWindowSync
import com.lyricpatch.lib.rememberDialogMotion
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.lyricpatch.ui.BottomBarActivity
import com.lyricpatch.ui.ConfigSession
import com.lyricpatch.ui.CrashGuardReceiver
import com.lyricpatch.ui.SettingsActivity
import com.lyricpatch.ui.SystemUiCrashStore
import com.lyricpatch.ui.UiPrefs
import com.lyricpatch.ui.UpdateChecker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * App 根界面：底部导航切换「首页 / 设置」。
 *
 * 首页只读信息，设置页只列分类；真正的设置项在分类详情页里。
 * 底栏样式、动画和外观选项都在「底边栏」设置里。
 */
@Composable
fun MainPage(reloadKey: Int) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session = remember { ConfigSession.also { it.attach(context) } }
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // 首次进入 / 从分类设置页返回：重新读一次磁盘
    LaunchedEffect(reloadKey) { session.load() }

    // 每次启动检查一次更新；「检测更新」关掉就不查
    var startupUpdate by remember { mutableStateOf<UpdateChecker.Release?>(null) }
    LaunchedEffect(Unit) {
        if (!UiPrefs.updateCheck) return@LaunchedEffect
        // 等首页先画出来，别和启动动画抢帧
        delay(1200L)
        val info = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull() ?: return@LaunchedEffect
        val release = runCatching {
            UpdateChecker.check(
                current = info.versionName.orEmpty(),
                currentCode = info.longVersionCode,
                installedAt = info.lastUpdateTime,
                includeCi = UiPrefs.updateCheckCi,
            )
        }.getOrNull()
        if (release != null) startupUpdate = release
    }

    // 每 10 秒探一次 hook 是否活着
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

    fun openCategory(category: String) {
        val intent = if (category == "外观") {
            Intent(context, BottomBarActivity::class.java)
        } else {
            Intent(context, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_CATEGORY, category)
        }
        // 先把卡片的按压弹动播出来再切页面，否则 Activity 一起来缩放就被截断了
        scope.launch {
            delay(110L)
            if (UiPrefs.pageTransition) {
                val options = ActivityOptions.makeCustomAnimation(
                    context,
                    com.lyricpatch.R.anim.page_in,
                    com.lyricpatch.R.anim.page_out,
                ).toBundle()
                context.startActivity(intent, options)
            } else {
                context.startActivity(intent)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        // 背景铺到状态栏下面，内容各页自己 statusBarsPadding
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbar) },
        bottomBar = {
            AppBottomBar(selected = tab, onSelect = { tab = it })
        },
    ) { inner ->
        if (!session.loaded) {
            Box(
                Modifier.fillMaxSize().padding(inner),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val content: @Composable (Int) -> Unit = { current ->
            when (current) {
                0 -> HomePage(modifier = Modifier.padding(inner))
                else -> SettingsIndexPage(
                    modifier = Modifier.padding(inner),
                    onOpenCategory = { openCategory(it) },
                )
            }
        }

        Box(Modifier.fillMaxSize()) {
            if (UiPrefs.tabAnimation) {
                // 切换时横向滑入 + 淡入 + 弹簧缩放：缓动负责位移，弹簧负责收尾的弹性
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        val enter = slideInHorizontally(
                            animationSpec = bouncy(),
                            initialOffsetX = { it * dir / 10 },
                        ) + fadeIn(animationSpec = bouncy()) +
                            scaleIn(
                                initialScale = 0.94f,
                                animationSpec = bouncy(),
                            )
                        val exit = slideOutHorizontally(
                            animationSpec = bouncy(),
                            targetOffsetX = { -it * dir / 14 },
                        ) + fadeOut(animationSpec = bouncy())
                        enter togetherWith exit
                    },
                    label = "tab",
                ) { current ->
                    content(current)
                }
            } else {
                content(tab)
            }
        }
    }

    startupUpdate?.let { release ->
        val motion = rememberDialogMotion { startupUpdate = null }
        AlertDialog(
            onDismissRequest = { motion.close() },
            modifier = motion.modifier,
            icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
            title = {
                DialogWindowSync(motion)
                Text(if (release.isCi) "发现新的 CI 构建" else "发现新版本 ${release.tag}")
            },
            text = { Text("启动检查到新版本，要去 GitHub 查看并下载吗？") },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        motion.close {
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
                BouncyTextButton(onClick = { motion.close() }) { Text("稍后") }
            },
        )
    }

    // SystemUI 崩溃记录：打开 App、从后台切回来、或 App 开着时崩溃，都弹出来
    var crashLog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reloadKey) {
        crashLog = SystemUiCrashStore.take(context)
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                // 先回读配置：崩溃保护已经把总开关写关了
                session.load()
                crashLog = SystemUiCrashStore.take(context)
            }
        }
        val filter = IntentFilter(CrashGuardReceiver.ACTION_LOGGED)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    crashLog?.let { text ->
        AlertDialog(
            onDismissRequest = { crashLog = null },
            title = { Text("SystemUI 崩溃记录") },
            text = {
                Text(
                    text.take(6000),
                    style = MaterialTheme.typography.bodySmall
                        .copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                BouncyTextButton(onClick = { crashLog = null }) { Text("知道了") }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(text))
                        crashLog = null
                    },
                ) { Text("复制") }
            },
        )
    }
}

@Composable
private fun AppBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val md3 = UiPrefs.bottomBarMd3
    val floating = UiPrefs.floatingBottomBar
    val labels = UiPrefs.bottomBarLabels
    val homeLabel: (@Composable () -> Unit)? = if (labels) ({ Text("首页") }) else null
    val settingsLabel: (@Composable () -> Unit)? = if (labels) ({ Text("设置") }) else null

    if (floating) {
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FloatingItem(
                        modifier = Modifier.weight(1f),
                        selected = selected == 0,
                        icon = Icons.Filled.Home,
                        label = "首页",
                        showLabel = labels,
                        onClick = { onSelect(0) },
                    )
                    FloatingItem(
                        modifier = Modifier.weight(1f),
                        selected = selected == 1,
                        icon = Icons.Filled.Settings,
                        label = "设置",
                        showLabel = labels,
                        onClick = { onSelect(1) },
                    )
                }
            }
        }
        return
    }

    if (md3) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            NavigationBarItem(
                selected = selected == 0,
                onClick = { onSelect(0) },
                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                label = homeLabel,
            )
            NavigationBarItem(
                selected = selected == 1,
                onClick = { onSelect(1) },
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                label = settingsLabel,
            )
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .navigationBarsPadding()
                    .height(64.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ClassicItem(
                    selected = selected == 0,
                    icon = Icons.Filled.Home,
                    label = "首页",
                    showLabel = labels,
                    onClick = { onSelect(0) },
                )
                ClassicItem(
                    selected = selected == 1,
                    icon = Icons.Filled.Settings,
                    label = "设置",
                    showLabel = labels,
                    onClick = { onSelect(1) },
                )
            }
        }
    }
}

/** 悬浮底栏：选中项是圆角胶囊，整体浮在页面底部 */
@Composable
private fun FloatingItem(
    modifier: Modifier,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    showLabel: Boolean,
    onClick: () -> Unit,
) {
    val pill by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = bouncy(),
        label = "pill",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = bouncy(),
        label = "item-color",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .bouncyClick(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 选中只给图标一个窄胶囊，不铺满整格
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = pill))
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .graphicsLayer {
                    val scale = 0.88f + 0.12f * pill
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = contentColor)
        }
        if (showLabel) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun ClassicItem(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    showLabel: Boolean,
    onClick: () -> Unit,
) {
    val color by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = bouncy(),
        label = "item-color",
    )
    val indicator by animateDpAsState(
        targetValue = if (selected) 18.dp else 0.dp,
        animationSpec = bouncy(),
        label = "indicator",
    )
    val pop by animateFloatAsState(
        targetValue = if (selected) 1.15f else 1f,
        animationSpec = bouncy(),
        label = "icon-pop"
    )
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .bouncyClick(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 选中时从中间长出一小截指示条
        Box(
            Modifier
                .width(indicator)
                .height(3.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.height(3.dp))
        Icon(
            icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.graphicsLayer {
                scaleX = pop
                scaleY = pop
            },
        )
        if (showLabel) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
