package com.lyricpatch.lib.custom

import com.lyricpatch.core.Script as CoreScript

/**
 * App 预览用的脚本入口。
 *
 * 解析和求值直接复用 core 里的 Java 引擎，保证状态栏和预览共用同一套
 * if / 变量 / 函数文法，不再各维护一份表达式解析器。
 */
object Script {

    fun compile(code: String): Plan? {
        val plan = CoreScript.compile(code) ?: return null
        return Plan(plan)
    }

    class Plan internal constructor(private val plan: CoreScript.Plan) {
        fun run(
            t: Float,
            i: Int,
            n: Int,
            p: Float,
            cover: FloatArray? = null,
        ): Output {
            val out = plan.run(t.toDouble(), i, n, p.toDouble(), cover)
            return Output(out.alpha, out.mix, out.hue, out.light)
        }
    }

    data class Output(val alpha: Float, val mix: Float, val hue: Float, val light: Float)
}
