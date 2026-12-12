package com.lyricpatch.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * 逐字高亮脚本（SystemUI 侧）：多行赋值脚本，逐词执行。
 *
 * 每行 name = 表达式（可写 let name = ...），按顺序执行，后面的行能用前面的变量。
 * 内置变量：t 当前词进度、i 词序号、n 总词数、p 整行进度、pi、e。
 * 输出变量：alpha(0~1) / mix(0~1) / hue(度) / light(0~2)。
 *
 * 纯解释执行：不联网、不读写文件、不反射、不执行任意代码；有行数 / 行长上限。
 * 和 App 里的 lib/custom/Script.kt 保持同一套文法。
 */
public final class Script {

    public static final int MAX_LINES = 32;
    public static final int MAX_LINE_LEN = 160;
    public static final int MAX_CODE_LEN = 4000;

    public interface Vars {
        double get(String name);
    }

    interface Fn {
        double eval(Vars v);
    }

    public static final class Output {
        public float alpha = 1f;
        public float mix = 0f;
        public float hue = 0f;
        public float light = 1f;
    }

    private static final class Line {
        final String name;
        final Fn fn;

        Line(String name, Fn fn) {
            this.name = name;
            this.fn = fn;
        }
    }

    public static final class Plan {
        private final List<Line> lines;

        Plan(List<Line> lines) {
            this.lines = lines;
        }

        public Output run(double t, int i, int n, double p) {
            final HashMap<String, Double> env = new HashMap<>();
            Vars vars = name -> {
                Double v = env.get(name);
                if (v != null) return v;
                switch (name) {
                    case "t":
                    case "x":
                        return t;
                    case "i":
                        return i;
                    case "n":
                        return n;
                    case "p":
                        return p;
                    default:
                        return Double.NaN;
                }
            };
            for (Line line : lines) {
                double v;
                try {
                    v = line.fn.eval(vars);
                } catch (Throwable t2) {
                    v = Double.NaN;
                }
                env.put(line.name, v);
            }
            Output out = new Output();
            out.alpha = read(env, "alpha", 1.0, 0.0, 1.5);
            out.mix = read(env, "mix", 0.0, 0.0, 1.0);
            out.hue = read(env, "hue", 0.0, -180.0, 180.0);
            out.light = read(env, "light", 1.0, 0.0, 2.0);
            return out;
        }

        private static float read(HashMap<String, Double> env, String name, double def,
                                  double lo, double hi) {
            Double v = env.get(name);
            double d = (v == null || v.isNaN() || v.isInfinite()) ? def : v;
            return (float) Math.max(lo, Math.min(hi, d));
        }
    }

    private Script() {
    }

