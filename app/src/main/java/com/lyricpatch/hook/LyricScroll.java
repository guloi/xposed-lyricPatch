package com.lyricpatch.hook;

import com.lyricpatch.core.Conf;
import com.lyricpatch.core.Logs;

import android.graphics.Paint;
import android.os.SystemClock;
import com.lyricpatch.lib.ConfKeys;
import android.view.View;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 逐字（word timing）模式下「长句显示不全」的修复。
 *
 * 逆向 SystemUI 的 LyricTextView#onDraw，它有两条完全分开的分支：
 *
 *   ① mWordTiming 非空 → 卡拉OK 自绘：整句先用 45% 透明度打底，
 *      再按「已唱宽度」clipRect 把高亮部分重画一遍。这条分支把文本钉死在
 *      x = 0（LTR）/ x = getWidth()（RTL），既不看 mOffset，也不会起跑马灯。
 *      于是只要句子比控件宽，右边那一截就永远画不出来 —— 这就是「显示不完全」。
 *
 *   ② mWordTiming 为空 → ROM 自己的跑马灯：mOffset 每 10ms 减少 mScrollSpeed（默认 4）像素，
 *      直到 (getWidth() - mOffset) 装得下整句，滚完停住；起播靠 mStartScrollRunnable 延迟 500ms。
 *
 * 但 LyricViewController#setWordTiming() 每次刷新（mPositionUpdateRunnable 每 250ms 一次）
 * 都会把 mStopped 置 true、并 removeCallbacks(mStartScrollRunnable)，
 * 所以逐字模式永远进不了 ②，长句只能被硬裁。
 *
 * 这里不碰 ROM 的任何绘制代码，只在 onDraw 外面套一层 canvas.translate(dx, 0)：
 * ① 画出来的「底字 + 高亮前缀」整体跟着 dx 平移；ROM 内部的 clipRect 是在
 * 平移之后的坐标系里执行的，所以高亮被视口裁得刚刚好，观感和原生跑马灯一致。
 * dx 的节奏由 word_scroll_* 决定：先等 word_scroll_delay（默认 500ms）。
 * 跟随模式默认按当前播放位置算已唱宽度，直接跟着高亮滚；手动定速或关闭跟随时，
 * 才退回按行时长把剩余路程铺满。
 * 滚动期间自己 postInvalidateDelayed 维持帧率（ROM 只每 250ms 才刷一次）。
 */
public final class LyricScroll {

    /** 与 ROM 一致：每 10ms 走 mScrollSpeed 像素 */
    static final long FRAME_MS = 10L;

    /** 每个 LyricTextView 的滚动状态（TextSwitcher 里 current/next 各一个） */
    private static final Map<View, State> STATES = new WeakHashMap<>();

    private static Field sText;
    private static Field sWords;
    private static Field sTextWidth;
    private static Field sRtl;
    private static Field sWordPos;
    private static volatile boolean sResolved;

    /** Word 的时间字段，第一次用到才解 */
    private static Field sWordBegin;
    private static Field sWordEnd;
    private static Field sWordText;
    private static boolean sWordResolved;

    private static long sConfAt;
    private static boolean sConfOn = true;
    /** 跟随：先定住，唱到快贴右边才跟着挪（不一直滚，更像 ROM） */
    private static boolean sConfFollow = true;
    /** 开始滚动的时机（整句百分比）；0 = 自动 */
    private static int sConfStartPct;
    private static int sConfSpeed;
    private static int sConfDelay = 500;

    /**
     * 一帧要用的结果：
     *   dx      平移量（px，负数=向左滚）
     *   done    已经滚到底
     *   delayMs 下次自己排重绘的间隔（0 = 不排，交给 ROM 的下一次刷新）
     */
    public static final class Scroll {
        public final float dx;
        public final boolean done;
        public final long delayMs;

        Scroll(float dx, boolean done, long delayMs) {
            this.dx = dx;
            this.done = done;
            this.delayMs = delayMs;
        }
    }

    private static final class State {
        /** mWordTiming 的实例：同一行内 ROM 反复复用同一个 List，换行才变 */
        Object words;
        String text;
        long startAt;
        /** 这行的时长 / 第一个词的时间，换行才重新算 */
        long span = -1L;
        long first = -2L;
        /** 每个词的宽度与开始时间，跟随滚动时不再每帧 measureText */
        float[] wordWidths;
        long[] wordBegins;
        float wordTotal = -1f;
        boolean metricsReady;
    }

