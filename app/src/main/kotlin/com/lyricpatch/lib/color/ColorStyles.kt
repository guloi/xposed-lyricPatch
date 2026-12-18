package com.lyricpatch.lib.color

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
 * 色彩标准：Material 的对比度档位。2025 使用略高的对比度，2021 使用经典档位。
 */
enum class ColorSpec(
    val label: String,
    val contrast: Double,
) {
    SPEC_2021("SPEC 2021", 0.0),
    SPEC_2025("SPEC 2025", 0.5),
    ;

    companion object {
        fun of(name: String?): ColorSpec =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SPEC_2025
    }
}
