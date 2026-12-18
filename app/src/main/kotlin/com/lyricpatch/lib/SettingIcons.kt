package com.lyricpatch.lib

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dock
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 设置行左侧图标统一使用 Material Outlined。
 * 尽量按语义选择，避免所有行都落成同一个齿轮；找不到合适语义才退回 Settings。
 */
fun settingIcon(title: String): ImageVector = when {
    title.contains("恢复") || title.contains("重置") -> Icons.Outlined.SettingsBackupRestore
    title.contains("CI") -> Icons.Outlined.Build
    title.contains("检测更新") || title.contains("检查更新") ||
        title.contains("更新") || title.contains("升级") -> Icons.Outlined.SystemUpdateAlt
    title.contains("导入") -> Icons.Outlined.FileUpload
    title.contains("导出") -> Icons.Outlined.FileDownload
    title.contains("叠加") -> Icons.Outlined.Add
    title.contains("配置") -> Icons.Outlined.Description
    title.contains("日志") -> Icons.Outlined.FormatListBulleted
    title.contains("触摸") || title.contains("调试") -> Icons.Outlined.TouchApp
    title.contains("崩溃") || title.contains("保护") -> Icons.Outlined.BugReport
    title.contains("SystemUI") || title.contains("桥") -> Icons.Outlined.PhoneAndroid
    title.contains("翻译") || title.contains("译文") -> Icons.Outlined.Translate
    title.contains("字体") || title.contains("字重") || title.contains("字号") -> Icons.Outlined.FontDownload
    title.contains("高亮") || title.contains("颜色") || title.contains("不透明度") ||
        title.contains("渐变") || title.contains("色相") || title.contains("饱和度") ||
        title.contains("明度") -> Icons.Outlined.Palette
    title.contains("逐字") || title.contains("TTML") || title.contains("估算") ||
        title.contains("合成") || title.contains("偏移") -> Icons.Outlined.FormatColorText
    title.contains("解析") -> Icons.Outlined.Build
    title.contains("歌词") || title.contains("取词") -> Icons.Outlined.Subtitles
    title.contains("跟随") || title.contains("停留") || title.contains("长句") ||
        title.contains("滚动") -> Icons.Outlined.VerticalAlignBottom
    title.contains("速度") || title.contains("时长") -> Icons.Outlined.Speed
    title.contains("动画") || title.contains("缓动") || title.contains("弹动") ||
        title.contains("弹入") || title.contains("纯音乐") -> Icons.Outlined.Animation
    title.contains("页面") || title.contains("过渡") || title.contains("切换") -> Icons.Outlined.AutoAwesomeMotion
    title.contains("底栏") -> Icons.Outlined.Dock
    title.contains("显示文字") -> Icons.Outlined.TextFields
    title.contains("显示") || title.contains("隐藏") -> Icons.Outlined.Visibility
    title.contains("首页") || title.contains("背景") -> Icons.Outlined.Wallpaper
    title.contains("应用") || title.contains("过滤") || title.contains("白名单") ||
        title.contains("黑名单") -> Icons.Outlined.Apps
    title.contains("模块") -> Icons.Outlined.Extension
    title.contains("主题") || title.contains("取色") || title.contains("配色") -> Icons.Outlined.Palette
    title.contains("歌") || title.contains("源") -> Icons.Outlined.MusicNote
    title.contains("MD3") || title.contains("样式") -> Icons.Outlined.Style
    title.contains("设置") -> Icons.Outlined.Settings
    title.contains("关于") || title.contains("信息") -> Icons.Outlined.Info
    else -> Icons.Outlined.Settings
}

@Composable
fun SettingIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 24.dp,
) {
    Icon(
        icon,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size),
    )
}
