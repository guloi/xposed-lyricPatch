package com.lyricpatch.lib.custom

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 逐字高亮脚本：多行赋值脚本，逐词执行。
 *
 * 每行 `名字 = 表达式`（可以写 `let 名字 =`），按顺序执行，后面的行能用前面的变量。
 * 内置变量：t 当前词进度（0~1）、i 词序号、n 总词数、p 整行进度（0~1）、pi、e。
 * 输出变量（脚本可以改）：
 *   alpha  0~1    这一词的透明度
 *   mix    0~1    颜色在颜色 1 / 颜色 2 之间的位置
 *   hue    -180~180  色相旋转（度）
 *   light  0~2    明度倍数
 *
 * 表达式支持 + - * / % ^、括号、比较（> < >= <= == != 返回 1/0）、
 * 以及 sin cos tan asin acos atan sqrt abs exp ln log floor ceil round min max pow clamp
 * step smoothstep select(cond,a,b)（cond 非 0 取 a，否则 b）。
 *
 * 安全：纯解释执行，不联网、不读写文件、不反射、不执行任意代码；
 * 行数 / 行长有上限，求值异常或得到 NaN 时退回默认值。
 */
object Script {

    const val MAX_LINES = 32
    const val MAX_LINE_LEN = 160
    const val MAX_CODE_LEN = 4000

    data class Output(val alpha: Float, val mix: Float, val hue: Float, val light: Float)

    internal class Line(val name: String, val fn: (Vars) -> Double)

    class Plan internal constructor(private val lines: List<Line>) {
        fun run(t: Float, i: Int, n: Int, p: Float): Output {
            val env = HashMap<String, Double>(16)
            val vars = Vars { name ->
                val v = env[name]
                if (v != null) v else when (name) {
                    "t", "x" -> t.toDouble()
                    "i" -> i.toDouble()
                    "n" -> n.toDouble()
                    "p" -> p.toDouble()
                    else -> Double.NaN
                }
            }
            for (line in lines) {
                val v = runCatching { line.fn(vars) }.getOrNull() ?: Double.NaN
                env[line.name] = v
            }
            fun out(name: String, def: Double): Float {
                val v = env[name] ?: return def.toFloat()
                return if (v.isNaN() || v.isInfinite()) def.toFloat() else v.toFloat()
            }
            return Output(
                alpha = out("alpha", 1.0).coerceIn(0f, 1.5f),
                mix = out("mix", 0.0).coerceIn(0f, 1f),
                hue = out("hue", 0.0).coerceIn(-180f, 180f),
                light = out("light", 1.0).coerceIn(0f, 2f),
            )
        }
    }

    /** @return 解析失败返回 null */
    fun compile(code: String): Plan? {
        if (code.isBlank() || code.length > MAX_CODE_LEN) return null
        val lines = ArrayList<Line>()
        for (raw in code.split('\n')) {
            var line = raw.substringBefore("//").substringBefore("#").trim()
            if (line.isEmpty()) continue
            if (line.length > MAX_LINE_LEN) return null
            if (line.startsWith("let ")) line = line.substring(4).trim()
            val eq = line.indexOf('=')
            if (eq <= 0) return null
            // 跳过 >= <= == !=
            if (eq + 1 < line.length && line[eq + 1] == '=') return null
            if (eq > 0 && (line[eq - 1] == '>' || line[eq - 1] == '<' || line[eq - 1] == '!'
                        || line[eq - 1] == '=')) return null
            val name = line.substring(0, eq).trim()
            val expr = line.substring(eq + 1).trim()
            if (!name.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) || expr.isEmpty()) return null
            val fn = Parser(expr).parseAll() ?: return null
            lines.add(Line(name, fn))
            if (lines.size > MAX_LINES) return null
        }
        return if (lines.isEmpty()) null else Plan(lines)
    }

    fun interface Vars {
        fun get(name: String): Double
    }
}
private class Parser(private val src: String) {
    private var pos = 0

    fun parseAll(): ((Script.Vars) -> Double)? = runCatching {
        val node = parseCompare()
        skipSpace()
        if (pos != src.length) error("trailing")
        node
    }.getOrNull()

    private fun parseCompare(): (Script.Vars) -> Double {
        var left = parseAdd()
        while (true) {
            skipSpace()
            val op = when {
                src.startsWith(">=", pos) -> ">="
                src.startsWith("<=", pos) -> "<="
                src.startsWith("==", pos) -> "=="
                src.startsWith("!=", pos) -> "!="
                peek() == '>' -> ">"
                peek() == '<' -> "<"
                else -> null
            } ?: break
            pos += op.length
            val right = parseAdd()
            val l = left
            left = { v ->
                val a = l(v)
                val b = right(v)
                val r = when (op) {
                    ">=" -> a >= b
                    "<=" -> a <= b
                    "==" -> a == b
                    "!=" -> a != b
                    ">" -> a > b
                    else -> a < b
                }
                if (r) 1.0 else 0.0
            }
        }
        return left
    }

    private fun parseAdd(): (Script.Vars) -> Double {
        var left = parseTerm()
        while (true) {
            skipSpace()
            val c = peek()
            if (c != '+' && c != '-') break
            pos++
            val right = parseTerm()
            val l = left
            left = if (c == '+') { v -> l(v) + right(v) } else { v -> l(v) - right(v) }
        }
        return left
    }

