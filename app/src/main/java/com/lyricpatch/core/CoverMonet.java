package com.lyricpatch.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import dev.sasikanth.material.color.utilities.dynamiccolor.MaterialDynamicColors;
import dev.sasikanth.material.color.utilities.hct.Hct;
import dev.sasikanth.material.color.utilities.scheme.SchemeTonalSpot;

/**
 * 当前歌曲封面的莫奈取色。
 *
 * 主色 / 辅色 / 三色按 Material You 的 tonalSpot 方案生成，脚本里同时拿到
 * RGB（0~1）、色相（0~360）和明度（0~1）。没有专辑封面时退回播放器应用图标，
 * 再拿不到就用默认种子色，脚本常量始终有值。
 *
 * 这里只在换歌时后台计算一次；App 的脚本预览通过 ConfigProvider 的 report
 * 通道拿到同一个种子色，保证状态栏和预览使用同一套颜色。
 */
public final class CoverMonet {

    public static final int DEFAULT_SEED = 0xFF88B028;
    private static final int SAMPLE_SIZE = 64;

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "LyricPatch-monet");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile String sKey = "";
    private static volatile int sSeed = DEFAULT_SEED;
    private static volatile float[] sLight = compute(DEFAULT_SEED, false);
    private static volatile float[] sDark = compute(DEFAULT_SEED, true);

    private CoverMonet() {
    }

    public static int seed() {
        return sSeed;
    }

    /** 按当前深浅色返回 15 个常量：主/辅/三色各自 RGB、色相、明度。 */
    public static float[] constants(boolean dark) {
        return dark ? sDark : sLight;
    }

    /** App 预览只拿到种子色，使用同一套算法重新生成常量。 */
    public static float[] constantsFor(int seed, boolean dark) {
        int safe = seed == 0 ? DEFAULT_SEED : seed;
        return compute(safe, dark);
    }

    /**
     * 从当前媒体控制器读取歌曲信息；换歌才重新计算。
     * 由 SystemUI 的 setTextForAllHolders hook 调用，主线程开销只有字段读取。
     */
    public static void updateIfNeeded(Context context, Object controllerObject) {
        if (context == null || !(controllerObject instanceof MediaController)) return;
        MediaController controller = (MediaController) controllerObject;
        MediaMetadata metadata = null;
        try {
            metadata = controller.getMetadata();
        } catch (Throwable ignored) {
            // 拿不到元数据时下面会退回应用图标
        }
        String packageName = "";
        try {
            packageName = controller.getPackageName();
        } catch (Throwable ignored) {
            // 极少见，保留空包名
        }

        String title = metadata == null ? "" : nz(metadata.getString(MediaMetadata.METADATA_KEY_TITLE));
        String artist = metadata == null ? "" : nz(metadata.getString(MediaMetadata.METADATA_KEY_ARTIST));
        String album = metadata == null ? "" : nz(metadata.getString(MediaMetadata.METADATA_KEY_ALBUM));
        long duration = 0L;
        try {
            if (metadata != null && metadata.containsKey(MediaMetadata.METADATA_KEY_DURATION)) {
                duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);
            }
        } catch (Throwable ignored) {
            // 忽略
        }

        String key = packageName + '\0' + title + '\0' + artist + '\0' + album + '\0' + duration;
        if (key.equals(sKey)) return;
        sKey = key;

        final MediaMetadata finalMetadata = metadata;
        final String finalPackage = packageName;
        final Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        try {
            WORK.execute(() -> updateFrom(appContext, finalMetadata, finalPackage, key));
        } catch (Throwable ignored) {
            // 计算线程启动失败时保持旧颜色
        }
    }

    private static void updateFrom(Context context, MediaMetadata metadata, String packageName,
                                   String key) {
        int seed = 0;
        Bitmap artwork = null;
        if (metadata != null) {
            try {
                artwork = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (artwork == null) {
                    artwork = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
                }
                if (artwork == null) {
                    artwork = metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                }
            } catch (Throwable ignored) {
                // 封面解析失败时退回应用图标
            }
        }
        if (artwork != null) {
            seed = extractSeed(artwork);
        }
        if (seed == 0 && !packageName.isEmpty()) {
            Bitmap icon = null;
            try {
                Drawable drawable = context.getPackageManager().getApplicationIcon(packageName);
                icon = drawableBitmap(drawable, SAMPLE_SIZE);
                if (icon != null) seed = extractSeed(icon);
            } catch (Throwable ignored) {
                // 播放器图标也拿不到，使用默认种子
            } finally {
                if (icon != null) icon.recycle();
            }
        }
        if (seed == 0) seed = DEFAULT_SEED;
        if (!key.equals(sKey)) return;

        sSeed = seed;
        sLight = compute(seed, false);
        sDark = compute(seed, true);
    }

    private static float[] compute(int seed, boolean dark) {
        try {
            Hct source = Hct.Companion.fromInt(seed);
            SchemeTonalSpot scheme = new SchemeTonalSpot(source, dark, 0.0);
            MaterialDynamicColors material = new MaterialDynamicColors();
            int[] colors = {
                    material.primary().getArgb(scheme),
                    material.secondary().getArgb(scheme),
                    material.tertiary().getArgb(scheme),
            };
            float[] out = new float[15];
            for (int i = 0; i < colors.length; i++) {
                int color = colors[i];
                int base = i * 5;
                out[base] = ((color >> 16) & 0xFF) / 255f;
                out[base + 1] = ((color >> 8) & 0xFF) / 255f;
                out[base + 2] = (color & 0xFF) / 255f;
                Hct hct = Hct.Companion.fromInt(color);
                out[base + 3] = (float) hct.getHue();
                out[base + 4] = (float) (hct.getTone() / 100.0);
            }
            return out;
        } catch (Throwable t) {
            return fallback(seed, dark);
        }
    }

    private static float[] fallback(int seed, boolean dark) {
        float[] out = new float[15];
        float hue = 0f;
        try {
            float[] hsv = new float[3];
            Color.colorToHSV(seed | 0xFF000000, hsv);
            hue = hsv[0];
        } catch (Throwable ignored) {
            // 保持 0
        }
        float light = dark ? 0.8f : 0.4f;
        for (int i = 0; i < 3; i++) {
            int base = i * 5;
            out[base] = 0.5f;
            out[base + 1] = 0.5f;
            out[base + 2] = 0.5f;
            out[base + 3] = hue;
            out[base + 4] = light;
        }
        return out;
    }

    /**
     * 简化版主色种子：把封面缩到 64px 以内，取高饱和色相里权重最高的一簇，
     * 避免拿到大片黑/白背景。没有彩色像素时再用平均色兜底。
     */
    private static int extractSeed(Bitmap source) {
        if (source == null) return 0;
        Bitmap sample = source;
        boolean scaled = false;
        try {
            int width = source.getWidth();
            int height = source.getHeight();
            if (width <= 0 || height <= 0) return 0;
            if (width > SAMPLE_SIZE || height > SAMPLE_SIZE) {
                float scale = Math.min((float) SAMPLE_SIZE / width, (float) SAMPLE_SIZE / height);
                int w = Math.max(1, Math.round(width * scale));
                int h = Math.max(1, Math.round(height * scale));
                sample = Bitmap.createScaledBitmap(source, w, h, true);
                scaled = sample != source;
            }
            width = sample.getWidth();
            height = sample.getHeight();
            int[] pixels = new int[width * height];
            sample.getPixels(pixels, 0, width, 0, 0, width, height);

            float[] hsv = new float[3];
            float[] weights = new float[12];
            double[] sumR = new double[12];
            double[] sumG = new double[12];
            double[] sumB = new double[12];
            double allR = 0;
            double allG = 0;
            double allB = 0;
            int opaque = 0;
            double bestSat = 0;
            int bestSatColor = 0;
            for (int pixel : pixels) {
                if (((pixel >>> 24) & 0xFF) < 128) continue;
                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;
                allR += r;
                allG += g;
                allB += b;
                opaque++;
                Color.RGBToHSV(r, g, b, hsv);
                if (hsv[1] > bestSat) {
                    bestSat = hsv[1];
                    bestSatColor = pixel;
                }
                if (hsv[1] < 0.15f || hsv[2] < 0.12f || hsv[2] > 0.95f) continue;
                int bin = Math.min(11, (int) (hsv[0] / 30f));
                float weight = hsv[1] * (0.25f + 0.75f * hsv[2]);
                weights[bin] += weight;
                sumR[bin] += r * weight;
                sumG[bin] += g * weight;
                sumB[bin] += b * weight;
            }
            int best = -1;
            for (int i = 0; i < weights.length; i++) {
                if (weights[i] > 0f && (best < 0 || weights[i] > weights[best])) best = i;
            }
            if (best >= 0) {
                float weight = weights[best];
                int r = (int) Math.round(sumR[best] / weight);
                int g = (int) Math.round(sumG[best] / weight);
                int b = (int) Math.round(sumB[best] / weight);
                return 0xFF000000 | (r << 16) | (g << 8) | b;
            }
            if (bestSat > 0.02) {
                return 0xFF000000 | (bestSatColor & 0xFFFFFF);
            }
            if (opaque > 0) {
                int r = (int) Math.round(allR / opaque);
                int g = (int) Math.round(allG / opaque);
                int b = (int) Math.round(allB / opaque);
                return 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        } catch (Throwable ignored) {
            return 0;
        } finally {
            if (scaled) sample.recycle();
        }
        return 0;
    }

    private static Bitmap drawableBitmap(Drawable drawable, int size) {
        if (drawable == null) return null;
        try {
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
            return bitmap;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}
