package com.lyricpatch.lib

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** 设置行左侧图标：按标题归类，避免每个调用点都手写一遍。 */
fun settingIcon(title: String): ImageVector = when {
    title.contains("叠加") -> Icons.Filled.Add
    title.contains("白名单") || title.contains("黑名单") ||
        title.contains("应用") || title.contains("过滤") -> Icons.Filled.Lock
    title.contains("更新") || title.contains("检测") ||
        title.contains("恢复") || title.contains("重置") -> Icons.Filled.Refresh
    title.contains("导入") -> Icons.Filled.Add
    title.contains("导出") -> Icons.Filled.Share
    title.contains("调试") || title.contains("触摸") -> Icons.Filled.Build
    title.contains("崩溃") -> Icons.Filled.Warning
    title.contains("日志") -> Icons.Filled.List
    title.contains("SystemUI") || title.contains("配置文件") ||
        title.contains("设置") -> Icons.Filled.Info
    title.contains("翻译") || title.contains("译文") -> Icons.Filled.Email
    title.contains("字体") || title.contains("字重") -> Icons.Filled.Create
    title.contains("颜色") || title.contains("高亮") ||
        title.contains("取色") || title.contains("色彩") ||
        title.contains("不透明度") || title.contains("渐变") -> Icons.Filled.Star
    title.contains("逐字") || title.contains("TTML") ||
        title.contains("估算") || title.contains("合成") ||
        title.contains("偏移") || title.contains("解析") -> Icons.Filled.Edit
    title.contains("长句") || title.contains("滚动") ||
        title.contains("跟随") || title.contains("停留") -> Icons.Filled.List
    title.contains("动画") || title.contains("弹入") ||
        title.contains("弹动") || title.contains("回弹") ||
        title.contains("过渡") || title.contains("时长") ||
        title.contains("速度") || title.contains("延迟") ||
        title.contains("缓动") || title.contains("纯音乐") -> Icons.Filled.PlayArrow
    title.contains("底栏") || title.contains("首页") ||
        title.contains("MD3") -> Icons.Filled.Home
    title.contains("歌") || title.contains("源") -> Icons.Filled.Search
    title.contains("显示文字") -> Icons.Filled.Edit
    else -> Icons.Filled.Settings
}

@Composable
fun SettingIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(24.dp),
    )
}
