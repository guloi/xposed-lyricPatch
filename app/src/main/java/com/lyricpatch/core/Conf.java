package com.lyricpatch.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.Iterator;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import com.lyricpatch.lib.ConfKeys;

/**
 * 配置读取（SystemUI 侧）。
 *
 * 配置不放在要 root 的 /data/system，而是在模块 App 的内部存储里，
 * 通过它暴露的 ContentProvider 只读地拿：
 *   content://com.lyricpatch.config/conf
 *
 * 刷新方式：App 保存后发广播把快照作废；广播没收到时靠 5 分钟 TTL 兜底。
 * 主线程（onDraw 里问配置）绝不阻塞，先用旧快照，同时排一个后台刷新。
 */
public final class Conf {

    private static final String AUTHORITY = "com.lyricpatch.config";
    private static final Uri URI = Uri.parse("content://" + AUTHORITY + "/conf");

    /** 广播丢了也不会一直读旧值 */
    private static final long TTL_MS = 300000L;
    private static final String ACTION_CONF_CHANGED = "com.lyricpatch.CONFIG_CHANGED";
    /** 界面发这个 ping，hook 侧回写一次报活，用来显示“已启用” */
    private static final String ACTION_PING = "com.lyricpatch.PING";

    private static final Object LOCK = new Object();
    private static final class MainHandler {
        static final Handler INSTANCE = new Handler(Looper.getMainLooper());
    }
    private static final Properties EMPTY = new Properties();
    private static final AtomicBoolean FETCHING = new AtomicBoolean();
    private static final ExecutorService FETCH_EXEC = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(runnable, "LyricPatch-conf");
        t.setDaemon(true);
        return t;
    });

    /** 配置变化后的回调：模块用它重新取当前这首歌的歌词 */
    public interface ChangedListener {
        void onConfChanged();
    }

    private static volatile ChangedListener sListener;
    private static volatile Properties sConf;
    /** 0 = 没拿到过 / 已被作废 */
    private static volatile long sConfAt;
    private static volatile boolean sConfLogged;
    private static volatile Context sContext;
    private static volatile boolean sWatching;
    private static volatile BroadcastReceiver sWatcher;
    private static volatile String sVersion = "";
    /** provider 暂时不可用时的退避，避免每个线程都去读并刷日志 */
    private static final long PROVIDER_FAIL_BACKOFF_MS = 5000L;
    private static volatile long sProviderFailAt;
    private static volatile boolean sProviderFailLogged;

    /** 总开关快照：在后台/广播里刷新，enabled() 本身不读配置 */
    private static volatile boolean sEnabled = true;
    private static volatile long sCrashCheckAt;
    private static volatile boolean sCrashActive;

    private Conf() {
    }

    // ────────────────────────── Context ──────────────────────────

    /** 让 hook 顺手把 SystemUI 的 Context 递进来（反射拿不到时的兜底） */
    public static void setContext(Context ctx) {
        if (ctx != null && sContext == null) sContext = ctx;
    }

    /** 模块 App 的 context：读字体、读配置都靠它 */
    public static Context context() {
        return appContext();
    }

    private static Context appContext() {
        Context ctx = sContext;
        if (ctx != null) return ctx;
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getDeclaredMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                sContext = (Context) app;
                return (Context) app;
            }
        } catch (Throwable ignored) {
            // 进程还没起来，下次再试
        }
        return null;
    }

    // ────────────────────────── 生命周期 ──────────────────────────

    /**
     * hook 装好后调一次：记住版本号 + 注册 ping 监听。
     * 这里不主动上报：那会把 App 进程拉起来只为记一个时间戳。
     */
    public static void startReporting(String version) {
        sVersion = version == null ? "" : version;
        ensureWatcher();
    }

    /** 热更新前（旧代码里）调一次：摘掉广播接收器、丢掉快照 */
    public static void stopReporting() {
        BroadcastReceiver receiver = sWatcher;
        sWatcher = null;
        sWatching = false;
        sListener = null;
        sConf = null;
        sConfAt = 0L;
        sProviderFailAt = 0L;
        sProviderFailLogged = false;
        Context ctx = sContext;
        if (receiver == null || ctx == null) return;
        try {
            ctx.unregisterReceiver(receiver);
        } catch (Throwable ignored) {
            // 没注册成功或已经被系统摘掉了都无所谓
        }
    }

    public static void setChangedListener(ChangedListener listener) {
        sListener = listener;
    }

    private static void ensureWatcher() {
        if (sWatching) return;
        Context ctx = appContext();
        if (ctx == null) return;
        synchronized (LOCK) {
            if (sWatching) return;
            sWatching = true;
            try {
                IntentFilter filter = new IntentFilter(ACTION_CONF_CHANGED);
                filter.addAction(ACTION_PING);
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context c, Intent intent) {
                        if (intent != null && ACTION_PING.equals(intent.getAction())) {
                            reportAlive();
                        }
                        sConfAt = 0L;
                        sProviderFailAt = 0L;
                        sProviderFailLogged = false;
                        scheduleFetch();

                        if (intent != null && ACTION_CONF_CHANGED.equals(intent.getAction())) {
                            ChangedListener listener = sListener;
                            if (listener != null) {
                                Runnable callback = listener::onConfChanged;
                                try {
                                    if (Looper.myLooper() == Looper.getMainLooper()) {
                                        callback.run();
                                    } else {
                                        MainHandler.INSTANCE.post(callback);
                                    }
                                } catch (Throwable ignored) {
                                    // 重新取词失败不影响下次换歌
                                }
                            }
                        }
                    }
                };
                sWatcher = receiver;
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } catch (Throwable t) {
                sWatcher = null;
                sWatching = false;   // 下次再试
                Logs.logw("register conf watcher failed", t);
            }
        }
    }

    /** 告诉 App：SystemUI 里的 hook 还活着 */
    /** SystemUI 算完新的封面种子后，主动回传 App，让预览不滞后。 */
    public static void reportAlive() {
        Context ctx = appContext();
        if (ctx == null) return;
        try {
            Bundle extras = new Bundle();
            extras.putString("version", sVersion);
            extras.putInt("cover", CoverMonet.seed());
            String logs = Logs.drainReportLogsJson();
            if (logs != null && !logs.isEmpty()) extras.putString("logs_json", logs);
            ctx.getContentResolver().call(URI, "report", null, extras);
        } catch (Throwable ignored) {
            // 界面收不到最多显示未启用，不影响出词
        }
    }

    // ────────────────────────── 读配置 ──────────────────────────

    public static String get(String key, String def) {
        String v = conf().getProperty(key);
        if (v == null) return def;
        v = v.trim();
        return v.isEmpty() ? def : v;
    }

    public static int getInt(String key, int def) {
        try {
            return Integer.parseInt(get(key, String.valueOf(def)).trim());
        } catch (Throwable t) {
            return def;
        }
    }

    public static boolean bool(String key, boolean def) {
        String v = conf().getProperty(key);
        if (v == null) return def;
        String s = v.trim().toLowerCase(Locale.ROOT);
        return "1".equals(s) || "true".equals(s) || "yes".equals(s) || "on".equals(s);
    }

    /** 当前配置快照 */
    private static Properties conf() {
        ensureWatcher();
        Properties snapshot = sConf;
        long now = SystemClock.uptimeMillis();
        if (snapshot != null && sConfAt != 0L && now - sConfAt < TTL_MS) return snapshot;

        // provider 暂时不可用时先退避，别把同一秒撞成几十条警告。
        if (inProviderBackoff(now)) return snapshot != null ? snapshot : EMPTY;

        // 后台线程（取词那一条）还没快照：同步取一次，不卡 UI
        if (snapshot == null && Looper.myLooper() != Looper.getMainLooper()) {
            Properties loaded = fetch(null);
            return loaded != null ? loaded : EMPTY;
        }

        // 主线程：先用旧快照，排一个后台刷新
        scheduleFetch();
        return snapshot != null ? snapshot : EMPTY;
    }

    private static boolean inProviderBackoff(long now) {
        long at = sProviderFailAt;
        return at != 0L && now - at < PROVIDER_FAIL_BACKOFF_MS;
    }

    private static void scheduleFetch() {
        if (inProviderBackoff(SystemClock.uptimeMillis())) return;
        if (!FETCHING.compareAndSet(false, true)) return;
        try {
            FETCH_EXEC.execute(() -> {
                try {
                    fetch(null);
                } catch (Throwable ignored) {
                    // 取配置失败就当默认值，不影响出词
                } finally {
                    FETCHING.set(false);
                }
            });
        } catch (Throwable t) {
            FETCHING.set(false);
        }
    }

    private static Properties fetch(Properties fallback) {
        synchronized (LOCK) {
            long now = SystemClock.uptimeMillis();
            Properties current = sConf;
            if (current != null && sConfAt != 0L && now - sConfAt < TTL_MS) return current;
            if (inProviderBackoff(now)) return fallback != null ? fallback : current;

            Properties loaded = read();
            if (loaded != null) {
                sProviderFailAt = 0L;
                sProviderFailLogged = false;
                sConf = loaded;
                sConfAt = now;
                if (!sConfLogged) {
                    sConfLogged = true;
                    // 把关键键打出来：能直接判断“读到了”还是“读到的是默认/旧值”
                    Logs.log("conf: " + loaded.size() + " keys, log_level="
                            + loaded.getProperty(ConfKeys.LOG_LEVEL, "-")
                            + ", providers=" + loaded.getProperty(ConfKeys.PROVIDERS, "-")
                            + ", translation=" + loaded.getProperty(ConfKeys.TRANSLATION, "-"));
                }
                return loaded;
            }
            sProviderFailAt = now;
            return fallback != null ? fallback : current;
        }
    }

    /** 向模块 App 的 ConfigProvider 要一份原始文本（空文本 = 还没写过，按默认值） */
    private static Properties read() {
        Context ctx = appContext();
        if (ctx == null) return null;
        try {
            Bundle reply = ctx.getContentResolver().call(URI, "read", null, null);
            if (reply == null) return EMPTY;
            String text = reply.getString("text");
            if (text == null || text.trim().isEmpty()) return EMPTY;
            return parse(text);
        } catch (Throwable t) {
            // 一次 provider 不可用只提醒一次；恢复后才重新允许记录。
            if (!sProviderFailLogged) {
                sProviderFailLogged = true;
                Logs.logw("read conf from provider failed", t);
            }
            return null;
        }
    }

    /**
     * 配置文本：新版是扁平 JSON，旧的 {"values":{...}} 和 key=value 都还认，
     * App 升级 / 热更新期间不会出现“读不到配置”的空窗。
     */
    private static Properties parse(String text) {
        String body = text == null ? "" : text.trim();
        if (body.startsWith("{")) {
            Properties json = parseJson(body);
            if (json != null) return json;
        }
        // 旧版 key=value：不用 Properties.load，省得值里的反斜杠/冒号被当转义
        Properties p = new Properties();
        for (String raw : Texts.lines(body)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            p.setProperty(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
        }
        return p;
    }

    /** 解析 App 写出的 JSON；顶层没有 values 时也兼容直接铺开的键 */
    private static Properties parseJson(String text) {
        try {
            JSONObject root = new JSONObject(text);
            JSONObject values = root.optJSONObject("values");
            boolean flat = values == null;
            JSONObject source = flat ? root : values;
            Properties p = new Properties();
            Iterator<String> keys = source.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (flat && ("schema".equals(key) || "appVersion".equals(key)
                        || "updatedAt".equals(key) || "values".equals(key))) {
                    continue;
                }
                Object value = source.opt(key);
                if (value == null || value == JSONObject.NULL) continue;
                p.setProperty(key, jsonText(value).trim());
            }
            return p;
        } catch (Throwable t) {
            Logs.logw("parse json conf failed", t);
            return null;
        }
    }

    /** JSON 里的 bool / number / array 统一成字符串，后面照旧按字符串读 */
    private static String jsonText(Object value) {
        if (value instanceof Boolean) return ((Boolean) value) ? "true" : "false";
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (d == (long) d) return Long.toString((long) d);
            return value.toString();
        }
        // 列表统一拼回逗号分隔，和界面里的字符串形式一致
        if (value instanceof JSONArray) {
            JSONArray arr = (JSONArray) value;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                String item = jsonText(arr.opt(i)).trim();
                if (item.isEmpty()) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(item);
            }
            return sb.toString();
        }
        return String.valueOf(value);
    }

    // ────────────────────────── 总开关 / 崩溃保护 ──────────────────────────

    /**
     * 模块总开关：只用快照，onDraw 之类的热路径上调用也不会去读 provider。
     * 崩溃保护会写一个 90 秒内有效的标记，防止 SystemUI 重启后又崩一次；
     * 文件 stat 有 2 秒缓存。
     */
    public static boolean enabled() {
        return sEnabled && !crashDisabled();
    }

    /** 在后台线程 / 配置广播里调用：把 enabled 重新读一遍 */
    public static void refreshEnabled() {
        sEnabled = bool(ConfKeys.ENABLED, true);
    }

    /** 用户手动重新打开总开关时清掉崩溃标记，不用干等 90 秒 */
    public static void clearCrashMarker() {
        Context ctx = appContext();
        if (ctx == null) return;
        try {
            File marker = new File(ctx.getCacheDir(), "lyricpatch_systemui_crash");
            if (marker.exists()) {
                //noinspection ResultOfMethodCallIgnored
                marker.delete();
            }
            sCrashActive = false;
            sCrashCheckAt = 0L;
        } catch (Throwable ignored) {
            // 删不掉就等它自然过期
        }
    }

    /** 进程刚起来时 context 可能还没好：后台重试几次，读到了就停 */
    public static void refreshEnabledSoon() {
        Thread worker = new Thread(() -> {
            for (int i = 0; i < 6; i++) {
                try {
                    if (appContext() != null) {
                        refreshEnabled();
                        return;
                    }
                    Thread.sleep(250L);
                } catch (Throwable ignored) {
                    return;
                }
            }
        }, "lyricpatch-conf");
        worker.setDaemon(true);
        worker.start();
    }

    private static boolean crashDisabled() {
        long now = System.currentTimeMillis();
        if (now - sCrashCheckAt < 2000L) return sCrashActive;
        sCrashCheckAt = now;
        boolean active = false;
        try {
            Context ctx = appContext();
            if (ctx != null) {
                File marker = new File(ctx.getCacheDir(), "lyricpatch_systemui_crash");
                if (marker.exists()) {
                    long age = now - marker.lastModified();
                    active = age >= 0 && age < 90_000L;
                }
            }
        } catch (Throwable ignored) {
            // 拿不到就当没崩过
        }
        sCrashActive = active;
        return active;
    }
}
