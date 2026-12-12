package com.lyricpatch.source;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Net;
import com.lyricpatch.core.Texts;
import com.lyricpatch.lib.LrcLibApi;
import com.lyricpatch.lib.NeteaseApi;

/**
 * 网易云音乐（主） + LRCLIB（备）。
 *
 * 网易云分三个接口：经典 /lyric 只给行级和 tlyric，新接口给 yrc（逐字），
 * PC 接口有时能补到经典接口缺的译文。这里按“缺什么补什么”合并，不覆盖已有内容。
 */
public final class Netease {

    private Netease() {
    }

    // ────────────────────────── 网易云：按 id ──────────────────────────

    /** 直接按网易云歌曲 id 取词 */
    public static LyricFetcher.Bundle byId(String id, boolean withTranslation) {
        try {
            String res = Net.get(String.format(NeteaseApi.LYRIC, Texts.enc(id)),
                    NeteaseApi.REFERER);
            return enrich(id, parseLyric(res, withTranslation), withTranslation);
        } catch (Throwable t) {
            Logs.logw("netease byId failed", t);
            return null;
        }
    }

    /** mediaId 当网易云 id 用：先查 song/detail 校验标题，避免串歌 */
    public static LyricFetcher.Bundle byIdVerified(String id, String title,
                                                   boolean withTranslation) {
        try {
            String detail = Net.get(String.format(NeteaseApi.DETAIL, Texts.enc(id)),
                    NeteaseApi.REFERER);
            if (!Texts.isEmpty(detail)) {
                JSONArray arr = new JSONObject(detail).optJSONArray("songs");
                if (arr != null && arr.length() > 0) {
                    JSONObject s = arr.optJSONObject(0);
                    String name = s == null ? "" : s.optString("name", "");
                    if (Texts.similarity(Texts.norm(title), Texts.norm(name)) < 0.5) {
                        Logs.d("id " + id + " mismatch [" + name + "] vs [" + title + "], skip");
                        return null;
                    }
                }
            }
            return byId(id, withTranslation);
        } catch (Throwable t) {
            Logs.logw("netease detail failed", t);
            return null;
        }
    }

    /**
     * 经典接口没有逐字时，再问一次新版接口。
     * 只补缺：只在原结果缺 yrc / tlyric / lrc 时覆盖，不动已有的。
     */
    private static LyricFetcher.Bundle enrich(String id, LyricFetcher.Bundle b,
                                              boolean withTranslation) {
        if (b == null) return null;

        // 经典接口可能只给逐字、不给翻译（或反过来）。
        // 只要还缺逐字或缺译文，就再问一次新版 / PC 接口。
        boolean needTranslation = withTranslation && Texts.isEmpty(b.tlyric);
        if (!Texts.isEmpty(b.yrc) && !Texts.isEmpty(b.lrc) && !needTranslation) return b;

        if (Texts.isEmpty(b.yrc) || needTranslation) {
            merge(b, fetchLyric(NeteaseApi.LYRIC_V1, id, withTranslation),
                    withTranslation, "lyric/v1");
        }
        if (Texts.isEmpty(b.yrc) || (withTranslation && Texts.isEmpty(b.tlyric))) {
            merge(b, fetchLyric(NeteaseApi.LYRIC_PC, id, withTranslation),
                    withTranslation, "lyric?os=pc");
        }
        if (Texts.isEmpty(b.yrc)) {
            Logs.d("netease 无逐字歌词: id=" + id);
        }
        return b;
    }

    private static void merge(LyricFetcher.Bundle b, LyricFetcher.Bundle extra,
                              boolean withTranslation, String from) {
        if (b == null || extra == null) return;

        if (Texts.isEmpty(b.yrc) && !Texts.isEmpty(extra.yrc)) {
            b.yrc = extra.yrc;
            Logs.d("netease " + from + " gave word timing: lines=" + countLines(extra.yrc));
        }
        if (Texts.isEmpty(b.lrc) && !Texts.isEmpty(extra.lrc)) b.lrc = extra.lrc;
        if (withTranslation && Texts.isEmpty(b.tlyric) && !Texts.isEmpty(extra.tlyric)) {
            b.tlyric = extra.tlyric;
        }
    }

