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

/**
 * 自定义缓动表达式。
 *
 * 变量：t（0~1 的进度），常量 pi / e。
 * 运算：+ - * / % ^ 和括号；函数：sin cos tan asin acos atan sqrt abs exp ln log
 *       floor ceil round min max pow clamp step smoothstep。
 * 例：1-(1-t)^3、sin(t*pi/2)、t*t*(3-2*t)。
 *
 * 解析失败返回 null，由调用方退回默认缓动；SystemUI 侧 core/Expr.java 用同一套文法。
 */
object Expr {

    const val VC = "t"

    fun compile(src: String): ((Float) -> Float)? {
        if (src.isBlank() || src.length > 240) return null
        return runCatching {
            val parser = Parser(src)
            val node = parser.parseExpr()
            parser.ensureEnd()
            val fn: (Float) -> Float = { t -> node(t.toDouble()).toFloat() }
            fn
        }.getOrNull()
    }

    /** 多条表达式合成一条；mode = avg / add / mul */
    fun combine(
        exprs: List<String>,
        mode: String,
    ): ((Float) -> Float)? {
        val fns = exprs.mapNotNull { compile(it) }
        if (fns.isEmpty()) return null
        return { t ->
            when (mode) {
                "add" -> fns.sumOf { it(t).toDouble() }.toFloat()
                "mul" -> fns.fold(1f) { acc, f -> acc * f(t) }
                else -> fns.map { it(t) }.average().toFloat()
            }
        }
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseExpr(): (Double) -> Double {
            var left = parseTerm()
            while (true) {
                skipSpace()
                val c = peek()
                if (c != '+' && c != '-') break
                pos++
                val right = parseTerm()
                val l = left
                left = if (c == '+') { t -> l(t) + right(t) } else { t -> l(t) - right(t) }
            }
            return left
        }

        private fun parseTerm(): (Double) -> Double {
            var left = parseUnary()
            while (true) {
                skipSpace()
                val c = peek()
                if (c != '*' && c != '/' && c != '%') break
                pos++
                val right = parseUnary()
                val l = left
                left = when (c) {
                    '*' -> { t -> l(t) * right(t) }
                    '/' -> { t -> l(t) / right(t) }
                    else -> { t -> l(t) % right(t) }
                }
            }
            return left
        }

        private fun parseUnary(): (Double) -> Double {
            skipSpace()
            val c = peek()
            if (c == '-') {
                pos++
                val inner = parseUnary()
                return { t -> -inner(t) }
            }
            if (c == '+') {
                pos++
                return parseUnary()
            }
            return parsePower()
        }

        private fun parsePower(): (Double) -> Double {
            val base = parsePrimary()
            skipSpace()
            if (peek() == '^') {
                pos++
                val exp = parseUnary()
                return { t -> base(t).pow(exp(t)) }
            }
            return base
        }

        private fun parsePrimary(): (Double) -> Double {
            skipSpace()
            val c = peek()
            if (c == '(') {
                pos++
                val inner = parseExpr()
                skipSpace()
                expect(')')
                return inner
            }
            if (c.isDigit() || c == '.') return parseNumber()
            if (c.isLetter() || c == '_') return parseIdentifierOrCall()
            throw IllegalArgumentException("unexpected '" + c + "' at " + pos)
        }

        private fun parseNumber(): (Double) -> Double {
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            val text = src.substring(start, pos)
            if (text.isEmpty() || text == ".") throw IllegalArgumentException("bad number")
            val value = text.toDouble()
            return { value }
        }

        private fun parseIdentifierOrCall(): (Double) -> Double {
            val start = pos
            while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
            val name = src.substring(start, pos).lowercase()
            skipSpace()
            if (peek() == '(') {
                pos++
                val args = ArrayList<(Double) -> Double>()
                skipSpace()
                if (peek() != ')') {
                    while (true) {
                        args.add(parseExpr())
                        skipSpace()
                        if (peek() == ',') {
                            pos++
                            continue
                        }
                        break
                    }
                }
                skipSpace()
                expect(')')
                return function(name, args)
            }
            return when (name) {
                "t", "x" -> { t: Double -> t }
                "pi" -> { _: Double -> PI }
                "e" -> { _: Double -> kotlin.math.E }
                else -> throw IllegalArgumentException("unknown name " + name)
            }
        }

        private fun function(name: String, args: List<(Double) -> Double>): (Double) -> Double {
            fun need(n: Int) {
                if (args.size != n) throw IllegalArgumentException(name + " 需要 " + n + " 个参数")
            }
            when (name) {
                "sin" -> { need(1); val a = args[0]; return { t: Double -> sin(a(t)) } }
                "cos" -> { need(1); val a = args[0]; return { t: Double -> cos(a(t)) } }
                "tan" -> { need(1); val a = args[0]; return { t: Double -> kotlin.math.tan(a(t)) } }
                "asin" -> {
                    need(1); val a = args[0]
                    return { t: Double -> asin(a(t).coerceIn(-1.0, 1.0)) }
                }
                "acos" -> {
                    need(1); val a = args[0]
                    return { t: Double -> acos(a(t).coerceIn(-1.0, 1.0)) }
                }
                "atan" -> { need(1); val a = args[0]; return { t: Double -> atan(a(t)) } }
                "sqrt" -> { need(1); val a = args[0]; return { t: Double -> sqrt(max(0.0, a(t))) } }
                "abs" -> { need(1); val a = args[0]; return { t: Double -> abs(a(t)) } }
                "exp" -> { need(1); val a = args[0]; return { t: Double -> exp(a(t)) } }
                "ln" -> { need(1); val a = args[0]; return { t: Double -> ln(max(1e-9, a(t))) } }
                "log" -> { need(1); val a = args[0]; return { t: Double -> log10(max(1e-9, a(t))) } }
                "floor" -> { need(1); val a = args[0]; return { t: Double -> floor(a(t)) } }
                "ceil" -> { need(1); val a = args[0]; return { t: Double -> ceil(a(t)) } }
                "round" -> { need(1); val a = args[0]; return { t: Double -> round(a(t)) } }
                "min" -> {
                    need(2); val a = args[0]; val b = args[1]
                    return { t: Double -> min(a(t), b(t)) }
                }
                "max" -> {
                    need(2); val a = args[0]; val b = args[1]
                    return { t: Double -> max(a(t), b(t)) }
                }
                "pow" -> {
                    need(2); val a = args[0]; val b = args[1]
                    return { t: Double -> a(t).pow(b(t)) }
                }
                "clamp" -> {
                    need(3); val v = args[0]; val lo = args[1]; val hi = args[2]
                    return { t: Double ->
                        v(t).coerceIn(min(lo(t), hi(t)), max(lo(t), hi(t)))
                    }
                }
                "step" -> {
                    need(2); val edge = args[0]; val x = args[1]
                    return { t: Double -> if (x(t) >= edge(t)) 1.0 else 0.0 }
                }
                "smoothstep" -> {
                    need(3); val e0 = args[0]; val e1 = args[1]; val x = args[2]
                    return { t: Double ->
                        val lo = min(e0(t), e1(t))
                        val hi = max(e0(t), e1(t))
                        val v = ((x(t) - lo) / (hi - lo).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
                        v * v * (3 - 2 * v)
                    }
                }
                else -> throw IllegalArgumentException("unknown function " + name)
            }
        }

        private fun skipSpace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun expect(c: Char) {
            if (peek() != c) throw IllegalArgumentException("expected '" + c + "' at " + pos)
            pos++
        }

        fun ensureEnd() {
            skipSpace()
            if (pos != src.length) throw IllegalArgumentException("trailing input")
        }
    }
}
