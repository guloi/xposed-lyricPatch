package com.lyricpatch.core;

import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.lyricpatch.lib.ConfKeys;

/**
 * 模块日志。
 *
 * 为什么单独一个类：取词、hook、界面都在打日志，日志级别又存在配置里；
 * 放在这里，配置读取失败时也只影响这一个类，不会把业务流程带崩。
 *
 * 级别和 android.util.Log 对齐，0 = 静默。
 */
public final class Logs {

    private static final String TAG = "LyricPatch";

    public static final int SILENT = 0;
    public static final int ERROR = 1;
    public static final int WARN = 2;
    public static final int INFO = 3;
    public static final int DEBUG = 4;
    public static final int VERBOSE = 5;

    /** 日志级别缓存的时长：onDraw 之类的热路径不会每帧都去解析一遍配置 */
    private static final long LEVEL_TTL_MS = 3000L;
    /** 限流表别无限长 */
    private static final int RATE_LIMIT_MAX = 128;

    private static volatile int sLevel = INFO;
    private static volatile long sLevelAt;
    /** 配置读失败会反过来打日志，靠这个标记防递归 */
    private static final ThreadLocal<Boolean> WRITING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<String, Long> RATE = new ConcurrentHashMap<>();
    private static final ArrayDeque<JSONObject> REPORT = new ArrayDeque<>();
    private static final int REPORT_MAX = 60;
    private static final int REPORT_CHARS = 1800;

    private Logs() {
    }

    /** 当前日志级别；配置里没写 log_level 时退回老开关 debug_log */
    public static int level() {
        long now = SystemClock.uptimeMillis();
        if (sLevelAt != 0L && now - sLevelAt < LEVEL_TTL_MS) return sLevel;

        int level = parseLevel(Conf.get(ConfKeys.LOG_LEVEL, null));
        if (level < 0) level = Conf.bool(ConfKeys.DEBUG_LOG, false) ? DEBUG : INFO;
        if (level != sLevel) {
            sLevel = level;
            Log.i(TAG, "log_level -> " + name(level));
        }
        sLevelAt = now;
        return sLevel;
    }

    private static int parseLevel(String raw) {
        if (raw == null) return -1;
        switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "s": case "silent": case "off": case "none": case "0":
                return SILENT;
            case "e": case "error": case "1":
                return ERROR;
            case "w": case "warn": case "warning": case "2":
                return WARN;
            case "i": case "info": case "3":
                return INFO;
            case "d": case "debug": case "4":
                return DEBUG;
            case "v": case "verbose": case "all": case "5":
                return VERBOSE;
            default:
                return -1;
        }
    }

    public static String name(int level) {
        switch (level) {
            case SILENT: return "silent";
            case ERROR: return "error";
            case WARN: return "warn";
            case DEBUG: return "debug";
            case VERBOSE: return "verbose";
            default: return "info";
        }
    }

    /** 拼字符串有代价，debug 日志前先挡一下 */
    public static boolean isDebug() {
        return level() >= DEBUG;
    }

    public static boolean isVerbose() {
        return level() >= VERBOSE;
    }

    /** 高频路径限流：同 key 在 windowMs 内只放行一次 */
    public static boolean allow(String key, long windowMs) {
        long now = SystemClock.uptimeMillis();
        Long last = RATE.get(key);
        if (last != null && now - last < windowMs) return false;
        if (RATE.size() > RATE_LIMIT_MAX) RATE.clear();
        RATE.put(key, now);
        return true;
    }

    public static void v(String msg) {
        write(VERBOSE, msg, null);
    }

    public static void d(String msg) {
        write(DEBUG, msg, null);
    }

    public static void i(String msg) {
        write(INFO, msg, null);
    }

    public static void w(String msg) {
        write(WARN, msg, null);
    }

    public static void w(String msg, Throwable t) {
        write(WARN, msg, t);
    }

    public static void e(String msg) {
        write(ERROR, msg, null);
    }

    public static void e(String msg, Throwable t) {
        write(ERROR, msg, t);
    }

    /** 老 API 兼容：log 算 debug，logw 算 warn */
    public static void log(String msg) {
        write(DEBUG, msg, null);
    }

    public static void logw(String msg, Throwable t) {
        write(WARN, msg, t);
    }

    private static void write(int level, String msg, Throwable t) {
        if (Boolean.TRUE.equals(WRITING.get())) return;
        WRITING.set(Boolean.TRUE);
        try {
            if (level > level()) return;
            captureReport(level, msg, t);
            switch (level) {
                case VERBOSE:
                    Log.v(TAG, nz(msg));
                    break;
                case DEBUG:
                    Log.d(TAG, nz(msg));
                    break;
                case WARN:
                    Log.w(TAG, withCause(msg, t), stack(t));
                    break;
                case ERROR:
                    Log.e(TAG, withCause(msg, t), stack(t));
                    break;
                default:
                    Log.i(TAG, nz(msg));
                    break;
            }
        } catch (Throwable ignored) {
            // 日志不能把业务流程搞挂
        } finally {
            WRITING.set(Boolean.FALSE);
        }
    }

    /** 随 hook 报活一起送给 App 的最近日志；只在内存里留少量，失败不影响日志本身。 */
    private static void captureReport(int level, String msg, Throwable t) {
        try {
            String text = withCause(msg, t);
            if (t != null && sLevel >= DEBUG) {
                text = text + "\n" + Log.getStackTraceString(t);
            }
            if (text.length() > REPORT_CHARS) text = text.substring(0, REPORT_CHARS) + "…";
            JSONObject line = new JSONObject();
            line.put("level", name(level));
            line.put("time", System.currentTimeMillis());
            line.put("message", text);
            synchronized (REPORT) {
                REPORT.addLast(line);
                while (REPORT.size() > REPORT_MAX) REPORT.removeFirst();
            }
        } catch (Throwable ignored) {
            // 只影响 App 内日志，不影响本次日志本身
        }
    }

    /** 取出并清空待上报的日志；直接返回 JSON 数组文本，没有时返回空串。 */
    public static String drainReportLogsJson() {
        synchronized (REPORT) {
            if (REPORT.isEmpty()) return "";
            JSONArray out = new JSONArray();
            for (JSONObject line : REPORT) out.put(line);
            REPORT.clear();
            return out.toString();
        }
    }

    /** 默认只留一行摘要，debug 才把整个堆栈给 logcat */
    private static String withCause(String msg, Throwable t) {
        if (t == null || sLevel >= DEBUG) return nz(msg);
        String cause = t.getClass().getSimpleName()
                + (t.getMessage() == null ? "" : ": " + Texts.brief(t.getMessage(), 120));
        return nz(msg) + " (" + cause + ")";
    }

    private static Throwable stack(Throwable t) {
        return t != null && sLevel >= DEBUG ? t : null;
    }

    /** SystemUI 启动时打一行，排查先看这条 */
    public static String summary() {
        return "level=" + name(level())
                + " providers=" + String.join(",", Conf.getList(ConfKeys.PROVIDERS,
                        "netease", "lrclib"))
                + " word_scroll=" + (Conf.bool(ConfKeys.WORD_SCROLL, true) ? "on" : "off")
                + " translation=" + (Conf.bool(ConfKeys.TRANSLATION, true) ? "on" : "off")
                + " whitelist=" + Texts.brief(
                        String.join(",", Conf.getList(ConfKeys.APP_WHITELIST)), 32);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
