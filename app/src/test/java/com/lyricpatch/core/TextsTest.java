package com.lyricpatch.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Texts 的纯逻辑单测：归一化 / 相似度 / 中文判断。
 * 这些函数决定了“搜哪首歌、要不要请求翻译”，改错了会串歌，必须锁住。
 */
public class TextsTest {

    @Test
    public void norm_stripsBracketsAndMarks() {
        assertEquals("晴天", Texts.norm("晴天"));
        assertEquals("晴天", Texts.norm("晴天（Live）"));
        assertEquals("晴天", Texts.norm("晴天 [Remastered 2020]"));
        assertEquals("hello", Texts.norm("Hello (feat. Someone)"));
        // 破折号、空格、标点都要吃掉（歌手名本身会保留）
        assertEquals("告白气球周杰伦", Texts.norm("告白气球 - 周杰伦"));
        assertEquals("abc", Texts.norm("A B C"));
    }

    @Test
    public void similarity_scores() {
        assertEquals(1.0, Texts.similarity("abc", "abc"), 0.0001);
        assertEquals(0.92, Texts.similarity("abcdef", "abc"), 0.0001);
        assertTrue(Texts.similarity("kiss", "kisss") > 0.7);
        assertEquals(0.0, Texts.similarity("", "abc"), 0.0001);
    }

    @Test
    public void levenshtein_basic() {
        assertEquals(0, Texts.levenshtein("", ""));
        assertEquals(3, Texts.levenshtein("", "abc"));
        assertEquals(1, Texts.levenshtein("abc", "abd"));
        assertEquals(3, Texts.levenshtein("kitten", "sitting"));
    }

    @Test
    public void looksChinese_onlyChineseLyrics() {
        assertTrue(Texts.looksChinese("故事的小黄花 从出生那年就飘着 童年的荡秋千"));
        // 有假名：日文，需要翻译
        assertFalse(Texts.looksChinese("君の名は 思い出せない ずっと"));
        // 英文歌词
        assertFalse(Texts.looksChinese("When I was young I listened to the radio"));
        // 汉字太少
        assertFalse(Texts.looksChinese("你好 hello world"));
        assertFalse(Texts.looksChinese(""));
    }

    @Test
    public void isNumeric_mediaId() {
        assertTrue(Texts.isNumeric("123456"));
        assertFalse(Texts.isNumeric("123a"));
        assertFalse(Texts.isNumeric(""));
    }

    @Test
    public void brief_flattensAndTruncates() {
        assertEquals("a b ", Texts.brief("a\nb\r", 10));
        assertEquals("abc…", Texts.brief("abcdef", 3));
        assertEquals("", Texts.brief(null, 5));
    }

    @Test
    public void lines_handlesCrlfAndTrailingEmpty() {
        assertArrayEquals(new String[]{"a", "b"}, Texts.lines("a\r\nb\n"));
        assertArrayEquals(new String[]{"a", "b", ""}, Texts.linesKeepEmpty("a\r\nb\n"));
        assertEquals(0, Texts.lines(null).length);
    }
}
