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

/**
 * 状态栏歌词的“外观层”：自定义字体 / 字重、整行切换动画、逐字高亮。
 *
 * 全部由配置控制，默认关闭；所有实现都套了 try/catch，出问题只影响这些效果，
 * 不会拖累 ROM 自己的歌词绘制。
 */
public final class LyricStyle {

    private static final String FONT_URI = "content://com.lyricpatch.config/font";

    private static final Map<View, String> FONT_APPLIED = new WeakHashMap<>();
    private static final Map<View, Typeface> FONT_ORIGINAL = new WeakHashMap<>();
    private static final Map<TextSwitcher, String> SWITCHER_APPLIED = new WeakHashMap<>();
    /** 每个歌词控件：[已唱词数, 这个词开始的时间] */
    private static final Map<View, long[]> WORD_STATE = new WeakHashMap<>();

    private static final Paint OVERLAY = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int[] GRADIENT = {0xFF8A6CFF, 0xFFE9A8FF};

    private static long sConfAt;
    private static boolean sCustomFont;
    private static String sFontStamp = "";
    private static int sWeight = 400;
    private static String sLineAnim = "fade";
    private static int sAnimMs = 260;
    private static boolean sAppear = true;
    private static String sHighlight = "off";

    private static String sFontCacheKey = "";
    private static Typeface sFontCache;

    private static Field sWords;
    private static Field sWordPos;
    private static Field sRtl;
    private static boolean sFieldsResolved;

    private static Class<?> sWordClass;
    private static Field sWordText;
    private static Field sWordBegin;

    private LyricStyle() {
    }

    private static void refreshConf() {
        long now = SystemClock.uptimeMillis();
        if (sConfAt != 0 && now - sConfAt < 2000L) return;
        sConfAt = now;
        sCustomFont = Util.confBool(ConfKeys.CUSTOM_FONT, false);
        sFontStamp = Util.conf(ConfKeys.FONT_STAMP, "");
        sWeight = Math.max(100, Math.min(900, Util.confInt(ConfKeys.FONT_WEIGHT, 400)));
        sLineAnim = Util.conf(ConfKeys.LYRIC_LINE_ANIM, "fade");
        sAnimMs = Math.max(80, Math.min(1200, Util.confInt(ConfKeys.LYRIC_ANIM_MS, 260)));
        sAppear = Util.confBool(ConfKeys.LYRIC_APPEAR, true);
        sHighlight = Util.conf(ConfKeys.WORD_HIGHLIGHT, "off");
    }

    /** onDraw 前调用：字体 / 字重 / 整行切换动画，只改 View，不动绘制 */
    public static void install(View view) {
        try {
            refreshConf();
            if (!(view instanceof TextView)) return;
            applyFont((TextView) view);
            applyLineAnim(view);
        } catch (Throwable ignored) {
            // 外观效果失败不影响歌词
        }
    }

    // ---------------- 字体 / 字重 ----------------

    private static void applyFont(TextView tv) {
        String key = (sCustomFont ? sFontStamp : "default") + "#" + sWeight;
        if (key.equals(FONT_APPLIED.get(tv))) return;

        Typeface original = FONT_ORIGINAL.get(tv);
        if (original == null) {
            original = tv.getTypeface();
            FONT_ORIGINAL.put(tv, original == null ? Typeface.DEFAULT : original);
        }
        if (original == null) original = Typeface.DEFAULT;

        Typeface base = original;
        if (sCustomFont && !sFontStamp.isEmpty()) {
            Typeface custom = customFont();
            if (custom != null) base = custom;
        }
        Typeface tf = sWeight == 400 ? base : Typeface.create(base, sWeight, false);
        tv.setTypeface(tf);
        FONT_APPLIED.put(tv, key);
    }

