package com.lyricpatch.core;

/**
 * 自定义缓动表达式（SystemUI 侧）。
 *
 * 和 App 里的 lib/custom/Expr.kt 保持同一套文法：
 *   变量 t、常量 pi / e、+ - * / % ^、括号；
 *   sin cos tan asin acos atan sqrt abs exp ln log floor ceil round min max pow clamp step smoothstep。
 * 解析失败返回 null，调用方退回默认缓动。
 */
public final class Expr {

    public interface Fn {
        double eval(double t);
    }

    private Expr() {
    }

    public static Fn compile(String src) {
        if (src == null) return null;
        String text = src.trim();
        if (text.isEmpty() || text.length() > 240) return null;
        try {
            Parser p = new Parser(text);
            Fn fn = p.parseExpr();
            p.ensureEnd();
            return fn;
        } catch (Throwable t) {
            return null;
        }
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) {
            this.s = s;
        }

        Fn parseExpr() {
            Fn left = parseTerm();
            while (true) {
                skipSpace();
                char c = peek();
                if (c != '+' && c != '-') break;
                i++;
                final Fn right = parseTerm();
                final Fn l = left;
                left = c == '+' ? t -> l.eval(t) + right.eval(t)
                        : t -> l.eval(t) - right.eval(t);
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
                    left = t -> l.eval(t) * right.eval(t);
                } else if (c == '/') {
                    left = t -> l.eval(t) / right.eval(t);
                } else {
                    left = t -> l.eval(t) % right.eval(t);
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
                return t -> -inner.eval(t);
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
                return t -> Math.pow(base.eval(t), exp.eval(t));
            }
            return base;
        }

        private Fn parsePrimary() {
            skipSpace();
            char c = peek();
            if (c == '(') {
                i++;
                Fn inner = parseExpr();
                skipSpace();
                expect(')');
                return inner;
            }
            if (Character.isDigit(c) || c == '.') return parseNumber();
            if (Character.isLetter(c) || c == '_') return parseName();
            throw new IllegalArgumentException("unexpected char");
        }

        private Fn parseNumber() {
            int start = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            final double value = Double.parseDouble(s.substring(start, i));
            return t -> value;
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
                    case "t":
                    case "x":
                        return t -> t;
                    case "pi":
                        return t -> Math.PI;
                    case "e":
                        return t -> Math.E;
                    default:
                        throw new IllegalArgumentException("unknown name");
                }
            }
            i++;
            java.util.List<Fn> args = new java.util.ArrayList<>();
            skipSpace();
            if (peek() != ')') {
                while (true) {
                    args.add(parseExpr());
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

        private Fn function(String name, java.util.List<Fn> args) {
            switch (name) {
                case "sin":
                    need(args, 1);
                    return t -> Math.sin(args.get(0).eval(t));
                case "cos":
                    need(args, 1);
                    return t -> Math.cos(args.get(0).eval(t));
                case "tan":
                    need(args, 1);
                    return t -> Math.tan(args.get(0).eval(t));
                case "asin":
                    need(args, 1);
                    return t -> Math.asin(clamp(args.get(0).eval(t), -1, 1));
                case "acos":
                    need(args, 1);
                    return t -> Math.acos(clamp(args.get(0).eval(t), -1, 1));
                case "atan":
                    need(args, 1);
                    return t -> Math.atan(args.get(0).eval(t));
                case "sqrt":
                    need(args, 1);
                    return t -> Math.sqrt(Math.max(0, args.get(0).eval(t)));
                case "abs":
                    need(args, 1);
                    return t -> Math.abs(args.get(0).eval(t));
                case "exp":
                    need(args, 1);
                    return t -> Math.exp(args.get(0).eval(t));
                case "ln":
                    need(args, 1);
                    return t -> Math.log(Math.max(1e-9, args.get(0).eval(t)));
                case "log":
                    need(args, 1);
                    return t -> Math.log10(Math.max(1e-9, args.get(0).eval(t)));
                case "floor":
                    need(args, 1);
                    return t -> Math.floor(args.get(0).eval(t));
                case "ceil":
                    need(args, 1);
                    return t -> Math.ceil(args.get(0).eval(t));
                case "round":
                    need(args, 1);
                    return t -> Math.round(args.get(0).eval(t));
                case "min":
                    need(args, 2);
                    return t -> Math.min(args.get(0).eval(t), args.get(1).eval(t));
                case "max":
                    need(args, 2);
                    return t -> Math.max(args.get(0).eval(t), args.get(1).eval(t));
                case "pow":
                    need(args, 2);
                    return t -> Math.pow(args.get(0).eval(t), args.get(1).eval(t));
                case "clamp":
                    need(args, 3);
                    return t -> {
                        double a = args.get(1).eval(t);
                        double b = args.get(2).eval(t);
                        return clamp(args.get(0).eval(t), Math.min(a, b), Math.max(a, b));
                    };
                case "step":
                    need(args, 2);
                    return t -> args.get(1).eval(t) >= args.get(0).eval(t) ? 1.0 : 0.0;
                case "smoothstep":
                    need(args, 3);
                    return t -> {
                        double e0 = Math.min(args.get(0).eval(t), args.get(1).eval(t));
                        double e1 = Math.max(args.get(0).eval(t), args.get(1).eval(t));
                        double x = clamp((args.get(2).eval(t) - e0) / Math.max(1e-9, e1 - e0), 0, 1);
                        return x * x * (3 - 2 * x);
                    };
                default:
                    throw new IllegalArgumentException("unknown function");
            }
        }

        private static void need(java.util.List<Fn> args, int n) {
            if (args.size() != n) throw new IllegalArgumentException("bad arity");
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

        void ensureEnd() {
            skipSpace();
            if (i != s.length()) throw new IllegalArgumentException("trailing input");
        }
    }
}
