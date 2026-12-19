package com.lyricpatch.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * 逐字高亮脚本（SystemUI 侧）：多行赋值脚本，逐词执行。
 *
 * 每行 name = 表达式（可写 let name = ...），按顺序执行，后面的行能用前面的变量。
 * 支持简单 if：if (条件) { ... } else { ... }、else if、单行 if 条件和紧凑花括号块；
 * 分号分隔同一行的多条赋值，else 可以另起一行。App 预览直接复用这个引擎。
 * 支持 #、// 行注释，以及 C 风格块注释。
 * 内置变量：t 当前词进度、i 词序号、n 总词数、p 整行进度、pi、e；
 * 歌曲封面莫奈取色：pr/pg/pb、ph/pl（主色 RGB/色相/明度），
 * sr/sg/sb、sh/sl（辅色），tr/tg/tb、th/tl（三色）。RGB 0~1，色相 0~360，明度 0~1。
 * 输出变量：alpha(0~1) / mix(0~1) / hue(度) / light(0~2) / r,g,b(0~1)；
 * 整行背景：lyric_bg(0关/1纯色/2渐变)、lyric_bg_color_1/2（用 rgb(r,g,b)）、
 * lyric_bg_alpha(0~100)、lyric_bg_radius(0~24)，背景是整行设置，取 i=0 的求值；
 * 翻译副标题：translation_r/g/b 或 translation_color、translation_alpha、translation_hue/light。
 *
 * 纯解释执行：不联网、不读写文件、不反射、不执行任意代码；有行数 / 行长上限。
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
        /** 脚本写了 r / g / b 任意一个时，用这组直接颜色覆盖 mix 混色。 */
        public boolean hasColor = false;
        public float r = 0f;
        public float g = 0f;
        public float b = 0f;
        /** 未高亮/背景的整行参数；Double.NaN 表示脚本没有覆盖。 */
        public double bgMode = Double.NaN;
        public double bgColor1 = Double.NaN;
        public double bgColor2 = Double.NaN;
        public double bgAlpha = Double.NaN;
        public double bgRadius = Double.NaN;
        /** 翻译副标题的独立颜色输出；不写时保持原样。 */
        public boolean hasTranslationColor = false;
        public float translationR = 0f;
        public float translationG = 0f;
        public float translationB = 0f;
        public boolean hasTranslationAlpha = false;
        public float translationAlpha = 1f;
        public boolean hasTranslationHue = false;
        public float translationHue = 0f;
        public boolean hasTranslationLight = false;
        public float translationLight = 1f;
    }

    private static final class Line {
        final String name;
        final Fn fn;
        final Fn guard;

        Line(String name, Fn fn, Fn guard) {
            this.name = name;
            this.fn = fn;
            this.guard = guard;
        }
    }

    private static final class Block {
        Fn active;
        Fn elseGuard;
        boolean inElse;
        final int line;

        Block(Fn active, Fn elseGuard, int line) {
            this.active = active;
            this.elseGuard = elseGuard;
            this.line = line;
        }
    }

    private static final class SourceLine {
        final String text;
        final int line;
        final int column;

        SourceLine(String text, int line, int column) {
            this.text = text;
            this.line = line;
            this.column = column;
        }
    }

    private static final class Segment {
        final String text;
        final int start;

        Segment(String text, int start) {
            this.text = text;
            this.start = start;
        }
    }

    private static final ThreadLocal<Integer> sErrorLine = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<String> sErrorReason = ThreadLocal.withInitial(() -> "");
    private static final ThreadLocal<Integer> sErrorColumn = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> sErrorColumnEnd = ThreadLocal.withInitial(() -> 0);

    public static final class Plan {
        private final List<Line> lines;
        private final boolean hasBackgroundOutputs;
        private final boolean hasTranslationOutputs;

        Plan(List<Line> lines) {
            this.lines = lines;
            boolean bg = false;
            for (Line line : lines) {
                switch (line.name) {
                    case "lyric_bg":
                    case "lyric_bg_color_1":
                    case "lyric_bg_color_2":
                    case "lyric_bg_alpha":
                    case "lyric_bg_radius":
                        bg = true;
                        break;
                    default:
                        break;
                }
            }
            this.hasBackgroundOutputs = bg;
            boolean tr = false;
            for (Line line : lines) {
                switch (line.name) {
                    case "translation_r":
                    case "translation_g":
                    case "translation_b":
                    case "translation_color":
                    case "translation_alpha":
                    case "translation_hue":
                    case "translation_light":
                        tr = true;
                        break;
                    default:
                        break;
                }
            }
            this.hasTranslationOutputs = tr;
        }

        public boolean hasBackgroundOutputs() {
            return hasBackgroundOutputs;
        }

        public boolean hasTranslationOutputs() {
            return hasTranslationOutputs;
        }

        public Output run(double t, int i, int n, double p) {
            return run(t, i, n, p, null);
        }

        public Output run(double t, int i, int n, double p, float[] cover) {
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
                    case "pr":
                        return cv(cover, 0);
                    case "pg":
                        return cv(cover, 1);
                    case "pb":
                        return cv(cover, 2);
                    case "ph":
                        return cv(cover, 3);
                    case "pl":
                        return cv(cover, 4);
                    case "sr":
                        return cv(cover, 5);
                    case "sg":
                        return cv(cover, 6);
                    case "sb":
                        return cv(cover, 7);
                    case "sh":
                        return cv(cover, 8);
                    case "sl":
                        return cv(cover, 9);
                    case "tr":
                        return cv(cover, 10);
                    case "tg":
                        return cv(cover, 11);
                    case "tb":
                        return cv(cover, 12);
                    case "th":
                        return cv(cover, 13);
                    case "tl":
                        return cv(cover, 14);
                    default:
                        return Double.NaN;
                }
            };
            for (Line line : lines) {
                double v;
                try {
                    if (line.guard != null && line.guard.eval(vars) == 0.0) continue;
                } catch (Throwable t2) {
                    continue;
                }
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
            Double r = env.get("r");
            Double g = env.get("g");
            Double b = env.get("b");
            if (r != null || g != null || b != null) {
                out.hasColor = true;
                out.r = channel(r);
                out.g = channel(g);
                out.b = channel(b);
            }
            Double bgMode = env.get("lyric_bg");
            if (bgMode != null && !bgMode.isNaN() && !bgMode.isInfinite()) {
                out.bgMode = Math.max(0.0, Math.min(2.0, Math.round(bgMode)));
            }
            Double bg1 = env.get("lyric_bg_color_1");
            if (bg1 != null && !bg1.isNaN() && !bg1.isInfinite()) {
                out.bgColor1 = Math.max(0.0, Math.min(0xFFFFFF, Math.round(bg1)));
            }
            Double bg2 = env.get("lyric_bg_color_2");
            if (bg2 != null && !bg2.isNaN() && !bg2.isInfinite()) {
                out.bgColor2 = Math.max(0.0, Math.min(0xFFFFFF, Math.round(bg2)));
            }
            Double bgAlpha = env.get("lyric_bg_alpha");
            if (bgAlpha != null && !bgAlpha.isNaN() && !bgAlpha.isInfinite()) {
                out.bgAlpha = Math.max(0.0, Math.min(100.0, bgAlpha));
            }
            Double bgRadius = env.get("lyric_bg_radius");
            if (bgRadius != null && !bgRadius.isNaN() && !bgRadius.isInfinite()) {
                out.bgRadius = Math.max(0.0, Math.min(24.0, bgRadius));
            }
            Double tr = env.get("translation_r");
            Double tg = env.get("translation_g");
            Double tb = env.get("translation_b");
            Double tcolor = env.get("translation_color");
            if (tr != null || tg != null || tb != null) {
                out.hasTranslationColor = true;
                out.translationR = channel(tr);
                out.translationG = channel(tg);
                out.translationB = channel(tb);
            } else if (tcolor != null && !tcolor.isNaN() && !tcolor.isInfinite()) {
                int packed = (int) Math.max(0.0, Math.min(0xFFFFFF, Math.round(tcolor)));
                out.hasTranslationColor = true;
                out.translationR = ((packed >> 16) & 0xFF) / 255f;
                out.translationG = ((packed >> 8) & 0xFF) / 255f;
                out.translationB = (packed & 0xFF) / 255f;
            }
            Double ta = env.get("translation_alpha");
            if (ta != null && !ta.isNaN() && !ta.isInfinite()) {
                out.hasTranslationAlpha = true;
                out.translationAlpha = (float) Math.max(0.0, Math.min(1.0, ta));
            }
            Double th = env.get("translation_hue");
            if (th != null && !th.isNaN() && !th.isInfinite()) {
                out.hasTranslationHue = true;
                out.translationHue = (float) Math.max(-180.0, Math.min(180.0, th));
            }
            Double tl = env.get("translation_light");
            if (tl != null && !tl.isNaN() && !tl.isInfinite()) {
                out.hasTranslationLight = true;
                out.translationLight = (float) Math.max(0.0, Math.min(2.0, tl));
            }
            return out;
        }

        private static float channel(Double v) {
            double d = (v == null || v.isNaN() || v.isInfinite()) ? 0.0 : v;
            return (float) Math.max(0.0, Math.min(1.0, d));
        }

        private static float read(HashMap<String, Double> env, String name, double def,
                                  double lo, double hi) {
            Double v = env.get(name);
            double d = (v == null || v.isNaN() || v.isInfinite()) ? def : v;
            return (float) Math.max(lo, Math.min(hi, d));
        }

        private static double cv(float[] cover, int index) {
            return cover != null && index < cover.length ? cover[index] : Double.NaN;
        }
    }

    private Script() {
    }

    /** 最近一次 compile 失败的行号（1 开始）；成功时为 0。 */
    public static int lastErrorLine() {
        Integer line = sErrorLine.get();
        return line == null ? 0 : line;
    }

    /** 最近一次解析失败的具体原因；成功时为空。 */
    public static String lastError() {
        String reason = sErrorReason.get();
        return reason == null ? "" : reason;
    }

    /** 最近一次解析失败的字符列（1 开始，基于该逻辑行）；拿不到时为 0。 */
    public static int lastErrorColumn() {
        Integer column = sErrorColumn.get();
        return column == null ? 0 : column;
    }

    /** 解析失败返回 null；行号和原因分别用 {@link #lastErrorLine()} / {@link #lastError()} 取。 */
    public static Plan compile(String code) {
        sErrorLine.set(0);
        sErrorReason.set("");
        sErrorColumn.set(0);
        sErrorColumnEnd.set(0);
        if (code == null || code.trim().isEmpty()) return fail(1, "脚本为空");
        if (code.length() > MAX_CODE_LEN) return fail(1, "脚本总长度超过 " + MAX_CODE_LEN + " 字符");
        code = stripComments(code);
        List<Line> lines = new ArrayList<>();
        List<Block> blocks = new ArrayList<>();
        int sourceLines = 0;
        for (SourceLine source : logicalLines(code)) {
            String line = source.text;
            int lineNo = source.line;
            if (line.length() > MAX_LINE_LEN) return fail(lineNo, "这一行超过 " + MAX_LINE_LEN + " 字符");
            if (++sourceLines > MAX_LINES) return fail(lineNo, "脚本超过 " + MAX_LINES + " 行");

            Fn guard = currentGuard(blocks);
            if (line.startsWith("if") && line.length() > 2
                    && (Character.isWhitespace(line.charAt(2)) || line.charAt(2) == '(')) {
                IfClause clause = parseIf(line.substring(2).trim());
                if (clause == null) return fail(lineNo, "if 写法不正确：应为 if (条件) { ... } 或 if (条件) alpha = 1");
                if (clause.block) {
                    if (blocks.size() >= 8) return fail(lineNo, "if 嵌套超过 8 层");
                    blocks.add(new Block(and(guard, clause.cond),
                            and(guard, not(clause.cond)), lineNo));
                } else {
                    String error = addAssignment(lines, clause.rest, and(guard, clause.cond));
                    if (error != null) return fail(lineNo, error);
                }
                continue;
            }
            if (line.startsWith("}")) {
                String after = line.substring(1).trim();
                if (after.isEmpty()) {
                    if (blocks.isEmpty()) return fail(lineNo, "多余的 }");
                    blocks.remove(blocks.size() - 1);
                    continue;
                }
                if (!after.startsWith("else")
                        || (after.length() > 4 && !Character.isWhitespace(after.charAt(4))
                        && after.charAt(4) != '{')) {
                    return fail(lineNo, "} 后面只能写 else 或 else if");
                }
                if (blocks.isEmpty()) return fail(lineNo, "else 前没有对应的 if");
                Block block = blocks.get(blocks.size() - 1);
                if (block.inElse) return fail(lineNo, "同一个 if 不能写多个 else");
                String rest = after.substring(4).trim();
                if (rest.startsWith("if")
                        && (rest.length() == 2 || Character.isWhitespace(rest.charAt(2))
                        || rest.charAt(2) == '(')) {
                    IfClause clause = parseIf(rest.substring(2).trim());
                    if (clause == null || !clause.block) {
                        return fail(lineNo, "else if 条件或 { 的写法不正确");
                    }
                    block.active = and(block.elseGuard, clause.cond);
                    block.elseGuard = and(block.elseGuard, not(clause.cond));
                    continue;
                }
                if (!"{".equals(rest)) return fail(lineNo, "else 后面必须是 { 或 else if");
                block.active = block.elseGuard;
                block.inElse = true;
                continue;
            }
            String error = addAssignment(lines, line, guard);
            if (error != null) return fail(lineNo, error);
        }
        if (!blocks.isEmpty()) return fail(blocks.get(0).line, "if 块没有闭合（缺少 }）");
        if (lines.isEmpty()) return fail(1, "脚本里没有任何赋值语句");
        sErrorLine.set(0);
        sErrorReason.set("");
        sErrorColumn.set(0);
        sErrorColumnEnd.set(0);
        return new Plan(lines);
    }

    private static Plan fail(int line, String reason) {
        sErrorLine.set(Math.max(1, line));
        sErrorReason.set(reason == null ? "" : reason);
        return null;
    }

    /**
     * 把同一行里的 if 花括号展开成独立语句行：
     * if (a){a = 1} -> if (a){ / a = 1 / }
     * 也保留 } else { 的写法，方便单行 if / else。
     */
    private static List<Segment> splitBraces(String raw) {
        List<Segment> out = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        int start = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '{') {
                buf.append(c);
                addSegment(out, buf, start);
                start = i + 1;
            } else if (c == ';') {
                if (buf.toString().trim().length() > 0) {
                    addSegment(out, buf, start);
                }
                start = i + 1;
            } else if (c == '}') {
                if (buf.toString().trim().length() > 0) {
                    addSegment(out, buf, start);
                }
                start = i;
                buf.append(c);
                int j = i + 1;
                while (j < raw.length() && Character.isWhitespace(raw.charAt(j))) j++;
                boolean followedByElse = raw.startsWith("else", j)
                        && (j + 4 >= raw.length()
                        || !Character.isLetterOrDigit(raw.charAt(j + 4)));
                if (!followedByElse) {
                    addSegment(out, buf, start);
                    start = i + 1;
                }
            } else {
                buf.append(c);
            }
        }
        if (buf.length() > 0) addSegment(out, buf, start);
        return out;
    }

    private static void addSegment(List<Segment> out, StringBuilder buf, int start) {
        if (buf.length() == 0) return;
        out.add(new Segment(buf.toString(), start));
        buf.setLength(0);
    }

    /** 一条语法检查结果。 */
    public static final class Issue {
        public final int line;
        public final int column;
        public final int endColumn;
        public final String reason;

        Issue(int line, int column, int endColumn, String reason) {
            this.line = line;
            this.column = column;
            this.endColumn = endColumn;
            this.reason = reason;
        }
    }

    private static void addIssue(List<Issue> out, SourceLine source, int localColumn, String reason) {
        int localEnd = localColumn == -1 ? -1 : source.text.length();
        addIssue(out, source, localColumn, localEnd, reason);
    }

    private static void addIssue(List<Issue> out, SourceLine source, int localColumn,
                                 int localEnd, String reason) {
        int column = localColumn > 0 ? source.column + localColumn - 1 : localColumn;
        int end = localEnd > 0 ? source.column + localEnd - 1 : localEnd;
        out.add(new Issue(source.line, column, end, reason));
    }

    /**
     * 尽量检查整段脚本的所有语句：遇到错误后跳过该行继续检查后面的行。
     * 只用于 App 的语法提示；SystemUI 实际编译仍用 compile() 的首个错误语义。
     */
    public static List<Issue> check(String code) {
        List<Issue> out = new ArrayList<>();
        if (code == null || code.trim().isEmpty()) return out;
        if (code.length() > MAX_CODE_LEN) {
            out.add(new Issue(1, 0, 0, "脚本总长度超过 " + MAX_CODE_LEN + " 字符"));
            return out;
        }
        code = stripComments(code);
        List<Block> blocks = new ArrayList<>();
        List<Line> dummy = new ArrayList<>();
        int sourceLines = 0;
        boolean anyAssignment = false;
        for (SourceLine source : logicalLines(code)) {
            String line = source.text;
            int lineNo = source.line;
            if (line.length() > MAX_LINE_LEN) {
                addIssue(out, source, 1, "这一行超过 " + MAX_LINE_LEN + " 字符");
            }
            if (++sourceLines > MAX_LINES) {
                addIssue(out, source, 1, "脚本超过 " + MAX_LINES + " 行");
            }
            if (line.startsWith("if") && line.length() > 2
                    && (Character.isWhitespace(line.charAt(2)) || line.charAt(2) == '(')) {
                IfClause clause = parseIf(line.substring(2).trim());
                if (clause == null) {
                    addIssue(out, source, 1,
                            "if 写法不正确：应为 if (条件) { ... } 或 if (条件) alpha = 1");
                    if (line.endsWith("{")) blocks.add(new Block(null, null, lineNo));
                    continue;
                }
                if (clause.block) {
                    if (blocks.size() >= 8) {
                        addIssue(out, source, 1, "if 嵌套超过 8 层");
                    }
                    blocks.add(new Block(null, null, lineNo));
                } else {
                    String error = addAssignment(dummy, clause.rest, null);
                    if (error != null) {
                        int end = sErrorColumnEnd.get();
                        addIssue(out, source, sErrorColumn.get(),
                                end > 0 ? end : source.text.length(), error);
                    } else {
                        anyAssignment = true;
                    }
                }
                continue;
            }
            if (line.startsWith("}")) {
                String after = line.substring(1).trim();
                if (after.isEmpty()) {
                    if (blocks.isEmpty()) {
                        addIssue(out, source, -1, "多余的 }");
                    } else {
                        blocks.remove(blocks.size() - 1);
                    }
                    continue;
                }
                if (!after.startsWith("else")
                        || (after.length() > 4 && !Character.isWhitespace(after.charAt(4))
                        && after.charAt(4) != '{')) {
                    addIssue(out, source, 1, "} 后面只能写 else 或 else if");
                    continue;
                }
                if (blocks.isEmpty()) {
                    addIssue(out, source, 1, "else 前没有对应的 if");
                    continue;
                }
                Block block = blocks.get(blocks.size() - 1);
                if (block.inElse) {
                    addIssue(out, source, 1, "同一个 if 不能写多个 else");
                }
                String rest = after.substring(4).trim();
                if (rest.startsWith("if")
                        && (rest.length() == 2 || Character.isWhitespace(rest.charAt(2))
                        || rest.charAt(2) == '(')) {
                    IfClause clause = parseIf(rest.substring(2).trim());
                    if (clause == null || !clause.block) {
                        addIssue(out, source, 1, "else if 条件或 { 的写法不正确");
                    }
                    continue;
                }
                if (!"{".equals(rest)) {
                    addIssue(out, source, 1, "else 后面必须是 { 或 else if");
                    continue;
                }
                block.inElse = true;
                continue;
            }
            if (line.startsWith("else")) {
                addIssue(out, source, 1, "else 前没有对应的 }");
                continue;
            }
            String error = addAssignment(dummy, line, null);
            if (error != null) {
                int end = sErrorColumnEnd.get();
                addIssue(out, source, sErrorColumn.get(),
                        end > 0 ? end : source.text.length(), error);
            } else {
                anyAssignment = true;
            }
        }
        if (!blocks.isEmpty()) {
            out.add(new Issue(blocks.get(0).line, -1, -1, "if 块没有闭合（缺少 }）"));
        }
        if (!anyAssignment && out.isEmpty()) {
            out.add(new Issue(1, 1, 1, "脚本里没有任何赋值语句"));
        }
        out.sort((a, b) -> a.line != b.line ? Integer.compare(a.line, b.line)
                : Integer.compare(a.column, b.column));
        return out;
    }

    /**
     * 括号没闭合时把后续行接到当前表达式，手动换行不破坏逻辑；
     * 续行保留第一行的行号用于错误提示。
     */
    private static List<SourceLine> logicalLines(String code) {
        List<SourceLine> out = new ArrayList<>();
        StringBuilder buffer = new StringBuilder();
        int depth = 0;
        int startLine = 0;
        int startColumn = 1;
        int lineNo = 0;
        for (String raw : code.split("\n", -1)) {
            lineNo++;
            for (Segment segment : splitBraces(raw)) {
                String part = segment.text.trim();
                if (buffer.length() == 0) {
                    if (part.isEmpty()) continue;
                    startLine = lineNo;
                    int lead = 0;
                    while (lead < segment.text.length()
                            && Character.isWhitespace(segment.text.charAt(lead))) lead++;
                    startColumn = segment.start + lead + 1;
                } else if (!part.isEmpty()) {
                    buffer.append(' ');
                }
                if (!part.isEmpty()) {
                    buffer.append(part);
                    for (int i = 0; i < part.length(); i++) {
                        char c = part.charAt(i);
                        if (c == '(') depth++;
                        else if (c == ')') depth = Math.max(0, depth - 1);
                    }
                }
                if (buffer.length() > 0 && depth == 0) {
                    out.add(new SourceLine(buffer.toString(), startLine, startColumn));
                    buffer.setLength(0);
                }
            }
        }
        if (buffer.length() > 0) {
            out.add(new SourceLine(buffer.toString(), startLine, startColumn));
        }
        // 允许 } 和下一行的 else / else if 组合，和把 else 写在同一行等价。
        List<SourceLine> merged = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            SourceLine cur = out.get(i);
            if ("}".equals(cur.text) && i + 1 < out.size()) {
                String next = out.get(i + 1).text;
                boolean elseLine = next.startsWith("else")
                        && (next.length() == 4 || Character.isWhitespace(next.charAt(4))
                        || next.charAt(4) == '{');
                if (elseLine) {
                    merged.add(new SourceLine("} " + next, out.get(i + 1).line,
                            Math.max(1, out.get(i + 1).column - 2)));
                    i++;
                    continue;
                }
            }
            merged.add(cur);
        }
        return merged;
    }

    /** 先移除 # / // 行注释和块注释，保留换行，块注释当作空白。 */
    private static String stripComments(String code) {
        StringBuilder out = new StringBuilder(code.length());
        int i = 0;
        int n = code.length();
        while (i < n) {
            char c = code.charAt(i);
            if (c == '#') {
                i++;
                while (i < n && code.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < n && code.charAt(i + 1) == '/') {
                i += 2;
                while (i < n && code.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < n && code.charAt(i + 1) == '*') {
                i += 2;
                out.append(' ');
                while (i < n) {
                    if (code.charAt(i) == '*' && i + 1 < n && code.charAt(i + 1) == '/') {
                        i += 2;
                        break;
                    }
                    if (code.charAt(i) == '\n') out.append('\n');
                    i++;
                }
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static final class IfClause {
        final Fn cond;
        final boolean block;
        final String rest;

        IfClause(Fn cond, boolean block, String rest) {
            this.cond = cond;
            this.block = block;
            this.rest = rest;
        }
    }

    /** 解析 if 后面的 (条件)，以及块开头或同一行的赋值。 */
    private static IfClause parseIf(String text) {
        String s = text.trim();
        if (!s.startsWith("(")) return null;
        int close = findCloseParen(s, 0);
        if (close < 0) return null;
        String condText = s.substring(1, close).trim();
        if (condText.isEmpty()) return null;
        Fn cond = new Parser(condText).parseAll();
        if (cond == null) return null;
        String rest = s.substring(close + 1).trim();
        if ("{".equals(rest)) return new IfClause(cond, true, "");
        // 支持单行块：if (a) { a = 1 }
        if (rest.startsWith("{") && rest.endsWith("}")) {
            String inner = rest.substring(1, rest.length() - 1).trim();
            if (!inner.isEmpty() && inner.indexOf('{') < 0 && inner.indexOf('}') < 0) {
                return new IfClause(cond, false, inner);
            }
            return null;
        }
        if (rest.isEmpty()) return null;
        return new IfClause(cond, false, rest);
    }

    private static int findCloseParen(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(') depth++;
            else if (c == ')' && --depth == 0) return i;
        }
        return -1;
    }

    /** 成功返回 null；失败返回原因，并记录大致字符列。 */
    private static String addAssignment(List<Line> lines, String text, Fn guard) {
        sErrorColumn.set(0);
        sErrorColumnEnd.set(0);
        String line = text.trim();
        if (line.startsWith("let ")) line = line.substring(4).trim();
        int eq = line.indexOf('=');
        if (eq <= 0) {
            sErrorColumn.set(1);
            sErrorColumnEnd.set(Math.max(1, line.length()));
            return "语句缺少 = 赋值";
        }
        if (eq + 1 < line.length() && line.charAt(eq + 1) == '=') {
            sErrorColumn.set(eq + 1);
            sErrorColumnEnd.set(line.length());
            return "== 是比较运算符，不能直接赋值；条件请写在 if 里";
        }
        char prev = line.charAt(eq - 1);
        if (prev == '>' || prev == '<' || prev == '!' || prev == '=') {
            sErrorColumn.set(eq + 1);
            sErrorColumnEnd.set(line.length());
            return "比较结果不能直接用来赋值；请写在 if 里";
        }
        String name = line.substring(0, eq).trim();
        String expr = line.substring(eq + 1).trim();
        if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            sErrorColumn.set(1);
            sErrorColumnEnd.set(Math.max(1, name.length()));
            return "变量名不合法：只能用字母、数字、下划线，且不能以数字开头";
        }
        if (expr.isEmpty()) {
            sErrorColumn.set(eq + 1);
            sErrorColumnEnd.set(line.length());
            return "= 后面缺少表达式";
        }
        Parser parser = new Parser(expr);
        Fn fn = parser.parseAll();
        if (fn == null) {
            String why = "表达式不合法";
            if ("arity".equals(parser.errorDetail)) why = "函数参数个数不对";
            else if ("unknown function".equals(parser.errorDetail)) why = "函数名不认识";
            else if ("多余字符".equals(parser.errorDetail)) why = "表达式后面有多余字符";
            else if (parser.errorDetail.startsWith("expected )")) why = "括号没有配对";
            else if ("unexpected".equals(parser.errorDetail)) why = "这里应该是数字、变量或 (";
            int exprStart = line.indexOf(expr, eq + 1);
            if (exprStart < 0) exprStart = eq + 1;
            int col = exprStart + Math.max(0, parser.errorAt) + 1;
            sErrorColumn.set(col);
            sErrorColumnEnd.set(line.length());
            return why + "（第 " + col + " 个字符附近）";
        }
        lines.add(new Line(name, fn, guard));
        return null;
    }

    private static Fn currentGuard(List<Block> blocks) {
        return blocks.isEmpty() ? null : blocks.get(blocks.size() - 1).active;
    }

    private static Fn and(Fn a, Fn b) {
        if (a == null) return b;
        if (b == null) return a;
        return v -> (a.eval(v) != 0.0 && b.eval(v) != 0.0) ? 1.0 : 0.0;
    }

    private static Fn not(Fn a) {
        return v -> a.eval(v) == 0.0 ? 1.0 : 0.0;
    }

    private static final class Parser {
        private final String s;
        private int i;
        int errorAt = -1;
        String errorDetail = "";

        Parser(String s) {
            this.s = s;
        }

        Fn parseAll() {
            errorAt = -1;
            errorDetail = "";
            try {
                Fn fn = parseCompare();
                skipSpace();
                if (i != s.length()) {
                    errorAt = i;
                    errorDetail = "多余字符";
                    return null;
                }
                return fn;
            } catch (Throwable t) {
                if (errorAt < 0) errorAt = Math.min(i, s.length());
                String msg = t.getMessage();
                errorDetail = msg == null ? "" : msg;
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
                case "rgb":
                    need(args, 3);
                    return v -> {
                        int r = (int) Math.round(clamp(args.get(0).eval(v), 0, 1) * 255);
                        int g = (int) Math.round(clamp(args.get(1).eval(v), 0, 1) * 255);
                        int b = (int) Math.round(clamp(args.get(2).eval(v), 0, 1) * 255);
                        return (double) ((r << 16) | (g << 8) | b);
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