    private fun parseTerm(): (Script.Vars) -> Double {
        var left = parseUnary()
        while (true) {
            skipSpace()
            val c = peek()
            if (c != '*' && c != '/' && c != '%') break
            pos++
            val right = parseUnary()
            val l = left
            left = when (c) {
                '*' -> { v -> l(v) * right(v) }
                '/' -> { v -> l(v) / right(v) }
                else -> { v -> l(v) % right(v) }
            }
        }
        return left
    }

    private fun parseUnary(): (Script.Vars) -> Double {
        skipSpace()
        val c = peek()
        if (c == '-') {
            pos++
            val inner = parseUnary()
            return { v -> -inner(v) }
        }
        if (c == '+') {
            pos++
            return parseUnary()
        }
        return parsePower()
    }

    private fun parsePower(): (Script.Vars) -> Double {
        val base = parsePrimary()
        skipSpace()
        if (peek() == '^') {
            pos++
            val exp = parseUnary()
            return { v -> base(v).pow(exp(v)) }
        }
        return base
    }

    private fun parsePrimary(): (Script.Vars) -> Double {
        skipSpace()
        val c = peek()
        if (c == '(') {
            pos++
            val inner = parseCompare()
            skipSpace()
            expect(')')
            return inner
        }
        if (c.isDigit() || c == '.') return parseNumber()
        if (c.isLetter() || c == '_') return parseName()
        error("unexpected")
    }

    private fun parseNumber(): (Script.Vars) -> Double {
        val start = pos
        while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
        val value = src.substring(start, pos).toDouble()
        return { _ -> value }
    }

    private fun parseName(): (Script.Vars) -> Double {
        val start = pos
        while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
        val name = src.substring(start, pos).lowercase()
        skipSpace()
        if (peek() != '(') {
            return when (name) {
                "pi" -> { _ -> PI }
                "e" -> { _ -> kotlin.math.E }
                else -> { v -> v.get(name) }
            }
        }
        pos++
        val args = ArrayList<(Script.Vars) -> Double>()
        skipSpace()
        if (peek() != ')') {
            while (true) {
                args.add(parseCompare())
                skipSpace()
                if (peek() == ',') { pos++; continue }
                break
            }
        }
        skipSpace()
        expect(')')
        return function(name, args)
    }

    private fun function(name: String, args: List<(Script.Vars) -> Double>): (Script.Vars) -> Double {
        fun need(n: Int) { if (args.size != n) error("arity") }
        when (name) {
            "sin" -> { need(1); val a = args[0]; return { v -> sin(a(v)) } }
            "cos" -> { need(1); val a = args[0]; return { v -> cos(a(v)) } }
            "tan" -> { need(1); val a = args[0]; return { v -> tan(a(v)) } }
            "asin" -> {
                need(1); val a = args[0]
                return { v -> asin(a(v).coerceIn(-1.0, 1.0)) }
            }
            "acos" -> {
                need(1); val a = args[0]
                return { v -> acos(a(v).coerceIn(-1.0, 1.0)) }
            }
            "atan" -> { need(1); val a = args[0]; return { v -> atan(a(v)) } }
            "sqrt" -> { need(1); val a = args[0]; return { v -> sqrt(max(0.0, a(v))) } }
            "abs" -> { need(1); val a = args[0]; return { v -> abs(a(v)) } }
            "exp" -> { need(1); val a = args[0]; return { v -> exp(a(v)) } }
            "ln" -> { need(1); val a = args[0]; return { v -> ln(max(1e-9, a(v))) } }
            "log" -> { need(1); val a = args[0]; return { v -> log10(max(1e-9, a(v))) } }
            "floor" -> { need(1); val a = args[0]; return { v -> floor(a(v)) } }
            "ceil" -> { need(1); val a = args[0]; return { v -> ceil(a(v)) } }
            "round" -> { need(1); val a = args[0]; return { v -> round(a(v)) } }
            "min" -> {
                need(2); val a = args[0]; val b = args[1]
                return { v -> min(a(v), b(v)) }
            }
            "max" -> {
                need(2); val a = args[0]; val b = args[1]
                return { v -> max(a(v), b(v)) }
            }
            "pow" -> {
                need(2); val a = args[0]; val b = args[1]
                return { v -> a(v).pow(b(v)) }
            }
            "clamp" -> {
                need(3); val x = args[0]; val lo = args[1]; val hi = args[2]
                return { v -> x(v).coerceIn(min(lo(v), hi(v)), max(lo(v), hi(v))) }
            }
            "step" -> {
                need(2); val edge = args[0]; val x = args[1]
                return { v -> if (x(v) >= edge(v)) 1.0 else 0.0 }
            }
            "smoothstep" -> {
                need(3); val e0 = args[0]; val e1 = args[1]; val x = args[2]
                return { v ->
                    val lo = min(e0(v), e1(v))
                    val hi = max(e0(v), e1(v))
                    val u = ((x(v) - lo) / (hi - lo).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
                    u * u * (3 - 2 * u)
                }
            }
            "select", "if" -> {
                need(3); val c = args[0]; val a = args[1]; val b = args[2]
                return { v -> if (c(v) != 0.0) a(v) else b(v) }
            }
            else -> error("unknown function")
        }
    }

    private fun skipSpace() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

    private fun expect(c: Char) {
        if (peek() != c) error("expected")
        pos++
    }
}
