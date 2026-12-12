package com.lyricpatch.source;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** LRC 时间轴解析：翻译对齐和逐字合成都靠它，时间错整个歌词就错。 */
public class TranslationSourceTest {

    private static List<String> lines(String text) {
        List<Long> t = new ArrayList<>();
        List<String> l = new ArrayList<>();
        TranslationSource.parse(text, t, l);
        return l;
    }

    @Test
    public void parse_basic() {
        List<Long> t = new ArrayList<>();
        List<String> l = new ArrayList<>();
        TranslationSource.parse("[00:01.00]第一行\n[00:02.5]第二行\n[00:03.123]第三行", t, l);
        assertEquals(3, l.size());
        assertEquals(1000L, (long) t.get(0));
        assertEquals(2500L, (long) t.get(1));
        assertEquals(3123L, (long) t.get(2));
        assertEquals("第一行", l.get(0));
        assertEquals("第三行", l.get(2));
    }

    @Test
    public void parse_multipleTagsTakesLast() {
        List<Long> t = new ArrayList<>();
        List<String> l = new ArrayList<>();
        TranslationSource.parse("[00:03][00:04]重复句", t, l);
        assertEquals(1, l.size());
        assertEquals(4000L, (long) t.get(0));
        assertEquals("重复句", l.get(0));
    }

    @Test
    public void parse_skipsLinesWithoutTag() {
        assertEquals(0, lines("没有时间轴的歌词").size());
        assertEquals(0, lines("文字在前[00:01]后面").size());
        assertEquals(1, lines("[00:01]有效").size());
        assertEquals(0, lines("").size());
    }

    @Test
    public void parse_fractionLengths() {
        List<Long> t = new ArrayList<>();
        List<String> l = new ArrayList<>();
        TranslationSource.parse("[00:01.5]a\n[00:01.05]b\n[00:01.005]c", t, l);
        assertEquals(1500L, (long) t.get(0));
        assertEquals(1050L, (long) t.get(1));
        assertEquals(1005L, (long) t.get(2));
        assertTrue(l.size() == 3);
    }

    @Test
    public void synth_needsAtLeastTwoLines() {
        assertNull(WordTiming.synth("[00:01]只有一行"));
        assertNull(WordTiming.synth(null));
    }
}
