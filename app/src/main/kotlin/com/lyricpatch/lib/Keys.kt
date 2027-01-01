package com.lyricpatch.lib

/**
 * lyricpatch.json 里所有键的声明处。
 *
 * 模块侧（Java）读的是同一批字符串，改键名时要同步 core/Conf 与 LyricScroll 里的字面量。
 */
object ConfKeys {
    const val PROVIDERS = "providers"
    const val HIDE_INSTRUMENTAL = "hide_instrumental"

    const val TRANSLATION = "translation"
    const val TRANSLATION_PROVIDERS = "translation_providers"
    const val MACHINE_TRANSLATION = "machine_translation"
    const val HIDE_EMPTY_TRANSLATION = "hide_empty_translation"
    const val HIDE_TRANSLATION_ALWAYS = "hide_translation_always"
    const val SKIP_TRANSLATION_FOR_CHINESE = "skip_translation_for_chinese"

    const val PARSE_WORD_FORMATS = "parse_word_formats"
    const val KUGOU_WORD_TIMING = "kugou_word_timing"
    const val ESTIMATE_WORD_TIMING = "estimate_word_timing"
    /** 补逐字时优先问支持 TTML 的 HTTP 源（音理 / ler） */
    const val PREFER_TTML = "prefer_ttml"
    const val PREFER_NETWORK_WORD_TIMING = "prefer_network_word_timing"
    const val SYNTH_WORD_TIMING = "synth_word_timing"
    const val AUTO_WORD_TIMING = "auto_word_timing"
    const val WORD_TIMING_MAX_CHARS = "word_timing_max_chars"
    /** 逐字整体偏移（ms）：高亮比声音慢就调负，快就调正 */
    const val WORD_TIMING_OFFSET = "word_timing_offset"

    const val WORD_SCROLL = "word_scroll"
    const val WORD_SCROLL_FOLLOW = "word_scroll_follow"
    const val WORD_SCROLL_START_PCT = "word_scroll_start_pct"
    const val WORD_SCROLL_SPEED = "word_scroll_speed"
    const val WORD_SCROLL_DELAY = "word_scroll_delay"

    /** 自定义字体：开关、显示名、文件指纹（长度#修改时间）、字重 */
    const val CUSTOM_FONT = "custom_font"
    const val FONT_NAME = "font_name"
    const val FONT_STAMP = "font_stamp"
    const val FONT_WEIGHT = "font_weight"
    
    /** 字体大小缩放（百分比 50..200）：全部 / 歌词 / 翻译 */
    const val ALL_SCALE = "all_scale"
    const val FONT_SCALE = "font_scale"
    const val TRANSLATION_SCALE = "translation_scale"

    /** 歌词动画：整行切换样式、时长、整句弹入、逐字高亮 */
    const val LYRIC_LINE_ANIM = "lyric_line_anim"
    const val LYRIC_ANIM_MS = "lyric_anim_ms"
    const val LYRIC_APPEAR = "lyric_appear"
    const val WORD_HIGHLIGHT = "word_highlight"

    /** 模块总开关 + 崩溃保护 */
    const val ENABLED = "enabled"
    const val CRASH_GUARD = "crash_guard"

    /** 自定义行动画（JSON 数组） */
    const val CUSTOM_ANIMS = "custom_anims"

    /** 逐字高亮配色 + 弹动幅度 */
    const val HIGHLIGHT_COLOR_1 = "highlight_color_1"
    const val HIGHLIGHT_COLOR_2 = "highlight_color_2"
    const val HIGHLIGHT_PULSE = "highlight_pulse"

    /** 自定义逐字高亮（word_highlight = custom 时生效） */
    const val CH_GRADIENT = "ch_gradient"
    const val CH_COLOR_1 = "ch_color_1"
    const val CH_COLOR_2 = "ch_color_2"
    const val CH_MONET = "ch_monet"
    const val CH_ALPHA = "ch_alpha"
    const val CH_PULSE = "ch_pulse"
    const val CH_EASING = "ch_easing"
    const val CH_BEZIER = "ch_bezier"
    const val CH_EXPRS = "ch_exprs"
    const val CH_EXPR_MODE = "ch_expr_mode"

    /** 自定义逐字高亮的脚本控制：只支持数学表达式，按词求值 */
    const val CH_SCRIPT = "ch_script"
    const val CH_SCRIPT_ALPHA = "ch_script_alpha"
    const val CH_SCRIPT_MIX = "ch_script_mix"
    /** 脚本代码：多行赋值，直接控制 alpha / mix / hue / light */
    const val CH_SCRIPT_CODE = "ch_script_code"

    /** 歌词背景 */
    const val LYRIC_BG = "lyric_bg"
    const val LYRIC_BG_COLOR_1 = "lyric_bg_color_1"
    const val LYRIC_BG_COLOR_2 = "lyric_bg_color_2"
    const val LYRIC_BG_ALPHA = "lyric_bg_alpha"
    const val LYRIC_BG_RADIUS = "lyric_bg_radius"

    /** 状态栏翻译副标题的自定义颜色 */
    const val TRANSLATION_COLOR_CUSTOM = "translation_color_custom"
    const val TRANSLATION_COLOR = "translation_color"
    const val TRANSLATION_ALPHA = "translation_alpha"

    const val APP_WHITELIST = "app_whitelist"
    const val APP_BLACKLIST = "app_blacklist"

    const val LOG_LEVEL = "log_level"
    const val DEBUG_LOG = "debug_log"
}

/** ui_prefs（SharedPreferences）里的键 */
object UiKeys {
    const val DYNAMIC_COLOR = "dynamic_color"
    const val ACCENT = "accent"
    const val BOUNCE = "bounce_percent"
    const val PRESS = "press_percent"
    const val SWITCH_BOUNCE = "switch_bounce"
    const val SWITCH_BOUNCE_PERCENT = "switch_bounce_percent"
    const val COLOR_STYLE = "color_style"
    const val COLOR_SPEC = "color_spec"

    const val BOTTOM_BAR_MD3 = "bottom_bar_md3"
    const val FLOATING_BOTTOM_BAR = "floating_bottom_bar"
    const val BOTTOM_BAR_LABELS = "bottom_bar_labels"
    const val HOME_GRADIENT = "home_gradient"
    const val TAB_ANIMATION = "tab_animation"
    const val PAGE_TRANSITION = "page_transition"

    /** 是否启用更新检测（模块页底部的「检查更新」） */
    const val UPDATE_CHECK = "update_check"
    /** 把每次 push 自动更新的 ci 构建也算作“有新版” */
    const val UPDATE_CHECK_CI = "update_check_ci"

    /** 设置页用两列网格排列 */
    const val GRID_LAYOUT = "grid_layout"

    /** 网格里短卡片下面的空位自动补位 */
    const val GRID_FILL = "grid_fill"

    /** 调试：描出所有可触摸区域 */
    const val TOUCH_DEBUG = "touch_debug"

    /** 界面动画速度倍率（百分比 50..200） */
    const val ANIM_SPEED = "anim_speed"
}