    /** 同一套解析：优先逐字翻译 ytlrc，其次普通 tlyric */
    private static LyricFetcher.Bundle fetchLyric(String urlFmt, String id,
                                                  boolean withTranslation) {
        try {
            String res = Net.get(String.format(urlFmt, Texts.enc(id)), NeteaseApi.REFERER);
            if (Texts.isEmpty(res)) return null;

            JSONObject root = new JSONObject(res);
            LyricFetcher.Bundle b = new LyricFetcher.Bundle();
            b.lrc = sub(root, "lrc");
            b.yrc = sub(root, "yrc");
            if (withTranslation) {
                String ytl = sub(root, "ytlrc");
                if (Texts.isEmpty(ytl)) ytl = sub(root, "ytlyric");
                b.tlyric = Texts.isEmpty(ytl) ? sub(root, "tlyric") : ytl;
            }
            return b;
        } catch (Throwable t) {
            Logs.logw("netease extra lyric failed", t);
            return null;
        }
    }

    // ────────────────────────── 网易云：按搜索 ──────────────────────────

    /** 带歌手搜不到时，再只用标题重试一次 */
    public static LyricFetcher.Bundle search(String title, String artist, long durationMs,
                                             boolean withTranslation) {
        for (String keyword : keywords(title, artist)) {
            LyricFetcher.Bundle b = searchOnce(keyword, title, artist, durationMs, withTranslation);
            if (b != null) return b;
        }
        return null;
    }

    private static LyricFetcher.Bundle searchOnce(String keyword, String title, String artist,
                                                  long durationMs, boolean withTranslation) {
        try {
            String res = Net.get(String.format(NeteaseApi.SEARCH, Texts.enc(keyword)),
                    NeteaseApi.REFERER);
            if (Texts.isEmpty(res)) return null;

            JSONObject result = new JSONObject(res).optJSONObject("result");
            if (result == null) return null;
            JSONArray songs = result.optJSONArray("songs");
            if (songs == null || songs.length() == 0) return null;

            String id = pickBest(songs, title, artist, durationMs);
            if (id == null) return null;
            // 搜索结果里同名不同曲太多，取词前再核一次
            if (!verifyId(id, title, artist)) return null;

            String lyric = Net.get(String.format(NeteaseApi.LYRIC, Texts.enc(id)),
                    NeteaseApi.REFERER);
            LyricFetcher.Bundle bundle = enrich(id, parseLyric(lyric, withTranslation),
                    withTranslation);
            if (bundle != null) {
                Logs.i("netease hit \"" + title + " / " + artist + "\" -> id=" + id);
            }
            return bundle;
        } catch (Throwable t) {
            Logs.logw("netease search failed", t);
            return null;
        }
    }

    // ────────────────────────── LRCLIB ──────────────────────────

    public static LyricFetcher.Bundle lrcLib(String title, String artist, String album,
                                             long durationMs) {
        try {
            String url = String.format(LrcLibApi.GET,
                    Texts.enc(title),
                    Texts.enc(artist == null ? "" : artist),
                    Texts.enc(album == null ? "" : album),
                    Math.max(0, durationMs / 1000));
            LyricFetcher.Bundle bundle = lrcLibParse(Net.get(url, null));
            if (bundle != null) return bundle;

            String q = Texts.enc((Texts.isEmpty(artist) ? "" : artist + " ") + title);
            String res = Net.get(String.format(LrcLibApi.SEARCH, q), null);
            if (Texts.isEmpty(res)) return null;

            JSONArray arr = new JSONArray(res);
            for (int i = 0; i < arr.length(); i++) {
                bundle = lrcLibParseObj(arr.optJSONObject(i));
                if (bundle != null) return bundle;
            }
            return null;
        } catch (Throwable t) {
            Logs.logw("lrclib failed", t);
            return null;
        }
    }

    private static LyricFetcher.Bundle lrcLibParse(String res) {
        if (Texts.isEmpty(res)) return null;
        try {
            return lrcLibParseObj(new JSONObject(res));
        } catch (Throwable t) {
            return null;
        }
    }

