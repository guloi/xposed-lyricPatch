package com.lyricpatch.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sasikanth.material.color.utilities.dynamiccolor.DynamicColor
import dev.sasikanth.material.color.utilities.dynamiccolor.MaterialDynamicColors
import dev.sasikanth.material.color.utilities.hct.Hct
import dev.sasikanth.material.color.utilities.scheme.DynamicScheme
import dev.sasikanth.material.color.utilities.scheme.SchemeExpressive
import dev.sasikanth.material.color.utilities.scheme.SchemeFidelity
import dev.sasikanth.material.color.utilities.scheme.SchemeMonochrome
import dev.sasikanth.material.color.utilities.scheme.SchemeTonalSpot
import dev.sasikanth.material.color.utilities.scheme.SchemeVibrant
import com.lyricpatch.lib.color.ColorSpec
import com.lyricpatch.lib.color.ColorStyle
import com.lyricpatch.lib.DialogScrimOverlay
import com.lyricpatch.lib.LocalTouchDebug
import com.lyricpatch.lib.color.accentColor

/**
 * 自定义主题色：用 Material Color Utilities 的 HCT 调色板生成整套 M3 配色。
 * 这与 piliruao 使用的取色库一致，不再手算 HSL 近似。
 */
private fun materialScheme(
    seed: Color,
    style: ColorStyle,
    spec: ColorSpec,
    dark: Boolean,
): DynamicScheme {
    val hct = Hct.fromInt(seed.toArgb())
    return when (style) {
        ColorStyle.TONAL -> SchemeTonalSpot(hct, dark, spec.contrast)
        ColorStyle.VIBRANT -> SchemeVibrant(hct, dark, spec.contrast)
        ColorStyle.EXPRESSIVE -> SchemeExpressive(hct, dark, spec.contrast)
        ColorStyle.FIDELITY -> SchemeFidelity(hct, dark, spec.contrast)
        ColorStyle.MONO -> SchemeMonochrome(hct, dark, spec.contrast)
    }
}

/** 动态取色实际生效的条件：用户开启 + Android 12 及以上 */
fun dynamicColorActive(): Boolean =
    UiPrefs.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

fun seededScheme(
    hex: String,
    style: ColorStyle,
    spec: ColorSpec,
    dark: Boolean,
): ColorScheme {
    val scheme = materialScheme(accentColor(hex), style, spec, dark)
    val colors = MaterialDynamicColors()
    fun role(color: DynamicColor): Color = Color(color.getArgb(scheme))
    val primary = role(colors.primary())
    val primaryContainer = role(colors.primaryContainer())
    val secondary = role(colors.secondary())
    val secondaryContainer = role(colors.secondaryContainer())
    val tertiary = role(colors.tertiary())
    val tertiaryContainer = role(colors.tertiaryContainer())
    // piliruao 的 material3Legacy 表面色：深色用 neutral tone 10，浅色用 99。
    // 颜色库默认是 6 / 98，背景会更暗、和卡片反差更大。
    val legacySurface = Color(scheme.neutralPalette.tone(if (dark) 10 else 99))
    return if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = role(colors.onPrimary()),
            primaryContainer = primaryContainer,
            onPrimaryContainer = role(colors.onPrimaryContainer()),
            inversePrimary = role(colors.inversePrimary()),
            secondary = secondary,
            onSecondary = role(colors.onSecondary()),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = role(colors.onSecondaryContainer()),
            tertiary = tertiary,
            onTertiary = role(colors.onTertiary()),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = role(colors.onTertiaryContainer()),
            background = legacySurface,
            onBackground = role(colors.onBackground()),
            surface = legacySurface,
            onSurface = role(colors.onSurface()),
            surfaceVariant = role(colors.surfaceVariant()),
            onSurfaceVariant = role(colors.onSurfaceVariant()),
            surfaceTint = role(colors.surfaceTint()),
            inverseSurface = role(colors.inverseSurface()),
            inverseOnSurface = role(colors.inverseOnSurface()),
            error = role(colors.error()),
            onError = role(colors.onError()),
            errorContainer = role(colors.errorContainer()),
            onErrorContainer = role(colors.onErrorContainer()),
            outline = role(colors.outline()),
            outlineVariant = role(colors.outlineVariant()),
            scrim = role(colors.scrim()),
            surfaceBright = role(colors.surfaceBright()),
            surfaceDim = role(colors.surfaceDim()),
            surfaceContainer = role(colors.surfaceContainer()),
            surfaceContainerHigh = role(colors.surfaceContainerHigh()),
            surfaceContainerHighest = role(colors.surfaceContainerHighest()),
            surfaceContainerLow = role(colors.surfaceContainerLow()),
            surfaceContainerLowest = role(colors.surfaceContainerLowest()),
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = role(colors.onPrimary()),
            primaryContainer = primaryContainer,
            onPrimaryContainer = role(colors.onPrimaryContainer()),
            inversePrimary = role(colors.inversePrimary()),
            secondary = secondary,
            onSecondary = role(colors.onSecondary()),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = role(colors.onSecondaryContainer()),
            tertiary = tertiary,
            onTertiary = role(colors.onTertiary()),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = role(colors.onTertiaryContainer()),
            background = legacySurface,
            onBackground = role(colors.onBackground()),
            surface = legacySurface,
            onSurface = role(colors.onSurface()),
            surfaceVariant = role(colors.surfaceVariant()),
            onSurfaceVariant = role(colors.onSurfaceVariant()),
            surfaceTint = role(colors.surfaceTint()),
            inverseSurface = role(colors.inverseSurface()),
            inverseOnSurface = role(colors.inverseOnSurface()),
            error = role(colors.error()),
            onError = role(colors.onError()),
            errorContainer = role(colors.errorContainer()),
            onErrorContainer = role(colors.onErrorContainer()),
            outline = role(colors.outline()),
            outlineVariant = role(colors.outlineVariant()),
            scrim = role(colors.scrim()),
            surfaceBright = role(colors.surfaceBright()),
            surfaceDim = role(colors.surfaceDim()),
            surfaceContainer = role(colors.surfaceContainer()),
            surfaceContainerHigh = role(colors.surfaceContainerHigh()),
            surfaceContainerHighest = role(colors.surfaceContainerHighest()),
            surfaceContainerLow = role(colors.surfaceContainerLow()),
            surfaceContainerLowest = role(colors.surfaceContainerLowest()),
        )
    }
}

