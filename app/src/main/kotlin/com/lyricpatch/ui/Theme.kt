package com.lyricpatch.ui

import android.content.Context
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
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
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.dynamiccolor.Variant
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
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
        ColorStyle.TONAL -> SchemeTonalSpot(hct, dark, spec.contrast, spec.version,
            DynamicScheme.Platform.PHONE)
        ColorStyle.VIBRANT -> SchemeVibrant(hct, dark, spec.contrast, spec.version,
            DynamicScheme.Platform.PHONE)
        ColorStyle.EXPRESSIVE -> SchemeExpressive(hct, dark, spec.contrast, spec.version,
            DynamicScheme.Platform.PHONE)
        ColorStyle.FIDELITY -> SchemeFidelity(hct, dark, spec.contrast, spec.version,
            DynamicScheme.Platform.PHONE)
        ColorStyle.MONO -> SchemeMonochrome(hct, dark, spec.contrast, spec.version,
            DynamicScheme.Platform.PHONE)
    }
}

/** 动态取色实际生效的条件：minSdk 37 下只看用户开关 */
fun dynamicColorActive(): Boolean = UiPrefs.dynamicColor

/**
 * 系统壁纸的 Material You 主色 / 三色，供自定义高亮的“莫奈取色”使用。
 * 这里有意不检查 UiPrefs.dynamicColor：高亮页可以单独选择跟随壁纸配色。
 */
internal fun dynamicHighlightColors(context: Context, dark: Boolean): Pair<Color, Color>? =
    runCatching {
        dynamicCoreScheme(context, dark)?.let { it.primary to it.tertiary }
    }.getOrNull()

