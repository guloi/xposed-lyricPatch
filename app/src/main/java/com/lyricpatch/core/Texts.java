package com.lyricpatch.core;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.lyricpatch.lib.ConfKeys;

/**
 * 纯文本工具：归一化、相似度、语言判断、包名过滤。
 * 这里不碰 Android API，方便直接跑单元测试（见 TextsTest）。
 */
public final class Texts {

    private static final Pattern PARENS = Pattern.compile("\\([^)]*\\)");
    private static final Pattern BRACKETS = Pattern.compile("\\[[^\\]]*\\]");
    private static final Pattern DESCRIPTORS = Pattern.compile(
            "(?i)\\b(feat|ft|featuring|remix|version|live|cover|"
                    + "instrumental|inst)\\b\\.?");
    private static final Pattern PUNCTUATION = Pattern.compile(
            "[-－—~·,，、。!！?？'\"“”‘’/\\\\|&＋+*=]");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern LINE_BREAK = Pattern.compile("\\r?\\n");

    private Texts() {
    }

    public static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    public static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    /** 截断 + 把换行拍平，logcat 一行看得完 */
    public static String brief(String s, int max) {
        if (s == null) return "";
        String flat = s.replace('\n', ' ').replace('\r', ' ');
        return flat.length() <= max ? flat : flat.substring(0, max) + "…";
    }

    /** 按 CRLF / LF 拆行，默认丢掉末尾空行；避免每个解析器重复编译正则。 */
    public static String[] lines(String s) {
        return s == null ? new String[0] : LINE_BREAK.split(s);
    }

    /** 保留末尾空行的版本，给逐字时间轴这类需要原样保留行的解析器用。 */
    public static String[] linesKeepEmpty(String s) {
        return s == null ? new String[0] : LINE_BREAK.split(s, -1);
    }

    /**
     * 粗归一化：全角转半角、去掉括号内容与 feat/live/remix 这类修饰、
     * 再去掉标点和空白，只留下歌名主体。
     */
    public static String norm(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.ROOT)
                .replace('（', '(').replace('）', ')')
                .replace('【', '[').replace('】', ']')
                .replace('：', ':').replace('　', ' ');
        t = PARENS.matcher(t).replaceAll(" ");
        t = BRACKETS.matcher(t).replaceAll(" ");
        t = DESCRIPTORS.matcher(t).replaceAll(" ");
        t = PUNCTUATION.matcher(t).replaceAll(" ");
        return SPACES.matcher(t).replaceAll("");
    }

    /**
     * 粗判“歌词本身就是中文”。
     * 出现假名一律当日文；没有假名、汉字够多且明显多于拉丁字母才当中文。
     * 中文歌去翻译源里搜很容易把同名歌的译文错贴上来，所以这里要保守。
     */
    public static boolean looksChinese(String s) {
        if (isEmpty(s)) return false;

        int cjk = 0;
        int kana = 0;
        int latin = 0;
        int n = Math.min(s.length(), 4000);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c >= '\u3040' && c <= '\u30FF') {
                kana++;
            } else if (c >= '\u4E00' && c <= '\u9FFF') {
                cjk++;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                latin++;
            }
        }
        if (kana > 0) return false;
        return cjk >= 8 && cjk > latin * 2;
    }

    /**
     * 这个 App 的音乐要不要处理。
     *  - 白名单非空：只处理名单内的
     *  - 黑名单非空：名单内一律跳过
     *  - 拿不到包名：没配白名单才放行（否则等于绕过白名单）
     */
    public static boolean pkgAllowed(String pkg) {
        List<String> white = Conf.getList(ConfKeys.APP_WHITELIST);
        List<String> black = Conf.getList(ConfKeys.APP_BLACKLIST);

        if (isEmpty(pkg)) {
            // 拿不到包名：只配了黑名单时没法比对，放行；配了白名单就按“不在名单”处理
            return white.isEmpty();
        }
        // 黑名单优先：命中就跳过，和白名单有没有配无关
        if (!black.isEmpty() && pkgMatches(black, pkg)) return false;
        if (!white.isEmpty()) return pkgMatches(white, pkg);
        return true;
    }

    /** 支持完整包名或前缀；例：tv.danmaku 能盖住 tv.danmaku.bili */
    private static boolean pkgMatches(List<String> list, String pkg) {
        for (String raw : list) {
            String entry = raw.trim();
            if (entry.isEmpty()) continue;
            if (pkg.equals(entry) || pkg.startsWith(entry)) return true;
        }
        return false;
    }

    /** 纯数字：mediaId 能不能直接当歌曲 id */
    public static boolean isNumeric(String s) {
        if (isEmpty(s)) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    /** 0~1 的相似度：相等 1，互相包含 0.92，其余按编辑距离 */
    public static double similarity(String a, String b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1.0;
        if (a.contains(b) || b.contains(a)) return 0.92;
        int d = levenshtein(a, b);
        return 1.0 - (double) d / Math.max(a.length(), b.length());
    }

    public static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[b.length()];
    }
}