    private static Typeface customFont() {
        Context ctx = Util.context();
        if (ctx == null || sFontStamp.isEmpty()) return null;
        if (sFontStamp.equals(sFontCacheKey)) return sFontCache;
        try {
            File dir = new File(ctx.getCacheDir(), "lyricpatch_font");
            if (!dir.exists() && !dir.mkdirs()) return null;
            File f = new File(dir, "font_" + Integer.toHexString(sFontStamp.hashCode()) + ".ttf");
            if (!f.exists() || f.length() == 0L) {
                InputStream in = ctx.getContentResolver().openInputStream(Uri.parse(FONT_URI));
                if (in == null) return null;
                try {
                    FileOutputStream out = new FileOutputStream(f);
                    try {
                        byte[] buf = new byte[16 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    } finally {
                        out.close();
                    }
                } finally {
                    in.close();
                }
            }
            Typeface tf = Typeface.createFromFile(f);
            sFontCacheKey = sFontStamp;
            sFontCache = tf;
            Util.i("lyric font loaded: " + sFontStamp.hashCode());
            return tf;
        } catch (Throwable t) {
            Util.logw("load lyric font failed", t);
            return null;
        }
    }

    // ---------------- 整行切换动画 ----------------

    private static void applyLineAnim(View view) {
        ViewParent parent = view.getParent();
        if (!(parent instanceof TextSwitcher)) return;
        TextSwitcher ts = (TextSwitcher) parent;
        String key = sLineAnim + "#" + sAnimMs + "#" + sAppear;
        if (key.equals(SWITCHER_APPLIED.get(ts))) return;

        if ("off".equals(sLineAnim)) {
            ts.setInAnimation(null);
            ts.setOutAnimation(null);
        } else {
            ts.setInAnimation(buildAnim(true));
            ts.setOutAnimation(buildAnim(false));
        }
        SWITCHER_APPLIED.put(ts, key);
    }

    private static Animation buildAnim(boolean in) {
        AnimationSet set = new AnimationSet(true);
        set.setDuration(sAnimMs);
        set.setFillAfter(false);
        if (in && "bounce".equals(sLineAnim)) {
            set.setInterpolator(new OvershootInterpolator(1.4f));
        } else {
            set.setInterpolator(new DecelerateInterpolator());
        }
        set.addAnimation(new AlphaAnimation(in ? 0f : 1f, in ? 1f : 0f));

        if ("slide".equals(sLineAnim)) {
            float d = 0.55f;
            set.addAnimation(in
                    ? new TranslateAnimation(Animation.RELATIVE_TO_SELF, 0f,
                    Animation.RELATIVE_TO_SELF, 0f, Animation.RELATIVE_TO_SELF, d,
                    Animation.RELATIVE_TO_SELF, 0f)
                    : new TranslateAnimation(Animation.RELATIVE_TO_SELF, 0f,
                    Animation.RELATIVE_TO_SELF, 0f, Animation.RELATIVE_TO_SELF, 0f,
                    Animation.RELATIVE_TO_SELF, -d));
        }
        if (in && (sAppear || "bounce".equals(sLineAnim))) {
            set.addAnimation(new ScaleAnimation(0.86f, 1f, 0.86f, 1f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
        } else if (!in) {
            set.addAnimation(new ScaleAnimation(1f, 0.94f, 1f, 0.94f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
        }
        return set;
    }

    // ---------------- 逐字高亮 ----------------

    /**
     * 原始 onDraw 之后调用：把已唱部分染成渐变（SRC_ATOP 只作用在已经画出来的字上），
     * pulse 模式下每唱到一个新词先亮一下再回落，形成逐字弹动。
     */
    public static void drawHighlight(Canvas canvas, View view) {
        try {
            refreshConf();
            if ("off".equals(sHighlight) || !(view instanceof TextView)) return;
            if (!resolve(view.getClass())) return;

            Object words = read(sWords, view);
            if (!(words instanceof List) || ((List<?>) words).isEmpty()) return;
            long pos = readLong(sWordPos, view);
            if (pos <= 0) return;

            TextView tv = (TextView) view;
            int width = tv.getWidth();
            int height = tv.getHeight();
            if (width <= 0 || height <= 0) return;

            Paint paint = tv.getPaint();
            float used = 0f;
            int count = 0;
            for (Object word : (List<?>) words) {
                String text = wordText(word);
                if (text == null || text.isEmpty()) return;
                long begin = wordBegin(word);
                if (begin > pos) break;
                used += paint.measureText(text);
                count++;
            }
            if (used <= 0f || count == 0) return;

            boolean rtl = readBool(sRtl, view);
            long now = SystemClock.uptimeMillis();
            long[] state = WORD_STATE.get(view);
            if (state == null) {
                state = new long[]{count, now - 500L};
                WORD_STATE.put(view, state);
            } else if (state[0] != count) {
                state[0] = count;
                state[1] = now;
            }

            float pulse = 0f;
            if ("pulse".equals(sHighlight)) {
                long dt = now - state[1];
                if (dt >= 0 && dt < 240L) {
                    pulse = 1f - dt / 240f;
                    view.postInvalidateDelayed(16L);
                }
            }

            OVERLAY.reset();
            OVERLAY.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            OVERLAY.setShader(new LinearGradient(0f, 0f, Math.max(1f, used), 0f,
                    GRADIENT, null, Shader.TileMode.CLAMP));
            OVERLAY.setAlpha(pulse > 0f ? (int) (255f * (0.78f + 0.22f * pulse)) : 255);

            canvas.save();
            try {
                if (rtl) {
                    canvas.clipRect(width - used, 0f, (float) width, height);
                    canvas.drawRect(width - used, 0f, (float) width, height, OVERLAY);
                } else {
                    canvas.clipRect(0f, 0f, used, height);
                    canvas.drawRect(0f, 0f, used, height, OVERLAY);
                }
            } finally {
                canvas.restore();
            }
        } catch (Throwable ignored) {
            // 染色失败就保持 ROM 原样
        }
    }

    private static synchronized boolean resolve(Class<?> type) {
        if (sFieldsResolved) return sWords != null;
        sFieldsResolved = true;
        sWords = find(type, "mWordTiming");
        sWordPos = find(type, "mWordPositionMs");
        sRtl = find(type, "mTextRtl");
        return sWords != null && sWordPos != null;
    }

    private static void resolveWord(Object word) {
        if (sWordText != null || word == null) return;
        Class<?> cls = word.getClass();
        sWordClass = cls;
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
