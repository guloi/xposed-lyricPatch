package com.lyricpatch.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lyricpatch.lib.UiKeys
import com.lyricpatch.lib.color.ColorSpec
import com.lyricpatch.lib.color.ColorStyle
import org.json.JSONObject

/**
 * 纯界面偏好，和给 SystemUI 看的 lyricpatch.json 分开存。
 * 改完立即写入，两个页面共用同一份 Compose state。
 */
object UiPrefs {

    private const val FILE = "ui_prefs"

    const val DEFAULT_ACCENT = "#5B4BC6"
    const val DEFAULT_BOUNCE = 18
    const val DEFAULT_PRESS = 5

    var dynamicColor by mutableStateOf(true)
        private set
    var accent by mutableStateOf(DEFAULT_ACCENT)
        private set

    /** 回弹幅度（百分比），0 = 关闭 */
    var bouncePercent by mutableStateOf(DEFAULT_BOUNCE)
        private set

    /** 按压弹动（百分比 0..10），0 = 不缩 */
    var pressPercent by mutableStateOf(DEFAULT_PRESS)
        private set

    /** 开关切换时的弹动幅度（百分比 0..20），0 = 关闭 */
    var switchBouncePercent by mutableStateOf(10)
        private set

    /** 界面动画速度倍率（百分比 50..200），100 = 默认 */
    var animSpeedPercent by mutableStateOf(100)
        private set

    /** 色彩风格 / 色彩标准：仅在关闭莫奈取色、使用自定义颜色时生效 */
    var colorStyle by mutableStateOf(ColorStyle.EXPRESSIVE)
        private set
    var colorSpec by mutableStateOf(ColorSpec.SPEC_2025)
        private set

    // 底边栏
    var bottomBarMd3 by mutableStateOf(true)
        private set
    var floatingBottomBar by mutableStateOf(false)
        private set
    var bottomBarLabels by mutableStateOf(true)
        private set

    // 设置页布局
    var gridLayout by mutableStateOf(true)
        private set

    var gridFill by mutableStateOf(true)
        private set

    var touchDebug by mutableStateOf(false)
        private set

    // 首页 / 页面动画
    var homeGradient by mutableStateOf(false)
        private set
    var tabAnimation by mutableStateOf(true)
        private set
    var pageTransition by mutableStateOf(true)
        private set

    // 更新检测
    var updateCheck by mutableStateOf(true)
        private set
    var updateCheckCi by mutableStateOf(false)
        private set

    /** 0..1 的回弹强度：滑杆 0..30 对应 0..1，30 就是满幅度 */
    val bounceScale: Float
        get() = (bouncePercent / 30f).coerceIn(0f, 1f)

    /** 0..1 的按压强度：滑杆 0..10 对应 0..1，10 就是缩 10% */
    val pressScale: Float
        get() = (pressPercent / 10f).coerceIn(0f, 1f)

    /** 0..0.2 的开关弹动幅度 */
    val switchBounceScale: Float
        get() = (switchBouncePercent / 100f).coerceIn(0f, 0.2f)

    /** 0.5..2 的动画速度：越大概率越大、动得越快 */
    val animScale: Float
        get() = (animSpeedPercent / 100f).coerceIn(0.5f, 2f)

