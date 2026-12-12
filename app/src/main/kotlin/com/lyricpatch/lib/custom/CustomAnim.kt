package com.lyricpatch.lib.custom

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一条自定义歌词行动画。
 *
 * 数值约定：
 *  - dx / dy：相对自身的百分比，-100 表示往左/上挪一整行宽
 *  - scale / alpha：百分比，100 = 原始大小 / 不透明
 *  - rotation：角度，-30~30
 *  - ms：动画时长
 *  - easing：bounce / overshoot / decel / linear
 */
data class CustomAnim(
    val id: Int,
    val name: String,
    val dx: Float,
    val dy: Float,
    val scale: Float,
    val alpha: Float,
    val rotation: Float,
    val ms: Int,
    val easing: String,
    val delay: Int = 0,
    val pivotX: Float = 50f,
    val pivotY: Float = 50f,
    /** easing = bezier 时的控制点 [x1,y1,x2,y2]；其它缓动为空 */
    val bezier: List<Float> = emptyList(),
    /** easing = expr 时的表达式列表（可以多条叠加） */
    val exprs: List<String> = emptyList(),
    /** 多条表达式的合成方式：avg / add / mul */
    val exprMode: String = "avg",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("dx", dx.toDouble())
        put("dy", dy.toDouble())
        put("scale", scale.toDouble())
        put("alpha", alpha.toDouble())
        put("rotation", rotation.toDouble())
        put("ms", ms)
        put("easing", easing)
        put("delay", delay)
        put("pivotX", pivotX.toDouble())
        put("pivotY", pivotY.toDouble())
        if (bezier.size == 4) {
            put("bezier", JSONArray().apply { bezier.forEach { put(it.toDouble()) } })
        }
        if (exprs.isNotEmpty()) {
            put("exprs", JSONArray().apply { exprs.forEach { put(it) } })
            put("exprMode", exprMode)
        }
    }

    /** 一行摘要，列表里直接看 */
    fun summary(): String {
        val parts = ArrayList<String>()
        if (dx != 0f || dy != 0f) parts += "位移 ${dx.toInt()}%,${dy.toInt()}%"
        if (scale != 100f) parts += "缩放 ${scale.toInt()}%"
        if (alpha != 0f) parts += "透明 ${alpha.toInt()}%"
        if (rotation != 0f) parts += "旋转 ${rotation.toInt()}°"
        if (delay > 0) parts += "延迟 ${delay}ms"
        if (pivotX != 50f || pivotY != 50f) {
            parts += "轴心 ${pivotX.toInt()}%,${pivotY.toInt()}%"
        }
        parts += "${ms}ms"
        parts += if (easing == "expr") "表达式"
        else if (easing == "bezier") "自定义曲线"
        else EASING_OPTIONS.firstOrNull { it.first == easing }?.second ?: easing
        return parts.joinToString(" · ")
    }

    companion object {
        const val KEY = "custom_anims"

        fun parse(raw: String): List<CustomAnim> = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                fromJson(arr.optJSONObject(i))
            }
        }.getOrElse { emptyList() }

        fun encode(list: List<CustomAnim>): String = runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            arr.toString()
        }.getOrElse { "[]" }

        fun fromJson(o: JSONObject?): CustomAnim? {
            if (o == null) return null
            return CustomAnim(
                id = o.optInt("id", 0),
                name = o.optString("name", "自定义").ifBlank { "自定义" },
                dx = o.optDouble("dx", 0.0).toFloat(),
                dy = o.optDouble("dy", 0.0).toFloat(),
                scale = o.optDouble("scale", 94.0).toFloat(),
                alpha = o.optDouble("alpha", 0.0).toFloat(),
                rotation = o.optDouble("rotation", 0.0).toFloat(),
                ms = o.optInt("ms", 260),
                easing = o.optString("easing", "bounce"),
                delay = o.optInt("delay", 0),
                pivotX = o.optDouble("pivotX", 50.0).toFloat(),
                pivotY = o.optDouble("pivotY", 50.0).toFloat(),
                bezier = o.optJSONArray("bezier")?.let { arr ->
                    (0 until arr.length()).map { arr.optDouble(it).toFloat() }
                } ?: emptyList(),
                exprs = o.optJSONArray("exprs")?.let { arr ->
                    (0 until arr.length()).mapNotNull { arr.optString(it, "").takeIf { s -> s.isNotBlank() } }
                } ?: emptyList(),
                exprMode = o.optString("exprMode", "avg"),
            )
        }

        fun newId(list: List<CustomAnim>): Int = (list.maxOfOrNull { it.id } ?: 0) + 1

        fun default(id: Int): CustomAnim = CustomAnim(
            id = id,
            name = "自定义 $id",
            dx = 0f,
            dy = 30f,
            scale = 90f,
            alpha = 0f,
            rotation = 0f,
            ms = 260,
            easing = "bounce",
            delay = 0,
            pivotX = 50f,
            pivotY = 50f,
        )
    }
}

/** 缓动选项：写进配置的值 → 显示文案 */
val EASING_OPTIONS = listOf(
    "bounce" to "回弹",
    "overshoot" to "过冲",
    "decel" to "缓出",
    "linear" to "匀速",
    "ease-in" to "缓入",
    "ease-in-out" to "缓入缓出",
    "sine" to "正弦",
    "elastic" to "弹性",
    "back" to "回冲",
    "circular" to "圆弧",
    "bezier" to "自定义曲线",
    "expr" to "表达式",
)