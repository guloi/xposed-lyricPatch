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
    }

    /** 一行摘要，列表里直接看 */
    fun summary(): String {
        val parts = ArrayList<String>()
        if (dx != 0f || dy != 0f) parts += "位移 ${dx.toInt()}%,${dy.toInt()}%"
        if (scale != 100f) parts += "缩放 ${scale.toInt()}%"
        if (alpha != 0f) parts += "透明 ${alpha.toInt()}%"
        if (rotation != 0f) parts += "旋转 ${rotation.toInt()}°"
        parts += "${ms}ms"
        parts += EASING_OPTIONS.firstOrNull { it.first == easing }?.second ?: easing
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
        )
    }
}

/** 缓动选项：写进配置的值 → 显示文案 */
val EASING_OPTIONS = listOf(
    "bounce" to "回弹",
    "overshoot" to "过冲",
    "decel" to "缓出",
    "linear" to "匀速",
)
