package com.lyricpatch.source;

import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.lyricpatch.core.Conf;
import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Texts;
import com.lyricpatch.lib.ConfKeys;
import com.lyricpatch.lib.Providers;

/**
 * 源调度 + 结果缓存。
 *
 * 一次取词 = 并行问所有源，再按 providers 的配置顺序挑第一个有结果的：
 * 慢的源不会挡住快的，顺序优先级又保留。
 */
public final class LyricFetcher {

    /** 原始歌词文本包，解析交给 SystemUI 自己的 LyricResponseParser */
    public static final class Bundle {
        public String lrc;
        public String tlyric;
        public String yrc;

        boolean empty() {
            return Texts.isEmpty(lrc) && Texts.isEmpty(yrc);
        }
    }

    private static final class Entry {
        final Bundle bundle;
        final long expireAt;

        Entry(Bundle bundle, long expireAt) {
            this.bundle = bundle;
            this.expireAt = expireAt;
        }
    }

    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
    private static final int CACHE_MAX = 128;

    private static final long OK_TTL = 6L * 3600 * 1000;
    /**
     * 没取到只缓 30 秒。
     * 以前是 10 分钟：网络抖一下就把整首歌标成“没词”，之后无论怎么换歌、重试都直接吃缓存，
     * 表现就是“很难取到词”。
     */
    private static final long MISS_TTL = 30L * 1000;

    /** 一次取词的等待上限；超时就先用已经拿到的结果 */
    private static final long FIRST_WAIT_MS = 4000L;
    /** 第一个源命中后，再给别的源留一点收尾时间（高优先级的源可能稍慢） */
    private static final long TAIL_WAIT_MS = 250L;

    /** 取词失败后重试次数（不含第一次），以及每次重试的等待上限 */
    private static final int RETRY_TIMES = 3;
    private static final long RETRY_WAIT_MS = 1500L;

    /** 伪 provider：mediaId 当网易云 id 直取（跟其他源一起并行） */
    private static final String ID_PROVIDER = "@id";

    private static final Pattern WORD_TAG =
            Pattern.compile("\\(\\d+,\\s*\\d+,\\s*-?\\d+\\)");

    private static final ExecutorService FETCH_EXEC = Executors.newFixedThreadPool(4, runnable -> {
        Thread t = new Thread(runnable, "LyricPatch-fetch");
        t.setDaemon(true);
        return t;
    });

    /**
     * SystemUI 设置里填的“状态栏歌词源”（; 分隔的 http base），由模块的
     * LyricSourceFactory#create hook 传进来。
     *
     * 音理 / lyricon 这类 App 会把自己的本地 HTTP 服务写进这个设置，
     * 而 ROM 自带的 HttpLyricSource 只读 lrc/tlyric，会把 yrc（逐字）丢掉；
     * 我们自己再请求一遍就能把 yrc 完整拿到。
     */
    private static volatile String sUpstream;

    private LyricFetcher() {
    }

    public static void setUpstream(String setting) {
        sUpstream = setting;
    }

    /** 配置变化后清掉结果缓存，避免新设置仍读到旧配置取回的结果 */
    public static void clearCache() {
        CACHE.clear();
    }

    // ────────────────────────── 取词 ──────────────────────────

