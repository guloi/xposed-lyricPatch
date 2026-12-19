package com.lyricpatch.pages.settings

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lyricpatch.lib.ActionRow
import com.lyricpatch.lib.BouncyIconButton
import com.lyricpatch.lib.RowDivider
import com.lyricpatch.lib.dialogWindowOf
import com.lyricpatch.lib.SettingsCard

/** 设置搜索索引：标题和说明都参与匹配，打开时跳到对应分类。 */
private data class SearchEntry(
    val title: String,
    val category: String,
    val subtitle: String,
)

private val SETTING_SEARCH_INDEX = listOf(
    SearchEntry("歌词源", "歌词", "按顺序匹配，第一个返回歌词的源生效"),
    SearchEntry("纯音乐不出词", "歌词", "识别到纯音乐时直接不显示"),
    SearchEntry("显示翻译", "歌词", "关闭后不再请求翻译"),
    SearchEntry("翻译源", "歌词", "主源没译文时，按这个顺序去问"),
    SearchEntry("机器翻译", "歌词", "ROM 自带机翻的使用策略"),
    SearchEntry("无译文时隐藏副标题", "歌词", "那一行没翻译就不占位置"),
    SearchEntry("中文歌词不翻译", "歌词", "省一次请求，也避免译文和原文一样"),
    SearchEntry("隐藏所有译文", "歌词", "排查用；打开后第二行永远空着"),

    SearchEntry("解析增强格式", "显示", "解析增强 LRC 与 Lyricify Syllable 格式"),
    SearchEntry("酷狗逐字", "显示", "缺少逐字时从酷狗获取 KRC 逐字"),
    SearchEntry("本地估算逐字", "显示", "本地按字符估算逐字时间"),
    SearchEntry("优先联网逐字", "显示", "优先使用联网逐字，响应变慢"),
    SearchEntry("优先 TTML", "显示", "补逐字时先问支持 TTML 的 HTTP 源"),
    SearchEntry("按行合成逐字", "显示", "按行时间轴合成逐字，节奏可能不准"),
    SearchEntry("自动补逐字", "显示", "当前歌词缺少逐字时自动补充"),
    SearchEntry("估算字数上限", "显示", "超过该字数不估算，0 为不限"),
    SearchEntry("逐字偏移", "显示", "高亮比声音慢就调负数，快就调正数"),
    SearchEntry("长句滚动", "显示", "为逐字模式补充横向滚动"),
    SearchEntry("跟随唱到哪", "显示", "唱到设定位置才开始移动"),
    SearchEntry("开始跟随时机", "显示", "开始跟随的时机，0 为自动"),
    SearchEntry("滚动速度", "显示", "0 为自动；其余为 px/10ms"),
    SearchEntry("开始前停留", "显示", "开始滚动前的停留时间"),
    SearchEntry("自定义字体", "显示", "用选中的字体显示状态栏歌词"),
    SearchEntry("字体文件", "显示", "ttf / otf / ttc，选中后复制一份"),
    SearchEntry("字重", "显示", "100–900，400 常规，700 粗体"),
    SearchEntry("恢复默认字体", "显示", "关闭自定义字体并清掉字体记录"),

    SearchEntry("行切换动画", "动画", "换行时的进出场效果"),
    SearchEntry("自定义动画", "动画", "自行编辑每条动画"),
    SearchEntry("叠加自定义动画", "动画", "多条同时播放：位移、旋转相加，缩放、透明度相乘"),
    SearchEntry("切换时长", "动画", "每次换行动画的时长"),
    SearchEntry("整句弹入", "动画", "换行时整句带一点缩放"),
    SearchEntry("逐字高亮", "动画", "已唱部分染成渐变；非逐字整句染色"),
    SearchEntry("自定义逐字高亮", "动画", "配色、弹动曲线和脚本"),
    SearchEntry("高亮颜色 1", "动画", "渐变起点（已唱部分）"),
    SearchEntry("高亮颜色 2", "动画", "渐变终点（已唱部分）"),
    SearchEntry("颜色 1", "动画", "自定义高亮的颜色 1"),
    SearchEntry("颜色 2", "动画", "自定义高亮的颜色 2"),
    SearchEntry("弹动幅度", "动画", "已唱部分明暗起伏的幅度"),
    SearchEntry("未高亮颜色", "动画", "没唱到的那部分歌词的颜色"),
    SearchEntry("自定义翻译颜色", "歌词", "状态栏翻译副标题单独上色"),
    SearchEntry("翻译颜色", "歌词", "状态栏翻译副标题的颜色"),
    SearchEntry("翻译不透明度", "歌词", "翻译副标题的不透明度"),
    SearchEntry("不透明度", "动画", "0 完全透明，等于不改字色"),
    SearchEntry("动画时长", "动画", "界面动效速度，100% 为默认"),

    SearchEntry("仅这些应用生效", "应用", "白名单；留空表示不限制，黑名单优先"),
    SearchEntry("跳过这些应用", "应用", "黑名单；命中就跳过，优先于白名单"),

    SearchEntry("莫奈取色", "外观", "使用壁纸生成的 Material You 配色"),
    SearchEntry("色彩风格", "外观", "Material 调色板方案"),
    SearchEntry("色彩标准", "外观", "对比度与容器明度档位"),
    SearchEntry("MD3 样式", "外观", "非悬浮时使用 Material3 底栏"),
    SearchEntry("悬浮底栏", "外观", "浮在页面底部，选中项是圆角胶囊"),
    SearchEntry("显示文字", "外观", "关闭后只显示图标"),
    SearchEntry("首页背景渐变", "外观", "从主题色淡出到普通背景"),
    SearchEntry("标签切换动画", "外观", "首页和设置之间横向滑入并弹一下"),
    SearchEntry("页面过渡", "外观", "打开分类设置时滑动切入"),
    SearchEntry("回弹幅度", "外观", "按钮、开关和选项弹一下的幅度"),
    SearchEntry("按压弹动", "外观", "按下可点区域时缩一下再弹回来"),
    SearchEntry("开关弹动", "外观", "切换开关时整行弹一下的幅度"),

    SearchEntry("检测更新", "模块", "在模块页底部显示「检查更新」"),
    SearchEntry("检测 CI 构建", "模块", "把每次 push 的 ci 构建也算作更新"),
    SearchEntry("导入配置", "模块", "从 zip / JSON 恢复，包含外观设置"),
    SearchEntry("导出配置", "模块", "配置 + 外观，存成 zip"),
    SearchEntry("配置文件", "模块", "当前 lyricpatch.json 的内容"),
    SearchEntry("恢复默认设置", "模块", "配置和界面偏好都会重置"),
    SearchEntry("运行日志", "模块", "App / hook 日志和崩溃；每条可展开、复制"),
    SearchEntry("日志级别", "模块", "info 只看关键事件；debug 含取词细节"),
    SearchEntry("显示可触摸区域", "模块", "调试用：把所有可点区域描一圈线"),
    SearchEntry("崩溃保护", "模块", "SystemUI 崩溃时记录日志、关掉总开关并发通知"),
    SearchEntry("缓动幅度", "模块", "调试用：所有动画的回弹强度，0 为关闭"),
)