    /** 解析失败返回 null */
    public static Plan compile(String code) {
        if (code == null) return null;
        if (code.trim().isEmpty() || code.length() > MAX_CODE_LEN) return null;
        List<Line> lines = new ArrayList<>();
        for (String raw : code.split("\n")) {
            String line = raw;
            int cut = line.indexOf("//");
            if (cut >= 0) line = line.substring(0, cut);
            cut = line.indexOf('#');
            if (cut >= 0) line = line.substring(0, cut);
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.length() > MAX_LINE_LEN) return null;
            if (line.startsWith("let ")) line = line.substring(4).trim();
            int eq = line.indexOf('=');
            if (eq <= 0) return null;
            if (eq + 1 < line.length() && line.charAt(eq + 1) == '=') return null;
            char prev = line.charAt(eq - 1);
            if (prev == '>' || prev == '<' || prev == '!' || prev == '=') return null;
            String name = line.substring(0, eq).trim();
            String expr = line.substring(eq + 1).trim();
            if (!name.matches("[A-Za-z_][A-Za-z0-9_]*") || expr.isEmpty()) return null;
            Fn fn = new Parser(expr).parseAll();
            if (fn == null) return null;
            lines.add(new Line(name, fn));
            if (lines.size() > MAX_LINES) return null;
        }
        return lines.isEmpty() ? null : new Plan(lines);
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) {
            this.s = s;
        }

        Fn parseAll() {
            try {
                Fn fn = parseCompare();
                skipSpace();
                if (i != s.length()) return null;
                return fn;
            } catch (Throwable t) {
                return null;
            }
        }

        private Fn parseCompare() {
            Fn left = parseAdd();
            while (true) {
                skipSpace();
                String op = null;
                if (s.startsWith(">=", i)) op = ">=";
                else if (s.startsWith("<=", i)) op = "<=";
                else if (s.startsWith("==", i)) op = "==";
                else if (s.startsWith("!=", i)) op = "!=";
                else if (peek() == '>') op = ">";
                else if (peek() == '<') op = "<";
                if (op == null) break;
                i += op.length();
                final Fn right = parseAdd();
                final Fn l = left;
                final String o = op;
                left = v -> {
                    double a = l.eval(v);
                    double b = right.eval(v);
                    boolean r;
                    switch (o) {
                        case ">=": r = a >= b; break;
                        case "<=": r = a <= b; break;
                        case "==": r = a == b; break;
                        case "!=": r = a != b; break;
                        case ">": r = a > b; break;
                        default: r = a < b; break;
                    }
                    return r ? 1.0 : 0.0;
                };
            }
            return left;
        }

        private Fn parseAdd() {
            Fn left = parseTerm();
            while (true) {
                skipSpace();
                char c = peek();
                if (c != '+' && c != '-') break;
                i++;
                final Fn right = parseTerm();
                final Fn l = left;
                left = c == '+' ? v -> l.eval(v) + right.eval(v)
                        : v -> l.eval(v) - right.eval(v);
            }
            return left;
        }

        private Fn parseTerm() {
            Fn left = parseUnary();
            while (true) {
                skipSpace();
                char c = peek();
                if (c != '*' && c != '/' && c != '%') break;
                i++;
                final Fn right = parseUnary();
                final Fn l = left;
                if (c == '*') {
                    left = v -> l.eval(v) * right.eval(v);
                } else if (c == '/') {
                    left = v -> l.eval(v) / right.eval(v);
                } else {
                    left = v -> l.eval(v) % right.eval(v);
                }
            }
            return left;
        }

        private Fn parseUnary() {
            skipSpace();
            char c = peek();
            if (c == '-') {
                i++;
                final Fn inner = parseUnary();
                return v -> -inner.eval(v);
            }
            if (c == '+') {
                i++;
                return parseUnary();
            }
            return parsePower();
        }

        private Fn parsePower() {
            final Fn base = parsePrimary();
            skipSpace();
            if (peek() == '^') {
                i++;
                final Fn exp = parseUnary();
                return v -> Math.pow(base.eval(v), exp.eval(v));
            }
            return base;
        }

        private Fn parsePrimary() {
            skipSpace();
            char c = peek();
            if (c == '(') {
                i++;
                Fn inner = parseCompare();
                skipSpace();
                expect(')');
                return inner;
            }
            if (Character.isDigit(c) || c == '.') return parseNumber();
            if (Character.isLetter(c) || c == '_') return parseName();
            throw new IllegalArgumentException("unexpected");
        }

        private Fn parseNumber() {
            int start = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            final double value = Double.parseDouble(s.substring(start, i));
            return v -> value;
        }

        private Fn parseName() {
            int start = i;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (!Character.isLetterOrDigit(c) && c != '_') break;
                i++;
            }
            final String name = s.substring(start, i).toLowerCase(java.util.Locale.ROOT);
            skipSpace();
            if (peek() != '(') {
                switch (name) {
                    case "pi":
                        return v -> Math.PI;
                    case "e":
                        return v -> Math.E;
                    default:
                        return v -> v.get(name);
                }
            }
            i++;
            List<Fn> args = new ArrayList<>();
            skipSpace();
            if (peek() != ')') {
                while (true) {
                    args.add(parseCompare());
                    skipSpace();
                    if (peek() == ',') {
                        i++;
                        continue;
                    }
                    break;
                }
            }
            skipSpace();
            expect(')');
            return function(name, args);
        }

        private Fn function(String name, List<Fn> args) {
            switch (name) {
                case "sin": need(args, 1); return v -> Math.sin(args.get(0).eval(v));
                case "cos": need(args, 1); return v -> Math.cos(args.get(0).eval(v));
                case "tan": need(args, 1); return v -> Math.tan(args.get(0).eval(v));
                case "asin": need(args, 1);
                    return v -> Math.asin(clamp(args.get(0).eval(v), -1, 1));
                case "acos": need(args, 1);
                    return v -> Math.acos(clamp(args.get(0).eval(v), -1, 1));
                case "atan": need(args, 1); return v -> Math.atan(args.get(0).eval(v));
                case "sqrt": need(args, 1);
                    return v -> Math.sqrt(Math.max(0, args.get(0).eval(v)));
                case "abs": need(args, 1); return v -> Math.abs(args.get(0).eval(v));
                case "exp": need(args, 1); return v -> Math.exp(args.get(0).eval(v));
                case "ln": need(args, 1);
                    return v -> Math.log(Math.max(1e-9, args.get(0).eval(v)));
                case "log": need(args, 1);
                    return v -> Math.log10(Math.max(1e-9, args.get(0).eval(v)));
                case "floor": need(args, 1); return v -> Math.floor(args.get(0).eval(v));
                case "ceil": need(args, 1); return v -> Math.ceil(args.get(0).eval(v));
                case "round": need(args, 1); return v -> Math.round(args.get(0).eval(v));
                case "min": need(args, 2);
                    return v -> Math.min(args.get(0).eval(v), args.get(1).eval(v));
                case "max": need(args, 2);
                    return v -> Math.max(args.get(0).eval(v), args.get(1).eval(v));
                case "pow": need(args, 2);
                    return v -> Math.pow(args.get(0).eval(v), args.get(1).eval(v));
                case "clamp":
                    need(args, 3);
                    return v -> clamp(args.get(0).eval(v),
                            Math.min(args.get(1).eval(v), args.get(2).eval(v)),
                            Math.max(args.get(1).eval(v), args.get(2).eval(v)));
                case "step": need(args, 2);
                    return v -> args.get(1).eval(v) >= args.get(0).eval(v) ? 1.0 : 0.0;
                case "smoothstep":
                    need(args, 3);
                    return v -> {
                        double e0 = Math.min(args.get(0).eval(v), args.get(1).eval(v));
                        double e1 = Math.max(args.get(0).eval(v), args.get(1).eval(v));
                        double x = clamp((args.get(2).eval(v) - e0) / Math.max(1e-9, e1 - e0), 0, 1);
                        return x * x * (3 - 2 * x);
                    };
                case "select":
                case "if":
                    need(args, 3);
                    return v -> args.get(0).eval(v) != 0.0
                            ? args.get(1).eval(v) : args.get(2).eval(v);
                default:
                    throw new IllegalArgumentException("unknown function");
            }
        }

        private static void need(List<Fn> args, int n) {
            if (args.size() != n) throw new IllegalArgumentException("arity");
        }

        private static double clamp(double v, double lo, double hi) {
            return v < lo ? lo : (v > hi ? hi : v);
        }

        private void skipSpace() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private char peek() {
            return i < s.length() ? s.charAt(i) : '\0';
        }

        private void expect(char c) {
            if (peek() != c) throw new IllegalArgumentException("expected " + c);
            i++;
        }
    }
}