    private LyricScroll() {
    }

    /**
     * 这一帧要不要接管绘制。返回 null 表示原样交给 ROM：
     * 开关关掉 / 没有逐字 / 没有文本 / 控件还没量好 / 文本本来就装得下。
     */
    public static Scroll prepare(View view) {
        if (view == null) return null;

        refreshConf();
        if (!sConfOn) return null;
        if (!resolve(view.getClass())) return null;

        Object words = read(sWords, view);
        if (!(words instanceof List) || ((List<?>) words).isEmpty()) {
            forget(view);
            return null;
        }

        Object textObj = read(sText, view);
        if (!(textObj instanceof String)) {
            forget(view);
            return null;
        }
        String text = (String) textObj;
        if (text.isEmpty()) {
            forget(view);
            return null;
        }

        int width = view.getWidth();
        if (width <= 0) return null;

        float textWidth = measuredWidth(view, text);
        if (textWidth <= width) {          // 放得下：ROM 自己左/右对齐就挺好
            forget(view);
            return null;
        }

        long now = SystemClock.uptimeMillis();
        Object posObj = read(sWordPos, view);
        long pos = posObj instanceof Long ? (Long) posObj : -1L;
        State st;
        synchronized (STATES) {
            st = STATES.get(view);
            if (st == null || st.words != words || !text.equals(st.text)) {
                st = new State();
                st.words = words;
                st.text = text;
                st.span = spanMs(words);
                st.first = firstBeginMs(words);
                prepareMetrics(view, words, st);
                // 从半路 seek 进来时别再从头滚一遍：把已经唱过的那段先补进 startAt
                long already = 0L;
                if (pos >= 0 && st.first >= 0) already = Math.max(0L, pos - st.first);
                st.startAt = now - already;
                STATES.put(view, st);
                if (Logs.isDebug() && Logs.allow("scroll-line:" + text, 1000L)) {
                    Logs.d("word scroll: 新行 text=" + (int) textWidth + "px > view="
                            + width + "px, 需滚 " + (int) (textWidth - width) + "px: "
                            + brief(text));
                }
            }
        }

        long first = st.first;
        long span = st.span;
        float maxScroll = textWidth - width;

        Object rtlObj = read(sRtl, view);
        boolean rtl = rtlObj instanceof Boolean && (Boolean) rtlObj;

        // 还没到起播时间（默认 500ms）：这一帧不动，只在那一下把自己叫醒，
        // 省的为了一个静止画面跑 100fps
        long remaining = st.startAt + sConfDelay - now;
        if (remaining > 0) return new Scroll(0f, false, remaining);

        long elapsed = -remaining;

        // 跟随模式默认按「当前歌曲位置」直接算已唱宽度：
        // 这样暂停/seek 不会让墙钟和播放位置漂移，高亮也不会跑到屏幕外才滚。
        if (sConfFollow && sConfSpeed <= 0 && pos >= 0 && first >= 0) {
            float highlight = st.metricsReady
                    ? cachedHighlight(st, textWidth, pos)
                    : highlightedWidth(view, words, textWidth, pos, first, span);
            if (sConfStartPct > 0
                    && highlight < textWidth * (sConfStartPct / 100f)) {
                return new Scroll(0f, false, FRAME_MS);
            }
            float progress = Math.max(0f, Math.min(maxScroll, highlight - width));
            boolean done = progress >= maxScroll - 0.001f;
            if (done) progress = maxScroll;
            return new Scroll(Math.round(rtl ? progress : -progress), done,
                    done ? 0L : FRAME_MS);
        }

        // 非跟随 / 手动定速：沿用原来的时间轴，先定住再按剩余时长铺满。
        long holdMs = 0L;
        if (sConfFollow) {
            float hold;
            if (sConfStartPct > 0) {
                // 用户指定了百分比：整句播到第 x% 时开始滚动
                hold = sConfStartPct / 100f;
            } else {
                // 自动：一屏能装下整行的多少，就是能静止多大比例
                float fits = width / Math.max(1f, textWidth);
                // 下限从 0.35 降到 0.05：
                // 长句时一屏只装得下 0.2 左右，等到 0.35 才开始滚，
                // 高亮已经跑到右边缘甚至出屏，看起来就是“位移跟不上”。
                hold = Math.min(0.85f, Math.max(0.05f, fits));
            }
            holdMs = (long) (span * hold);
        }

        if (elapsed < holdMs) {
            // 静止阶段：等 hold 结束那一刻再叫醒自己
            return new Scroll(0f, false, Math.max(1L, holdMs - elapsed));
        }

        float progress;
        if (sConfSpeed > 0) {
            // 手动定速：从开始滚的那一瞬起，每 10ms 走 sConfSpeed 像素
            progress = ((elapsed - holdMs) / (float) FRAME_MS) * sConfSpeed;
        } else {
            // 自动：剩下的路程按「这一行还要唱多久」铺满，句尾刚好露出来
            // 起点已经先等过 sConfDelay，这段也要从剩余路程里扣掉，
            // 否则句尾会差最后一截（delay 越大差得越多）
            long liveMs = Math.max(1L, span - holdMs - sConfDelay);
            progress = (elapsed - holdMs) / (float) liveMs * maxScroll;
        }
        boolean done = progress >= maxScroll;
        if (done) progress = maxScroll;

        // RTL 文本是右对齐画的，要往右滚才能露出句尾（和 ROM 跑马灯同方向）
        return new Scroll(Math.round(rtl ? progress : -progress), done, done ? 0L : FRAME_MS);
    }