private fun schemeToColorScheme(scheme: DynamicScheme, dark: Boolean): ColorScheme {
    val colors = MaterialDynamicColors()
    fun role(color: DynamicColor): Color = Color(color.getArgb(scheme))
    val primary = role(colors.primary)
    val primaryContainer = role(colors.primaryContainer)
    val secondary = role(colors.secondary)
    val secondaryContainer = role(colors.secondaryContainer)
    val tertiary = role(colors.tertiary)
    val tertiaryContainer = role(colors.tertiaryContainer)
    // piliruao 的 material3Legacy 表面色：深色用 neutral tone 10，浅色用 99。
    // 颜色库默认是 6 / 98，背景会更暗、和卡片反差更大。
    val legacySurface = Color(scheme.neutralPalette.tone(if (dark) 10 else 99))
    return if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = role(colors.onPrimary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = role(colors.onPrimaryContainer),
            inversePrimary = role(colors.inversePrimary),
            secondary = secondary,
            onSecondary = role(colors.onSecondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = role(colors.onSecondaryContainer),
            tertiary = tertiary,
            onTertiary = role(colors.onTertiary),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = role(colors.onTertiaryContainer),
            background = legacySurface,
            onBackground = role(colors.onBackground),
            surface = legacySurface,
            onSurface = role(colors.onSurface),
            surfaceVariant = role(colors.surfaceVariant),
            onSurfaceVariant = role(colors.onSurfaceVariant),
            surfaceTint = role(colors.surfaceTint),
            inverseSurface = role(colors.inverseSurface),
            inverseOnSurface = role(colors.inverseOnSurface),
            error = role(colors.error),
            onError = role(colors.onError),
            errorContainer = role(colors.errorContainer),
            onErrorContainer = role(colors.onErrorContainer),
            outline = role(colors.outline),
            outlineVariant = role(colors.outlineVariant),
            scrim = role(colors.scrim),
            surfaceBright = role(colors.surfaceBright),
            surfaceDim = role(colors.surfaceDim),
            surfaceContainer = role(colors.surfaceContainer),
            surfaceContainerHigh = role(colors.surfaceContainerHigh),
            surfaceContainerHighest = role(colors.surfaceContainerHighest),
            surfaceContainerLow = role(colors.surfaceContainerLow),
            surfaceContainerLowest = role(colors.surfaceContainerLowest),
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = role(colors.onPrimary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = role(colors.onPrimaryContainer),
            inversePrimary = role(colors.inversePrimary),
            secondary = secondary,
            onSecondary = role(colors.onSecondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = role(colors.onSecondaryContainer),
            tertiary = tertiary,
            onTertiary = role(colors.onTertiary),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = role(colors.onTertiaryContainer),
            background = legacySurface,
            onBackground = role(colors.onBackground),
            surface = legacySurface,
            onSurface = role(colors.onSurface),
            surfaceVariant = role(colors.surfaceVariant),
            onSurfaceVariant = role(colors.onSurfaceVariant),
            surfaceTint = role(colors.surfaceTint),
            inverseSurface = role(colors.inverseSurface),
            inverseOnSurface = role(colors.inverseOnSurface),
            error = role(colors.error),
            onError = role(colors.onError),
            errorContainer = role(colors.errorContainer),
            onErrorContainer = role(colors.onErrorContainer),
            outline = role(colors.outline),
            outlineVariant = role(colors.outlineVariant),
            scrim = role(colors.scrim),
            surfaceBright = role(colors.surfaceBright),
            surfaceDim = role(colors.surfaceDim),
            surfaceContainer = role(colors.surfaceContainer),
            surfaceContainerHigh = role(colors.surfaceContainerHigh),
            surfaceContainerHighest = role(colors.surfaceContainerHighest),
            surfaceContainerLow = role(colors.surfaceContainerLow),
            surfaceContainerLowest = role(colors.surfaceContainerLowest),
        )
    }
}

fun seededScheme(
    hex: String,
    style: ColorStyle,
    spec: ColorSpec,
    dark: Boolean,
): ColorScheme =
    schemeToColorScheme(materialScheme(accentColor(hex), style, spec, dark), dark)

private data class PaletteSpec(
    val hue: Double,
    val chroma: Double,
    val keyColor: Int,
)

/**
 * 旧版颜色库没有 TonalPalette.fromList，这里按同样规则从系统 13 色推导色相/色度：
 * 取 chroma 最大的颜色，忽略接近纯白的高明度色。
 */
private fun paletteSpec(colors: IntArray): PaletteSpec {
    var bestHue = 0.0
    var bestChroma = -1.0
    var keyColor = colors.firstOrNull ?: 0
    for (argb in colors) {
        val hct = Hct.fromInt(argb)
        if (hct.getTone() > 98.0) continue
        val chroma = hct.getChroma()
        if (chroma > bestChroma) {
            bestChroma = chroma
            bestHue = hct.getHue()
            keyColor = argb
        }
    }
    if (bestChroma < 0.0) {
        bestChroma = 0.0
        bestHue = Hct.fromInt(keyColor).getHue()
    }
    return PaletteSpec(bestHue, bestChroma, keyColor)
}

/**
 * Android 12+ 的动态取色核心色板。顺序与 dynamic_color 插件一致：
 * accent1/2/3 + neutral1/2，每组 13 个 tone（1000 → 0）。
 */
private val SYSTEM_PALETTE_IDS = intArrayOf(
    // accent1
    android.R.color.system_accent1_1000,
    android.R.color.system_accent1_900,
    android.R.color.system_accent1_800,
    android.R.color.system_accent1_700,
    android.R.color.system_accent1_600,
    android.R.color.system_accent1_500,
    android.R.color.system_accent1_400,
    android.R.color.system_accent1_300,
    android.R.color.system_accent1_200,
    android.R.color.system_accent1_100,
    android.R.color.system_accent1_50,
    android.R.color.system_accent1_10,
    android.R.color.system_accent1_0,
    // accent2
    android.R.color.system_accent2_1000,
    android.R.color.system_accent2_900,
    android.R.color.system_accent2_800,
    android.R.color.system_accent2_700,
    android.R.color.system_accent2_600,
    android.R.color.system_accent2_500,
    android.R.color.system_accent2_400,
    android.R.color.system_accent2_300,
    android.R.color.system_accent2_200,
    android.R.color.system_accent2_100,
    android.R.color.system_accent2_50,
    android.R.color.system_accent2_10,
    android.R.color.system_accent2_0,
    // accent3
    android.R.color.system_accent3_1000,
    android.R.color.system_accent3_900,
    android.R.color.system_accent3_800,
    android.R.color.system_accent3_700,
    android.R.color.system_accent3_600,
    android.R.color.system_accent3_500,
    android.R.color.system_accent3_400,
    android.R.color.system_accent3_300,
    android.R.color.system_accent3_200,
    android.R.color.system_accent3_100,
    android.R.color.system_accent3_50,
    android.R.color.system_accent3_10,
    android.R.color.system_accent3_0,
    // neutral1
    android.R.color.system_neutral1_1000,
    android.R.color.system_neutral1_900,
    android.R.color.system_neutral1_800,
    android.R.color.system_neutral1_700,
    android.R.color.system_neutral1_600,
    android.R.color.system_neutral1_500,
    android.R.color.system_neutral1_400,
    android.R.color.system_neutral1_300,
    android.R.color.system_neutral1_200,
    android.R.color.system_neutral1_100,
    android.R.color.system_neutral1_50,
    android.R.color.system_neutral1_10,
    android.R.color.system_neutral1_0,
    // neutral2
    android.R.color.system_neutral2_1000,
    android.R.color.system_neutral2_900,
    android.R.color.system_neutral2_800,
    android.R.color.system_neutral2_700,
    android.R.color.system_neutral2_600,
    android.R.color.system_neutral2_500,
    android.R.color.system_neutral2_400,
    android.R.color.system_neutral2_300,
    android.R.color.system_neutral2_200,
    android.R.color.system_neutral2_100,
    android.R.color.system_neutral2_50,
    android.R.color.system_neutral2_10,
    android.R.color.system_neutral2_0,
)

private fun systemPaletteColors(context: Context): IntArray? {
    return runCatching {
        val resources = context.resources
        IntArray(SYSTEM_PALETTE_IDS.size) { index ->
            resources.getColor(SYSTEM_PALETTE_IDS[index], context.theme)
        }
    }.getOrNull()
}

/**
 * 按 piliruao 的做法，从 Android 系统核心色板重建 tonalSpot 动态配色。
 * 之前拿 Compose 算好的角色色再改，会丢掉核心色板的原始色度，也和参考应用不一致。
 */
private fun dynamicCoreScheme(context: Context, dark: Boolean): ColorScheme? {
    val colors = systemPaletteColors(context) ?: return null
    if (colors.size < 65) return null
    val specs = List(5) { index ->
        paletteSpec(colors.copyOfRange(index * 13, index * 13 + 13))
    }
    val style = UiPrefs.colorStyle
    val spec = UiPrefs.colorSpec
    val seed = Color(specs[0].keyColor)
    // TONAL 保留系统核心色板（与原动态取色一致）；其他风格按当前规范从壁纸主色生成。
    val scheme = if (style == ColorStyle.TONAL) {
        val palettes = specs.map { TonalPalette.fromHueAndChroma(it.hue, it.chroma) }
        DynamicScheme(
            sourceColorHctList = listOf(Hct.fromInt(specs[0].keyColor)),
            variant = Variant.TONAL_SPOT,
            isDark = dark,
            contrastLevel = spec.contrast,
            specVersion = spec.version,
            primaryPalette = palettes[0],
            secondaryPalette = palettes[1],
            tertiaryPalette = palettes[2],
            neutralPalette = palettes[3],
            neutralVariantPalette = palettes[4],
        )
    } else {
        materialScheme(seed, style, spec, dark)
    }
    return schemeToColorScheme(scheme, dark)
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
        Color(colors.primary.getArgb(scheme)),
        Color(colors.tertiary.getArgb(scheme)),
        Color(colors.primaryContainer.getArgb(scheme)),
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

@Suppress("DEPRECATION")
private object NoIndication : Indication

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricPatchTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = if (dynamicColorActive()) {
        // 与 piliruao 一致：从系统核心色板重建 tonalSpot 方案。
        // 读不到系统色板（老系统 / 特殊 ROM）时才退回系统现成的动态配色。
        dynamicCoreScheme(context, dark) ?: run {
            val base = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            schemeToColorScheme(
                materialScheme(base.primary, UiPrefs.colorStyle, UiPrefs.colorSpec, dark),
                dark,
            )
        }
    } else {
        seededScheme(UiPrefs.accent, UiPrefs.colorStyle, UiPrefs.colorSpec, dark)
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = ExpressiveTypography,
        shapes = ExpressiveShapes,
    ) {
        CompositionLocalProvider(
            LocalTouchDebug provides UiPrefs.touchDebug,
            LocalIndication provides NoIndication,
            LocalRippleConfiguration provides null,
        ) {
            // 页面内容 + 全局弹窗遮罩：遮罩放在 Activity 这一层，
            // 才能连状态栏那一条一起压暗（弹窗窗口会被系统栏挤在下面）
            Box(Modifier.fillMaxSize()) {
                content()
                DialogScrimOverlay()
            }
        }
    }
}
