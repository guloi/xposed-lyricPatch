package com.lyricpatch.lib.list

/**
 * 设置页里「几个固定选项」。
 * first 是写进配置的值，second 是给用户看的文案。
 */

/** 机器翻译策略 */
val MACHINE_MODES = listOf(
    "auto" to "跟随 ROM",
    "source" to "源优先",
    "off" to "禁用机翻",
)

/** 日志级别 */
val LOG_LEVELS = listOf(
    "silent" to "静默",
    "info" to "信息",
    "debug" to "调试",
    "verbose" to "详细",
)

/** 歌词整行切换动画 */
val LYRIC_LINE_ANIM_OPTIONS = listOf(
    "off" to "关闭",
    "fade" to "淡入",
    "up" to "上滑",
    "down" to "下滑",
    "left" to "左滑",
    "right" to "右滑",
    "zoom" to "缩放",
    "bounce" to "弹入",
)

/** 歌词背景样式 */
val LYRIC_BG_OPTIONS = listOf(
    "off" to "关闭",
    "solid" to "单色",
    "gradient" to "渐变",
)

/** 逐字高亮效果（需要真逐字） */
val WORD_HIGHLIGHT_OPTIONS = listOf(
    "off" to "关闭",
    "gradient" to "颜色渐变",
    "pulse" to "渐变 + 弹动",
    "custom" to "自定义",
)