    private static LyricFetcher.Bundle lrcLibParseObj(JSONObject o) {
        if (o == null) return null;
        String synced = o.optString("syncedLyrics", "");
        if (Texts.isEmpty(synced)) return null;   // 没时间轴的不显示，交给下一个源
        LyricFetcher.Bundle bundle = new LyricFetcher.Bundle();
        bundle.lrc = synced;
        return bundle;
    }

    // ────────────────────────── 只取翻译 / 只取逐字 ──────────────────────────

    /**
     * 只要能翻译：主源不是网易云时也能拿到 tlyric。
     * mediaId 是纯数字先当网易云 id（带标题校验，避免串歌），否则按「标题 + 歌手」搜一次。
     */
    public static String tlyric(String title, String artist, long durationMs, String mediaId) {
        try {
            if (Texts.isNumeric(mediaId)) {
                LyricFetcher.Bundle b = byIdVerified(mediaId, title, true);
                if (b != null && !Texts.isEmpty(b.tlyric)) return b.tlyric;
            }

            for (String keyword : keywords(title, artist)) {
                String res = Net.get(String.format(NeteaseApi.SEARCH, Texts.enc(keyword)),
                        NeteaseApi.REFERER);
                if (Texts.isEmpty(res)) continue;

                JSONObject result = new JSONObject(res).optJSONObject("result");
                if (result == null) continue;
                JSONArray songs = result.optJSONArray("songs");
                if (songs == null || songs.length() == 0) continue;

                String id = pickBest(songs, title, artist, durationMs);
                if (id == null) continue;

                String tl = tlyricById(id);
                if (!Texts.isEmpty(tl)) {
                    Logs.d("netease tlyric ok -> id=" + id + " lines=" + tl.length());
                    return tl;
                }
            }
        } catch (Throwable t) {
            Logs.logw("netease tlyric failed", t);
        }
        return null;
    }

    private static String tlyricById(String id) {
        // 走完整的 byId（会补新版 / PC 接口），经典接口没译文时也能拿到
        LyricFetcher.Bundle b = byId(id, true);
        return b == null || Texts.isEmpty(b.tlyric) ? null : b.tlyric;
    }

    /** 只要逐字：按 id 依次试三个接口 */
    public static String yrcById(String id) {
        if (Texts.isEmpty(id)) return null;
        try {
            LyricFetcher.Bundle b = fetchLyric(NeteaseApi.LYRIC_V1, id, false);
            if (b != null && !Texts.isEmpty(b.yrc)) return b.yrc;

            b = fetchLyric(NeteaseApi.LYRIC_PC, id, false);
            if (b != null && !Texts.isEmpty(b.yrc)) return b.yrc;

            String res = Net.get(String.format(NeteaseApi.LYRIC, Texts.enc(id)),
                    NeteaseApi.REFERER);
            String y = sub(new JSONObject(res), "yrc");
            return Texts.isEmpty(y) ? null : y;
        } catch (Throwable t) {
            Logs.logw("netease yrcById failed", t);
            return null;
        }
    }

    /** 只要逐字：先搜索拿 id */
    public static String searchYrc(String title, String artist, long durationMs) {
        try {
            for (String keyword : keywords(title, artist)) {
                String res = Net.get(String.format(NeteaseApi.SEARCH, Texts.enc(keyword)),
                        NeteaseApi.REFERER);
                if (Texts.isEmpty(res)) continue;

                JSONObject result = new JSONObject(res).optJSONObject("result");
                if (result == null) continue;
                JSONArray songs = result.optJSONArray("songs");
                if (songs == null || songs.length() == 0) continue;

                String id = pickBest(songs, title, artist, durationMs);
                if (id == null) continue;

                String yrc = yrcById(id);
                if (!Texts.isEmpty(yrc)) return yrc;
            }
        } catch (Throwable t) {
            Logs.logw("netease searchYrc failed", t);
        }
        return null;
    }

    // ────────────────────────── 匹配 ──────────────────────────

    private static String[] keywords(String title, String artist) {
        return Texts.isEmpty(artist)
                ? new String[]{title}
                : new String[]{title + " " + artist, title};
    }

