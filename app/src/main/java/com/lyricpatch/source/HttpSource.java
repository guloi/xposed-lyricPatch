package com.lyricpatch.source;

import org.json.JSONObject;

import java.util.Locale;

import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Net;
import com.lyricpatch.core.Texts;
import com.lyricpatch.lib.HttpLyricApi;

/**
 * 自定义 HTTP 歌词源。
 * 走与 ROM 内置 HttpLyricSource 完全相同的协议：
 *   GET {base}/v1/lyrics?title=&artist=&album=&durationMs=&sourcePackage=&mediaId=
 *   响应：{"lrc":"...","tlyric":"...","yrc":"..."}
 *   或者嵌套：{"lrc":{"lyric":"..."}}
 */
public final class HttpSource {

    private HttpSource() {
    }

    public static LyricFetcher.Bundle fetch(String baseUrl, String title, String artist,
                                            String album, long durationMs, String pkg,
                                            String mediaId, boolean withTranslation) {
        try {
            String base = baseUrl.trim();
            while (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            if (Texts.isEmpty(base)) return null;

            String url = base + String.format(Locale.ROOT, HttpLyricApi.QUERY,
                    Texts.enc(title),
                    Texts.enc(artist == null ? "" : artist),
                    Texts.enc(album == null ? "" : album),
                    Math.max(0, durationMs),
                    Texts.enc(pkg == null ? "" : pkg),
                    Texts.enc(mediaId == null ? "" : mediaId));

            // 带上 fmt=ttml：支持的服务（音理/ler）直接回 TTML，能拿到真逐字；
            // 不支持的会忽略这个参数，照旧回 JSON，所以不会多一次请求。
            String res = Net.get(url + "&fmt=ttml", null);
            if (Texts.isEmpty(res)) return null;

            String head = res.trim();
            if (head.startsWith("\uFEFF")) head = head.substring(1).trim();
            // 兼容 BOM、XML 声明、注释或带前缀的 <tt:tt>；不以 JSON 开头时才尝试 TTML
            boolean looksTtml = head.startsWith("<?xml") || head.contains("<tt");
            if (looksTtml && !head.startsWith("{") && !head.startsWith("[")) {
                LyricFetcher.Bundle ttml = Ttml.parse(res, withTranslation, 0L);
                if (ttml != null && !ttml.empty()) {
                    Logs.i("http ttml hit: " + base + " yrc=" + len(ttml.yrc));
                    return ttml;
                }
                Logs.d("http ttml empty, fallback to json: " + base);
            }

            JSONObject o = new JSONObject(res);
            LyricFetcher.Bundle b = new LyricFetcher.Bundle();
            b.lrc = pick(o, HttpLyricApi.KEY_LRC, HttpLyricApi.KEY_LYRIC,
                    HttpLyricApi.KEY_ORIGINAL);
            b.yrc = pick(o, HttpLyricApi.KEY_YRC);
            if (withTranslation) b.tlyric = pick(o, HttpLyricApi.KEY_TLYRIC,
                    HttpLyricApi.KEY_TRANSLATION, HttpLyricApi.KEY_TRANSLATED, "trans");

            if (b.empty()) {
                Logs.d("http source miss: " + base);
                return null;
            }
            Logs.i("http source hit: " + base + " lrc=" + len(b.lrc) + " yrc=" + len(b.yrc));
            return b;
        } catch (Throwable t) {
            Logs.logw("http source failed: " + baseUrl, t);
            return null;
        }
    }

    /** 从多种写法里取一个非空字符串（包内共享，TranslationSource 也用） */
    static String pick(JSONObject o, String... keys) {
        for (String k : keys) {
            Object v = o.opt(k);
            if (v instanceof JSONObject) {
                String s = ((JSONObject) v).optString("lyric", "");
                if (!Texts.isEmpty(s)) return s;
            } else if (v instanceof String) {
                String s = (String) v;
                if (!Texts.isEmpty(s)) return s;
            }
        }
        return null;
    }

    private static int len(String s) {
        return s == null ? 0 : s.length();
    }
}
