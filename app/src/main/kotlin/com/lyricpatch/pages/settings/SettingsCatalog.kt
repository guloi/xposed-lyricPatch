package com.lyricpatch.pages.settings

/**
 * 设置分类。每个分类对应一个独立设置页面。
 */
class SettingsCategory(
    val title: String,
    val subtitle: String,
)

val SETTINGS_CATEGORIES = listOf(
    SettingsCategory(
        title = "全部",
        subtitle = "列出全部设置（不含外观）",
    ),
    SettingsCategory(
        title = "歌词",
        subtitle = "数据源和翻译",
    ),
    SettingsCategory(
        title = "显示",
        subtitle = "逐字、长句滚动与字体",
    ),
    SettingsCategory(
        title = "动画",
        subtitle = "歌词切换与界面动效",
    ),
    SettingsCategory(
        title = "应用",
        subtitle = "白名单与黑名单",
    ),
    SettingsCategory(
        title = "外观",
        subtitle = "配色、底栏样式和动画",
    ),
    SettingsCategory(
        title = "模块",
        subtitle = "导出、重置和日志",
    ),
)

fun settingsCategory(title: String?): SettingsCategory =
    SETTINGS_CATEGORIES.firstOrNull { it.title == title } ?: SETTINGS_CATEGORIES.first()