    public static Bundle resolve(String title, String artist, String album, long durationMs,
                                 String packageName, String mediaId) {
        boolean withTranslation = Conf.bool(ConfKeys.TRANSLATION, true);

        List<String> configured = Conf.getList(ConfKeys.PROVIDERS, "netease", "lrclib");
        List<String> chain = new ArrayList<>();
        // 设置里填的 base（通常是音理/lyricon 的本地服务）优先，因为它们可能带 yrc
        if (!Texts.isEmpty(sUpstream)) {
            for (String part : sUpstream.split(";")) {
                String provider = part.trim();
                if (!provider.isEmpty()) chain.add(provider);
            }
            Logs.d("upstream first: " + sUpstream);
        }
        for (String provider : configured) {
            if (!provider.isEmpty() && !chain.contains(provider)) chain.add(provider);
        }
        String key = cacheKey(title, artist, album, durationMs, withTranslation, chain.toString());
        long now = System.currentTimeMillis();
        Entry cached = CACHE.get(key);
        if (cached != null && cached.expireAt > now) return cached.bundle;

        List<String> providers = new ArrayList<>();
        // mediaId 是纯数字时，“按 id 直取”也当一个候选并行跑，不再串行地先等它
        if (Texts.isNumeric(mediaId)) providers.add(ID_PROVIDER);
        for (String provider : chain) {
            if (!providers.contains(provider)) providers.add(provider);
        }

        // 一次没取到不直接放弃：网络抖一下、某个源临时抽风都很常见，重试 3 次再算“没词”。
        // 第一次等满 4 秒；重试只等 1.5 秒，避免把状态栏拖太久。
        Bundle bundle = null;
        for (int attempt = 0; attempt <= RETRY_TIMES; attempt++) {
            if (attempt > 0) {
                Logs.d("fetch retry " + attempt + "/" + RETRY_TIMES + ": " + title);
                try {
                    Thread.sleep(180L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            bundle = fetchFirst(providers, title, artist, album, durationMs,
                    packageName, mediaId, withTranslation,
                    attempt == 0 ? FIRST_WAIT_MS : RETRY_WAIT_MS);
            if (bundle != null && bundle.empty()) bundle = null;
            if (bundle != null) break;
        }

        if (bundle != null && bundle.empty()) bundle = null;

        // 有些源（yrc 尤其）会把歌名当第一句，直接显示就是错的
        if (bundle != null) {
            if (Logs.isDebug()) {
                Logs.d("lyric head: lrc=«" + firstLine(bundle.lrc)
                        + "» yrc=«" + firstLine(bundle.yrc) + "»");
            }
            dropTitleLine(bundle, title);
        }

        // 中文歌词不去要翻译（设置里可以关）。只清 tlyric，不动歌词本身。
        if (bundle != null
                && Conf.bool(ConfKeys.SKIP_TRANSLATION_FOR_CHINESE, true)
                && isAlmostAllChinese(!Texts.isEmpty(bundle.lrc) ? bundle.lrc : bundle.yrc)) {
            bundle.tlyric = null;
        }

        // yrc 字段非空 ≠ 真逐字：有些源把纯行级歌词塞进 yrc，要看有没有 (起,长,0) 词标签。
        // 增强 LRC / Lyricify Syllable 自带词级时间，识别到就直接转成 yrc（真逐字）。
        if (bundle != null && !hasWordTags(bundle.yrc)
                && Conf.bool(ConfKeys.PARSE_WORD_FORMATS, true)) {
            String rawForm = !Texts.isEmpty(bundle.lrc) ? bundle.lrc : bundle.yrc;
            WordFormats.Result fmt = WordFormats.convert(rawForm);
            if (fmt != null) {
                bundle.lrc = fmt.lrc;
                bundle.yrc = fmt.yrc;
                Logs.d("word format -> yrc: " + title);
            }
        }

        // 中文歌词不需要翻译：丢掉源里自带的 tlyric，也不再去翻译源搜。
        // 中文歌去搜翻译源，很容易把同名/近似歌的 tlyric 错贴到正确歌词上。
        String langSample = null;
        boolean skipTranslation = false;
        if (bundle != null && Conf.bool(ConfKeys.SKIP_TRANSLATION_FOR_CHINESE, true)) {
            langSample = Texts.isEmpty(bundle.lrc) ? bundle.yrc : bundle.lrc;
            skipTranslation = Texts.looksChinese(langSample);
            if (Logs.isDebug()) {
                Logs.d("lang: chinese=" + skipTranslation + " sample="
                        + (langSample == null ? "null" : langSample.length())
                        + " (lrc=" + (bundle.lrc == null ? 0 : bundle.lrc.length())
                        + " yrc=" + (bundle.yrc == null ? 0 : bundle.yrc.length()) + ")");
            }
        }
        if (skipTranslation && !Texts.isEmpty(bundle.tlyric)) {
            Logs.d("中文歌词，丢弃源自带 tlyric: " + title);
            bundle.tlyric = null;
        }

        // 翻译单独兜底：主源没带 tlyric 时，按 translation_providers 再要一份
        if (bundle != null && withTranslation && !skipTranslation
                && Texts.isEmpty(bundle.tlyric)) {
            try {
                String aligned = TranslationSource.resolve(title, artist, album, durationMs,
                        packageName, mediaId, bundle.lrc);
                if (!Texts.isEmpty(aligned)) bundle.tlyric = aligned;
            } catch (Throwable t) {
                Logs.logw("tlyric fallback failed", t);
            }
        }

        boolean hasYrc = bundle != null && hasWordTags(bundle.yrc);
        if (hasYrc) {
            Logs.d("already has word timing: " + bundle.yrc.length() + " chars, cues≈"
                    + countLines(bundle.yrc));
        }

        // 还是没有真逐字？去酷狗要（KRC，只吃真数据，不算）
        if (bundle != null && !hasYrc && !Texts.isEmpty(bundle.lrc)
                && Conf.bool(ConfKeys.KUGOU_WORD_TIMING, true)) {
            try {
                Bundle kg = Kugou.fetch(title, artist, durationMs);
                if (kg != null && !Texts.isEmpty(kg.yrc)) {
                    int mine = countLines(bundle.lrc);
                    int theirs = countLines(kg.lrc);
                    // 行数差太多就不能用：说明搜到的不是同一个录音，强行套会串词
                    if (mine > 0 && theirs > 0
                            && theirs >= mine * 0.8 && theirs <= mine * 1.2) {
                        bundle.yrc = kg.yrc;
                        if (Texts.isEmpty(bundle.lrc) && !Texts.isEmpty(kg.lrc)) bundle.lrc = kg.lrc;
                        Logs.d("kugou word timing: " + title + " lines=" + theirs);
                    } else {
                        Logs.d("kugou word timing 行数不符，放弃: mine=" + mine
                                + " kugou=" + theirs);
                    }
                }
            } catch (Throwable t) {
                Logs.logw("kugou word timing failed", t);
            }
        }

        // 还是没有逐字？用行时间轴合成一份，让状态栏至少有卡拉OK动画。
        // SYNTH_WORD_TIMING 与「本地估算逐字」任一打开都算。
        if (bundle != null && !hasWordTags(bundle.yrc) && !Texts.isEmpty(bundle.lrc)
                && (Conf.bool(ConfKeys.SYNTH_WORD_TIMING, false)
                    || Conf.bool(ConfKeys.ESTIMATE_WORD_TIMING, false))) {
            String yrc = WordTiming.synth(bundle.lrc);
            if (yrc != null) {
                bundle.yrc = yrc;
                Logs.d("synth word timing: " + title);
            }
        }

        if (bundle != null) bundle.yrc = applyWordOffset(bundle.yrc);

        CACHE.put(key, new Entry(bundle, now + (bundle == null ? MISS_TTL : OK_TTL)));
        if (CACHE.size() > CACHE_MAX) CACHE.clear();
        return bundle;
    }

    /** 只要逐字（不换歌词）：TTML（可选）→ 网易云 → 酷狗 */
    public static String wordTimingOnly(String title, String artist, long durationMs,
                                        String mediaId) {
        String yrc = null;

        // 优先 TTML：先问支持 TTML 的 HTTP 源（音理 / ler），拿到的是真逐字
        if (Conf.bool(ConfKeys.PREFER_TTML, true) && !Texts.isEmpty(sUpstream)) {
            for (String base : sUpstream.split(";")) {
                if (Texts.isEmpty(base)) continue;
                try {
                    Bundle ttml = HttpSource.fetch(base.trim(), title, artist, null,
                            durationMs, null, mediaId, false);
                    if (ttml != null && hasWordTags(ttml.yrc)) {
                        Logs.d("wordTimingOnly: TTML 命中 " + title);
                        return applyWordOffset(ttml.yrc);
                    }
                } catch (Throwable t) {
                    Logs.logw("wordTimingOnly ttml failed", t);
                }
            }
        }

        try {
            if (Texts.isNumeric(mediaId)) yrc = Netease.yrcById(mediaId);
            if (Texts.isEmpty(yrc)) yrc = Netease.searchYrc(title, artist, durationMs);
        } catch (Throwable t) {
            Logs.logw("netease wordTimingOnly failed", t);
        }
        if (!Texts.isEmpty(yrc) && hasWordTags(yrc)) {
            Logs.d("wordTimingOnly: netease 命中 " + title + " (" + yrc.length() + " chars)");
            return applyWordOffset(yrc);
        }

        try {
            Bundle kg = Kugou.fetch(title, artist, durationMs);
            if (kg != null && hasWordTags(kg.yrc)) {
                Logs.d("wordTimingOnly: kugou 命中 " + title);
                return applyWordOffset(kg.yrc);
            }
        } catch (Throwable t) {
            Logs.logw("kugou wordTimingOnly failed", t);
        }

        Logs.d("wordTimingOnly: 未命中 " + title + " / " + artist);
        return null;
    }

    // ────────────────────────── 调度 ──────────────────────────

    /** 单个源取一次；异常一律当没命中，不让一个源拖垮整轮 */
    private static Bundle fetchOne(String provider, String title, String artist, String album,
                                   long durationMs, String packageName, String mediaId,
                                   boolean withTranslation) {
        try {
            if (ID_PROVIDER.equals(provider)) {
                return Netease.byIdVerified(mediaId, title, withTranslation);
            }
            if (Providers.isNetease(provider)) {
                return Netease.search(title, artist, durationMs, withTranslation);
            }
            if (Providers.isLrcLib(provider)) {
                return Netease.lrcLib(title, artist, album, durationMs);
            }
            if (Providers.isQQ(provider)) {
                return QQMusic.search(title, artist, durationMs, withTranslation);
            }
            if (Providers.isKugou(provider)) {
                return Kugou.fetch(title, artist, durationMs);
            }
            if (Providers.isHttp(provider)) {
                return HttpSource.fetch(provider, title, artist, album, durationMs,
                        packageName, mediaId, withTranslation);
            }
            Logs.w("unknown provider: " + provider);
        } catch (Throwable t) {
            Logs.logw("provider " + provider + " failed", t);
        }
        return null;
    }

    /**
     * 同时问所有源；拿到第一个结果后再等 250ms 收尾，
     * 让优先级更高的源也有机会补进来，最后按原顺序取第一个非空。
     */
    private static Bundle fetchFirst(List<String> providers, String title, String artist,
                                     String album, long durationMs, String packageName,
                                     String mediaId, boolean withTranslation,
                                     long waitMs) {
        if (providers.isEmpty()) return null;

        final Map<String, Bundle> got = new ConcurrentHashMap<>();
        CompletionService<String> cs = new ExecutorCompletionService<>(FETCH_EXEC);
        for (String provider : providers) {
            cs.submit(() -> {
                long start = SystemClock.uptimeMillis();
                Bundle b = fetchOne(provider, title, artist, album, durationMs,
                        packageName, mediaId, withTranslation);
                long cost = SystemClock.uptimeMillis() - start;
                if (b != null && !b.empty()) {
                    got.put(provider, b);
                    if (Logs.isDebug()) Logs.d("source " + provider + ": hit " + cost + "ms");
                } else if (Logs.isDebug()) {
                    Logs.d("source " + provider + ": miss " + cost + "ms");
                }
                return provider;
            });
        }

        long deadline = SystemClock.uptimeMillis() + waitMs;
        long firstOkAt = 0L;
        int done = 0;
        while (done < providers.size()) {
            long now = SystemClock.uptimeMillis();
            long limit = firstOkAt > 0L
                    ? Math.min(deadline, firstOkAt + TAIL_WAIT_MS) : deadline;
            long left = limit - now;
            if (left <= 0L) break;
            Future<String> f;
            try {
                f = cs.poll(left, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            if (f == null) break;
            done++;
            try {
                f.get();
            } catch (Throwable ignored) {
                // fetchOne 已经自己吞过异常了
            }
            if (firstOkAt == 0L && !got.isEmpty()) firstOkAt = SystemClock.uptimeMillis();
        }

        for (String provider : providers) {
            Bundle b = got.get(provider);
            if (b != null) return b;
        }
        return null;
    }

    // ────────────────────────── 小工具 ──────────────────────────

    /**
     * 缓存键。
     * 翻译 / 逐字相关的开关都会改变取词结果，必须进 key：
     * 否则刚打开「补逐字 / 酷狗逐字」，还得等 6 小时缓存过期才生效。
     */
    private static String cacheKey(String title, String artist, String album, long durationMs,
                                   boolean withTranslation, String order) {
        return title + '\0' + artist + '\0' + album + '\0' + durationMs
                + '\0' + withTranslation
                + '\0' + order
                + '\0' + Conf.getList(ConfKeys.TRANSLATION_PROVIDERS).toString()
                + '\0' + Conf.bool(ConfKeys.PARSE_WORD_FORMATS, true)
                + '\0' + Conf.bool(ConfKeys.KUGOU_WORD_TIMING, true)
                + '\0' + Conf.bool(ConfKeys.PREFER_TTML, true)
                + '\0' + Conf.bool(ConfKeys.SYNTH_WORD_TIMING, false)
                + '\0' + Conf.bool(ConfKeys.ESTIMATE_WORD_TIMING, false)
                + '\0' + Conf.getInt(ConfKeys.WORD_TIMING_OFFSET, 0)
                + '\0' + (sUpstream == null ? "" : sUpstream);
    }

    /** 逐字偏移对所有来源生效；真实逐字才需要平移，纯行级内容不动。 */
    private static String applyWordOffset(String yrc) {
        if (Texts.isEmpty(yrc) || !hasWordTags(yrc)) return yrc;
        int offset = Conf.getInt(ConfKeys.WORD_TIMING_OFFSET, 0);
        return offset == 0 ? yrc : WordTiming.shift(yrc, offset);
    }

    /** 真的几乎是中文才返回 true：假名占比 < 5%，且汉字占比 ≥ 60% */
    private static boolean isAlmostAllChinese(String text) {
        if (Texts.isEmpty(text)) return false;
        int han = 0;
        int kana = 0;
        int letters = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x4E00 && c <= 0x9FFF) {
                han++;
            } else if (c >= 0x3040 && c <= 0x30FF) {
                kana++;
            } else if (Character.isLetter(c)) {
                letters++;
            }
        }
        int total = han + kana + letters;
        return total > 0 && kana * 20 <= total && han * 5 >= total * 3;
    }

    private static String firstLine(String text) {
        if (Texts.isEmpty(text)) return "-";
        int nl = text.indexOf('\n');
        return nl < 0 ? text : text.substring(0, nl);
    }

    /** 去掉行首时间戳和 yrc 的逐字标签，只剩正文 */
    private static String lineBody(String line) {
        int close = line.lastIndexOf(']');
        String body = close >= 0 ? line.substring(close + 1) : line;
        int i = 0;
        while (i < body.length() && body.charAt(i) == '(') {
            int end = body.indexOf(')', i);
            if (end < 0) break;
            i = end + 1;
        }
        return body.substring(i).trim();
    }

    /** 有些源第一行是歌名，丢掉，免得第一句显示成标题 */
    private static void dropTitleLine(Bundle bundle, String title) {
        String normalized = Texts.norm(title);
        if (Texts.isEmpty(normalized)) return;
        bundle.yrc = dropTitleLineIf(bundle.yrc, normalized);
        bundle.lrc = dropTitleLineIf(bundle.lrc, normalized);
    }

    /**
     * 首行像歌名就删掉。
     * 网易云回的 yrc 开头经常是「歌名」或者「歌名 - 歌手」，不完全相等，所以三段判断都上。
     */
    private static String dropTitleLineIf(String text, String normalizedTitle) {
        if (Texts.isEmpty(text)) return text;
        int nl = text.indexOf('\n');
        String first = nl < 0 ? text : text.substring(0, nl);
        String body = lineBody(first);
        // 空行不动，ROM 自己会跳过
        if (body.isEmpty()) return text;

        String normalized = Texts.norm(body);
        double score = Texts.similarity(normalized, normalizedTitle);
        boolean same = normalized.equals(normalizedTitle)
                // 容一点尾巴（「 - Artist」「【】」之类）
                || (normalized.contains(normalizedTitle)
                && normalized.length() - normalizedTitle.length() <= 12)
                || score >= 0.85f;
        if (!same) return text;

        Logs.d("drop title line: «" + body + "» score="
                + String.format(Locale.ROOT, "%.2f", score));
        return nl < 0 ? "" : text.substring(nl + 1);
    }

    /** yrc 里到底有没有真正的词标签 (起,长,0) */
    private static boolean hasWordTags(String yrc) {
        if (Texts.isEmpty(yrc)) return false;
        return WORD_TAG.matcher(yrc).find();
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
