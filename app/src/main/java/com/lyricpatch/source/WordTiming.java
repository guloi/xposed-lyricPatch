package com.lyricpatch.source;

import java.util.ArrayList;
import java.util.List;

import com.lyricpatch.core.Texts;

/**
 * 没拿到真逐字歌词时，按行时间轴合成一份逐字数据，让状态栏至少有动画。
 *
 * 输出格式必须和 ROM 的 LyricResponseParser#parseYrc 完全一致：
 *   [行开始ms,行时长ms](词开始ms,词时长ms,0)词...
 *   行正则 \[(\d+),(\d+)\](.*)，词正则 \((\d+),(\d+),\d+\)([^\(]*)
 * 且同一行所有词拼起来必须原样等于该行原文（ROM 用 words 拼出 cue.text）。
 */
public final class WordTiming {

    /**
     * 每个字重单位大约唱多久，用来给「长间奏」封顶。
     * 给得比正常语速宽：正常两行之间的时间照旧用，只有明显是间奏的空档才截断，
     * 否则会把唱得慢的长音提前掐掉。
     */
    private static final long MS_PER_WEIGHT = 600L;
    /** 封顶下限：再短的句子也要留够 2.4 秒，避免高亮一闪而过 */
    private static final long MIN_LINE_MS = 2400L;
    /** 一行最多给多久（最后一行没有下一行时间时兜底） */
    private static final long MAX_LINE_MS = 12000L;

    private WordTiming() {
    }

    /** @return 合成的 yrc 文本；行数不足/内容空返回 null */
    public static String synth(String lrc) {
        if (Texts.isEmpty(lrc)) return null;

        List<Long> times = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        TranslationSource.parse(lrc, times, texts);
        if (texts.size() < 2) return null;

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < texts.size(); i++) {
            long begin = Math.max(0L, times.get(i));
            long end = i + 1 < texts.size() ? times.get(i + 1) : begin + 5000L;

            List<String> words = split(texts.get(i));
            if (words.isEmpty() || !hasSung(words)) continue;

            int total = 0;
            for (String w : words) total += weight(w);
            if (total <= 0) continue;

            long dur = end - begin;
            if (dur < 600L) dur = 600L;
            // 间奏里的长行别被拉成几十秒：按字重封顶，唱完就停在整句高亮，等下一行接上
            long cap = Math.max(MIN_LINE_MS, (long) total * MS_PER_WEIGHT);
            if (dur > cap) dur = cap;
            if (dur > MAX_LINE_MS) dur = MAX_LINE_MS;

            sb.append('[').append(begin).append(',').append(dur).append(']');
            long cursor = begin;
            for (String w : words) {
                long wd = Math.max(40L, dur * weight(w) / total);
                sb.append('(').append(cursor).append(',').append(wd).append(",0)").append(w);
                cursor += wd;
            }
            sb.append('\n');
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 至少有一个能“唱”的字：纯标点、纯音符行不合成 */
    private static boolean hasSung(List<String> words) {
        for (String w : words) {
            for (int i = 0; i < w.length(); ) {
                int cp = w.codePointAt(i);
                if (Character.isLetterOrDigit(cp)) return true;
                i += Character.charCount(cp);
            }
        }
        return false;
    }

    /** 中文/假名按字切，拉丁按词切，空格单独成词 */
    private static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder latin = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (isCjk(c)) {
                flush(out, latin);
                out.add(String.valueOf(c));
            } else if (c == ' ') {
                flush(out, latin);
                out.add(" ");
            } else {
                latin.append(c);
            }
        }
        flush(out, latin);
        return out;
    }

    private static void flush(List<String> out, StringBuilder latin) {
        if (latin.length() > 0) {
            out.add(latin.toString());
            latin.setLength(0);
        }
    }

    private static boolean isCjk(char c) {
        return (c >= '\u4E00' && c <= '\u9FFF') || (c >= '\u3040' && c <= '\u30FF');
    }

    private static int weight(String w) {
        if (w.isEmpty()) return 0;
        char c = w.charAt(0);
        if (isCjk(c)) return 2;
        if (c == ' ') return 1;
        return Math.max(1, w.length());
    }
}