    private static LyricFetcher.Bundle parseLyric(String res, boolean withTranslation) {
        if (Texts.isEmpty(res)) return null;
        try {
            JSONObject root = new JSONObject(res);
            LyricFetcher.Bundle bundle = new LyricFetcher.Bundle();
            bundle.lrc = sub(root, "lrc");
            bundle.yrc = sub(root, "yrc");
            if (withTranslation) bundle.tlyric = sub(root, "tlyric");
            if (bundle.empty()) return null;
            return bundle;
        } catch (Throwable t) {
            Logs.logw("parse lyric json failed", t);
            return null;
        }
    }

    private static String sub(JSONObject o, String key) {
        JSONObject n = o.optJSONObject(key);
        return n == null ? null : n.optString("lyric", "");
    }

    /** 标题为主，歌手/时长校正；同名不同曲靠歌手和时长筛掉 */
    private static String pickBest(JSONArray songs, String title, String artist, long durationMs) {
        String t = Texts.norm(title);
        String a = Texts.norm(artist);

        String bestId = null;
        double bestScore = 0;

        for (int i = 0; i < songs.length(); i++) {
            JSONObject s = songs.optJSONObject(i);
            if (s == null) continue;

            double ts = Texts.similarity(t, Texts.norm(s.optString("name", "")));
            // 0.7 会卡掉「标题写法略有差异」的正确条目，保持在 0.5
            if (ts < 0.5) continue;

            double as = artistScore(a, s);

            long dur = s.optLong("duration", 0L);
            double ds = 0;
            if (durationMs > 0 && dur > 0) {
                long diff = Math.abs(dur - durationMs);
                if (diff < 2000) ds = 1.0;
                else if (diff < 5000) ds = 0.6;
                else if (diff < 15000) ds = 0.2;
            }

            // 只有歌手完全对不上、且时长也差很远，才算另一首
            if (!Texts.isEmpty(a) && as < 0.2 && ds < 0.6) continue;

            double score = ts * 2.0 + as * 1.2 + ds;
            if (score > bestScore) {
                bestScore = score;
                bestId = s.optString("id", null);
            }
        }
        return bestId;
    }

    /** 歌手名比对：包含关系也算高，不要被多歌手拼接的「/」拉低 */
    private static double artistScore(String normalizedArtist, JSONObject song) {
        if (Texts.isEmpty(normalizedArtist)) return 0.5;
        String an = Texts.norm(artistsName(song));
        if (an.isEmpty()) return 0;
        if (an.equals(normalizedArtist)) return 1.0;
        if (an.contains(normalizedArtist) || normalizedArtist.contains(an)) return 0.9;
        return Texts.similarity(normalizedArtist, an);
    }

    /** 取词前再核一次标题/歌手：搜索列表排第一不代表就是这首 */
    private static boolean verifyId(String id, String title, String artist) {
        try {
            String detail = Net.get(String.format(NeteaseApi.DETAIL, Texts.enc(id)),
                    NeteaseApi.REFERER);
            if (Texts.isEmpty(detail)) return true;      // 拿不到就不拦
            JSONArray arr = new JSONObject(detail).optJSONArray("songs");
            if (arr == null || arr.length() == 0) return true;
            JSONObject s = arr.optJSONObject(0);
            if (s == null) return true;

            String name = s.optString("name", "");
            double ts = Texts.similarity(Texts.norm(title), Texts.norm(name));
            double as = artistScore(Texts.norm(artist), s);
            boolean ok = ts >= 0.5 && (Texts.isEmpty(artist) || as >= 0.2);
            if (!ok) {
                Logs.d("netease id " + id + " 校验不过: [" + name + "] ts="
                        + String.format(Locale.ROOT, "%.2f", ts)
                        + " as=" + String.format(Locale.ROOT, "%.2f", as));
            }
            return ok;
        } catch (Throwable t) {
            return true;
        }
    }

    private static String artistsName(JSONObject song) {
        StringBuilder sb = new StringBuilder();
        JSONArray artists = song.optJSONArray("artists");
        if (artists != null) {
            for (int i = 0; i < artists.length(); i++) {
                JSONObject ar = artists.optJSONObject(i);
                if (ar != null) sb.append(ar.optString("name", "")).append('/');
            }
        }
        return sb.toString();
    }

    private static int countLines(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') n++;
        }
        return n;
    }
}
