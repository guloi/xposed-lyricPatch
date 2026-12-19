package com.lyricpatch.lib.custom

import com.lyricpatch.core.Script as CoreScript

/**
 * App 预览用的脚本入口。
 *
 * 解析和求值直接复用 core 里的 Java 引擎，保证状态栏和预览共用同一套
 * if / 变量 / 函数文法，不再各维护一份表达式解析器。
 */
object Script {

    private var cachedCode: String? = null
    private var cachedPlan: Plan? = null
    private var cachedErrorLine: Int = 0
    private var cachedErrorColumn: Int = 0
    private var cachedError: String = ""
    private var cacheReady: Boolean = false

    @Synchronized
    private fun ensure(code: String) {
        if (cacheReady && cachedCode == code) return
        val core = CoreScript.compile(code)
        cachedCode = code
        cachedPlan = core?.let { Plan(it) }
        cachedErrorLine = CoreScript.lastErrorLine()
        cachedErrorColumn = CoreScript.lastErrorColumn()
        cachedError = CoreScript.lastError()
        cacheReady = true
    }

    fun compile(code: String): Plan? {
        ensure(code)
        return cachedPlan
    }

    /** 解析失败时返回从 1 开始的行号；成功返回 0。 */
    fun errorLine(code: String): Int {
        ensure(code)
        return cachedErrorLine
    }

    /** 解析失败时的具体原因；成功返回空串。 */
    fun errorMessage(code: String): String {
        ensure(code)
        return cachedError
    }

    /** 一次拿到行号、列号和原因，供单点语法提示使用。 */
    fun check(code: String): Check {
        if (code.isBlank()) return Check(0, "", 0)
        ensure(code)
        return Check(cachedErrorLine, cachedError, cachedErrorColumn)
    }

    /** 整段脚本检查：返回所有行上的语法问题；通过时返回空列表。 */
    fun checkAll(code: String): List<Check> {
        if (code.isBlank()) return emptyList()
        ensure(code)
        if (cachedPlan != null) return emptyList()
        val issues = CoreScript.check(code).map { Check(it.line, it.reason, it.column, it.endColumn) }
        if (issues.isNotEmpty()) return issues
        return listOf(Check(cachedErrorLine, cachedError, cachedErrorColumn))
    }

    data class Check(
        val line: Int,
        val reason: String,
        val column: Int = 0,
        val endColumn: Int = 0,
    )

    class Plan internal constructor(private val plan: CoreScript.Plan) {
        fun hasBackgroundOutputs(): Boolean = plan.hasBackgroundOutputs()

        fun run(
            t: Float,
            i: Int,
            n: Int,
            p: Float,
            cover: FloatArray? = null,
        ): Output {
            val out = plan.run(t.toDouble(), i, n, p.toDouble(), cover)
            return Output(
                out.alpha, out.mix, out.hue, out.light, out.hasColor, out.r, out.g, out.b,
                out.bgMode, out.bgColor1, out.bgColor2, out.bgAlpha, out.bgRadius,
            )
        }
    }

    data class Output(
        val alpha: Float,
        val mix: Float,
        val hue: Float,
        val light: Float,
        val hasColor: Boolean,
        val r: Float,
        val g: Float,
        val b: Float,
        val bgMode: Double,
        val bgColor1: Double,
        val bgColor2: Double,
        val bgAlpha: Double,
        val bgRadius: Double,
    )
}