private fun searchSettings(query: String): List<SearchEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return SETTING_SEARCH_INDEX
    return SETTING_SEARCH_INDEX.filter { entry ->
        entry.title.lowercase().contains(q) ||
            entry.subtitle.lowercase().contains(q) ||
            entry.category.lowercase().contains(q)
    }
}

@Composable
internal fun SettingsSearchDialog(
    onDismiss: () -> Unit,
    onOpenCategory: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val results = remember(query) { searchSettings(query) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        shown = true
    }
    LaunchedEffect(shown) {
        if (shown) {
            // 内容在 AnimatedVisibility 里，等一帧挂上窗口后再拿焦点。
            withFrameNanos { }
            focusRequester.requestFocus()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val lightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f
        LaunchedEffect(view) {
            // Dialog 的窗口默认缩在状态栏下面；撑到整屏，背景才能盖住状态栏/导航栏。
            var window = dialogWindowOf(view)
            var tries = 0
            while (window == null && tries < 10) {
                withFrameNanos { }
                window = dialogWindowOf(view)
                tries++
            }
            if (window != null) {
                window.setDimAmount(0f)
                window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBackground
                    isAppearanceLightNavigationBars = lightBackground
                }
                // Compose 后面可能再 setLayout 一次，等它画完再钉一遍。
                withFrameNanos { }
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = shown,
                modifier = Modifier.fillMaxSize(),
                enter = slideInHorizontally(tween(300)) { it } + fadeIn(tween(150)),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BouncyIconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                    Text(
                        "搜索设置",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索设置项…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp),
                ) {
                    if (results.isEmpty()) {
                        Text(
                            "没有找到匹配的设置项",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        SettingsCard(horizontalPadding = 0.dp) {
                            results.forEachIndexed { index, entry ->
                                if (index > 0) RowDivider()
                                ActionRow(
                                    title = entry.title,
                                    subtitle = entry.category + " · " + entry.subtitle,
                                    icon = Icons.Outlined.Search,
                                    onClick = { onOpenCategory(entry.category) },
                                )
                            }
                        }
                    }
                }
                    }
                }
            }
        }
    }
}
