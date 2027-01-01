package com.lyricpatch.hook;

import com.lyricpatch.core.Conf;
import com.lyricpatch.core.CoverMonet;
import com.lyricpatch.core.Expr;
import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Script;

import android.content.Context;
import android.content.res.Configuration;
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
import android.graphics.Matrix;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.animation.RotateAnimation;
import android.view.animation.Transformation;

import org.json.JSONArray;
import org.json.JSONObject;
import android.view.animation.ScaleAnimation;
import android.view.animation.TranslateAnimation;
import android.widget.TextSwitcher;
import android.widget.TextView;
import android.util.TypedValue;

import com.lyricpatch.lib.ConfKeys;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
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
    private static volatile int sAllScale = 100;
    private static volatile int sFontScale = 100;
    private static volatile int sTrScale = 100;
    private static volatile String sLineAnim = "fade";
    private static volatile int sAnimMs = 260;
    private static volatile boolean sAppear = true;
    private static volatile String sHighlight = "off";
    /** 自定义行动画（JSON 数组），和行动画选择 custom:<id> 配合用 */
    private static volatile JSONArray sCustomAnims = new JSONArray();
    private static volatile Typeface sFont;
    private static volatile String sFontKey = "";

    private static final Map<View, String> FONT_APPLIED = new WeakHashMap<>();
    private static final Map<View, Typeface> FONT_ORIGINAL = new WeakHashMap<>();
    private static final Map<TextView, Float> FONT_ORIGINAL_SIZE =
        Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, String> SIZE_APPLIED =
        Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, Boolean> SUBTITLE_VIEWS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextView, Integer> SUBTITLE_ORIGINAL =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<TextSwitcher, String> SWITCHER_KEY = new WeakHashMap<>();
    private static final Map<TextSwitcher, Animation> SWITCHER_IN = new WeakHashMap<>();
    private static final Map<TextSwitcher, Animation> SWITCHER_OUT = new WeakHashMap<>();
    /** 每个歌词控件：[已唱词数, 这个词开始的时间] */
    private static final Map<View, long[]> WORD_STATE = new WeakHashMap<>();

    private static final Paint OVERLAY = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final PorterDuffXfermode SRC_ATOP =
            new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP);
    private static final ThreadLocal<float[]> HSV = ThreadLocal.withInitial(() -> new float[3]);
    private static Shader sTintShader;
    private static float sTintLeft, sTintRight;
    private static int sTintC1, sTintC2;
    private static Shader sCustomShader;
    private static float sCustomLeft, sCustomRight;
    private static int sCustomC1, sCustomC2;
    private static Shader sBaseShader;
    private static float sBaseWidth;
    private static int sBaseC1, sBaseC2;
    private static Shader sRangeShader;
    private static float sRangeLeft, sRangeRight;
    private static int sRangeC1, sRangeC2;
    /** 逐字高亮的渐变起止色（可在设置里改） */
    private static volatile int[] sGradient = {0xFF88B028, 0xFFC6D85A};
    /** 自定义逐字高亮：颜色 / 不透明度 / 弹动幅度 / 弹动曲线 */
    private static volatile boolean sChGradient = true;
    private static volatile int[] sChColors = {0xFF88B028, 0xFFC6D85A};
    private static volatile int sChAlpha = 100;
    private static volatile int sChPulse = 22;
    private static volatile Interpolator sChEasing = new OvershootInterpolator(1.8f);
    /** 脚本控制：按词求值的数学表达式（t = 词进度） */
    private static volatile boolean sChScript = false;
    private static volatile String sChScriptAlpha = "1";
    private static volatile String sChScriptMix = "0";
    private static final java.util.Map<String, Expr.Fn> SCRIPT_FNS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Script.Plan sChScriptPlan;
    /** 弹动幅度：已唱部分明暗起伏的最大比例（0–60%） */
    private static volatile int sPulsePercent = 22;

    /** 歌词背景：off / solid / gradient */
    private static volatile String sBgMode = "off";
    private static volatile int[] sBgColors = {0xFF000000, 0xFF000000};
    private static volatile int sBgAlpha = 30;
    private static volatile int sBgRadius = 12;
    /** 翻译副标题自定义颜色（脚本 translation_* 可按字段覆盖） */
    private static volatile boolean sTrCustom = false;
    private static volatile int sTrColor = 0xFFFFFFFF;
    private static volatile int sTrAlpha = 100;
    private static final Paint BASE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static Field sWords;
    private static Field sWordPos;
    private static Field sRtl;
    private static volatile boolean sFieldsResolved;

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
        boolean custom = Conf.bool(ConfKeys.CUSTOM_FONT, false);
        int weight = Math.max(100, Math.min(900, Conf.getInt(ConfKeys.FONT_WEIGHT, 400)));
        String stamp = Conf.get(ConfKeys.FONT_STAMP, "");
        String lineAnim = Conf.get(ConfKeys.LYRIC_LINE_ANIM, "fade");
        int animMs = Math.max(80, Math.min(1200, Conf.getInt(ConfKeys.LYRIC_ANIM_MS, 260)));
        boolean appear = Conf.bool(ConfKeys.LYRIC_APPEAR, true);
        String highlight = Conf.get(ConfKeys.WORD_HIGHLIGHT, "off");
        JSONArray customAnims = Conf.getJSONArray(ConfKeys.CUSTOM_ANIMS, new JSONArray());
        int color1 = parseColor(Conf.get(ConfKeys.HIGHLIGHT_COLOR_1, "#88B028"), 0xFF88B028);
        int color2 = parseColor(Conf.get(ConfKeys.HIGHLIGHT_COLOR_2, "#C6D85A"), 0xFFC6D85A);
        int pulse = Math.max(0, Math.min(60, Conf.getInt(ConfKeys.HIGHLIGHT_PULSE, 22)));
        sGradient = new int[]{color1, color2};
        sPulsePercent = pulse;

        // 自定义逐字高亮
        sChGradient = Conf.bool(ConfKeys.CH_GRADIENT, true);
        sChColors = new int[]{
                parseColor(Conf.get(ConfKeys.CH_COLOR_1, "#88B028"), 0xFF88B028),
                parseColor(Conf.get(ConfKeys.CH_COLOR_2, "#C6D85A"), 0xFFC6D85A),
        };
        sChAlpha = Math.max(0, Math.min(100, Conf.getInt(ConfKeys.CH_ALPHA, 100)));
        sChScript = Conf.bool(ConfKeys.CH_SCRIPT, false);
        sChScriptAlpha = Conf.get(ConfKeys.CH_SCRIPT_ALPHA, "1");
        sChScriptMix = Conf.get(ConfKeys.CH_SCRIPT_MIX, "0");
        SCRIPT_FNS.clear();
        String scriptCode = Conf.get(ConfKeys.CH_SCRIPT_CODE, "");
        if (sChScript && scriptCode.trim().isEmpty()) {
            // 兼容旧版：只有 alpha / mix 两个表达式
            StringBuilder sb = new StringBuilder();
            if (!sChScriptAlpha.trim().isEmpty()) sb.append("alpha = ").append(sChScriptAlpha).append('\n');
            if (!sChScriptMix.trim().isEmpty()) sb.append("mix = ").append(sChScriptMix).append('\n');
            scriptCode = sb.toString();
        }
        sChScriptPlan = Script.compile(scriptCode);
        sChPulse = Math.max(0, Math.min(60, Conf.getInt(ConfKeys.CH_PULSE, 22)));
        try {
            JSONObject ch = new JSONObject();
            ch.put("easing", Conf.get(ConfKeys.CH_EASING, "bounce"));
            ch.put("bezier", Conf.getJSONArray(ConfKeys.CH_BEZIER, new JSONArray()));
            ch.put("exprs", Conf.getJSONArray(ConfKeys.CH_EXPRS, new JSONArray()));
            ch.put("exprMode", Conf.get(ConfKeys.CH_EXPR_MODE, "avg"));
            sChEasing = easingInterpolator(ch, true);
        } catch (Throwable ignored) {
            sChEasing = new OvershootInterpolator(1.8f);
        }
        sBgMode = Conf.get(ConfKeys.LYRIC_BG, "off");
        sBgColors = new int[]{
                parseColor(Conf.get(ConfKeys.LYRIC_BG_COLOR_1, "#000000"), 0xFF000000),
                parseColor(Conf.get(ConfKeys.LYRIC_BG_COLOR_2, "#000000"), 0xFF000000),
        };
        sBgAlpha = Math.max(0, Math.min(100, Conf.getInt(ConfKeys.LYRIC_BG_ALPHA, 30)));
        sBgRadius = Math.max(0, Math.min(24, Conf.getInt(ConfKeys.LYRIC_BG_RADIUS, 12)));
        sTrCustom = Conf.bool(ConfKeys.TRANSLATION_COLOR_CUSTOM, false);
        sTrColor = parseColor(Conf.get(ConfKeys.TRANSLATION_COLOR, "#FFFFFF"), 0xFFFFFFFF);
        sTrAlpha = Math.max(0, Math.min(100, Conf.getInt(ConfKeys.TRANSLATION_ALPHA, 100)));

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
        sCustomAnims = customAnims;
        sAllScale = (int) clamp(Conf.getInt(ConfKeys.ALL_SCALE, 100), 50, 200);
        sFontScale = (int) clamp(Conf.getInt(ConfKeys.FONT_SCALE, 100), 50, 200);
        sTrScale = (int) clamp(Conf.getInt(ConfKeys.TRANSLATION_SCALE, 100), 50, 200);
        sLoaded = true;
        try {
            List<TextView> views;
            synchronized (SUBTITLE_VIEWS) {
                views = new ArrayList<>(SUBTITLE_VIEWS.keySet());
            }
            for (TextView tv : views) {
                try {
                    tv.post(() -> styleSubtitleText(tv));
                } catch (Throwable ignored) {
                    // 视图已回收就跳过
                }
            }
        } catch (Throwable ignored) {
            // 副标题刷新失败不影响歌词
        }
    }

    private static Typeface loadFont(String stamp) {
        Context ctx = Conf.context();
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
            Logs.i("lyric font loaded: " + stamp.hashCode());
            return tf;
        } catch (Throwable t) {
            Logs.logw("load lyric font failed", t);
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
    // 记录原始字号（在任何 setTextSize 之前）
    Float recordedOrig = FONT_ORIGINAL_SIZE.get(tv);
    if (recordedOrig == null || recordedOrig <= 0f) {
        float current = tv.getTextSize();
        if (current > 0f) {
            recordedOrig = current;
            FONT_ORIGINAL_SIZE.put(tv, current);
        }
    }

    boolean custom = sCustomFont;
    int weight = sWeight;
    // 副标题走翻译缩放，主歌词走字体缩放；两者再乘“全部”
    boolean isSubtitle = SUBTITLE_VIEWS.containsKey(tv);
    int scale = isSubtitle ? sTrScale : sFontScale;
    float effective = (sAllScale / 100f) * (scale / 100f);

    // ── Typeface ──
    String tfKey = (custom ? sFontKey : "raw") + "#" + weight;
    if (!tfKey.equals(FONT_APPLIED.get(tv))) {
        Typeface original = FONT_ORIGINAL.get(tv);
        if (original == null) {
            original = tv.getTypeface();
            if (original == null) original = Typeface.DEFAULT;
            FONT_ORIGINAL.put(tv, original);
        }
        Typeface base = custom ? sFont : original;
        Typeface tf = (custom || weight != 400) ? Typeface.create(base, weight, false) : original;
        FONT_APPLIED.put(tv, tfKey);
        // setTypeface 会 requestLayout，放到下一帧做，别在 draw 里改布局
        tv.post(() -> {
            try {
                tv.setTypeface(tf);
            } catch (Throwable ignored) {
                // 单次设置失败就保持原样
            }
        });
    }

        // ── 字号 ──
        if (recordedOrig != null && recordedOrig > 0f) {
            String sizeKey = String.format(java.util.Locale.ROOT, "%.3f", effective);
            if (!sizeKey.equals(SIZE_APPLIED.get(tv))) {
                SIZE_APPLIED.put(tv, sizeKey);
                float target = recordedOrig * effective;
                tv.post(() -> {
                    try {
                        if (Math.abs(tv.getTextSize() - target) >= 0.5f) {
                            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, target);
                        }
                    } catch (Throwable ignored) {
                        // 设置失败保持原样
                    }
                });
            }
        }
    }

    private static void applyLineAnim(View view) {
        ViewParent parent = view.getParent();
        if (!(parent instanceof TextSwitcher)) return;
        TextSwitcher ts = (TextSwitcher) parent;

        String style = sLineAnim;
        int ms = sAnimMs;
        boolean appear = sAppear;
        String key = style + "#" + ms + "#" + appear;
        if (style.startsWith("custom:")) {
            // 自定义动画的参数会改：把整份 JSON 的指纹放进 key，改完能立刻重建
            key += "#" + sCustomAnims.toString().hashCode();
        }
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

    /**
     * 进出场动画统一用带过冲的缓动（OvershootInterpolator），和 App 里的弹簧手感一致；
     * 纯淡入也会叠一个很小的缩放，否则 alpha 看不出「弹」。
     */
    private static Animation buildAnim(boolean in, String style, int ms, boolean appear) {
        if (style != null && style.startsWith("custom:")) {
            Animation custom = buildCustomAnim(in, style);
            if (custom != null) return custom;
            style = "fade";
        }
        AnimationSet set = new AnimationSet(true);
        set.setDuration(ms);
        set.setFillAfter(false);
        set.setInterpolator(new OvershootInterpolator(in ? 1.8f : 1.4f));
        set.addAnimation(new AlphaAnimation(in ? 0f : 1f, in ? 1f : 0f));

        float d = 0.6f;
        if ("down".equals(style)) {
            set.addAnimation(in ? translate(0f, -d, 0f, 0f) : translate(0f, 0f, 0f, d));
        } else if ("left".equals(style)) {
            set.addAnimation(in ? translate(d, 0f, 0f, 0f) : translate(0f, 0f, -d, 0f));
        } else if ("right".equals(style)) {
            set.addAnimation(in ? translate(-d, 0f, 0f, 0f) : translate(0f, 0f, d, 0f));
        } else if (!"fade".equals(style) && !"zoom".equals(style)) {
            // up / slide / bounce：从下面滑上来
            set.addAnimation(in ? translate(0f, d, 0f, 0f) : translate(0f, 0f, 0f, -d));
        }

        float from = 0.94f;
        if ("bounce".equals(style)) from = 0.84f;
        else if ("zoom".equals(style)) from = 1.16f;
        else if (in && appear) from = 0.88f;
        if (in) {
            set.addAnimation(new ScaleAnimation(from, 1f, from, 1f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
        } else {
            float to = "zoom".equals(style) ? 0.84f : 1.05f;
            set.addAnimation(new ScaleAnimation(1f, to, 1f, to,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f));
        }
        return set;
    }

    /**
     * 自定义动画：从 custom_anims 里按 id 找参数，找不到就退回淡入。
     * custom:11,12,13 表示多条叠加，每层保留自己的时长和缓动。
     */
    private static Animation buildCustomAnim(boolean in, String style) {
        try {
            JSONArray array = sCustomAnims;
            if (array == null || array.length() == 0) return null;
            List<JSONObject> layers = new java.util.ArrayList<>();
            for (String part : style.substring("custom:".length()).split(",")) {
                int id;
                try {
                    id = Integer.parseInt(part.trim());
                } catch (Throwable ignored) {
                    continue;
                }
                for (int i = 0; i < array.length(); i++) {
                    JSONObject entry = array.optJSONObject(i);
                    if (entry == null || entry.optInt("id", -1) != id) continue;
                    layers.add(entry);
                    break;
                }
            }
            if (layers.isEmpty()) return null;
            if (layers.size() == 1) return buildCustom(in, layers.get(0));
            return new CompoundLineAnimation(in, layers);
        } catch (Throwable ignored) {
            // 解析不了就当没有
        }
        return null;
    }

    private static Animation buildCustom(boolean in, JSONObject entry) {
        int duration = Math.max(80, Math.min(1200, entry.optInt("ms", 260)));
        int delay = Math.max(0, Math.min(600, entry.optInt("delay", 0)));
        float pivotX = clamp((float) entry.optDouble("pivotX", 50.0) / 100f, 0f, 1f);
        float pivotY = clamp((float) entry.optDouble("pivotY", 50.0) / 100f, 0f, 1f);
        float dx = (float) entry.optDouble("dx", 0.0) / 100f;
        float dy = (float) entry.optDouble("dy", 0.0) / 100f;
        float scale = (float) entry.optDouble("scale", 94.0) / 100f;
        float alpha = (float) entry.optDouble("alpha", 0.0) / 100f;
        float rotation = (float) entry.optDouble("rotation", 0.0);
        String easing = entry.optString("easing", "bounce");

        AnimationSet set = new AnimationSet(true);
        set.setDuration(duration);
        set.setStartOffset(delay);
        set.setFillAfter(false);
        set.setInterpolator(easingInterpolator(entry, in));
        alpha = Math.max(0f, Math.min(1f, alpha));
        scale = Math.max(0.3f, Math.min(1.6f, scale));

        if (in) {
            set.addAnimation(new AlphaAnimation(alpha, 1f));
            set.addAnimation(translate(dx, dy, 0f, 0f));
            set.addAnimation(new ScaleAnimation(
                    scale, 1f, scale, 1f,
                    Animation.RELATIVE_TO_SELF, pivotX, Animation.RELATIVE_TO_SELF, pivotY));
            if (rotation != 0f) {
                set.addAnimation(new RotateAnimation(
                        rotation, 0f,
                        Animation.RELATIVE_TO_SELF, pivotX, Animation.RELATIVE_TO_SELF, pivotY));
            }
        } else {
            set.addAnimation(new AlphaAnimation(1f, Math.max(0f, alpha * 0.4f)));
            set.addAnimation(translate(0f, 0f, -dx * 0.5f, -dy * 0.5f));
            set.addAnimation(new ScaleAnimation(
                    1f, 1.02f, 1f, 1.02f,
                    Animation.RELATIVE_TO_SELF, pivotX, Animation.RELATIVE_TO_SELF, pivotY));
            if (rotation != 0f) {
                set.addAnimation(new RotateAnimation(
                        0f, -rotation * 0.5f,
                        Animation.RELATIVE_TO_SELF, pivotX, Animation.RELATIVE_TO_SELF, pivotY));
            }
        }
        return set;
    }

    /**
     * 多条自定义动画叠加：每层有自己的时长和缓动，总时长取最长的那层。
     * 位移相加、旋转相加、缩放相乘、透明度相乘；透明度不能交给 AlphaAnimation（多份会互相覆盖），
     * 所以整体直接写进 Transformation。
     */
    private static final class CompoundLineAnimation extends Animation {
        private final boolean in;
        private final int[] ms;
        private final float[] dx;
        private final float[] dy;
        private final float[] scale;
        private final float[] alpha;
        private final float[] rotation;
        private final float[] pivotX;
        private final float[] pivotY;
        private final Interpolator[] easing;
        private final int[] delay;
        private final int startOffset;
        private int width;
        private int height;

        CompoundLineAnimation(boolean in, List<JSONObject> layers) {
            this.in = in;
            int n = layers.size();
            ms = new int[n];
            dx = new float[n];
            dy = new float[n];
            scale = new float[n];
            alpha = new float[n];
            rotation = new float[n];
            pivotX = new float[n];
            pivotY = new float[n];
            easing = new Interpolator[n];
            delay = new int[n];
            int total = 1;
            int minDelay = Integer.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                JSONObject e = layers.get(i);
                ms[i] = Math.max(80, Math.min(1200, e.optInt("ms", 260)));
                delay[i] = Math.max(0, Math.min(600, e.optInt("delay", 0)));
                dx[i] = (float) e.optDouble("dx", 0.0) / 100f;
                dy[i] = (float) e.optDouble("dy", 0.0) / 100f;
                scale[i] = clamp((float) e.optDouble("scale", 94.0) / 100f, 0.3f, 1.6f);
                alpha[i] = clamp((float) e.optDouble("alpha", 0.0) / 100f, 0f, 1f);
                rotation[i] = (float) e.optDouble("rotation", 0.0);
                pivotX[i] = clamp((float) e.optDouble("pivotX", 50.0) / 100f, 0f, 1f);
                pivotY[i] = clamp((float) e.optDouble("pivotY", 50.0) / 100f, 0f, 1f);
                easing[i] = easingInterpolator(e, in);
                minDelay = Math.min(minDelay, delay[i]);
                total = Math.max(total, delay[i] + ms[i]);
            }
            startOffset = minDelay == Integer.MAX_VALUE ? 0 : minDelay;
            setDuration(total);
            setStartOffset(startOffset);
            setFillAfter(false);
            setInterpolator(new LinearInterpolator());
        }

        @Override
        public void initialize(int width, int height, int parentWidth, int parentHeight) {
            super.initialize(width, height, parentWidth, parentHeight);
            this.width = width;
            this.height = height;
        }

        @Override
        protected void applyTransformation(float t, Transformation trans) {
            try {
                int w = width;
                int h = height;
                if (w <= 0 || h <= 0) {
                    trans.setAlpha(in ? 1f : 0f);
                    return;
                }
                Matrix m = trans.getMatrix();
                m.reset();
                float total = getDuration();
                float elapsed = total <= 0f ? 0f : t * total;
                float a = 1f;
                for (int i = 0; i < ms.length; i++) {
                    // 每层等自己的 delay 再开始，时长各自算；动画整体从最早的一层开始
                    float local = elapsed - (delay[i] - startOffset);
                    float p = local <= 0f ? 0f : Math.min(1f, local / ms[i]);
                    float e = easing[i].getInterpolation(p);
                    float tx;
                    float ty;
                    float sc;
                    float al;
                    float rot;
                    if (in) {
                        tx = dx[i] * (1f - e);
                        ty = dy[i] * (1f - e);
                        sc = scale[i] + (1f - scale[i]) * e;
                        al = alpha[i] + (1f - alpha[i]) * e;
                        rot = rotation[i] * (1f - e);
                    } else {
                        // 退场：往反方向收，透明度压到 40% 以下，和单条退出动画一致
                        tx = -dx[i] * 0.5f * e;
                        ty = -dy[i] * 0.5f * e;
                        sc = 1f + 0.02f * e;
                        al = 1f - (1f - Math.max(0f, alpha[i] * 0.4f)) * e;
                        rot = -rotation[i] * 0.5f * e;
                    }
                    float px = pivotX[i] * w;
                    float py = pivotY[i] * h;
                    // 每层自己组一个矩阵再拼起来：先绕轴心缩放 / 旋转，最后平移，
                    // 这样平移不会被缩放放大，叠多层的位移才是各层相加
                    Matrix lm = new Matrix();
                    lm.setScale(sc, sc, px, py);
                    if (rot != 0f) lm.postRotate(rot, px, py);
                    lm.postTranslate(tx * w, ty * h);
                    m.postConcat(lm);
                    a *= al;
                }
                trans.setAlpha(Math.max(0f, Math.min(1f, a)));
            } catch (Throwable ignored) {
                // 动画里出事别把 SystemUI 带下去
            }
        }
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    /**
     * 缓动函数：默认（bounce）是带过冲的回弹，和 App 里的弹簧手感一致。
     * 支持 linear / decel(ease-out) / ease-in / ease-in-out / sine / elastic / back / circular / overshoot。
     */
    private static Interpolator easingInterpolator(String easing, boolean in) {
        return easingInterpolator(easing, in, null);
    }

    /**
     * 按一条动画的 JSON 取缓动：
     *  - easing = expr：编译 exprs 里的表达式，按 exprMode（avg / add / mul）合成
     *  - easing = bezier：用 bezier 控制点
     *  - 其它：预设缓动
     */
    private static Interpolator easingInterpolator(JSONObject entry, boolean in) {
        String easing = entry.optString("easing", "bounce");
        if ("expr".equals(easing)) {
            JSONArray arr = entry.optJSONArray("exprs");
            java.util.List<Expr.Fn> fns = new java.util.ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length() && fns.size() < 8; i++) {
                    Expr.Fn fn = Expr.compile(arr.optString(i, ""));
                    if (fn != null) fns.add(fn);
                }
            }
            if (fns.isEmpty()) {
                return new OvershootInterpolator(in ? 1.8f : 1.4f);
            }
            String mode = entry.optString("exprMode", "avg");
            final boolean sum = "add".equals(mode);
            final boolean mul = "mul".equals(mode);
            return t -> {
                double v;
                if (sum) {
                    v = 0;
                    for (Expr.Fn f : fns) v += f.eval(t);
                } else if (mul) {
                    v = 1;
                    for (Expr.Fn f : fns) v *= f.eval(t);
                } else {
                    v = 0;
                    for (Expr.Fn f : fns) v += f.eval(t);
                    v /= fns.size();
                }
                if (Double.isNaN(v) || Double.isInfinite(v)) return t;
                return (float) v;
            };
        }
        return easingInterpolator(easing, in, entry.optJSONArray("bezier"));
    }

    /**
     * 缓动函数：默认（bounce）是带过冲的回弹，和 App 里的弹簧手感一致。
     * easing = bezier 时用配置里的四个控制点 [x1,y1,x2,y2]（x 必须在 0..1，y 可以过冲）。
     */
    private static Interpolator easingInterpolator(String easing, boolean in, JSONArray bezier) {
        if (easing == null) easing = "bounce";
        if ("bezier".equals(easing) && bezier != null && bezier.length() >= 4) {
            try {
                float x1 = clamp((float) bezier.optDouble(0), 0f, 1f);
                float y1 = (float) bezier.optDouble(1);
                float x2 = clamp((float) bezier.optDouble(2), 0f, 1f);
                float y2 = (float) bezier.optDouble(3);
                return new PathInterpolator(x1, y1, x2, y2);
            } catch (Throwable ignored) {
                // 控制点坏了就退回回弹
            }
        }
        switch (easing) {
            case "linear":
                return new LinearInterpolator();
            case "decel":
            case "ease-out":
            case "easeout":
                return new DecelerateInterpolator();
            case "ease-in":
            case "easein":
                return new AccelerateInterpolator();
            case "ease-in-out":
            case "easeinout":
                return new AccelerateDecelerateInterpolator();
            case "sine":
                return t -> (float) (1.0 - Math.cos(t * Math.PI / 2.0));
            case "elastic":
                return t -> (float) (Math.pow(2.0, -10.0 * t)
                        * Math.sin((t - 0.075) * (2.0 * Math.PI) / 0.3) + 1.0);
            case "back":
                return t -> {
                    float c1 = 1.70158f;
                    float u = t - 1f;
                    return 1f + (c1 + 1f) * u * u * u + c1 * u * u;
                };
            case "circular":
            case "circ":
                return t -> (float) Math.sqrt(1.0 - (1.0 - t) * (1.0 - t));
            case "overshoot":
                return new OvershootInterpolator(1.2f);
            default:
                return new OvershootInterpolator(in ? 1.8f : 1.4f);
        }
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
            if (isSubtitleView(view)) {
                drawSubtitleColor(canvas, view);
                return;
            }
            String mode = sHighlight;
            if ("off".equals(mode) || !(view instanceof TextView)) return;
            TextView tv = (TextView) view;
            int width = tv.getWidth();
            int height = tv.getHeight();
            if (width <= 0 || height <= 0) return;

            boolean rtl = readBool(sRtl, view);
            Object wordsRaw = resolve(view.getClass()) ? read(sWords, view) : null;
            boolean hasWords = wordsRaw instanceof List && !((List<?>) wordsRaw).isEmpty();
            boolean scriptNeedsWidths = "custom".equals(mode) && sChScript && sChScriptPlan != null;

            float used = 0f;
            int count = 0;
            java.util.List<Float> widths = null;
            if (hasWords) {
                long pos = readLong(sWordPos, view);
                if (pos > 0) {
                    Paint paint = tv.getPaint();
                    if (scriptNeedsWidths) widths = new java.util.ArrayList<>();
                    for (Object word : (List<?>) wordsRaw) {
                        String text = wordText(word);
                        if (text == null || text.isEmpty()) return;
                        if (wordBegin(word) > pos) break;
                        float w = paint.measureText(text);
                        used += w;
                        if (scriptNeedsWidths) widths.add(w);
                        count++;
                    }
                }
            }

            if (count == 0) {
                // 非逐字：整句渐变
                if ("custom".equals(mode)) {
                    tintCustom(canvas, 0f, width, height,
                            Math.round(255f * sChAlpha / 100f));
                } else {
                    tint(canvas, 0f, width, height, 255);
                }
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
            if ("custom".equals(mode)) {
                // 自定义：颜色 / 不透明度 / 弹动幅度都由用户配置，弹动曲线可以是预设、贝塞尔或表达式
                int base = Math.round(255f * sChAlpha / 100f);
                float dip = sChPulse / 100f;
                long dt = now - state[1];
                float t = 0f;
                boolean pulsing = dip > 0f && dt >= 0 && dt < 240L;
                if (pulsing) t = 1f - dt / 240f;

                // 脚本模式：按词求值，alpha / 颜色混合都可以逐词不同
                if (sChScript && sChScriptPlan != null && count > 0
                        && widths != null && widths.size() == count) {
                    boolean dark = (view.getResources().getConfiguration().uiMode
                            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                    float[] cover = CoverMonet.constants(dark);
                    float x = 0f;
                    for (int i = 0; i < count; i++) {
                        float w = widths.get(i);
                        float p = used > 0f ? x / used : 0f;
                        Script.Output o = sChScriptPlan.run(t, i, count, p, cover);
                        int c1;
                        int c2;
                        if (o.hasColor) {
                            c1 = shade(rgb(o.r, o.g, o.b), o.hue, o.light);
                            c2 = c1;
                        } else {
                            c1 = shade(blend(sChColors[0], sChColors[1], o.mix), o.hue, o.light);
                            c2 = shade(blend(sChColors[0], sChColors[1],
                                    Math.min(1f, o.mix + 0.35f)), o.hue, o.light);
                        }
                        int alpha = Math.round(base * o.alpha);
                        if (alpha > 0 && w > 0f) {
                            float left = rtl ? width - x - w : x;
                            tintRange(canvas, left, left + w, height, alpha, c1, c2, sChGradient);
                        }
                        x += w;
                    }
                    if (pulsing && view.isAttachedToWindow()) view.postInvalidateDelayed(24L);
                    return;
                }

                int alpha = base;
                if (pulsing) {
                    float eased = sChEasing == null ? t : sChEasing.getInterpolation(t);
                    alpha = Math.round(base * (1f - dip * (1f - eased)));
                    if (view.isAttachedToWindow()) view.postInvalidateDelayed(24L);
                }
                if (alpha <= 0) return;
                if (rtl) {
                    tintCustom(canvas, width - used, width, height, alpha);
                } else {
                    tintCustom(canvas, 0f, used, height, alpha);
                }
                return;
            }

            int alpha = 255;
            if ("pulse".equals(mode)) {
                long dt = now - state[1];
                if (dt >= 0 && dt < 240L) {
                    float t = 1f - dt / 240f;
                    // 弹动幅度可调：dip 越大，已唱部分的明暗起伏越明显
                    float dip = sPulsePercent / 100f;
                    alpha = (int) (255f * (1f - dip * (1f - t * t)));
                    // 只给还挂在窗口上的 View 排重绘：回收后的 View 再画会踩到 ROM 的空数据
                    if (view.isAttachedToWindow()) view.postInvalidateDelayed(24L);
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

    private static Script.Output translationOutput(View view) {
        if (!sChScript || sChScriptPlan == null || !sChScriptPlan.hasTranslationOutputs()) {
            return null;
        }
        boolean dark = (view.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return sChScriptPlan.run(0.0, 0, 1, 0.0, CoverMonet.constants(dark));
    }

    private static boolean translationActive(Script.Output out) {
        return sTrCustom || (out != null && (out.hasTranslationColor
                || out.hasTranslationAlpha || out.hasTranslationHue || out.hasTranslationLight));
    }

    private static boolean isCustomLyricView(View view) {
        for (Class<?> c = view == null ? null : view.getClass(); c != null; c = c.getSuperclass()) {
            if (c.getName().endsWith("LyricTextView")) return true;
        }
        return false;
    }

    private static boolean isSubtitleView(View view) {
        return view != null && SUBTITLE_VIEWS.containsKey(view);
    }

    /**
     * 给翻译副标题上色；脚本的 translation_* 输出独立于主歌词高亮，
     * 整行取 i=0 的那次求值。没有输出时恢复原始颜色。
     */
    public static void styleSubtitleText(View view) {
    if (!(view instanceof TextView)) return;
    TextView tv = (TextView) view;
        try {
            SUBTITLE_VIEWS.put(tv, Boolean.TRUE);
            ensureFresh();
            // 字体 / 字重 / 字号（副标题走 translation_scale）
            applyFont(tv);
            Script.Output out = translationOutput(tv);
            boolean active = translationActive(out);
            // 自绘 LyricTextView 的副标题由 onDraw 里的 SRC_ATOP 染色，
            // setTextColor 对这种 View 不生效，还会把透明度叠两次。
            if (isCustomLyricView(tv)) return;
            Integer original = SUBTITLE_ORIGINAL.get(tv);
            if (!active) {
                if (original != null) {
                    tv.setTextColor(original);
                    SUBTITLE_ORIGINAL.remove(tv);
                }
                return;
            }
            if (original == null) {
                original = tv.getCurrentTextColor();
                SUBTITLE_ORIGINAL.put(tv, original);
            }
            int base = original;
            if (out != null && out.hasTranslationColor) {
                base = rgb(out.translationR, out.translationG, out.translationB);
            } else if (sTrCustom) {
                base = sTrColor;
            }
            if (out != null && (out.hasTranslationHue || out.hasTranslationLight)) {
                float hue = out.hasTranslationHue ? out.translationHue : 0f;
                float light = out.hasTranslationLight ? out.translationLight : 1f;
                base = shade(base, hue, light);
            }
            float alpha = (original >>> 24) / 255f;
            if (out != null && out.hasTranslationAlpha) alpha = out.translationAlpha;
            else if (sTrCustom) alpha = sTrAlpha / 100f;
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
            tv.setTextColor((a << 24) | (base & 0xFFFFFF));
        } catch (Throwable ignored) {
            // 翻译着色失败不影响状态栏歌词
        }
    }

    /** 自绘翻译副标题的整行脚本颜色。 */
    private static void drawSubtitleColor(Canvas canvas, View view) {
        if (!(view instanceof TextView)) return;
        Script.Output out = translationOutput(view);
        if (!translationActive(out)) return;
        TextView tv = (TextView) view;
        int original = tv.getCurrentTextColor();
        int color = original;
        if (out != null && out.hasTranslationColor) {
            color = rgb(out.translationR, out.translationG, out.translationB);
        } else if (sTrCustom) {
            color = sTrColor;
        }
        if (out != null && (out.hasTranslationHue || out.hasTranslationLight)) {
            float hue = out.hasTranslationHue ? out.translationHue : 0f;
            float light = out.hasTranslationLight ? out.translationLight : 1f;
            color = shade(color, hue, light);
        }
        float alpha = (original >>> 24) / 255f;
        if (out != null && out.hasTranslationAlpha) alpha = out.translationAlpha;
        else if (sTrCustom) alpha = sTrAlpha / 100f;
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0 || a <= 0) return;
        tintRange(canvas, 0f, w, h, a, color, color, false);
    }

    /**
     * 未高亮部分的颜色：整行先铺一层（SRC_ATOP 只改已经画出来的字），
     * 之后逐字高亮再盖住已唱部分，于是没唱到的字就是这里的颜色。
     */
    public static void drawBaseText(Canvas canvas, View view) {
        if (isSubtitleView(view)) return;
        String mode = sBgMode;
        int bgAlphaPercent = sBgAlpha;
        int bgColor1 = sBgColors[0];
        int bgColor2 = sBgColors[1];
        int bgRadius = sBgRadius;
        // 背景配置是整行的；脚本按词执行，这里固定取 i=0 那次求值。
        if (sChScript && sChScriptPlan != null && sChScriptPlan.hasBackgroundOutputs()) {
            try {
                boolean dark = (view.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                Object wordsRaw = resolve(view.getClass()) ? read(sWords, view) : null;
                int n = wordsRaw instanceof List ? ((List<?>) wordsRaw).size() : 0;
                Script.Output bg = sChScriptPlan.run(0.0, 0, n, 0.0, CoverMonet.constants(dark));
                if (!Double.isNaN(bg.bgMode)) {
                    mode = bg.bgMode >= 2 ? "gradient" : bg.bgMode >= 1 ? "solid" : "off";
                }
                if (!Double.isNaN(bg.bgColor1)) bgColor1 = 0xFF000000 | ((int) bg.bgColor1 & 0xFFFFFF);
                if (!Double.isNaN(bg.bgColor2)) bgColor2 = 0xFF000000 | ((int) bg.bgColor2 & 0xFFFFFF);
                if (!Double.isNaN(bg.bgAlpha)) bgAlphaPercent = (int) Math.round(bg.bgAlpha);
                if (!Double.isNaN(bg.bgRadius)) bgRadius = (int) Math.round(bg.bgRadius);
            } catch (Throwable ignored) {
                // 脚本背景失败就退回配置值
            }
        }
        if (mode == null || "off".equals(mode)) return;
        int alpha = (int) (255f * bgAlphaPercent / 100f);
        if (alpha <= 0) return;
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0) return;
        Paint paint = BASE_PAINT;
        paint.reset();
        paint.setAntiAlias(true);
        paint.setAlpha(alpha);
        paint.setXfermode(SRC_ATOP);
        if ("gradient".equals(mode)) {
            int c1 = bgColor1;
            int c2 = bgColor2;
            if (sBaseShader == null || sBaseWidth != w || sBaseC1 != c1 || sBaseC2 != c2) {
                sBaseShader = new LinearGradient(0f, 0f, w, 0f, c1, c2, Shader.TileMode.CLAMP);
                sBaseWidth = w;
                sBaseC1 = c1;
                sBaseC2 = c2;
            }
            paint.setShader(sBaseShader);
        } else {
            paint.setColor(bgColor1);
            paint.setAlpha(alpha);
        }
        try {
            canvas.drawRect(0f, 0f, w, h, paint);
        } catch (Throwable ignored) {
            // 染色失败就保持 ROM 原样
        } finally {
            paint.setShader(null);
            paint.setXfermode(null);
        }
    }

    /** "#RRGGBB" / "#AARRGGBB" → ARGB；解析失败用兜底色 */
    private static int parseColor(String hex, int fallback) {
        try {
            return android.graphics.Color.parseColor(hex.trim());
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** SRC_ATOP 只改已经画出来的字，水平渐变；调用方负责 clip 之前的坐标系 */
    private static void tint(Canvas canvas, float left, float right, int height, int alpha) {
        if (right - left < 1f) return;
        int c1 = sGradient[0];
        int c2 = sGradient[1];
        OVERLAY.reset();
        OVERLAY.setXfermode(SRC_ATOP);
        if (sTintShader == null || sTintLeft != left || sTintRight != right
                || sTintC1 != c1 || sTintC2 != c2) {
            sTintShader = new LinearGradient(left, 0f, right, 0f, c1, c2, Shader.TileMode.CLAMP);
            sTintLeft = left;
            sTintRight = right;
            sTintC1 = c1;
            sTintC2 = c2;
        }
        OVERLAY.setShader(sTintShader);
        OVERLAY.setAlpha(alpha);
        canvas.save();
        try {
            canvas.clipRect(left, 0f, right, height);
            canvas.drawRect(left, 0f, right, height, OVERLAY);
        } finally {
            canvas.restore();
        }
    }

    /**
     * 脚本求值：表达式的 i / n 先替换成当前词序号和总词数，结果缓存在 SCRIPT_FNS。
     * 只走 core/Expr 的数学表达式解析，不执行任意代码；解析失败返回 0。
     */
    private static float scriptValue(String expr, int i, int n, float t) {
        if (expr == null || expr.isEmpty()) return 0f;
        String key = expr + '|' + i + '|' + n;
        Expr.Fn fn = SCRIPT_FNS.get(key);
        if (fn == null) {
            try {
                String src = expr
                        .replaceAll("(?<![A-Za-z0-9_])i(?![A-Za-z0-9_])", Integer.toString(i))
                        .replaceAll("(?<![A-Za-z0-9_])n(?![A-Za-z0-9_])", Integer.toString(n));
                fn = Expr.compile(src);
            } catch (Throwable ignored) {
                fn = null;
            }
            if (fn == null) return 0f;
            if (SCRIPT_FNS.size() > 512) SCRIPT_FNS.clear();
            SCRIPT_FNS.put(key, fn);
        }
        double v = fn.eval(t);
        if (Double.isNaN(v) || Double.isInfinite(v)) return 0f;
        return (float) v;
    }

    /** 色相旋转 + 明度倍数（脚本的 hue / light 输出） */
    private static int shade(int color, float hue, float light) {
        if (Math.abs(hue) < 0.01f && Math.abs(light - 1f) < 0.01f) return color;
        try {
            float[] hsv = HSV.get();
            android.graphics.Color.colorToHSV(color, hsv);
            hsv[0] = (hsv[0] + hue + 360f) % 360f;
            hsv[2] = Math.max(0f, Math.min(1f, hsv[2] * light));
            return android.graphics.Color.HSVToColor(0xFF, hsv);
        } catch (Throwable t) {
            return color;
        }
    }

    /** 0~1 的 RGB 通道转成 ARGB（脚本直接指定颜色用）。 */
    private static int rgb(float r, float g, float b) {
        int rr = Math.round(Math.max(0f, Math.min(1f, r)) * 255f);
        int gg = Math.round(Math.max(0f, Math.min(1f, g)) * 255f);
        int bb = Math.round(Math.max(0f, Math.min(1f, b)) * 255f);
        return 0xFF000000 | (rr << 16) | (gg << 8) | bb;
    }

    /** 两色线性混合（脚本的颜色混合用） */
    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** 指定区间 / 颜色的染色（脚本按词上色用） */
    private static void tintRange(Canvas canvas, float left, float right, int height, int alpha,
                                  int c1, int c2, boolean gradient) {
        if (right - left < 1f || alpha <= 0) return;
        OVERLAY.reset();
        OVERLAY.setXfermode(SRC_ATOP);
        if (gradient && c1 != c2) {
            if (sRangeShader == null || sRangeLeft != left || sRangeRight != right
                    || sRangeC1 != c1 || sRangeC2 != c2) {
                sRangeShader = new LinearGradient(left, 0f, right, 0f, c1, c2, Shader.TileMode.CLAMP);
                sRangeLeft = left;
                sRangeRight = right;
                sRangeC1 = c1;
                sRangeC2 = c2;
            }
            OVERLAY.setShader(sRangeShader);
        } else {
            OVERLAY.setColor(c1);
        }
        OVERLAY.setAlpha(alpha);
        canvas.save();
        try {
            canvas.clipRect(left, 0f, right, height);
            canvas.drawRect(left, 0f, right, height, OVERLAY);
        } finally {
            canvas.restore();
        }
    }

    /** 自定义高亮的染色：单色或水平渐变，只改已经画出来的字 */
    private static void tintCustom(Canvas canvas, float left, float right, int height, int alpha) {
        if (right - left < 1f || alpha <= 0) return;
        OVERLAY.reset();
        OVERLAY.setXfermode(SRC_ATOP);
        if (sChGradient) {
            int c1 = sChColors[0];
            int c2 = sChColors[1];
            if (sCustomShader == null || sCustomLeft != left || sCustomRight != right
                    || sCustomC1 != c1 || sCustomC2 != c2) {
                sCustomShader = new LinearGradient(left, 0f, right, 0f, c1, c2, Shader.TileMode.CLAMP);
                sCustomLeft = left;
                sCustomRight = right;
                sCustomC1 = c1;
                sCustomC2 = c2;
            }
            OVERLAY.setShader(sCustomShader);
        } else {
            OVERLAY.setColor(sChColors[0]);
        }
        OVERLAY.setAlpha(alpha);
        canvas.save();
        try {
            canvas.clipRect(left, 0f, right, height);
            canvas.drawRect(left, 0f, right, height, OVERLAY);
        } finally {
            canvas.restore();
        }
    }

    private static boolean resolve(Class<?> type) {
        if (sFieldsResolved) return sWords != null;
        synchronized (LyricStyle.class) {
            if (sFieldsResolved) return sWords != null;
            sFieldsResolved = true;
            sWords = find(type, "mWordTiming");
            sWordPos = find(type, "mWordPositionMs");
            sRtl = find(type, "mTextRtl");
            return sWords != null;
        }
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
