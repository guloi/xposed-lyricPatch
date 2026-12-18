package com.lyricpatch.source;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** 逐字格式识别与转换：转错就是整首歌的高亮全错位，必须锁住。 */
public class WordFormatsTest {

    @Test
    public void enhancedLrc_convertsToYrc() {
        WordFormats.Result r = WordFormats.convert(
                "[00:12.34]<00:12.34>Hel<00:12.60>lo <00:13.00>World\n");
        assertNotNull(r);
        assertEquals("[00:12.340]Hello World\n", r.lrc);
        assertEquals("[12340,1260](12340,260,0)Hel(12600,400,0)lo (13000,600,0)World\n", r.yrc);
    }

    @Test
    public void enhancedLrc_relativeWordTimes() {
        WordFormats.Result r = WordFormats.convert(
                "[00:12.34]<00:00.00>Hel<00:00.26>lo <00:00.66>World\n");
        assertNotNull(r);
        assertEquals("[00:12.340]Hello World\n", r.lrc);
        assertEquals("[12340,1260](12340,260,0)Hel(12600,400,0)lo (13000,600,0)World\n", r.yrc);
    }

    @Test
    public void lyricifySyllable_convertsToYrc() {
        WordFormats.Result r = WordFormats.convert("[1]固执(1000,200)美丽(1200,300)");
        assertNotNull(r);
        assertEquals("[00:01.000]固执美丽\n", r.lrc);
        assertEquals("[1000,500](1000,200,0)固执(1200,300,0)美丽\n", r.yrc);
    }

    @Test
    public void plainLrc_returnsNull() {
        assertNull(WordFormats.convert("[00:12.34]普通歌词\n[00:15.00]第二句"));
        assertNull(WordFormats.convert(""));
        assertNull(WordFormats.convert(null));
    }

    @Test
    public void lyricifyLikeButPlainParenText_returnsNull() {
        // 只有一处括号数字，不能误判成 Lyricify
        assertNull(WordFormats.convert("[00:01.00]这首歌 (2020)\n[00:02.00]下一句"));
    }

    @Test
    public void enhancedLrc_skipsLinesWithoutContent() {
        WordFormats.Result r = WordFormats.convert(
                "[00:01.00]<00:01.00>一\n[00:02.00]没有尖括号的行");
        assertNotNull(r);
        assertEquals(1, r.lrc.split("\n").length);
    }
}