/** 动态取色也统一到 piliruao 的 legacy 表面色档位（10 / 99）。 */
private fun withLegacySurface(base: ColorScheme, dark: Boolean): ColorScheme {
    val hct = Hct.fromInt(base.surface.toArgb())
    val surface = Color(
        Hct.from(hct.getHue(), hct.getChroma(), if (dark) 10.0 else 99.0).toInt(),
    )
    return base.copy(surface = surface, background = surface)
}

/** 只取三个角色给取色面板画色块，避免为每个预设都构造整套 ColorScheme。 */
fun seedSwatch(
    hex: String,
    style: ColorStyle,
    spec: ColorSpec,
    dark: Boolean,
): Triple<Color, Color, Color> {
    val scheme = materialScheme(accentColor(hex), style, spec, dark)
    val colors = MaterialDynamicColors()
    return Triple(
        Color(colors.primary().getArgb(scheme)),
        Color(colors.tertiary().getArgb(scheme)),
        Color(colors.primaryContainer().getArgb(scheme)),
    )
}

/** Expressive 的字重 / 字距 */
private val ExpressiveTypography: Typography = Typography().let { base ->
    base.copy(
        displaySmall = base.displaySmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.6).sp,
        ),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
    )
}

/** Expressive 的形状令牌 */
private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

@Composable
fun LyricPatchTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = if (dynamicColorActive()) {
        // 参考 piliruao：动态取色直接使用壁纸生成的 Material You 配色，
        // 不再用 HSL 二次改色；色彩风格 / 标准只在关闭动态取色时生效。
        val base = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        withLegacySurface(base, dark)
    } else {
        seededScheme(UiPrefs.accent, UiPrefs.colorStyle, UiPrefs.colorSpec, dark)
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = ExpressiveTypography,
        shapes = ExpressiveShapes,
    ) {
        CompositionLocalProvider(LocalTouchDebug provides UiPrefs.touchDebug) {
            // 页面内容 + 全局弹窗遮罩：遮罩放在 Activity 这一层，
            // 才能连状态栏那一条一起压暗（弹窗窗口会被系统栏挤在下面）
            Box(Modifier.fillMaxSize()) {
                content()
                DialogScrimOverlay()
            }
        }
    }
}
