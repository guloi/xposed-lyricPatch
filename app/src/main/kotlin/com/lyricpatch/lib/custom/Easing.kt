package com.lyricpatch.lib.custom

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 缓动函数：和 SystemUI 里 LyricStyle#easingInterpolator 同一套公式。
 * 编辑器预览、曲线绘制都用这里，保证「预览看到的」和「状态栏实际播的」一致。
 */
object Easing {

    /** 采样一条缓动曲线，用来画图 / 拖控制点 */
    fun sample(easing: String, bezier: List<Float>, exprs: List<String>, steps: Int = 48): List<Float> {
        val fn = of(easing, bezier, exprs)
        return (0..steps).map { fn(it.toFloat() / steps) }
    }

    /** 取缓动函数；bezier / 表达式不合法时退回回弹或线性 */
    fun of(
        easing: String,
        bezier: List<Float>,
        exprs: List<String> = emptyList(),
        exprMode: String = "avg",
    ): (Float) -> Float {
        return when (easing) {
            "linear" -> { t -> t }
            "decel", "ease-out", "easeout" -> { t -> 1f - (1f - t) * (1f - t) }
            "ease-in", "easein" -> { t -> t * t }
            "ease-in-out", "easeinout" -> { t -> ((1.0 - cos(PI * t)) / 2.0).toFloat() }
            "sine" -> { t -> (1.0 - cos(t * PI / 2.0)).toFloat() }
            "elastic" -> { t ->
                (2.0.pow(-10.0 * t) * sin((t - 0.075) * (2.0 * PI) / 0.3) + 1.0).toFloat()
            }
            "back" -> { t ->
                val c1 = 1.70158f
                val u = t - 1f
                1f + (c1 + 1f) * u * u * u + c1 * u * u
            }
            "circular", "circ" -> { t -> sqrt(1.0 - (1.0 - t) * (1.0 - t)).toFloat() }
            "overshoot" -> { t -> overshoot(t, 1.2f) }
            "bezier" -> if (bezier.size == 4) {
                cubic(bezier[0], bezier[1], bezier[2], bezier[3])
            } else {
                { t -> overshoot(t, 1.8f) }
            }
            "expr" -> {
                val fn = Expr.combine(exprs, exprMode)
                if (fn == null) {
                    // 状态栏的 easingInterpolator 在表达式全坏时退回回弹，而不是线性
                    { t -> overshoot(t, 1.8f) }
                } else {
                    { t ->
                        val v = fn(t)
                        if (v.isNaN() || v.isInfinite()) t else v
                    }
                }
            }
            else -> { t -> overshoot(t, 1.8f) }
        }
    }

    private fun overshoot(t: Float, tension: Float): Float {
        val u = t - 1f
        return u * u * ((tension + 1f) * u + tension) + 1f
    }

    /**
     * 三次贝塞尔缓动：控制点 (x1,y1)、(x2,y2)，起点 (0,0)、终点 (1,1)。
     * 先按 x 反解参数 t（二分足够准），再取 y。
     */
    fun cubic(x1: Float, y1: Float, x2: Float, y2: Float): (Float) -> Float {
        val cx1 = x1.coerceIn(0f, 1f)
        val cx2 = x2.coerceIn(0f, 1f)
        return { x ->
            val target = x.coerceIn(0f, 1f)
            var lo = 0f
            var hi = 1f
            var t = target
            repeat(22) {
                val mid = (lo + hi) / 2f
                if (curve(cx1, cx2, mid) < target) lo = mid else hi = mid
                t = mid
            }
            curve(y1, y2, t)
        }
    }

    /** 一维贝塞尔：p0=0, p1, p2, p3=1 */
    private fun curve(p1: Float, p2: Float, t: Float): Float {
        val u = 1f - t
        return 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t
    }
}
