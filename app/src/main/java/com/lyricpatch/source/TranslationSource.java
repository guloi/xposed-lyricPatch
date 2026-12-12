package com.lyricpatch.source;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.lyricpatch.core.Conf;
import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Net;
import com.lyricpatch.core.Texts;
import com.lyricpatch.lib.ConfKeys;
import com.lyricpatch.lib.HttpLyricApi;
import com.lyricpatch.lib.Providers;
import com.lyricpatch.lib.TranslationApi;

/**
 * 独立翻译源：歌词主源只管出词，翻译从这里单独拿。
 *
 * 配置：
 *   translation=true                 翻译总开关
 *   translation_providers=netease    顺序尝试：netease / qq / http(s) 地址
 *
 * 为什么要单独一路：网易云的 tlyric 覆盖最好，但歌词命中率不一定最好；
 * LRCLIB 对日系/欧美曲库好，却基本没有翻译。于是可以「歌词走 LRCLIB，翻译走网易云」。
 *
 * 拿回来的翻译会按主歌词的时间轴重新贴一遍：跨源时间轴常差几十到几百 ms，
 * ROM 是按时间找最近一行的，对不上就整行没翻译。
 */
public final class TranslationSource {

    /** [mm:ss.xx] / [mm:ss:xx] / [mm:ss] */
    private static final Pattern TAG =
            Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");

    /** 跨源对齐时容忍的最大偏差 */
    private static final long ALIGN_WINDOW_MS = 5000L;

    private TranslationSource() {
    }

    /**
     * @param lrcForAlign 主歌词 LRC（用来对齐时间轴）；没有就传 null，翻译原样返回
     * @return 对齐后的 tlyric 文本；未开启/取不到返回 null
     */
    public static String resolve(String title, String artist, String album, long durationMs,
                                 String pkg, String mediaId, String lrcForAlign) {
        if (!Conf.bool(ConfKeys.TRANSLATION, true)) return null;

        String order = Conf.get(ConfKeys.TRANSLATION_PROVIDERS, "netease");
        if (Texts.isEmpty(order)) return null;

        List<String> providers = new ArrayList<>();
        for (String raw : order.split(",")) {
            String provider = raw.trim();
            if (!provider.isEmpty() && !providers.contains(provider)) providers.add(provider);
        }
        // 配置里没写、但手里还有的内置源：配的源全都取不到时再试，避免一整类歌没翻译。
        // 顺序放在最后，命中就用；用户显式配置的源永远优先。
        for (String builtin : new String[]{"netease", "qq"}) {
            if (!providers.contains(builtin)) providers.add(builtin);
        }

        for (String provider : providers) {
            if (Thread.currentThread().isInterrupted()) return null;
            try {
                String rawTl = fetchOne(provider, title, artist, album, durationMs, pkg, mediaId);
                if (Texts.isEmpty(rawTl)) continue;

                String aligned = align(lrcForAlign, rawTl);
                if (Texts.isEmpty(aligned)) continue;

                Logs.i("tlyric hit(" + provider + "): " + title + " lines=" + countLines(aligned));
                return aligned;
            } catch (Throwable t) {
                Logs.logw("tlyric " + provider + " failed", t);
            }
        }

        Logs.d("tlyric miss: " + title + " / " + artist);
        return null;
    }

    private static String fetchOne(String provider, String title, String artist, String album,
                                   long durationMs, String pkg, String mediaId) throws Exception {
        if (Providers.isNetease(provider)) {
            return Netease.tlyric(title, artist, durationMs, mediaId);
        }
        if (Providers.isQQ(provider)) {
            return QQMusic.tlyric(title, artist, durationMs);
        }
        if (Providers.isHttp(provider)) {
            return http(provider, title, artist, album, durationMs, pkg, mediaId);
        }
        Logs.w("unknown translation provider: " + provider);
        return null;
    }