    private var prefs: android.content.SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        dynamicColor = p.getBoolean(UiKeys.DYNAMIC_COLOR, true)
        accent = p.getString(UiKeys.ACCENT, DEFAULT_ACCENT) ?: DEFAULT_ACCENT
        bouncePercent = p.getInt(UiKeys.BOUNCE, DEFAULT_BOUNCE).coerceIn(0, 30)
        pressPercent = p.getInt(UiKeys.PRESS, DEFAULT_PRESS).coerceIn(0, 10)
        // 旧版是布尔开关，迁移成百分比（true = 默认 10%，false = 关闭）
        switchBouncePercent = p.getInt(
            UiKeys.SWITCH_BOUNCE_PERCENT,
            if (p.getBoolean(UiKeys.SWITCH_BOUNCE, true)) 10 else 0,
        ).coerceIn(0, 20)
        animSpeedPercent = p.getInt(UiKeys.ANIM_SPEED, 100).coerceIn(50, 200)
        colorStyle = ColorStyle.of(p.getString(UiKeys.COLOR_STYLE, null))
        colorSpec = ColorSpec.of(p.getString(UiKeys.COLOR_SPEC, null))
        bottomBarMd3 = p.getBoolean(UiKeys.BOTTOM_BAR_MD3, true)
        floatingBottomBar = p.getBoolean(UiKeys.FLOATING_BOTTOM_BAR, false)
        bottomBarLabels = p.getBoolean(UiKeys.BOTTOM_BAR_LABELS, true)
        gridLayout = p.getBoolean(UiKeys.GRID_LAYOUT, true)
        gridFill = p.getBoolean(UiKeys.GRID_FILL, true)
        touchDebug = p.getBoolean(UiKeys.TOUCH_DEBUG, false)
        homeGradient = p.getBoolean(UiKeys.HOME_GRADIENT, false)
        tabAnimation = p.getBoolean(UiKeys.TAB_ANIMATION, true)
        pageTransition = p.getBoolean(UiKeys.PAGE_TRANSITION, true)
        updateCheck = p.getBoolean(UiKeys.UPDATE_CHECK, true)
        updateCheckCi = p.getBoolean(UiKeys.UPDATE_CHECK_CI, false)
    }

    fun updateDynamicColor(on: Boolean) {
        dynamicColor = on
        prefs?.edit()?.putBoolean(UiKeys.DYNAMIC_COLOR, on)?.apply()
    }

    fun updateAccent(hex: String) {
        accent = hex
        prefs?.edit()?.putString(UiKeys.ACCENT, hex)?.apply()
    }

    fun updateBounce(percent: Int) {
        bouncePercent = percent.coerceIn(0, 30)
        prefs?.edit()?.putInt(UiKeys.BOUNCE, bouncePercent)?.apply()
    }

    fun updatePress(percent: Int) {
        pressPercent = percent.coerceIn(0, 10)
        prefs?.edit()?.putInt(UiKeys.PRESS, pressPercent)?.apply()
    }

    fun updateSwitchBounce(percent: Int) {
        switchBouncePercent = percent.coerceIn(0, 20)
        prefs?.edit()?.putInt(UiKeys.SWITCH_BOUNCE_PERCENT, switchBouncePercent)?.apply()
    }

    fun updateAnimSpeed(percent: Int) {
        animSpeedPercent = percent.coerceIn(50, 200)
        prefs?.edit()?.putInt(UiKeys.ANIM_SPEED, animSpeedPercent)?.apply()
    }

    fun updateColorStyle(style: ColorStyle) {
        colorStyle = style
        prefs?.edit()?.putString(UiKeys.COLOR_STYLE, style.name)?.apply()
    }

    fun updateColorSpec(spec: ColorSpec) {
        colorSpec = spec
        prefs?.edit()?.putString(UiKeys.COLOR_SPEC, spec.name)?.apply()
    }

    fun updateBottomBarMd3(on: Boolean) {
        bottomBarMd3 = on
        prefs?.edit()?.putBoolean(UiKeys.BOTTOM_BAR_MD3, on)?.apply()
    }

    fun updateFloatingBottomBar(on: Boolean) {
        floatingBottomBar = on
        prefs?.edit()?.putBoolean(UiKeys.FLOATING_BOTTOM_BAR, on)?.apply()
    }

    fun updateBottomBarLabels(on: Boolean) {
        bottomBarLabels = on
        prefs?.edit()?.putBoolean(UiKeys.BOTTOM_BAR_LABELS, on)?.apply()
    }

    fun updateGridLayout(on: Boolean) {
        gridLayout = on
        prefs?.edit()?.putBoolean(UiKeys.GRID_LAYOUT, on)?.apply()
    }

    fun updateGridFill(on: Boolean) {
        gridFill = on
        prefs?.edit()?.putBoolean(UiKeys.GRID_FILL, on)?.apply()
    }

    fun updateTouchDebug(on: Boolean) {
        touchDebug = on
        prefs?.edit()?.putBoolean(UiKeys.TOUCH_DEBUG, on)?.apply()
    }

    fun updateHomeGradient(on: Boolean) {
        homeGradient = on
        prefs?.edit()?.putBoolean(UiKeys.HOME_GRADIENT, on)?.apply()
    }

    fun updateTabAnimation(on: Boolean) {
        tabAnimation = on
        prefs?.edit()?.putBoolean(UiKeys.TAB_ANIMATION, on)?.apply()
    }

    fun updatePageTransition(on: Boolean) {
        pageTransition = on
        prefs?.edit()?.putBoolean(UiKeys.PAGE_TRANSITION, on)?.apply()
    }

    fun updateUpdateCheck(on: Boolean) {
        updateCheck = on
        prefs?.edit()?.putBoolean(UiKeys.UPDATE_CHECK, on)?.apply()
    }

    fun updateUpdateCheckCi(on: Boolean) {
        updateCheckCi = on
        prefs?.edit()?.putBoolean(UiKeys.UPDATE_CHECK_CI, on)?.apply()
    }

    /** 导出用：把当前外观/动画偏好写成 JSON */
    fun toJson(): JSONObject = JSONObject().apply {
        put(UiKeys.DYNAMIC_COLOR, dynamicColor)
        put(UiKeys.ACCENT, accent)
        put(UiKeys.BOUNCE, bouncePercent)
        put(UiKeys.PRESS, pressPercent)
        put(UiKeys.SWITCH_BOUNCE_PERCENT, switchBouncePercent)
        put(UiKeys.ANIM_SPEED, animSpeedPercent)
        put(UiKeys.COLOR_STYLE, colorStyle.name)
        put(UiKeys.COLOR_SPEC, colorSpec.name)
        put(UiKeys.BOTTOM_BAR_MD3, bottomBarMd3)
        put(UiKeys.FLOATING_BOTTOM_BAR, floatingBottomBar)
        put(UiKeys.BOTTOM_BAR_LABELS, bottomBarLabels)
        put(UiKeys.GRID_LAYOUT, gridLayout)
        put(UiKeys.GRID_FILL, gridFill)
        put(UiKeys.TOUCH_DEBUG, touchDebug)
        put(UiKeys.HOME_GRADIENT, homeGradient)
        put(UiKeys.TAB_ANIMATION, tabAnimation)
        put(UiKeys.PAGE_TRANSITION, pageTransition)
        put(UiKeys.UPDATE_CHECK, updateCheck)
        put(UiKeys.UPDATE_CHECK_CI, updateCheckCi)
    }

    /** 导入用：缺的字段保留当前值 */
    fun fromJson(o: JSONObject) {
        dynamicColor = o.optBoolean(UiKeys.DYNAMIC_COLOR, dynamicColor)
        accent = o.optString(UiKeys.ACCENT, accent)
        bouncePercent = o.optInt(UiKeys.BOUNCE, bouncePercent).coerceIn(0, 30)
        pressPercent = o.optInt(UiKeys.PRESS, pressPercent).coerceIn(0, 10)
        switchBouncePercent = o.optInt(UiKeys.SWITCH_BOUNCE_PERCENT, switchBouncePercent)
            .coerceIn(0, 20)
        animSpeedPercent = o.optInt(UiKeys.ANIM_SPEED, animSpeedPercent).coerceIn(50, 200)
        colorStyle = ColorStyle.of(o.optString(UiKeys.COLOR_STYLE, null))
        colorSpec = ColorSpec.of(o.optString(UiKeys.COLOR_SPEC, null))
        bottomBarMd3 = o.optBoolean(UiKeys.BOTTOM_BAR_MD3, bottomBarMd3)
        floatingBottomBar = o.optBoolean(UiKeys.FLOATING_BOTTOM_BAR, floatingBottomBar)
        bottomBarLabels = o.optBoolean(UiKeys.BOTTOM_BAR_LABELS, bottomBarLabels)
        gridLayout = o.optBoolean(UiKeys.GRID_LAYOUT, gridLayout)
        gridFill = o.optBoolean(UiKeys.GRID_FILL, gridFill)
        touchDebug = o.optBoolean(UiKeys.TOUCH_DEBUG, touchDebug)
        homeGradient = o.optBoolean(UiKeys.HOME_GRADIENT, homeGradient)
        tabAnimation = o.optBoolean(UiKeys.TAB_ANIMATION, tabAnimation)
        pageTransition = o.optBoolean(UiKeys.PAGE_TRANSITION, pageTransition)
        updateCheck = o.optBoolean(UiKeys.UPDATE_CHECK, updateCheck)
        updateCheckCi = o.optBoolean(UiKeys.UPDATE_CHECK_CI, updateCheckCi)
        persist()
    }

    private fun persist() {
        prefs?.edit()?.apply {
            putBoolean(UiKeys.DYNAMIC_COLOR, dynamicColor)
            putString(UiKeys.ACCENT, accent)
            putInt(UiKeys.BOUNCE, bouncePercent)
            putInt(UiKeys.PRESS, pressPercent)
            putInt(UiKeys.SWITCH_BOUNCE_PERCENT, switchBouncePercent)
            putInt(UiKeys.ANIM_SPEED, animSpeedPercent)
            putString(UiKeys.COLOR_STYLE, colorStyle.name)
            putString(UiKeys.COLOR_SPEC, colorSpec.name)
            putBoolean(UiKeys.BOTTOM_BAR_MD3, bottomBarMd3)
            putBoolean(UiKeys.FLOATING_BOTTOM_BAR, floatingBottomBar)
            putBoolean(UiKeys.BOTTOM_BAR_LABELS, bottomBarLabels)
            putBoolean(UiKeys.GRID_LAYOUT, gridLayout)
            putBoolean(UiKeys.GRID_FILL, gridFill)
            putBoolean(UiKeys.TOUCH_DEBUG, touchDebug)
            putBoolean(UiKeys.HOME_GRADIENT, homeGradient)
            putBoolean(UiKeys.TAB_ANIMATION, tabAnimation)
            putBoolean(UiKeys.PAGE_TRANSITION, pageTransition)
            putBoolean(UiKeys.UPDATE_CHECK, updateCheck)
            putBoolean(UiKeys.UPDATE_CHECK_CI, updateCheckCi)
        }?.apply()
    }

    /** 完整重置界面偏好：清掉 ui_prefs，并把内存里的状态恢复默认 */
    fun reset(context: Context) {
        val p = prefs ?: context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .also { prefs = it }
        p.edit().clear().apply()

        dynamicColor = true
        accent = DEFAULT_ACCENT
        bouncePercent = DEFAULT_BOUNCE
        pressPercent = DEFAULT_PRESS
        switchBouncePercent = 10
        animSpeedPercent = 100
        colorStyle = ColorStyle.EXPRESSIVE
        colorSpec = ColorSpec.SPEC_2025
        bottomBarMd3 = true
        floatingBottomBar = false
        bottomBarLabels = true
        gridLayout = true
        gridFill = true
        touchDebug = false
        homeGradient = false
        tabAnimation = true
        pageTransition = true
        updateCheck = true
        updateCheckCi = false
    }
}
