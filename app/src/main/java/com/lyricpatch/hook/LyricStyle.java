package com.lyricpatch.hook;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewParent;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.ScaleAnimation;
import android.view.animation.TranslateAnimation;
import android.widget.TextSwitcher;
import android.widget.TextView;

import com.lyricpatch.lib.ConfKeys;
import com.lyricpatch.lib.Util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 状态栏歌词的「外观层」：自定义字体 / 字重、整行切换动画、逐字高亮。
 *
 * 线程模型很重要：onDraw 里只读 volatile 快照，不碰 provider、不读文件、不建字体；
 * 这些都在一个后台线程里做（[ensureFresh]），避免在 SystemUI 绘制线程上阻塞。
 * 所有对外入口都吞异常，任何效果失败都只是效果不出现，不影响 ROM 自己画歌词。
 */
public final class LyricStyle {

    private static final String FONT_URI = "content://com.lyricpatch.config/font";
    private static final long CONFIG_TTL_MS = 1500L;
    private static final long FONT_MAX_BYTES = 16L * 1024 * 1024;

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lyricpatch-style");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean LOADING = new AtomicBoolean(false);
    private static volatile long sNextLoadAt;

    /** 配置快照：onDraw 只读这些字段 */
    private static volatile boolean sLoaded;
    private static volatile boolean sCustomFont;
    private static volatile int sWeight = 400;
    private static volatile String sFontStamp = "";
    private static volatile String sLineAnim = "fade";
    private static volatile int sAnimMs = 260;
    private static volatile boolean sAppear = true;
    private static volatile String sHighlight = "off";
    private static volatile Typeface sFont;
    private static volatile String sFontKey = "";

    private static final Map<View, String> FONT_APPLIED = new WeakHashMap<>();
    private static final Map<View, Typeface> FONT_ORIGINAL = new WeakHashMap<>();
    private static final Map<TextSwitcher, String> SWITCHER_KEY = new WeakHashMap<>();
    private static final Map<TextSwitcher, Animation> SWITCHER_IN = new WeakHashMap<>();
    private static final Map<TextSwitcher, Animation> SWITCHER_OUT = new WeakHashMap<>();
    /** 每个歌词控件：[已唱词数, 这个词开始的时间] */
    private static final Map<View, long[]> WORD_STATE = new WeakHashMap<>();

    private static final Paint OVERLAY = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int[] GRADIENT = {0xFF8A6CFF, 0xFFE9A8FF};

    private static Field sWords;
    private static Field sWordPos;
    private static Field sRtl;
    private static boolean sFieldsResolved;

    private static Field sWordText;
    private static Field sWordBegin;

    private LyricStyle() {
    }

    // ---------------- 配置 / 字体：后台加载 ----------------

    /** 每次绘制都调；命中缓存时只有一次时间比较，过期了才丢给后台线程 */
    private static void ensureFresh() {
        if (sLoaded && SystemClock.uptimeMillis() < sNextLoadAt) return;
        if (!LOADING.compareAndSet(false, true)) return;
        WORK.execute(() -> {
            try {
                loadSnapshot();
            } catch (Throwable ignored) {
                // 读配置失败就继续用旧快照
            } finally {
                sNextLoadAt = SystemClock.uptimeMillis() + CONFIG_TTL_MS;
                LOADING.set(false);
            }
        });
    }

    private static void loadSnapshot() {
        boolean custom = Util.confBool(ConfKeys.CUSTOM_FONT, false);
        int weight = Math.max(100, Math.min(900, Util.confInt(ConfKeys.FONT_WEIGHT, 400)));
        String stamp = Util.conf(ConfKeys.FONT_STAMP, "");
        String lineAnim = Util.conf(ConfKeys.LYRIC_LINE_ANIM, "fade");
        int animMs = Math.max(80, Math.min(1200, Util.confInt(ConfKeys.LYRIC_ANIM_MS, 260)));
        boolean appear = Util.confBool(ConfKeys.LYRIC_APPEAR, true);
        String highlight = Util.conf(ConfKeys.WORD_HIGHLIGHT, "off");

        Typeface font = sFont;
        String fontKey = sFontKey;
        if (custom && !stamp.isEmpty()) {
            if (!stamp.equals(fontKey) || font == null) {
                font = loadFont(stamp);
                fontKey = font == null ? "" : stamp;
            }
        } else {
            font = null;
            fontKey = "";
        }

        sFont = font;
        sFontKey = fontKey;
        sCustomFont = custom && font != null;
        sWeight = weight;
        sFontStamp = stamp;
        sLineAnim = lineAnim;
        sAnimMs = animMs;
        sAppear = appear;
        sHighlight = highlight;
        sLoaded = true;
    }