    /**
     * 自定义 HTTP 翻译源。两种写法：
     *  1) 带占位符的完整 URL：https://host/tl?t={title}&a={artist}
     *     可用占位符：{title} {artist} {album} {durationMs} {mediaId} {sourcePackage}
     *  2) 只给 base：按 ROM 内置 HttpLyricSource 的协议拼 /v1/lyrics?...
     * 响应支持 JSON（tlyric / translation / translated，可嵌套 .lyric）或直接返回 LRC 文本。
     */
    private static String http(String provider, String title, String artist, String album,
                               long durationMs, String pkg, String mediaId) throws Exception {
        String base = provider.trim();
        String url;
        if (base.contains("{")) {
            url = base.replace(TranslationApi.PLACEHOLDER_TITLE, Texts.enc(title))
                    .replace(TranslationApi.PLACEHOLDER_ARTIST, Texts.enc(nz(artist)))
                    .replace(TranslationApi.PLACEHOLDER_ALBUM, Texts.enc(nz(album)))
                    .replace(TranslationApi.PLACEHOLDER_DURATION_MS,
                            String.valueOf(Math.max(0, durationMs)))
                    .replace(TranslationApi.PLACEHOLDER_MEDIA_ID, Texts.enc(nz(mediaId)))
                    .replace(TranslationApi.PLACEHOLDER_SOURCE_PACKAGE, Texts.enc(nz(pkg)));
        } else {
            while (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            url = base + String.format(Locale.ROOT, HttpLyricApi.QUERY,
                    Texts.enc(title),
                    Texts.enc(nz(artist)),
                    Texts.enc(nz(album)),
                    Math.max(0, durationMs),
                    Texts.enc(nz(pkg)),
                    Texts.enc(nz(mediaId)));
        }

        String res = Net.get(url, null);
        if (Texts.isEmpty(res)) return null;

        String body = res.trim();
        if (!body.startsWith("{")) return body;    // 直接吐 LRC 也认

        String tl = HttpSource.pick(new JSONObject(body), HttpLyricApi.KEY_TLYRIC,
                HttpLyricApi.KEY_TRANSLATION, HttpLyricApi.KEY_TRANSLATED, "trans");
        return Texts.isEmpty(tl) ? null : tl;
    }

    /** 把翻译按时间轴贴到主歌词的时间点上（一对多/多对一都按最近优先） */
    private static String align(String lrc, String tlyric) {
        List<Long> tlTimes = new ArrayList<>();
        List<String> tlTexts = new ArrayList<>();
        parse(tlyric, tlTimes, tlTexts);
        if (tlTexts.isEmpty()) return null;      // 没有时间轴，ROM 也吃不下

        List<Long> lrcTimes = new ArrayList<>();
        List<String> lrcTexts = new ArrayList<>();
        parse(lrc, lrcTimes, lrcTexts);
        if (lrcTimes.isEmpty()) return tlyric;   // 主歌词没轴，原样交回去

        Collections.sort(lrcTimes);

        StringBuilder out = new StringBuilder();
        boolean[] used = new boolean[tlTexts.size()];
        for (long t : lrcTimes) {
            int best = -1;
            long bestDiff = Long.MAX_VALUE;
            for (int i = 0; i < tlTimes.size(); i++) {
                if (used[i]) continue;
                long d = Math.abs(tlTimes.get(i) - t);
                if (d < bestDiff) {
                    bestDiff = d;
                    best = i;
                }
            }
            if (best < 0 || bestDiff > ALIGN_WINDOW_MS) continue;
            used[best] = true;
            out.append(fmt(t)).append(tlTexts.get(best)).append('\n');
        }

        if (out.length() == 0) {
            // 一行都没对上：宁可原样交回去让 ROM 自己找最近行，也不要直接丢
            Logs.w("tlyric 时间轴对不上，原样交回去 (" + tlTexts.size() + " lines)");
            return tlyric;
        }
        return out.toString();
    }

    /** 解出「时间 + 文本」并行列表；支持一行多个标签 [00:01.00][00:05.00]词 */
    public static void parse(String text, List<Long> times, List<String> lines) {
        if (Texts.isEmpty(text)) return;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            Matcher m = TAG.matcher(line);
            long last = -1L;
            int end = 0;
            boolean any = false;
            while (m.find() && m.start() == end) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String frac = m.group(3);
                long ms = 0L;
                if (frac != null) {
                    if (frac.length() == 1) ms = Long.parseLong(frac) * 100L;
                    else if (frac.length() == 2) ms = Long.parseLong(frac) * 10L;
                    else ms = Long.parseLong(frac.substring(0, 3));
                }
                last = min * 60000L + sec * 1000L + ms;
                end = m.end();
                any = true;
            }
            if (!any) continue;

            String body = line.substring(end).trim();
            if (body.isEmpty()) continue;
            times.add(last);
            lines.add(body);
        }
    }

    private static String fmt(long ms) {
        long total = Math.max(0, ms);
        long min = total / 60000L;
        long sec = (total % 60000L) / 1000L;
        long frac = total % 1000L;
        return String.format(Locale.ROOT, "[%02d:%02d.%03d]", min, sec, frac);
    }

    private static int countLines(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') n++;
        }
        return n;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}