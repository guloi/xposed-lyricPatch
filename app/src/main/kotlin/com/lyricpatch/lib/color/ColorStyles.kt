package com.lyricpatch.lib.color

import com.materialkolor.dynamiccolor.ColorSpec as MaterialColorSpec

/**
 * 色彩风格：对应 Material Color Utilities 的官方调色板方案。
 *
 * 参考 piliruao 的 FlexSchemeVariant：柔和 / 鲜明 / 表达 / 忠实 / 单色。
 * 真正的主色、容器色、中性色都由 HCT 调色板计算，不再是 HSL 近似。
 */
enum class ColorStyle(
    val label: String,
) {
    TONAL("柔和"),
    VIBRANT("鲜明"),
    EXPRESSIVE("表达"),
    FIDELITY("忠实"),
    MONO("单色"),
    ;

    companion object {
        fun of(name: String?): ColorStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: TONAL
    }
}

/**
 * 色彩标准：Material 的规范版本 + 对比度档位。
 * 2021 / 2025 / 2026 使用对应版本的 ColorSpec 算法，2025/2026 沿用略高的对比度。
 */
enum class ColorSpec(
    val label: String,
    val version: MaterialColorSpec.SpecVersion,
    val contrast: Double,
) {
    SPEC_2021("SPEC 2021", MaterialColorSpec.SpecVersion.SPEC_2021, 0.0),
    SPEC_2025("SPEC 2025", MaterialColorSpec.SpecVersion.SPEC_2025, 0.5),
    SPEC_2026("SPEC 2026", MaterialColorSpec.SpecVersion.SPEC_2026, 0.5),
    ;

    companion object {
        fun of(name: String?): ColorSpec =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SPEC_2025
    }
}