    /** 配置热读，但每帧都去问一遍配置太亏，3 秒一次就够 */
    private static void refreshConf() {
        long now = SystemClock.uptimeMillis();
        if (sConfAt != 0 && now - sConfAt < 3000L) return;
        sConfAt = now;
        sConfOn = Conf.bool(ConfKeys.WORD_SCROLL, true);
        sConfFollow = Conf.bool(ConfKeys.WORD_SCROLL_FOLLOW, true);
        sConfStartPct = Math.min(95, Math.max(0, Conf.getInt(ConfKeys.WORD_SCROLL_START_PCT, 0)));
        sConfSpeed = Math.max(0, Conf.getInt(ConfKeys.WORD_SCROLL_SPEED, 0));
        sConfDelay = Math.max(0, Conf.getInt(ConfKeys.WORD_SCROLL_DELAY, 500));
    }

    private static boolean resolve(Class<?> type) {
        if (sResolved) return sText != null && sWords != null && sTextWidth != null && sRtl != null;
        synchronized (LyricScroll.class) {
            if (sResolved) return sText != null && sWords != null && sTextWidth != null && sRtl != null;
            sResolved = true;

            sText = find(type, "mText");
            sWords = find(type, "mWordTiming");
            sTextWidth = find(type, "mTextWidth");
            sRtl = find(type, "mTextRtl");
            sWordPos = find(type, "mWordPositionMs");   // 可选的：拿不到就当 0

            boolean ok = sText != null && sWords != null && sTextWidth != null && sRtl != null;
            if (!ok) Logs.w("LyricTextView 字段缺失，逐字长句滚动不可用");
            return ok;
        }
    }

