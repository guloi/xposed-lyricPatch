package com.lyricpatch.source;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.lyricpatch.core.Logs;
import com.lyricpatch.core.Texts;

/**
 * AMLL / Apple Music 风格的 TTML 逐字歌词解析（音理用的就是这套）。
 *
 * 输出 lrc（行级）、yrc（逐字，转成 ROM 认的格式）、tlyric（行翻译）。
 * 没有 span 的行（标题、说明）直接跳过。
 *
 * 用 DOM 而不是正则：真实 TTML 里会有嵌套 span、x-roman / x-translation / x-bg
 * 这类辅助内容，而且词的文本里可能自带空格（例如 "Hello "）。正则很容易把空格
 * trim 掉或把辅助内容串进歌词，DOM 才能按节点顺序处理。
 */
final class Ttml {

    private static final class Word {
        final String text;
        long begin;
        long end;

        Word(String text, long begin, long end) {
            this.text = text;
            this.begin = begin;
            this.end = end;
        }
    }

    private static final class Translation {
        String text;
    }

    private Ttml() {
    }

    /** @param offsetMs 整体平移毫秒数（对应音理的 amll_ttml_lyric_default_offset_ms） */
    static LyricFetcher.Bundle parse(String xml, boolean withTranslation, long offsetMs) {
        if (Texts.isEmpty(xml)) return null;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            // TTML 常用默认命名空间；这里只在本地按标签名/属性名匹配，不需要校验前缀
            factory.setNamespaceAware(false);
            try { factory.setValidating(false); } catch (Throwable ignored) { }
            try { factory.setExpandEntityReferences(false); } catch (Throwable ignored) { }
            try { factory.setXIncludeAware(false); } catch (Throwable ignored) { }
            try {
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            } catch (Throwable ignored) { }
            try {
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            } catch (Throwable ignored) { }
            DocumentBuilder builder = factory.newDocumentBuilder();
            // 不跟随外部 DTD / 实体，避免读本地文件或额外联网
            builder.setEntityResolver((publicId, systemId) ->
                    new InputSource(new StringReader("")));
            Document doc = builder.parse(new InputSource(new StringReader(xml)));

            List<Element> paragraphs = new ArrayList<>();
            collectParagraphs(doc.getDocumentElement(), paragraphs);
            if (paragraphs.isEmpty()) return null;

            StringBuilder lrc = new StringBuilder();
            StringBuilder yrc = new StringBuilder();
            StringBuilder tl = new StringBuilder();
            int lines = 0;

            for (Element p : paragraphs) {
                long start = time(attr(p, "begin"));
                if (start < 0) continue;
                if (offsetMs != 0L) start = Math.max(0L, start + offsetMs);

                long lineEnd = time(attr(p, "end"));
                if (lineEnd > 0 && offsetMs != 0L) {
                    lineEnd = Math.max(0L, lineEnd + offsetMs);
                }
                long lineDur = time(attr(p, "dur"));
                if (lineEnd <= start && lineDur > 0L) lineEnd = start + lineDur;

                List<Word> words = new ArrayList<>();
                Translation translation = new Translation();
                collectWords(p, start, offsetMs, words, translation);

                if (words.isEmpty()) continue;

                for (int i = 0; i < words.size(); i++) {
                    Word w = words.get(i);
                    if (w.end <= w.begin) {
                        long next = i + 1 < words.size() ? words.get(i + 1).begin : -1L;
                        if (next > w.begin) {
                            w.end = next;
                        } else if (lineEnd > w.begin) {
                            w.end = lineEnd;
                        } else {
                            w.end = w.begin + 200L;
                        }
                    }
                }

                // 行结束时间缺失或被写得比最后一个词还早时，按实际词尾修正
                long maxWordEnd = start;
                for (Word w : words) maxWordEnd = Math.max(maxWordEnd, w.end);
                if (lineEnd <= start) lineEnd = maxWordEnd;
                if (lineEnd < maxWordEnd) lineEnd = maxWordEnd;

                StringBuilder text = new StringBuilder();
                StringBuilder wordTags = new StringBuilder();
                for (Word w : words) {
                    text.append(w.text);
                    long duration = Math.max(40L, w.end - w.begin);
                    wordTags.append('(').append(w.begin).append(',').append(duration)
                            .append(",0)").append(w.text);
                }

                String line = text.toString();
                if (line.isEmpty()) continue;

                lrc.append(fmt(start)).append(line).append('\n');
                yrc.append('[').append(start).append(',')
                        .append(Math.max(100L, lineEnd - start)).append(']')
                        .append(wordTags).append('\n');
                if (withTranslation && translation.text != null
                        && !translation.text.trim().isEmpty()) {
                    tl.append(fmt(start)).append(translation.text.trim()).append('\n');
                }
                lines++;
            }

            if (lines == 0) return null;

            LyricFetcher.Bundle b = new LyricFetcher.Bundle();
            b.lrc = lrc.toString();
            b.yrc = yrc.toString();
            b.tlyric = tl.length() == 0 ? null : tl.toString();
            Logs.i("ttml: lines=" + lines + " yrc=" + b.yrc.length());
            return b;
        } catch (Throwable t) {
            Logs.logw("ttml parse failed", t);
            return null;
        }
    }

    private static void collectParagraphs(Element root, List<Element> out) {
        if (root == null) return;
        if ("p".equals(localName(root))) out.add(root);
        NodeList children = root.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                collectParagraphs((Element) n, out);
            }
        }
    }

    private static void collectWords(Element parent, long lineStart, long offsetMs,
                                     List<Word> words, Translation translation) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() != Node.ELEMENT_NODE) continue;
            Element e = (Element) n;
            String name = localName(e);
            if ("br".equals(name)) continue;

            String role = roleOf(e);
            if (role != null) {
                if (role.contains("translation")) {
                    String t = textOf(e).trim();
                    if (!t.isEmpty()) translation.text = t;
                    continue;
                }
                // 背景人声、罗马音都只是辅助显示，不能混进主歌词
                if (role.contains("roman") || role.contains("bg")
                        || role.contains("background")) {
                    continue;
                }
            }

            if ("span".equals(name)) {
                boolean container = attr(e, "begin") == null && attr(e, "end") == null
                        && hasChildElement(e, "span");
                if (container) {
                    collectWords(e, lineStart, offsetMs, words, translation);
                    continue;
                }

                String text = textOf(e);
                if (text.isEmpty()) continue;

                long sb = time(attr(e, "begin"));
                if (sb < 0) {
                    sb = lineStart;
                } else if (offsetMs != 0L) {
                    sb = Math.max(0L, sb + offsetMs);
                }
                long se = time(attr(e, "end"));
                if (se > 0 && offsetMs != 0L) se = Math.max(0L, se + offsetMs);
                long dur = time(attr(e, "dur"));
                if (se <= sb && dur > 0L) se = sb + dur;
                words.add(new Word(text, sb, se));
            } else {
                // 非 span 的包装标签（如 <i>）继续向下找词
                collectWords(e, lineStart, offsetMs, words, translation);
            }
        }
    }

    private static boolean hasChildElement(Element e, String localName) {
        NodeList children = e.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE
                    && localName.equals(localName((Element) n))) {
                return true;
            }
        }
        return false;
    }

    /** 只取可见文字；跳过翻译/背景/罗马音子节点，<br> 当空格 */
    private static String textOf(Element e) {
        StringBuilder out = new StringBuilder();
        NodeList children = e.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            appendText(children.item(i), out);
        }
        return out.toString();
    }

    private static void appendText(Node node, StringBuilder out) {
        if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
            String value = node.getNodeValue();
            if (value != null) {
                for (int i = 0; i < value.length(); i++) {
                    char c = value.charAt(i);
                    out.append(c == '\n' || c == '\r' || c == '\t' ? ' ' : c);
                }
            }
            return;
        }
        if (node.getNodeType() != Node.ELEMENT_NODE) return;
        Element e = (Element) node;
        String name = localName(e);
        if ("br".equals(name)) {
            out.append(' ');
            return;
        }
        String role = roleOf(e);
        if (role != null && (role.contains("translation") || role.contains("roman")
                || role.contains("bg") || role.contains("background"))) {
            return;
        }
        NodeList children = e.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            appendText(children.item(i), out);
        }
    }

    private static String localName(Element e) {
        String name = e.getNodeName();
        int colon = name == null ? -1 : name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    /** 按属性本地名取，兼容 ttm:role / role 两种写法 */
    private static String attr(Element e, String local) {
        NamedNodeMap attrs = e.getAttributes();
        if (attrs == null) return null;
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            String name = a.getNodeName();
            int colon = name == null ? -1 : name.indexOf(':');
            String key = colon >= 0 ? name.substring(colon + 1) : name;
            if (local.equals(key)) return a.getNodeValue();
        }
        return null;
    }

    private static String roleOf(Element e) {
        String role = attr(e, "role");
        return role == null ? null : role.trim().toLowerCase(Locale.ROOT);
    }

    /** 12.345 / 00:00:12.345 / 1:02.5 / 12.345s / 250ms → ms；解析不了返回 -1 */
    static long time(String value) {
        if (Texts.isEmpty(value)) return -1L;
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty()) return -1L;
        try {
            double scale = 1000.0;
            if (v.endsWith("ms")) {
                v = v.substring(0, v.length() - 2).trim();
                scale = 1.0;
            } else if (v.endsWith("s")) {
                v = v.substring(0, v.length() - 1).trim();
            } else if (v.endsWith("m")) {
                v = v.substring(0, v.length() - 1).trim();
                scale = 60000.0;
            } else if (v.endsWith("h")) {
                v = v.substring(0, v.length() - 1).trim();
                scale = 3600000.0;
            }
            if (v.indexOf(':') < 0) {
                return Math.round(Double.parseDouble(v.replace(',', '.')) * scale);
            }
            double seconds = 0;
            for (String part : v.split(":")) {
                seconds = seconds * 60 + Double.parseDouble(part.replace(',', '.'));
            }
            return Math.round(seconds * scale);
        } catch (Throwable t) {
            return -1L;
        }
    }

    private static String fmt(long ms) {
        long total = Math.max(0L, ms);
        return String.format(Locale.ROOT, "[%02d:%02d.%03d]",
                total / 60000L, (total % 60000L) / 1000L, total % 1000L);
    }
}