    private static Typeface loadFont(String stamp) {
        Context ctx = Util.context();
        if (ctx == null) return null;
        try {
            File dir = new File(ctx.getCacheDir(), "lyricpatch_font");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File f = new File(dir, "font_" + Integer.toHexString(stamp.hashCode()) + ".ttf");
            if (!f.exists() || f.length() == 0L) {
                InputStream in = ctx.getContentResolver().openInputStream(Uri.parse(FONT_URI));
                if (in == null) return null;
                try {
                    FileOutputStream out = new FileOutputStream(f);
                    try {
                        byte[] buf = new byte[16 * 1024];
                        long total = 0L;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            total += n;
                            if (total > FONT_MAX_BYTES) throw new IllegalStateException("font too large");
                            out.write(buf, 0, n);
                        }
                    } finally {
                        out.close();
                    }
                } finally {
                    in.close();
                }
            }
            Typeface tf = Typeface.createFromFile(f);
            Util.i("lyric font loaded: " + stamp.hashCode());
            return tf;
        } catch (Throwable t) {
            Util.logw("load lyric font failed", t);
            return null;
        }
    }

    // ---------------- onDraw 入口 ----------------

    /** onDraw 前调用：字体 / 字重 / 整行切换动画，只改 View，不动绘制 */
    public static void install(View view) {
        try {
            ensureFresh();
            if (!(view instanceof TextView)) return;
            applyFont((TextView) view);
            applyLineAnim(view);
        } catch (Throwable ignored) {
            // 外观效果失败不影响歌词
        }
    }

    private static void applyFont(TextView tv) {
        boolean custom = sCustomFont;
        int weight = sWeight;
        String key = (custom ? sFontKey : "raw") + "#" + weight;
        if (key.equals(FONT_APPLIED.get(tv))) return;

        Typeface original = FONT_ORIGINAL.get(tv);
        if (original == null) {
            original = tv.getTypeface();
            if (original == null) original = Typeface.DEFAULT;
            FONT_ORIGINAL.put(tv, original);
        }
        Typeface base = custom ? sFont : original;
        Typeface tf = (custom || weight != 400) ? Typeface.create(base, weight, false) : original;
        FONT_APPLIED.put(tv, key);

        // setTypeface 会 requestLayout，放到下一帧做，别在 draw 里改布局
        tv.post(() -> {
            try {
                tv.setTypeface(tf);
            } catch (Throwable ignored) {
                // 单次设置失败就保持原样
            }
        });
    }

    private static void applyLineAnim(View view) {
        ViewParent parent = view.getParent();
        if (!(parent instanceof TextSwitcher)) return;
        TextSwitcher ts = (TextSwitcher) parent;

        String style = sLineAnim;
        int ms = sAnimMs;
        boolean appear = sAppear;
        String key = style + "#" + ms + "#" + appear;
        Animation in = SWITCHER_IN.get(ts);
        Animation out = SWITCHER_OUT.get(ts);
        // 也对比一下实际动画对象：ROM 有时会自己重设，得能盖回去
        if (key.equals(SWITCHER_KEY.get(ts))
                && ts.getInAnimation() == in && ts.getOutAnimation() == out) {
            return;
        }

        if ("off".equals(style)) {
            in = null;
            out = null;
        } else {
            in = buildAnim(true, style, ms, appear);
            out = buildAnim(false, style, ms, appear);
        }
        ts.setInAnimation(in);
        ts.setOutAnimation(out);
        SWITCHER_KEY.put(ts, key);
        SWITCHER_IN.put(ts, in);
        SWITCHER_OUT.put(ts, out);
    }

    private static Animation buildAnim(boolean in, String style, int ms, boolean appear) {
        AnimationSet set = new AnimationSet(true);
        set.setDuration(ms);
        set.setFillAfter(false);
        boolean bounce = "bounce".equals(style);
        set.setInterpolator(in && bounce ? new OvershootInterpolator(1.4f) : new DecelerateInterpolator());
        set.addAnimation(new AlphaAnimation(in ? 0f : 1f, in ? 1f : 0f));

        float d = 0.6f;
        if ("fade".equals(style)) {
            // 纯淡入淡出
        } else if ("down".equals(style)) {
            set.addAnimation(in ? translate(0f, -d, 0f, 0f) : translate(0f, 0f, 0f, d));
        } else if ("left".equals(style)) {
            set.addAnimation(in ? translate(d, 0f, 0f, 0f) : translate(0f, 0f, -d, 0f));
        } else if ("right".equals(style)) {
            set.addAnimation(in ? translate(-d, 0f, 0f, 0f) : translate(0f, 0f, d, 0f));
        } else if ("zoom".equals(style)) {
            set.addAnimation(new ScaleAnimation(in ? 1.16f : 1f, in ? 1f : 0.84f,
                    in ? 1.16f : 1f, in ? 1f : 0.84f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
        } else {
            // up / slide / bounce：从下面滑上来
            set.addAnimation(in ? translate(0f, d, 0f, 0f) : translate(0f, 0f, 0f, -d));
            if (bounce || (in && appear)) {
                set.addAnimation(new ScaleAnimation(0.86f, 1f, 0.86f, 1f,
                        Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
            }
        }
        if (!in) {
            set.addAnimation(new ScaleAnimation(1f, 0.94f, 1f, 0.94f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
        }
        return set;
    }

    private static TranslateAnimation translate(float fromX, float fromY, float toX, float toY) {
        return new TranslateAnimation(
                Animation.RELATIVE_TO_SELF, fromX,
                Animation.RELATIVE_TO_SELF, toX,
                Animation.RELATIVE_TO_SELF, fromY,
                Animation.RELATIVE_TO_SELF, toY);
    }

    // ---------------- 逐字 / 整句高亮 ----------------

    /**
     * 原始 onDraw 之后调用：把已唱部分染成渐变。
     * 没有真逐字时不给进度，直接把整句染成渐变，保证非逐字歌词也有颜色。
     * pulse 模式下每唱到一个新词先亮一下再回落。
     */
    public static void drawHighlight(Canvas canvas, View view) {
        try {
            ensureFresh();
            String mode = sHighlight;
            if ("off".equals(mode) || !(view instanceof TextView)) return;
            TextView tv = (TextView) view;
            int width = tv.getWidth();
            int height = tv.getHeight();
            if (width <= 0 || height <= 0) return;

            boolean rtl = readBool(sRtl, view);
            boolean hasWords = resolve(view.getClass())
                    && read(sWords, view) instanceof List
                    && !((List<?>) read(sWords, view)).isEmpty();

            float used = 0f;
            int count = 0;
            if (hasWords) {
                long pos = readLong(sWordPos, view);
                if (pos > 0) {
                    Paint paint = tv.getPaint();
                    for (Object word : (List<?>) read(sWords, view)) {
                        String text = wordText(word);
                        if (text == null || text.isEmpty()) return;
                        if (wordBegin(word) > pos) break;
                        used += paint.measureText(text);
                        count++;
                    }
                }
            }

            if (count == 0) {
                // 非逐字：整句渐变
                tint(canvas, 0f, width, height, 255);
                return;
            }

            long now = SystemClock.uptimeMillis();
            long[] state = WORD_STATE.get(view);
            if (state == null) {
                state = new long[]{count, now - 500L};
                WORD_STATE.put(view, state);
            } else if (state[0] != count) {
                state[0] = count;
                state[1] = now;
            }
            int alpha = 255;
            if ("pulse".equals(mode)) {
                long dt = now - state[1];
                if (dt >= 0 && dt < 240L) {
                    alpha = (int) (255f * (0.78f + 0.22f * (1f - dt / 240f)));
                    view.postInvalidateDelayed(24L);
                }
            }
            if (rtl) {
                tint(canvas, width - used, width, height, alpha);
            } else {
                tint(canvas, 0f, used, height, alpha);
            }
        } catch (Throwable ignored) {
            // 染色失败就保持 ROM 原样
        }
    }

    /** SRC_ATOP 只改已经画出来的字，水平渐变；调用方负责 clip 之前的坐标系 */
    private static void tint(Canvas canvas, float left, float right, int height, int alpha) {
        if (right - left < 1f) return;
        OVERLAY.reset();
        OVERLAY.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        OVERLAY.setShader(new LinearGradient(left, 0f, right, 0f, GRADIENT, null, Shader.TileMode.CLAMP));
        OVERLAY.setAlpha(alpha);
        canvas.save();
        try {
            canvas.clipRect(left, 0f, right, height);
            canvas.drawRect(left, 0f, right, height, OVERLAY);
        } finally {
            canvas.restore();
        }
    }

    private static synchronized boolean resolve(Class<?> type) {
        if (sFieldsResolved) return sWords != null;
        sFieldsResolved = true;
        sWords = find(type, "mWordTiming");
        sWordPos = find(type, "mWordPositionMs");
        sRtl = find(type, "mTextRtl");
        return sWords != null;
    }

    private static void resolveWord(Object word) {
        if (sWordText != null || word == null) return;
        Class<?> cls = word.getClass();
        for (Field f : cls.getDeclaredFields()) {
            try {
                f.setAccessible(true);
            } catch (Throwable ignored) {
                continue;
            }
            if (f.getType() == String.class && sWordText == null) sWordText = f;
            String name = f.getName();
            if ("beginMs".equals(name) || "begin".equals(name)) sWordBegin = f;
        }
    }

    private static String wordText(Object word) {
        resolveWord(word);
        if (sWordText == null) return null;
        try {
            Object v = sWordText.get(word);
            return v instanceof String ? (String) v : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static long wordBegin(Object word) {
        resolveWord(word);
        if (sWordBegin == null) return -1L;
        try {
            Object v = sWordBegin.get(word);
            return v instanceof Number ? ((Number) v).longValue() : -1L;
        } catch (Throwable t) {
            return -1L;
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

    private static long readLong(Field f, Object target) {
        Object v = read(f, target);
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }

    private static boolean readBool(Field f, Object target) {
        Object v = read(f, target);
        return v instanceof Boolean && (Boolean) v;
    }
}