    private static Field find(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
                // 继续往父类找
            }
        }
        return null;
    }

    private static Object read(Field f, Object target) {
        if (f == null || target == null) return null;
        try {
            return f.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    /** ROM 在 onTextChanged 里算好了 mTextWidth，直接用；拿不到才自己量一遍 */
    private static float measuredWidth(View view, String text) {
        Object v = read(sTextWidth, view);
        if (v instanceof Integer && (Integer) v > 0) return (Integer) v;
        if (view instanceof TextView) {
            try {
                return ((TextView) view).getPaint().measureText(text);
            } catch (Throwable ignored) {
                // 量不出来就当 0，不滚动
            }
        }
        return 0f;
    }

    /** 这一行大概唱多久（词级时间直接给了），拿不到就当 4 秒 */
    private static long spanMs(Object words) {
        long first = -1L;
        long last = -1L;
        try {
            List<?> list = (List<?>) words;
            for (int i = 0; i < list.size(); i++) {
                Object word = list.get(i);
                resolveWord(word);
                long begin = asLong(read(sWordBegin, word), -1L);
                long end = asLong(read(sWordEnd, word), -1L);
                if (begin >= 0 && first < 0) first = begin;
                if (end > last) last = end;
            }
        } catch (Throwable ignored) {
            // 读不到就按默认时长走
        }
        if (first < 0 || last <= first) return 4000L;
        return Math.max(700L, Math.min(15000L, last - first));
    }

    private static long firstBeginMs(Object words) {
        try {
            List<?> list = (List<?>) words;
            if (!list.isEmpty()) {
                Object word = list.get(0);
                resolveWord(word);
                return asLong(read(sWordBegin, word), -1L);
            }
        } catch (Throwable ignored) {
            // 拿不到就返回 -1
        }
        return -1L;
    }

    /** 词宽 / 开始时间只在一行第一次出现时量，之后每帧只查表。 */
    private static void prepareMetrics(View view, Object words, State st) {
        if (!(view instanceof TextView)) return;
        try {
            List<?> list = (List<?>) words;
            int n = list.size();
            float[] widths = new float[n];
            long[] begins = new long[n];
            Paint paint = ((TextView) view).getPaint();
            float total = 0f;
            for (int i = 0; i < n; i++) {
                Object word = list.get(i);
                resolveWord(word);
                String text = wordText(word);
                long begin = asLong(read(sWordBegin, word), -1L);
                if (text == null || begin < 0) return;
                float w = paint.measureText(text);
                widths[i] = w;
                begins[i] = begin;
                total += w;
            }
            if (total > 0f) {
                st.wordWidths = widths;
                st.wordBegins = begins;
                st.wordTotal = total;
                st.metricsReady = true;
            }
        } catch (Throwable ignored) {
            // 量不出来就继续走每帧测量 / 比例估算的旧路径
        }
    }

    private static float cachedHighlight(State st, float textWidth, long pos) {
        float sung = 0f;
        for (int i = 0; i < st.wordWidths.length; i++) {
            if (st.wordBegins[i] <= pos) sung += st.wordWidths[i];
        }
        return Math.min(textWidth, textWidth * (sung / st.wordTotal));
    }

    /**
     * 当前已唱宽度。按词文本测量再等比缩放到 mTextWidth，和 ROM 的染色范围对得上；
     * 词对象没文本字段时退回按播放进度比例估算。
     */
    private static float highlightedWidth(View view, Object words, float textWidth,
                                          long pos, long first, long span) {
        if (view instanceof TextView) {
            try {
                Paint paint = ((TextView) view).getPaint();
                List<?> list = (List<?>) words;
                float total = 0f;
                float sung = 0f;
                for (int i = 0; i < list.size(); i++) {
                    Object word = list.get(i);
                    resolveWord(word);
                    String text = wordText(word);
                    long begin = asLong(read(sWordBegin, word), -1L);
                    if (text == null || begin < 0) {
                        return proportionalHighlight(textWidth, pos, first, span);
                    }
                    float w = paint.measureText(text);
                    total += w;
                    if (begin <= pos) sung += w;
                }
                if (total > 0f) {
                    return Math.min(textWidth, textWidth * (sung / total));
                }
            } catch (Throwable ignored) {
                // 测量失败就退回按进度比例
            }
        }
        return proportionalHighlight(textWidth, pos, first, span);
    }

    private static float proportionalHighlight(float textWidth, long pos, long first, long span) {
        if (span <= 0L || first < 0L || pos <= first) return 0f;
        float fraction = (pos - first) / (float) span;
        return textWidth * Math.max(0f, Math.min(1f, fraction));
    }

    private static void resolveWord(Object word) {
        if (sWordResolved || word == null) return;
        sWordResolved = true;
        sWordBegin = find(word.getClass(), "beginMs");
        if (sWordBegin == null) sWordBegin = find(word.getClass(), "begin");
        sWordEnd = find(word.getClass(), "endMs");
        if (sWordEnd == null) sWordEnd = find(word.getClass(), "end");
        for (Field field : word.getClass().getDeclaredFields()) {
            try {
                field.setAccessible(true);
            } catch (Throwable ignored) {
                continue;
            }
            if (field.getType() == String.class && sWordText == null) {
                sWordText = field;
            }
        }
    }

    private static String wordText(Object word) {
        if (sWordText == null || word == null) return null;
        try {
            Object value = sWordText.get(word);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long asLong(Object v, long def) {
        return v instanceof Number ? ((Number) v).longValue() : def;
    }

    private static void forget(View view) {
        synchronized (STATES) {
            STATES.remove(view);
        }
    }

    private static String brief(String s) {
        return s.length() <= 24 ? s : s.substring(0, 24) + "…";
    }
}
