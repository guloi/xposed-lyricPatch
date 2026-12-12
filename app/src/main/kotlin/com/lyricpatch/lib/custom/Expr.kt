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
            val fn: (Float) -> Float = { t -> node(t).toFloat() }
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
                "t", "x" -> { t -> t }
                "pi" -> { PI }
                "e" -> { kotlin.math.E }
                else -> throw IllegalArgumentException("unknown name " + name)
            }
        }

        private fun function(name: String, args: List<(Double) -> Double>): (Double) -> Double {
            fun need(n: Int) {
                if (args.size != n) throw IllegalArgumentException(name + " 需要 " + n + " 个参数")
            }
            return when (name) {
                "sin" -> { need(1); { t -> sin(args[0](t)) } }
                "cos" -> { need(1); { t -> cos(args[0](t)) } }
                "tan" -> { need(1); { t -> kotlin.math.tan(args[0](t)) } }
                "asin" -> { need(1); { t -> asin(args[0](t).coerceIn(-1.0, 1.0)) } }
                "acos" -> { need(1); { t -> acos(args[0](t).coerceIn(-1.0, 1.0)) } }
                "atan" -> { need(1); { t -> atan(args[0](t)) } }
                "sqrt" -> { need(1); { t -> sqrt(max(0.0, args[0](t))) } }
                "abs" -> { need(1); { t -> abs(args[0](t)) } }
                "exp" -> { need(1); { t -> exp(args[0](t)) } }
                "ln" -> { need(1); { t -> ln(max(1e-9, args[0](t))) } }
                "log" -> { need(1); { t -> log10(max(1e-9, args[0](t))) } }
                "floor" -> { need(1); { t -> floor(args[0](t)) } }
                "ceil" -> { need(1); { t -> ceil(args[0](t)) } }
                "round" -> { need(1); { t -> round(args[0](t)) } }
                "min" -> { need(2); { t -> min(args[0](t), args[1](t)) } }
                "max" -> { need(2); { t -> max(args[0](t), args[1](t)) } }
                "pow" -> { need(2); { t -> args[0](t).pow(args[1](t)) } }
                "clamp" -> {
                    need(3)
                    { t ->
                        val v = args[0](t)
                        v.coerceIn(min(args[1](t), args[2](t)), max(args[1](t), args[2](t)))
                    }
                }
                "step" -> { need(2); { t -> if (args[1](t) >= args[0](t)) 1.0 else 0.0 } }
                "smoothstep" -> {
                    need(3)
                    { t ->
                        val edge0 = min(args[0](t), args[1](t))
                        val edge1 = max(args[0](t), args[1](t))
                        val x = ((args[2](t) - edge0) / (edge1 - edge0).coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
                        x * x * (3 - 2 * x)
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
