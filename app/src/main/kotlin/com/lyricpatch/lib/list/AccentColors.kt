package com.lyricpatch.lib.list

/** 调色板里的一个颜色 */
data class AccentColor(val hex: String, val name: String)

/**
 * 预设颜色直接对齐 piliruao / Material Design 的标准色板；
 * 色块会按当前配色方案画出 primary / tertiary / primaryContainer。
 */
val ACCENT_COLORS = listOf(
    AccentColor("#5CB67B", "默认绿"),
    AccentColor("#FF7299", "粉红色"),
    AccentColor("#F44336", "红色"),
    AccentColor("#FF9800", "橙色"),
    AccentColor("#FFC107", "琥珀色"),
    AccentColor("#FFEB3B", "黄色"),
    AccentColor("#CDDC39", "酸橙色"),
    AccentColor("#8BC34A", "浅绿色"),
    AccentColor("#4CAF50", "绿色"),
    AccentColor("#009688", "青色"),
    AccentColor("#00BCD4", "蓝绿色"),
    AccentColor("#03A9F4", "浅蓝色"),
    AccentColor("#2196F3", "蓝色"),
    AccentColor("#3F51B5", "靛蓝色"),
    AccentColor("#9C27B0", "紫色"),
    AccentColor("#673AB7", "深紫色"),
    AccentColor("#607D8B", "蓝灰色"),
    AccentColor("#795548", "棕色"),
    AccentColor("#9E9E9E", "灰色"),
)
