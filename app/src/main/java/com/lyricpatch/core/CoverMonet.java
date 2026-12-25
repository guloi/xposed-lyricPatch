package com.lyricpatch.core;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.net.Uri;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.materialkolor.dynamiccolor.ColorSpec;
import com.materialkolor.dynamiccolor.DynamicScheme;
import com.materialkolor.dynamiccolor.MaterialDynamicColors;
import com.materialkolor.hct.Hct;
import com.materialkolor.scheme.SchemeTonalSpot;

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
    private static volatile String sArtSource = "none";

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

        String artUri = "";
        if (metadata != null) {
            artUri = nz(metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI))
                    + '\0' + nz(metadata.getString(MediaMetadata.METADATA_KEY_ART_URI));
        }
        String key = packageName + '\0' + title + '\0' + artist + '\0' + album + '\0' + duration
                + '\0' + artUri;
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

    /**
     * 尽量拿播放器实际显示的封面：MediaMetadata 的位图/URI、MediaDescription 图标，
     * 再到播放器通知的大图。很多播放器只在通知/URI 里放封面，MediaMetadata 的
     * ALBUM_ART 位图为空，直接退回应用图标就会把封面取成播放器图标的颜色。
     */
    private static Bitmap artwork(Context context, MediaMetadata metadata, String packageName) {
        sArtSource = "none";
        if (metadata != null) {
            try {
                Bitmap b = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (b == null) b = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (b != null) {
                    sArtSource = "metadata-bitmap";
                    return b;
                }
            } catch (Throwable ignored) {
                // 继续尝试 URI
            }
            try {
                Bitmap b = fromUri(context, metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI));
                if (b == null) b = fromUri(context, metadata.getString(MediaMetadata.METADATA_KEY_ART_URI));
                if (b != null) {
                    sArtSource = "metadata-uri";
                    return b;
                }
            } catch (Throwable ignored) {
                // 继续尝试 MediaDescription
            }
            try {
                MediaDescription description = metadata.getDescription();
                if (description != null) {
                    Bitmap b = description.getIconBitmap();
                    if (b == null) b = fromUri(context, description.getIconUri() == null
                            ? null : description.getIconUri().toString());
                    if (b != null) {
                        sArtSource = "description";
                        return b;
                    }
                }
            } catch (Throwable ignored) {
                // 继续尝试通知
            }
        }
        try {
            Bitmap b = fromNotification(context, packageName);
            if (b != null) {
                sArtSource = "notification";
                return b;
            }
        } catch (Throwable ignored) {
            // 继续尝试应用图标
        }
        if (metadata != null) {
            try {
                Bitmap b = metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                if (b == null) {
                    b = fromUri(context, metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI));
                }
                if (b != null) {
                    sArtSource = "display-icon";
                    return b;
                }
            } catch (Throwable ignored) {
                // 最后退回应用图标
            }
        }
        return null;
    }

    private static Bitmap fromUri(Context context, String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            Uri uri = Uri.parse(value.trim());
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2;
            String scheme = uri.getScheme();
            if ("http".equals(scheme) || "https".equals(scheme)) {
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(value).openConnection();
                    conn.setConnectTimeout(1800);
                    conn.setReadTimeout(2500);
                    try (InputStream in = conn.getInputStream()) {
                        return BitmapFactory.decodeStream(in, null, opts);
                    }
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                return in == null ? null : BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap fromNotification(Context context, String packageName) {
        if (packageName == null || packageName.isEmpty()) return null;
        NotificationManager manager = (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE);
        if (manager == null) return null;
        try {
            for (StatusBarNotification sbn : manager.getActiveNotifications()) {
                if (!packageName.equals(sbn.getPackageName())) continue;
                Notification n = sbn.getNotification();
                if (n == null) continue;
                Bitmap b = null;
                try {
                    Icon icon = n.getLargeIcon();
                    if (icon != null) {
                        Drawable drawable = icon.loadDrawable(context);
                        if (drawable != null) b = drawableBitmap(drawable, SAMPLE_SIZE);
                    }
                } catch (Throwable ignored) {
                    // 继续看 extras
                }
                if (b == null) {
                    try {
                        Bundle extras = n.extras;
                        if (extras != null) {
                            Object big = extras.get(Notification.EXTRA_LARGE_ICON_BIG);
                            if (big instanceof Bitmap) b = (Bitmap) big;
                            if (b == null) {
                                Object picture = extras.get(Notification.EXTRA_PICTURE);
                                if (picture instanceof Bitmap) b = (Bitmap) picture;
                            }
                        }
                    } catch (Throwable ignored) {
                        // 继续找下一条通知
                    }
                }
                if (b != null) return b;
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private static void updateFrom(Context context, MediaMetadata metadata, String packageName,
                                   String key) {
        int seed = 0;
        Bitmap artwork = artwork(context, metadata, packageName);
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
        try {
            Logs.i("封面种子 #" + String.format(java.util.Locale.ROOT, "%06X", seed & 0xFFFFFF)
                    + " 来源=" + sArtSource + " " + packageName);
        } catch (Throwable ignored) {
            // 日志失败不影响取色
        }
        try {
            Conf.reportAlive();
        } catch (Throwable ignored) {
            // App 不在前台/未安装时忽略
        }
    }

    private static float[] compute(int seed, boolean dark) {
        try {
            Hct source = Hct.fromInt(seed);
            SchemeTonalSpot scheme = new SchemeTonalSpot(
                    source, dark, 0.0,
                    ColorSpec.SpecVersion.SPEC_2021,
                    DynamicScheme.Platform.PHONE);
            MaterialDynamicColors material = new MaterialDynamicColors();
            int[] colors = {
                    material.getPrimary().getArgb(scheme),
                    material.getSecondary().getArgb(scheme),
                    material.getTertiary().getArgb(scheme),
            };
            float[] out = new float[15];
            for (int i = 0; i < colors.length; i++) {
                int color = colors[i];
                int base = i * 5;
                out[base] = ((color >> 16) & 0xFF) / 255f;
                out[base + 1] = ((color >> 8) & 0xFF) / 255f;
                out[base + 2] = (color & 0xFF) / 255f;
                Hct hct = Hct.fromInt(color);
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
