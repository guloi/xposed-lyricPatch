package com.lyricpatch.source;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** TTML 解析：行/逐字/翻译/偏移。改错了状态栏会没逐字或不显示翻译。 */
public class TtmlTest {

    private static final String XML = "<tt><body><div>"
            + "<p begin=\"12.3\" end=\"15.6\">"
            + "<span begin=\"12.3\" end=\"13.0\">あ</span>"
            + "<span begin=\"13.0\" end=\"13.4\">の</span>"
            + "<span ttm:role=\"x-translation\">那天</span>"
            + "<span ttm:role=\"x-bg\">(哼唱)</span>"
            + "</p>"
            + "<p begin=\"16.0\" end=\"19.0\">"
            + "<span begin=\"16.0\" end=\"17.0\">君</span>"
            + "</p>"
            + "</div></body></tt>";

    @Test
    public void time_parsesAllForms() {
        assertEquals(12345L, Ttml.time("12.345"));
        assertEquals(12345L, Ttml.time("00:00:12.345"));
        assertEquals(62500L, Ttml.time("1:02.5"));
        assertEquals(1500L, Ttml.time("1.5s"));
        assertEquals(250L, Ttml.time("250ms"));
        assertEquals(120000L, Ttml.time("2m"));
        assertEquals(-1L, Ttml.time("abc"));
        assertEquals(-1L, Ttml.time(""));
    }

    @Test
    public void parse_linesWordsTranslation() {
        LyricFetcher.Bundle b = Ttml.parse(XML, true, 0);
        assertNotNull(b);
        assertEquals("[00:12.300]あの\n[00:16.000]君\n", b.lrc);
        assertEquals("[12300,3300](12300,700,0)あ(13000,400,0)の\n"
                + "[16000,3000](16000,1000,0)君\n", b.yrc);
        // 背景人声不进逐字，翻译单独成行
        assertEquals("[00:12.300]那天\n", b.tlyric);
        assertTrue(b.yrc.indexOf("(哼唱)") < 0);
    }

    @Test
    public void parse_withoutTranslation() {
        LyricFetcher.Bundle b = Ttml.parse(XML, false, 0);
        assertNotNull(b);
        assertNull(b.tlyric);
    }

    @Test
    public void parse_appliesOffset() {
        LyricFetcher.Bundle b = Ttml.parse(XML, true, 500);
        assertNotNull(b);
        assertEquals("[00:12.800]あの\n[00:16.500]君\n", b.lrc);
        // 行时长不变，逐字整体后移 500ms
        assertTrue(b.yrc.startsWith("[12800,3300](12800,700,0)あ(13500,400,0)の"));
    }

    @Test
    public void parse_skipsLinesWithoutSpans() {
        String xml = "<tt><p begin=\"1.0\" end=\"2.0\">标题</p>"
                + "<p begin=\"3.0\" end=\"4.0\"><span>词</span></p></tt>";
        LyricFetcher.Bundle b = Ttml.parse(xml, false, 0);
        assertNotNull(b);
        assertEquals(1, b.lrc.split("\n").length);
    }

    @Test
    public void parse_emptyReturnsNull() {
        assertNull(Ttml.parse("", true, 0));
        assertNull(Ttml.parse("<tt></tt>", true, 0));
    }

    @Test
    public void parse_keepsSpacesAndSkipsAuxiliaryRoles() {
        String xml = "<tt xmlns:ttm=\"http://www.w3.org/ns/ttml#metadata\"><body><div>"
                + "<p begin=\"1.0\" end=\"3.0\">"
                + "<span begin=\"1.0\" end=\"1.5\">Hello </span>"
                + "<span begin=\"1.5\" end=\"2.0\">world</span>"
                + "<span begin=\"2.0\" end=\"2.5\">!</span>"
                + "<span ttm:role=\"x-roman\">Hello world!</span>"
                + "<span ttm:role=\"x-translation\">你好世界</span>"
                + "</p></div></body></tt>";
        LyricFetcher.Bundle b = Ttml.parse(xml, true, 0);
        assertNotNull(b);
        assertEquals("[00:01.000]Hello world!\n", b.lrc);
        assertEquals("[1000,2000](1000,500,0)Hello (1500,500,0)world(2000,500,0)!\n", b.yrc);
        assertEquals("[00:01.000]你好世界\n", b.tlyric);
    }

    @Test
    public void parse_handlesNestedContainersAndBackgroundSubtree() {
        String xml = "<tt><p begin=\"2.0\" end=\"4.0\">"
                + "<span><span begin=\"2.0\" end=\"2.5\">A</span>"
                + "<span begin=\"2.5\" end=\"3.0\">B</span></span>"
                + "<span ttm:role=\"x-bg\"><span begin=\"3.0\" end=\"3.5\">(background)</span></span>"
                + "</p></tt>";
        LyricFetcher.Bundle b = Ttml.parse(xml, false, 0);
        assertNotNull(b);
        assertEquals("[00:02.000]AB\n", b.lrc);
        assertEquals("[2000,2000](2000,500,0)A(2500,500,0)B\n", b.yrc);
        assertNull(b.tlyric);
    }

    @Test
    public void parse_fillsMissingEnds() {
        String xml = "<tt><p begin=\"1.0\">"
                + "<span begin=\"1.0\">A</span>"
                + "<span begin=\"1.5\">B</span>"
                + "</p></tt>";
        LyricFetcher.Bundle b = Ttml.parse(xml, false, 0);
        assertNotNull(b);
        assertEquals("[1000,700](1000,500,0)A(1500,200,0)B\n", b.yrc);
    }

    @Test
    public void parse_lineEndFollowsLastWord() {
        String xml = "<tt><p begin=\"1.0\">"
                + "<span begin=\"1.0\" end=\"2.5\">A</span>"
                + "</p></tt>";
        LyricFetcher.Bundle b = Ttml.parse(xml, false, 0);
        assertNotNull(b);
        assertEquals("[1000,1500](1000,1500,0)A\n", b.yrc);
    }

    @Test
    public void parse_usesDurWhenEndMissing() {
        String xml = "<tt><p begin=\"1.0\" dur=\"2s\">"
                + "<span begin=\"1.0\" dur=\"500ms\">A</span>"
                + "</p></tt>";
        LyricFetcher.Bundle b = Ttml.parse(xml, false, 0);
        assertNotNull(b);
        assertEquals("[1000,2000](1000,500,0)A\n", b.yrc);
    }
}
