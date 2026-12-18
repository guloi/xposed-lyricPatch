package com.lyricpatch.source;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 合成逐字：输出必须是 ROM 能解析的 yrc，时间不能跑到下一行之外。 */
public class WordTimingTest {

    @Test
    public void synth_distributesByWeight() {
        String yrc = WordTiming.synth("[00:01.00]你好\n[00:03.00]hello world\n");
        assertNotNull(yrc);
        String[] lines = yrc.split("\n");
        assertEquals(2, lines.length);
        // 2 个汉字，2000ms，平分
        assertEquals("[1000,2000](1000,1000,0)你(2000,1000,0)好", lines[0]);
        // 拉丁按词切，5000ms 没超过封顶（11 个权重单位 * 600），按字重平分
        assertEquals("[3000,5000](3000,2272,0)hello(5272,454,0) (5726,2272,0)world", lines[1]);
    }

    @Test
    public void synth_skipsPunctuationOnlyLines() {
        String yrc = WordTiming.synth("[00:01.00]♪♪\n[00:02.00]在唱\n[00:03.00]♪\n");
        assertNotNull(yrc);
        // 只剩“在唱”一行
        assertEquals(1, yrc.split("\n").length);
        assertTrue(yrc.startsWith("[2000,"));
    }

    @Test
    public void synth_capsLongGap() {
        String yrc = WordTiming.synth("[00:01.00]短句\n[01:01.00]下一句\n");
        assertNotNull(yrc);
        // 60 秒的间奏不能把 2 个字拉成一分钟：封顶 2400ms
        assertTrue(yrc.startsWith("[1000,2400](1000,1200,0)短(2200,1200,0)句"));
    }

    @Test
    public void synth_lineTextMatchesOriginal() {
        String yrc = WordTiming.synth("[00:01.00]abc 中文 XyZ\n[00:05.00]尾\n");
        assertNotNull(yrc);
        assertTrue(yrc.contains("abc"));
        // 汉字是逐字切的，两个字之间会插时间段，不能整词匹配
        assertTrue(yrc.contains(")中("));
        assertTrue(yrc.contains(")文("));
        assertTrue(yrc.contains("XyZ"));
    }

    @Test
    public void shift_movesLineAndWordStarts() {
        String yrc = "[1000,2000](1000,500,0)你(1500,500,0)好\n";
        assertEquals("[1200,2000](1200,500,0)你(1700,500,0)好\n",
                WordTiming.shift(yrc, 200L));
        assertEquals("[0,2000](0,500,0)你(0,500,0)好\n",
                WordTiming.shift(yrc, -5000L));
        assertEquals(yrc, WordTiming.shift(yrc, 0L));
        assertEquals("line", WordTiming.shift("line", 200L));
    }
}
